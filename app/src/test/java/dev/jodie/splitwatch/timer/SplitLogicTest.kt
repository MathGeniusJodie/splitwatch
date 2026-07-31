package dev.jodie.splitwatch.timer

import dev.jodie.splitwatch.data.Route
import dev.jodie.splitwatch.data.RouteId
import dev.jodie.splitwatch.data.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitSpansTest {

    @Test
    fun `a span is measured from the previous split`() {
        val outcomes = listOf(
            SplitOutcome.Timed(10_000),
            SplitOutcome.Timed(25_000),
            SplitOutcome.Timed(30_000),
        )
        assertEquals(listOf<Long?>(10_000, 15_000, 5_000), outcomes.splitSpans())
    }

    @Test
    fun `a skip measures nothing and the next split covers the gap`() {
        val outcomes = listOf(
            SplitOutcome.Timed(10_000),
            SplitOutcome.Skipped,
            SplitOutcome.Timed(30_000),
            SplitOutcome.Timed(45_000),
        )
        assertEquals(listOf<Long?>(10_000, null, 20_000, 15_000), outcomes.splitSpans())
    }

    @Test
    fun `spans account for every millisecond of the run`() {
        val outcomes = listOf(
            SplitOutcome.Timed(10_000),
            SplitOutcome.Skipped,
            SplitOutcome.Skipped,
            SplitOutcome.Timed(45_000),
        )
        assertEquals(45_000L, outcomes.splitSpans().filterNotNull().sum())
    }
}

class SegmentDurationsTest {

    @Test
    fun `durations are the gaps between consecutive splits`() {
        val outcomes = listOf(
            SplitOutcome.Timed(10_000),
            SplitOutcome.Timed(25_000),
            SplitOutcome.Timed(30_000),
        )
        assertEquals(listOf<Long?>(10_000, 15_000, 5_000), outcomes.segmentDurations())
    }

    @Test
    fun `a skip has no duration, and neither does the split that absorbs it`() {
        val outcomes = listOf(
            SplitOutcome.Timed(10_000),
            SplitOutcome.Skipped,
            SplitOutcome.Timed(30_000),
            SplitOutcome.Timed(45_000),
        )
        // Split 3 measures from split 1, so it covers two segments and belongs to neither.
        assertEquals(listOf<Long?>(10_000, null, null, 15_000), outcomes.segmentDurations())
    }

    @Test
    fun `the first segment measures from the start of the run`() {
        assertEquals(listOf<Long?>(7_500), listOf(SplitOutcome.Timed(7_500)).segmentDurations())
    }

    @Test
    fun `an empty run has no durations`() {
        assertEquals(emptyList<Long?>(), emptyList<SplitOutcome>().segmentDurations())
    }
}

class ClassifySplitTest {

    @Test
    fun `beating the best ever time for a segment is gold`() {
        val result = classifySplit(deltaMs = 5_000, segmentMs = 900, pbSegmentMs = 1_000, goldMs = 950)
        assertEquals(SplitComparison.Gold, result)
    }

    @Test
    fun `a segment with no recorded gold is gold by definition`() {
        val result = classifySplit(deltaMs = 5_000, segmentMs = 9_999, pbSegmentMs = null, goldMs = null)
        assertEquals(SplitComparison.Gold, result)
    }

    @Test
    fun `ahead overall and faster on this segment`() {
        val result = classifySplit(deltaMs = -2_000, segmentMs = 900, pbSegmentMs = 1_000, goldMs = 800)
        assertEquals(SplitComparison.AheadGaining, result)
    }

    @Test
    fun `ahead overall but slower on this segment`() {
        val result = classifySplit(deltaMs = -2_000, segmentMs = 1_200, pbSegmentMs = 1_000, goldMs = 800)
        assertEquals(SplitComparison.AheadLosing, result)
    }

    @Test
    fun `behind overall but faster on this segment`() {
        val result = classifySplit(deltaMs = 2_000, segmentMs = 900, pbSegmentMs = 1_000, goldMs = 800)
        assertEquals(SplitComparison.BehindGaining, result)
    }

    @Test
    fun `behind overall and slower on this segment`() {
        val result = classifySplit(deltaMs = 2_000, segmentMs = 1_200, pbSegmentMs = 1_000, goldMs = 800)
        assertEquals(SplitComparison.BehindLosing, result)
    }

    @Test
    fun `no personal best and no gold to beat means no comparison`() {
        assertNull(classifySplit(deltaMs = null, segmentMs = null, pbSegmentMs = null, goldMs = 800))
    }
}

class RouteComparisonTest {

    private val route = Route(
        id = RouteId("test"),
        name = "Test Route",
        segments = listOf(
            Segment("Bridge", goldMs = 9_000, pbMs = 10_000),
            Segment("Castle", goldMs = 14_000, pbMs = 15_000),
            Segment("Boss", goldMs = 4_000, pbMs = 5_000),
        ),
    )

    /** The same run with the middle split skipped: the boss split measures from the bridge. */
    private val skippedPb = route.copy(
        segments = listOf(
            route.segments[0],
            route.segments[1].copy(pbMs = null),
            route.segments[2].copy(pbMs = 20_000),
        ),
    )

    @Test
    fun `pb segment durations are the times the splits measured`() {
        assertEquals(10_000L, route.pbSegmentAt(0))
        assertEquals(15_000L, route.pbSegmentAt(1))
        assertEquals(5_000L, route.pbSegmentAt(2))
    }

    @Test
    fun `pb splits add the segment times up into clock readings`() {
        assertEquals(10_000L, route.pbSplitAt(0))
        assertEquals(25_000L, route.pbSplitAt(1))
        assertEquals(30_000L, route.pbSplitAt(2))
    }

    @Test
    fun `the personal best is the reading the final split ended on`() {
        assertEquals(30_000L, route.personalBestMs)
    }

    @Test
    fun `a split added at the finish leaves the personal best unknown`() {
        val extended = route.copy(segments = route.segments + Segment("Credits"))
        // No run has reached the new finish, so there is no time to claim as a best...
        assertNull(extended.personalBestMs)
        // ...but nothing that was run before it has been forgotten.
        assertEquals(25_000L, extended.pbSplitAt(1))
        assertEquals(5_000L, extended.pbSegmentAt(2))
    }

    @Test
    fun `sum of best adds every gold`() {
        assertEquals(27_000L, route.sumOfBestMs)
    }

    @Test
    fun `sum of best is unknown while any segment lacks a gold`() {
        val incomplete = route.copy(
            segments = route.segments.mapIndexed { index, segment ->
                if (index == 1) segment.copy(goldMs = null) else segment
            },
        )
        assertNull(incomplete.sumOfBestMs)
    }

    @Test
    fun `a pb segment next to a skipped split is unknowable`() {
        assertEquals(10_000L, skippedPb.pbSegmentAt(0))
        assertNull(skippedPb.pbSegmentAt(1))
        assertNull(skippedPb.pbSegmentAt(2))
    }

    @Test
    fun `a skipped split has no clock reading but the run still totals up`() {
        assertEquals(10_000L, skippedPb.pbSplitAt(0))
        assertNull(skippedPb.pbSplitAt(1))
        assertEquals(30_000L, skippedPb.pbSplitAt(2))
        assertEquals(30_000L, skippedPb.personalBestMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a route with no segments is rejected`() {
        Route(id = RouteId("empty"), name = "Empty", segments = emptyList())
    }
}
