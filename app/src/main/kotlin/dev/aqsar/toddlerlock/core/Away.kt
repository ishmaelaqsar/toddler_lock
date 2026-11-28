package dev.aqsar.toddlerlock.core

/**
 * Away means the screen is off or the lock screen is up. The shield then steps aside, so the parent can unlock.
 * It comes from the live state, not from the order of the screen broadcasts, which can come late or not at all.
 */
fun isAway(
    interactive: Boolean,
    keyguardLocked: Boolean,
) = !interactive || keyguardLocked
