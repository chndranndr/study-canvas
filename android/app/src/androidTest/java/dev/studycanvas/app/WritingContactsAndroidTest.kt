package dev.studycanvas.app

import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.studycanvas.app.ink.ContactOwner
import dev.studycanvas.app.ink.dispatch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises native action-index -> pointer-ID mapping; generated events, not hardware palm detection. */
@RunWith(AndroidJUnit4::class)
class WritingContactsAndroidTest {
    @Test fun preemptionFlaggedLiftAndCancelNeverFinishAnUnwantedStroke() {
        val owner = ContactOwner()
        val trace = mutableListOf<String>()
        val finger = 7 to MotionEvent.TOOL_TYPE_FINGER
        val pen = 2 to MotionEvent.TOOL_TYPE_STYLUS
        fun send(action: Int, vararg contacts: Pair<Int, Int>, flags: Int = 0) {
            val props = contacts.map { (id, type) -> MotionEvent.PointerProperties().also { it.id = id; it.toolType = type } }.toTypedArray()
            val coords = Array(contacts.size) { MotionEvent.PointerCoords().apply { x = 1f; y = 2f; pressure = 1f } }
            val ev = MotionEvent.obtain(10L, 20L, action, props.size, props, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, flags)
            try {
                owner.dispatch(ev, true, { trace.add("start:$it") }, { trace.add("move:$it") },
                    { id, canceled -> trace.add(if (canceled) "cancel:$id" else "commit:$id") })
            } finally { ev.recycle() }
        }
        send(MotionEvent.ACTION_DOWN, finger)
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_POINTER_DOWN or second, finger, pen)
        send(MotionEvent.ACTION_MOVE, finger, pen)
        send(MotionEvent.ACTION_POINTER_UP or second, finger, pen, flags = MotionEvent.FLAG_CANCELED)
        send(MotionEvent.ACTION_MOVE, finger)
        send(MotionEvent.ACTION_UP, finger)
        send(MotionEvent.ACTION_DOWN, pen)
        send(MotionEvent.ACTION_CANCEL, pen)
        send(MotionEvent.ACTION_DOWN, finger)
        send(MotionEvent.ACTION_UP, finger)
        assertEquals(listOf("start:7", "cancel:7", "start:2", "move:2", "cancel:2", "start:2", "cancel:2", "start:7", "commit:7"), trace)
    }
}
