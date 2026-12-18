package dev.studycanvas.app.data

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class LearningEvidenceTest {
    @Test
    fun aggregateScopesLatestAttemptByLessonAndExercise() {
        val snapshot = aggregateLearningEvidence(
            rows = listOf(
                AttemptEvidenceRow("old", DEFAULT_LEARNER_ID, "lesson-1", "exercise-1", true, 1_000L),
                AttemptEvidenceRow("new", DEFAULT_LEARNER_ID, "lesson-1", "exercise-1", false, 2_000L),
                AttemptEvidenceRow("other", DEFAULT_LEARNER_ID, "lesson-2", "exercise-1", true, 1_500L),
                AttemptEvidenceRow("legacy", DEFAULT_LEARNER_ID, "tai-desu-demo", "exercise-legacy", true, 3_000L),
            ),
            totalCanonicalLessons = 72,
            canonicalLessonIds = setOf("lesson-1", "lesson-2"),
            zoneId = ZoneOffset.UTC,
        )

        assertEquals(72, snapshot.totalCanonicalLessons)
        assertEquals(2, snapshot.attemptedLessonCount)
        assertEquals(2, snapshot.attemptedExerciseCount)
        assertEquals(1, snapshot.completedExerciseCount)
        assertEquals(1, snapshot.studyDayCount)
        assertEquals("lesson-1", snapshot.activeLessonId)
        assertEquals(0, snapshot.lessonProgress.getValue("lesson-1").completedExercises)
        assertEquals(1, snapshot.lessonProgress.getValue("lesson-2").completedExercises)
        assertEquals(listOf("lesson-1", "lesson-2"), snapshot.recentLessons.map { it.lessonId })
    }
}
