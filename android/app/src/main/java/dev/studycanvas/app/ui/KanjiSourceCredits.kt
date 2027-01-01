package dev.studycanvas.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Viewable offline, including full attribution and human-readable source URLs. */
@Composable
fun KanjiSourceCredits() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide kanji sources" else "Kanji sources & licences")
        }
        if (expanded) {
            val context = LocalContext.current
            val text = remember(context) {
                context.assets.open("licenses/kanji/NOTICE.txt")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            SelectionContainer { Text(text) }
        }
    }
}
