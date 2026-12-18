package dev.studycanvas.app.generator

import dev.studycanvas.app.GeneratorFixtures
import dev.studycanvas.app.canvas.*
import dev.studycanvas.app.checker.AnswerNormalizer
import dev.studycanvas.app.checker.DeterministicAnswerChecker
import dev.studycanvas.app.grammar.FuriganaUtils
import dev.studycanvas.app.tutor.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class JapaneseConjugatorVerificationTest {
    @Test
    fun everyEligibleInflectionHasJapaneseSurfaces() {
        for (entry in GeneratorFixtures.lexicon.words.values) {
            val word = entry.surface
            val forms = when {
                word.inflectionClass.startsWith("godan") ||
                    word.inflectionClass in setOf("suru_noun", "kuru_verb", "suru_verb", "ichidan") ->
                    JapaneseConjugator.verbForms
                word.inflectionClass in setOf("i_adj", "i_adj_ii", "na_adj", "noun") -> JapaneseConjugator.nominalForms
                else -> continue
            }
            for (form in forms) {
                val pair = JapaneseConjugator.conjugate(word, form)
                for (value in listOf(pair) + pair.alternatives) {
                    assertTrue("$word $form", value.kanji.matches(Regex("[ぁ-ゖァ-ヶー一-龯々]+")))
                    assertTrue("$word $form", value.kana.matches(Regex("[ぁ-ゖァ-ヶー]+")))
                }
            }
        }
    }

    @Test
    fun morphologicalOracle() {
        val cases = """
            買う かう godan_u TE 買って かって
            買う かう godan_u NAI 買わない かわない
            書く かく godan_ku TE 書いて かいて
            泳ぐ およぐ godan_gu TE 泳いで およいで
            話す はなす godan_su TE 話して はなして
            待つ まつ godan_tsu TE 待って まって
            死ぬ しぬ godan_nu TE 死んで しんで
            遊ぶ あそぶ godan_bu TE 遊んで あそんで
            読む よむ godan_mu TA 読んだ よんだ
            帰る かえる godan_ru TE 帰って かえって
            食べる たべる ichidan POTENTIAL 食べられる たべられる
            行く いく godan_iku TE 行って いって
            ある ある godan_aru NAI ない ない
            問う とう godan_tou TE 問うて とうて
            する する suru_verb POTENTIAL できる できる
            勉強 べんきょう suru_noun TE 勉強して べんきょうして
            来る くる kuru_verb MASU_AFF 来ます きます
            来る くる kuru_verb POTENTIAL 来られる こられる
            来る くる kuru_verb TE 来て きて
            高い たかい i_adj PAST 高かったです たかかったです
            いい いい i_adj_ii NAI よくない よくない
            いい いい i_adj_ii TA よかった よかった
            静か しずか na_adj ADVERB 静かに しずかに
            きれい きれい na_adj ATTRIBUTIVE きれいな きれいな
            嫌い きらい na_adj ATTRIBUTIVE 嫌いな きらいな
            有名 ゆうめい na_adj ATTRIBUTIVE 有名な ゆうめいな
            学生 がくせい noun PAST 学生でした がくせいでした
        """.trimIndent()
        for (line in cases.lines()) {
            val fields = line.split(" ")
            val surface = LexemeSurface(fields[0], fields[1], fields[2])
            val actual = JapaneseConjugator.conjugate(surface, InflectionForm.valueOf(fields[3]))
            assertEquals(line, fields[4], actual.kanji)
            assertEquals(line, fields[5], actual.kana)
        }
    }
}

class TemplateSatisfiabilityTest {
    @Test
    fun everyLessonHasEnoughEligibleBindings() {
        val data = GeneratorFixtures.lexicon
        assertEquals(72, data.catalog.size)
        for (lesson in GeneratorFixtures.grammar.getLessons()) {
            val frame = data.catalog.getValue(lesson.id)
            assertEquals(lesson.pattern, frame.pattern)
            val sizes = frame.slots.values.map { data.groups.getValue(it).size }
            assertTrue(sizes.all { it > 0 })
            assertTrue(sizes.reduce(Int::times) >= 20)
        }
    }
}

class ExhaustiveGeneratorVerificationTest {
    @Test
    fun allLessonsRoundTripAcrossFiveOrdinals() = runBlocking {
        val grammar = GeneratorFixtures.grammar
        val generator = GeneratorFixtures.generator
        val storage = FakeGeneratedLessonDao()
        val repository = LocalCanvasRepository(FakeLessonDao(), grammar, storage)
        val checker = DeterministicAnswerChecker()
        var total = 0
        var maximum = 0L
        for (lesson in grammar.getLessons()) {
            val examples = lesson.examples.map { AnswerNormalizer.normalize(FuriganaUtils.stripFurigana(it.jp)) }
            var previous = emptySet<String>()
            var previousIds = emptySet<String>()
            for (ordinal in 0L..4L) {
                val start = System.nanoTime()
                val generated = generator.generate(lesson, 10, ordinal).getOrThrow()
                maximum = maxOf(maximum, System.nanoTime() - start)
                GeneratedLessonValidator.validate(lesson, generated).getOrThrow()
                repository.generateAndSaveLesson(lesson.id, generator).getOrThrow()
                val restored = repository.loadLesson(lesson.id).elements.mapNotNull { it.content as? CanvasElementContent.Exercise }
                assertEquals(10, restored.size)
                assertEquals(generated.exercises.map { it.acceptedAnswers }, restored.map { it.acceptedAnswers })
                assertEquals(generated.exercises.map { it.promptEn }, restored.map { it.prompt })
                val primary = restored.map { AnswerNormalizer.normalize(it.acceptedAnswers.first()) }.toSet()
                val ids = restored.map { requireNotNull(it.exerciseInstanceId) }.toSet()
                assertEquals(10, primary.size)
                assertEquals(10, ids.size)
                assertEquals(10, restored.map { it.prompt }.distinct().size)
                assertTrue("Overlap ${lesson.id}/$ordinal", primary.intersect(previous).isEmpty())
                assertTrue(ids.intersect(previousIds).isEmpty())
                previous = primary
                previousIds = ids
                for (exercise in restored) {
                    val answers = exercise.acceptedAnswers
                    assertFalse(AnswerNormalizer.normalize(answers.first()) in examples)
                    assertEquals(lesson.pattern, exercise.hint2Pola)
                    assertTrue(exercise.hint3Romaji in answers)
                    assertTrue(exercise.hint3Romaji.matches(Regex("[ぁ-ゖァ-ヶー、。？！]+")))
                    assertFalse(exercise.prompt.contains(Regex("[{};～]|--|counter for")))
                    for (answer in answers) {
                        assertFalse(answer.contains(Regex("[{}()]")))
                        assertTrue(checker.check(listOf(answer), answers).correct)
                    }
                    total++
                }
            }
        }
        assertEquals(3600, total)
        println("Verified $total exercises, maximum generation time ${maximum / 1_000_000.0} ms")
    }
}
