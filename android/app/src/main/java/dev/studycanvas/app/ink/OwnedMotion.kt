package dev.studycanvas.app.ink

import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter

/** Adapts actual Android action index, pointer ID and cancellation flags to the owner. */
internal fun ContactOwner.dispatch(
    event: MotionEvent,
    fingers: Boolean,
    start: (Int) -> Unit,
    move: (Int) -> Unit,
    end: (Int, Boolean) -> Unit,
) {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
            val i = event.actionIndex
            val pointer = event.getPointerId(i)
            val contact = when (event.getToolType(i)) {
                MotionEvent.TOOL_TYPE_FINGER -> ContactOwner.Kind.FINGER
                MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> ContactOwner.Kind.PEN
                else -> ContactOwner.Kind.OTHER // Includes identified palms.
            }
            val previous = id
            if (down(pointer, contact, event.actionMasked == MotionEvent.ACTION_DOWN, fingers)) {
                if (previous != null) end(previous, true)
                start(pointer)
            }
        }
        MotionEvent.ACTION_MOVE -> id?.let(move)
        MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
            val pointer = event.getPointerId(event.actionIndex)
            if (release(pointer)) end(pointer, (event.flags and MotionEvent.FLAG_CANCELED) != 0)
        }
        MotionEvent.ACTION_CANCEL -> {
            id?.let { end(it, true) }
            reset()
        }
    }
}

internal data class ContactSample(val position: Offset, val elapsed: Long)

/** Defer destructive edits until an owned, uncanceled UP; supplied coordinates are local px. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.ownedPath(
    fingers: Boolean,
    onContactStream: (Boolean) -> Unit = {},
    onPreview: (List<ContactSample>) -> Unit = {},
    onFinished: (List<ContactSample>, ContactOwner.Kind, Boolean) -> Unit,
): Modifier {
    val owner = remember(fingers) { ContactOwner() }
    val points = remember(owner) { mutableListOf<ContactSample>() }
    val preview = rememberUpdatedState(onPreview)
    val finished = rememberUpdatedState(onFinished)
    val lock = remember { RequestDisallowInterceptTouchEvent() }
    val stream = rememberUpdatedState(onContactStream)
    return pointerInteropFilter(requestDisallowInterceptTouchEvent = lock) { event ->
        if (event.actionMasked == MotionEvent.ACTION_DOWN) { lock(true); stream.value(true) }
        fun sample(id: Int) {
            val i = event.findPointerIndex(id)
            if (i >= 0) points.add(ContactSample(Offset(event.getX(i), event.getY(i)), event.eventTime))
        }
        owner.dispatch(event, fingers,
            start = { id -> points.clear(); sample(id); preview.value(points) },
            move = { id -> sample(id); preview.value(points) },
            end = { id, canceled ->
                if (!canceled) {
                    sample(id)
                    val type = event.getToolType(event.findPointerIndex(id))
                    finished.value(points, if (type == MotionEvent.TOOL_TYPE_FINGER) ContactOwner.Kind.FINGER else ContactOwner.Kind.PEN,
                        type == MotionEvent.TOOL_TYPE_ERASER)
                }
                points.clear()
                preview.value(points)
            },
        )
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            lock(false); stream.value(false)
        }
        true
    }
}

@Composable
internal fun Modifier.ownedEraser(fingers: Boolean, erase: (Offset, Offset, MutableSet<String>) -> Unit,
    onContactStream: (Boolean) -> Unit = {}): Modifier =
    ownedPath(fingers, onContactStream) { points, _, _ ->
        val ids = mutableSetOf<String>()
        points.forEachIndexed { i, point -> erase(points[(i - 1).coerceAtLeast(0)].position, point.position, ids) }
    }
