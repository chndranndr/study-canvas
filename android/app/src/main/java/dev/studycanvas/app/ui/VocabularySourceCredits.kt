package dev.studycanvas.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Attribution is available offline after installation, not only in a transient launch screen. */
@Composable
fun VocabularySourceCredits() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showLicense by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide vocabulary sources" else "Vocabulary sources & licences")
        }
        if (expanded) {
            val assets = LocalContext.current.assets
            val notice = remember(assets) {
                assets.open("licenses/vocabulary-sources.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            SelectionContainer { Text(notice) }
            TextButton(onClick = { showLicense = !showLicense }) {
                Text(if (showLicense) "Hide licence text" else "Read CC BY-SA 4.0")
            }
            if (showLicense) {
                val license = remember(assets) {
                    assets.open("licenses/CC-BY-SA-4.0.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                SelectionContainer { Text(license) }
            }
        }
    }
}
