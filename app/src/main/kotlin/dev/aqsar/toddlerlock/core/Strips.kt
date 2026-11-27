package dev.aqsar.toddlerlock.core

/** The touch-consuming areas over the bars, one per display side that has a bar. */
data class Strips(
    val top: Box?,
    val bottom: Box?,
    val left: Box?,
    val right: Box?,
)
