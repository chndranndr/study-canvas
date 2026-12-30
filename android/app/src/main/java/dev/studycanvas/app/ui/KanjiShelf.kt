package dev.studycanvas.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.data.DEFAULT_LEARNER_ID
import dev.studycanvas.app.writing.WritingGroup
import dev.studycanvas.app.writing.completedCharacters
import dev.studycanvas.app.writing.nextCharacter

/** Default overview shows topics, not a wall of glyphs. Search or open a small set to pick one. */
@Composable
internal fun KanjiShelf(groups: List<WritingGroup>, open: (String, String?) -> Unit) {
    val dao = AppDatabase.getInstance(LocalContext.current).writingPracticeDao()
    val rows by remember(dao, groups) { dao.observeCompleted(DEFAULT_LEARNER_ID, groups.map { it.id }) }
        .collectAsState(initial = null)
    val done = remember(groups, rows) { groups.associate { it.id to completedCharacters(it, rows.orEmpty()) } }
    val total = groups.sumOf { it.characters.size }
    val next = groups.firstOrNull { done.getValue(it.id).size < it.characters.size }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Kanji N5", style = MaterialTheme.typography.titleLarge)
            Text(if (rows == null) "Memuat progres…" else "${done.values.sumOf { it.size }}/$total selesai",
                style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = { search = !search; query = "" }) { Text(if (search) "Tutup" else "Cari") }
        if (!search && next != null) Button(enabled = rows != null, onClick = {
            open(next.id, nextCharacter(next, done.getValue(next.id)).id)
        }) { Text(if (done.values.any { it.isNotEmpty() }) "Lanjut" else "Mulai") }
    }
    if (search) {
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), label = { Text("Cari kanji, arti, atau bacaan") })
    }
    val term = query.trim()
    val matches = remember(groups, term) {
        if (term.isEmpty()) emptyList() else groups.flatMap { it.characters }.filter {
            it.character.contains(term) || it.primaryPrompt.contains(term, true) || it.secondaryInfo.contains(term, true)
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        if (term.isNotEmpty()) {
            if (matches.isEmpty()) item { Text("Tidak ada kanji yang cocok.", Modifier.padding(12.dp)) }
            items(matches, key = { it.id }) { c ->
                ListItem(headlineContent = { Text("${c.character}  ${c.primaryPrompt}") },
                    supportingContent = { Text(c.groupTitle) },
                    trailingContent = { if (c.id in done.getValue(c.groupId)) Text("Selesai") },
                    modifier = Modifier.clickable { open(c.groupId, c.id) })
            }
        } else {
            items(groups, key = { it.id }) { g ->
                ListItem(headlineContent = { Text(g.title) },
                    trailingContent = { Text("${done.getValue(g.id).size}/${g.characters.size}  ›") },
                    modifier = Modifier.clickable { open(g.id, null) })
                HorizontalDivider()
            }
        }
    }
}
