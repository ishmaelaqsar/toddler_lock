package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {
    private val salt = ByteArray(Pin.SALT_BYTES) { it.toByte() }

    @Test
    fun rightPinMatches() {
        assertTrue(Pin.create("4071", salt).matches("4071"))
    }

    @Test
    fun wrongPinDoesNotMatch() {
        assertFalse(Pin.create("4071", salt).matches("4070"))
    }

    @Test
    fun pinSurvivesEncodeAndDecode() {
        val decoded = Pin.decode(Pin.create("4071", salt).encode())
        assertTrue(decoded.matches("4071"))
        assertFalse(decoded.matches("1704"))
    }

    @Test
    fun encodingHoldsNoPin() {
        assertFalse(Pin.create("4071", salt).encode().contains("4071"))
    }

    @Test
    fun anotherSaltGivesAnotherHash() {
        val otherSalt = ByteArray(Pin.SALT_BYTES) { (it + 1).toByte() }
        assertNotEquals(Pin.create("4071", salt).encode(), Pin.create("4071", otherSalt).encode())
    }

    @Test
    fun validPinHasFourDigits() {
        assertTrue(Pin.valid("0123"))
        for (pin in listOf("", "123", "12345", "12a4", "12 4")) assertFalse(pin, Pin.valid(pin))
    }
}
