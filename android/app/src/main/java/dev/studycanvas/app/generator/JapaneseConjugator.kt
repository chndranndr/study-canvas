package dev.studycanvas.app.generator

data class LexemeSurface(val kanji: String, val kana: String, val inflectionClass: String)
data class InflectedSurface(
    val kanji: String,
    val kana: String,
    val alternatives: List<InflectedSurface> = emptyList(),
)

enum class InflectionForm {
    DICT, MASU_AFF, MASU_NEG, MASU_PAST_AFF, MASU_PAST_NEG, MASU_STEM,
    TE, TA, NAI, NAKATTA, NAKUTE, NAIDE, TAI, TAI_POLITE, TAI_NEGATIVE, TAI_PAST, TAI_PAST_NEGATIVE,
    POTENTIAL, POTENTIAL_POLITE, POTENTIAL_NEGATIVE, POTENTIAL_PAST, POTENTIAL_PAST_NEGATIVE,
    VOLITIONAL, VOLITIONAL_POLITE, BA, TARA, IMPERATIVE, PROHIBITIVE,
    PASSIVE, PASSIVE_POLITE, PASSIVE_NEGATIVE, PASSIVE_PAST, PASSIVE_PAST_NEGATIVE,
    CAUSATIVE, CAUSATIVE_POLITE, CAUSATIVE_NEGATIVE, CAUSATIVE_PAST, CAUSATIVE_PAST_NEGATIVE,
    POLITE, NEGATIVE, PAST, PAST_NEGATIVE, ATTRIBUTIVE, ADVERB,
}

object JapaneseConjugator {
    fun conjugate(word: LexemeSurface, form: InflectionForm): InflectedSurface {
        val written = inflect(word.kanji, word.inflectionClass, form)
        val reading = inflect(word.kana, word.inflectionClass, form)
        val pairs = written.zip(reading) { a, b -> InflectedSurface(a, b) }
        return pairs.first().copy(alternatives = pairs.drop(1))
    }

    private fun inflect(raw: String, kind: String, form: InflectionForm): List<String> {
        if (kind in nominalClasses) return nominal(raw, kind, form)
        val word = if (kind == "suru_noun") raw + "する" else raw
        val base = word.dropLast(1)
        val stem: String
        val negativeBase: String
        val te: String
        val potential: String
        val passive: String
        val causative: String
        val volitional: String
        val imperative: String
        val conditional: String
        when (kind) {
            "suru_noun", "suru_verb" -> {
                val prefix = word.dropLast(2)
                stem = prefix + "し"
                negativeBase = stem
                te = stem + "て"
                potential = prefix + "できる"
                passive = prefix + "される"
                causative = prefix + "させる"
                volitional = prefix + "しよう"
                imperative = prefix + "しろ"
                conditional = prefix + "すれば"
            }
            "kuru_verb" -> {
                val prefix = word.dropLast(2)
                stem = prefix + if (word.endsWith("来る")) "来" else "き"
                negativeBase = prefix + if (word.endsWith("来る")) "来" else "こ"
                te = stem + "て"
                potential = negativeBase + "られる"
                passive = potential
                causative = negativeBase + "させる"
                volitional = negativeBase + "よう"
                imperative = negativeBase + "い"
                conditional = base + "れば"
            }
            "ichidan" -> {
                stem = base
                negativeBase = base
                te = base + "て"
                potential = base + "られる"
                passive = potential
                causative = base + "させる"
                volitional = base + "よう"
                imperative = base + "ろ"
                conditional = base + "れば"
            }
            else -> {
                require(kind.startsWith("godan_"))
                val index = "うくぐすつぬぶむる".indexOf(word.last())
                require(index >= 0)
                stem = base + "いきぎしちにびみり"[index]
                val a = base + "わかがさたなばまら"[index]
                negativeBase = if (kind == "godan_aru") "" else a
                te = when (kind) {
                    "godan_iku" -> base + "って"
                    "godan_tou" -> word + "て"
                    else -> base + listOf("って", "いて", "いで", "して", "って", "んで", "んで", "んで", "って")[index]
                }
                imperative = base + "えけげせてねべめれ"[index]
                conditional = imperative + "ば"
                potential = imperative + "る"
                passive = a + "れる"
                causative = a + "せる"
                volitional = base + "おこごそとのぼもろ"[index] + "う"
            }
        }
        val ta = te.dropLast(1) + if (te.endsWith("で")) "だ" else "た"
        val value = when (form) {
            InflectionForm.DICT -> word
            InflectionForm.MASU_STEM -> stem
            InflectionForm.MASU_AFF -> stem + "ます"
            InflectionForm.MASU_NEG -> stem + "ません"
            InflectionForm.MASU_PAST_AFF -> stem + "ました"
            InflectionForm.MASU_PAST_NEG -> stem + "ませんでした"
            InflectionForm.TE -> te
            InflectionForm.TA -> ta
            InflectionForm.NAI -> negativeBase + "ない"
            InflectionForm.NAKATTA -> negativeBase + "なかった"
            InflectionForm.NAKUTE -> negativeBase + "なくて"
            InflectionForm.NAIDE -> negativeBase + "ないで"
            InflectionForm.BA -> conditional
            InflectionForm.TARA -> ta + "ら"
            InflectionForm.IMPERATIVE -> imperative
            InflectionForm.PROHIBITIVE -> word + "な"
            InflectionForm.VOLITIONAL -> volitional
            InflectionForm.VOLITIONAL_POLITE -> stem + "ましょう"
            else -> {
                val derived = when (form.name.substringBefore('_')) {
                    "TAI" -> stem + "たい"
                    "POTENTIAL" -> potential
                    "PASSIVE" -> passive
                    "CAUSATIVE" -> causative
                    else -> error("Unsupported verb form $form")
                }
                val suffix = form.name.substringAfter('_', "")
                if (suffix.isEmpty()) return listOf(derived)
                if (form.name.startsWith("TAI_")) return nominal(derived, "i_adj", InflectionForm.valueOf(suffix))
                derived.dropLast(1) + when (suffix) {
                    "POLITE" -> "ます"
                    "NEGATIVE" -> "ない"
                    "PAST" -> "た"
                    "PAST_NEGATIVE" -> "なかった"
                    else -> error(suffix)
                }
            }
        }
        return listOf(value)
    }

