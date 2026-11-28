package dev.aqsar.toddlerlock.core

/**
 * The bar thickness per side: the largest of [insets] on each side. Each inset type can be larger
 * than the visible bar, for example the gesture area, and each one must be covered.
 */
fun barSides(insets: List<Box>) =
    Box(insets.maxOf { it.left }, insets.maxOf { it.top }, insets.maxOf { it.right }, insets.maxOf { it.bottom })

/** The app needs 3-button navigation, so a navigation bar inset of 0 on every side means the bar is not known yet. */
fun navKnown(nav: Box) = nav.left > 0 || nav.top > 0 || nav.right > 0 || nav.bottom > 0

fun strips(
    width: Int,
    height: Int,
    sides: Box,
) = Strips(
    top = Box(0, 0, width, sides.top).takeIf { sides.top > 0 },
    bottom = Box(0, height - sides.bottom, width, height).takeIf { sides.bottom > 0 },
    left = Box(0, 0, sides.left, height).takeIf { sides.left > 0 },
    right = Box(width - sides.right, 0, width, height).takeIf { sides.right > 0 },
)

/**
 * The lock icon square, at the trailing end of the bottom bar area, so the parent unlocks in the
 * same place in every mode.
 */
fun lockIconBox(
    width: Int,
    height: Int,
    sides: Box,
    minSize: Int,
    rtl: Boolean,
): Box {
    val size = maxOf(minSize, sides.left, sides.right, sides.bottom)
    val left = if (rtl) 0 else width - size
    return Box(left, height - size, left + size, height)
}

fun appsButtonBox(
    width: Int,
    height: Int,
    sides: Box,
    minSize: Int,
): Box {
    val size = maxOf(minSize, sides.bottom)
    val left = (width - size) / 2
    return Box(left, height - size, left + size, height)
}
