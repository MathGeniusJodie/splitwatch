package dev.jodie.splitwatch.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatClockTest {

    @Test
    fun `under an hour the clock omits the hours field`() {
        assertEquals("0:00.00", formatClock(0))
        assertEquals("0:05.67", formatClock(5_670))
        assertEquals("12:34.56", formatClock(754_560))
    }

    @Test
    fun `past an hour the clock zero-pads minutes and seconds`() {
        assertEquals("1:02:03.45", formatClock(3_723_450))
    }

    @Test
    fun `a negative reading is clamped to zero rather than shown as negative`() {
        assertEquals("0:00.00", formatClock(-500))
    }
}

class FormatSplitTimeTest {

    @Test
    fun `split times drop to whole seconds`() {
        assertEquals("12:34", formatSplitTime(754_560))
        assertEquals("1:02:03", formatSplitTime(3_723_450))
    }
}

class FormatDeltaTest {

    @Test
    fun `sub-minute deltas show seconds and tenths`() {
        assertEquals("+1.8", formatDelta(1_800))
        assertEquals("-4.2", formatDelta(-4_200))
    }

    @Test
    fun `deltas past a minute show minutes, seconds and tenths`() {
        assertEquals("+1:23.4", formatDelta(83_400))
        assertEquals("-2:05.0", formatDelta(-125_000))
    }

    @Test
    fun `deltas past an hour drop the tenths`() {
        assertEquals("+1:00:30", formatDelta(3_630_000))
    }

    @Test
    fun `a dead-even split reads as plus zero`() {
        assertEquals("+0.0", formatDelta(0))
    }
}
