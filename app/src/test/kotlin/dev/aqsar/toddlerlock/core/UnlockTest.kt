package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UnlockTest {
    private val pin = Pin.create("2468", ByteArray(Pin.SALT_BYTES))

    private fun Challenge.accepts(entry: String) = entry.map { type(it.digitToInt()) }.last() == Challenge.Result.RIGHT

    @Test
    fun holdOnlyAsksNothing() {
        assertNull(askAfterHold(UnlockCheck.HOLD_ONLY, pin, Random(1)))
    }

    @Test
    fun digitsCheckShowsTheDigitsToCopy() {
        val ask = askAfterHold(UnlockCheck.DIGITS, pin, Random(1))!!
        assertEquals(randomCode(Random(1)), ask.shown)
        assertTrue(ask.challenge.accepts(ask.shown!!))
    }

    @Test
    fun pinCheckAsksForThePin() {
        val ask = askAfterHold(UnlockCheck.PIN, pin, Random(1))!!
        assertNull(ask.shown)
        assertFalse(ask.challenge.accepts("1357"))
        assertTrue(ask.challenge.accepts("2468"))
    }

    @Test
    fun pinCheckWithNoPinAsksForDigits() {
        val ask = askAfterHold(UnlockCheck.PIN, pin = null, random = Random(1))!!
        assertEquals(randomCode(Random(1)), ask.shown)
    }
}
