package dev.jodie.splitwatch.timer

/** What happened at one split of a run. */
sealed interface SplitOutcome {
    /** The runner hit this split [cumulativeMs] into the run. */
    data class Timed(val cumulativeMs: Long) : SplitOutcome

    /** The runner passed this split without timing it; its time folds into the next timed split. */
    data object Skipped : SplitOutcome
}

/** The parts of a run that survive pausing and resuming. */
data class RunProgress(
    /** Value of `SystemClock.elapsedRealtime()` when the run started. */
    val startedAt: Long,
    /** Total milliseconds spent paused so far. */
    val pausedMs: Long,
    /** One entry per split already passed, in order. */
    val outcomes: List<SplitOutcome>,
)

/**
 * The stopwatch's state machine.
 *
 * Splitting past the last segment moves to [Finished]; undoing from [Finished] moves back to
 * [Running]. There is deliberately no state carrying both a final time and a live clock.
 */
sealed interface TimerState {
    /** Nothing running; the clock reads zero. */
    data object Ready : TimerState

    data class Running(val progress: RunProgress) : TimerState

    data class Paused(
        val progress: RunProgress,
        /** `SystemClock.elapsedRealtime()` at the moment of pausing. */
        val pausedAt: Long,
    ) : TimerState

    data class Finished(val progress: RunProgress, val totalMs: Long) : TimerState
}

/** Milliseconds on the clock, given [now] from `SystemClock.elapsedRealtime()`. */
fun TimerState.elapsedMs(now: Long): Long = when (this) {
    TimerState.Ready -> 0L
    is TimerState.Running -> now - progress.startedAt - progress.pausedMs
    is TimerState.Paused -> pausedAt - progress.startedAt - progress.pausedMs
    is TimerState.Finished -> totalMs
}

/** The splits recorded so far, whatever state the run is in. */
val TimerState.outcomes: List<SplitOutcome>
    get() = when (this) {
        TimerState.Ready -> emptyList()
        is TimerState.Running -> progress.outcomes
        is TimerState.Paused -> progress.outcomes
        is TimerState.Finished -> progress.outcomes
    }

// The transitions below are pure functions of the current state and the clock, so the whole state
// machine can be exercised without a device. Each one returns the state unchanged when it does not
// apply, which is what makes a stray tap on a finished run a no-op rather than a special case.

/** Starts the clock. Only a [TimerState.Ready] stopwatch can start. */
fun TimerState.start(now: Long): TimerState =
    if (this is TimerState.Ready) {
        TimerState.Running(RunProgress(startedAt = now, pausedMs = 0L, outcomes = emptyList()))
    } else {
        this
    }

/** Records a split. Splitting on the last of [segmentCount] segments ends the run. */
fun TimerState.split(now: Long, segmentCount: Int): TimerState {
    if (this !is TimerState.Running) return this
    val elapsed = elapsedMs(now)
    val next = progress.copy(outcomes = progress.outcomes + SplitOutcome.Timed(elapsed))
    return if (next.outcomes.size >= segmentCount) {
        TimerState.Finished(next, elapsed)
    } else {
        TimerState.Running(next)
    }
}

/**
 * Passes the current split without timing it.
 *
 * The final split is what ends the run, so there is no later split for its time to fold into and
 * it cannot be skipped.
 */
fun TimerState.skip(segmentCount: Int): TimerState {
    if (this !is TimerState.Running) return this
    if (progress.outcomes.size >= segmentCount - 1) return this
    return TimerState.Running(progress.copy(outcomes = progress.outcomes + SplitOutcome.Skipped))
}

/** Reopens the most recent split. A finished run has already been banked and cannot be rewound. */
fun TimerState.undo(): TimerState {
    val progress = when (this) {
        TimerState.Ready, is TimerState.Finished -> return this
        is TimerState.Running -> progress
        is TimerState.Paused -> progress
    }
    if (progress.outcomes.isEmpty()) return this
    val rewound = progress.copy(outcomes = progress.outcomes.dropLast(1))
    return if (this is TimerState.Paused) {
        TimerState.Paused(rewound, pausedAt)
    } else {
        TimerState.Running(rewound)
    }
}

fun TimerState.pause(now: Long): TimerState =
    if (this is TimerState.Running) TimerState.Paused(progress, now) else this

/** Resumes, folding the time spent paused into the run's total so the clock does not jump. */
fun TimerState.resume(now: Long): TimerState =
    if (this is TimerState.Paused) {
        TimerState.Running(progress.copy(pausedMs = progress.pausedMs + (now - pausedAt)))
    } else {
        this
    }

/**
 * What each split measured: the time from the previous timed split to this one, and null for a
 * split that was skipped and so measured nothing.
 *
 * These are the times worth keeping. Every one of them is a duration in its own right, so none
 * depends on where the split sits in the route, and the non-null ones always add back up to the
 * run's total — a skipped split's time is inside the span of the split that follows it.
 */
fun List<SplitOutcome>.splitSpans(): List<Long?> {
    var previousCumulative = 0L
    return map { outcome ->
        when (outcome) {
            is SplitOutcome.Timed -> {
                val span = outcome.cumulativeMs - previousCumulative
                previousCumulative = outcome.cumulativeMs
                span
            }

            SplitOutcome.Skipped -> null
        }
    }
}

/**
 * How long each split took, or null where a skipped neighbour makes the duration unknowable.
 *
 * A skipped split has no time of its own, and the split after it measures from the last split that
 * *was* timed — so neither has a well-defined individual duration.
 */
fun List<SplitOutcome>.segmentDurations(): List<Long?> {
    val spans = splitSpans()
    return spans.mapIndexed { index, span ->
        span.takeIf { index == 0 || spans[index - 1] != null }
    }
}
