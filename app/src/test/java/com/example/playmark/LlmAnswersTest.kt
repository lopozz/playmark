package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LlmAnswersTest {

    // ---- chapters ----

    @Test
    fun readsChaptersAndSortsThemByStart() {
        val answer = """{"chapters": [{"title": "Second", "start": 40}, {"title": "First", "start": 0}]}"""

        assertEquals(
            listOf(ChapterStart("First", 0), ChapterStart("Second", 40)),
            parseChaptersAnswer(answer),
        )
    }

    @Test
    fun readsJsonThatIsWrappedInMarkdownAndText() {
        val answer = "Sure! Here you go:\n```json\n{\"chapters\": [{\"title\": \"Only\", \"start\": 0}]}\n```\nHope it helps."

        assertEquals(listOf(ChapterStart("Only", 0)), parseChaptersAnswer(answer))
    }

    @Test
    fun rejectsAChaptersAnswerThatCannotBeUsed() {
        assertInvalid("The answer contains no JSON object.") { parseChaptersAnswer("no json here") }
        assertInvalid("The answer has no 'chapters' list.") { parseChaptersAnswer("""{"other": []}""") }
        assertInvalid("The answer has an empty 'chapters' list.") { parseChaptersAnswer("""{"chapters": []}""") }
        assertInvalid("A chapter in the answer has no 'title'.") { parseChaptersAnswer("""{"chapters": [{"start": 0}]}""") }
        assertInvalid("The chapter 'A' has no valid 'start'.") { parseChaptersAnswer("""{"chapters": [{"title": "A"}]}""") }
        assertInvalid("The chapter 'A' has no valid 'start'.") { parseChaptersAnswer("""{"chapters": [{"title": "A", "start": "soon"}]}""") }
    }

    @Test
    fun rejectsBrokenJson() {
        val error = assertThrows(InvalidAnswerException::class.java) {
            parseChaptersAnswer("""{"chapters": [{"title": "A", "start": }""")
        }

        assertEquals(true, error.message!!.startsWith("The answer is not valid JSON"))
    }

    // ---- ideas ----

    @Test
    fun readsIdeas() {
        val answer = """{"ideas": [{"title": "Self-esteem", "description": "Liking yourself matters."}]}"""

        assertEquals(listOf(Idea("Self-esteem", "Liking yourself matters.")), parseIdeasAnswer(answer))
    }

    @Test
    fun cleansTitlesAndDescriptions() {
        val answer = """{"ideas": [{"title": " **Be kind.** ", "description": "  Be kind to yourself.  "}]}"""

        assertEquals(listOf(Idea("Be kind", "Be kind to yourself.")), parseIdeasAnswer(answer))
    }

    @Test
    fun dropsIdeasWithAnEmptyTitleOrDescription() {
        val answer = """
            {"ideas": [
              {"title": "Good", "description": "Fine."},
              {"title": "***", "description": "Title is empty after cleaning."},
              {"title": "No description", "description": "   "},
              {"description": "No title at all."}
            ]}
        """.trimIndent()

        assertEquals(listOf(Idea("Good", "Fine.")), parseIdeasAnswer(answer))
    }

    @Test
    fun anEmptyIdeasListIsValid() {
        // This is how the LLM says that a chapter, for example an advertisement, has no ideas.
        assertEquals(emptyList<Idea>(), parseIdeasAnswer("""{"ideas": []}"""))
    }

    @Test
    fun aMissingIdeasFieldIsAnError() {
        assertInvalid("The answer has no 'ideas' list.") { parseIdeasAnswer("""{"chapters": []}""") }
    }

    // Checks that the action fails with InvalidAnswerException and exactly this message.
    private fun assertInvalid(expectedMessage: String, action: () -> Unit) {
        val error = assertThrows(InvalidAnswerException::class.java) { action() }
        assertEquals(expectedMessage, error.message)
    }
}
