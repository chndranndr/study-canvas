package dev.studycanvas.app.writing

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

interface KanaContentRepository {
    fun getHiragana(): List<KanaCharacter>
    fun getKatakana(): List<KanaCharacter>
    fun getPracticePrompts(type: KanaType): List<WritingPracticePrompt>
    fun getAllCharacters(type: KanaType): List<KanaCharacter> =
        if (type == KanaType.HIRAGANA) getHiragana() else getKatakana()
    fun getConfusableGroups(type: KanaType): List<ConfusableGroup> = emptyList()
    fun getWritingGroups(type: KanaType): List<WritingGroup> = emptyList()
    fun getWritingGroupById(groupId: String): WritingGroup? =
        (getWritingGroups(KanaType.HIRAGANA) + getWritingGroups(KanaType.KATAKANA))
            .firstOrNull { it.id == groupId }
}

data class ParsedKanaDataset(
    val hiragana: List<KanaCharacter>,
    val hiraganaDakuten: List<KanaCharacter>,
    val hiraganaYoon: List<KanaCharacter>,
    val katakana: List<KanaCharacter>,
    val katakanaDakuten: List<KanaCharacter>,
    val katakanaYoon: List<KanaCharacter>,
    val smallKanaStrokes: Map<String, List<String>>,
    val confusableGroups: List<ConfusableGroup>,
)

class KanaJsonDataSource {
    fun loadFromAssets(
        context: Context,
        assetPath: String = "content/kana.json",
    ): ParsedKanaDataset {
        val jsonString = context.assets.open(assetPath).bufferedReader().use { it.readText() }
        return parseDataset(jsonString)
    }

    fun parse(jsonString: String): Pair<List<KanaCharacter>, List<KanaCharacter>> {
        val dataset = parseDataset(jsonString)
        return Pair(dataset.hiragana, dataset.katakana)
    }

    fun parseDataset(jsonString: String): ParsedKanaDataset {
        val root = JSONObject(jsonString)
        val hiraganaArray = root.optJSONArray("hiragana")
            ?: throw IllegalArgumentException("Missing 'hiragana' array")
        val katakanaArray = root.optJSONArray("katakana")
            ?: throw IllegalArgumentException("Missing 'katakana' array")

        val hiragana = parseCharArray(hiraganaArray, KanaType.HIRAGANA, KanaCategory.GOJUON)
        val hiraganaDakuten = root.optJSONArray("hiragana_dakuten")
            ?.let { parseCharArray(it, KanaType.HIRAGANA, KanaCategory.DAKUTEN) }
            ?: emptyList()
        val hiraganaYoon = root.optJSONArray("hiragana_yoon")
            ?.let { parseCharArray(it, KanaType.HIRAGANA, KanaCategory.YOON) }
            ?: emptyList()

        val katakana = parseCharArray(katakanaArray, KanaType.KATAKANA, KanaCategory.GOJUON)
        val katakanaDakuten = root.optJSONArray("katakana_dakuten")
            ?.let { parseCharArray(it, KanaType.KATAKANA, KanaCategory.DAKUTEN) }
            ?: emptyList()
        val katakanaYoon = root.optJSONArray("katakana_yoon")
            ?.let { parseCharArray(it, KanaType.KATAKANA, KanaCategory.YOON) }
            ?: emptyList()

        val smallKanaStrokes = mutableMapOf<String, List<String>>()
        val smallObj = root.optJSONObject("small_kana_strokes")
        if (smallObj != null) {
            val keys = smallObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                smallKanaStrokes[key] = parseStringList(smallObj.optJSONArray(key))
            }
        }

        val confusables = mutableListOf<ConfusableGroup>()
        val confObj = root.optJSONObject("confusable_groups")
        if (confObj != null) {
            confObj.optJSONArray("hiragana")?.let { arr ->
                confusables += parseConfusables(arr, KanaType.HIRAGANA)
            }
            confObj.optJSONArray("katakana")?.let { arr ->
                confusables += parseConfusables(arr, KanaType.KATAKANA)
            }
        }

