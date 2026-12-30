package dev.studycanvas.app.ink

import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView

/** Own the entire stream inside the pad, including the tail after the writer lifts before a palm. */
internal fun View.captureWriting(
    acceptFinger: () -> Boolean,
    onLock: (Boolean) -> Unit,
    start: (MotionEvent, Int) -> Unit,
    move: (MotionEvent, Int) -> Unit,
    finish: (MotionEvent, Int) -> Unit,
    cancel: (MotionEvent, Int) -> Unit,
    passNonPenDown: Boolean = false,
) {
    val pointer = WritingPointer()
    setOnTouchListener { _, e ->
        if (!isEnabled) return@setOnTouchListener false
        val index = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val first = e.actionMasked == MotionEvent.ACTION_DOWN
                if (first && passNonPenDown && e.getToolType(index) != MotionEvent.TOOL_TYPE_STYLUS &&
                    e.getToolType(index) != MotionEvent.TOOL_TYPE_ERASER) return@setOnTouchListener false
                if (first) {
                    pointer.release()
                    parent?.requestDisallowInterceptTouchEvent(true)
                    onLock(true)
                }
                val kind = when (e.getToolType(index)) {
                    MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> WritingPointer.Kind.PEN
                    MotionEvent.TOOL_TYPE_FINGER -> WritingPointer.Kind.FINGER
                    else -> WritingPointer.Kind.OTHER // includes TOOL_TYPE_PALM
                }
                if (pointer.mayStart(kind, first, acceptFinger())) {
                    pointer.owner?.let { cancel(e, it) }
                    val id = e.getPointerId(index)
                    pointer.start(id, kind)
                    requestUnbufferedDispatch(e)
                    start(e, id)
                }
            }
            MotionEvent.ACTION_MOVE -> pointer.owner?.let { id ->
                if (e.findPointerIndex(id) >= 0) move(e, id)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(index)
                if (id == pointer.owner) {
                    if (e.flags and MotionEvent.FLAG_CANCELED != 0) cancel(e, id) else finish(e, id)
                    pointer.release()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pointer.owner?.let { cancel(e, it) }
                pointer.release()
            }
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            parent?.requestDisallowInterceptTouchEvent(false)
            onLock(false)
        }
        true
    }
}

/** Commit erasure only on a valid UP; a palm cancellation cannot destroy previously saved ink. */
@Composable
internal fun EraserLayer(
    fingers: Boolean,
    erase: (Offset, Offset, MutableSet<String>) -> Unit,
    modifier: Modifier = Modifier,
    onLock: (Boolean) -> Unit = {},
) {
    val accept by rememberUpdatedState(fingers)
    val commit by rememberUpdatedState(erase)
    val lock by rememberUpdatedState(onLock)
    DisposableEffect(Unit) { onDispose { lock(false) } }
    AndroidView(modifier = modifier, factory = { context ->
        View(context).apply {
            val path = mutableListOf<Offset>()
            fun append(e: MotionEvent, id: Int) {
                val i = e.findPointerIndex(id)
                if (i < 0) return
                for (h in 0 until e.historySize) path.add(Offset(e.getHistoricalX(i, h), e.getHistoricalY(i, h)))
                path.add(Offset(e.getX(i), e.getY(i)))
            }
            captureWriting({ accept }, { lock(it) },
                start = { e, id -> path.clear(); append(e, id) },
                move = ::append,
                finish = { e, id ->
                    append(e, id)
                    val erased = mutableSetOf<String>()
                    var previous = path.first()
                    for (p in path) { commit(previous, p, erased); previous = p }
                    path.clear()
                },
                cancel = { _, _ -> path.clear() },
            )
        }
    })
}
