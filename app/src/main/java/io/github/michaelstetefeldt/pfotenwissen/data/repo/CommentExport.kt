package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import java.net.URLEncoder

/**
 * Turns comments into text the user can hand over: a prefilled GitHub issue (public!) or plain text for
 * "Teilen" (e-mail, messenger …). Nothing about the device goes in, and about the person only what they chose
 * to give ([FeedbackProfile]) - on GitHub the name only when they ask for it. Besides that: the app version and
 * the packs the comments are about, which help to find the content.
 */
object CommentExport {

    /** GitHub answers "URI too long" somewhere above 8 KB; stay well below. */
    const val MAX_ISSUE_URL = 7_500

    /** Android hands the text to the share sheet through a binder buffer of about 1 MB; stay far below. */
    const val MAX_SHARE_CHARS = 100_000

    data class Draft(val text: String, val included: List<Long>, val left: Int)

    data class IssueDraft(val url: String, val included: List<Long>, val left: Int)

    fun shareSubject(count: Int): String = if (count == 1) "Rückmeldung zu Pfotenwissen" else "Rückmeldung zu Pfotenwissen ($count Kommentare)"

    /**
     * Plain text for "Teilen"; as many comments as fit, the rest goes in the next message. Name and experience,
     * if given, are at the top: the user picks the recipient, so nothing about it is public.
     */
    fun share(
        comments: List<Comment>,
        appVersion: String,
        packs: List<String>,
        profile: FeedbackProfile = FeedbackProfile.None,
        maxChars: Int = MAX_SHARE_CHARS,
    ): Draft {
        val included = mutableListOf<Comment>()
        var text = shareText(included, appVersion, packs, profile)
        for (c in comments) {
            val candidate = shareText(included + c, appVersion, packs, profile)
            if (candidate.length > maxChars) continue
            included += c
            text = candidate
        }
        return Draft(text, included.map { it.id }, comments.size - included.size)
    }

    fun shareText(comments: List<Comment>, appVersion: String, packs: List<String>, profile: FeedbackProfile = FeedbackProfile.None): String =
        buildString {
            append(header(appVersion, packs, profile, markdown = false))
            comments.forEach { append("\n\n").append(entry(it, markdown = false)) }
            append("\n")
        }

    /**
     * Link to a new GitHub issue, prefilled with as many comments as fit into the address. The rest
     * ([IssueDraft.left]) can be sent in a second issue. The experience goes in if given, the name only with
     * [withName]: the issue is public.
     */
    fun githubIssue(
        projectUrl: String,
        comments: List<Comment>,
        appVersion: String,
        packs: List<String>,
        profile: FeedbackProfile = FeedbackProfile.None,
        withName: Boolean = false,
        maxLength: Int = MAX_ISSUE_URL,
    ): IssueDraft {
        val base = "${projectUrl.trimEnd('/')}/issues/new?title="
        val sender = if (withName) profile else profile.copy(name = "")
        val included = mutableListOf<Comment>()
        var url = issueUrl(base, included, appVersion, packs, sender)
        for (c in comments) {
            val candidate = issueUrl(base, included + c, appVersion, packs, sender)
            if (candidate.length > maxLength) continue
            included += c
            url = candidate
        }
        return IssueDraft(url, included.map { it.id }, comments.size - included.size)
    }

    private fun issueUrl(base: String, comments: List<Comment>, appVersion: String, packs: List<String>, profile: FeedbackProfile): String {
        val title = if (comments.size == 1) "Rückmeldung aus der App" else "Rückmeldung aus der App (${comments.size} Kommentare)"
        val body = buildString {
            append(header(appVersion, packs, profile, markdown = true))
            comments.forEach { append("\n\n---\n\n").append(entry(it, markdown = true)) }
        }
        return base + encode(title) + "&body=" + encode(body)
    }

