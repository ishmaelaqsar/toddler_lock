package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import dev.aqsar.toddlerlock.core.Pin
import dev.aqsar.toddlerlock.core.UnlockCheck
import java.security.SecureRandom
import kotlin.math.roundToInt

/** The lock start, the unlock settings, and the setup checklist. */
class MainActivity : Activity() {
    private val prefs by lazy { Prefs(this) }
    private val boxes = mutableListOf<CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.start).setOnClickListener { start() }
        showApps()
        choices(R.id.limit, LIMIT_MINUTES, prefs.limitMinutes, ::limitLabel) { prefs.limitMinutes = it }
        choices(R.id.check, UnlockCheck.entries, prefs.check, { getString(checkLabel(it)) }) { prefs.check = it }
        choices(R.id.hold, HOLD_SECONDS, prefs.holdSeconds, { getString(R.string.seconds, it) }) { prefs.holdSeconds = it }
        findViewById<View>(R.id.save_pin).setOnClickListener { savePin() }
        showPinStatus()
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
        findViewById<TextView>(R.id.service_status).setText(
            when {
                LockService.instance != null -> R.string.service_on
                serviceEnabled() -> R.string.service_not_running
                else -> R.string.service_off
            },
        )
        findViewById<TextView>(R.id.last_exit).text = lastExit()
        val others =
            getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .filter { it.resolveInfo.serviceInfo.packageName != packageName }
                .joinToString { it.resolveInfo.loadLabel(packageManager) }
        findViewById<TextView>(R.id.others_status).text =
            if (others.isEmpty()) getString(R.string.others_none) else getString(R.string.others_on, others)
    }

    private fun showApps() {
        val saved = prefs.allowed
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
        prefs.allowed = picked()
        refreshStart()
    }

    private fun <T> choices(
        groupId: Int,
        values: List<T>,
        selected: T,
        label: (T) -> String,
        onPick: (T) -> Unit,
    ) {
        val group = findViewById<RadioGroup>(groupId)
        for (value in values) {
            group.addView(
                RadioButton(this).apply {
                    // RadioGroup tracks the checked button by ID, and it needs the ID before addView.
                    id = View.generateViewId()
                    text = label(value)
                    isChecked = value == selected
                    setOnClickListener { onPick(value) }
                },
            )
        }
    }

    private fun limitLabel(minutes: Int) = if (minutes == 0) getString(R.string.limit_off) else getString(R.string.minutes, minutes)

    private fun checkLabel(check: UnlockCheck) =
        when (check) {
            UnlockCheck.HOLD_ONLY -> R.string.check_hold
            UnlockCheck.DIGITS -> R.string.check_digits
            UnlockCheck.PIN -> R.string.check_pin
        }

    private fun savePin() {
        val field = findViewById<EditText>(R.id.pin)
        val pin = field.text.toString()
        if (!Pin.valid(pin)) {
            field.error = getString(R.string.pin_invalid)
            return
        }
        prefs.pin = Pin.create(pin, ByteArray(Pin.SALT_BYTES).also(SecureRandom()::nextBytes))
        field.text.clear()
        showPinStatus()
    }

    private fun showPinStatus() {
        val status = if (prefs.pin != null) R.string.pin_set else R.string.pin_none
        findViewById<TextView>(R.id.pin_status).setText(status)
    }

    private fun refreshStart() {
        findViewById<View>(R.id.start).isEnabled = picked().isNotEmpty() && LockService.instance != null
    }

    private fun start() {
        val service = LockService.instance ?: return
        log("Main screen: start a lock for ${picked().size} apps")
        service.startApps(picked())
        // The guard never bounces the own app. If the child leaves the picked app, the setup
        // screen must not be under it.
        finish()
    }

    // A service that is on in Settings but does not run has stopped, for example after a crash.
    private fun serviceEnabled(): Boolean {
        val service = ComponentName(this, LockService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == service }
    }

    // A force stop turns the service off with no message, so the last exit shows what stopped it.
    private fun lastExit(): String {
        val exit =
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
                ?: return getString(R.string.last_exit_none)
        val time = DateUtils.formatDateTime(this, exit.timestamp, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        val reason =
            when (exit.reason) {
                ApplicationExitInfo.REASON_USER_REQUESTED -> getString(R.string.exit_force_stop)
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> getString(R.string.exit_crash)
                ApplicationExitInfo.REASON_ANR -> getString(R.string.exit_anr)
                ApplicationExitInfo.REASON_LOW_MEMORY -> getString(R.string.exit_low_memory)
                ApplicationExitInfo.REASON_PACKAGE_UPDATED -> getString(R.string.exit_update)
                else -> getString(R.string.exit_other, exit.reason, exit.description.orEmpty())
            }
        return getString(R.string.last_exit, time, reason)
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
        const val ICON_DP = 40
        val LIMIT_MINUTES = listOf(0, 10, 20, 30, 45, 60)
        val HOLD_SECONDS = listOf(2, 3, 5)
    }
}
