package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Region
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import dev.aqsar.toddlerlock.core.Box
import dev.aqsar.toddlerlock.core.Hold
import dev.aqsar.toddlerlock.core.Strips
import dev.aqsar.toddlerlock.core.Touch
import dev.aqsar.toddlerlock.core.appsButtonBox
import dev.aqsar.toddlerlock.core.barSides
import dev.aqsar.toddlerlock.core.lockIconBox
import dev.aqsar.toddlerlock.core.strips
import kotlin.math.roundToInt

/** Adds and removes the overlay window of a lock. */
class Overlays(
    service: AccessibilityService,
    onUnlock: () -> Unit,
    onApps: () -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    internal val shield = ShieldView(service, onUnlock, onApps)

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
 * The full-display window of a lock. With touch blocked, it takes every touch. With touch allowed,
 * it takes the touches on the bar strips only, and the rest go to the app under it.
 */
@SuppressLint("ViewConstructor")
class ShieldView(
    context: Context,
    private val onUnlock: () -> Unit,
    private val onApps: () -> Unit,
) : ViewGroup(context) {
    private val hold = Hold(HOLD_MS, REVEAL_MS)
    internal val holdRing = HoldRing(context, hold)
    private val appsIcon = context.getDrawable(R.drawable.ic_apps)!!
    private val black = Paint().apply { color = Color.BLACK }
    private var touch = Touch.BLOCKED
    private var appsButton = false
    internal var strips = Strips(null, null, null, null)
        private set
    private var icon = Box(0, 0, 0, 0)
    private var apps = Box(0, 0, 0, 0)
    private val finish =
        Runnable {
            if (hold.complete(SystemClock.uptimeMillis())) onUnlock()
        }

    init {
        setWillNotDraw(false)
        addView(holdRing)
    }

    /** A mode change is a new touchable region and a redraw, with no window added or removed. */
    fun setMode(
        touch: Touch,
        appsButton: Boolean,
    ) {
        this.touch = touch
        this.appsButton = appsButton
        applyTouchableRegion()
        invalidate()
    }

    @SuppressLint("DrawAllocation") // Measure runs only when the window attaches or changes size.
    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        setMeasuredDimension(width, height)
        // The shield covers the bars, so it gets no bar insets of its own.
        val insets = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets
        val sides =
            barSides(
                listOf(
                    WindowInsets.Type.navigationBars(),
                    WindowInsets.Type.tappableElement(),
                    WindowInsets.Type.mandatorySystemGestures(),
                    WindowInsets.Type.statusBars(),
                ).map { insets.getInsetsIgnoringVisibility(it).toBox() },
            )
        val minSize = (MIN_BUTTON_DP * resources.displayMetrics.density).roundToInt()
        strips = strips(width, height, sides)
        icon = lockIconBox(width, height, sides, minSize, rtl = layoutDirection == LAYOUT_DIRECTION_RTL)
        apps = appsButtonBox(width, height, sides, minSize)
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
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        holdRing.layout(icon.left, icon.top, icon.right, icon.bottom)
        applyTouchableRegion()
    }

    // The navigation strips are opaque, so they replace the system bar as the bar the child sees.
    override fun onDraw(canvas: Canvas) {
        if (touch == Touch.BLOCKED) return
        canvas.fill(strips.bottom)
        canvas.fill(strips.left)
        canvas.fill(strips.right)
        if (appsButton) appsIcon.draw(canvas)
    }

    // The shield routes each pointer itself. Child dispatch gives the icon no press while a hand is
    // already on the screen, and gives it a finger that lands elsewhere during a hold.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        val pointer = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(index)
                val y = event.getY(index)
                if (showsApps() && apps.contains(x, y)) onApps()
                if (hold.down(pointer, icon.contains(x, y), event.eventTime)) postDelayed(finish, HOLD_MS)
                holdRing.postInvalidateDelayed(REVEAL_MS)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                hold.up(pointer)
                if (!hold.active) removeCallbacks(finish)
            }

            MotionEvent.ACTION_CANCEL -> {
                hold.cancel()
                removeCallbacks(finish)
            }
        }
        holdRing.invalidate()
        return true
    }

    private fun showsApps() = touch == Touch.ALLOWED && appsButton

    // Outside the region, a touch goes to the window under the shield. A null region is the full window.
    private fun applyTouchableRegion() {
        val region =
            if (touch == Touch.BLOCKED) {
                null
            } else {
                Region().apply {
                    for (box in listOfNotNull(strips.top, strips.bottom, strips.left, strips.right, icon, apps.takeIf { appsButton })) {
                        op(box.left, box.top, box.right, box.bottom, Region.Op.UNION)
                    }
                }
            }
        rootSurfaceControl?.setTouchableRegion(region)
    }

    private fun Canvas.fill(box: Box?) {
        if (box != null) drawRect(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), black)
    }

    private fun Insets.toBox() = Box(left, top, right, bottom)

    private companion object {
        const val HOLD_MS = 2_000L
        const val REVEAL_MS = 3_000L
        const val MIN_BUTTON_DP = 48
    }
}
