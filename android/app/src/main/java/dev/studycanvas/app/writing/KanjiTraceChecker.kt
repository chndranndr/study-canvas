package dev.studycanvas.app.writing

import dev.studycanvas.app.ink.InkStroke
import kotlin.math.hypot

/** Trace measures agreement with the visible guide, not unguided recognition. No first-use model download. */
internal object KanjiTraceChecker {
    fun evaluate(character: WritingCharacter, strokes: List<InkStroke>, width: Float, height: Float): CharacterWritingEvaluation {
        val guides = StrokePathParser.parseComponentGuides(character.components)
        val countMatches = guides.isNotEmpty() && strokes.size == guides.size
        val issues = if (!countMatches) emptyList() else strokes.sortedBy { it.sequence }.zip(guides).mapNotNull { (stroke, guide) ->
            val points = stroke.points.map { StrokePoint2D(it.x / width, it.y / height) }
            val path = ParsedStrokeGuide(guide.index, points)
            val valid = width > 0 && height > 0 && points.distinct().size >= 2 && (0..8).all { sample ->
                val t = sample / 8f
                val a = path.sliceToProgress(t).last()
                val b = guide.sliceToProgress(t).last()
                hypot(a.x - b.x, a.y - b.y) <= 0.09f
            }
            if (valid) null else guide.index + 1
        }
        val ok = countMatches && issues.isEmpty()
        val feedback = when {
            !countMatches -> "Panduan: ${guides.size} goresan. Tulisanmu: ${strokes.size}."
            !ok -> "Ikuti bentuk dan arah goresan ke-${issues.joinToString(", ")}."
            else -> "Sesuai panduan! ${character.character} · ${character.primaryPrompt.substringBefore(';')}"
        }
        return CharacterWritingEvaluation(ok, null, character.character, countMatches, guides.size, strokes.size, issues, feedback)
    }
}
