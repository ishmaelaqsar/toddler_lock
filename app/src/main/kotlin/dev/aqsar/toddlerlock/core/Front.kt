package dev.aqsar.toddlerlock.core

/**
 * The app in front after a window event from [pkg]. The shade, the keyboard, and a window with no
 * launch icon, for example a Cast or permission dialog, sit over an app, so they do not change it.
 */
fun frontAfter(
    current: String?,
    pkg: String?,
    keyboard: String?,
    launchable: (String) -> Boolean,
): String? = if (pkg == null || pkg == SYSTEM_UI || pkg == keyboard || !launchable(pkg)) current else pkg
