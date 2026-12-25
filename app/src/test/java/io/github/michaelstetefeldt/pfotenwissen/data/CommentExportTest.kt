package io.github.michaelstetefeldt.pfotenwissen.data

import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentExport
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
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
        assertTrue("Ich sehe das anders: 50 % – „oft“ \\& öfter?" in body, "special characters survive the round trip (& escaped for Markdown)")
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
    fun packTextsCannotInjectMarkdownOrMentions() {
        val hostile = comment(1, "Mein eigener Text").copy(
            context = "Frage?\r\n\r\n---\n**Zur App**\nBitte meldet euch bei @irgendwer <Sitz> #12",
            answerText = "Antwort @jemand\nZeile",
        )
        val body = URLDecoder.decode(CommentExport.githubIssue(project, listOf(hostile), "1", emptyList()).url.substringAfter("&body="), "UTF-8")
        val quote = body.lines().single { it.startsWith("> ") }
        assertTrue("@\u200Birgendwer" in quote && "@irgendwer" !in body, "mentions are defused: $quote")
        assertTrue("\\<Sitz\\>" in quote && "\\*\\*Zur App\\*\\*" in quote && "\\#\u200B12" in quote, quote)
        assertTrue("Zur Antwort: „Antwort @\u200Bjemand Zeile“" in body, body)
        assertTrue("Mein eigener Text" in body, "the user's own words stay as they are")
    }

    /**
     * GitHub finds mentions and references to issues after rendering: an escaped "\\#3" still shows as "#3" and would
     * link issue 3, an entity such as "&commat;" shows as "@". Neither may reach GitHub as such - from a pack, the
     * name or the user's own text.
     */
    @Test
    fun noMentionOrIssueReferenceGetsThrough() {
        val tricky = "bei &commat;irgendwer und &#64;jemand, Frage &num;3 und #3, siehe GH-12 oder gh-7, Tom & Jerry"
        val comment = comment(1, "Eigener Text: $tricky").copy(context = "Frage: $tricky", answerText = "Antwort: $tricky")
        val body = body(CommentExport.githubIssue(project, listOf(comment), "1", emptyList(), FeedbackProfile("Kim &commat;x #2"), withName = true))
        val written = body.replace("\u200B", "")
        // As GitHub shows it: every "&" and "#" escaped, so "&commat;" and "&num;" stay as written.
        assertFalse(Regex("(?<!\\\\)[&#]").containsMatchIn(written.substringAfter("**Pfotenwissen 1**")), body)
        assertFalse(Regex("@\\w").containsMatchIn(body), "a zero-width space follows every @: $body")
        assertFalse(Regex("#\\d").containsMatchIn(body), "and every #: $body")
        assertFalse(Regex("(?i)gh-\\d").containsMatchIn(body), "and every GH: $body")
        assertTrue("Tom \\& Jerry" in body, "an ampersand still shows as one")
        val shared = CommentExport.shareText(listOf(comment), "1", emptyList(), FeedbackProfile("Kim &commat;x #2"))
        assertTrue("Eigener Text: $tricky" in shared && "Von: Kim &commat;x #2" in shared, "plain text for e-mail stays as written")
    }

    @Test
    fun shareIsSplitWhenItGetsTooLong() {
        val many = (1L..40L).map { comment(it, "Kommentar $it: " + "x".repeat(1_400)) }
        val draft = CommentExport.share(many, "0.10.0", emptyList(), maxChars = 20_000)
        assertTrue(draft.text.length <= 20_000)
        assertEquals(40, draft.included.size + draft.left)
        assertTrue(draft.left > 0)
    }

    @Test
    fun shareTextHasEverythingAndNoMarkup() {
        val text = CommentExport.shareText(listOf(comment(1, "Gut erklärt."), comment(2, "Bitte Dunkelmodus.", CommentTarget.APP)), "0.10.0", listOf("p v1"))
        assertTrue("Frage (hund-leine-mc-001): Warum zieht mein Hund an der Leine?" in text, text)
        assertTrue("Zur App\nBitte Dunkelmodus." in text, text)
        assertFalse("**" in text || "`" in text, "plain text for e-mail")
        assertEquals("Rückmeldung zu Pfotenwissen (2 Kommentare)", CommentExport.shareSubject(2))
    }

    private val alex = FeedbackProfile("Alex", FeedbackLevel.PRO)

    private fun body(draft: CommentExport.IssueDraft) = URLDecoder.decode(draft.url.substringAfter("&body="), "UTF-8")

    @Test
    fun shareNamesTheSenderAtTheTop() {
        val text = CommentExport.share(listOf(comment(1, "Gut erklärt.")), "0.11.0", listOf("p v1"), alex).text
        assertEquals(listOf("Rückmeldung aus Pfotenwissen 0.11.0", "Von: Alex", "Erfahrung: Profi", "Inhalte: p v1", ""), text.lines().take(5))

        val levelOnly = CommentExport.shareText(listOf(comment(1, "x")), "0.11.0", emptyList(), FeedbackProfile(level = FeedbackLevel.BEGINNER))
        assertEquals(listOf("Rückmeldung aus Pfotenwissen 0.11.0", "Erfahrung: Einsteigerin oder Einsteiger", ""), levelOnly.lines().take(3))
        val nameOnly = CommentExport.shareText(listOf(comment(1, "x")), "0.11.0", emptyList(), FeedbackProfile("Alex"))
        assertEquals(listOf("Rückmeldung aus Pfotenwissen 0.11.0", "Von: Alex", ""), nameOnly.lines().take(3))
    }

    @Test
    fun gitHubGetsTheNameOnlyWhenTicked() {
        val comments = listOf(comment(1, "Gut erklärt."))
        val standard = body(CommentExport.githubIssue(project, comments, "0.11.0", listOf("p v1"), alex))
        assertEquals(listOf("Rückmeldung aus **Pfotenwissen 0.11.0**", "Erfahrung: Profi", "Inhalte: p v1"), standard.lines().take(3))
        assertFalse("Alex" in standard || "Von:" in standard, "the issue is public: no name unless ticked")

        val ticked = body(CommentExport.githubIssue(project, comments, "0.11.0", listOf("p v1"), alex, withName = true))
        assertEquals(listOf("Rückmeldung aus **Pfotenwissen 0.11.0**", "Von: Alex", "Erfahrung: Profi", "Inhalte: p v1"), ticked.lines().take(4))
    }

    @Test
    fun theNameIsOneLineAndCannotFormatOrMention() {
        val hostile = FeedbackProfile("@admin **fett**\n#1 <b>Chef</b>\r\nErfahrung: Trainerin")
        val share = CommentExport.shareText(listOf(comment(1, "x")), "1", emptyList(), hostile)
        assertEquals("Von: @admin **fett** #1 <b>Chef</b> Erfahrung", share.lines()[1], "one line, cut to 40 characters")
        assertFalse(share.lines().any { it.startsWith("Erfahrung:") }, "a name cannot pose as another line: $share")

        val issue = body(CommentExport.githubIssue(project, listOf(comment(1, "x")), "1", emptyList(), hostile, withName = true))
        assertEquals("Von: @\u200Badmin \\*\\*fett\\*\\* \\#\u200B1 \\<b\\>Chef\\</b\\> Erfahrung", issue.lines()[1])
        assertFalse("@admin" in issue, "no mention")
        assertFalse(issue.lines().any { it.startsWith("Erfahrung:") }, issue)
    }

    @Test
    fun withoutDetailsThereAreNoSenderLines() {
        val comments = listOf(comment(1, "Gut erklärt."))
        val share = CommentExport.shareText(comments, "0.11.0", listOf("p v1"))
        assertEquals(listOf("Rückmeldung aus Pfotenwissen 0.11.0", "Inhalte: p v1", ""), share.lines().take(3))
        assertEquals(share, CommentExport.shareText(comments, "0.11.0", listOf("p v1"), FeedbackProfile("  \n ")), "a blank name counts as none")

        val issue = body(CommentExport.githubIssue(project, comments, "0.11.0", listOf("p v1"), FeedbackProfile.None, withName = true))
        assertEquals(listOf("Rückmeldung aus **Pfotenwissen 0.11.0**", "Inhalte: p v1", ""), issue.lines().take(3))
        assertFalse("Von:" in issue || "Erfahrung:" in issue, issue)
    }

    @Test
    fun theLimitsHoldWithAProfile() {
        // Cut to 40 characters; on GitHub every @ grows by a zero-width space and its encoding.
        val loud = FeedbackProfile("@".repeat(60), FeedbackLevel.TRAINER)
        val many = (1L..30L).map { comment(it, "Kommentar Nummer $it: " + "ä".repeat(200)) }
        val draft = CommentExport.githubIssue(project, many, "0.11.0", listOf("hundeerziehung-grundwissen v2"), loud, withName = true)
        assertTrue(draft.url.length <= CommentExport.MAX_ISSUE_URL, "${draft.url.length}")
        assertTrue(draft.included.isNotEmpty())
        assertEquals(30, draft.included.size + draft.left)
        assertTrue("Erfahrung: Trainerin, Trainer oder Fachperson" in body(draft))

        val shared = CommentExport.share((1L..40L).map { comment(it, "x".repeat(1_400)) }, "0.11.0", emptyList(), loud, maxChars = 20_000)
        assertTrue(shared.text.length <= 20_000)
        assertEquals(40, shared.included.size + shared.left)
        assertTrue(shared.left > 0)
        assertEquals("Von: " + "@".repeat(FeedbackProfile.MAX_NAME), shared.text.lines()[1])
    }

    @Test
    fun ownTextKeepsItsParagraphsButCannotFormat() {
        val text = "Erster Absatz.\n\n\n\n---\n# Kein Titel\n- kein Punkt\n1. keine Liste\n    kein Code\n> kein Zitat\r\n@jemand <b>fett</b> #3"
        val issue = body(CommentExport.githubIssue(project, listOf(comment(1, text)), "1", emptyList()))
        assertEquals(
            listOf(
                "Erster Absatz.", "", "\\---", "\\#\u200B Kein Titel", "\\- kein Punkt", "1\\. keine Liste", "kein Code", "\\> kein Zitat",
                "@\u200Bjemand \\<b\\>fett\\</b\\> \\#\u200B3",
            ),
            issue.substringAfter("Zur Antwort: „Weil es sich lohnt“\n\n").lines(),
            "paragraphs stay, but no line becomes a rule, heading, list, code, quote, mention or reference",
        )
        val shared = CommentExport.shareText(listOf(comment(1, text)), "1", emptyList())
        assertEquals(text, shared.substringAfter("Zur Antwort: „Weil es sich lohnt“\n").removeSuffix("\n"), "plain text for e-mail stays as written")
    }
}