        return ParsedKanaDataset(
            hiragana = hiragana,
            hiraganaDakuten = hiraganaDakuten,
            hiraganaYoon = hiraganaYoon,
            katakana = katakana,
            katakanaDakuten = katakanaDakuten,
            katakanaYoon = katakanaYoon,
            smallKanaStrokes = smallKanaStrokes,
            confusableGroups = confusables,
        )
    }

    private fun parseCharArray(
        array: JSONArray,
        type: KanaType,
        defaultCategory: KanaCategory,
    ): List<KanaCharacter> {
        val result = mutableListOf<KanaCharacter>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val category = when (obj.optString("category").lowercase()) {
                "gojuon" -> KanaCategory.GOJUON
                "dakuten" -> KanaCategory.DAKUTEN
                "handakuten" -> KanaCategory.HANDAKUTEN
                "yoon" -> KanaCategory.YOON
                else -> defaultCategory
            }
            val strokes = parseStringList(obj.optJSONArray("strokes"))
            result.add(
                KanaCharacter(
                    character = obj.getString("character"),
                    romaji = obj.getString("romaji"),
                    type = type,
                    row = obj.optString("row", ""),
                    rowLabel = obj.optString("row_label", ""),
                    category = category,
                    strokeCount = obj.optInt("stroke_count", strokes.size),
                    strokes = strokes,
                    components = parseStringList(obj.optJSONArray("components")),
                    confusables = parseStringList(obj.optJSONArray("confusables")),
                ),
            )
        }
        return result
    }

    private fun parseConfusables(array: JSONArray, type: KanaType): List<ConfusableGroup> {
        val result = mutableListOf<ConfusableGroup>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                ConfusableGroup(
                    id = obj.getString("id"),
                    type = type,
                    title = obj.getString("title"),
                    tip = obj.optString("tip", ""),
                    characters = parseStringList(obj.optJSONArray("characters")),
                ),
            )
        }
        return result
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            list.add(array.getString(i))
        }
        return list
    }
}