    private fun header(appVersion: String, packs: List<String>, profile: FeedbackProfile, markdown: Boolean): String = buildString {
        append(if (markdown) "Rückmeldung aus **Pfotenwissen $appVersion**" else "Rückmeldung aus Pfotenwissen $appVersion")
        // Typed by the user: always one line, so it cannot pose as another line of the header.
        val name = FeedbackProfile.cleanName(profile.name)
        if (name.isNotEmpty()) append("\nVon: ").append(if (markdown) inert(name) else name)
        if (profile.level != FeedbackLevel.NONE) append("\nErfahrung: ").append(profile.level.label)
        if (packs.isNotEmpty()) append("\nInhalte: ").append(packs.joinToString(", "))
    }

    private fun entry(c: Comment, markdown: Boolean): String = buildString {
        val label = when (c.target) {
            CommentTarget.QUESTION -> "Frage"
            CommentTarget.ARTICLE -> "Artikel"
            CommentTarget.EXERCISE -> "Übung"
            CommentTarget.APP -> "Zur App"
        }
        // Question and answer texts come from packs - possibly third-party ones - and the user's own words may hold
        // Markdown, an @name or a #number by accident. GitHub is to show them as written: Markdown and HTML entities
        // are escaped, mentions and references to issues defused (see [defuse]). Quotes are one line; the user's
        // text keeps its paragraphs.
        if (markdown) {
            append("**").append(label).append("**")
            c.targetId?.let { append(" `").append(it.replace("`", "")).append('`') }
            if (c.target != CommentTarget.APP) append("\n> ").append(inert(c.context))
            c.answerText?.let { append("\n\nZur Antwort: „").append(inert(it)).append('“') }
            append("\n\n").append(inertText(c.text))
        } else {
            append(label)
            c.targetId?.let { append(" (").append(it).append(')') }
            if (c.target != CommentTarget.APP) append(": ").append(oneLine(c.context))
            c.answerText?.let { append("\nZur Antwort: „").append(oneLine(it)).append('“') }
            append("\n").append(c.text)
        }
    }

    private val LINE_BREAKS = Regex("[\\r\\n\\u2028\\u2029]+")
    /** Characters that would start formatting, a link, HTML or an entity ("&commat;" is an "@"). */
    private val MARKDOWN = Regex("""([\\`*_\[\]<>#|~!&])""")
    private val ANY_LINE_BREAK = Regex("\\r\\n?|[\\u2028\\u2029]")
    private val BLANK_LINES = Regex("\\n{3,}")

    /** At the start of a line these would begin a list, a rule or a heading underline ([MARKDOWN] has the rest). */
    private val LIST_MARK = Regex("^([-+=])")
    private val NUMBERED = Regex("^(\\d+)([.)])")

    private fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ").trim()

    /** Quoted text that GitHub shows as written: escaped Markdown, mentions and references defused. */
    private fun inert(text: String): String = defuse(oneLine(text).replace(MARKDOWN, "\\\\$1"))

    /**
     * GitHub finds mentions ("@name") and references to issues ("#12", "GH-12") only after rendering, so escaping
     * alone ("\\#12" shows as "#12") does not stop them. A zero-width space right behind "@", "#" and "GH" does,
     * without changing what can be read.
     */
    private fun defuse(text: String): String = text.replace("@", "@\u200B").replace("#", "#\u200B").replace(GH_REFERENCE, "$1\u200B")

    private val GH_REFERENCE = Regex("(?i)\\b(gh)(?=-\\d)")

    /**
     * The user's own text, shown on GitHub as written: every line like [inert], and none can start a list, a
     * quote, a heading, a rule or a code block (leading spaces go). Line breaks stay, at most one blank line.
     */
    private fun inertText(text: String): String = text.replace(ANY_LINE_BREAK, "\n")
        .split('\n')
        .joinToString("\n") { line ->
            defuse(line.trim().replace(MARKDOWN, "\\\\$1"))
                .replace(LIST_MARK, "\\\\$1")
                .replace(NUMBERED, "$1\\\\$2")
        }
        .replace(BLANK_LINES, "\n\n")
        .trim()

    /**
     * Percent-encoding with %20 for spaces (a "+" would stay a plus sign in some places). The overload with a
     * charset name: the one taking a Charset needs Android 13.
     */
    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
