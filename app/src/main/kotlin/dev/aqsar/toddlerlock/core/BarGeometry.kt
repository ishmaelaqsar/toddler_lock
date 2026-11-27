package dev.aqsar.toddlerlock.core

/**
 * The lock icon square, at the trailing end of the bottom bar area, so the parent unlocks in the
 * same place in every mode. [navInsets] holds the navigation bar thickness per side.
 */
fun lockIconBox(
    width: Int,
    height: Int,
    navInsets: Box,
    minSize: Int,
    rtl: Boolean,
): Box {
    val size = maxOf(minSize, navInsets.left, navInsets.right, navInsets.bottom)
    val left = if (rtl) 0 else width - size
    return Box(left, height - size, left + size, height)
}
