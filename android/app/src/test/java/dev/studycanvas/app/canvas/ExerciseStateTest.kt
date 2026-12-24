package dev.studycanvas.app.canvas

import dev.studycanvas.app.tutor.GradeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseStateTest {

    @Test
    fun initialState_isReadyWithNoStrokes() {
        val state = ExerciseState()
        assertEquals(ExerciseStage.READY, state.stage)
        assertEquals(0, state.hintLevel)
        assertFalse(state.isAnswerRevealed)
        assertFalse(state.isCompleted)
        assertTrue(state.canWrite)
        assertFalse(state.canCheck)
        assertFalse(state.canRetry)
    }

    @Test
    fun addingStrokes_transitionsToWriting_andEnablesCheck() {
        val state = ExerciseState().onStrokeAdded(1)
        assertEquals(ExerciseStage.WRITING, state.stage)
        assertEquals(1, state.strokeCount)
        assertTrue(state.canCheck)
        assertTrue(state.canWrite)
    }

    @Test
    fun progressiveHints_cycleLevelAndRevealAnswer() {
        var state = ExerciseState()
        assertEquals(0, state.hintLevel)

        state = state.onAdvanceHint(3)
        assertEquals(1, state.hintLevel)

        state = state.onAdvanceHint(3)
        assertEquals(2, state.hintLevel)

        state = state.onAdvanceHint(3)
        assertEquals(3, state.hintLevel)

        state = state.onAdvanceHint(3)
        assertEquals(3, state.hintLevel) // capped at 3

        state = state.onRevealAnswer()
        assertEquals(4, state.hintLevel)
        assertTrue(state.isAnswerRevealed)
    }

    @Test
    fun gradingFlow_completesOnSuccess_andAllowsRetryOnFailure() {
        var state = ExerciseState().onStrokeAdded(2)

        state = state.onRecognizing()
        assertEquals(ExerciseStage.RECOGNIZING, state.stage)
        assertFalse(state.canWrite)

        state = state.onRecognized("日本に行きます")
        assertEquals(ExerciseStage.READY_TO_CHECK, state.stage)
        assertEquals("日本に行きます", state.recognizedText)

        state = state.onGrading()
        assertEquals(ExerciseStage.GRADING, state.stage)

        // Graded as incorrect
        val failGrade = GradeResult(correct = false, meaningScore = 0.5f, grammarScore = 0.4f, naturalnessScore = 0.5f, explanation = "Perbaiki konjugasi.")
        state = state.onGraded(failGrade)
        assertEquals(ExerciseStage.FEEDBACK, state.stage)
        assertFalse(state.isCompleted)
        assertTrue(state.canRetry)

        // Learner retries without losing existing strokes
        state = state.onRetry()
        assertEquals(ExerciseStage.WRITING, state.stage)
        assertEquals(2, state.strokeCount)
        assertEquals("日本に行きます", state.recognizedText)
        assertNull(state.gradeResult)
        assertTrue(state.canCheck)
        assertFalse(state.canRetry)

        // Graded as correct
        val successGrade = GradeResult(correct = true, meaningScore = 1f, grammarScore = 1f, naturalnessScore = 1f, explanation = "Benar!")
        state = state.onGraded(successGrade)
        assertEquals(ExerciseStage.FEEDBACK, state.stage)
        assertTrue(state.isCompleted)
        assertFalse(state.canRetry)
        assertFalse(state.canWrite)
    }

    @Test
    fun editingStrokesDuringFailedFeedback_returnsToWritingWithoutClearing() {
        val failGrade = GradeResult(correct = false, meaningScore = 0f, grammarScore = 0f, naturalnessScore = 0f, explanation = "Periksa dakuten.")
        val failed = ExerciseState().onStrokeAdded(5).onRecognized("たへます").onGraded(failGrade)
        assertTrue(failed.canRetry)

        // Adding a missing dakuten stroke exits feedback and re-enables Check
        val afterAdd = failed.onStrokeAdded(7)
        assertEquals(ExerciseStage.WRITING, afterAdd.stage)
        assertEquals(7, afterAdd.strokeCount)
        assertNull(afterAdd.gradeResult)
        assertTrue(afterAdd.canCheck)
        assertFalse(afterAdd.canRetry)

        // Erasing a single stroke also exits feedback while keeping remaining strokes
        val afterPartialErase = failed.onStrokesErased(4)
        assertEquals(ExerciseStage.WRITING, afterPartialErase.stage)
        assertEquals(4, afterPartialErase.strokeCount)
        assertEquals("たへます", afterPartialErase.recognizedText)
        assertNull(afterPartialErase.gradeResult)
        assertTrue(afterPartialErase.canCheck)

        // Erasing the last stroke resets to READY and clears recognizedText
        val afterFullErase = failed.onStrokesErased(0)
        assertEquals(ExerciseStage.READY, afterFullErase.stage)
        assertEquals(0, afterFullErase.strokeCount)
        assertNull(afterFullErase.recognizedText)
        assertNull(afterFullErase.gradeResult)
        assertFalse(afterFullErase.canCheck)
    }

    @Test
    fun liveRecognition_preservesWritingAndCheckingFlags() {
        val state = ExerciseState().onStrokeAdded(3).onRecognized("日本")
        assertEquals(ExerciseStage.READY_TO_CHECK, state.stage)
        assertEquals("日本", state.recognizedText)
        assertTrue(state.canWrite)
        assertTrue(state.canCheck)
    }

    @Test
    fun clearingStrokes_resetsStateAndClearsRecognizedText() {
        var state = ExerciseState().onStrokeAdded(3).onRecognized("日本")
        state = state.onClear()
        assertEquals(ExerciseStage.READY, state.stage)
        assertNull(state.recognizedText)
        assertNull(state.gradeResult)
        assertEquals(0, state.strokeCount)
        assertFalse(state.canCheck)
        assertTrue(state.canWrite)
    }
}
