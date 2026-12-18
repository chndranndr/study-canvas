package dev.studycanvas.app.tutor

import dev.studycanvas.app.grammar.GrammarEntry
import dev.studycanvas.app.checker.AnswerNormalizer
import dev.studycanvas.app.generator.TemplateSentenceEngine
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class GeneratedGrammarLesson(
    val grammarId: String,
    val enrichment: GeneratedEnrichment,
    val exercises: List<GeneratedGrammarExercise>,
    val generatedAt: Long = System.currentTimeMillis(),
)

data class GeneratedEnrichment(
    val summary: String,
    val formation: String,
    val commonMistakes: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

data class GeneratedGrammarExercise(
    val id: String,
    val promptEn: String,
    val hints: GeneratedExerciseHints,
    val acceptedAnswers: List<String>,
)

data class GeneratedExerciseHints(
    val vocabulary: String = "",
    val pattern: String = "",
    val readingFallback: String = "",
)

interface GrammarLessonGenerator {
    suspend fun generate(
        grammar: GrammarEntry,
        exerciseCount: Int = 10,
        generationOrdinal: Long = 0,
    ): Result<GeneratedGrammarLesson>
}

internal class GeminiApiException(
    val statusCode: Int,
) : IllegalStateException("Gemini API request failed with HTTP $statusCode")

internal fun formatGenerationError(error: Throwable): String =
    when (error) {
        is GeminiApiException -> when (error.statusCode) {
            401, 403 -> "API key Gemini ditolak. Periksa API key."
            404 -> "Model Gemini tidak ditemukan. Pilih model lain."
            429 -> "Kuota Gemini habis. Coba lagi nanti."
            in 500..599 -> "Layanan Gemini sedang bermasalah (HTTP ${error.statusCode}). Coba lagi nanti."
            else -> "Gemini menolak permintaan (HTTP ${error.statusCode}). Periksa model/API key."
        }
        is SocketTimeoutException -> "Koneksi timeout. Periksa internet dan coba lagi."
        is UnknownHostException, is IOException -> "Tidak ada koneksi internet. Periksa jaringan dan coba lagi."
        is IllegalStateException -> {
            if (error.message == "Gemini API key is not configured") {
                "API key Gemini belum diatur. Buka pengaturan AI."
            } else {
                "Gagal membuat latihan. Periksa model/API key lalu coba lagi."
            }
        }
        is IllegalArgumentException -> "Respons Gemini tidak sesuai format latihan. Coba lagi."
        else -> "Gagal membuat latihan. Periksa model/API key lalu coba lagi."
    }


object GeneratedLessonValidator {
    private val spaces = Regex("""\s+""")
    private val pureKana = Regex("[ぁ-ゖァ-ヶー、。？！!?]+")
    private val japaneseCharRegex = Regex("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]")

    fun validate(grammar: GrammarEntry, generated: GeneratedGrammarLesson): Result<Unit> {
        if (generated.grammarId != grammar.id) {
            return Result.failure(
                IllegalArgumentException("Generated grammarId '${generated.grammarId}' does not match expected '${grammar.id}'"),
            )
        }
        if (generated.exercises.size != 10) {
            return Result.failure(
                IllegalArgumentException("Expected exactly 10 exercises, but got ${generated.exercises.size}"),
            )
        }
        for ((index, ex) in generated.exercises.withIndex()) {
            if (ex.promptEn.isBlank()) {
                return Result.failure(
                    IllegalArgumentException("Exercise $index has a blank promptEn"),
                )
            }
            if (ex.acceptedAnswers.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("Exercise $index has zero accepted answers"),
                )
            }
            for ((aIndex, answer) in ex.acceptedAnswers.withIndex()) {
                if (answer.isBlank()) {
                    return Result.failure(
                        IllegalArgumentException("Exercise $index accepted answer $aIndex is blank"),
                    )
                }
                if (!japaneseCharRegex.containsMatchIn(answer)) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Exercise $index accepted answer '$answer' must contain Japanese characters (not English or romaji only)",
                        ),
                    )
                }
            }

            val vHint = ex.hints.vocabulary.trim()
            if (vHint.isBlank() ||
                vHint.equals("vocab hint", ignoreCase = true) ||
                vHint.startsWith("Target:", ignoreCase = true) ||
                vHint.equals(ex.promptEn, ignoreCase = true)
            ) {
                return Result.failure(
                    IllegalArgumentException("Exercise $index has invalid or placeholder vocabulary hint: '$vHint'"),
                )
            }

            val pHint = ex.hints.pattern.trim()
            if (pHint.isBlank() || pHint.equals("pattern hint", ignoreCase = true)) {
                return Result.failure(
                    IllegalArgumentException("Exercise $index has blank or placeholder pattern hint: '$pHint'"),
                )
            }
            val normPatternHint = pHint.replace(spaces, " ")
            val normGrammarPattern = grammar.pattern.trim().replace(spaces, " ")
            if (normPatternHint != normGrammarPattern) {
                return Result.failure(
                    IllegalArgumentException(
                        "Exercise $index pattern hint '$pHint' does not match grammar pattern '${grammar.pattern}'",
                    ),
                )
            }

            val rHint = ex.hints.readingFallback.trim()
            if (rHint.isBlank() ||
                rHint.equals("reading hint", ignoreCase = true) ||
                rHint.startsWith("Pattern:", ignoreCase = true) ||
                rHint == pHint
            ) {
                return Result.failure(
                    IllegalArgumentException("Exercise $index has invalid or placeholder reading hint: '$rHint'"),
                )
            }
        }
        val primary = generated.exercises.map { AnswerNormalizer.normalize(it.acceptedAnswers.first()) }
        if (primary.distinct().size != 10 || generated.exercises.map { it.promptEn.trim() }.distinct().size != 10) {
            return Result.failure(IllegalArgumentException("Duplicate exercises"))
        }
        if (generated.exercises.any { exercise ->
                exercise.acceptedAnswers.none { pureKana.matches(it) } ||
                    exercise.acceptedAnswers.any { answer -> answer.any { it in "{}()" } }
            }
        ) return Result.failure(IllegalArgumentException("Expected resolved answers with a full kana reading"))
        return Result.success(Unit)
    }
}

