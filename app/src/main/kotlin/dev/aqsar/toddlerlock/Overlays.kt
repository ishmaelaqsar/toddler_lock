package dev.aqsar.toddlerlock

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Region
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView
import dev.aqsar.toddlerlock.core.Ask
import dev.aqsar.toddlerlock.core.Box
import dev.aqsar.toddlerlock.core.Hold
import dev.aqsar.toddlerlock.core.IconPlace
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Strips
import dev.aqsar.toddlerlock.core.Touch
import dev.aqsar.toddlerlock.core.appsButtonBox
import dev.aqsar.toddlerlock.core.barSides
import dev.aqsar.toddlerlock.core.iconBox
import dev.aqsar.toddlerlock.core.navKnown
import dev.aqsar.toddlerlock.core.nearestPlace
import dev.aqsar.toddlerlock.core.strips
import kotlin.math.roundToInt

/** Adds and removes the overlay window of a lock. */
class Overlays(
    service: LockService,
    holdMs: Long,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    internal val shield = ShieldView(service, holdMs)

    // Not focusable, because a focusable overlay can pause a video player.
    // MATCH_PARENT keeps the shield at display size through a rotation.
    fun show() =
        windowManager.addView(
            shield,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
            },
        )

    fun remove() = windowManager.removeView(shield)
}

/**
 * The full-display window of a lock. With touch blocked, when the time is up, while the keypad or
 * the panel is open, while the parent moves the lock icon, or before the bars are measured, it takes
 * every touch. With touch allowed, it takes the touches on the bar strips only, and the rest go to
 * the app under it.
 */
