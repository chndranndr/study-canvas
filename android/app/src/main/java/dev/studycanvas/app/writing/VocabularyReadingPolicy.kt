package dev.studycanvas.app.writing

import android.content.Context
import dev.studycanvas.app.grammar.StudyLevels

sealed interface ReadingTask {
    data class Check(val sense: String, val readings: List<String>) : ReadingTask
    data class Recall(val kanaSpelling: Boolean) : ReadingTask
}

/** Cross-level homographs must be resolved before search/filtering. Conservative when dictionary glosses differ. */
class VocabularyReadingPolicy private constructor(private val ambiguous: Map<String, List<VocabularyEntry>>) {
    fun task(word: VocabularyEntry): ReadingTask {
        if (word.word.none { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
            return ReadingTask.Recall(kanaSpelling = true)
        }
        val siblings = ambiguous[word.word].orEmpty()
        if (siblings.any { !it.meaningEn.trim().equals(word.meaningEn.trim(), ignoreCase = true) }) {
            return ReadingTask.Recall(kanaSpelling = false)
        }
        val readings = (listOf(word) + siblings).flatMap { listOf(it.reading) + it.kanaVariants }.distinct()
        return ReadingTask.Check(word.meaningEn, readings)
    }

    companion object {
        fun fromWords(words: List<VocabularyEntry>) =
            VocabularyReadingPolicy(words.groupBy { it.word }.filterValues { it.size > 1 })

        @Volatile private var cached: VocabularyReadingPolicy? = null
        /** Called from an IO dispatcher, only when the vocabulary shelf is opened. */
        fun fromBundled(context: Context): VocabularyReadingPolicy = cached ?: synchronized(this) {
            cached ?: run {
                val names = context.assets.list("content").orEmpty().toSet()
                val source = VocabularyJsonDataSource()
                fromWords(StudyLevels.all.flatMap { level ->
                    val name = "vocabulary_${level.lowercase()}.json"
                    if (name in names) source.loadFromAssets(context, "content/$name") else emptyList()
                })
            }.also { cached = it }
        }
    }
}
