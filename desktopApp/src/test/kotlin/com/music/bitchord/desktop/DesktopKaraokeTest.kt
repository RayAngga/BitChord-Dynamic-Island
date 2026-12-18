package com.music.bitchord.desktop

import androidx.compose.ui.unit.dp
import com.music.bitchord.playback.karaoke.StemCut
import com.music.bitchord.playback.karaoke.StemSeparator
import com.music.bitchord.playback.karaoke.StemSeparator.Stems
import com.music.bitchord.playback.karaoke.TrackMasks
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopKaraokeTest {
    @Test
    fun defaultLevelsAreVocalTwentyAndOthersFull() {
        DesktopKaraoke.setEnabled(false)
        DesktopKaraoke.resetLevels()
        val state = DesktopKaraoke.state.value
        assertEquals(0.2f, state.vocal)
        assertEquals(1f, state.drums)
        assertEquals(1f, state.bass)
        assertEquals(1f, state.other)
    }

    @Test
    fun levelOrderIsVocalDrumsBassOtherAndResetRestoresDefaults() {
        DesktopKaraoke.setLevel(0, 0.5f)
        DesktopKaraoke.setLevel(1, 0.6f)
        DesktopKaraoke.setLevel(2, 0.7f)
        DesktopKaraoke.setLevel(3, 0.8f)
        var state = DesktopKaraoke.state.value
        assertEquals(0.5f, state.vocal)
        assertEquals(0.6f, state.drums)
        assertEquals(0.7f, state.bass)
        assertEquals(0.8f, state.other)
        DesktopKaraoke.resetLevels()
        state = DesktopKaraoke.state.value
        assertEquals(0.2f, state.vocal)
        assertEquals(1f, state.drums)
        assertEquals(1f, state.bass)
        assertEquals(1f, state.other)
    }

    @Test
    fun modelDownloadIsPinnedAndVerifiedBySizeAndSha() {
        assertEquals(
            "https://github.com/kushagrasinghx/BitChord/releases/download/v1.11.1/model_stems_scnet_q8.onnx",
            DesktopKaraoke.MODEL_URL,
        )
        assertFalse(DesktopKaraoke.MODEL_URL.contains("latest"))
        assertEquals(26_844_182L, DesktopKaraoke.MODEL_BYTES)
        assertEquals(
            "2b7ea1b451dc18a4c51d25ffbd4e4b3d4570bd9a1798425ba421f05b29abede5",
            DesktopKaraoke.MODEL_SHA256,
        )
        assertEquals(4096, DesktopKaraoke.LATENCY_FRAMES)
        assertEquals(StemCut.LATENCY, DesktopKaraoke.LATENCY_FRAMES)
    }

    @Test
    fun benchmarkMustStayWellInsideWindowStep() {
        assertTrue(DesktopKaraoke.isBenchmarkFastEnough(5_800))
        assertFalse(DesktopKaraoke.isBenchmarkFastEnough(5_801))
        assertFalse(DesktopKaraoke.isBenchmarkFastEnough(6_500))
    }

    @Test
    fun standbyPillWidensOnlyWhileKaraokeIsActive() {
        val off = islandStandbyWindowSize(twoLines = false, karaoke = false)
        val on = islandStandbyWindowSize(twoLines = false, karaoke = true)
        val onTwoLines = islandStandbyWindowSize(twoLines = true, karaoke = true)
        assertEquals(56.dp, on.width - off.width)
        assertEquals(off.height, on.height)
        assertTrue(onTwoLines.height > on.height)
    }

    @Test
    fun stemCutFailsOpenWithLatencyWhenNoMaskIsReady() {
        val frames = StemCut.LATENCY + 2048
        val input = FloatArray(frames * 2) { index ->
            ((index % 997) / 997f) - 0.5f
        }
        val output = FloatArray(input.size)
        val cut = StemCut(channels = 2)
        cut.reset(0)
        cut.process(input, frames, output) { _, _, _ -> false }
        for (index in 0 until StemCut.LATENCY * 2) {
            assertEquals(0f, output[index])
        }
        var maxError = 0f
        for (index in 0 until 2048 * 2) {
            val error = abs(output[StemCut.LATENCY * 2 + index] - input[index])
            if (error > maxError) maxError = error
        }
        assertTrue(maxError < 0.0001f, "fail-open error was $maxError")
    }

    @Test
    fun trackMasksComputesWindowsAheadOfPlayhead() {
        val requested = mutableListOf<Int>()
        val masks = TrackMasks { index ->
            requested += index
            TrackMasks.Result.Ready(
                TrackMasks.Window(
                    index * TrackMasks.STEP_SECONDS,
                    Stems(ByteArray(StemSeparator.STEMS * StemSeparator.CHANNELS * StemSeparator.BINS * 4) { 64 }, 4),
                ),
            )
        }
        masks.playheadAt(0.0)
        assertFalse(masks.ready)
        while (masks.step()) {
            // Compute the current window and the look-ahead windows.
        }
        assertTrue(masks.ready)
        assertEquals(listOf(0, 1, 2), requested)
        val shares = FloatArray(StemSeparator.STEMS * StemSeparator.BINS)
        assertTrue(masks.sharesAt(0, 44_100, 0, shares))
        assertTrue(shares.all { it in 0.24f..0.26f })
    }

    @Test
    fun slowComputeSchedulesFirstWindowAheadToBuildBuffer() {
        // Regression: with ~6.5 s per window the old schedule started at
        // the window under the playhead, used up its tail before the
        // next window landed, and the cut dropped in and out.
        val requested = mutableListOf<Int>()
        val masks = TrackMasks { index ->
            requested += index
            TrackMasks.Result.Ready(
                TrackMasks.Window(
                    index * TrackMasks.STEP_SECONDS,
                    Stems(ByteArray(StemSeparator.STEMS * StemSeparator.CHANNELS * StemSeparator.BINS * 4) { 64 }, 4),
                ),
            )
        }
        masks.seedComputeSeconds = 6.5
        masks.playheadAt(0.0)
        assertTrue(masks.step())
        // Adaptive seed: 6.5s/window is near the 7.3s step, so the first
        // window jumps further ahead (index 2) to build a deeper buffer.
        assertEquals(listOf(2), requested)
    }

    @Test
    fun karaokeThreadsUseDesktopCoresButLeaveHeadroom() {
        assertEquals(2, karaokeThreads(2))
        assertEquals(2, karaokeThreads(4))
        assertEquals(4, karaokeThreads(6))
        assertEquals(6, karaokeThreads(8))
        assertEquals(6, karaokeThreads(16))
    }

}
