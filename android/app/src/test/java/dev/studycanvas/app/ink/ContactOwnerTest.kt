package dev.studycanvas.app.ink

import dev.studycanvas.app.ink.ContactOwner.Kind.*
import org.junit.Assert.*
import org.junit.Test

class ContactOwnerTest {
    @Test fun fingerWritesButOtherFingerCannotStealOrInherit() {
        val c = ContactOwner()
        assertTrue(c.down(7, FINGER, first = true, fingers = true))
        assertFalse(c.down(2, FINGER, first = false, fingers = true))
        assertFalse(c.release(2))
        assertEquals(7, c.id)
        assertTrue(c.release(7))
        assertFalse(c.down(3, FINGER, first = false, fingers = true))
        assertNull(c.id)
        assertTrue(c.down(3, FINGER, first = true, fingers = true))
    }
    @Test fun stylusCanStartAfterPalmAndPreemptsFinger() {
        val c = ContactOwner()
        assertFalse(c.down(1, OTHER, true, true))
        assertTrue(c.down(2, FINGER, false, true))
        assertTrue(c.down(8, PEN, false, true))
        assertFalse(c.down(3, FINGER, false, true))
        c.reset()
        assertTrue(c.down(3, FINGER, true, true))
        assertTrue(c.down(8, PEN, false, true))
        assertFalse(c.release(3))
        assertEquals(8, c.id)
    }
    @Test fun tabletStylusOnlyIgnoresAllTouchButAcceptsAPen() {
        val c = ContactOwner()
        assertFalse(c.down(0, FINGER, true, false))
        assertTrue(c.down(1, PEN, false, false))
        c.reset()
        assertNull(c.id)
    }
}
