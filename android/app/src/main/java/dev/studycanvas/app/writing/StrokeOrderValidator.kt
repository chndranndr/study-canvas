package dev.studycanvas.app.writing

import dev.studycanvas.app.checker.AnswerChecker
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.ink.InkStroke
import kotlin.math.hypot

data class StrokeDirectionCheck(
    val strokeIndex: Int,
    val matchesDirection: Boolean,
    val cosineSimilarity: Float,
)

data class CharacterWritingEvaluation(
    val correct: Boolean,
    val recognizedCharacter: String?,
    val expectedCharacter: String,
    val strokeCountMatches: Boolean,
    val expectedStrokeCount: Int,
    val actualStrokeCount: Int,
    val directionIssues: List<Int>,
    val feedback: String,
)

/**
 * Deterministic validator for Kana & Kanji handwriting.
 * Combines ML Kit recognition candidates (via DeterministicAnswerChecker)
 * with KanjiVG stroke-count and stroke-direction checks.
 */
object StrokeOrderValidator {
    private const val MIN_DIRECTION_COSINE = 0.25f
    private const val MIN_STROKE_DISPLACEMENT = 0.04f

    fun evaluate(
        character: WritingCharacter,
        userStrokes: List<InkStroke>,
        recognitionCandidates: List<String>,
        boxWidth: Float,
        boxHeight: Float,
        checker: AnswerChecker = DeterministicAnswerChecker(),
    ): CharacterWritingEvaluation {
        val guides = StrokePathParser.parseComponentGuides(character.components)
        val expectedCount = if (character.strokeCount > 0) character.strokeCount else guides.size
        val actualCount = userStrokes.size
        val strokeCountMatches = expectedCount == 0 || actualCount == expectedCount

        val accepted = listOf(character.character)
        val checkResult = checker.check(recognitionCandidates, accepted)
        val topRecognized = checkResult.matchedCandidate
            ?: recognitionCandidates.firstOrNull()?.takeIf { it.isNotBlank() }

        val directionChecks = checkStrokeDirections(
            userStrokes = userStrokes,
            guides = guides,
            boxWidth = boxWidth,
            boxHeight = boxHeight,
        )
        val directionIssues = directionChecks
            .filter { !it.matchesDirection }
            .map { it.strokeIndex + 1 }

        // For notorious confusables (シ/ツ, ソ/ン), require stroke direction to match when stroke count matches.
        val isDirectionCritical = character.character in setOf("シ", "ツ", "ソ", "ン")
        val directionBlocksPass = isDirectionCritical && strokeCountMatches && directionIssues.isNotEmpty()

        val passed = checkResult.correct && !directionBlocksPass

        val feedback = when {
            passed && strokeCountMatches && directionIssues.isEmpty() ->
                "Benar! ${character.character} (${character.primaryPrompt}) — urutan & arah goresan tepat."
            passed && !strokeCountMatches ->
                "Terbaca ${character.character}, tapi jumlah goresan $actualCount (seharusnya $expectedCount)."
            passed && directionIssues.isNotEmpty() ->
                "Terbaca ${character.character}, perhatikan arah goresan ke-${directionIssues.joinToString(", ")}."
            directionBlocksPass ->
                "Arah goresan ke-${directionIssues.joinToString(", ")} tertukar untuk ${character.character}. ${character.tip}".trim()
            topRecognized != null && topRecognized in character.confusables ->
                "Terbaca $topRecognized, bukan ${character.character}. ${character.tip}".trim()
            topRecognized != null ->
                "Terbaca \"$topRecognized\", target: ${character.character} ($expectedCount goresan)."
            else ->
                "Belum terbaca. Coba tulis ${character.character} lebih jelas ($expectedCount goresan)."
        }

        return CharacterWritingEvaluation(
            correct = passed,
            recognizedCharacter = topRecognized,
            expectedCharacter = character.character,
            strokeCountMatches = strokeCountMatches,
            expectedStrokeCount = expectedCount,
            actualStrokeCount = actualCount,
            directionIssues = directionIssues,
            feedback = feedback,
        )
    }

    fun checkStrokeDirections(
        userStrokes: List<InkStroke>,
        guides: List<ParsedStrokeGuide>,
        boxWidth: Float,
        boxHeight: Float,
    ): List<StrokeDirectionCheck> {
        if (guides.isEmpty() || userStrokes.size != guides.size) return emptyList()
        if (boxWidth <= 0f || boxHeight <= 0f) return emptyList()

        val sorted = userStrokes.sortedBy { it.sequence }
        return sorted.zip(guides).map { (stroke, guide) ->
            val pts = stroke.points
            if (pts.size < 2) {
                StrokeDirectionCheck(guide.index, matchesDirection = true, cosineSimilarity = 1f)
            } else {
                val dx = (pts.last().x - pts.first().x) / boxWidth
                val dy = (pts.last().y - pts.first().y) / boxHeight
                val userLen = hypot(dx, dy)
                val refDir = guide.directionVector()
                val refLen = hypot(guide.end.x - guide.start.x, guide.end.y - guide.start.y)

                // Short dots or closed loops don't have a reliable start->end vector; treat as matching.
                if (userLen < MIN_STROKE_DISPLACEMENT || refLen < MIN_STROKE_DISPLACEMENT) {
                    StrokeDirectionCheck(guide.index, matchesDirection = true, cosineSimilarity = 1f)
                } else {
                    val ux = dx / userLen
                    val uy = dy / userLen
                    val cos = ux * refDir.x + uy * refDir.y
                    StrokeDirectionCheck(
                        strokeIndex = guide.index,
                        matchesDirection = cos >= MIN_DIRECTION_COSINE,
                        cosineSimilarity = cos,
                    )
                }
            }
        }
    }
}
