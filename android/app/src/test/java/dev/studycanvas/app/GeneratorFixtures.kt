package dev.studycanvas.app

import dev.studycanvas.app.generator.LexiconRepository
import dev.studycanvas.app.generator.TemplateSentenceEngine
import dev.studycanvas.app.grammar.GrammarJsonDataSource
import dev.studycanvas.app.grammar.LocalGrammarContentRepository
import dev.studycanvas.app.tutor.DeterministicGrammarLessonGenerator
import java.io.File

object GeneratorFixtures {
    private fun asset(name: String) = File("src/main/assets/content/${name}_n5.json").readText()
    val grammar by lazy { LocalGrammarContentRepository(GrammarJsonDataSource().parse(asset("grammar"))) }
    val lexicon by lazy { LexiconRepository(asset("vocabulary"), asset("grammar_templates")) }
    val generator by lazy { DeterministicGrammarLessonGenerator(TemplateSentenceEngine(lexicon)) }
}
