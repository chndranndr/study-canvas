package dev.studycanvas.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run on a fresh, disposable phone emulator. Actual Activity, Android ink view, Room and Compose navigation. */
@RunWith(AndroidJUnit4::class)
class KanjiPhoneJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun selectOneTraceWithTwoContactsAndRecoverProgressAfterRecreation() {
        assumeTrue(ui.activity.resources.configuration.smallestScreenWidthDp < 600)
        // The closed navigation drawer remains composed outside the visible root.
        val visibleStudy = ui.onAllNodesWithText("Study").filter(
            SemanticsMatcher("visible Study tab") { node ->
                val bounds = node.boundsInRoot
                bounds.left >= 0f && bounds.top >= 0f && bounds.width > 0f && bounds.height > 0f
            }
        )
        visibleStudy.assertCountEquals(1)
        visibleStudy.onFirst().performClick()
        ui.onNode(hasText("Kanji N5") and hasClickAction()).performClick()
        ui.onNodeWithText("Cari").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("one")
        ui.onNode(hasText("一  one") and hasClickAction()).performClick()
        val pad = ui.onNodeWithTag("writing-pad")
        ui.waitUntil(10000) { ui.onAllNodesWithTag("writing-pad").fetchSemanticsNodes().isNotEmpty() }
        // "Hapus" is safe only on the disposable test target.
        val clear = ui.onNodeWithText("Hapus")
        if (ui.onAllNodes(hasText("Hapus") and isEnabled()).fetchSemanticsNodes().isNotEmpty()) {
            clear.performClick()
        }
        val before = pad.fetchSemanticsNode().boundsInRoot
        pad.performTouchInput {
            down(0, Offset(width*.10f, height*.50f))
            moveTo(0, Offset(width*.35f, height*.49f))
            down(1, Offset(width*.78f, height*.88f))
            updatePointerTo(1, Offset(width*.78f, height*.14f))
            moveTo(0, Offset(width*.89f, height*.46f))
            up(0)
            moveTo(1, Offset(width*.23f, height*.92f))
            up(1)
        }
        ui.waitUntil(10000) { ui.onAllNodesWithText("1/1").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(before, pad.fetchSemanticsNode().boundsInRoot)
        ui.onNodeWithText("Cek Tulisan").performClick()
        ui.onNodeWithText("Jejak sesuai contoh. Selesai!").assertExists()
        ui.waitUntil(10000) { ui.onAllNodesWithText("1/6 selesai").fetchSemanticsNodes().isNotEmpty() }
        ui.activityRule.scenario.recreate()
        ui.waitUntil(10000) { ui.onAllNodesWithText("1/1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("← Library").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("1/80 selesai").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Tutup").performClick()
        ui.onNodeWithText("Lanjut").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("yen; circle").fetchSemanticsNodes().isNotEmpty() }
    }
}
