package dev.jodie.splitwatch.ui

import kotlin.math.absoluteValue

private const val MS_PER_SECOND = 1_000L
private const val MS_PER_MINUTE = 60 * MS_PER_SECOND
private const val MS_PER_HOUR = 60 * MS_PER_MINUTE

/** The running clock, to a hundredth: `12:34.56`, or `1:02:03.45` once the run passes an hour. */
fun formatClock(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val hours = total / MS_PER_HOUR
    val minutes = (total % MS_PER_HOUR) / MS_PER_MINUTE
    val seconds = (total % MS_PER_MINUTE) / MS_PER_SECOND
    val centis = (total % MS_PER_SECOND) / 10
    return if (hours > 0) {
        "%d:%02d:%02d.%02d".format(hours, minutes, seconds, centis)
    } else {
        "%d:%02d.%02d".format(minutes, seconds, centis)
    }
}

/** A split's cumulative time, to the second: `12:34` or `1:02:03`. */
fun formatSplitTime(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val hours = total / MS_PER_HOUR
    val minutes = (total % MS_PER_HOUR) / MS_PER_MINUTE
    val seconds = (total % MS_PER_MINUTE) / MS_PER_SECOND
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** A signed delta, to a tenth: `+1.8`, `-0:04.2`, `+1:23:04`. */
fun formatDelta(ms: Long): String {
    val sign = if (ms < 0) "-" else "+"
    val total = ms.absoluteValue
    val hours = total / MS_PER_HOUR
    val minutes = (total % MS_PER_HOUR) / MS_PER_MINUTE
    val seconds = (total % MS_PER_MINUTE) / MS_PER_SECOND
    val tenths = (total % MS_PER_SECOND) / 100
    return when {
        hours > 0 -> "$sign%d:%02d:%02d".format(hours, minutes, seconds)
        minutes > 0 -> "$sign%d:%02d.%d".format(minutes, seconds, tenths)
        else -> "$sign%d.%d".format(seconds, tenths)
    }
}
