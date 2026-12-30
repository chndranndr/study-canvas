package dev.studycanvas.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.studycanvas.app.data.AppDatabase
import dev.studycanvas.app.data.DEFAULT_LEARNER_ID
import dev.studycanvas.app.data.WritingCredit
import dev.studycanvas.app.writing.KanjiPracticeIndex
import dev.studycanvas.app.writing.WritingGroup

@Composable
internal fun KanjiPicker(
    groups: List<WritingGroup>,
    select: (groupId: String, characterId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val flow = remember(context, groups) {
        AppDatabase.getInstance(context).attemptEvidenceDao()
            .observeWritingCredits(DEFAULT_LEARNER_ID, groups.map { it.id })
    }
    val credits: List<WritingCredit>? by flow.collectAsState(initial = null)
    val index = remember(groups, credits) { KanjiPracticeIndex(groups, credits.orEmpty()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pageNumber by rememberSaveable { mutableIntStateOf(0) }
    val page = remember(index, query, pageNumber) { index.page(query, pageNumber) }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(if (credits == null) "Membaca progres…" else
                "${index.completed.size} dari ${index.characters.size} kanji selesai",
                style = MaterialTheme.typography.titleMedium)
            Text("Satu centang per kanji yang pernah berhasil dicek.", style = MaterialTheme.typography.bodySmall)
        }
        if (credits != null) {
            item {
                val next = index.next
                if (next == null) Text("Semua kanji sudah selesai. Pilih untuk mengulang.")
                else Button(onClick = { select(next.groupId, next.id) }) {
                    Text("Lanjut: ${next.character} · ${next.primaryPrompt.substringBefore(';')}")
                }
            }
        }
        item { TextButton(onClick = { choosing = !choosing }) { Text(if (choosing) "Tutup daftar" else "Pilih kanji") } }
        if (choosing) {
            item {
                OutlinedTextField(value = query, onValueChange = { query = it; pageNumber = 0 },
                    singleLine = true, label = { Text("Cari kanji, arti, atau bacaan") }, modifier = Modifier.fillMaxWidth())
            }
            if (page.entries.isEmpty()) item { Text("Tidak ada kanji yang cocok.") }
            items(page.entries, key = { it.id }) { ch ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { select(ch.groupId, ch.id) }
                    .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(ch.character, style = MaterialTheme.typography.headlineMedium)
                    Column(Modifier.weight(1f)) {
                        Text(ch.primaryPrompt.substringBefore(';'))
                        Text(ch.groupTitle, style = MaterialTheme.typography.labelSmall)
                    }
                    if (ch.id in index.completed) Text("Selesai")
                }
                HorizontalDivider()
            }
            if (page.count > 1) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pageNumber-- }, enabled = page.index > 0) { Text("Kembali") }
                    Text("${page.index + 1} / ${page.count}")
                    TextButton(onClick = { pageNumber++ }, enabled = page.index + 1 < page.count) { Text("Berikut") }
                }
            }
        }
    }
}
