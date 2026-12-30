package dev.studycanvas.app.ink

import org.junit.Assert.*
import org.junit.Test

class WritingPointerTest {
    @Test fun onlyInitialFingerCanOwnAndRestingContactsNeverPromote() {
        val p = WritingPointer()
        assertTrue(p.mayStart(WritingPointer.Kind.FINGER, true, true))
        p.start(17, WritingPointer.Kind.FINGER)
        assertFalse(p.mayStart(WritingPointer.Kind.FINGER, false, true))
        assertEquals(17, p.owner)
        p.release()
        assertFalse(p.mayStart(WritingPointer.Kind.FINGER, false, true))
        assertTrue(p.mayStart(WritingPointer.Kind.FINGER, true, true))
    }

    @Test fun digitizerWinsAndTabletIgnoresTouch() {
        val p = WritingPointer()
        assertFalse(p.mayStart(WritingPointer.Kind.FINGER, true, false))
        assertFalse(p.mayStart(WritingPointer.Kind.OTHER, true, true))
        p.start(2, WritingPointer.Kind.FINGER)
        assertTrue(p.mayStart(WritingPointer.Kind.PEN, false, true))
        p.start(9, WritingPointer.Kind.PEN)
        assertFalse(p.mayStart(WritingPointer.Kind.PEN, false, true))
        assertFalse(p.mayStart(WritingPointer.Kind.FINGER, false, true))
        assertEquals(9, p.owner)
    }
}
