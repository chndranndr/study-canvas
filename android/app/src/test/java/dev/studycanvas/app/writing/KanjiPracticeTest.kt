package dev.studycanvas.app.writing

import dev.studycanvas.app.data.CompletedWritingExercise
import dev.studycanvas.app.ink.InkPoint
import dev.studycanvas.app.ink.InkStroke
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class KanjiPracticeTest {
    private val groups = JsonKanjiWritingRepository.fromJson(File("src/main/assets/content/kanji_n5.json").readText()).getWritingGroups("N5")
    @Test fun setsAreBoundedAndHistoricSuccessCountsOneCharacterNotModesOrOtherGroups() {
        val all = groups.flatMap { it.characters }
        assertEquals(80, all.map { it.id }.distinct().size)
        assertTrue(groups.all { it.characters.size in 1..6 })
        val g = groups.first()
        val a = g.characters.first().id
        val b = g.characters[1].id
        val done = completedCharacters(g, listOf(CompletedWritingExercise(g.id, "$a:trace"),
            CompletedWritingExercise(g.id, "$a:recall"), CompletedWritingExercise(g.id, "$b:unknown"),
            CompletedWritingExercise("another-set", "$b:freehand")))
        assertEquals(setOf(a), done)
        assertEquals(b, nextCharacter(g, done).id)
        assertEquals(a, nextCharacter(g, g.characters.map { it.id }.toSet()).id)
    }
    @Test fun everyBundledGuideCanPassOfflineAndBadInkCannot() {
        fun ink(g: ParsedStrokeGuide) = InkStroke(sequence = g.index,
            points = g.points.mapIndexed { t, p -> InkPoint(p.x*240f, p.y*240f, t.toLong()) })
        groups.flatMap { it.characters }.forEach { c ->
            val guides = StrokePathParser.parseComponentGuides(c.components)
            val samples = guides.map(::ink)
            assertTrue("valid trace ${c.character}", checkGuidedTrace(c, guides, samples, 240f, 240f).correct)
            assertFalse(checkGuidedTrace(c, guides, samples.drop(1), 240f, 240f).correct)
        }
        val c = groups.flatMap { it.characters }.single { it.character == "一" }
        val guides = StrokePathParser.parseComponentGuides(c.components)
        val good = ink(guides.single())
        for (wrong in listOf(good.points.reversed(), good.points.take(1), good.points.map { it.copy(y = it.y + 60) })) {
            assertFalse(checkGuidedTrace(c, guides, listOf(good.copy(points = wrong)), 240f, 240f).correct)
        }
    }
}
