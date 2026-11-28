package dev.aqsar.toddlerlock

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import dev.aqsar.toddlerlock.core.Challenge
import kotlin.math.roundToInt

/** The parent check after a complete hold. The shield stays when the keypad closes. */
@SuppressLint("ViewConstructor")
class Keypad(
    context: Context,
    private val onRight: () -> Unit,
    private val onClose: () -> Unit,
) : LinearLayout(context) {
    private val prompt = text(20f)
    internal val code = text(40f).apply { letterSpacing = 0.3f }
    private val entry = text(32f)
    internal val keys =
        List(10) { digit ->
            Button(context).apply {
                text = context.getString(R.string.keypad_digit, digit)
                setOnClickListener { type(digit) }
            }
        }
    private var challenge: Challenge? = null
    private val timeout =
        Runnable {
            log("Keypad closes after no entry")
            close()
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        visibility = GONE
        val padding = (24 * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        setBackgroundColor(TypedValue().also { context.theme.resolveAttribute(android.R.attr.colorBackground, it, true) }.data)
        addView(prompt)
        addView(code)
        addView(entry)
        addView(
            GridLayout(context).apply {
                columnCount = 3
                for (digit in 1..9) addView(keys[digit])
                addView(Space(context))
                addView(keys[0])
            },
        )
    }

    /** [shown] holds the digits to copy, or null when the keypad asks for the PIN. */
    fun open(
        shown: String?,
        challenge: Challenge,
    ) {
        this.challenge = challenge
        prompt.setText(if (shown == null) R.string.keypad_pin_prompt else R.string.keypad_prompt)
        code.text = shown
        code.visibility = if (shown == null) GONE else VISIBLE
        entry.text = ""
        visibility = VISIBLE
        restartTimeout()
    }

    private fun type(digit: Int) {
        val challenge = challenge ?: return
        val result = challenge.type(digit)
        entry.text = context.getString(R.string.keypad_dot).repeat(challenge.typed)
        if (result != Challenge.Result.MORE) log("Unlock check: $result")
        when (result) {
            Challenge.Result.MORE -> {
                restartTimeout()
            }

            Challenge.Result.WRONG -> {
                prompt.setText(R.string.keypad_wrong)
                restartTimeout()
            }

            Challenge.Result.RIGHT -> {
                close()
                onRight()
            }

            Challenge.Result.FAILED -> {
                close()
            }
        }
    }

    // The keypad blocks the app and covers the video, so it closes when the parent stops typing.
    private fun restartTimeout() {
        removeCallbacks(timeout)
        postDelayed(timeout, TIMEOUT_MS)
    }

    private fun close() {
        removeCallbacks(timeout)
        challenge = null
        visibility = GONE
        onClose()
    }

    private fun text(size: Float) =
        TextView(context).apply {
            textSize = size
            gravity = Gravity.CENTER
        }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
