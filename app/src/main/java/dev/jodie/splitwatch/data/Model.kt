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
 * One segment of a route, together with the fastest time ever recorded for it.
 *
 * [goldMs] is the "gold split" in speedrun parlance: the best this segment has ever been run,
 * across every attempt, whether or not that attempt was completed.
 */
@Serializable
data class Segment(
    val name: String,
    val goldMs: Long? = null,
)

/**
 * A run that reached the final split.
 *
 * [splits] holds the cumulative elapsed time at each split, with `null` for a split the runner
 * skipped. There is exactly one entry per segment of the owning route.
 */
@Serializable
data class CompletedRun(
    val splits: List<Long?>,
    val totalMs: Long,
)

/**
 * An ordered list of splits for one game/category, plus everything learned from running it.
 *
 * A route always has at least one segment, and a personal best — if present — always lines up
 * one-to-one with those segments. Both are enforced at construction so no downstream code has
 * to defend against a ragged pairing.
 */
@Serializable
data class Route(
    val id: RouteId,
    val name: String,
    val segments: List<Segment>,
    val attempts: Int = 0,
    val completed: Int = 0,
    val personalBest: CompletedRun? = null,
) {
    init {
        require(segments.isNotEmpty()) { "A route needs at least one segment" }
        require(personalBest == null || personalBest.splits.size == segments.size) {
            "Personal best has ${personalBest?.splits?.size} splits but the route has ${segments.size} segments"
        }
    }

    /** Cumulative personal-best time at segment [index], or null if there is no PB or it was skipped there. */
    fun pbSplitAt(index: Int): Long? = personalBest?.splits?.getOrNull(index)

    /**
     * How long segment [index] took during the personal best, or null when a skipped neighbour
     * makes it unknowable.
     */
    fun pbSegmentAt(index: Int): Long? {
        val pb = personalBest ?: return null
        val end = pb.splits.getOrNull(index) ?: return null
        val start = if (index == 0) 0L else pb.splits[index - 1] ?: return null
        return end - start
    }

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
