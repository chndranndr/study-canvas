package dev.studycanvas.app.data

import java.time.Instant
import java.time.ZoneId

const val DEFAULT_LEARNER_ID = "default-learner"
data class AttemptEvidenceRow(
    val id: String,
    val learnerId: String,
    val lessonId: String,
    val exerciseElementId: String,
    val correct: Boolean,
    val createdAt: Long,
)
data class LatestAttemptEvidence(
    val recognizedText: String,
    val correct: Boolean,
    val grammarScore: Float?,
    val meaningScore: Float?,
    val naturalnessScore: Float?,
    val hintLevel: Int,
)

data class LessonProgressEvidence(
    val attemptedExercises: Int,
    val completedExercises: Int,
    val latestAttemptAt: Long,
)

data class RecentLessonEvidence(
    val lessonId: String,
    val attemptedExercises: Int,
    val completedExercises: Int,
    val latestAttemptAt: Long,
)

data class LearningEvidenceSnapshot(
    val totalCanonicalLessons: Int,
    val attemptedLessonCount: Int,
    val attemptedExerciseCount: Int,
    val completedExerciseCount: Int,
    val studyDayCount: Int,
    val activeLessonId: String?,
    val lessonProgress: Map<String, LessonProgressEvidence>,
    val recentLessons: List<RecentLessonEvidence>,
) {
    val recallRatePercent: Int?
        get() = if (attemptedExerciseCount == 0) null else {
            (completedExerciseCount * 100f / attemptedExerciseCount).toInt()
        }
}

fun aggregateLearningEvidence(
    rows: List<AttemptEvidenceRow>,
    totalCanonicalLessons: Int,
    canonicalLessonIds: Set<String>,
    zoneId: ZoneId,
): LearningEvidenceSnapshot {
    val relevantRows = rows.filter { it.lessonId in canonicalLessonIds }
    val latestByExercise = HashMap<ExerciseEvidenceKey, AttemptEvidenceRow>()
    relevantRows.forEach { row ->
        val key = ExerciseEvidenceKey(row.lessonId, row.exerciseElementId)
        val previous = latestByExercise[key]
        if (previous == null || row.isNewerThan(previous)) {
            latestByExercise[key] = row
        }
    }

    val latestAttempts = latestByExercise.values.toList()
    val progressByLesson = latestAttempts
        .groupBy(AttemptEvidenceRow::lessonId)
        .mapValues { (_, attempts) ->
            LessonProgressEvidence(
                attemptedExercises = attempts.size,
                completedExercises = attempts.count(AttemptEvidenceRow::correct),
                latestAttemptAt = attempts.maxOf(AttemptEvidenceRow::createdAt),
            )
        }
    val recentLessons = progressByLesson
        .map { (lessonId, progress) ->
            RecentLessonEvidence(
                lessonId = lessonId,
                attemptedExercises = progress.attemptedExercises,
                completedExercises = progress.completedExercises,
                latestAttemptAt = progress.latestAttemptAt,
            )
        }
        .sortedByDescending(RecentLessonEvidence::latestAttemptAt)
        .take(3)
    val studyDays = relevantRows
        .map { attempt ->
            Instant.ofEpochMilli(attempt.createdAt)
                .atZone(zoneId)
                .toLocalDate()
        }
        .toSet()

    return LearningEvidenceSnapshot(
        totalCanonicalLessons = totalCanonicalLessons,
        attemptedLessonCount = progressByLesson.size,
        attemptedExerciseCount = latestAttempts.size,
        completedExerciseCount = latestAttempts.count(AttemptEvidenceRow::correct),
        studyDayCount = studyDays.size,
        activeLessonId = latestAttempts.maxWithOrNull(
            compareBy<AttemptEvidenceRow> { it.createdAt }.thenBy { it.id },
        )?.lessonId,
        lessonProgress = progressByLesson,
        recentLessons = recentLessons,
    )
}

private data class ExerciseEvidenceKey(
    val lessonId: String,
    val exerciseElementId: String,
)

private fun AttemptEvidenceRow.isNewerThan(other: AttemptEvidenceRow): Boolean =
    createdAt > other.createdAt || (createdAt == other.createdAt && id > other.id)
