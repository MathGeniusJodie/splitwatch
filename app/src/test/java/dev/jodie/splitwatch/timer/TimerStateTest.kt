package dev.jodie.splitwatch.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Exercises the stopwatch transitions against a fake clock.
 *
 * Times are "milliseconds since the device booted", the same basis as `elapsedRealtime()`, so the
 * runs below start at an arbitrary 100_000 to catch any code that assumes a run begins at zero.
 */
class TimerStateTest {

    private val boot = 100_000L
    private val threeSegments = 3

    private fun startedRun() = (TimerState.Ready as TimerState).start(boot)

    @Test
    fun `a fresh stopwatch reads zero`() {
        assertEquals(0L, TimerState.Ready.elapsedMs(boot))
    }

    @Test
    fun `the clock counts up from the moment the run started, not from boot`() {
        val running = startedRun()
        assertEquals(5_000L, running.elapsedMs(boot + 5_000))
    }

    @Test
    fun `splits record the time on the clock, not the raw device time`() {
        val afterSplit = startedRun().split(boot + 12_000, threeSegments)
        assertEquals(listOf(SplitOutcome.Timed(12_000)), afterSplit.outcomes)
        assertTrue(afterSplit is TimerState.Running)
    }

    @Test
    fun `splitting on the final segment finishes the run`() {
        val finished = startedRun()
            .split(boot + 10_000, threeSegments)
            .split(boot + 25_000, threeSegments)
            .split(boot + 30_000, threeSegments)

        assertTrue(finished is TimerState.Finished)
        assertEquals(30_000L, (finished as TimerState.Finished).totalMs)
    }

    @Test
    fun `a finished run ignores further splits`() {
        val finished = startedRun()
            .split(boot + 10_000, segmentCount = 1)
        val afterStrayTap = finished.split(boot + 20_000, segmentCount = 1)
        assertEquals(finished, afterStrayTap)
    }

    @Test
    fun `time spent paused does not count towards the run`() {
        val paused = startedRun().pause(boot + 10_000)
        // Sixty seconds pass on the device clock while the run is paused.
        val resumed = paused.resume(boot + 70_000)
        // One more second of actual running.
        assertEquals(11_000L, resumed.elapsedMs(boot + 71_000))
    }

    @Test
    fun `a paused clock is frozen no matter how much device time passes`() {
        val paused = startedRun().pause(boot + 10_000)
        assertEquals(10_000L, paused.elapsedMs(boot + 10_000))
        assertEquals(10_000L, paused.elapsedMs(boot + 999_999))
    }

    @Test
    fun `pauses accumulate across a run`() {
        val state = startedRun()
            .pause(boot + 10_000).resume(boot + 15_000)
            .pause(boot + 20_000).resume(boot + 28_000)
        // 13s of the 28s that elapsed were spent paused.
        assertEquals(15_000L, state.elapsedMs(boot + 28_000))
    }

    @Test
    fun `a split taken after a pause excludes the paused time`() {
        val state = startedRun()
            .pause(boot + 10_000)
            .resume(boot + 40_000)
            .split(boot + 45_000, threeSegments)
        assertEquals(listOf(SplitOutcome.Timed(15_000)), state.outcomes)
    }

    @Test
    fun `skipping records a split with no time`() {
        val state = startedRun()
            .split(boot + 10_000, threeSegments)
            .skip(threeSegments)
        assertEquals(
            listOf(SplitOutcome.Timed(10_000), SplitOutcome.Skipped),
            state.outcomes,
        )
    }

    @Test
    fun `the final split cannot be skipped`() {
        val onFinalSplit = startedRun()
            .split(boot + 10_000, threeSegments)
            .split(boot + 20_000, threeSegments)
        assertEquals(onFinalSplit, onFinalSplit.skip(threeSegments))
    }

    @Test
    fun `a one-segment route cannot be skipped at all`() {
        val running = startedRun()
        assertEquals(running, running.skip(segmentCount = 1))
    }

    @Test
    fun `undo reopens the last split and the clock keeps running`() {
        val state = startedRun()
            .split(boot + 10_000, threeSegments)
            .split(boot + 25_000, threeSegments)
            .undo()

        assertEquals(listOf(SplitOutcome.Timed(10_000)), state.outcomes)
        assertTrue(state is TimerState.Running)
        assertEquals(30_000L, state.elapsedMs(boot + 30_000))
    }

    @Test
    fun `undo while paused stays paused`() {
        val state = startedRun()
            .split(boot + 10_000, threeSegments)
            .pause(boot + 15_000)
            .undo()

        assertTrue(state is TimerState.Paused)
        assertEquals(emptyList<SplitOutcome>(), state.outcomes)
        assertEquals(15_000L, state.elapsedMs(boot + 99_999))
    }

    @Test
    fun `undo on a run with no splits yet does nothing`() {
        val running = startedRun()
        assertEquals(running, running.undo())
    }

    @Test
    fun `a banked run cannot be rewound`() {
        val finished = startedRun().split(boot + 10_000, segmentCount = 1)
        assertEquals(finished, finished.undo())
    }

    @Test
    fun `starting only applies to a stopwatch at rest`() {
        val running = startedRun()
        assertEquals(running, running.start(boot + 5_000))
    }

    @Test
    fun `resuming a run that is not paused changes nothing`() {
        val running = startedRun()
        assertEquals(running, running.resume(boot + 5_000))
    }
}
