package dev.studycanvas.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.studycanvas.app.ui.FantasyTheme
import dev.studycanvas.app.ui.StudyCanvasApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FantasyTheme {
                dev.studycanvas.app.ink.WritingInputProvider { StudyCanvasApp() }
            }
        }
        Log.i(
            "StudyCanvas",
            """{"event":"startup","status":"ready","surface":"app"}""",
        )
    }
}
