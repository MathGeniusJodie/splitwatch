package dev.jodie.splitwatch.timer

/**
 * How a split compares to the personal best, using LiveSplit's four-way scheme plus gold.
 *
 * "Ahead"/"behind" describes the run as a whole; "gaining"/"losing" describes this segment alone.
 * A runner can be ahead overall while losing time right now, and the colouring shows both at once.
 */
enum class SplitComparison {
    /** Faster than PB overall, and this segment beat its PB counterpart. */
    AheadGaining,

    /** Faster than PB overall, but this segment was slower than its PB counterpart. */
    AheadLosing,

    /** Slower than PB overall, but this segment beat its PB counterpart. */
    BehindGaining,

    /** Slower than PB overall, and this segment was slower too. */
    BehindLosing,

    /** The fastest this segment has ever been run. Outranks the four above. */
    Gold,
}

/**
 * Classifies one completed split, or returns null when there is nothing to compare it against.
 *
 * A segment with no recorded gold is being run for the first time, so it is a gold by definition —
 * which is why a brand new route lights up entirely gold on its first completed attempt.
 *
 * @param deltaMs cumulative time minus the personal best's cumulative time; negative is ahead.
 *   Null when there is no personal best, or a skip broke the chain.
 * @param segmentMs how long this segment took, or null if a skip makes it unknowable.
 * @param pbSegmentMs the same segment's duration during the personal best.
 * @param goldMs the fastest this segment has ever been run, before this attempt.
 */
fun classifySplit(
    deltaMs: Long?,
    segmentMs: Long?,
    pbSegmentMs: Long?,
    goldMs: Long?,
): SplitComparison? {
    if (segmentMs != null && (goldMs == null || segmentMs < goldMs)) return SplitComparison.Gold
    if (deltaMs == null) return null
    val gaining = segmentMs != null && pbSegmentMs != null && segmentMs < pbSegmentMs
    return when {
        deltaMs < 0 && gaining -> SplitComparison.AheadGaining
        deltaMs < 0 -> SplitComparison.AheadLosing
        gaining -> SplitComparison.BehindGaining
        else -> SplitComparison.BehindLosing
    }
}
