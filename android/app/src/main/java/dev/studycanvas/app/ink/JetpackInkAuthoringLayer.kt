package dev.studycanvas.app.ink

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.strokes.Stroke

@Composable
fun JetpackInkAuthoringLayer(
    enabled: Boolean,
    brush: Brush,
    viewportScale: Float,
    onStrokesFinished: (List<Stroke>) -> Unit,
    modifier: Modifier = Modifier,
    fingers: Boolean = false,
    onLock: (Boolean) -> Unit = {},
) {
    val latestBrush by rememberUpdatedState(brush)
    val latestOnFinished by rememberUpdatedState(onStrokesFinished)
    val latestViewportScale = rememberUpdatedState(viewportScale)

    val accept by rememberUpdatedState(fingers)
    val lock by rememberUpdatedState(onLock)
    DisposableEffect(Unit) { onDispose { lock(false) } }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            InProgressStrokesView(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                @Suppress("DEPRECATION")
                useHighLatencyRenderHelper = true
                motionEventToViewTransform =
                    createMotionEventToWorldTransform(latestViewportScale.value)
                eagerInit()
                addFinishedStrokesListener(
                    object : InProgressStrokesFinishedListener {
                        override fun onStrokesFinished(
                            strokes: Map<InProgressStrokeId, Stroke>,
                        ) {
                            latestOnFinished(strokes.values.toList())
                            removeFinishedStrokes(strokes.keys)
                        }
                    },
                )

                captureWriting({ accept }, { lock(it) },
                    start = { event, id ->
                        startStroke(event = event, pointerId = id, brush = latestBrush,
                            motionEventToWorldTransform = createMotionEventToWorldTransform(latestViewportScale.value))
                    },
                    move = { event, id -> addToStroke(event, id) },
                    finish = { event, id -> finishStroke(event, id) },
                    cancel = { event, id -> cancelStroke(event, id) },
                )
            }
        },
        update = { view ->
            view.isEnabled = enabled
            view.motionEventToViewTransform =
                createMotionEventToWorldTransform(viewportScale)
        },
    )
}

private fun createMotionEventToWorldTransform(viewportScale: Float): Matrix =
    Matrix().apply {
        val inverseScale = 1f / viewportScale.coerceAtLeast(0.0001f)
        setScale(inverseScale, inverseScale)
    }
