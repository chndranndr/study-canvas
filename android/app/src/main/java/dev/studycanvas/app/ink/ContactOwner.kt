package dev.studycanvas.app.ink

/** One writer per contact stream. A resting contact never inherits the pen on lift. */
internal class ContactOwner {
    enum class Kind { FINGER, PEN, OTHER }
    var id: Int? = null
        private set
    private var kind = Kind.OTHER
    private var assigned = false

    fun down(pointer: Int, contact: Kind, first: Boolean, fingers: Boolean): Boolean {
        if (first) { reset(); assigned = false }
        // Returning true replaces the previous owner (cancel, never finish, its pending stroke).
        if ((contact == Kind.PEN && (id == null || kind == Kind.FINGER)) ||
            (contact == Kind.FINGER && !assigned && fingers && id == null)
        ) {
            id = pointer
            kind = contact
            assigned = true
            return true
        }
        return false
    }

    fun release(pointer: Int): Boolean {
        if (id != pointer) return false
        reset()
        return true
    }

    fun reset() { id = null; kind = Kind.OTHER }
}
