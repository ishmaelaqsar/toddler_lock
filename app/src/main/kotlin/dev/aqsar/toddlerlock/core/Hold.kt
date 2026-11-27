package dev.aqsar.toddlerlock.core

/**
 * The touches on the shield that make the lock icon visible and hold it.
 *
 * A touch while the icon is hidden only reveals it, even on the icon. So a thumb that rests in the
 * corner never unlocks: only a new press on the visible icon starts a hold. Each finger has its
 * pointer ID, so a hand elsewhere on the screen neither starts nor ends a hold.
 */
class Hold(
    private val holdMs: Long,
    private val revealMs: Long,
) {
    private var pointer = NONE
    private var startMs = 0L
    private var visibleUntilMs = Long.MIN_VALUE

    val active get() = pointer != NONE

    fun visible(nowMs: Long) = active || nowMs < visibleUntilMs

    /** A finger touches the shield. Returns true when it starts a new hold. */
    fun down(
        pointer: Int,
        onIcon: Boolean,
        nowMs: Long,
    ): Boolean {
        val counts = onIcon && visible(nowMs)
        visibleUntilMs = nowMs + revealMs
        if (!counts) return false
        val starts = !active
        if (starts) startMs = nowMs
        this.pointer = pointer
        return starts
    }

    fun up(pointer: Int) {
        if (pointer == this.pointer) cancel()
    }

    fun cancel() {
        pointer = NONE
    }

    fun progress(nowMs: Long): Float = if (active) ((nowMs - startMs).toFloat() / holdMs).coerceIn(0f, 1f) else 0f

    /** Ends the hold and returns true once it has lasted the full duration. */
    fun complete(nowMs: Long): Boolean {
        if (!active || nowMs - startMs < holdMs) return false
        cancel()
        return true
    }

    private companion object {
        const val NONE = -1
    }
}