class DeterministicGrammarLessonGenerator(
    private val engine: TemplateSentenceEngine,
) : GrammarLessonGenerator {
    override suspend fun generate(
        grammar: GrammarEntry,
        exerciseCount: Int,
        generationOrdinal: Long,
    ): Result<GeneratedGrammarLesson> = runCatching {
        require(exerciseCount == 10)
        val lesson = GeneratedGrammarLesson(
            grammar.id,
            GeneratedEnrichment(grammar.title, grammar.pattern),
            engine.generate(grammar, generationOrdinal),
        )
        GeneratedLessonValidator.validate(grammar, lesson).getOrThrow()
        lesson
    }
}

fun selectGenerator(
    local: GrammarLessonGenerator,
    useGemini: Boolean,
    apiKey: String,
    model: String,
): GrammarLessonGenerator = if (useGemini && apiKey.isNotBlank()) {
    GeminiGrammarLessonGenerator(apiKey, model)
} else local

class GeminiGrammarLessonGenerator(
    private val apiKey: String? = null,
    private val model: String = "gemini-3.5-flash",
    private val fallback: GrammarLessonGenerator? = null,
    private val request: ((String) -> String)? = null,
) : GrammarLessonGenerator {

    override suspend fun generate(
        grammar: GrammarEntry,
        exerciseCount: Int,
        generationOrdinal: Long,
    ): Result<GeneratedGrammarLesson> = withContext(Dispatchers.IO) {
        if (apiKey.isNullOrBlank()) {
            if (fallback != null) {
                return@withContext fallback.generate(grammar, exerciseCount, generationOrdinal)
            }
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured"))
        }
        runCatching {
            val prompt = buildPrompt(grammar, exerciseCount)
            val responseText = request?.invoke(prompt) ?: callGeminiApi(prompt)
            val parsed = parseResponse(grammar, responseText)
            GeneratedLessonValidator.validate(grammar, parsed).getOrThrow()
            parsed
        }
    }

    private fun buildPrompt(grammar: GrammarEntry, exerciseCount: Int): String {
        val examplesStr = grammar.examples.joinToString("\n") { "- ${it.jp} (${it.romaji}) : ${it.en}" }
        return """
            You are a supplemental Japanese curriculum generator for Study Canvas.
            Given this canonical N5 grammar entry, generate enrichment and exactly $exerciseCount sentence-production exercises.

            CANONICAL ENTRY:
            ID: ${grammar.id}
            Title: ${grammar.title}
            Level: ${grammar.level}
            Category: ${grammar.category}
            Pattern: ${grammar.pattern}
            Explanation: ${grammar.explanation}
            Examples:
            $examplesStr

            CONSTRAINTS:
            - Output MUST be strictly valid JSON.
            - grammarId MUST be exactly "${grammar.id}".
            - exercises MUST contain exactly $exerciseCount items.
            - Every exercise MUST be grounded in and test the target grammar pattern "${grammar.pattern}".
            - Each exercise promptEn MUST be an English sentence testing "${grammar.pattern}".
            - hints.vocabulary MUST provide key vocabulary mappings (e.g., "Japan = 日本, go = 行く").
            - hints.pattern MUST be EXACTLY "${grammar.pattern}". Do not change or substitute this pattern string.
            - hints.readingFallback MUST provide the reading of key kanji words or romaji.
            - Each exercise MUST include an entirely kana answer plus the usual written Japanese form.
            - All ten prompts and primary answers must be distinct. Do not include furigana in parentheses.
            - NO romaji-only or English-only acceptedAnswers.
            {
              "grammarId": "${grammar.id}",
              "enrichment": {
                "summary": "concise explanation",
                "formation": "grammar rule",
                "commonMistakes": ["mistake 1", "mistake 2"],
                "notes": ["note 1"]
              },
              "exercises": [
                {
                  "id": "generated-1",
                  "promptEn": "English sentence",
                  "hints": {
                    "vocabulary": "vocab hint",
                    "pattern": "${grammar.pattern}",
                    "readingFallback": "reading hint"
                  },
                  "acceptedAnswers": ["Japanese variant 1", "Japanese variant 2"]
                }
              ]
            }
        """.trimIndent()
    }

    internal fun parseResponse(grammar: GrammarEntry, responseJson: String): GeneratedGrammarLesson {
        val cleaned = responseJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val root = JSONObject(cleaned)
        require(root.has("grammarId") && !root.isNull("grammarId") && root.get("grammarId") is String) {
            "Generated response is missing required string 'grammarId'"
        }
        val grammarId = root.getString("grammarId").trim()
        require(grammarId.isNotBlank()) {
            "Generated response has a blank 'grammarId'"
        }
        val enrichmentObj = root.optJSONObject("enrichment") ?: JSONObject()

        val enrichment = GeneratedEnrichment(
            summary = enrichmentObj.optString("summary", ""),
            formation = enrichmentObj.optString("formation", ""),
            commonMistakes = enrichmentObj.optJSONArray("commonMistakes")?.toStringList() ?: emptyList(),
            notes = enrichmentObj.optJSONArray("notes")?.toStringList() ?: emptyList(),
        )

        val exercisesArray = root.optJSONArray("exercises") ?: JSONArray()
        val exercises = mutableListOf<GeneratedGrammarExercise>()

        for (i in 0 until exercisesArray.length()) {
            val exObj = exercisesArray.getJSONObject(i)
            val hintsObj = exObj.optJSONObject("hints") ?: JSONObject()

            exercises.add(
                GeneratedGrammarExercise(
                    id = exObj.optString("id", "generated-${grammar.id}-${i + 1}"),
                    promptEn = exObj.optString("promptEn", ""),
                    hints = GeneratedExerciseHints(
                        vocabulary = hintsObj.optString("vocabulary", ""),
                        pattern = hintsObj.optString("pattern", "").trim(),
                        readingFallback = hintsObj.optString("readingFallback", ""),
                    ),
                    acceptedAnswers = exObj.optJSONArray("acceptedAnswers")?.toStringList() ?: emptyList(),
                ),
            )
        }

        return GeneratedGrammarLesson(
            grammarId = grammarId,
            enrichment = enrichment,
            exercises = exercises,
        )
    }

    private fun callGeminiApi(prompt: String): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val url = URL(endpoint)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.connectTimeout = 30000
        conn.readTimeout = 60000
        android.util.Log.i("StudyCanvasAI", "HTTP request sent to model $model (timeouts: 30s/60s)")

        val requestBody = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt)),
                    ),
                ),
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                },
            )
        }

        conn.outputStream.use { os ->
            os.write(requestBody.toString().toByteArray(Charsets.UTF_8))
        }

        val responseCode = conn.responseCode
        if (responseCode !in 200..299) {
            throw GeminiApiException(responseCode)
        }

        val responseText = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        val json = JSONObject(responseText)
        val candidates = json.optJSONArray("candidates")
            ?: throw IllegalStateException("No candidates in response")
        val firstCandidate = candidates.getJSONObject(0)
        val content = firstCandidate.getJSONObject("content")
        val parts = content.getJSONArray("parts")
        return parts.getJSONObject(0).getString("text")
    }

    private fun JSONArray.toStringList(): List<String> {
        val list = mutableListOf<String>()
        for (i in 0 until length()) {
            list.add(getString(i))
        }
        return list
    }
}
