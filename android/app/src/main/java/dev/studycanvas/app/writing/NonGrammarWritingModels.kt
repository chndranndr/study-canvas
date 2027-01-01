package dev.studycanvas.app.writing

enum class KanaType {
    HIRAGANA,
    KATAKANA,
}

enum class WritingScript {
    HIRAGANA,
    KATAKANA,
    KANJI,
}

enum class KanaCategory {
    GOJUON,
    DAKUTEN,
    HANDAKUTEN,
    YOON,
    CONFUSABLE,
}

data class KanaCharacter(
    val character: String,
    val romaji: String,
    val type: KanaType,
    val row: String = "",
    val rowLabel: String = "",
    val category: KanaCategory = KanaCategory.GOJUON,
    val strokeCount: Int = 0,
    val strokes: List<String> = emptyList(),
    val components: List<String> = emptyList(),
    val confusables: List<String> = emptyList(),
)

data class ConfusableGroup(
    val id: String,
    val type: KanaType,
    val title: String,
    val tip: String,
    val characters: List<String>,
)

data class VocabularyEntry(
    val id: String,
    val word: String,
    val reading: String,
    val meaningEn: String,
    val level: String = "N5",
    val kanaVariants: List<String> = emptyList(),
)

data class KanjiEntry(
    val id: String,
    val kanji: String,
    val onyomi: String,
    val kunyomi: String,
    val meaningEn: String,
    val strokeCount: Int = 0,
    val level: String = "N5",
    val groupId: String = "",
    val groupName: String = "",
    val strokes: List<String> = emptyList(),
)

data class WritingPracticePrompt(
    val id: String,
    val category: String,
    val promptEn: String,
    val hint: String = "",
    val acceptedAnswers: List<String>,
)

/**
 * A single glyph box inside a character (1 component for normal Kana/Kanji,
 * 2 components for Yōon digraphs like きゃ = [き, ゃ]).
 */
data class WritingGlyphComponent(
    val glyph: String,
    val strokes: List<String>,
    val isSmall: Boolean = false,
)

/**
 * Unified character writing specification shared across Hiragana, Katakana, and Kanji.
 */
data class WritingCharacter(
    val id: String,
    val script: WritingScript,
    val character: String,
    val primaryPrompt: String,
    val secondaryInfo: String,
    val groupId: String,
    val groupTitle: String,
    val strokeCount: Int,
    val components: List<WritingGlyphComponent>,
    val confusables: List<String> = emptyList(),
    val tip: String = "",
)

/**
 * One topic = one character writing canvas (e.g. あ行, が行, きゃ行, シ/ツ/ソ/ン, or Kanji N5 set).
 */
data class WritingGroup(
    val id: String,
    val script: WritingScript,
    val categoryLabel: String,
    val title: String,
    val subtitle: String,
    val tip: String = "",
    val characters: List<WritingCharacter>,
)
