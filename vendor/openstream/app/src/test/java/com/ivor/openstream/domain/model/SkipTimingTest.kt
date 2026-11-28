package com.ivor.openstream.domain.model

import com.ivor.openstream.data.repository.SkipDbResponse
import com.ivor.openstream.data.repository.SkipDbWindow
import com.ivor.openstream.data.repository.parseSkipDbSegments
import org.junit.Assert.*
import org.junit.Test

class SkipTimingTest {
    private val duration = 1_440_000L

    @Test fun exactWindowAppearsAndDisappears() {
        val intro = SkipSegment(SkipType.INTRO, 30_000, 110_000, duration)
        val list = listOf(intro).forDuration(duration)
        assertNull(list.activeAt(29_999))
        assertEquals(intro, list.activeAt(30_000))
        assertEquals(intro, list.activeAt(109_999))
        assertNull(list.activeAt(110_000))
    }

    @Test fun differentCutAndInvalidWindowsRejected() {
        assertTrue(listOf(SkipSegment(SkipType.INTRO, 0, 90_000, duration + 40_000),
            SkipSegment(SkipType.CREDITS, 1_500_000, 1_600_000, duration)).forDuration(duration).isEmpty())
        assertTrue(listOf(SkipSegment(SkipType.INTRO, 0, 90_000)).forDuration(0).isEmpty())
    }

    @Test fun twoRecapsPreserved() {
        assertEquals(2, listOf(SkipSegment(SkipType.RECAP, 0, 30_000, duration),
            SkipSegment(SkipType.RECAP, 100_000, 130_000, duration)).forDuration(duration).size)
    }

    @Test fun postCreditsScenePreventsEarlyNext() {
        val credits = SkipSegment(SkipType.CREDITS, 1_300_000, 1_380_000, duration, true)
        assertFalse(credits.isTerminalCredits(duration, listOf(credits)))
        val terminal = credits.copy(endMs = duration)
        assertTrue(terminal.isTerminalCredits(duration, listOf(terminal)))
        assertFalse(terminal.copy(autoNextSafe = false).isTerminalCredits(duration, listOf(terminal)))
        assertFalse(terminal.isTerminalCredits(duration, listOf(terminal, SkipSegment(SkipType.PREVIEW, 1_400_000, duration, duration))))
    }

    @Test fun sourceWinsPerTypeAndCatalogFillsGaps() {
        val source = SkipSegment(SkipType.INTRO, 30_000, 100_000)
        val catalog = listOf(SkipSegment(SkipType.INTRO, 60_000, 120_000, duration),
            SkipSegment(SkipType.CREDITS, 1_380_000, duration, duration, true))
        val result = combineSkipSegments(listOf(source), catalog, duration)
        assertEquals(2, result.size)
        assertEquals(30_000L, result.first().startMs)
    }

    @Test fun skipDbRejectsUncertainAndAbsentSegments() {
        val result = parseSkipDbSegments(SkipDbResponse(mapOf(
            "intro" to SkipDbWindow(0, 90_000, "shifted", .99),
            "recap" to SkipDbWindow(0, 0, "exact", .99),
            "outro" to SkipDbWindow(1_380_000, duration, "exact", .93),
            "preview" to SkipDbWindow(1_300_000, 1_330_000, "exact", .3)
        )), duration)
        assertEquals(1, result.size)
        assertEquals(SkipType.CREDITS, result.single().type)
    }
}
