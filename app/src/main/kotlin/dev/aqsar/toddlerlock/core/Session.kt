package dev.aqsar.toddlerlock.core

enum class Touch { BLOCKED, ALLOWED }

data class Session(
    val allowed: Set<String>,
    val touch: Touch,
) {
    /** Several apps open the child launcher, and the bottom strip shows the Apps button. */
    val multiApp get() = allowed.size > 1

    fun blocked() = copy(touch = Touch.BLOCKED)

    companion object {
        /** The tile shields the app in front. The own app and `android` are no app to keep. */
        fun fromTile(
            front: String?,
            ownPackage: String,
        ) = Session(setOfNotNull(front?.takeUnless { it == ownPackage || it == ANDROID }), Touch.BLOCKED)
    }
}
