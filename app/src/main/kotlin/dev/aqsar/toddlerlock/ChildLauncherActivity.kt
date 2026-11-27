package dev.aqsar.toddlerlock

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.Gravity
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import kotlin.math.roundToInt

/** The grid of the allowed apps, in a session with several apps. */
class ChildLauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A session has no way out for the child, so Back does nothing.
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {}
    }

    override fun onResume() {
        super.onResume()
        val session = LockService.instance?.session
        if (session == null) {
            finish()
            return
        }
        // An app can leave the device during a session.
        val apps =
            session.allowed
                .mapNotNull { runCatching { packageManager.getApplicationInfo(it, 0) }.getOrNull() }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        val grid =
            GridLayout(this).apply {
                columnCount = (resources.configuration.screenWidthDp / CELL_DP).coerceAtLeast(2)
                for (app in apps) addView(cell(app))
            }
        setContentView(
            ScrollView(this).apply {
                fitsSystemWindows = true
                addView(grid)
            },
        )
    }

    private fun cell(app: ApplicationInfo): LinearLayout {
        val density = resources.displayMetrics.density
        val padding = (PADDING_DP * density).roundToInt()
        val icon = (ICON_DP * density).roundToInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = (CELL_DP * density).roundToInt()
            setPadding(padding, padding, padding, padding)
            addView(ImageView(context).apply { setImageDrawable(app.loadIcon(packageManager)) }, LinearLayout.LayoutParams(icon, icon))
            addView(
                TextView(context).apply {
                    text = app.loadLabel(packageManager)
                    gravity = Gravity.CENTER
                    textSize = LABEL_SP
                },
            )
            setOnClickListener { packageManager.getLaunchIntentForPackage(app.packageName)?.let(::startActivity) }
        }
    }

    private companion object {
        const val CELL_DP = 160
        const val ICON_DP = 96
        const val PADDING_DP = 16
        const val LABEL_SP = 18f
    }
}
