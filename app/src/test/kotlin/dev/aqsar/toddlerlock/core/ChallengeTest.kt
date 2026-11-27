package dev.aqsar.toddlerlock.core

import dev.aqsar.toddlerlock.core.Challenge.Result.FAILED
import dev.aqsar.toddlerlock.core.Challenge.Result.MORE
import dev.aqsar.toddlerlock.core.Challenge.Result.RIGHT
import dev.aqsar.toddlerlock.core.Challenge.Result.WRONG
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class ChallengeTest {
    private class Digits(
        vararg val values: Int,
    ) : Random() {
        private var next = 0

        override fun nextBits(bitCount: Int) = error("not used")

        override fun nextInt(until: Int): Int {
            assertEquals(10, until)
            return values[next++]
        }
    }

    private fun Challenge.typeAll(digits: String) = digits.map { type(it.digitToInt()) }

    @Test
    fun randomCodeTakesFourDigitsFromTheSource() {
        assertEquals("4071", randomCode(Digits(4, 0, 7, 1)))
    }

    @Test
    fun rightEntryUnlocks() {
        assertEquals(listOf(MORE, MORE, MORE, RIGHT), Challenge { it == "1234" }.typeAll("1234"))
    }

    @Test
    fun wrongEntryClearsTheInput() {
        val challenge = Challenge { it == "1234" }
        assertEquals(WRONG, challenge.typeAll("1111").last())
        assertEquals(0, challenge.typed)
        assertEquals(RIGHT, challenge.typeAll("1234").last())
    }

    @Test
    fun thirdWrongEntryFails() {
        val challenge = Challenge { false }
        assertEquals(listOf(WRONG, WRONG, FAILED), List(3) { challenge.typeAll("0000").last() })
    }

    @Test
    fun checkReceivesTheFullEntry() {
        val entries = mutableListOf<String>()
        Challenge { entries.add(it) }.typeAll("9052")
        assertEquals(listOf("9052"), entries)
    }
}
