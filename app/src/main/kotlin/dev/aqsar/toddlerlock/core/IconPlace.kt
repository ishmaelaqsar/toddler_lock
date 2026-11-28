package dev.aqsar.toddlerlock.core

import kotlin.math.roundToInt

enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

/**
 * A place for the lock icon on the bar at [edge]. [along] is the icon centre as a fraction of the edge
 * length, from the left or top end, so the place holds through a rotation.
 */
data class IconPlace(
    val edge: Edge,
    val along: Float,
) {
    fun encode() = "$edge:$along"

    companion object {
        /** Null when nothing is saved or the text is broken. */
        fun decode(text: String?): IconPlace? {
            val (edge, along) = text?.split(':')?.takeIf { it.size == 2 } ?: return null
            return runCatching { IconPlace(Edge.valueOf(edge), along.toFloat().coerceIn(0f, 1f)) }.getOrNull()
        }
    }
}

/**
 * The lock icon square at [place]. With no place, or a place on a side with no bar, for example after
 * a rotation, it is at the default place of [lockIconBox]. On the bottom bar it never covers [apps].
 */
fun iconBox(
    place: IconPlace?,
    width: Int,
    height: Int,
    sides: Box,
    minSize: Int,
    rtl: Boolean,
    apps: Box,
): Box {
    val thickness = place?.let { thickness(it.edge, sides) } ?: 0
    if (place == null || thickness == 0) return lockIconBox(width, height, sides, minSize, rtl)
    val size = maxOf(minSize, thickness)
    return when (place.edge) {
        Edge.TOP -> start(place.along, width, size).let { Box(it, 0, it + size, size) }
        Edge.BOTTOM -> start(place.along, width, size).let { clearOf(Box(it, height - size, it + size, height), apps) }
        Edge.LEFT -> start(place.along, height, size).let { Box(0, it, size, it + size) }
        Edge.RIGHT -> start(place.along, height, size).let { Box(width - size, it, width, it + size) }
    }
}

/** The place on the bar nearest to a drop at [x], [y]. */
fun nearestPlace(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    sides: Box,
): IconPlace {
    val distances = mapOf(Edge.TOP to y, Edge.BOTTOM to height - y, Edge.LEFT to x, Edge.RIGHT to width - x)
    val edge = Edge.entries.filter { thickness(it, sides) > 0 }.minByOrNull { distances.getValue(it) } ?: Edge.BOTTOM
    val along = if (edge == Edge.TOP || edge == Edge.BOTTOM) x.toFloat() / width else y.toFloat() / height
    return IconPlace(edge, along.coerceIn(0f, 1f))
}

private fun thickness(
    edge: Edge,
    sides: Box,
) = when (edge) {
    Edge.TOP -> sides.top
    Edge.BOTTOM -> sides.bottom
    Edge.LEFT -> sides.left
    Edge.RIGHT -> sides.right
}

private fun start(
    along: Float,
    length: Int,
    size: Int,
) = (along * length - size / 2f).roundToInt().coerceIn(0, length - size)

// The icon moves to the side of the Apps button that its centre is on.
private fun clearOf(
    box: Box,
    apps: Box,
): Box {
    if (box.right <= apps.left || box.left >= apps.right) return box
    val left = if (box.left + box.right < apps.left + apps.right) apps.left - box.width else apps.right
    return box.copy(left = left, right = left + box.width)
}
