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

    private fun library() {
        awaitText("Study")
        ui.onNodeWithText("Study").performClick()
    }

    private fun select(level: String) {
        val selector = hasText("JLPT ", substring = true) and hasClickAction()
        ui.waitUntil(20_000) { ui.onAllNodes(selector).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(selector).performClick()
        ui.onNodeWithText(level).performClick()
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
        ui.onNodeWithText(entry.title).performClick()
        awaitText("N1   /   ${entry.title}")
        ui.onNodeWithContentDescription("More").performClick()
        ui.onNodeWithText("Generate 10 offline").assertDoesNotExist()
        ui.onNodeWithText("Jump to quiz").performClick()
        val answer = hasText(quiz.answer) and hasClickAction() and isEnabled()
        ui.waitUntil(20_000) { ui.onAllNodes(answer).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(answer)[0].performClick()
        awaitText("Correct. ${quiz.answerRaw}")
        ui.onNodeWithContentDescription("Library").performClick()
        select("N5")
        val n5 = LevelPack.load(ui.activity, "N5").grammar.getLesson("1")!!
        awaitText(n5.title)
        select("N1")
        ui.onNodeWithText("Progress").performClick()
        awaitText("N1 lessons")
        ui.activityRule.scenario.recreate()
        awaitText("Focus: N1")
        library()
        awaitText("JLPT N1 ▾")
        ui.onNodeWithText(entry.title).performClick()
        awaitText("Correct. ${quiz.answerRaw}")
    }
}
