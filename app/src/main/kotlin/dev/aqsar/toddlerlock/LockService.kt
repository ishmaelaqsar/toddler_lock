package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dev.aqsar.toddlerlock.core.Guard
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Touch
import dev.aqsar.toddlerlock.core.askAfterHold
import dev.aqsar.toddlerlock.core.encode
import dev.aqsar.toddlerlock.core.frontAfter
import dev.aqsar.toddlerlock.core.isAway
import dev.aqsar.toddlerlock.core.restore
import kotlin.random.Random

class LockService : AccessibilityService() {
    internal var overlays: Overlays? = null
        private set
    internal var session: Session? = null
        private set
    private var guard = Guard()
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { Prefs(this) }
    private val expire =
        Runnable {
            log("Time is up")
            session?.let { setSession(it.expire()) }
            pauseMedia()
        }

    /** The package of the last app in front, in memory only, so the tile knows what to shield. */
    private var front: String? = null

    /** The package of the last window in front, so the guard knows if a foreign window stays. */
    private var topWindow: String? = null
    private val launchIcons = HashMap<String, Boolean>()

    /** The screen is off or the lock screen is up. The session stays, with no overlay. */
    internal var away = false
        private set

    // Handler time stops in deep sleep, so each screen event also schedules the time limit again.
    // The action does not matter, because the state comes from a live read.
    private val screen =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                val before = away
                away = awayNow()
                log("Screen ${intent.action?.substringAfterLast('.')}: away $before -> $away")
                session?.let(::setSession)
            }
        }

    val locked get() = session != null

    override fun onServiceConnected() {
        instance = this
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        // SystemUI, not the system server, sends USER_PRESENT, and a receiver that is not exported
        // might not get it. Only the system can send these protected broadcasts.
        registerReceiver(screen, filter, RECEIVER_EXPORTED)
        away = awayNow()
        val restored = restore(prefs.session, bootCount())
        log("Service connected: away $away, saved session $restored")
        restored?.let(::startLock)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        log("Service unbound")
        unregisterReceiver(screen)
        stopLock()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        syncAway()
        val pkg = event.packageName?.toString()
        val className = event.className?.toString()
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        topWindow = frontAfter(topWindow, pkg, keyboard) { true }
        front = frontAfter(front, pkg, keyboard, ::hasLaunchIcon)
        val session = session
        val action = session?.let { guard.decide(it, pkg, className, packageName, keyboard, away, SystemClock.uptimeMillis()) }
        log("Window $pkg/$className: app in front $front, guard ${action ?: "off"}")
        when (action) {
            null, Guard.Action.NONE -> Unit
            Guard.Action.DISMISS_SHADE -> dismissShade()
            Guard.Action.CLOSE_POWER_MENU -> closePowerMenu()
            Guard.Action.BOUNCE -> bounce(pkg!!)
            Guard.Action.BLOCK -> setSession(session!!.blocked())
        }
    }

    override fun onInterrupt() = Unit

    /** Shields the app in front, for the tile. */
    fun startShield() = startLock(Session.fromTile(front, packageName).withLimit(SystemClock.elapsedRealtime(), prefs.limitMs))

    /** Starts a touch-allowed session for the picked apps, and opens them. */
    fun startApps(allowed: Set<String>) {
        startLock(Session(allowed, Touch.ALLOWED).withLimit(SystemClock.elapsedRealtime(), prefs.limitMs))
        openHome()
    }

    internal fun startLock(session: Session) {
        away = awayNow()
        log("Lock starts: $session, away $away")
        if (!away) dismissShade()
        guard = Guard()
        setSession(session)
    }

    /** A complete hold opens the parent panel, after the unlock check if one is set. */
    internal fun onHold() {
        val shield = overlays?.shield ?: return
        val ask = askAfterHold(prefs.check, prefs.pin, Random)
        log("Hold complete: ${if (ask == null) "parent panel" else "unlock check"}")
        if (ask == null) shield.openPanel() else shield.openKeypad(ask)
    }

    internal fun onKeypadRight() {
        overlays?.shield?.openPanel()
    }

    internal fun switchTouch() {
        log("Parent panel: switch touch")
        session?.let { setSession(it.switchTouch()) }
    }

    internal fun moveIcon() {
        log("Parent panel: move the lock icon")
        overlays?.shield?.startMove()
    }

    internal fun moreTime() {
        log("Parent panel: more time")
        session?.let { setSession(it.extend(SystemClock.elapsedRealtime(), MORE_TIME_MS)) }
    }

    fun stopLock() {
        if (session != null) log("Lock ends")
        handler.removeCallbacksAndMessages(null)
        overlays?.remove()
        overlays = null
        session = null
        prefs.session = null
    }

    private fun setSession(session: Session) {
        this.session = session
        prefs.session = session.encode(bootCount())
        if (away) {
            if (overlays != null) log("Shield away")
            overlays?.remove()
            overlays = null
        } else if (overlays == null) {
            log("Shield shown")
            overlays = Overlays(this, prefs.holdSeconds * 1_000L).apply { show() }
        }
        log("Session $session")
        overlays?.shield?.show(session)
        handler.removeCallbacks(expire)
        val remainingMs = session.remainingMs(SystemClock.elapsedRealtime())
        if (remainingMs != null && !session.timeUp) handler.postDelayed(expire, remainingMs.coerceAtLeast(0))
    }

    // A paused video stops its sound, so the time-up screen is calm.
    private fun pauseMedia() {
        val audio = getSystemService(AudioManager::class.java)
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            audio.dispatchMediaKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PAUSE))
        }
    }

    // Back first, because it closes a foreign screen inside the allowed app, for example a browser tab.
    private fun bounce(foreign: String) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            log("After Back: window in front $topWindow")
            if (topWindow == foreign) openHome()
        }, Guard.RECHECK_MS)
    }

    private fun hasLaunchIcon(pkg: String) = launchIcons.getOrPut(pkg) { packageManager.getLaunchIntentForPackage(pkg) != null }

    /** Opens the allowed app, or the child launcher when the session has several apps. */
    internal fun openHome() {
        val session = session ?: return
        val intent =
            if (session.multiApp) {
                Intent(this, ChildLauncherActivity::class.java)
            } else {
                session.allowed.firstOrNull()?.let(packageManager::getLaunchIntentForPackage)
            }
        log("Open the allowed app: ${intent?.component ?: "no launch intent"}")
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(::startActivity)
    }

    private fun dismissShade() = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)

    private fun closePowerMenu() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        dismissShade()
    }

    // A window change follows each unlock and each lock screen, so a lost or early screen broadcast
    // cannot leave the shield away, or over the PIN pad.
    private fun syncAway() {
        val now = awayNow()
        if (now == away) return
        log("Away $away -> $now after a window event")
        away = now
        session?.let(::setSession)
    }

    private fun awayNow() =
        isAway(
            interactive = getSystemService(PowerManager::class.java).isInteractive,
            keyguardLocked = getSystemService(KeyguardManager::class.java).isKeyguardLocked,
        )

    private fun bootCount() = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)

    companion object {
        private const val MORE_TIME_MS = 10 * 60_000L

        /** The connected service, for the tile and the tests. It is null while the service is off. */
        @SuppressLint("StaticFieldLeak") // Cleared in onUnbind, so it never outlives the service.
        @Volatile
        var instance: LockService? = null
            private set
    }
}
