package com.music.bitchord.desktop

import com.music.bitchord.playback.karaoke.StemSeparator
import com.music.bitchord.playback.karaoke.TrackMasks
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopKaraokeLogTest {
    @Test
    fun windowLineCarriesDecodeInferTotalStepAndBuffer() {
        val line = DesktopKaraokeLog.windowLine(3, 2100, 5600, 7700, 7300, 14.25, 7)
        assertTrue(line.contains("idx=3"))
        assertTrue(line.contains("decodeMs=2100"))
        assertTrue(line.contains("inferMs=5600"))
        assertTrue(line.contains("totalMs=7700"))
        assertTrue(line.contains("stepMs=7300"))
        assertTrue(line.contains("bufferAheadSec=14.25"))
        assertTrue(line.contains("lookaheadWindows=7"))
    }

    @Test
    fun failOpenLineCarriesPositionAndGap() {
        assertTrue(DesktopKaraokeLog.failOpenLine(42.5, 0, false).contains("positionSec=42.50"))
        val recovered = DesktopKaraokeLog.failOpenLine(50.0, 7500, true)
        assertTrue(recovered.contains("recovered"))
        assertTrue(recovered.contains("gapMs=7500"))
    }

    @Test
    fun rotationAndHeapAreSane() {
        assertFalse(DesktopKaraokeLog.shouldRotate(1024))
        assertTrue(DesktopKaraokeLog.shouldRotate(512L * 1024L))
        val (used, max) = DesktopKaraokeLog.heapMb()
        assertTrue(used >= 0 && max > 0)
        assertTrue(DesktopKaraokeLog.file().name == "karaoke.log")
        assertTrue(DesktopKaraokeLog.file().parentFile.name == "logs")
    }

    @Test
    fun lookaheadGrowsWhenWindowTotalNearsStepAndShrinksWhenFast() {
        val masks = TrackMasks { TrackMasks.Result.Failed }
        assertEquals(3, masks.lookaheadWindows)
        assertEquals(5, masks.adaptLookahead(7.7))
        assertEquals(7, masks.adaptLookahead(8.5))
        assertEquals(6, masks.adaptLookahead(2.0))
        repeat(10) { masks.adaptLookahead(9.0) }
        assertEquals(12, masks.lookaheadWindows)
        repeat(20) { masks.adaptLookahead(1.0) }
        assertEquals(3, masks.lookaheadWindows)
    }

    @Test
    fun bufferAheadAndHasMaskAtReflectComputedWindows() {
        val stems = StemSeparator.Stems(ByteArray(StemSeparator.STEMS * StemSeparator.CHANNELS * StemSeparator.BINS * 336) { 64 }, 336)
        val masks = TrackMasks { index -> TrackMasks.Result.Ready(TrackMasks.Window(index * TrackMasks.STEP_SECONDS, stems)) }
        masks.seedComputeSeconds = 1.0
        masks.playheadAt(0.0)
        assertTrue(masks.step())
        assertTrue(masks.hasMaskAt(1.0))
        assertTrue(masks.bufferAheadSeconds(0.0) > TrackMasks.STEP_SECONDS)
        assertFalse(masks.hasMaskAt(120.0))
        assertEquals(0.0, masks.bufferAheadSeconds(120.0))
    }

    @Test
    fun schedulingStaysContiguousAfterFirstSeededWindow() {
        val requested = mutableListOf<Int>()
        val stems = StemSeparator.Stems(ByteArray(StemSeparator.STEMS * StemSeparator.CHANNELS * StemSeparator.BINS * 336) { 64 }, 336)
        val masks = TrackMasks { index -> requested += index; TrackMasks.Result.Ready(TrackMasks.Window(index * TrackMasks.STEP_SECONDS, stems)) }
        masks.seedComputeSeconds = 6.8
        masks.playheadAt(0.0)
        assertTrue(masks.step())
        masks.playheadAt(10.0)
        assertTrue(masks.step())
        assertEquals(listOf(2, 3), requested)
    }
}
