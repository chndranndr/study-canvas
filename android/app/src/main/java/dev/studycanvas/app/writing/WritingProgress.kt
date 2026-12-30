package dev.studycanvas.app.writing

import dev.studycanvas.app.data.CompletedWritingExercise

/** A character studied successfully in several modes still counts only once. */
internal fun completedCharacters(group: WritingGroup, evidence: List<CompletedWritingExercise>): Set<String> {
    val passed = evidence.filter { it.lessonId == group.id }.map { it.exerciseElementId }.toHashSet()
    return group.characters.filter { c -> listOf("trace", "faint", "freehand", "recall").any { "${c.id}:$it" in passed } }
        .mapTo(mutableSetOf()) { it.id }
}

internal fun nextCharacter(group: WritingGroup, completed: Set<String>): WritingCharacter =
    group.characters.firstOrNull { it.id !in completed } ?: group.characters.first()
