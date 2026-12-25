package dev.studycanvas.app.writing

import dev.studycanvas.app.ink.InkPoint
import dev.studycanvas.app.ink.InkStroke
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CharacterWritingEngineTest {

    private lateinit var kanaRepo: JsonKanaWritingRepository
    private lateinit var kanjiRepo: JsonKanjiWritingRepository

    @Before
    fun setUp() {
        val kanaFile = listOf(
            File("src/main/assets/content/kana.json"),
            File("../app/src/main/assets/content/kana.json"),
            File("../../data/kana.json"),
            File("data/kana.json"),
        ).first { it.exists() }
        kanaRepo = JsonKanaWritingRepository.fromJson(kanaFile.readText())

        val kanjiFile = listOf(
            File("src/main/assets/content/kanji_n5.json"),
            File("../app/src/main/assets/content/kanji_n5.json"),
            File("../../data/kanji_n5.json"),
            File("data/kanji_n5.json"),
        ).first { it.exists() }
        kanjiRepo = JsonKanjiWritingRepository.fromJson(kanjiFile.readText())
    }

    @Test
    fun `full kana dataset includes gojuon, dakuten, handakuten, yoon, confusables, and KanjiVG strokes`() {
        val allHiragana = kanaRepo.getAllCharacters(KanaType.HIRAGANA)
        val allKatakana = kanaRepo.getAllCharacters(KanaType.KATAKANA)

        // 46 gojuon + 25 dakuten/handakuten + 33 yoon = 104
        assertEquals(104, allHiragana.size)
        assertEquals(104, allKatakana.size)

        val hiraGroups = kanaRepo.getWritingGroups(KanaType.HIRAGANA)
        val kataGroups = kanaRepo.getWritingGroups(KanaType.KATAKANA)

        assertTrue(hiraGroups.any { it.categoryLabel == "Gojūon" })
        assertTrue(hiraGroups.any { it.categoryLabel == "Dakuten" })
        assertTrue(hiraGroups.any { it.categoryLabel == "Handakuten" })
        assertTrue(hiraGroups.any { it.categoryLabel == "Yōon" })
        assertTrue(hiraGroups.any { it.categoryLabel == "Confusables" })
        assertTrue(kataGroups.any { it.id == "kana:katakana-confuse-shitsuson" })

        // Every character in every group parses into valid KanjiVG stroke guides
        (hiraGroups + kataGroups).forEach { group ->
            assertTrue("Group ${group.id} should not be empty", group.characters.isNotEmpty())
            group.characters.forEach { ch ->
                val guides = StrokePathParser.parseComponentGuides(ch.components)
                assertTrue("Character ${ch.character} should have strokes", guides.isNotEmpty())
                assertEquals(
                    "Stroke count mismatch for ${ch.character}",
                    ch.strokeCount,
                    guides.size,
                )
            }
        }
    }

    @Test
    fun `full N5 kanji dataset has 80 entries with accurate KanjiVG stroke counts`() {
        val kanjiList = kanjiRepo.getKanji("N5")
        assertEquals(80, kanjiList.size)

        val byGlyph = kanjiList.associateBy { it.kanji }
        assertEquals(1, byGlyph.getValue("一").strokeCount)
        assertEquals(5, byGlyph.getValue("四").strokeCount)
        assertEquals(2, byGlyph.getValue("七").strokeCount)
        assertEquals(2, byGlyph.getValue("八").strokeCount)
        assertEquals(2, byGlyph.getValue("九").strokeCount)
        assertEquals(4, byGlyph.getValue("水").strokeCount)

        val groups = kanjiRepo.getWritingGroups("N5")
        assertTrue(groups.isNotEmpty())
        groups.forEach { group ->
            group.characters.forEach { ch ->
                val guides = StrokePathParser.parseComponentGuides(ch.components)
                assertEquals(ch.strokeCount, guides.size)
            }
        }
    }

    @Test
    fun `stroke path parser handles yoon digraph layout and progress slicing`() {
        val kya = kanaRepo.getWritingGroups(KanaType.HIRAGANA)
            .flatMap { it.characters }
            .first { it.character == "きゃ" }

        assertEquals(2, kya.components.size)
        val guides = StrokePathParser.parseComponentGuides(kya.components)
        assertEquals(kya.strokeCount, guides.size)

        // First component lies on the left half; second component lies on the right half
        val firstStrokeMaxX = guides.first().points.maxOf { it.x }
        val lastStrokeMinX = guides.last().points.minOf { it.x }
        assertTrue(firstStrokeMaxX < 0.70f)
        assertTrue(lastStrokeMinX > 0.45f)

        val half = guides.first().sliceToProgress(0.5f)
        assertTrue(half.size in 2..guides.first().points.size)
    }

    @Test
    fun `stroke order validator catches reversed sweep on confusable katakana shi`() {
        val shi = kanaRepo.getWritingGroups(KanaType.KATAKANA)
            .first { it.id == "kana:katakana-confuse-shitsuson" }
            .characters
            .first { it.character == "シ" }

        val guides = StrokePathParser.parseComponentGuides(shi.components)
        assertEquals(3, guides.size)

        val box = 240f
        // Build user strokes matching exact KanjiVG start -> end directions
        val goodStrokes = guides.mapIndexed { idx, guide ->
            InkStroke(
                id = "good-$idx",
                sequence = idx,
                points = listOf(
                    InkPoint(guide.start.x * box, guide.start.y * box, elapsedTimeMs = 0L),
                    InkPoint(guide.end.x * box, guide.end.y * box, elapsedTimeMs = 100L),
                ),
            )
        }
        val goodEval = StrokeOrderValidator.evaluate(
            character = shi,
            userStrokes = goodStrokes,
            recognitionCandidates = listOf("シ"),
            boxWidth = box,
            boxHeight = box,
        )
        assertTrue(goodEval.correct)
        assertTrue(goodEval.directionIssues.isEmpty())

        // Reverse stroke 3 (sweeping down-left instead of up-right like ツ)
        val badStrokes = guides.mapIndexed { idx, guide ->
            val pts = if (idx == 2) {
                listOf(
                    InkPoint(guide.end.x * box, guide.end.y * box, elapsedTimeMs = 0L),
                    InkPoint(guide.start.x * box, guide.start.y * box, elapsedTimeMs = 100L),
                )
            } else {
                listOf(
                    InkPoint(guide.start.x * box, guide.start.y * box, elapsedTimeMs = 0L),
                    InkPoint(guide.end.x * box, guide.end.y * box, elapsedTimeMs = 100L),
                )
            }
            InkStroke(id = "bad-$idx", sequence = idx, points = pts)
        }
        val badEval = StrokeOrderValidator.evaluate(
            character = shi,
            userStrokes = badStrokes,
            recognitionCandidates = listOf("シ"),
            boxWidth = box,
            boxHeight = box,
        )
        assertFalse(badEval.correct)
        assertEquals(listOf(3), badEval.directionIssues)
    }
}
