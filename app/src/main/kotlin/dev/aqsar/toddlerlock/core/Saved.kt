package dev.aqsar.toddlerlock.core

/** A deadline is in elapsedRealtime, which starts again at boot, so the text holds the boot count. */
fun Session.encode(bootCount: Int) = listOf(bootCount, touch, deadlineMs ?: "", timeUp, allowed.joinToString(",")).joinToString("|")

/** The saved session, or null when nothing is saved, the text is broken, or the session is from another boot. */
fun restore(
    text: String?,
    bootCount: Int,
): Session? {
    val fields = text?.split("|")?.takeIf { it.size == FIELDS } ?: return null
    val (boot, touch, deadline, timeUp, apps) = fields
    if (boot.toIntOrNull() != bootCount) return null
    return runCatching {
        Session(
            apps.split(",").filter { it.isNotEmpty() }.toSet(),
            Touch.valueOf(touch),
            deadline.takeIf { it.isNotEmpty() }?.toLong(),
            timeUp.toBooleanStrict(),
        )
    }.getOrNull()
}

private const val FIELDS = 5
