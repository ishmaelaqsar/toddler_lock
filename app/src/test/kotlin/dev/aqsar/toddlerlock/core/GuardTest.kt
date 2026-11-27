package dev.aqsar.toddlerlock.core

import dev.aqsar.toddlerlock.core.Guard.Action.BLOCK
import dev.aqsar.toddlerlock.core.Guard.Action.BOUNCE
import dev.aqsar.toddlerlock.core.Guard.Action.DISMISS_SHADE
import dev.aqsar.toddlerlock.core.Guard.Action.NONE
import org.junit.Assert.assertEquals
import org.junit.Test

class GuardTest {
    private val guard = Guard()
    private val video = Session(setOf("app.video"), Touch.ALLOWED)
    private val nothing = Session(emptySet(), Touch.BLOCKED)

    private fun decide(
        pkg: String?,
        nowMs: Long = 0,
        session: Session = video,
    ) = guard.decide(session, pkg, ownPackage = OWN, keyboard = KEYBOARD, nowMs = nowMs)

    @Test
    fun shadeIsDismissed() {
        assertEquals(DISMISS_SHADE, decide("com.android.systemui"))
        assertEquals(DISMISS_SHADE, decide("com.android.systemui", session = nothing))
    }

    @Test
    fun allowedAppStays() {
        assertEquals(NONE, decide("app.video"))
    }

    @Test
    fun ownAppAndroidAndKeyboardNeverBounce() {
        assertEquals(listOf(NONE, NONE, NONE), listOf(OWN, "android", KEYBOARD).map { decide(it) })
    }

    @Test
    fun foreignAppBounces() {
        assertEquals(BOUNCE, decide("app.browser"))
    }

    @Test
    fun withNoAllowedAppNothingBounces() {
        assertEquals(NONE, decide("app.browser", session = nothing))
    }

    @Test
    fun eventWithNoPackageDoesNothing() {
        assertEquals(NONE, decide(null))
    }

    @Test
    fun fourthBounceInFiveSecondsBlocks() {
        assertEquals(listOf(BOUNCE, BOUNCE, BOUNCE, BLOCK), listOf(0L, 1000, 2000, 4999).map { decide("app.browser", it) })
    }

    @Test
    fun bouncesFiveSecondsOldDoNotCount() {
        for (nowMs in listOf(0L, 1000, 2000)) decide("app.browser", nowMs)
        assertEquals(BOUNCE, decide("app.browser", nowMs = 5000))
    }

    private companion object {
        const val OWN = "dev.aqsar.toddlerlock"
        const val KEYBOARD = "app.keyboard"
    }
}
