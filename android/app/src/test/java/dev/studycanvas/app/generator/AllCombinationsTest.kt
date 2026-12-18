package dev.studycanvas.app.generator

import dev.studycanvas.app.GeneratorFixtures
import dev.studycanvas.app.checker.AnswerNormalizer
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.grammar.FuriganaUtils
import dev.studycanvas.app.tutor.GeneratedGrammarExercise
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AllCombinationsTest {
    private val lexicon = GeneratorFixtures.lexicon
    private val checker = DeterministicAnswerChecker()
    private val pureKana = Regex("[ぁ-ゖァ-ヶー、。？！]+")
    private val japanese = Regex("[ぁ-ゖァ-ヶー一-龯々、。？！]+")
    private val article = Regex("""\b(a|an) ([a-z]+)""", RegexOption.IGNORE_CASE)

    // Enumerate the Cartesian product independently of the runtime's shuffled traversal.
    private fun combinations(frame: SentenceTemplate): List<List<Lexeme>> =
        frame.slots.values.fold(listOf(emptyList())) { rows: List<List<Lexeme>>, tag ->
            rows.flatMap { row -> lexicon.groups.getValue(tag).map { row + it } }
        }

    private fun checkSentence(id: String, row: List<Lexeme>, ex: GeneratedGrammarExercise) {
        val prompt = ex.promptEn
        val written = ex.acceptedAnswers.first()
        val reading = ex.hints.readingFallback
        assertTrue(prompt, prompt.first().isUpperCase() && prompt.last() in ".?")
        assertFalse(prompt, prompt.contains(Regex("[{};～]|--|  |counter for")))
        for (match in article.findAll(prompt)) {
            val (actual, noun) = match.destructured
            val expected = if (noun.first() in "aeiou" && !noun.startsWith("uni")) "an" else "a"
            assertEquals(prompt, expected, actual.lowercase())
        }
        assertEquals(row.joinToString(" · ") { "${it.word} (${it.surface.kana}) — ${it.base}" }, ex.hints.vocabulary)
        assertTrue(written, written.any { it in '一'..'龯' })
        assertTrue(reading, pureKana.matches(reading) && reading in ex.acceptedAnswers)
        assertEquals(ex.acceptedAnswers.size, ex.acceptedAnswers.distinct().size)
        for (answer in ex.acceptedAnswers) {
            assertTrue(answer, japanese.matches(answer))
            assertTrue(checker.check(listOf(answer), ex.acceptedAnswers).correct)
        }
        val a = row.first().word
        val b = row[1].word
        when (id) {
            "5" -> assertTrue(written, written.endsWith("はよかったです。"))
            "18" -> assertTrue(a != b && row.all { "contrast_food" in it.tags })
            "22" -> assertTrue(prompt, prompt.contains(row.first().gloss.getValue("path")))
            "27" -> assertNotEquals("駅", b)
            "29" -> assertTrue(prompt, b in setOf("昨日", "一昨日", "今朝", "昨夜"))
            "31" -> assertTrue(prompt, b in setOf("本", "新聞", "雑誌", "辞書") && a != b)
            "33" -> {
                assertTrue(written, written.contains("${b}時ごろ"))
                assertTrue(reading, reading.contains(row[1].surface.kana + "じごろ"))
                assertTrue(ex.acceptedAnswers.any { it.contains("時ぐらいに") })
            }
            "42" -> assertTrue(prompt, a in setOf("今晩", "明日", "明後日", "来週"))
            "44", "45" -> {
                val allowed = when (b) {
                    "持つ" -> "本 辞書 傘 カメラ かばん ノート 雑誌 財布 地図 ギター"
                    "借りる" -> "本 辞書 時計 傘 カメラ かばん ペン 地図 鉛筆 ギター スプーン"
                    "使う" -> "辞書 時計 傘 カメラ かばん ペン ノート 地図 鉛筆 スプーン"
                    else -> null
                }
                if (allowed != null) assertTrue(prompt, a in allowed.split(" "))
            }
            "51" -> assertTrue(prompt, b in setOf("コーヒー", "お茶", "紅茶"))
            "65", "66" -> {
                val item = row.last().word
                assertTrue(prompt, a != b && written.contains(a + item) && written.contains(b + item))
            }
            "70" -> assertTrue(prompt, prompt.endsWith("can ${row[1].gloss.getValue("skill")}."))
        }
    }

    @Test
    fun auditEveryReachableBindingAndVariant() = runBlocking {
        val report = File(System.getProperty("studyCanvas.auditDir", "build/reports/n5-audit"))
        report.mkdirs()
        val summary = mutableListOf("lesson\tproduct\texcluded\temitted\taccepted_answers\tsha256")
        val lines = mutableListOf<String>()
        for (grammar in GeneratorFixtures.grammar.getLessons()) {
            val frame = lexicon.catalog.getValue(grammar.id)
            val all = combinations(frame)
            val examples = grammar.examples.map { AnswerNormalizer.normalize(FuriganaUtils.stripFurigana(it.jp)) }
            val expected = all.filter { row ->
                row.distinct().size == row.size && (frame.slots["b"] != "object_action" ||
                    row[0].tags.any { it in row[1].objects })
            }.associateBy { row -> row.joinToString("|") { it.word } }.toMutableMap()
            val prompts = mutableSetOf<String>()
            val accepted = mutableSetOf<String>()
            val reviewed = mutableListOf<String>()
            var answers = 0
            var previous = emptySet<String>()
            // Stop at the first wrap. A short final block must continue from the start.
            val order = mutableListOf<String>()
            for (ordinal in 0..all.size / 10) {
                val batch = GeneratorFixtures.generator.generate(grammar, 10, ordinal.toLong()).getOrThrow()
                assertEquals(10, batch.exercises.size)
                val keys = batch.exercises.map { ex ->
                    ex.hints.vocabulary.split(" · ").joinToString("|") { it.substringBefore(" (") }
                }
                assertTrue(previous.intersect(keys.toSet()).isEmpty())
                previous = keys.toSet()
                var wrapped = false
                batch.exercises.forEachIndexed { index, ex ->
                    val key = keys[index]
                    if (key == order.firstOrNull()) wrapped = true
                    if (wrapped) {
                        assertEquals(order[(ordinal * 10 + index) % order.size], key)
                        return@forEachIndexed
                    }
                    val row = requireNotNull(expected.remove(key)) { "Unexpected binding ${grammar.id} $key" }
                    order.add(key)
                    assertTrue(prompts.add(ex.promptEn))
                    for (answer in ex.acceptedAnswers) {
                        assertTrue("Ambiguous answer in ${grammar.id}: $answer",
                            accepted.add(AnswerNormalizer.normalize(answer)))
                    }
                    assertEquals(grammar.pattern, ex.hints.pattern)
                    assertTrue(ex.acceptedAnswers.none { AnswerNormalizer.normalize(it) in examples })
                    checkSentence(grammar.id, row, ex)
                    reviewed.add(listOf(grammar.id, key, ex.promptEn, ex.acceptedAnswers.first(),
                        ex.hints.readingFallback, ex.hints.vocabulary, ex.acceptedAnswers.joinToString("|")).joinToString("\t"))
                    answers += ex.acceptedAnswers.size
                }
                if (wrapped) break
            }
            // The only valid bindings excluded because they reproduce a source example.
            val copied = when (grammar.id) {
                "27" -> mapOf("バス|学校" to "バスで学校へ行きます")
                "46" -> mapOf("父|時計" to "父から時計をもらいました", "先生|本" to "先生に本をもらいました")
                "48" -> mapOf("母|本" to "母が本をくれました")
                else -> emptyMap()
            }
            assertEquals("Unexpected exclusions in ${grammar.id}", copied.keys, expected.keys)
            assertTrue(examples.containsAll(copied.values))
            assertTrue(order.size >= 20)
            val rows = reviewed.sorted()
            lines += rows
            val digest = MessageDigest.getInstance("SHA-256").digest(rows.joinToString("\n").toByteArray())
                .joinToString("") { "%02x".format(it) }
            summary += listOf(grammar.id, all.size, all.size - rows.size, rows.size, answers, digest).joinToString("\t")
        }
        File(report, "combinations.tsv").writeText(
            "lesson\tbinding\tprompt\twritten\tkana\thint\tanswers\n" + lines.joinToString("\n", postfix = "\n"))
        File(report, "summary.tsv").writeText(summary.joinToString("\n", postfix = "\n"))
        val baseline = requireNotNull(javaClass.getResourceAsStream("/n5-audit.tsv"))
            .bufferedReader().use { it.readLines() }
        assertEquals(baseline.size, summary.size)
        summary.forEachIndexed { index, line ->
            assertEquals("Review lesson $index in ${report.path}/combinations.tsv", baseline[index], line)
        }
    }
}
