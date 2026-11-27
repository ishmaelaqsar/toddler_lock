package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** The app picker and the setup checklist. */
class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val boxes = mutableListOf<CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.start).setOnClickListener { start() }
        showApps()
        for (id in intArrayOf(R.id.accessibility_settings, R.id.accessibility_settings_others)) {
            findViewById<View>(id).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        findViewById<View>(R.id.app_info).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        findViewById<View>(R.id.add_tile).setOnClickListener { addTile() }
    }

    override fun onResume() {
        super.onResume()
        refreshStart()
        findViewById<TextView>(R.id.nav_status).setText(if (navMode() == NAV_THREE_BUTTON) R.string.nav_ok else R.string.nav_warning)
        findViewById<TextView>(R.id.service_status).setText(if (LockService.instance != null) R.string.service_on else R.string.service_off)
        val others =
            getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .filter { it.resolveInfo.serviceInfo.packageName != packageName }
                .joinToString { it.resolveInfo.loadLabel(packageManager) }
        findViewById<TextView>(R.id.others_status).text =
            if (others.isEmpty()) getString(R.string.others_none) else getString(R.string.others_on, others)
    }

    private fun showApps() {
        val saved = prefs.getStringSet(ALLOWED, emptySet())!!
        val size = (ICON_DP * resources.displayMetrics.density).roundToInt()
        val list = findViewById<LinearLayout>(R.id.apps)
        packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .map { it to it.loadLabel(packageManager).toString() }
            .sortedBy { it.second.lowercase() }
            .forEach { (app, label) ->
                val box =
                    CheckBox(this).apply {
                        tag = app.packageName
                        text = label
                        isChecked = app.packageName in saved
                        setCompoundDrawablesRelative(app.loadIcon(packageManager).apply { setBounds(0, 0, size, size) }, null, null, null)
                        compoundDrawablePadding = size / 4
                        setOnCheckedChangeListener { _, _ -> save() }
                    }
                boxes += box
                list.addView(box)
            }
    }

    private fun picked() = boxes.filter { it.isChecked }.map { it.tag as String }.toSet()

    private fun save() {
        prefs.edit().putStringSet(ALLOWED, picked()).apply()
        refreshStart()
    }

    private fun refreshStart() {
        findViewById<View>(R.id.start).isEnabled = picked().isNotEmpty() && LockService.instance != null
    }

    private fun start() {
        val service = LockService.instance ?: return
        service.startApps(picked())
        // The guard never bounces the own app. If the child leaves the picked app, the setup
        // screen must not be under it.
        finish()
    }

    // No public API gives the navigation mode.
    @SuppressLint("DiscouragedApi")
    private fun navMode(): Int {
        val id = resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        return if (id == 0) -1 else resources.getInteger(id)
    }

    private fun addTile() {
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, LockTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_lock),
            mainExecutor,
        ) { result ->
            val added =
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            findViewById<TextView>(R.id.tile_status).setText(if (added) R.string.tile_added else R.string.tile_not_added)
        }
    }

    private companion object {
        const val NAV_THREE_BUTTON = 0
        const val PREFS = "toddler_lock"
        const val ALLOWED = "allowed"
        const val ICON_DP = 40
    }
}
