package dev.aqsar.toddlerlock

import android.util.Log

/** One tag for the whole app, so `adb logcat -s ToddlerLock` tells the story of a lock in order. */
internal const val TAG = "ToddlerLock"

/** A state change. The log never holds a PIN or the digits of an unlock check. */
internal fun log(message: String) {
    Log.i(TAG, message)
}
