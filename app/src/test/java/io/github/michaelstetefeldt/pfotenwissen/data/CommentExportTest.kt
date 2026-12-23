package io.github.michaelstetefeldt.pfotenwissen.data

import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentExport
import java.net.URLDecoder
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentExportTest {

    private fun comment(id: Long, text: String, target: CommentTarget = CommentTarget.QUESTION) = Comment(
        id = id,
        target = target,
        targetId = if (target == CommentTarget.APP) null else "hund-leine-mc-00$id",
        context = "Warum zieht mein Hund an der Leine?",
        answerIndex = if (target == CommentTarget.QUESTION) 1 else null,
        answerText = if (target == CommentTarget.QUESTION) "Weil es sich lohnt" else null,
        text = text,
        createdAt = 1,
        updatedAt = 1,
        sentAt = null,
    )

    private val project = "https://github.com/MichaelStetefeldt/pfotenwissen"

    @Test
    fun issueLinkIsPrefilledAndEncoded() {
        val draft = CommentExport.githubIssue(project, listOf(comment(1, "Ich sehe das anders: 50 % – „oft“ & öfter?")), "0.10.0", listOf("hundeerziehung-grundwissen v2"))
        assertTrue(draft.url.startsWith("$project/issues/new?title="), draft.url)
        assertFalse(draft.url.contains(' ') || draft.url.contains('+'), "spaces are %20, no raw spaces or plus signs")
        val body = URLDecoder.decode(draft.url.substringAfter("&body="), "UTF-8")
        assertTrue("hund-leine-mc-001" in body)
        assertTrue("Zur Antwort: „Weil es sich lohnt“" in body)
        assertTrue("Ich sehe das anders: 50 % – „oft“ & öfter?" in body, "special characters survive the round trip")
        assertTrue("Pfotenwissen 0.10.0" in body && "hundeerziehung-grundwissen v2" in body)
        assertEquals(listOf(1L), draft.included)
        assertEquals(0, draft.left)
    }

    @Test
    fun tooManyCommentsAreSplitAcrossIssues() {
        val many = (1L..30L).map { comment(it, "Kommentar Nummer $it: " + "ä".repeat(200)) }
        val draft = CommentExport.githubIssue(project, many, "0.10.0", emptyList())
        assertTrue(draft.url.length <= CommentExport.MAX_ISSUE_URL)
        assertTrue(draft.included.isNotEmpty())
        assertEquals(30, draft.included.size + draft.left)
        assertEquals((1L..draft.included.size).toList(), draft.included, "oldest first, nothing skipped in between")
    }

    @Test
    fun shareTextHasEverythingAndNoMarkup() {
        val text = CommentExport.shareText(listOf(comment(1, "Gut erklärt."), comment(2, "Bitte Dunkelmodus.", CommentTarget.APP)), "0.10.0", listOf("p v1"))
        assertTrue("Frage (hund-leine-mc-001): Warum zieht mein Hund an der Leine?" in text, text)
        assertTrue("Zur App\nBitte Dunkelmodus." in text, text)
        assertFalse("**" in text || "`" in text, "plain text for e-mail")
        assertEquals("Rückmeldung zu Pfotenwissen (2 Kommentare)", CommentExport.shareSubject(2))
    }
}
