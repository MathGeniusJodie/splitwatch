package dev.jodie.splitwatch.data

import kotlinx.serialization.Serializable
import java.util.UUID

@JvmInline
@Serializable
value class RouteId(val value: String) {
    companion object {
        fun random() = RouteId(UUID.randomUUID().toString())
    }
}

/**
 * One segment of a route, together with every time learned for it.
 *
 * [goldMs] is the "gold split" in speedrun parlance: the best this segment has ever been run,
 * across every attempt, whether or not that attempt was completed.
 *
 * [pbMs] is what this split measured during the personal best — a duration, not the clock reading
 * the split ended on. Storing it that way is what lets a route be edited without disturbing the
 * times: a split carries its own time wherever it is moved to, and no other split's time depends
 * on where it sits in the list.
 *
 * A null [pbMs] means the personal best has no time here, either because the split was skipped or
 * because no completed run has covered it. A skip loses no time: the next timed split measures
 * from the last split that *was* timed, so its [pbMs] spans both segments and the times across a
 * route always add up to the run's total.
 */
@Serializable
data class Segment(
    val name: String,
    val goldMs: Long? = null,
    val pbMs: Long? = null,
)

/**
 * The segments with [index] removed, its times folded into the split that inherits its ground.
 *
 * Dropping a split does not mean the time it took was never spent — the next split now measures
 * across it, so it takes that time on. Folding is what keeps the personal best honest: what is
 * left still adds up to a run that actually happened. Removing the *last* split is the one case
 * with nothing to fold into, and there the run really does end earlier than it used to.
 */
fun List<Segment>.withoutSegment(index: Int): List<Segment> {
    val removed = this[index]
    val remaining = toMutableList().also { it.removeAt(index) }

    val next = remaining.getOrNull(index)
    if (next != null) {
        // The merged segment's gold is the two golds run back to back, and is unknown while either
        // half is. A segment with no gold is one no attempt ever timed, though — the split after it
        // can only have got its gold from runs this one was not part of, so that gold already
        // covers the ground being handed over and stands as it is.
        remaining[index] = next.copy(
            goldMs = if (removed.goldMs == null) next.goldMs else next.goldMs?.plus(removed.goldMs),
        )
    }

    val pbMs = removed.pbMs
    if (pbMs != null) {
        // The personal-best time lands on the next split that was actually timed: an untimed one
        // has already handed its own segment further down the list.
        for (i in index..remaining.lastIndex) {
            val span = remaining[i].pbMs
            if (span != null) {
                remaining[i] = remaining[i].copy(pbMs = span + pbMs)
                break
            }
        }
    }
    return remaining
}

/**
 * An ordered list of splits for one game/category, plus everything learned from running it.
 *
 * A route always has at least one segment. Every time it knows hangs off the segment it belongs
 * to, so editing the route takes each split's history with it: reordering keeps every split's own
 * time, and removing one leaves the times of the splits you kept intact.
 */
@Serializable
data class Route(
    val id: RouteId,
    val name: String,
    val segments: List<Segment>,
    val attempts: Int = 0,
    val completed: Int = 0,
) {
    init {
        require(segments.isNotEmpty()) { "A route needs at least one segment" }
    }

    /**
     * The clock reading the personal best ended segment [index] on, or null where it has none —
     * the run skipped that split, or never covered it at all.
     */
    fun pbSplitAt(index: Int): Long? {
        if (segments.getOrNull(index)?.pbMs == null) return null
        return segments.take(index + 1).mapNotNull { it.pbMs }.sum()
    }

    /**
     * How long segment [index] took during the personal best, or null when a skipped neighbour
     * makes it unknowable.
     */
    fun pbSegmentAt(index: Int): Long? {
        // A split that follows an untimed one measures across both segments (see [Segment.pbMs]),
        // so neither of them has a duration of its own.
        val standsAlone = index == 0 || segments.getOrNull(index - 1)?.pbMs != null
        return if (standsAlone) segments.getOrNull(index)?.pbMs else null
    }

    /**
     * The best completed time over the route as it stands, or null when no run has covered it end
     * to end — a brand new route, or one that has just gained a split at the finish.
     */
    val personalBestMs: Long?
        get() = pbSplitAt(segments.lastIndex)

    /** The theoretical best run: every segment at its gold time. Null until every segment has a gold. */
    val sumOfBestMs: Long?
        get() = segments.fold(0L as Long?) { total, segment ->
            if (total == null || segment.goldMs == null) null else total + segment.goldMs
        }
}

/** The whole persisted library. Wrapped in a class so the on-disk format can grow fields later. */
@Serializable
data class RouteLibrary(
    val routes: List<Route> = emptyList(),
)
