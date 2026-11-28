package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Region
import android.graphics.RegionIterator
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dev.aqsar.toddlerlock.core.Box
import dev.aqsar.toddlerlock.core.Edge
import dev.aqsar.toddlerlock.core.Pin
import dev.aqsar.toddlerlock.core.SYSTEM_UI
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Touch
import dev.aqsar.toddlerlock.core.UnlockCheck
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference
import java.util.regex.Pattern

/**
 * The taps go through the window order as a finger does. Each lock test repeats the gestures of a
 * control test, which proves that the escape works with no lock.
 */
@RunWith(AndroidJUnit4::class)
class ShieldTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var device: UiDevice
    private val prefs by lazy { Prefs(instrumentation.targetContext) }
    private var holdNote = "No hold ran."
    private var pinSet = false
    private var lockScreenOff = false
    private var screenCycled = false
    private val middle by lazy { Point(display.centerX(), display.centerY()) }
    private val topEdge by lazy { Point(display.centerX(), display.top) }
    private val bottomEdge by lazy { Point(display.centerX(), display.bottom - 1) }

    // UiDevice.displayHeight might leave out the taskbar, so the gestures use the full display.
    private val display by lazy {
        instrumentation.targetContext
            .getSystemService(WindowManager::class.java)
            .maximumWindowMetrics.bounds
    }

    @Before
    fun setUp() {
        // Without this flag, the test harness turns LockService off.
        Configurator.getInstance().setUiAutomationFlags(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        device = UiDevice.getInstance(instrumentation)
        device.executeShellCommand("logcat -c")
        // A session that an earlier run saved comes back when the service connects.
        prefs.session = null
        // The start of the instrumentation force-stops the app, and a force stop turns the service off.
        device.executeShellCommand("settings put secure enabled_accessibility_services $SERVICE")
        device.executeShellCommand("settings put secure accessibility_enabled 1")
        assertTrue("LockService is not connected", waitFor { LockService.instance != null })
        // After a PIN test, the emulator can lose 3-button navigation, and the bar then has no Home button.
        device.executeShellCommand("cmd overlay enable-exclusive --category $THREE_BUTTON")
        assertSoon("Navigation mode", "0") { device.executeShellCommand("settings get secure navigation_mode").trim() }
        // Each test starts from the default settings, whatever an earlier test set.
        prefs.limitMinutes = 0
        prefs.check = UnlockCheck.HOLD_ONLY
        prefs.holdSeconds = 2
        prefs.pin = null
        prefs.iconPlace = null
    }

    @After
    fun tearDown() {
        device.wakeUp()
        // A PIN lock screen does not go with `wm dismiss-keyguard`.
        if (pinSet) device.executeShellCommand("locksettings clear --old $PIN")
        if (lockScreenOff) device.executeShellCommand("locksettings set-disabled false")
        device.executeShellCommand("wm dismiss-keyguard")
        onMain { LockService.instance?.stopLock() }
        device.executeShellCommand("cmd statusbar collapse")
        // In CI, after a screen cycle, the taskbar showed no navigation buttons in every later test.
        // A new launcher process builds the taskbar again, and Home starts it.
        if (screenCycled) device.executeShellCommand("am force-stop ${device.launcherPackageName}")
        device.pressHome()
        // The next test must not start its fixture during the animation to the home screen.
        device.waitForIdle()
    }

    @Test
    fun controlHomeLeavesTheImmersiveFixture() {
        start(ImmersiveFixtureActivity::class.java)
        val home = revealHome()
        tapAt(home, lockTakes = false)
        assertSoon("Fixture in front after the tap on Home", false, detail = ::inFront) { FixtureActivity.resumed }
    }

    @Test
    fun lockKeepsTheImmersiveFixture() {
        start(ImmersiveFixtureActivity::class.java)
        val home = revealHome()
        lock()
        swipeUpFromBottom(lockTakes = true)
        tapAt(home, lockTakes = true)
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Fixture in front after the tap on Home. ${inFront()}", true, FixtureActivity.resumed)
        assertEquals("Fixture touches", 0, FixtureActivity.touches.get())
    }

    @Test
    fun controlTopSwipeOpensTheShade() {
        start(PlainFixtureActivity::class.java)
        swipeDownFromTop(lockTakes = false)
        assertSoon("Shade open after the top swipe", true, detail = ::focus) { shadeOpen() }
    }

    @Test
    fun lockClosesTheShade() {
        start(PlainFixtureActivity::class.java)
        lock()
        swipeDownFromTop(lockTakes = true)
        SystemClock.sleep(1_000)
        assertEquals("Shade open under the lock. ${focus()}", false, shadeOpen())
    }

    @Test
    fun holdThenEndLockEndsTheLock() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        hold(shield, revealAt = middle)
        waitShown(shield.panel)
        tap(shield.panel.endLock)
        assertSoon("Locked after End lock", false) { LockService.instance?.locked }
        assertEquals("Fixture touches before the tap", 0, FixtureActivity.touches.get())
        waitLockGone()
        tapAt(middle, lockTakes = false)
        assertSoon("Fixture touches after one tap", 1) { FixtureActivity.touches.get() }
    }

    @Test
    fun restingPressWithNoRevealKeepsTheLock() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        val icon = onMain { centre(shield.holdRing) }
        press(icon, RESTING_MS)
        assertEquals("Locked after the resting press", true, LockService.instance?.locked)
        assertEquals("Panel shown after the resting press", false, onMain { shield.panel.isShown })
        assertEquals("Fixture touches", 0, FixtureActivity.touches.get())
    }

    @Test
    fun controlHomeLeavesThePlainFixture() {
        start(PlainFixtureActivity::class.java)
        val home = homeButton()
        tapAt(home, lockTakes = false)
        assertSoon("Fixture in front after the tap on Home", false, detail = ::inFront) { FixtureActivity.resumed }
    }

    @Test
    fun allowedSessionPassesContentTapsAndBlocksTheBars() {
        start(PlainFixtureActivity::class.java)
        val home = homeButton()
        lock(Touch.ALLOWED)
        tapAt(middle, lockTakes = false)
        assertSoon("Fixture touches after a content tap", 1) { FixtureActivity.touches.get() }
        tapAt(home, lockTakes = true)
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Fixture in front after the tap on Home. ${inFront()}", true, FixtureActivity.resumed)
        swipeDownFromTop(lockTakes = true)
        SystemClock.sleep(1_000)
        assertEquals("Shade open under the lock. ${focus()}", false, shadeOpen())
    }

    @Test
    fun controlForeignAppStaysInFront() {
        start(PlainFixtureActivity::class.java)
        startSettings()
        SystemClock.sleep(GUARD_MS)
        assertEquals("Fixture in front after Settings started. ${inFront()}", false, FixtureActivity.resumed)
    }

    @Test
    fun guardReturnsFromAForeignApp() {
        start(PlainFixtureActivity::class.java)
        lock(Touch.ALLOWED)
        val startedMs = SystemClock.uptimeMillis()
        startSettings()
        val gone = waitFor(GUARD_MS) { device.currentPackageName.let { it != null && it != SETTINGS } }
        val goneMs = SystemClock.uptimeMillis() - startedMs
        // The guard opens the launch activity of the allowed package, which is not the fixture. Its
        // cold start can take longer than the guard.
        val back = waitFor { onMain { resumedActivity() } != null }
        val backMs = SystemClock.uptimeMillis() - startedMs
        val times = "Settings left the front: $gone, after $goneMs ms. The allowed app came back: $back, after $backMs ms."
        val service = LockService.instance
        val state = "Service away: ${service?.away}, touch: ${service?.session?.touch}. ${appLog()}"
        assertTrue("$times $state ${inFront()}", gone && back)
    }

    @Test
    fun holdThenEndLockInAnAllowedSession() {
        start(PlainFixtureActivity::class.java)
        val shield = lock(Touch.ALLOWED)
        hold(shield, revealAt = bottomStrip(shield))
        waitShown(shield.panel)
        tap(shield.panel.endLock)
        assertSoon("Locked after End lock", false) { LockService.instance?.locked }
        assertEquals("Fixture touches", 0, FixtureActivity.touches.get())
    }

    @Test
    fun timeUpScreenBlocksAContentTap() {
        start(PlainFixtureActivity::class.java)
        val shield = lock(Touch.ALLOWED, limitMs = SHORT_LIMIT_MS)
        waitShown(shield.done)
        // The tap runs even when the window list never shows the change, so the result tells a stale
        // list from a tap that passes.
        val listed = waitFor { lockRegion()?.contains(middle.x, middle.y) == true }
        val windows = windowList()
        device.click(middle.x, middle.y)
        SystemClock.sleep(SETTLE_MS)
        val touches = FixtureActivity.touches.get()
        assertEquals("Fixture touches on the time-up screen. Window list takes the middle: $listed. $windows", 0, touches)
    }

    @Test
    fun allowTouchInThePanelPassesAContentTap() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        hold(shield, revealAt = middle)
        waitShown(shield.panel)
        tap(shield.panel.touch)
        assertSoon("Touch mode after Allow touch", Touch.ALLOWED) { LockService.instance?.session?.touch }
        tapAt(middle, lockTakes = false)
        assertSoon("Fixture touches after a content tap", 1) { FixtureActivity.touches.get() }
        assertEquals("Locked after the content tap", true, LockService.instance?.locked)
    }

    @Test
    fun digitsCheckOpensThePanel() {
        prefs.check = UnlockCheck.DIGITS
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        hold(shield, revealAt = middle)
        waitShown(shield.keypad)
        for (digit in onMain {
            shield.keypad.code.text
                .toString()
        }) {
            tap(shield.keypad.keys[digit.digitToInt()])
        }
        waitShown(shield.panel)
    }

    @Test
    fun pinCheckOpensThePanel() {
        prefs.check = UnlockCheck.PIN
        prefs.pin = Pin.create("2468", ByteArray(Pin.SALT_BYTES))
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        hold(shield, revealAt = middle)
        waitShown(shield.keypad)
        assertEquals("Code shown for the PIN check", false, onMain { shield.keypad.code.isShown })
        for (digit in "2468") tap(shield.keypad.keys[digit.digitToInt()])
        waitShown(shield.panel)
    }

    // A PIN, as on a family tablet, so the screen always comes on locked.
    @Test
    fun lockScreenTakesTheShieldAwayUntilTheUnlock() {
        setPin()
        start(PlainFixtureActivity::class.java)
        lock()
        val service = LockService.instance!!
        screenOff()
        assertSoon("Overlay present with the screen off", false) { onMain { service.overlays != null } }
        device.wakeUp()
        assertSoon("Lock screen locked after the wake", true) { keyguardLocked() }
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Overlay present over the lock screen", false, onMain { service.overlays != null })
        unlockWithPin()
        assertSoon("Shield laid out after the unlock", true) { onMain { service.overlays?.shield?.isLaidOut == true } }
        assertEquals("Locked after the unlock", true, service.locked)
        assertSoon("Fixture in front after the unlock", true, detail = ::inFront) { FixtureActivity.resumed }
        device.waitForIdle()
        FixtureActivity.touches.set(0)
        tapAt(middle, lockTakes = true)
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Fixture touches after the unlock", 0, FixtureActivity.touches.get())
    }

    @Test
    fun tileLocksAfterAScreenLockAndUnlock() {
        setPin()
        start(PlainFixtureActivity::class.java)
        screenOff()
        device.wakeUp()
        assertSoon("Lock screen locked after the wake", true) { keyguardLocked() }
        unlockWithPin()
        assertSoon("Fixture in front after the unlock", true, detail = ::inFront) { FixtureActivity.resumed }
        val service = LockService.instance!!
        onMain { service.startShield() }
        assertSoon("Shield laid out after the tile", true) { onMain { service.overlays?.shield?.isLaidOut == true } }
        device.waitForIdle()
        FixtureActivity.touches.set(0)
        tapAt(middle, lockTakes = true)
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Fixture touches after the tile", 0, FixtureActivity.touches.get())
    }

    // With no lock screen, a new shield comes at once after the wake, while the old hold still runs.
    @Test
    fun holdDoesNotOutliveTheShield() {
        device.executeShellCommand("locksettings set-disabled true")
        lockScreenOff = true
        prefs.holdSeconds = 5
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        val service = LockService.instance!!
        val icon = onMain { centre(shield.holdRing) }
        tapAt(middle, lockTakes = true)
        val down = SystemClock.uptimeMillis()
        inject(down, down, MotionEvent.ACTION_DOWN, icon)
        screenOff()
        // Android can skip a short screen-off. The old shield then stays, and the hold on it is real.
        assertSoon("Overlay present with the screen off", false) { onMain { service.overlays != null } }
        device.wakeUp()
        assertSoon("New shield laid out after the wake", true) {
            onMain { service.overlays?.shield.let { it != null && it !== shield && it.isLaidOut } }
        }
        val newShieldMs = SystemClock.uptimeMillis() - down
        assertTrue("New shield after $newShieldMs ms, not within the hold time", newShieldMs < prefs.holdSeconds * 1_000L)
        SystemClock.sleep(down + prefs.holdSeconds * 1_000L + HOLD_MARGIN_MS - SystemClock.uptimeMillis())
        val panel =
            onMain {
                service.overlays
                    ?.shield
                    ?.panel
                    ?.isShown
            }
        // The window of the down event is gone, so the system can drop this up event.
        val up = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, icon.x.toFloat(), icon.y.toFloat(), 0)
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        uiAutomation().injectInputEvent(up, true)
        up.recycle()
        assertEquals("Panel shown on the new shield after the old hold time", false, panel)
        assertEquals("Locked after the old hold time", true, service.locked)
    }

    @Test
    fun movedIconUnlocksAtItsNewPlace() {
        start(PlainFixtureActivity::class.java)
        val shield = lock()
        hold(shield, revealAt = middle)
        waitShown(shield.panel)
        tap(shield.panel.moveIcon)
        waitShown(shield.moveHint)
        drag(onMain { centre(shield.holdRing) }, Point(display.left + display.width() / 10, display.top + 1))
        assertSoon("Edge of the saved place", Edge.TOP) { prefs.iconPlace?.edge }
        assertSoon("Top of the lock icon", 0) { onMain { shield.holdRing.top } }
        hold(shield, revealAt = middle)
        waitShown(shield.panel)
    }

    @Test
    fun controlPowerMenuOpens() {
        start(PlainFixtureActivity::class.java)
        openPowerMenu()
        val open = waitFor { powerMenuOpen() }
        assertTrue("The power menu is not shown. ${screen()}", open)
        device.pressBack()
    }

    @Test
    fun lockClosesThePowerMenu() {
        start(PlainFixtureActivity::class.java)
        lock(Touch.ALLOWED)
        openPowerMenu()
        SystemClock.sleep(SETTLE_MS)
        assertEquals("Power menu open under the lock", false, powerMenuOpen())
        assertEquals("Locked after the power menu", true, LockService.instance?.locked)
    }

    private fun start(fixture: Class<out Activity>) {
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, fixture).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertSoon("Fixture in front after the start", true, detail = ::inFront) { FixtureActivity.resumed }
        device.waitForIdle()
    }

    // A shield test keeps no app, so the guard only closes the shade. A touch-allowed test keeps the
    // fixture, so the guard is on.
    private fun lock(
        touch: Touch = Touch.BLOCKED,
        limitMs: Long? = null,
    ): ShieldView {
        val allowed = if (touch == Touch.BLOCKED) emptySet() else setOf(instrumentation.targetContext.packageName)
        val session = Session(allowed, touch).withLimit(SystemClock.elapsedRealtime(), limitMs)
        val shield =
            onMain {
                LockService.instance!!
                    .apply { startLock(session) }
                    .overlays!!
                    .shield
            }
        assertSoon("Shield laid out", true) { onMain { shield.isLaidOut } }
        // A gesture at once after the start must reach the lock window, not the window under it.
        waitLockTakes(if (touch == Touch.BLOCKED) middle else bottomStrip(shield), lockTakes = true)
        device.waitForIdle()
        FixtureActivity.touches.set(0)
        return shield
    }

    /** A tap that reveals the icon, then a press on it for longer than the hold time. */
    private fun hold(
        shield: ShieldView,
        revealAt: Point,
    ) {
        val icon = onMain { centre(shield.holdRing) }
        waitLockTakes(revealAt, lockTakes = true)
        val atReveal = "At the reveal tap: ${inFront()} ${windowList()}"
        device.click(revealAt.x, revealAt.y)
        var opened: String? = null
        press(icon, prefs.holdSeconds * 1_000L + HOLD_MARGIN_MS) { elapsedMs ->
            val dialog = onMain { listOf(shield.panel, shield.keypad).firstOrNull { it.isShown } }
            if (opened == null && dialog != null) opened = "${dialog.javaClass.simpleName} opened $elapsedMs ms into the press."
        }
        val missed = "No dialog opened during the press, so the hold did not complete."
        holdNote = opened ?: "$missed $atReveal After the press: ${inFront()}"
    }

    /**
     * A finger on the lock window at [point] for [ms] on the clock. A UI Automator swipe counts
     * steps, and a step time differs between machines.
     */
    private fun press(
        point: Point,
        ms: Long,
        during: (elapsedMs: Long) -> Unit = {},
    ) {
        waitLockTakes(point, lockTakes = true)
        val down = SystemClock.uptimeMillis()
        inject(down, down, MotionEvent.ACTION_DOWN, point)
        while (SystemClock.uptimeMillis() - down < ms) {
            during(SystemClock.uptimeMillis() - down)
            SystemClock.sleep(POLL_MS)
        }
        inject(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point)
    }

    /** A finger from [from] to [to] on the lock window, with moves that the clock times. */
    private fun drag(
        from: Point,
        to: Point,
    ) {
        waitLockTakes(from, lockTakes = true)
        val down = SystemClock.uptimeMillis()
        inject(down, down, MotionEvent.ACTION_DOWN, from)
        for (step in 1..DRAG_STEPS) {
            SystemClock.sleep(DRAG_STEP_MS)
            val point = Point(from.x + (to.x - from.x) * step / DRAG_STEPS, from.y + (to.y - from.y) * step / DRAG_STEPS)
            inject(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, point)
        }
        inject(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, to)
    }

    private fun inject(
        downTime: Long,
        eventTime: Long,
        action: Int,
        point: Point,
    ) {
        val event = MotionEvent.obtain(downTime, eventTime, action, point.x.toFloat(), point.y.toFloat(), 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        val injected = uiAutomation().injectInputEvent(event, true)
        event.recycle()
        assertTrue("The injection of ${MotionEvent.actionToString(action)} failed", injected)
    }

    private fun tap(view: View) = tapAt(onMain { centre(view) }, lockTakes = true)

    /** A tap that the lock window takes, or lets pass to the window under it, as [lockTakes] says. */
    private fun tapAt(
        point: Point,
        lockTakes: Boolean,
    ) {
        waitLockTakes(point, lockTakes)
        device.click(point.x, point.y)
    }

    private fun waitShown(view: View) {
        val shown = waitFor { onMain { view.isShown } }
        assertTrue("${view.javaClass.simpleName} is not shown. $holdNote Locked: ${LockService.instance?.locked}. ${appLog()}", shown)
    }

    private fun startSettings() {
        val output = device.executeShellCommand("am start -W -a android.settings.SETTINGS")
        assertTrue(output, "Status: ok" in output)
    }

    /** The Home button of a fixture that shows its bars. */
    private fun homeButton() = findHome(TIMEOUT_MS) ?: throw AssertionError("No Home button. ${screen()}")

    // A reveal can miss on the emulator. Each swipe gets its own wait, longer than the time the
    // transient bar stays, and a fixed number of tries still fails when the bar never shows Home.
    private fun revealHome(): Point {
        assertSoon("Fixture bars hidden", true, detail = ::screen) { onMain { barsHidden() } }
        repeat(REVEAL_TRIES) {
            swipeUpFromBottom(lockTakes = false)
            findHome(REVEAL_WAIT_MS)?.let { return it }
        }
        throw AssertionError("No Home button after $REVEAL_TRIES swipes. ${screen()}")
    }

    /**
     * The centre of the Home button. The bar redraws its nodes, so a node can go stale before the
     * read, and a stale node means a new lookup.
     */
    private fun findHome(timeoutMs: Long): Point? {
        var centre: Point? = null
        waitFor(timeoutMs) {
            centre =
                try {
                    (device.findObject(By.desc("Home")) ?: device.findObject(By.res(HOME_ID)))?.visibleCenter
                } catch (e: StaleObjectException) {
                    null
                }
            centre != null
        }
        return centre
    }

    private fun swipeUpFromBottom(lockTakes: Boolean) {
        waitLockTakes(bottomEdge, lockTakes)
        device.swipe(bottomEdge.x, bottomEdge.y, middle.x, middle.y, SWIPE_STEPS)
    }

    private fun swipeDownFromTop(lockTakes: Boolean) {
        waitLockTakes(topEdge, lockTakes)
        device.swipe(topEdge.x, topEdge.y, middle.x, middle.y, SWIPE_STEPS)
    }

    /** Runs on the main thread. Null when no activity of the app under test is in front. */
    private fun resumedActivity(): Activity? =
        ActivityLifecycleMonitorRegistry
            .getInstance()
            .getActivitiesInStage(Stage.RESUMED)
            .firstOrNull()

    /** Runs on the main thread. Null when no activity is in front. */
    private fun fixtureInsets(): WindowInsets? = resumedActivity()?.window?.decorView?.rootWindowInsets

    private fun inFront(): String {
        val activity = onMain { resumedActivity()?.javaClass?.simpleName }
        return "In front: ${device.currentPackageName}, activity of this app: $activity."
    }

    private fun barsHidden() =
        fixtureInsets()?.let { !it.isVisible(WindowInsets.Type.navigationBars()) && !it.isVisible(WindowInsets.Type.statusBars()) } == true

    /** The screen state for a failure message: the bars of the fixture, the windows, and the taskbar nodes. */
    private fun screen(): String {
        val bars =
            onMain {
                fixtureInsets()?.let {
                    "navigation bar ${it.isVisible(
                        WindowInsets.Type.navigationBars(),
                    )}, status bar ${it.isVisible(WindowInsets.Type.statusBars())}"
                } ?: "no activity in front"
            }
        val windows = uiAutomation().windows
        val names = windows.joinToString { "${it.title} (${it.root?.packageName})" }
        val taskbar = windows.firstOrNull { it.title?.toString() == "Taskbar" }?.root
        // The launcher's taskbar keeps its state as named flags, and its own navigation mode, which
        // show why it hides a button.
        val flags =
            device
                .executeShellCommand("dumpsys activity service TouchInteractionService")
                .lineSequence()
                .filter { "mState=" in it || "FLAG_" in it || "avigation" in it || "ThreeButton" in it }
                .take(MAX_STATE_LINES)
                .joinToString(" | ") { it.trim() }
        return "Fixture bars visible: $bars. Windows: $names. Taskbar state: $flags. " +
            "Taskbar nodes: ${taskbar?.let(::nodes) ?: "no Taskbar window"}."
    }

    /** Every node under [root], with its bounds and visibility, up to [MAX_NODES]. */
    private fun nodes(root: AccessibilityNodeInfo): String {
        val lines = mutableListOf<String>()

        fun visit(node: AccessibilityNodeInfo) {
            if (lines.size >= MAX_NODES) return
            val bounds = Rect().also(node::getBoundsInScreen).toShortString()
            val visible = if (node.isVisibleToUser) "visible" else "hidden"
            lines += "${node.viewIdResourceName} '${node.contentDescription ?: node.text ?: ""}' $bounds $visible"
            for (i in 0 until node.childCount) node.getChild(i)?.let(::visit)
        }
        visit(root)
        return lines.joinToString("; ")
    }

    private fun uiAutomation() = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)

    private fun keyguardLocked() = instrumentation.targetContext.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** The last lines of the app log of this test. The setup clears the log, so earlier tests do not show. */
    private fun appLog() =
        device
            .executeShellCommand("logcat -d -s $TAG:I")
            .lines()
            .filter { TAG in it }
            .takeLast(MAX_LOG_LINES)
            .joinToString(prefix = "App log: ", separator = " | ") { it.substringAfter("$TAG: ") }

    private fun screenOff() {
        screenCycled = true
        device.sleep()
    }

    private fun setPin() {
        device.executeShellCommand("locksettings set-pin $PIN")
        pinSet = true
    }

    /** Opens the PIN pad and types the PIN, as the parent does. */
    private fun unlockWithPin() {
        device.executeShellCommand("wm dismiss-keyguard")
        val pad = device.wait(Until.hasObject(By.res(SYSTEM_UI, "pinEntry")), PIN_PAD_MS)
        device.executeShellCommand("input text $PIN")
        device.executeShellCommand("input keyevent KEYCODE_ENTER")
        assertSoon("Lock screen locked after the PIN, PIN pad found: $pad", false, detail = ::screen) { keyguardLocked() }
    }

    /** The centre of the bottom strip. A measure that runs before the bar is known gives no strip. */
    private fun bottomStrip(shield: ShieldView): Point {
        assertSoon("Bottom strip measured", true, detail = ::windowList) { onMain { shield.strips.bottom } != null }
        return centre(onMain { shield.strips.bottom }!!)
    }

    /** Opens the power menu as a long press of the power key does, and checks the class name that the guard reads. */
    private fun openPowerMenu() {
        val automation = uiAutomation()
        val seen = mutableListOf<String>()
        try {
            automation.executeAndWaitForEvent(
                { automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) },
                { event ->
                    val window = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    val systemUi = window && event.packageName?.toString() == SYSTEM_UI
                    if (systemUi) seen += event.className.toString()
                    systemUi && event.className.toString().contains("globalactions", ignoreCase = true)
                },
                TIMEOUT_MS,
            )
        } catch (e: TimeoutException) {
            throw AssertionError("No power menu event. SystemUI window classes: $seen", e)
        }
    }

    private fun powerMenuOpen() = device.hasObject(By.pkg(SYSTEM_UI).text(POWER_MENU_TEXT))

    /**
     * The touchable region of the lock window in the window list, or null when the list has no lock
     * window. After a change, the view state is ahead of the windows that the input system has.
     */
    private fun lockRegion(): Region? =
        uiAutomation()
            .windows
            .firstOrNull { it.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            ?.let { window -> Region().also(window::getRegionInScreen) }

    /** Waits until the lock window takes a tap at [point], or lets it pass, as [lockTakes] says. With no lock window, a tap passes. */
    private fun waitLockTakes(
        point: Point,
        lockTakes: Boolean,
    ) = assertSoon("Lock window takes a tap at ${point.x},${point.y}", lockTakes, detail = ::windowList) {
        lockRegion()?.contains(point.x, point.y) ?: false
    }

    private fun waitLockGone() = assertSoon("Lock window in the window list", false, detail = ::windowList) { lockRegion() != null }

    private fun windowList() =
        uiAutomation().windows.joinToString(prefix = "Windows: ", postfix = ".") {
            "${it.title} type ${it.type} region ${rects(Region().also(it::getRegionInScreen))}"
        }

    private fun rects(region: Region): String {
        val iterator = RegionIterator(region)
        val rect = Rect()
        val parts = mutableListOf<String>()
        while (iterator.next(rect)) parts += rect.toShortString()
        return parts.joinToString(" + ")
    }

    private fun focus(): String? {
        val lines = device.executeShellCommand("dumpsys window").lineSequence()
        return lines.firstOrNull { "mCurrentFocus" in it }?.trim()
    }

    private fun shadeOpen() =
        device.executeShellCommand("dumpsys window").lineSequence().any { "mCurrentFocus" in it && "NotificationShade" in it }

    private fun centre(box: Box) = Point((box.left + box.right) / 2, (box.top + box.bottom) / 2)

    private fun centre(view: View): Point {
        val location = IntArray(2).also(view::getLocationOnScreen)
        return Point(location[0] + view.width / 2, location[1] + view.height / 2)
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(block()) }
        return result.get()
    }

    /** Waits until [read] gives [expected]. The failure message has the value from the last read. */
    private fun <T> assertSoon(
        message: String,
        expected: T,
        timeoutMs: Long = TIMEOUT_MS,
        detail: () -> String? = { "" },
        read: () -> T,
    ) {
        var seen = read()
        waitFor(timeoutMs) { read().also { seen = it } == expected }
        if (seen != expected) fail("$message: expected $expected, saw $seen. ${detail()} ${appLog()}")
    }

    private fun waitFor(
        timeoutMs: Long = TIMEOUT_MS,
        condition: () -> Boolean,
    ): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() > end) return false
            SystemClock.sleep(100)
        }
        return true
    }

    private companion object {
        const val SERVICE = "dev.aqsar.toddlerlock/.LockService"
        const val SETTINGS = "com.android.settings"
        const val TIMEOUT_MS = 15_000L
        const val SETTLE_MS = 2_000L
        const val GUARD_MS = 2_000L
        const val SHORT_LIMIT_MS = 2_000L
        const val SWIPE_STEPS = 20
        const val REVEAL_TRIES = 3
        const val REVEAL_WAIT_MS = 4_000L
        const val MAX_NODES = 40
        const val MAX_STATE_LINES = 24
        const val MAX_LOG_LINES = 60
        const val THREE_BUTTON = "com.android.internal.systemui.navbar.threebutton"
        const val PIN = "1234"
        const val PIN_PAD_MS = 5_000L
        const val HOLD_MARGIN_MS = 1_000L
        const val RESTING_MS = 5_000L
        const val POLL_MS = 100L
        const val DRAG_STEPS = 10
        const val DRAG_STEP_MS = 20L
        val HOME_ID: Pattern = Pattern.compile(".*:id/home")
        val POWER_MENU_TEXT: Pattern = Pattern.compile("(?i)power off|restart")
    }
}
