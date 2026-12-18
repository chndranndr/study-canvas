package dev.studycanvas.app.generator

import dev.studycanvas.app.GeneratorFixtures
import dev.studycanvas.app.canvas.*
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.data.*
import dev.studycanvas.app.tutor.*
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GenerationWorkflowTest {
    private val snapshots = FakeGeneratedLessonDao()
    private val elements = FakeLessonDao()
    private val repository = LocalCanvasRepository(elements, GeneratorFixtures.grammar, snapshots)
    private val local = GeneratorFixtures.generator

    private fun LessonCanvas.practice() = elements.mapNotNull { it.content as? CanvasElementContent.Exercise }

    @Test
    fun offlineColdStartAndRegenerationIsolateCompletedAttempts() = runBlocking {
        val generator = selectGenerator(local, false, "unused-key", "unused-model")
        assertSame(local, generator)
        val first = repository.generateAndSaveLesson("25", generator).getOrThrow().practice()
        val checker = DeterministicAnswerChecker()
        val attempts = FakeAttemptDao()
        val firstTimestamp = snapshots.store.getValue("25").generatedAt
        for (exercise in first.take(3)) {
            val written = exercise.acceptedAnswers.first()
            val kana = exercise.hint3Romaji
            assertTrue(checker.check(listOf(written), exercise.acceptedAnswers).correct)
            assertTrue(checker.check(listOf(kana), exercise.acceptedAnswers).correct)
            assertFalse(checker.check(listOf(written.replace("ます", "ました")), exercise.acceptedAnswers).correct)
            var state = ExerciseState()
            for (step in 1..3) {
                state = state.onAdvanceHint(3)
                assertEquals(step, state.hintLevel)
            }
            val id = requireNotNull(exercise.exerciseInstanceId)
            attempts.insertAttempt(ExerciseAttemptEntity(
                id = "attempt-$id", lessonId = "25", exerciseElementId = id,
                recognizedText = kana, correct = true,
            ))
        }
        suspend fun evidence(): LearningEvidenceSnapshot {
            val rows = elements.getElementsForLesson("25").filter { it.kind == "exercise" }.flatMap { element ->
                attempts.getAttempts(element.id).map {
                    AttemptEvidenceRow(it.id, it.learnerId, it.lessonId, it.exerciseElementId, it.correct, it.createdAt)
                }
            }
            return aggregateLearningEvidence(rows, 72, setOf("25"), ZoneOffset.UTC)
        }
        assertEquals(3, evidence().completedExerciseCount)
        val reopened = LocalCanvasRepository(elements, GeneratorFixtures.grammar, snapshots)
        val second = reopened.generateAndSaveLesson("25", generator).getOrThrow().practice()
        assertTrue(snapshots.store.getValue("25").generatedAt > firstTimestamp)
        assertTrue(first.none { old -> second.any { it.prompt == old.prompt || it.exerciseInstanceId == old.exerciseInstanceId } })
        assertEquals(3, attempts.store.size)
        assertEquals(0, evidence().completedExerciseCount)
    }

    @Test
    fun geminiRequiresOptInAndFailuresPreserveLastGoodBatch() = runBlocking {
        assertSame(local, selectGenerator(local, true, "", "model"))
        assertTrue(selectGenerator(local, true, "configured", "model") is GeminiGrammarLessonGenerator)
        val original = repository.generateAndSaveLesson("42", local).getOrThrow().practice()
        val saved = snapshots.store.getValue("42")
        var calls = 0
        val remote = GeminiGrammarLessonGenerator("test", request = {
            calls++
            if (calls == 1) throw GeminiApiException(503)
            """{"grammarId":"42","exercises":[]}"""
        })
        repeat(2) {
            assertTrue(repository.generateAndSaveLesson("42", remote).isFailure)
            assertEquals(saved, snapshots.store.getValue("42"))
            assertEquals(original, repository.loadLesson("42").practice())
        }
        assertEquals(2, calls)
    }
}
