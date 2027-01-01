package dev.studycanvas.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.studycanvas.app.grammar.LevelPack
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real activity, including asset loading, Room, grading and restoring the selected level. */
@RunWith(AndroidJUnit4::class)
class LevelLibraryJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun awaitText(value: String) {
        ui.waitUntil(20_000) { ui.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
    }

    // The closed drawer is still present in the semantics tree. Click the unique
    // visible and enabled control, not whichever matching node comes first.
    private fun visibleNodes(matcher: SemanticsMatcher): List<SemanticsNodeInteraction> =
        ui.onAllNodes(matcher).fetchSemanticsNodes().map { node ->
            ui.onNode(matcher and SemanticsMatcher("node ${node.id}") { it.id == node.id })
        }.filter { it.isDisplayed() }

    private fun visible(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { visibleNodes(matcher).size == 1 }
        return visibleNodes(matcher).single().assertIsDisplayed()
    }

    private fun clickText(value: String) =
        visible(hasText(value) and hasClickAction() and isEnabled()).performClick()

    private fun clickDescription(value: String) =
        visible(hasContentDescription(value) and hasClickAction() and isEnabled()).performClick()

    private fun library() { clickText("Study") }

    private fun select(level: String) {
        visible(hasText("JLPT ", substring = true) and hasClickAction() and isEnabled()).performClick()
        clickText(level)
        awaitText("JLPT $level ▾")
    }

    @Test fun selectLevelsAnswerQuizRestoreThenReturnToN5() {
        library()
        for (level in listOf("N4", "N3", "N2", "N1")) {
            select(level)
            val first = LevelPack.load(ui.activity, level).grammar.getLessons().first()
            awaitText(first.title)
            ui.onNodeWithText(first.title).assertExists()
        }
        val entry = LevelPack.load(ui.activity, "N1").grammar.getLessons().first()
        val quiz = entry.quiz.first()
        clickText(entry.title)
        awaitText("N1   /   ${entry.title}")
        clickDescription("More")
        ui.onNodeWithText("Generate 10 offline").assertDoesNotExist()
        clickText("Jump to quiz")
        val answer = hasText(quiz.answer) and hasClickAction() and isEnabled()
        visible(answer).performClick()
        awaitText("Correct. ${quiz.answerRaw}")
        clickDescription("Library")
        select("N5")
        val n5 = LevelPack.load(ui.activity, "N5").grammar.getLesson("1")!!
        awaitText(n5.title)
        select("N1")
        clickText("Progress")
        awaitText("N1 lessons")
        ui.activityRule.scenario.recreate()
        awaitText("Focus: N1")
        library()
        awaitText("JLPT N1 ▾")
        clickText(entry.title)
        awaitText("N1   /   ${entry.title}")
        clickDescription("More")
        clickText("Jump to quiz")
        awaitText("Correct. ${quiz.answerRaw}")
    }
}
