package dev.jodie.splitwatch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Covers what editing a route does to the times already recorded against it.
 *
 * The route below is a completed 30s personal best: three splits of 10s, 15s and 5s, each with a
 * gold a second faster. Every test asks what survives an edit.
 */
class RouteEditingTest {

    private val bridge = Segment("Bridge", goldMs = 9_000, pbMs = 10_000)
    private val castle = Segment("Castle", goldMs = 14_000, pbMs = 15_000)
    private val boss = Segment("Boss", goldMs = 4_000, pbMs = 5_000)

    private fun routeOf(segments: List<Segment>) =
        Route(id = RouteId("test"), name = "Test Route", segments = segments)

    private val route = routeOf(listOf(bridge, castle, boss))

    @Test
    fun `removing a split leaves the other splits' times alone`() {
        val edited = routeOf(route.segments.withoutSegment(1))

        assertEquals(listOf("Bridge", "Boss"), edited.segments.map { it.name })
        assertEquals(10_000L, edited.pbSegmentAt(0))
        assertEquals(9_000L, edited.segments[0].goldMs)
    }

    @Test
    fun `the split that takes over the removed one's ground takes over its time`() {
        val edited = routeOf(route.segments.withoutSegment(1))

        // The boss split now starts where the bridge split ended, so it covers the castle too.
        assertEquals(20_000L, edited.pbSegmentAt(1))
        // The time was not spent any differently, so the personal best still reads 30 seconds.
        assertEquals(30_000L, edited.personalBestMs)
    }

    @Test
    fun `the merged segment's gold is the two golds run back to back`() {
        val edited = routeOf(route.segments.withoutSegment(1))

        assertEquals(18_000L, edited.segments[1].goldMs)
        // Which leaves the theoretical best untouched: the same ground, the same best times.
        assertEquals(27_000L, edited.sumOfBestMs)
    }

    @Test
    fun `a merged segment has no gold while either half lacks one`() {
        val ungolded = routeOf(listOf(bridge, castle.copy(goldMs = null), boss))
        val edited = routeOf(ungolded.segments.withoutSegment(0))

        // Handing the bridge's 9s to a segment with no gold of its own says nothing about how
        // fast the two of them have ever been run together.
        assertNull(edited.segments[0].goldMs)
        assertNull(edited.sumOfBestMs)
    }

    @Test
    fun `a split that was never timed takes no gold with it`() {
        val added = routeOf(listOf(bridge, Segment("Courtyard"), castle, boss))
        val edited = routeOf(added.segments.withoutSegment(1))

        // Only a split that has never been timed can be without a gold, so the castle's 14s was
        // set over ground that already included the courtyard, and still describes it.
        assertEquals(14_000L, edited.segments[1].goldMs)
        assertEquals(27_000L, edited.sumOfBestMs)
    }

    @Test
    fun `adding a split and thinking better of it costs nothing`() {
        val added = listOf(bridge, Segment("Courtyard"), castle, boss)

        assertEquals(route.segments, added.withoutSegment(1))
    }

    @Test
    fun `removing the final split ends the run where the one before it does`() {
        val edited = routeOf(route.segments.withoutSegment(2))

        assertEquals(25_000L, edited.personalBestMs)
        assertEquals(23_000L, edited.sumOfBestMs)
    }

    @Test
    fun `a removed split's time skips past a split the run never timed`() {
        val skipped = routeOf(listOf(bridge, castle.copy(pbMs = null), boss.copy(pbMs = 20_000)))
        val edited = routeOf(skipped.segments.withoutSegment(0))

        // The castle split was skipped, so the bridge's 10s belongs to the boss split, which is
        // the next one that was actually timed.
        assertNull(edited.segments[0].pbMs)
        assertEquals(30_000L, edited.segments[1].pbMs)
        assertEquals(30_000L, edited.personalBestMs)
    }

    @Test
    fun `removing the only split leaves nothing behind`() {
        assertEquals(emptyList<Segment>(), listOf(bridge).withoutSegment(0))
    }

    @Test
    fun `reordering splits keeps each split's own time`() {
        val edited = routeOf(listOf(castle, bridge, boss))

        assertEquals(15_000L, edited.pbSegmentAt(0))
        assertEquals(10_000L, edited.pbSegmentAt(1))
        // The same segments in a different order still add up to the same run.
        assertEquals(30_000L, edited.personalBestMs)
        assertEquals(27_000L, edited.sumOfBestMs)
    }

    @Test
    fun `inserting a split hands its ground to the split that already covers it`() {
        val edited = routeOf(listOf(bridge, Segment("Courtyard"), castle, boss))

        // Nobody has run the courtyard as a split of its own, and the castle split now measures
        // across both, so neither has a duration to show.
        assertNull(edited.pbSegmentAt(1))
        assertNull(edited.pbSegmentAt(2))
        // The splits on either side are untouched, and so is the run they belong to.
        assertEquals(10_000L, edited.pbSegmentAt(0))
        assertEquals(5_000L, edited.pbSegmentAt(3))
        assertEquals(30_000L, edited.personalBestMs)
    }
}
