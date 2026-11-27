package dev.aqsar.toddlerlock.core

enum class ScreenEvent { OFF, ON, USER_PRESENT }

/** Away means the screen is off or the lock screen is up. The shield then steps aside, so the parent can unlock. */
fun awayAfter(
    event: ScreenEvent,
    keyguardLocked: Boolean,
) = when (event) {
    ScreenEvent.OFF -> true
    ScreenEvent.ON -> keyguardLocked
    ScreenEvent.USER_PRESENT -> false
}
