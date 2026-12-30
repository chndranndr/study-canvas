package dev.studycanvas.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CompletedWritingExercise(val lessonId: String, val exerciseElementId: String)

/** Writing follows bundled sets, not generated grammar lesson_elements. Keep grammar evidence isolated. */
@Dao
interface WritingPracticeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureInkParent(lesson: LessonEntity)

    @Query("SELECT DISTINCT lessonId, exerciseElementId FROM exercise_attempts WHERE learnerId = :learner AND lessonId IN (:sets) AND correct = 1")
    fun observeCompleted(learner: String, sets: List<String>): Flow<List<CompletedWritingExercise>>

    @Query("SELECT * FROM exercise_attempts WHERE learnerId = :learner AND lessonId = :setId AND exerciseElementId = :exercise ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun latest(learner: String, setId: String, exercise: String): ExerciseAttemptEntity?
}
