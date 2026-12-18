package dev.studycanvas.app.generator

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class Lexeme(
    val surface: LexemeSurface,
    val tags: Set<String>,
    val gloss: Map<String, String>,
    val variants: List<String>,
    val objects: Set<String>,
) {
    val word get() = surface.kanji
    val base get() = gloss.getValue("base")
}

internal data class SentenceTemplate(
    val pattern: String,
    val slots: Map<String, String>,
    val japanese: List<String>,
    val english: String,
)

private fun JSONArray.strings() = List(length()) { getString(it) }
private fun JSONObject.fields() = keys().asSequence().toList().sorted().associateWith { getString(it) }

class LexiconRepository(vocabulary: String, templates: String) {
    private val pack = JSONObject(templates)
    val level = pack.getString("level")
    internal val words: Map<String, Lexeme>
    internal val groups: Map<String, List<Lexeme>>
    internal val catalog: Map<String, SentenceTemplate>

    init {
        val data = JSONObject(vocabulary)
        require(data.getString("level") == level)
        val rows = data.getJSONArray("vocabulary")
        words = buildMap {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                if (!row.getBoolean("usableInTemplates")) continue
                require(row.getString("level") == level)
                val word = row.getString("word")
                val item = Lexeme(
                    LexemeSurface(word, row.getString("reading"), row.getString("inflectionClass")),
                    row.getJSONArray("semanticTags").strings().toSet(),
                    row.getJSONObject("glossEn").fields(),
                    row.getJSONArray("kanaVariants").strings(),
                    row.optJSONObject("verbFrame")?.getJSONArray("allowedObjectTags")?.strings().orEmpty().toSet(),
                )
                require(item.tags.isNotEmpty() && item.base.isNotBlank() && put(word, item) == null)
            }
        }
        groups = words.values.flatMap { item -> item.tags.map { it to item } }.groupBy({ it.first }, { it.second })
        val entries = pack.getJSONArray("templates")
        catalog = buildMap {
            for (i in 0 until entries.length()) {
                val row = entries.getJSONObject(i)
                val template = SentenceTemplate(
                    row.getString("pattern"), row.getJSONObject("slots").fields(),
                    listOf(row.getString("japanese")) + row.getJSONArray("variants").strings(),
                    row.getString("english"),
                )
                require(put(row.getString("lessonId"), template) == null)
            }
        }
    }

    companion object {
        fun fromAssets(context: Context, level: String = "n5"): LexiconRepository {
            fun load(name: String) = context.assets.open("content/${name}_$level.json")
                .bufferedReader().use { it.readText() }
            return LexiconRepository(load("vocabulary"), load("grammar_templates"))
        }
    }
}
