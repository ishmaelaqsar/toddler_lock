package dev.aqsar.toddlerlock.core

import kotlin.random.Random

const val CODE_LENGTH = 4

fun randomCode(random: Random): String = buildString { repeat(CODE_LENGTH) { append(random.nextInt(10)) } }

/** The keypad entry. [accepts] checks a full entry, so a PIN check can replace the shown digits. */
class Challenge(
    private val accepts: (String) -> Boolean,
) {
    enum class Result { MORE, WRONG, RIGHT, FAILED }

    private val input = StringBuilder()
    private var wrong = 0

    val typed get() = input.length

    fun type(digit: Int): Result {
        input.append(digit)
        if (input.length < CODE_LENGTH) return Result.MORE
        val entry = input.toString()
        input.clear()
        if (accepts(entry)) return Result.RIGHT
        wrong++
        return if (wrong < MAX_WRONG) Result.WRONG else Result.FAILED
    }

    private companion object {
        const val MAX_WRONG = 3
    }
}
