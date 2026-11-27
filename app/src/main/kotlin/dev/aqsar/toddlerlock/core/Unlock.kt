package dev.aqsar.toddlerlock.core

import kotlin.random.Random

enum class UnlockCheck { HOLD_ONLY, DIGITS, PIN }

/** What the keypad asks after a hold. [shown] holds the digits to copy, or null for the PIN. */
class Ask(
    val shown: String?,
    val challenge: Challenge,
)

/**
 * Null when the hold alone opens the parent panel. A PIN check with no PIN set asks for digits,
 * so a lock can always end.
 */
fun askAfterHold(
    check: UnlockCheck,
    pin: Pin?,
    random: Random,
): Ask? =
    when {
        check == UnlockCheck.HOLD_ONLY -> {
            null
        }

        check == UnlockCheck.PIN && pin != null -> {
            Ask(null, Challenge(pin::matches))
        }

        else -> {
            val code = randomCode(random)
            Ask(code, Challenge { it == code })
        }
    }
