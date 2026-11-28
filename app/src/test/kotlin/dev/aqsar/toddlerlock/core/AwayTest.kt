package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AwayTest {
    @Test
    fun screenOffIsAway() {
        assertEquals(listOf(true, true), listOf(true, false).map { isAway(interactive = false, keyguardLocked = it) })
    }

    @Test
    fun screenOnIsAwayOnlyUnderTheLockScreen() {
        assertEquals(listOf(true, false), listOf(true, false).map { isAway(interactive = true, keyguardLocked = it) })
    }
}
