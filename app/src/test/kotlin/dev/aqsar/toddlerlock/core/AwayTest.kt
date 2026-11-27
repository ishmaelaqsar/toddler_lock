package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AwayTest {
    @Test
    fun screenOffIsAway() {
        assertEquals(listOf(true, true), listOf(true, false).map { awayAfter(ScreenEvent.OFF, keyguardLocked = it) })
    }

    @Test
    fun screenOnIsAwayOnlyUnderTheLockScreen() {
        assertEquals(listOf(true, false), listOf(true, false).map { awayAfter(ScreenEvent.ON, keyguardLocked = it) })
    }

    @Test
    fun unlockEndsAway() {
        assertEquals(false, awayAfter(ScreenEvent.USER_PRESENT, keyguardLocked = false))
    }
}
