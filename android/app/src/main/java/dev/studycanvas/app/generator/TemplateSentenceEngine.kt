package dev.studycanvas.app.generator

import dev.studycanvas.app.checker.AnswerNormalizer
import dev.studycanvas.app.grammar.FuriganaUtils
import dev.studycanvas.app.grammar.GrammarEntry
import dev.studycanvas.app.tutor.GeneratedExerciseHints
import dev.studycanvas.app.tutor.GeneratedGrammarExercise
import kotlin.random.Random
import java.util.concurrent.ConcurrentHashMap

private val token = Regex("""\{([^}:]+)(?::([a-z_]+))?\}""")
private val kana = Regex("[ぁ-ゖァ-ヶー、。？！]+")
private typealias Binding = Map<String, Lexeme>

internal object PromptRealizer {
    fun render(text: String, binding: Binding): String = token.replace(text) {
        val (key, form) = it.destructured
        val item = binding.getValue(key)
        when (form) {
            "" -> item.base
            "article" -> "${item.gloss.getValue("article")} ${item.base}"
            else -> item.gloss.getValue(form)
        }
    }.replaceFirstChar { it.uppercaseChar() }
}

class TemplateSentenceEngine(private val lexicon: LexiconRepository) {
    private val decks = ConcurrentHashMap<GrammarEntry, List<Binding>>()

    // Shift the shorter domains by one per pass through the longest domain.
    // This visits every tuple once without searching or retrying random combinations.
    private fun buildDeck(grammar: GrammarEntry, template: SentenceTemplate): List<Binding> {
        val id = grammar.id
        val examples = grammar.examples.map { AnswerNormalizer.normalize(FuriganaUtils.stripFurigana(it.jp)) }
        val anchors = template.slots.keys.filter { key -> template.japanese.first().contains("{$key}") }
        val domains = template.slots.mapValues { (_, tag) ->
            lexicon.groups.getValue(tag).shuffled(Random(id.hashCode() xor tag.hashCode()))
        }
        val keys = domains.keys.sortedByDescending { domains.getValue(it).size }
        val size = domains.values.fold(1) { acc, items -> Math.multiplyExact(acc, items.size) }
        val deck = buildList {
            for (index in 0 until size) {
                var rest = index
                val row = linkedMapOf<String, Lexeme>()
                val offset = index % domains.getValue(keys.first()).size
                for (key in keys) {
                    val domain = domains.getValue(key)
                    val shift = if (key == keys.first()) 0 else offset
                    row[key] = domain[(rest + shift) % domain.size]
                    rest /= domain.size
                }
                if (row.values.distinctBy { it.word }.size != row.size) continue
                if (template.slots["b"] == "object_action" &&
                    row.getValue("a").tags.none { it in row.getValue("b").objects }
                ) continue
                // Remove source examples before applying the ordinal so a skipped item
                // cannot push the end of one batch into the beginning of the next.
                if (examples.any { example -> anchors.all { row.getValue(it).word in example } } &&
                    template.japanese.any { pattern ->
                        answers(pattern, row).any { AnswerNormalizer.normalize(it) in examples }
                    }
                ) continue
                add(row)
            }
        }
        require(deck.size >= 20) { "Lesson $id has only ${deck.size} options" }
        return deck
    }

    private fun answers(pattern: String, binding: Binding): List<String> {
        var results = listOf("")
        var cursor = 0
        for (match in token.findAll(pattern)) {
            val literal = pattern.substring(cursor, match.range.first)
            val (name, form) = match.destructured
            val item = binding[name] ?: lexicon.words.getValue(name)
            val pair = when (form) {
                "" -> InflectedSurface(item.word, item.surface.kana)
                "hour" -> {
                    require(item.word == "時")
                    InflectedSurface("時", "じ")
                }
                else -> JapaneseConjugator.conjugate(item.surface, InflectionForm.valueOf(form.uppercase()))
            }
            val forms = listOf(pair) + pair.alternatives
            val choices = forms.flatMap { listOf(it.kanji, it.kana) } +
                if (form.isEmpty()) item.variants else emptyList()
            val unique = choices.distinct()
            results = results.flatMap { prefix -> unique.map { prefix + literal + it } }
            cursor = match.range.last + 1
        }
        return results.map { it + pattern.substring(cursor) + "。" }
    }

    fun generate(grammar: GrammarEntry, ordinal: Long): List<GeneratedGrammarExercise> {
        require(grammar.level == lexicon.level && ordinal >= 0)
        val template = lexicon.catalog.getValue(grammar.id)
        require(template.pattern == grammar.pattern) { "Stale template for ${grammar.id}" }
        val seen = mutableSetOf<String>()
        val prompts = mutableSetOf<String>()
        val deck = decks.getOrPut(grammar) { buildDeck(grammar, template) }
        val start = ((ordinal % deck.size) * 10).toInt()
        val batch = mutableListOf<GeneratedGrammarExercise>()
        for (offset in deck.indices) {
            val binding = deck[(start + offset) % deck.size]
            val surfaces = template.japanese.flatMap { answers(it, binding) }.distinct()
            val prompt = PromptRealizer.render(template.english, binding)
            if (!seen.add(AnswerNormalizer.normalize(surfaces.first())) || !prompts.add(prompt)) continue
            val reading = surfaces.first { kana.matches(it) }
            val hint = template.slots.keys.joinToString(" · ") { key ->
                val item = binding.getValue(key)
                "${item.word} (${item.surface.kana}) — ${item.base}"
            }
            batch += GeneratedGrammarExercise(
                "${grammar.id}-$ordinal-$offset", prompt,
                GeneratedExerciseHints(hint, grammar.pattern, reading), surfaces,
            )
            if (batch.size == 10) return batch
        }
        error("Not enough distinct sentences for ${grammar.id}")
    }
}
