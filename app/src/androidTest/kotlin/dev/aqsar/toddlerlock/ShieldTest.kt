package dev.aqsar.toddlerlock

import android.app.Activity
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Point
import android.os.SystemClock
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * The taps go through the window order as a finger does. Each lock test repeats the gestures of a
 * control test, which proves that the escape works with no lock.
 */
@RunWith(AndroidJUnit4::class)
class ShieldTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        // Without this flag, the test harness turns LockService off.
        Configurator.getInstance().setUiAutomationFlags(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        device = UiDevice.getInstance(instrumentation)
        // The start of the instrumentation force-stops the app, and a force stop turns the service off.
        device.executeShellCommand("settings put secure enabled_accessibility_services $SERVICE")
        device.executeShellCommand("settings put secure accessibility_enabled 1")
        assertTrue("LockService is not connected", waitFor { LockService.instance != null })
    }

    @After
    fun tearDown() {
        onMain { LockService.instance?.stopLock() }
        device.executeShellCommand("cmd statusbar collapse")
        device.pressHome()
    }

    @Test
    fun controlHomeLeavesTheImmersiveFixture() {
        start(ImmersiveFixtureActivity::class.java)
        val home = revealHome()
        device.click(home.x, home.y)
        assertTrue(waitFor { !FixtureActivity.resumed })
    }

    @Test
    fun lockKeepsTheImmersiveFixture() {
        start(ImmersiveFixtureActivity::class.java)
        val home = revealHome()
        lock()
        swipeUpFromBottom()
        device.click(home.x, home.y)
        SystemClock.sleep(SETTLE_MS)
        assertTrue(FixtureActivity.resumed)
        assertEquals(0, FixtureActivity.touches.get())
    }

    @Test
    fun controlTopSwipeOpensTheShade() {
        start(PlainFixtureActivity::class.java)
        swipeDownFromTop()
        assertTrue(waitFor { shadeOpen() })
    }

    @Test
    fun lockClosesTheShade() {
        start(PlainFixtureActivity::class.java)
        lock()
        swipeDownFromTop()
        SystemClock.sleep(1_000)
        assertFalse(shadeOpen())
    }

    @Test
    fun holdAfterARevealEndsTheLock() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        val icon = onMain { centre(shield.holdRing) }
        device.click(device.displayWidth / 2, device.displayHeight / 2)
        device.swipe(icon.x, icon.y, icon.x, icon.y, HOLD_STEPS)
        assertTrue(waitFor { LockService.instance?.locked == false })
        assertEquals(0, FixtureActivity.touches.get())
        device.click(device.displayWidth / 2, device.displayHeight / 2)
        assertTrue(waitFor { FixtureActivity.touches.get() == 1 })
    }

    @Test
    fun restingPressWithNoRevealKeepsTheLock() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        val icon = onMain { centre(shield.holdRing) }
        device.swipe(icon.x, icon.y, icon.x, icon.y, RESTING_STEPS)
        assertTrue(LockService.instance?.locked == true)
        assertEquals(0, FixtureActivity.touches.get())
    }

    private fun start(fixture: Class<out Activity>) {
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, fixture).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertTrue(waitFor { FixtureActivity.resumed })
        device.waitForIdle()
    }

    private fun lock(): ShieldView {
        val shield =
            onMain {
                LockService.instance!!
                    .apply { startLock() }
                    .overlays!!
                    .shield
            }
        assertTrue(waitFor { onMain { shield.isLaidOut } })
        FixtureActivity.touches.set(0)
        return shield
    }

    private fun revealHome(): Point {
        swipeUpFromBottom()
        val home = device.wait(Until.findObject(By.desc("Home")), TIMEOUT_MS)
        assertNotNull("No Home button after the swipe", home)
        return home.visibleCenter
    }

    private fun swipeUpFromBottom() =
        device.swipe(device.displayWidth / 2, device.displayHeight - 1, device.displayWidth / 2, device.displayHeight / 2, SWIPE_STEPS)

    private fun swipeDownFromTop() =
        device.swipe(device.displayWidth / 2, 0, device.displayWidth / 2, device.displayHeight / 2, SWIPE_STEPS)

    private fun shadeOpen() =
        device.executeShellCommand("dumpsys window").lineSequence().any { "mCurrentFocus" in it && "NotificationShade" in it }

    private fun centre(view: View): Point {
        val location = IntArray(2).also(view::getLocationOnScreen)
        return Point(location[0] + view.width / 2, location[1] + view.height / 2)
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(block()) }
        return result.get()
    }

    private fun waitFor(condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (!condition()) {
            if (SystemClock.uptimeMillis() > end) return false
            SystemClock.sleep(100)
        }
        return true
    }

    private companion object {
        const val SERVICE = "dev.aqsar.toddlerlock/.LockService"
        const val TIMEOUT_MS = 15_000L
        const val SETTLE_MS = 2_000L
        const val SWIPE_STEPS = 20

        // UI Automator injects one step each 5 ms, so these presses last about 2.5 and 5 seconds.
        const val HOLD_STEPS = 500
        const val RESTING_STEPS = 1_000
    }
}
