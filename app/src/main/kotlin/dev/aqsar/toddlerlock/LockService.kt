package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dev.aqsar.toddlerlock.core.Guard
import dev.aqsar.toddlerlock.core.SYSTEM_UI
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Touch
import dev.aqsar.toddlerlock.core.askAfterHold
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
            session?.let { setSession(it.expire()) }
            pauseMedia()
        }

    /** The package of the last app in front, in memory only, so the tile knows what to shield. */
    private var front: String? = null

    val locked get() = session != null

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopLock()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString()
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        // The shade and the keyboard sit over an app, so they do not change the app in front.
        if (pkg != null && pkg != SYSTEM_UI && pkg != keyboard) front = pkg
        val session = session ?: return
        when (guard.decide(session, pkg, packageName, keyboard, SystemClock.uptimeMillis())) {
            Guard.Action.NONE -> Unit
            Guard.Action.DISMISS_SHADE -> dismissShade()
            Guard.Action.BOUNCE -> bounce(pkg!!)
            Guard.Action.BLOCK -> setSession(session.blocked())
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
        dismissShade()
        guard = Guard()
        if (overlays == null) overlays = Overlays(this, prefs.holdSeconds * 1_000L).apply { show() }
        setSession(session)
    }

    /** A complete hold opens the parent panel, after the unlock check if one is set. */
    internal fun onHold() {
        val shield = overlays?.shield ?: return
        val ask = askAfterHold(prefs.check, prefs.pin, Random)
        if (ask == null) shield.openPanel() else shield.openKeypad(ask)
    }

    internal fun onKeypadRight() {
        overlays?.shield?.openPanel()
    }

    internal fun switchTouch() {
        session?.let { setSession(it.switchTouch()) }
    }

    internal fun moreTime() {
        session?.let { setSession(it.extend(SystemClock.elapsedRealtime(), MORE_TIME_MS)) }
    }

    fun stopLock() {
        handler.removeCallbacksAndMessages(null)
        overlays?.remove()
        overlays = null
        session = null
    }

    private fun setSession(session: Session) {
        this.session = session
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
        handler.postDelayed({ if (front == foreign) openHome() }, Guard.RECHECK_MS)
    }

    /** Opens the allowed app, or the child launcher when the session has several apps. */
    internal fun openHome() {
        val session = session ?: return
        val intent =
            if (session.multiApp) {
                Intent(this, ChildLauncherActivity::class.java)
            } else {
                session.allowed.firstOrNull()?.let(packageManager::getLaunchIntentForPackage)
            }
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(::startActivity)
    }

    private fun dismissShade() = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)

    companion object {
        private const val MORE_TIME_MS = 10 * 60_000L

        /** The connected service, for the tile and the tests. It is null while the service is off. */
        @SuppressLint("StaticFieldLeak") // Cleared in onUnbind, so it never outlives the service.
        @Volatile
        var instance: LockService? = null
            private set
    }
}
