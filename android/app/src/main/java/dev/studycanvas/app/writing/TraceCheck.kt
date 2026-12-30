package dev.studycanvas.app.writing

import dev.studycanvas.app.ink.InkStroke
import kotlin.math.hypot

/** Guided N5 trace only, not OCR or a freehand mastery claim. Compare paths in drawing order. */
internal fun checkGuidedTrace(
    character: WritingCharacter,
    guides: List<ParsedStrokeGuide>,
    drawn: List<InkStroke>,
    width: Float,
    height: Float,
): CharacterWritingEvaluation {
    val sameCount = drawn.size == character.strokeCount && drawn.size == guides.size && drawn.isNotEmpty()
    val issues = mutableListOf<Int>()
    if (sameCount && width > 0 && height > 0) {
        guides.zip(drawn.sortedBy { it.sequence }).forEachIndexed { i, (guide, stroke) ->
            val points = stroke.points.map { StrokePoint2D(it.x / width, it.y / height) }
            val actual = ParsedStrokeGuide(i, points)
            fun length(path: List<StrokePoint2D>) = path.zipWithNext().sumOf { (a, b) -> hypot(a.x-b.x, a.y-b.y).toDouble() }
            val expectedLength = length(guide.points)
            val ratio = if (expectedLength > 0) length(points) / expectedLength else 0.0
            if (points.size < 2 || ratio !in 0.55..1.65 || (0..12).any { sample ->
                    val at = sample / 12f
                    val a = actual.sliceToProgress(at).last()
                    val b = guide.sliceToProgress(at).last()
                    hypot(a.x - b.x, a.y - b.y) > 0.105f
                }) issues.add(i + 1)
        }
    }
    val correct = sameCount && width > 0 && height > 0 && issues.isEmpty()
    return CharacterWritingEvaluation(correct, null, character.character, sameCount, character.strokeCount,
        drawn.size, issues, when {
            correct -> "Jejak sesuai contoh. Selesai!"
            !sameCount -> "Tulis ${character.strokeCount} goresan sesuai urutan. Saat ini: ${drawn.size}."
            else -> "Ikuti bentuk dan arah contoh pada goresan ${issues.joinToString()}."
        })
}
