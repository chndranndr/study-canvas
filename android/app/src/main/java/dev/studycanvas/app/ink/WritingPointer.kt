package dev.studycanvas.app.ink

/** Contact identity is stable across MotionEvent pointer-index changes. Never promote a resting contact. */
internal class WritingPointer {
    enum class Kind { PEN, FINGER, OTHER }
    var owner: Int? = null
        private set
    private var ownerIsPen = false

    fun mayStart(kind: Kind, firstDown: Boolean, fingers: Boolean): Boolean = when (kind) {
        Kind.PEN -> owner == null || !ownerIsPen
        Kind.FINGER -> fingers && firstDown && owner == null
        Kind.OTHER -> false
    }

    fun start(id: Int, kind: Kind) {
        owner = id
        ownerIsPen = kind == Kind.PEN
    }

    fun release() {
        owner = null
        ownerIsPen = false
    }
}
