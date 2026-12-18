package dev.studycanvas.app.ink

interface InkRepository {
    suspend fun loadStrokes(lessonId: String, exerciseElementId: String): List<InkStroke>
    suspend fun saveStroke(lessonId: String, exerciseElementId: String, stroke: InkStroke)
    suspend fun saveStrokes(lessonId: String, exerciseElementId: String, strokes: List<InkStroke>)
    suspend fun deleteStroke(lessonId: String, exerciseElementId: String, strokeId: String)
    suspend fun deleteStrokes(lessonId: String, exerciseElementId: String, strokeIds: List<String>)
    suspend fun deleteStrokesForExercise(lessonId: String, exerciseElementId: String)
}
