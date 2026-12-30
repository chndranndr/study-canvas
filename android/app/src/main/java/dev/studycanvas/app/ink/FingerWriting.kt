package dev.studycanvas.app.ink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

internal val LocalFingerWriting = compositionLocalOf { false }
internal val LocalSetFingerWriting = compositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun ProvideWritingInput(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val phone = LocalConfiguration.current.smallestScreenWidthDp < 600
    val prefs = remember(context) { context.getSharedPreferences("writing-input", 0) }
    var enabled by remember(prefs, phone) { mutableStateOf(prefs.getBoolean("finger", phone)) }
    CompositionLocalProvider(
        LocalFingerWriting provides enabled,
        LocalSetFingerWriting provides { value ->
            enabled = value
            prefs.edit().putBoolean("finger", value).apply()
        },
        content = content,
    )
}
