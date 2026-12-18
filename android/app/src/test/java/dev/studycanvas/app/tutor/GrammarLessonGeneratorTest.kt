package dev.studycanvas.app.tutor

import dev.studycanvas.app.GeneratorFixtures
import dev.studycanvas.app.grammar.GrammarEntry
import dev.studycanvas.app.grammar.GrammarExample
import dev.studycanvas.app.grammar.GrammarQuiz
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrammarLessonGeneratorTest {

    private val sampleGrammar = GrammarEntry(
        id = "1",
        title = "i-adjectives (Affirmative)",
        level = "N5",
        category = "Adjectives",
        pattern = "~i desu",
        explanation = "Polite present affirmative for i-adjectives",
        examples = listOf(
            GrammarExample("おもしろいです。", "omoshiroi desu.", "Interesting."),
            GrammarExample("このレストランは安(やす)いです。", "kono resutoran wa yasui desu.", "This restaurant is cheap."),
            GrammarExample("今日(きょう)は暑(あつ)いです。", "kyou wa atsui desu.", "It's hot today."),
            GrammarExample("日本語(にほんご)はむずかしいですが、おもしろいです。", "nihongo wa muzukashii desu ga, omoshiroi desu.", "Japanese is difficult, but interesting."),
        ),
        quiz = emptyList(),
    )

    private val generator = GeneratorFixtures.generator

    @Test
    fun `deterministic generator generates exactly 10 valid exercises`() = runBlocking {
        val result = generator.generate(sampleGrammar, 10).getOrThrow()

        assertEquals("1", result.grammarId)
        assertEquals(10, result.exercises.size)
        assertTrue(result.enrichment.summary.isNotBlank())
        assertTrue(result.enrichment.formation.isNotBlank())

        for (ex in result.exercises) {
            assertTrue(ex.promptEn.isNotBlank())
            assertTrue(ex.acceptedAnswers.isNotEmpty())
            for (answer in ex.acceptedAnswers) {
                assertTrue(answer.isNotBlank())
                assertTrue(Regex("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]").containsMatchIn(answer))
            }
        }
    }

    @Test
    fun `deterministic generator is idempotent and produces identical hints on same input`() = runBlocking {
        val run1 = generator.generate(sampleGrammar, 10).getOrThrow()
        val run2 = generator.generate(sampleGrammar, 10).getOrThrow()

        assertEquals(10, run1.exercises.size)
        assertEquals(10, run2.exercises.size)

        for (i in 0 until 10) {
            val ex1 = run1.exercises[i]
            val ex2 = run2.exercises[i]
            assertEquals("Prompt must match at $i", ex1.promptEn, ex2.promptEn)
            assertEquals("Vocabulary hint must match at $i", ex1.hints.vocabulary, ex2.hints.vocabulary)
            assertEquals("Pattern hint must match at $i", ex1.hints.pattern, ex2.hints.pattern)
            assertEquals("Reading hint must match at $i", ex1.hints.readingFallback, ex2.hints.readingFallback)
            assertEquals("Accepted answers must match at $i", ex1.acceptedAnswers, ex2.acceptedAnswers)
        }
    }

    @Test
    fun `generator grounds hints in the lexicon without copying example sentences`() = runBlocking {
        val result = generator.generate(sampleGrammar).getOrThrow()
        for (ex in result.exercises) {
            assertTrue(sampleGrammar.examples.none { it.en == ex.promptEn })
            assertTrue(ex.hints.vocabulary.contains(" — "))
            assertTrue(ex.hints.readingFallback in ex.acceptedAnswers)
            assertEquals(sampleGrammar.pattern, ex.hints.pattern)
        }
        assertTrue(generator.generate(sampleGrammar.copy(id = "99")).isFailure)
        assertTrue(generator.generate(sampleGrammar.copy(pattern = "incorrect")).isFailure)
    }

    @Test
    fun `validator rejects mismatched grammarId`() {
        val generated = GeneratedGrammarLesson(
            grammarId = "99",
            enrichment = GeneratedEnrichment("s", "f"),
            exercises = (1..10).map {
                GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, "reading"), listOf("日本語"))
            },
        )
        val validation = GeneratedLessonValidator.validate(sampleGrammar, generated)
        assertFalse(validation.isSuccess)
    }

    @Test
    fun `validator rejects count other than 10`() {
        val generated9 = GeneratedGrammarLesson(
            grammarId = "1",
            enrichment = GeneratedEnrichment("s", "f"),
            exercises = (1..9).map {
                GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, "reading"), listOf("日本語"))
            },
        )
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, generated9).isSuccess)
    }

    @Test
    fun `validator rejects blank prompt`() {
        val exercises = (1..10).map {
            GeneratedGrammarExercise("id-$it", if (it == 5) "" else "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, "reading"), listOf("日本語"))
        }
        val generated = GeneratedGrammarLesson(grammarId = "1", enrichment = GeneratedEnrichment("s", "f"), exercises = exercises)
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, generated).isSuccess)
    }

    @Test
    fun `validator rejects placeholder hints`() {
        // Target: placeholder in vocabulary
        val exWithTarget = (1..10).map {
            GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints(if (it == 1) "Target: adjectives" else "vocab", sampleGrammar.pattern, "reading"), listOf("日本語"))
        }
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, GeneratedGrammarLesson("1", GeneratedEnrichment("s", "f"), exWithTarget)).isSuccess)

        // Pattern: placeholder in reading
        val exWithPattern = (1..10).map {
            GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, if (it == 2) "Pattern: ~i desu" else "reading"), listOf("日本語"))
        }
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, GeneratedGrammarLesson("1", GeneratedEnrichment("s", "f"), exWithPattern)).isSuccess)
    }

    @Test
    fun `validator rejects empty accepted answers`() {
        val exercises = (1..10).map {
            GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, "reading"), if (it == 3) emptyList() else listOf("日本語"))
        }
        val generated = GeneratedGrammarLesson(grammarId = "1", enrichment = GeneratedEnrichment("s", "f"), exercises = exercises)
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, generated).isSuccess)
    }

    @Test
    fun `validator rejects romaji-only or English-only accepted answers`() {
        val exercises = (1..10).map {
            GeneratedGrammarExercise("id-$it", "prompt", GeneratedExerciseHints("vocab", sampleGrammar.pattern, "reading"), if (it == 2) listOf("nihon ni ikitai desu") else listOf("日本語"))
        }
        val generated = GeneratedGrammarLesson(grammarId = "1", enrichment = GeneratedEnrichment("s", "f"), exercises = exercises)
        assertFalse(GeneratedLessonValidator.validate(sampleGrammar, generated).isSuccess)
    }
    @Test
    fun `validator rejects pattern hint not matching grammar pattern`() {
        val exercises = (1..10).map {
            GeneratedGrammarExercise(
                "id-$it",
                "prompt",
                GeneratedExerciseHints("vocab", if (it == 4) "~te kudasai" else sampleGrammar.pattern, "reading"),
                listOf("日本語"),
            )
        }
        val generated = GeneratedGrammarLesson(grammarId = "1", enrichment = GeneratedEnrichment("s", "f"), exercises = exercises)
        val result = GeneratedLessonValidator.validate(sampleGrammar, generated)
        assertFalse(result.isSuccess)
        assertTrue(result.exceptionOrNull()?.message?.contains("pattern hint") == true)
    }

    @Test
    fun `deterministic generator grounds all exercises to non-adjective grammar entries`() = runBlocking {
        val nonAdjectiveLessons = listOf("42", "44", "25").map { requireNotNull(GeneratorFixtures.grammar.getLesson(it)) }
        for (grammar in nonAdjectiveLessons) {
            val result = generator.generate(grammar, 10).getOrThrow()
            assertEquals("Must produce 10 exercises", 10, result.exercises.size)

            for ((idx, ex) in result.exercises.withIndex()) {
                assertEquals("Ex $idx pattern hint must exactly match grammar pattern", grammar.pattern, ex.hints.pattern)
                assertTrue("Ex $idx accepted answers must not be empty", ex.acceptedAnswers.isNotEmpty())
            }

            val validated = GeneratedLessonValidator.validate(grammar, result)
            assertTrue("Validation must pass for ${grammar.title}", validated.isSuccess)
        }
    }

    @Test
    fun `gemini generator fails when api key is not configured`() = runBlocking {
        val gemini = GeminiGrammarLessonGenerator(apiKey = null)
        val result = gemini.generate(sampleGrammar, 10)
        assertTrue("Must fail when api key is null", result.isFailure)
        assertTrue("Error message should mention API key", result.exceptionOrNull()?.message?.contains("API key") == true)
    }
    @Test
    fun `generator rejects missing, null, or non-string grammarId in response`() {
        val gemini = GeminiGrammarLessonGenerator(apiKey = "dummy")

        // 1. Missing grammarId
        val jsonWithoutId = """{"enrichment": {"summary": "s", "formation": "f"}, "exercises": []}"""
        val ex1 = runCatching { gemini.parseResponse(sampleGrammar, jsonWithoutId) }.exceptionOrNull()
        org.junit.Assert.assertNotNull(ex1)
        assertTrue(ex1?.message?.contains("missing required string 'grammarId'") == true)

        // 2. Explicit null grammarId
        val jsonWithNullId = """{"grammarId": null, "enrichment": {"summary": "s", "formation": "f"}, "exercises": []}"""
        val ex2 = runCatching { gemini.parseResponse(sampleGrammar, jsonWithNullId) }.exceptionOrNull()
        org.junit.Assert.assertNotNull(ex2)
        assertTrue(ex2?.message?.contains("missing required string 'grammarId'") == true)

        // 3. Non-string integer grammarId
        val jsonWithIntId = """{"grammarId": 123, "enrichment": {"summary": "s", "formation": "f"}, "exercises": []}"""
        val ex3 = runCatching { gemini.parseResponse(sampleGrammar, jsonWithIntId) }.exceptionOrNull()
        org.junit.Assert.assertNotNull(ex3)
        assertTrue(ex3?.message?.contains("missing required string 'grammarId'") == true)

        // 4. Blank string grammarId
        val jsonWithBlankId = """{"grammarId": "   ", "enrichment": {"summary": "s", "formation": "f"}, "exercises": []}"""
        val ex4 = runCatching { gemini.parseResponse(sampleGrammar, jsonWithBlankId) }.exceptionOrNull()
        org.junit.Assert.assertNotNull(ex4)
        assertTrue(ex4?.message?.contains("blank 'grammarId'") == true)
    }
    @Test
    fun `generation error formatter returns bounded actionable messages`() {
        assertEquals(
            "API key Gemini ditolak. Periksa API key.",
            formatGenerationError(GeminiApiException(403)),
        )
        assertEquals(
            "Koneksi timeout. Periksa internet dan coba lagi.",
            formatGenerationError(SocketTimeoutException()),
        )
        assertEquals(
            "Respons Gemini tidak sesuai format latihan. Coba lagi.",
            formatGenerationError(IllegalArgumentException("""raw provider JSON: {"message":"secret"}""")),
        )
    }

}
