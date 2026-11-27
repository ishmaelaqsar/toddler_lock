package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldTest {
    private val hold = Hold(holdMs = 2000, revealMs = 3000)

    /** A tap away from the icon makes it visible, as the parent does before a hold. */
    private fun reveal(nowMs: Long = 0) {
        hold.down(pointer = 9, onIcon = false, nowMs = nowMs)
        hold.up(pointer = 9)
    }

    @Test
    fun revealTouchOnTheIconNeverCounts() {
        assertFalse(hold.down(pointer = 0, onIcon = true, nowMs = 0))
        assertFalse(hold.active)
        assertFalse(hold.complete(nowMs = 10_000))
    }

    @Test
    fun pressOnTheVisibleIconCompletesAfterTheFullDuration() {
        reveal()
        assertTrue(hold.down(pointer = 0, onIcon = true, nowMs = 1000))
        assertFalse(hold.complete(nowMs = 2999))
        assertTrue(hold.complete(nowMs = 3000))
    }

    @Test
    fun secondPressAfterARevealOnTheIconCounts() {
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        hold.up(pointer = 0)
        assertTrue(hold.down(pointer = 0, onIcon = true, nowMs = 500))
    }

    @Test
    fun pressAfterTheIconHidOnlyRevealsIt() {
        reveal()
        assertFalse(hold.down(pointer = 0, onIcon = true, nowMs = 3000))
        hold.up(pointer = 0)
        assertTrue(hold.down(pointer = 0, onIcon = true, nowMs = 3500))
    }

    @Test
    fun pressAwayFromTheIconNeverCounts() {
        reveal()
        assertFalse(hold.down(pointer = 0, onIcon = false, nowMs = 1000))
        assertFalse(hold.active)
    }

    @Test
    fun iconIsVisibleAfterATouchForTheRevealTime() {
        assertFalse(hold.visible(nowMs = 0))
        reveal(nowMs = 1000)
        assertTrue(hold.visible(nowMs = 3999))
        assertFalse(hold.visible(nowMs = 4000))
    }

    @Test
    fun anotherFingerAlreadyDownDoesNotStopTheHold() {
        hold.down(pointer = 0, onIcon = false, nowMs = 0)
        assertTrue(hold.down(pointer = 1, onIcon = true, nowMs = 100))
        hold.up(pointer = 0)
        assertTrue(hold.complete(nowMs = 2100))
    }

    @Test
    fun outsideFingerDuringTheHoldNeverOwnsIt() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        assertFalse(hold.down(pointer = 1, onIcon = false, nowMs = 500))
        hold.up(pointer = 1)
        assertTrue(hold.active)
        assertTrue(hold.complete(nowMs = 2000))
    }

    @Test
    fun completesOnce() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        assertTrue(hold.complete(nowMs = 2000))
        assertFalse(hold.active)
        assertFalse(hold.complete(nowMs = 2500))
    }

    @Test
    fun earlyReleaseResets() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        hold.up(pointer = 0)
        assertFalse(hold.active)
        assertFalse(hold.complete(nowMs = 2000))
    }

    @Test
    fun laterFingerTakesOverWithTheSameStart() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        assertFalse(hold.down(pointer = 1, onIcon = true, nowMs = 500))
        hold.up(pointer = 0)
        assertTrue(hold.active)
        assertTrue(hold.complete(nowMs = 2000))
    }

    @Test
    fun releaseOfTheLaterFingerResets() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        hold.down(pointer = 1, onIcon = true, nowMs = 500)
        hold.up(pointer = 1)
        assertFalse(hold.active)
    }

    @Test
    fun cancelResets() {
        reveal()
        hold.down(pointer = 0, onIcon = true, nowMs = 0)
        hold.cancel()
        assertFalse(hold.complete(nowMs = 2000))
    }

    @Test
    fun progressGrowsToOne() {
        assertEquals(0f, hold.progress(nowMs = 1000), 0f)
        reveal(nowMs = 1000)
        hold.down(pointer = 0, onIcon = true, nowMs = 1000)
        assertEquals(0.5f, hold.progress(nowMs = 2000), 0f)
        assertEquals(1f, hold.progress(nowMs = 9000), 0f)
    }
}