@SuppressLint("ViewConstructor")
class ShieldView(
    private val service: LockService,
    holdMs: Long,
) : ViewGroup(service) {
    private val hold = Hold(holdMs, REVEAL_MS)
    private val themed = ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault_DayNight)
    internal val done =
        TextView(service).apply {
            setText(R.string.all_done)
            setTextColor(Color.WHITE)
            textSize = DONE_SP
            gravity = Gravity.CENTER
            visibility = GONE
        }
    internal val holdRing = HoldRing(service, hold)
    internal val moveHint =
        TextView(service).apply {
            setText(R.string.move_hint)
            setTextColor(Color.WHITE)
            setBackgroundColor(HINT_COLOUR)
            textSize = HINT_SP
            gravity = Gravity.CENTER
            val padding = (HINT_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(padding, padding, padding, padding)
            visibility = GONE
        }
    private val prefs = Prefs(service)
    internal val keypad = Keypad(themed, onRight = service::onKeypadRight, onClose = ::dialogClosed)
    internal val panel = ParentPanel(themed, service, onClose = ::dialogClosed)
    private val appsIcon = service.getDrawable(R.drawable.ic_apps)!!
    private val black = Paint().apply { color = Color.BLACK }
    private var session = Session(emptySet(), Touch.BLOCKED)
    internal var strips = Strips(null, null, null, null)
        private set
    private var sides = Box(0, 0, 0, 0)
    private var icon = Box(0, 0, 0, 0)
    private var apps = Box(0, 0, 0, 0)
    private var barsKnown = true
    private var moving = false
    private val finish =
        Runnable {
            if (hold.complete(SystemClock.uptimeMillis())) service.onHold()
        }
    private val remeasure = Runnable { requestLayout() }
    private val moveTimeout = Runnable { endMove(null) }

    init {
        setWillNotDraw(false)
        addView(done)
        addView(holdRing)
        addView(moveHint)
        addView(keypad)
        addView(panel)
    }

    /** A session change is a new touchable region and a redraw, with no window added or removed. */
    fun show(session: Session) {
        this.session = session
        done.visibility = if (session.timeUp) VISIBLE else GONE
        applyTouchableRegion()
        invalidate()
    }

    fun openKeypad(ask: Ask) {
        log("Keypad opens: ${if (ask.shown == null) "PIN" else "digits to copy"}")
        holdRing.visibility = INVISIBLE
        keypad.open(ask.shown, ask.challenge)
        applyTouchableRegion()
    }

    fun openPanel() {
        log("Parent panel opens")
        holdRing.visibility = INVISIBLE
        panel.open(session)
        applyTouchableRegion()
    }

    /** The next drag places the lock icon. When the finger lifts, the icon goes to the nearest bar. */
    fun startMove() {
        log("Icon move starts")
        moving = true
        holdRing.moving = true
        moveHint.visibility = VISIBLE
        applyTouchableRegion()
        postDelayed(moveTimeout, MOVE_TIMEOUT_MS)
    }

    private fun endMove(place: IconPlace?) {
        log("Icon move ends: ${place ?: "no change"}")
        removeCallbacks(moveTimeout)
        moving = false
        holdRing.moving = false
        moveHint.visibility = GONE
        if (place != null) prefs.iconPlace = place
        requestLayout()
        applyTouchableRegion()
    }

    // The icon follows the finger, so the parent sees where it goes.
    private fun move(event: MotionEvent) {
        val x = event.x.roundToInt()
        val y = event.y.roundToInt()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                removeCallbacks(moveTimeout)
                val left = (x - icon.width / 2).coerceIn(0, width - icon.width)
                val top = (y - icon.height / 2).coerceIn(0, height - icon.height)
                holdRing.layout(left, top, left + icon.width, top + icon.height)
            }

            MotionEvent.ACTION_UP -> {
                endMove(nearestPlace(x, y, width, height, sides))
            }

            MotionEvent.ACTION_CANCEL -> {
                endMove(null)
            }
        }
    }

    private fun dialogClosed() {
        if (!dialogOpen()) holdRing.visibility = VISIBLE
        applyTouchableRegion()
    }

    private fun dialogOpen() = keypad.visibility == VISIBLE || panel.visibility == VISIBLE

    @SuppressLint("DrawAllocation") // Measure runs on a size change or a dialog change, not on each frame.
    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        setMeasuredDimension(width, height)
        // The shield covers the bars, so it gets no bar insets of its own.
        val insets = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets
        val nav = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).toBox()
        sides =
            barSides(
                listOf(
                    WindowInsets.Type.tappableElement(),
                    WindowInsets.Type.mandatorySystemGestures(),
                    WindowInsets.Type.statusBars(),
                ).map { insets.getInsetsIgnoringVisibility(it).toBox() } + nav,
            )
        // A measure can run before the taskbar exists, and its strips would leave the bar open. The
        // shield then takes every touch until a later measure finds the bar.
        barsKnown = navKnown(nav)
        removeCallbacks(remeasure)
        if (!barsKnown) postDelayed(remeasure, REMEASURE_MS)
        val minSize = (MIN_BUTTON_DP * resources.displayMetrics.density).roundToInt()
        strips = strips(width, height, sides)
        apps = appsButtonBox(width, height, sides, minSize)
        icon = iconBox(prefs.iconPlace, width, height, sides, minSize, rtl = layoutDirection == LAYOUT_DIRECTION_RTL, apps)
        log("Measure ${width}x$height: navigation bar $nav, bars $sides, icon $icon${if (barsKnown) "" else ", bar not known: all touch"}")
        appsIcon.setBounds(
            apps.left + apps.width / 4,
            apps.top + apps.height / 4,
            apps.right - apps.width / 4,
            apps.bottom - apps.height / 4,
        )
        holdRing.measure(
            MeasureSpec.makeMeasureSpec(icon.width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(icon.height, MeasureSpec.EXACTLY),
        )
        done.measure(widthSpec, heightSpec)
        val atMostWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)
        val atMostHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST)
        keypad.measure(atMostWidth, atMostHeight)
        panel.measure(atMostWidth, atMostHeight)
        moveHint.measure(atMostWidth, atMostHeight)
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        if (!moving) holdRing.layout(icon.left, icon.top, icon.right, icon.bottom)
        done.layout(0, 0, r - l, b - t)
        centre(keypad)
        centre(panel)
        centre(moveHint)
        applyTouchableRegion()
    }

    private fun centre(child: View) {
        val left = (width - child.measuredWidth) / 2
        val top = (height - child.measuredHeight) / 2
        child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
    }

    // The navigation strips are opaque, so they replace the system bar as the bar the child sees.
    override fun onDraw(canvas: Canvas) {
        when {
            session.timeUp -> {
                canvas.drawColor(CALM_COLOUR)
            }

            session.touch == Touch.ALLOWED -> {
                canvas.fill(strips.bottom)
                canvas.fill(strips.left)
                canvas.fill(strips.right)
                if (showsApps()) appsIcon.draw(canvas)
            }
        }
    }

    // The shield routes each pointer itself. Child dispatch gives the icon no press while a hand is
    // already on the screen, and gives it a finger that lands elsewhere during a hold. The keypad and
    // the panel are plain views, so they get the normal dispatch.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (moving) {
            move(event)
            return true
        }
        if (dialogOpen()) return super.dispatchTouchEvent(event)
        val index = event.actionIndex
        val pointer = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(index)
                val y = event.getY(index)
                if (showsApps() && apps.contains(x, y)) service.openHome()
                if (hold.down(pointer, icon.contains(x, y), event.eventTime)) {
                    log("Hold starts")
                    postDelayed(finish, hold.holdMs)
                }
                holdRing.postInvalidateDelayed(REVEAL_MS)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val holding = hold.active
                hold.up(pointer)
                if (holding && !hold.active) log("Hold released early")
                if (!hold.active) removeCallbacks(finish)
            }

            MotionEvent.ACTION_CANCEL -> {
                if (hold.active) log("Hold cancelled by the system")
                hold.cancel()
                removeCallbacks(finish)
            }
        }
        holdRing.invalidate()
        return true
    }

    // A new shield follows after the screen comes back, and the service sends a complete hold to it.
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        log("Shield window removed${if (hold.active) ", hold cancelled" else ""}")
        removeCallbacks(finish)
        removeCallbacks(remeasure)
        removeCallbacks(moveTimeout)
        hold.cancel()
    }

    @SuppressLint("ClickableViewAccessibility") // With a dialog open, a touch outside its buttons stops here.
    override fun onTouchEvent(event: MotionEvent) = true

    private fun showsApps() = session.touch == Touch.ALLOWED && session.multiApp && !session.timeUp

    // Outside the region, a touch goes to the window under the shield. The full window is an explicit
    // region, not null: null resets through a separate window manager call (clearTouchableRegion), so
    // each state uses the same call.
    private fun applyTouchableRegion() {
        val boxes =
            if (session.touch == Touch.BLOCKED || session.timeUp || dialogOpen() || !barsKnown || moving) {
                listOf(Box(0, 0, width, height))
            } else {
                listOfNotNull(strips.top, strips.bottom, strips.left, strips.right, icon, apps.takeIf { showsApps() })
            }
        val region = Region().apply { for (box in boxes) op(box.left, box.top, box.right, box.bottom, Region.Op.UNION) }
        rootSurfaceControl?.setTouchableRegion(region)
    }

    private fun Canvas.fill(box: Box?) {
        if (box != null) drawRect(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), black)
    }

    private fun Insets.toBox() = Box(left, top, right, bottom)

    private companion object {
        const val REVEAL_MS = 3_000L
        const val REMEASURE_MS = 500L
        const val MOVE_TIMEOUT_MS = 10_000L
        const val HINT_SP = 20f
        const val HINT_PADDING_DP = 16
        const val HINT_COLOUR = 0xCC000000.toInt()
        const val MIN_BUTTON_DP = 48
        const val DONE_SP = 64f
        const val CALM_COLOUR = 0xFF27445C.toInt()
    }
}
