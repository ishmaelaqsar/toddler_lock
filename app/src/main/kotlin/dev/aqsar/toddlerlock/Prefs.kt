package dev.aqsar.toddlerlock

import android.content.Context
import dev.aqsar.toddlerlock.core.IconPlace
import dev.aqsar.toddlerlock.core.Pin
import dev.aqsar.toddlerlock.core.UnlockCheck

/** The parent's choices. The end-to-end tests set them here too, so they need no entry point. */
class Prefs(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("toddler_lock", Context.MODE_PRIVATE)

    var allowed: Set<String>
        get() = prefs.getStringSet(ALLOWED, emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet(ALLOWED, value).apply()

    /** 0 means no time limit. */
    var limitMinutes: Int
        get() = prefs.getInt(LIMIT, 0)
        set(value) = prefs.edit().putInt(LIMIT, value).apply()

    val limitMs get() = limitMinutes.takeIf { it > 0 }?.let { it * 60_000L }

    var check: UnlockCheck
        get() = UnlockCheck.valueOf(prefs.getString(CHECK, null) ?: UnlockCheck.HOLD_ONLY.name)
        set(value) = prefs.edit().putString(CHECK, value.name).apply()

    var holdSeconds: Int
        get() = prefs.getInt(HOLD, 2)
        set(value) = prefs.edit().putInt(HOLD, value).apply()

    var pin: Pin?
        get() = prefs.getString(PIN, null)?.let(Pin::decode)
        set(value) = prefs.edit().putString(PIN, value?.encode()).apply()

    /** Null puts the lock icon at its default place. */
    var iconPlace: IconPlace?
        get() = IconPlace.decode(prefs.getString(ICON_PLACE, null))
        set(value) = prefs.edit().putString(ICON_PLACE, value?.encode()).apply()

    /** The running session, so that a restart of the service can restore it. */
    var session: String?
        get() = prefs.getString(SESSION, null)
        set(value) = prefs.edit().putString(SESSION, value).apply()

    private companion object {
        const val ALLOWED = "allowed"
        const val LIMIT = "limit_minutes"
        const val CHECK = "unlock_check"
        const val HOLD = "hold_seconds"
        const val PIN = "pin"
        const val ICON_PLACE = "icon_place"
        const val SESSION = "session"
    }
}
