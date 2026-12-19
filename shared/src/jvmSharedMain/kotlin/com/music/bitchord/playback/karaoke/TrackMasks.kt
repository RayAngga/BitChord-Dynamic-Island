package com.music.bitchord.playback.karaoke

import com.music.bitchord.playback.KaraokeMaskSource
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * One track's stems, worked out a model segment at a time just ahead of where the sink is
 * asking, and let go of once it has passed them.
 *
 * Window `k` covers [STEP_SECONDS]` * k` for ~7.8 s (the model's fixed segment), so each
 * overlaps the next by ~0.5 s. The edges of a segment are the least trustworthy part of its
 * stems, so a frame reads the earlier window until [EDGE_SECONDS] into the overlap and the
 * later one after.
 *
 * A phone that falls behind (one heating up, or a seek) doesn't chase the playhead through
 * the window it is already in: it starts from the window the playhead will be in by the
 * time one is done, so the cut is back after one gap instead of trailing from then on.
 *
 * [step] does one unit of work (or none) and is driven by [KaraokeMasks] on its single
 * inference thread; [sharesAt] is called from the audio thread.
 */
class TrackMasks(private val compute: (index: Int) -> Result) : KaraokeMaskSource {

    class Window(val startSeconds: Double, val stems: StemSeparator.Stems) {
        val endSeconds: Double get() = startSeconds + stems.frames / MODEL_FPS
    }

    sealed interface Result {
        class Ready(val window: Window) : Result
        /** The audio for it isn't on disk yet. */
        data object NotYet : Result
        data object PastEnd : Result
        data object Failed : Result
    }

    private val windows = ConcurrentHashMap<Int, Window>()
    @Volatile private var wantedSeconds = 0.0
    @Volatile private var lastIndex = Int.MAX_VALUE
    /** How long the last window took to work out, decode included. */
    // Seeded from the benchmark so the first window is scheduled far
    // enough ahead to build a buffer; unseeded it landed under the
    // playhead and was used up before the next window was ready.
    @Volatile var seedComputeSeconds = 0.0

    @Volatile var computeSeconds = 0.0
        private set

    @Volatile var failed = false
        private set

    /** Nothing more to compute: every window to the end of the track is done. */
    val ended: Boolean get() = neededIndices().none { it <= lastIndex && !windows.containsKey(it) }

    /** Where the player is, from the service, so windows are worked out ahead of it before the sink asks. */
    fun playheadAt(seconds: Double) {
        wantedSeconds = seconds
    }

    /** Whether the place the sink is at has its mask. */
    val ready: Boolean get() = windowFor(wantedSeconds) != null

    /** One window computed, or false when there was nothing to do (or nothing yet possible). */
    fun step(): Boolean {
        if (failed) return false
        val playing = indexAt(wantedSeconds)
        windows.keys.filter { it < playing }.forEach(windows::remove)
        val index = neededIndices().firstOrNull { it <= lastIndex && !windows.containsKey(it) } ?: return false
        val began = System.nanoTime()
        return when (val result = compute(index)) {
            is Result.Ready -> {
                windows[index] = result.window
                val elapsed = (System.nanoTime() - began) / 1e9
        // Decay slowly: one fast window must not shrink the buffer the
        // schedule relies on; one slow window grows it at once.
        computeSeconds = maxOf(elapsed, computeSeconds * 0.85)
                true
            }
            Result.NotYet -> false
            Result.PastEnd -> { lastIndex = index - 1; false }
            Result.Failed -> { failed = true; false }
        }
    }

    fun hasMaskAt(seconds: Double): Boolean = windowFor(seconds) != null

    override fun sharesAt(trackSample: Long, sampleRate: Int, channel: Int, into: FloatArray): Boolean {
        val seconds = trackSample.toDouble() / sampleRate
        wantedSeconds = seconds
        val window = windowFor(seconds) ?: return false
        val stems = window.stems
        // Fractional model frame, linearly interpolated in time and frequency:
        // nearest-frame/nearest-bin steps chopped the gain at hop rate.
        val frameF = (seconds - window.startSeconds) * MODEL_FPS
        if (frameF < -0.5 || frameF > stems.frames - 0.5) return false
        val frame0 = frameF.toInt().coerceIn(0, stems.frames - 1)
        val frame1 = (frame0 + 1).coerceAtMost(stems.frames - 1)
        val frameMix = (frameF - frame0).coerceIn(0.0, 1.0).toFloat()
        val bins = into.size / StemSeparator.STEMS
        // Sink bin frequency -> model bin, with cutFft = 2 * (bins - 1).
        val scale = sampleRate / MODEL_RATE * (StemSeparator.BINS - 1).toDouble() / (bins - 1)
        for (bin in 0 until bins) {
            val sourceF = (bin * scale).coerceAtMost((StemSeparator.BINS - 1).toDouble())
            val source0 = sourceF.toInt()
            val source1 = (source0 + 1).coerceAtMost(StemSeparator.BINS - 1)
            val sourceMix = (sourceF - source0).toFloat()
            for (stem in 0 until StemSeparator.STEMS) {
                val a0 = stems.share(stem, channel, source0, frame0)
                val a = a0 + (stems.share(stem, channel, source1, frame0) - a0) * sourceMix
                val b0 = stems.share(stem, channel, source0, frame1)
                val b = b0 + (stems.share(stem, channel, source1, frame1) - b0) * sourceMix
                into[stem * bins + bin] = (a + (b - a) * frameMix) / 255f
            }
        }
        return true
    }

    /**
     * The window under the sink and the two after it, ~15 s of song in hand; or, with the
     * sink already past what is done, the three from where it will be once one more is.
     */
    private fun neededIndices(): IntRange {
        // A window already computed ahead (even if the sink has not reached
        // it yet) anchors the schedule: keep computing contiguously after
        // it instead of jumping further ahead and leaving a hole behind.
        val ahead = windows.entries.filter { it.value.endSeconds > wantedSeconds }.minOfOrNull { it.key }
        if (ahead != null) {
            val first = maxOf(indexAt(wantedSeconds), ahead)
            return first until first + lookaheadWindows
        }
        // Nothing under the playhead: start far enough ahead that the
        // first window is still playing when the second one lands. The
        // first is ready at wanted + compute, the second at wanted +
        // seedFactor(compute) * compute, so the first must not end before then. Starting
        // at the window that merely contains wanted + compute (the old
        // rule) left only its tail usable and opened a fail-open gap
        // before every following window: the audible putus-putus.
        val compute = maxOf(computeSeconds, seedComputeSeconds)
        val earliestStart =
            wantedSeconds + seedFactor(compute) * compute - SEGMENT_SECONDS + BUFFER_SAFETY_SECONDS
        val first = maxOf(
            indexAt(wantedSeconds),
            ceil(earliestStart / STEP_SECONDS).toInt(),
        )
        return first until first + lookaheadWindows
    }

    /** The window a frame at [seconds] reads, by index. */
    private fun indexAt(seconds: Double): Int = floor(seconds / STEP_SECONDS).toInt().let { k ->
        if (k > 0 && seconds - k * STEP_SECONDS < EDGE_SECONDS) k - 1 else k
    }

    private fun windowFor(seconds: Double): Window? {
        val k = floor(seconds / STEP_SECONDS).toInt()
        val own = windows[k]?.takeIf { seconds >= it.startSeconds && seconds < it.endSeconds }
        val earlier = windows[k - 1]?.takeIf { seconds >= it.startSeconds && seconds < it.endSeconds - EDGE_SECONDS }
        return if (own != null && (seconds - own.startSeconds >= EDGE_SECONDS || earlier == null)) own else earlier ?: own
    }

    @Volatile var lookaheadWindows: Int = 3
        private set

    /** Grow the lookahead when a measured window (decode+infer) nears or
     * exceeds the step: more windows are queued ahead and the resync seed
     * jumps further, trading a longer first gap for a longer unbroken run.
     * Shrinks back when windows are comfortably fast. Returns the value. */
    fun adaptLookahead(totalSeconds: Double): Int {
        lookaheadWindows = when {
            totalSeconds > STEP_SECONDS * 0.85 -> minOf(12, lookaheadWindows + 2)
            totalSeconds < STEP_SECONDS * 0.6 -> maxOf(3, lookaheadWindows - 1)
            else -> lookaheadWindows
        }
        return lookaheadWindows
    }

    private fun seedFactor(compute: Double): Double = when {
        compute > STEP_SECONDS -> 4.0
        compute > STEP_SECONDS * 0.85 -> 3.0
        else -> 2.0
    }

    /** Seconds of contiguous mask already computed ahead of [positionSeconds]. */
    fun bufferAheadSeconds(positionSeconds: Double): Double {
        var end = positionSeconds
        for (window in windows.values.sortedBy { it.startSeconds }) {
            if (window.startSeconds <= end + EDGE_SECONDS && window.endSeconds > end) end = window.endSeconds
        }
        return (end - positionSeconds).coerceAtLeast(0.0)
    }

    companion object {
        const val STEP_SECONDS = 7.3
        const val SEGMENT_SECONDS = 7.8
        const val BUFFER_SAFETY_SECONDS = 0.75
        const val EDGE_SECONDS = 0.25
        const val MODEL_RATE = StemSeparator.RATE
        const val MODEL_FPS = MODEL_RATE / StemSeparator.HOP
    }
}
