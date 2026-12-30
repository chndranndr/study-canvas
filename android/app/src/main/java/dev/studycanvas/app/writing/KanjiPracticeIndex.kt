package dev.studycanvas.app.writing

import dev.studycanvas.app.data.WritingCredit

private const val PAGE_SIZE = 6
private val writingModes = setOf("trace", "faint", "freehand", "recall")

internal class KanjiPracticeIndex(groups: List<WritingGroup>, credits: List<WritingCredit>) {
    val characters = groups.filter { it.script == WritingScript.KANJI }.flatMap { it.characters }
    private val addresses = characters.associateBy { it.groupId to it.id }

    // A character earns one credit across modes. Old mistakes never erase a successful practice.
    val completed = credits.mapNotNull { row ->
        if (row.exerciseElementId.substringAfterLast(':') !in writingModes) return@mapNotNull null
        addresses[row.lessonId to row.exerciseElementId.substringBeforeLast(':')]?.id
    }.toSet()

    val next = characters.firstOrNull { it.id !in completed }

    fun page(query: String, requestedPage: Int): KanjiPage {
        val term = query.trim()
        val filtered = characters.filter {
            term.isEmpty() || listOf(it.character, it.primaryPrompt, it.secondaryInfo, it.groupTitle)
                .any { text -> text.contains(term, ignoreCase = true) }
        }
        val count = (filtered.size + PAGE_SIZE - 1) / PAGE_SIZE
        val index = requestedPage.coerceIn(0, (count - 1).coerceAtLeast(0))
        return KanjiPage(index, count, filtered.drop(index * PAGE_SIZE).take(PAGE_SIZE))
    }
}

internal data class KanjiPage(val index: Int, val count: Int, val entries: List<WritingCharacter>)