    private val nominalClasses = setOf("i_adj", "i_adj_ii", "na_adj", "noun")
    val nominalForms = setOf(
        InflectionForm.DICT, InflectionForm.POLITE, InflectionForm.NEGATIVE,
        InflectionForm.PAST, InflectionForm.PAST_NEGATIVE, InflectionForm.ATTRIBUTIVE,
        InflectionForm.ADVERB, InflectionForm.TE, InflectionForm.BA, InflectionForm.TARA,
        InflectionForm.NAI, InflectionForm.TA, InflectionForm.NAKATTA, InflectionForm.NAKUTE,
    )

    val verbForms = InflectionForm.entries.filter { it !in nominalForms } + listOf(
        InflectionForm.DICT, InflectionForm.TE, InflectionForm.TA, InflectionForm.NAI,
        InflectionForm.NAKATTA, InflectionForm.NAKUTE, InflectionForm.BA, InflectionForm.TARA,
    )

    private fun nominal(word: String, kind: String, form: InflectionForm): List<String> {
        val i = kind.startsWith("i_adj")
        val root = if (kind == "i_adj_ii") "よ" else if (i) word.dropLast(1) else word
        val negative = root + if (i) "く" else "じゃ"
        val formal = root + if (i) "く" else "では"
        val past = root + if (i) "かった" else "だった"
        return when (form) {
            InflectionForm.DICT -> listOf(word)
            InflectionForm.POLITE -> listOf(word + "です")
            InflectionForm.NEGATIVE -> listOf(negative + "ないです", formal + "ありません",
                formal + "ないです", negative + "ありません").distinct()
            InflectionForm.PAST -> listOf(if (i) past + "です" else word + "でした")
            InflectionForm.PAST_NEGATIVE -> listOf(negative + "なかったです", formal + "ありませんでした",
                formal + "なかったです", negative + "ありませんでした").distinct()
            InflectionForm.NAI -> listOf(negative + "ない")
            InflectionForm.NAKATTA -> listOf(negative + "なかった")
            InflectionForm.NAKUTE -> listOf(negative + "なくて")
            InflectionForm.TA -> listOf(past)
            InflectionForm.TARA -> listOf(past + "ら")
            InflectionForm.BA -> listOf(root + if (i) "ければ" else "なら")
            InflectionForm.ATTRIBUTIVE -> listOf(word + when {
                i -> ""
                kind == "na_adj" -> "な"
                else -> "の"
            })
            InflectionForm.ADVERB -> listOf(root + if (i) "く" else "に")
            InflectionForm.TE -> listOf(root + if (i) "くて" else "で")
            else -> error("Unsupported nominal form $form")
        }
    }
}
