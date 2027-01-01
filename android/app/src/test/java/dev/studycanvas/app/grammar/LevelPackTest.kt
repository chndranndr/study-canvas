package dev.studycanvas.app.grammar

import dev.studycanvas.app.canvas.CanvasElementKind
import dev.studycanvas.app.canvas.createGrammarLessonCanvas
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.data.AttemptEvidenceRow
import dev.studycanvas.app.data.aggregateLearningEvidence
import dev.studycanvas.app.writing.JsonVocabularyWritingRepository
import java.io.File
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class LevelPackTest {
    private val dir = listOf(File("src/main/assets/content"), File("android/app/src/main/assets/content"))
        .first { File(it, "grammar_n5.json").isFile }
    private fun pack(level: String) = LevelPack.read(level) { File(dir, it).takeIf(File::isFile)?.readText() }

    @Test fun allLevelsReachRealGrammarQuizVocabularyAndSearchableWriting() {
        val ids = mutableSetOf<String>()
        StudyLevels.all.forEach { level ->
            val data = pack(level)
            assertTrue("$level should have grammar", data.grammar.getLessons().isNotEmpty())
            assertTrue("$level should have vocabulary", data.vocabulary.isNotEmpty())
            assertTrue("$level should have stroke-backed kanji", data.kanjiGroups.isNotEmpty())
            for (l in data.grammar.getLessons()) {
                assertTrue("Collision: ${l.id}", ids.add(l.id))
                assertEquals(level, l.level)
                val canvas = createGrammarLessonCanvas(l)
                assertEquals(l.quiz.size, canvas.elements.count { it.kind == CanvasElementKind.CURATED_QUIZ })
                for (q in l.quiz) {
                    assertEquals(1, q.choices.count(q::matchesChoice))
                    assertEquals(q.choicesRaw.indexOf(q.answerRaw), q.choices.indexOfFirst(q::matchesChoice))
                    assertFalse(q.matchesChoice("not an offered option"))
                }
            }
            val word = data.vocabulary.last()
            assertTrue(matchesVocabulary(word, word.word))
            assertTrue(matchesVocabulary(word, word.meaningEn.uppercase()))
            val group = data.kanjiGroups.last()
            assertTrue(matchesWritingGroup(group, group.characters.last().character))
            assertTrue(data.kanjiGroups.all { it.characters.size in 1..6 })
        }
    }

    @Test fun levelIsolationIncludesMissingAndMislabeledData() {
        val calls = mutableSetOf<String>()
        val unavailable = LevelPack.read("N2") { calls += it; null }
        assertTrue(unavailable.grammar.getLessons().isEmpty())
        assertTrue(unavailable.vocabulary.isEmpty())
        assertTrue(unavailable.kanjiGroups.isEmpty())
        assertTrue(calls.all { it.endsWith("_n2.json") })
        assertThrows(IllegalArgumentException::class.java) {
            LevelPack.read("N4") { if (it == "grammar_n4.json") File(dir, "grammar_n5.json").readText() else null }
        }
        assertThrows(IllegalArgumentException::class.java) { LevelPack.read("N6") { null } }
        val n5 = pack("N5"); val n3 = pack("N3"); val advanced = n3.grammar.getLessons().first().id
        assertNotNull(n5.grammar.getLesson("1"))
        assertNull(n3.grammar.getLesson("1"))
        val evidence = listOf(
            AttemptEvidenceRow("a", "default", "1", "grammar-1-quiz-1", true, 100L),
            AttemptEvidenceRow("b", "default", advanced, "grammar-$advanced-quiz-1", false, 200L),
        )
        for ((data, active) in listOf(n5 to "1", n3 to advanced)) {
            val ids = data.grammar.getLessons().map { it.id }.toSet()
            val ledger = aggregateLearningEvidence(evidence, ids.size, ids, ZoneId.of("UTC"))
            assertEquals(active, ledger.activeLessonId)
            assertEquals(1, ledger.attemptedLessonCount)
            assertEquals(1, ledger.attemptedExerciseCount)
        }
    }

    @Test fun alternateReadingsAreSearchableAndAcceptedWithoutAcceptingOtherWords() {
        val tomorrow = pack("N5").vocabulary.single { it.word == "明日" }
        val checker = DeterministicAnswerChecker()
        assertTrue(matchesVocabulary(tomorrow, "あす"))
        val prompt = JsonVocabularyWritingRepository(listOf(tomorrow)).getPracticePrompts("N5").single()
        assertTrue(checker.check(listOf("あす"), prompt.acceptedAnswers).correct)
        assertFalse(checker.check(listOf("きのう"), prompt.acceptedAnswers).correct)
    }
}
