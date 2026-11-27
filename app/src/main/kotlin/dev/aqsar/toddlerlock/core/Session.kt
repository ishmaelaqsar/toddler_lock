package dev.aqsar.toddlerlock.core

enum class Touch { BLOCKED, ALLOWED }

/** [deadlineMs] is in `elapsedRealtime`, or null for no time limit. */
data class Session(
    val allowed: Set<String>,
    val touch: Touch,
    val deadlineMs: Long? = null,
    val timeUp: Boolean = false,
) {
    /** Several apps open the child launcher, and the bottom strip shows the Apps button. */
    val multiApp get() = allowed.size > 1

    fun blocked() = copy(touch = Touch.BLOCKED)

    fun switchTouch() = copy(touch = if (touch == Touch.BLOCKED) Touch.ALLOWED else Touch.BLOCKED)

    fun withLimit(
        nowMs: Long,
        limitMs: Long?,
    ) = copy(deadlineMs = limitMs?.let { nowMs + it })

    fun remainingMs(nowMs: Long) = deadlineMs?.let { it - nowMs }

    fun expire() = copy(timeUp = true)

    /** More time counts from the deadline, or from now once the time is up. */
    fun extend(
        nowMs: Long,
        ms: Long,
    ) = copy(deadlineMs = maxOf(deadlineMs ?: nowMs, nowMs) + ms, timeUp = false)

    companion object {
        /** The tile shields the app in front. The own app and `android` are no app to keep. */
        fun fromTile(
            front: String?,
            ownPackage: String,
        ) = Session(setOfNotNull(front?.takeUnless { it == ownPackage || it == ANDROID }), Touch.BLOCKED)
    }
}