class JsonKanaWritingRepository(
    private val hiraganaList: List<KanaCharacter>,
    private val katakanaList: List<KanaCharacter>,
    private val hiraganaDakuten: List<KanaCharacter> = emptyList(),
    private val hiraganaYoon: List<KanaCharacter> = emptyList(),
    private val katakanaDakuten: List<KanaCharacter> = emptyList(),
    private val katakanaYoon: List<KanaCharacter> = emptyList(),
    private val smallKanaStrokes: Map<String, List<String>> = emptyMap(),
    private val confusableGroups: List<ConfusableGroup> = emptyList(),
) : KanaContentRepository {

    private val strokeLookup: Map<String, List<String>> by lazy {
        buildMap {
            (hiraganaList + hiraganaDakuten + katakanaList + katakanaDakuten).forEach { char ->
                if (char.strokes.isNotEmpty()) put(char.character, char.strokes)
            }
            putAll(smallKanaStrokes)
        }
    }

    override fun getHiragana(): List<KanaCharacter> = hiraganaList

    override fun getKatakana(): List<KanaCharacter> = katakanaList

    override fun getAllCharacters(type: KanaType): List<KanaCharacter> =
        if (type == KanaType.HIRAGANA) {
            hiraganaList + hiraganaDakuten + hiraganaYoon
        } else {
            katakanaList + katakanaDakuten + katakanaYoon
        }

    override fun getConfusableGroups(type: KanaType): List<ConfusableGroup> =
        confusableGroups.filter { it.type == type }

    override fun getPracticePrompts(type: KanaType): List<WritingPracticePrompt> {
        val list = if (type == KanaType.HIRAGANA) hiraganaList else katakanaList
        val typeName = if (type == KanaType.HIRAGANA) "Hiragana" else "Katakana"

        return list.map { char ->
            WritingPracticePrompt(
                id = "${type.name.lowercase()}-${char.romaji}",
                category = typeName,
                promptEn = "Write $typeName character for \"${char.romaji}\"",
                hint = "Romaji: ${char.romaji}",
                acceptedAnswers = listOf(char.character),
            )
        }
    }

    override fun getWritingGroups(type: KanaType): List<WritingGroup> {
        val script = if (type == KanaType.HIRAGANA) WritingScript.HIRAGANA else WritingScript.KATAKANA
        val prefix = type.name.lowercase()
        val gojuon = if (type == KanaType.HIRAGANA) hiraganaList else katakanaList
        val dakuten = if (type == KanaType.HIRAGANA) hiraganaDakuten else katakanaDakuten
        val yoon = if (type == KanaType.HIRAGANA) hiraganaYoon else katakanaYoon
        val allByGlyph = (gojuon + dakuten + yoon).associateBy { it.character }

        val groups = mutableListOf<WritingGroup>()

        fun appendRowGroups(chars: List<KanaCharacter>, categoryLabel: String) {
            val grouped = linkedMapOf<String, MutableList<KanaCharacter>>()
            chars.forEach { ch ->
                val rowKey = ch.row.ifBlank { "other" }
                grouped.getOrPut(rowKey) { mutableListOf() }.add(ch)
            }
            grouped.forEach { (rowKey, rowChars) ->
                val groupId = "kana:$prefix:$rowKey"
                val title = rowChars.first().rowLabel.ifBlank { rowKey }
                val subtitle = rowChars.joinToString(" · ") { "${it.character} (${it.romaji})" }
                groups.add(
                    WritingGroup(
                        id = groupId,
                        script = script,
                        categoryLabel = categoryLabel,
                        title = title,
                        subtitle = subtitle,
                        characters = rowChars.map { toWritingCharacter(it, groupId, title) },
                    ),
                )
            }
        }

        appendRowGroups(gojuon, "Gojūon")
        appendRowGroups(dakuten.filter { it.category == KanaCategory.DAKUTEN }, "Dakuten")
        appendRowGroups(dakuten.filter { it.category == KanaCategory.HANDAKUTEN }, "Handakuten")
        appendRowGroups(yoon, "Yōon")

        getConfusableGroups(type).forEach { conf ->
            val groupId = "kana:${conf.id}"
            val chars = conf.characters.mapNotNull { glyph ->
                allByGlyph[glyph]?.let { toWritingCharacter(it, groupId, conf.title, conf.tip) }
            }
            if (chars.isNotEmpty()) {
                groups.add(
                    WritingGroup(
                        id = groupId,
                        script = script,
                        categoryLabel = "Confusables",
                        title = conf.title,
                        subtitle = conf.tip,
                        tip = conf.tip,
                        characters = chars,
                    ),
                )
            }
        }

        return groups
    }

    private fun toWritingCharacter(
        char: KanaCharacter,
        groupId: String,
        groupTitle: String,
        tip: String = "",
    ): WritingCharacter {
        val script = if (char.type == KanaType.HIRAGANA) WritingScript.HIRAGANA else WritingScript.KATAKANA
        val components = if (char.components.isNotEmpty()) {
            char.components.mapIndexed { index, glyph ->
                WritingGlyphComponent(
                    glyph = glyph,
                    strokes = strokeLookup[glyph].orEmpty(),
                    isSmall = index > 0,
                )
            }
        } else {
            val strokes = char.strokes.ifEmpty { strokeLookup[char.character].orEmpty() }
            listOf(WritingGlyphComponent(glyph = char.character, strokes = strokes))
        }
        val strokeTotal = if (char.strokeCount > 0) char.strokeCount else components.sumOf { it.strokes.size }
        val scriptLabel = if (char.type == KanaType.HIRAGANA) "Hiragana" else "Katakana"
        return WritingCharacter(
            id = "${char.type.name.lowercase()}-${char.romaji}-${char.character}",
            script = script,
            character = char.character,
            primaryPrompt = char.romaji,
            secondaryInfo = "$scriptLabel · $strokeTotal strokes",
            groupId = groupId,
            groupTitle = groupTitle,
            strokeCount = strokeTotal,
            components = components,
            confusables = char.confusables,
            tip = tip,
        )
    }

    companion object {
        fun fromAssets(
            context: Context,
            assetPath: String = "content/kana.json",
            dataSource: KanaJsonDataSource = KanaJsonDataSource(),
        ): JsonKanaWritingRepository {
            val ds = dataSource.loadFromAssets(context, assetPath)
            return fromDataset(ds)
        }

        fun fromJson(
            jsonString: String,
            dataSource: KanaJsonDataSource = KanaJsonDataSource(),
        ): JsonKanaWritingRepository {
            val ds = dataSource.parseDataset(jsonString)
            return fromDataset(ds)
        }

        private fun fromDataset(ds: ParsedKanaDataset): JsonKanaWritingRepository =
            JsonKanaWritingRepository(
                hiraganaList = ds.hiragana,
                katakanaList = ds.katakana,
                hiraganaDakuten = ds.hiraganaDakuten,
                hiraganaYoon = ds.hiraganaYoon,
                katakanaDakuten = ds.katakanaDakuten,
                katakanaYoon = ds.katakanaYoon,
                smallKanaStrokes = ds.smallKanaStrokes,
                confusableGroups = ds.confusableGroups,
            )
    }
}

/**
 * Backward compatibility alias for bundled kana repository.
 */
typealias BundledKanaWritingRepository = JsonKanaWritingRepository
