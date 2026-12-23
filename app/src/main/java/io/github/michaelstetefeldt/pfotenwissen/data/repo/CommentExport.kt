package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import java.net.URLEncoder

/**
 * Turns comments into text the user can hand over: a prefilled GitHub issue (public!) or plain text for
 * "Teilen" (e-mail, messenger …). Nothing about the device or the person goes in – only app and pack
 * versions, which help to find the content the comment is about.
 */
object CommentExport {

    /** GitHub answers "URI too long" somewhere above 8 KB; stay well below. */
    const val MAX_ISSUE_URL = 7_500

    data class IssueDraft(val url: String, val included: List<Long>, val left: Int)

    fun shareSubject(count: Int): String = if (count == 1) "Rückmeldung zu Pfotenwissen" else "Rückmeldung zu Pfotenwissen ($count Kommentare)"

    /** Plain text for "Teilen"; everything fits, there is no length limit. */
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
        if (markdown) {
            append("**").append(label).append("**")
            c.targetId?.let { append(" `").append(it).append('`') }
            if (c.target != CommentTarget.APP) append("\n> ").append(c.context.replace("\n", " "))
            c.answerText?.let { append("\n\nZur Antwort: „").append(it).append('“') }
            append("\n\n").append(c.text)
        } else {
            append(label)
            c.targetId?.let { append(" (").append(it).append(')') }
            if (c.target != CommentTarget.APP) append(": ").append(c.context.replace("\n", " "))
            c.answerText?.let { append("\nZur Antwort: „").append(it).append('“') }
            append("\n").append(c.text)
        }
    }

    /**
     * Percent-encoding with %20 for spaces (a "+" would stay a plus sign in some places). The overload with a
     * charset name: the one taking a Charset needs Android 13.
     */
    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
