package dev.studycanvas.app

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import dev.studycanvas.app.ink.captureWriting
import org.junit.Assert.assertEquals
import org.junit.Test

/** Exercise the production View listener with real Android MotionEvents, including changing indices. */
class WritingTouchDispatchTest {
    @Test fun penPreemptionCancellationAndTailKeepOneOwner() {
        val runner = InstrumentationRegistry.getInstrumentation()
        runner.runOnMainSync {
            val events = mutableListOf<String>()
            val view = View(runner.targetContext)
            view.captureWriting({ true }, { events += "lock:$it" },
                start = { _, id -> events += "start:$id" }, move = { _, id -> events += "move:$id" },
                finish = { _, id -> events += "finish:$id" }, cancel = { _, id -> events += "cancel:$id" })
            val finger = 3 to MotionEvent.TOOL_TYPE_FINGER
            val palmAsFinger = 4 to MotionEvent.TOOL_TYPE_FINGER
            val pen = 9 to MotionEvent.TOOL_TYPE_STYLUS
            val down = SystemClock.uptimeMillis()
            var time = down
            fun send(action: Int, index: Int, contacts: List<Pair<Int, Int>>, flags: Int = 0) {
                val p = contacts.map { (pid, kind) -> MotionEvent.PointerProperties().apply { id = pid; toolType = kind } }.toTypedArray()
                val c = contacts.map { MotionEvent.PointerCoords().apply { x = 20f; y = 15f; pressure = .6f } }.toTypedArray()
                val e = MotionEvent.obtain(down, time++, action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    contacts.size, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, flags)
                try { view.dispatchTouchEvent(e) } finally { e.recycle() }
            }
            send(MotionEvent.ACTION_DOWN, 0, listOf(finger))
            send(MotionEvent.ACTION_POINTER_DOWN, 1, listOf(finger, palmAsFinger))
            send(MotionEvent.ACTION_POINTER_DOWN, 2, listOf(finger, palmAsFinger, pen))
            send(MotionEvent.ACTION_POINTER_UP, 0, listOf(finger, palmAsFinger, pen))
            send(MotionEvent.ACTION_MOVE, 0, listOf(palmAsFinger, pen))
            send(MotionEvent.ACTION_POINTER_UP, 1, listOf(palmAsFinger, pen), MotionEvent.FLAG_CANCELED)
            send(MotionEvent.ACTION_MOVE, 0, listOf(palmAsFinger))
            send(MotionEvent.ACTION_UP, 0, listOf(palmAsFinger))
            send(MotionEvent.ACTION_DOWN, 0, listOf(pen))
            send(MotionEvent.ACTION_CANCEL, 0, listOf(pen))
            assertEquals(listOf("lock:true", "start:3", "cancel:3", "start:9", "move:9",
                "cancel:9", "lock:false", "lock:true", "start:9", "cancel:9", "lock:false"), events)
        }
    }
}
