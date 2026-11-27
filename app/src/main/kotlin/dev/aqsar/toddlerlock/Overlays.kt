package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import dev.aqsar.toddlerlock.core.Box
import dev.aqsar.toddlerlock.core.Hold
import dev.aqsar.toddlerlock.core.lockIconBox
import kotlin.math.roundToInt

/** Adds and removes the overlay windows of a lock. */
class Overlays(
    service: AccessibilityService,
    onUnlock: () -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    internal val shield = ShieldView(service, onUnlock)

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

/** The full-display window that takes every touch, so no touch reaches the app or the bars. */
@SuppressLint("ViewConstructor")
class ShieldView(
    context: Context,
    private val onUnlock: () -> Unit,
) : ViewGroup(context) {
    private val hold = Hold(HOLD_MS, REVEAL_MS)
    internal val holdRing = HoldRing(context, hold)
    private var icon = Box(0, 0, 0, 0)
    private val finish =
        Runnable {
            if (hold.complete(SystemClock.uptimeMillis())) onUnlock()
        }

    init {
        addView(holdRing)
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
        val nav =
            context
                .getSystemService(WindowManager::class.java)
                .maximumWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        icon =
            lockIconBox(
                width,
                height,
                Box(nav.left, nav.top, nav.right, nav.bottom),
                minSize = (MIN_ICON_DP * resources.displayMetrics.density).roundToInt(),
                rtl = layoutDirection == LAYOUT_DIRECTION_RTL,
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
    ) = holdRing.layout(icon.left, icon.top, icon.right, icon.bottom)

    // The shield routes each pointer itself. Child dispatch gives the icon no press while a hand is
    // already on the screen, and gives it a finger that lands elsewhere during a hold.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        val pointer = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val onIcon = icon.contains(event.getX(index), event.getY(index))
                if (hold.down(pointer, onIcon, event.eventTime)) postDelayed(finish, HOLD_MS)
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

    private companion object {
        const val HOLD_MS = 2_000L
        const val REVEAL_MS = 3_000L
        const val MIN_ICON_DP = 48
    }
}
