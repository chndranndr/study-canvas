package dev.studycanvas.app.ink

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

internal data class WritingInput(val fingers: Boolean, val choose: (Boolean) -> Unit)
internal val LocalWritingInput = staticCompositionLocalOf { WritingInput(false) {} }

@Composable
internal fun WritingInputProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("writing", Context.MODE_PRIVATE) }
    val phone = LocalConfiguration.current.smallestScreenWidthDp < 600
    var fingers by remember(prefs, phone) { mutableStateOf(prefs.getBoolean("finger-ink", phone)) }
    CompositionLocalProvider(LocalWritingInput provides WritingInput(fingers) { enabled ->
        fingers = enabled
        prefs.edit().putBoolean("finger-ink", enabled).apply()
    }, content = content)
}
