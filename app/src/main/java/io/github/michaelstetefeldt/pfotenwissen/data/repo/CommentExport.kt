package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import java.net.URLEncoder

/**
 * Turns comments into text the user can hand over: a prefilled GitHub issue (public!) or plain text for
 * "Teilen" (e-mail, messenger …). Nothing about the device or the person goes in – only the app version
 * and the packs the comments are about, which help to find the content.
 */
object CommentExport {

    /** GitHub answers "URI too long" somewhere above 8 KB; stay well below. */
    const val MAX_ISSUE_URL = 7_500

    /** Android hands the text to the share sheet through a binder buffer of about 1 MB; stay far below. */
    const val MAX_SHARE_CHARS = 100_000

    data class Draft(val text: String, val included: List<Long>, val left: Int)

    data class IssueDraft(val url: String, val included: List<Long>, val left: Int)

    fun shareSubject(count: Int): String = if (count == 1) "Rückmeldung zu Pfotenwissen" else "Rückmeldung zu Pfotenwissen ($count Kommentare)"

    /** Plain text for "Teilen"; as many comments as fit, the rest goes in the next message. */
    fun share(comments: List<Comment>, appVersion: String, packs: List<String>, maxChars: Int = MAX_SHARE_CHARS): Draft {
        val included = mutableListOf<Comment>()
        var text = shareText(included, appVersion, packs)
        for (c in comments) {
            val candidate = shareText(included + c, appVersion, packs)
            if (candidate.length > maxChars) continue
            included += c
            text = candidate
        }
        return Draft(text, included.map { it.id }, comments.size - included.size)
    }

    fun shareText(comments: List<Comment>, appVersion: String, packs: List<String>): String = buildString {
        append(header(appVersion, packs, markdown = false))
        comments.forEach { append("\n\n").append(entry(it, markdown = false)) }
        append("\n")
    }

    /**
     * Link to a new GitHub issue, prefilled with as many comments as fit into the address. The rest
     * ([IssueDraft.left]) can be sent in a second issue.
     */
    fun githubIssue(projectUrl: String, comments: List<Comment>, appVersion: String, packs: List<String>, maxLength: Int = MAX_ISSUE_URL): IssueDraft {
        val base = "${projectUrl.trimEnd('/')}/issues/new?title="
        val included = mutableListOf<Comment>()
        var url = issueUrl(base, included, appVersion, packs)
        for (c in comments) {
            val candidate = issueUrl(base, included + c, appVersion, packs)
            if (candidate.length > maxLength) continue
            included += c
            url = candidate
        }
        return IssueDraft(url, included.map { it.id }, comments.size - included.size)
    }

    private fun issueUrl(base: String, comments: List<Comment>, appVersion: String, packs: List<String>): String {
        val title = if (comments.size == 1) "Rückmeldung aus der App" else "Rückmeldung aus der App (${comments.size} Kommentare)"
        val body = buildString {
            append(header(appVersion, packs, markdown = true))
            comments.forEach { append("\n\n---\n\n").append(entry(it, markdown = true)) }
        }
        return base + encode(title) + "&body=" + encode(body)
    }

    private fun header(appVersion: String, packs: List<String>, markdown: Boolean): String = buildString {
        append(if (markdown) "Rückmeldung aus **Pfotenwissen $appVersion**" else "Rückmeldung aus Pfotenwissen $appVersion")
        if (packs.isNotEmpty()) append("\nInhalte: ").append(packs.joinToString(", "))
    }

    private fun entry(c: Comment, markdown: Boolean): String = buildString {
        val label = when (c.target) {
            CommentTarget.QUESTION -> "Frage"
            CommentTarget.ARTICLE -> "Artikel"
            CommentTarget.APP -> "Zur App"
        }
        // Question and answer texts come from packs - possibly third-party ones. They are quoted, never
        // interpreted: one line, Markdown escaped, no @mentions or #references in the user's name.
        if (markdown) {
            append("**").append(label).append("**")
            c.targetId?.let { append(" `").append(it.replace("`", "")).append('`') }
            if (c.target != CommentTarget.APP) append("\n> ").append(inert(c.context))
            c.answerText?.let { append("\n\nZur Antwort: „").append(inert(it)).append('“') }
            append("\n\n").append(c.text)
        } else {
            append(label)
            c.targetId?.let { append(" (").append(it).append(')') }
            if (c.target != CommentTarget.APP) append(": ").append(oneLine(c.context))
            c.answerText?.let { append("\nZur Antwort: „").append(oneLine(it)).append('“') }
            append("\n").append(c.text)
        }
    }

    private val LINE_BREAKS = Regex("[\\r\\n\\u2028\\u2029]+")
    private val MARKDOWN = Regex("""([\\`*_\[\]<>#|~!])""")

    private fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ").trim()

    /** Quoted text that GitHub shows as written: escaped Markdown, mentions defused with a zero-width space. */
    private fun inert(text: String): String = oneLine(text).replace(MARKDOWN, "\\\\$1").replace("@", "@\u200B")

    /**
     * Percent-encoding with %20 for spaces (a "+" would stay a plus sign in some places). The overload with a
     * charset name: the one taking a Charset needs Android 13.
     */
    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
