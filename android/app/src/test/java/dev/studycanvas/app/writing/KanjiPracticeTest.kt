package dev.studycanvas.app.writing

import dev.studycanvas.app.data.WritingCredit
import dev.studycanvas.app.ink.InkPoint
import dev.studycanvas.app.ink.InkStroke
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class KanjiPracticeTest {
    private val groups = JsonKanjiWritingRepository.fromJson(File("src/main/assets/content/kanji_n5.json").readText()).getWritingGroups()
    private val first = groups.first().characters.first()

    @Test fun boundedPagesReachEveryCharacterAndSearchIncludesReadings() {
        val index = KanjiPracticeIndex(groups, emptyList())
        val pages = (0 until index.page("", 0).count).map { index.page("", it) }
        assertTrue(pages.all { it.entries.size in 1..6 })
        assertEquals(80, pages.flatMap { it.entries }.distinctBy { it.id }.size)
        assertTrue(index.page("ひとつ", 900).entries.any { it.id == first.id })
        assertEquals(0, index.page("not-a-kanji", 999).count)
        assertEquals(first, index.next)
    }

    @Test fun legacyAddressesGiveOneCreditAcrossModesAndIgnoreUnknownEvidence() {
        val index = KanjiPracticeIndex(groups, listOf(
            WritingCredit(first.groupId, "${first.id}:trace"), WritingCredit(first.groupId, "${first.id}:recall"),
            WritingCredit(first.groupId, "garbage:trace"), WritingCredit("other", "${first.id}:trace"),
            WritingCredit(first.groupId, "${groups.first().characters[1].id}:bogus"),
        ))
        assertEquals(setOf(first.id), index.completed)
        assertEquals(groups.first().characters[1], index.next)
        val done = groups.flatMap { g -> g.characters.map { WritingCredit(g.id, "${it.id}:trace") } }
        assertNull(KanjiPracticeIndex(groups, done).next)
    }

    @Test fun bundledGuidesCanBeCheckedOfflineWithoutAcceptingTapsOrReversedPaths() {
        fun at(ch: WritingCharacter) = StrokePathParser.parseComponentGuides(ch.components).map { guide ->
            InkStroke(sequence = guide.index, points = guide.points.mapIndexed { i, p -> InkPoint(p.x * 270, p.y * 270, i.toLong()) })
        }
        for (ch in groups.flatMap { it.characters }) {
            assertTrue(ch.character, KanjiTraceChecker.evaluate(ch, at(ch), 270f, 270f).correct)
        }
        val stroke = at(first).first()
        assertFalse(KanjiTraceChecker.evaluate(first, listOf(stroke.copy(points = stroke.points.reversed())), 270f, 270f).correct)
        assertFalse(KanjiTraceChecker.evaluate(first, listOf(stroke.copy(points = stroke.points.take(1))), 270f, 270f).correct)
        assertFalse(KanjiTraceChecker.evaluate(first, emptyList(), 270f, 270f).correct)
    }
}
