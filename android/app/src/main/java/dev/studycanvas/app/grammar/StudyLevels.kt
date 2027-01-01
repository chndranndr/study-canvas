package dev.studycanvas.app.grammar

import android.content.Context
import dev.studycanvas.app.writing.KanjiJsonDataSource
import dev.studycanvas.app.writing.JsonKanjiWritingRepository
import dev.studycanvas.app.writing.VocabularyEntry
import dev.studycanvas.app.writing.VocabularyJsonDataSource
import dev.studycanvas.app.writing.WritingGroup

object StudyLevels {
    val all = listOf("N5", "N4", "N3", "N2", "N1")
    fun defaultIfUnknown(value: String?) = value?.takeIf { it in all } ?: "N5"
}

/** A missing domain stays empty; never substitute beginner content under an advanced label. */
data class LevelPack(
    val level: String,
    val grammar: LocalGrammarContentRepository,
    val vocabulary: List<VocabularyEntry>,
    val kanjiGroups: List<WritingGroup>,
) {
    companion object {
        fun load(context: Context, level: String): LevelPack {
            val names = context.assets.list("content").orEmpty().toSet()
            return read(level) { name ->
                if (name in names) context.assets.open("content/$name").bufferedReader().use { it.readText() } else null
            }
        }

        internal fun read(level: String, readAsset: (String) -> String?): LevelPack {
            require(level in StudyLevels.all)
            val suffix = level.lowercase()
            val dataset = readAsset("grammar_$suffix.json")?.let {
                GrammarJsonDataSource().parse(it).also { data ->
                    require(data.meta.jlptLevel == level) { "Grammar pack level does not match $level" }
                }
            } ?: GrammarDataset(GrammarDatasetMeta(level, 0), emptyList())
            val words = readAsset("vocabulary_$suffix.json")?.let {
                VocabularyJsonDataSource().parse(it).also { rows ->
                    require(rows.all { row -> row.level == level && row.id.isNotBlank() && row.word.isNotBlank() &&
                        row.reading.isNotBlank() && row.meaningEn.isNotBlank() } && rows.map { row -> row.id }.toSet().size == rows.size) {
                        "Invalid vocabulary in $level"
                    }
                }
            }.orEmpty()
            val groups = readAsset("kanji_$suffix.json")?.let {
                val rows = KanjiJsonDataSource().parse(it)
                require(rows.all { row -> row.level == level && row.strokes.isNotEmpty() && row.strokes.size == row.strokeCount } &&
                    rows.map { row -> row.id }.toSet().size == rows.size) { "Invalid kanji in $level" }
                JsonKanjiWritingRepository(rows).getWritingGroups(level)
            }.orEmpty()
            return LevelPack(level, LocalGrammarContentRepository(dataset), words, groups)
        }
    }
}

/** Choices are rendered exactly as authored. Do not equate distractors by stripping their readings. */
fun GrammarQuiz.matchesChoice(choice: String): Boolean =
    choice in choices && choice == answer

fun matchesVocabulary(word: VocabularyEntry, query: String): Boolean {
    val needle = query.trim()
    return needle.isEmpty() || listOf(word.word, word.reading, word.meaningEn).any { it.contains(needle, ignoreCase = true) } ||
        word.kanaVariants.any { it.contains(needle, ignoreCase = true) }
}

fun matchesWritingGroup(group: WritingGroup, query: String): Boolean {
    val needle = query.trim()
    return needle.isEmpty() || group.characters.any { row ->
        row.character.contains(needle) || row.primaryPrompt.contains(needle, ignoreCase = true) ||
            row.secondaryInfo.contains(needle, ignoreCase = true)
    }
}
