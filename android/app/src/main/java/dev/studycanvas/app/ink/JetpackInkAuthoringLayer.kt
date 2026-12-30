package dev.studycanvas.app.ink

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.view.MotionEvent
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
    onContactStream: (Boolean) -> Unit = {},
) {
    val fingers = LocalWritingInput.current.fingers
    val latestFingers by rememberUpdatedState(fingers)
    val stream by rememberUpdatedState(onContactStream)
    val latestBrush by rememberUpdatedState(brush)
    val latestOnFinished by rememberUpdatedState(onStrokesFinished)
    val latestViewportScale = rememberUpdatedState(viewportScale)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val owner = ContactOwner()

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

                setOnTouchListener { view, event ->
                    if (!view.isEnabled) return@setOnTouchListener false

                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        stream(true)
                    }
                    owner.dispatch(event, latestFingers,
                        start = { id ->
                            view.requestUnbufferedDispatch(event)
                            startStroke(event = event, pointerId = id, brush = latestBrush,
                                motionEventToWorldTransform = createMotionEventToWorldTransform(latestViewportScale.value))
                        },
                        move = { id -> addToStroke(event, id) },
                        end = { id, canceled ->
                            if (canceled) cancelStroke(event, id) else finishStroke(event, id)
                        },
                    )
                    // Keep the stream captured even if only an ignored palm remains.
                    if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                        stream(false)
                    }
                    true
                }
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
