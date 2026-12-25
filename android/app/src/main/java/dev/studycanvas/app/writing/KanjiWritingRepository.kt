package dev.studycanvas.app.writing

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

interface KanjiContentRepository {
    fun getKanji(level: String = "N5"): List<KanjiEntry>
    fun getPracticePrompts(level: String = "N5"): List<WritingPracticePrompt>
    fun getWritingGroups(level: String = "N5"): List<WritingGroup> = emptyList()
    fun getWritingGroupById(groupId: String, level: String = "N5"): WritingGroup? =
        getWritingGroups(level).firstOrNull { it.id == groupId }
}

class KanjiJsonDataSource {
    fun loadFromAssets(
        context: Context,
        assetPath: String = "content/kanji_n5.json",
    ): List<KanjiEntry> {
        val jsonString = context.assets.open(assetPath).bufferedReader().use { it.readText() }
        return parse(jsonString)
    }

    fun parse(jsonString: String): List<KanjiEntry> {
        val root = JSONObject(jsonString)
        val defaultLevel = root.optString("level", "N5")
        val kanjiArray = root.optJSONArray("kanji") ?: throw IllegalArgumentException("Missing 'kanji' array")

        val list = mutableListOf<KanjiEntry>()
        for (i in 0 until kanjiArray.length()) {
            val obj = kanjiArray.getJSONObject(i)
            val strokes = parseStringList(obj.optJSONArray("strokes"))
            list.add(
                KanjiEntry(
                    id = obj.getString("id"),
                    kanji = obj.getString("kanji"),
                    onyomi = obj.optString("onyomi", ""),
                    kunyomi = obj.optString("kunyomi", ""),
                    meaningEn = obj.getString("meaning_en"),
                    strokeCount = obj.optInt("stroke_count", strokes.size),
                    level = obj.optString("level", defaultLevel),
                    groupId = obj.optString("group_id", "general"),
                    groupName = obj.optString("group_name", "General"),
                    strokes = strokes,
                ),
            )
        }
        return list
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            result.add(array.getString(i))
        }
        return result
    }
}

class JsonKanjiWritingRepository(
    private val kanjiList: List<KanjiEntry>,
) : KanjiContentRepository {

    override fun getKanji(level: String): List<KanjiEntry> =
        kanjiList.filter { it.level == level }

    override fun getPracticePrompts(level: String): List<WritingPracticePrompt> {
        return getKanji(level).map { entry ->
            WritingPracticePrompt(
                id = entry.id,
                category = "Kanji",
                promptEn = "Write Kanji for: \"${entry.meaningEn}\"",
                hint = "On: ${entry.onyomi}, Kun: ${entry.kunyomi} (${entry.strokeCount} strokes)",
                acceptedAnswers = listOf(entry.kanji),
            )
        }
    }

    override fun getWritingGroups(level: String): List<WritingGroup> {
        val entries = getKanji(level)
        val byCategory = linkedMapOf<String, MutableList<KanjiEntry>>()
        entries.forEach { entry ->
            val key = entry.groupId.ifBlank { "general" }
            byCategory.getOrPut(key) { mutableListOf() }.add(entry)
        }

        val groups = mutableListOf<WritingGroup>()
        val levelKey = level.lowercase()
        byCategory.forEach { (catId, catEntries) ->
            val catName = catEntries.first().groupName.ifBlank { catId }
            val chunks = catEntries.chunked(KANJI_PER_CANVAS)
            chunks.forEachIndexed { index, chunk ->
                val setNumber = index + 1
                val groupId = "kanji:$levelKey:$catId:set-$setNumber"
                val title = if (chunks.size > 1) "$catName · Set $setNumber" else catName
                val subtitle = chunk.joinToString(" · ") { "${it.kanji} (${it.meaningEn.substringBefore(';')})" }
                groups.add(
                    WritingGroup(
                        id = groupId,
                        script = WritingScript.KANJI,
                        categoryLabel = "$level $catName",
                        title = title,
                        subtitle = subtitle,
                        characters = chunk.map { entry ->
                            val readings = buildList {
                                if (entry.kunyomi.isNotBlank()) add("Kun: ${entry.kunyomi}")
                                if (entry.onyomi.isNotBlank()) add("On: ${entry.onyomi}")
                            }.joinToString(" · ")
                            WritingCharacter(
                                id = entry.id,
                                script = WritingScript.KANJI,
                                character = entry.kanji,
                                primaryPrompt = entry.meaningEn,
                                secondaryInfo = "$readings (${entry.strokeCount} strokes)",
                                groupId = groupId,
                                groupTitle = title,
                                strokeCount = entry.strokeCount,
                                components = listOf(
                                    WritingGlyphComponent(
                                        glyph = entry.kanji,
                                        strokes = entry.strokes,
                                    ),
                                ),
                            )
                        },
                    ),
                )
            }
        }
        return groups
    }

    companion object {
        private const val KANJI_PER_CANVAS = 6

        fun fromAssets(
            context: Context,
            assetPath: String = "content/kanji_n5.json",
            dataSource: KanjiJsonDataSource = KanjiJsonDataSource(),
        ): JsonKanjiWritingRepository {
            val list = dataSource.loadFromAssets(context, assetPath)
            return JsonKanjiWritingRepository(list)
        }

        fun fromJson(
            jsonString: String,
            dataSource: KanjiJsonDataSource = KanjiJsonDataSource(),
        ): JsonKanjiWritingRepository {
            val list = dataSource.parse(jsonString)
            return JsonKanjiWritingRepository(list)
        }
    }
}

/**
 * Backward compatibility alias.
 */
typealias BundledKanjiWritingRepository = JsonKanjiWritingRepository
