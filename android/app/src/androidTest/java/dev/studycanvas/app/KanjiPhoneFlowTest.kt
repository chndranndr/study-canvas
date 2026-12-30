package dev.studycanvas.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.ink.LocalInkRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Run on a disposable portrait phone AVD. Synthetic Android touches are not a digitizer/palm hardware test. */
class KanjiPhoneFlowTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun chooseDrawWithSecondContactCheckAndRestore() {
        screen.onNodeWithText("Study").performClick()
        screen.onNodeWithText("Kanji N5").performClick()
        screen.onNodeWithText("Pilih kanji").performClick()
        screen.onNodeWithText("一", substring = false).performScrollTo().performClick()
        screen.waitUntil(10_000) { screen.onAllNodesWithTag("writing-pad").fetchSemanticsNodes().isNotEmpty() }
        if (screen.onAllNodesWithText("Stylus saja").fetchSemanticsNodes().isNotEmpty())
            screen.onNodeWithText("Stylus saja").performClick()
        // Make reruns on the same test installation independent of previous ink.
        val clear = screen.onNodeWithText("Hapus")
        if (screen.onAllNodes(hasText("Hapus") and isEnabled()).fetchSemanticsNodes().isNotEmpty()) clear.performScrollTo().performClick()
        val pad = screen.onNodeWithTag("writing-pad").performScrollTo()
        val before = pad.fetchSemanticsNode().boundsInRoot
        pad.performTouchInput {
            down(0, Offset(width * .10f, height * .50f))
            moveTo(0, Offset(width * .27f, height * .50f))
            down(1, Offset(width * .87f, height * .78f))
            moveTo(1, Offset(width * .82f, height * .22f))
            moveTo(0, Offset(width * .88f, height * .46f))
            up(0)
            moveTo(1, Offset(width * .25f, height * .22f))
            up(1)
        }
        screen.waitUntil(10_000) { screen.onAllNodesWithText("1/1").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(before, pad.fetchSemanticsNode().boundsInRoot)
        screen.onNodeWithText("Cek Tulisan").performScrollTo().performClick()
        screen.onNodeWithText("Sesuai panduan!", substring = true).assertExists()
        val repository = LocalInkRepository(AppDatabase.getInstance(screen.activity).inkDao())
        val saved = runBlocking { repository.loadStrokes("kanji:n5:numbers:set-1", "kanji-1:trace") }
        assertEquals(1, saved.size)
        assertEquals("touch", saved.single().toolType)
        assertTrue(saved.single().points.last().x > saved.single().points.first().x)
        screen.activityRule.scenario.recreate()
        screen.waitUntil(10_000) { screen.onAllNodesWithText("1/1").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("← Library").performClick()
        screen.onNodeWithText("Tutup daftar").assertExists()
        screen.waitUntil(10_000) { screen.onAllNodesWithText("Selesai").fetchSemanticsNodes().isNotEmpty() }
    }
}
