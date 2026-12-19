package com.music.bitchord.playback.karaoke

import kotlin.math.cos
import kotlin.math.PI

/**
 * Streaming STFT stem cut at the sink sample rate. The FFT size scales with the
 * rate family so the analysis window keeps the model duration (~93 ms) and the
 * hop keeps the model step (~23 ms) at 44.1/48/88.2/96/176.4/192/384 kHz;
 * only the mask (produced at 44.1 kHz) is mapped by frequency and time.
 * Per-bin gain is one-pole smoothed across hops so mask steps cannot chop the
 * music at hop rate. Latency is exactly [fftSize] sink frames.
 */
class StemCut(private val channels: Int, val sampleRate: Int = 44_100) {
    val fftSize: Int = fftSizeFor(sampleRate)
    val hop: Int = fftSize / 4
    val bins: Int = fftSize / 2 + 1
    val latencyFrames: Int = fftSize
    val levels = FloatArray(StemSeparator.STEMS) { 1f }
    private val applied = FloatArray(StemSeparator.STEMS) { 1f }
    private val window = FloatArray(fftSize) { (0.5 - 0.5 * cos(2.0 * PI * it / fftSize)).toFloat() }
    private val history = Array(channels) { FloatArray(fftSize) }
    private val sum = Array(channels) { FloatArray(fftSize) }
    private val ready = Array(channels) { FloatArray(hop) }
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val shares = FloatArray(StemSeparator.STEMS * bins)
    private val gain = Array(channels) { FloatArray(bins) { 1f } }
    private val gainReady = BooleanArray(channels)
    private var position = 0L
    private var filled = 0
    private var cutFrames = 0
    var resets = 0
        private set
    var lastCentreSample = 0L
    var lastMeanGain = 1f
        private set
var lastVocalShare = 0f

    fun reset(startFrame: Long) {
        for (c in 0 until channels) {
            history[c].fill(0f); sum[c].fill(0f); ready[c].fill(0f); gain[c].fill(1f); 
        }
        levels.copyInto(applied)
        position = startFrame
        filled = 0
        cutFrames = 0; gainReady.fill(false)
        resets++
    }

    fun process(
        block: FloatArray,
        frames: Int,
        output: FloatArray,
        sharesAt: (sample: Long, channel: Int, into: FloatArray) -> Boolean,
    ) {
        var index = 0
        for (frame in 0 until frames) {
            for (c in 0 until channels) {
                output[index] = ready[c][filled]
                history[c][fftSize - hop + filled] = block[index]
                index++
            }
            filled++
            if (filled == hop) {
                filled = 0
                position += hop
                frame(sharesAt)
            }
        }
    }

    private fun frame(sharesAt: (Long, Int, FloatArray) -> Boolean) {
        for (s in levels.indices) applied[s] += (levels[s] - applied[s]) * GLIDE
        val centre = position - fftSize / 2
        lastCentreSample = centre
        val untouched = applied.all { it > 0.999f }
        var cut = false
        for (c in 0 until channels) {
            val x = history[c]
            val acc = sum[c]
            if (!untouched && sharesAt(centre, c, shares)) {
                cut = true
                for (t in 0 until fftSize) { re[t] = x[t] * window[t]; im[t] = 0f }
                KaraokeFft.transform(re, im, inverse = false)
                val g = gain[c]
                for (bin in 0 until bins) {
                    var kept = 0f
                    var total = 0f
                    for (s in 0 until StemSeparator.STEMS) {
                        val share = shares[s * bins + bin]
                        kept += applied[s] * share
                        total += share
                    }
                    val target = if (total > 1e-6f) (kept / total).coerceIn(0f, 1f) else 1f
                    g[bin] = if (gainReady[c] && target >= g[bin]) g[bin] + (target - g[bin]) * GAIN_SMOOTH else target
                    re[bin] *= g[bin]
                    im[bin] *= g[bin]
                    if (bin in 1 until fftSize / 2) {
                        re[fftSize - bin] *= g[bin]
                        im[fftSize - bin] *= g[bin]
                    }
                }
                gainReady[c] = true
lastMeanGain = g.average().toFloat()
lastVocalShare = shares.copyOfRange(3*bins,4*bins).average().toFloat()
                KaraokeFft.transform(re, im, inverse = true)
                for (t in 0 until fftSize) acc[t] += window[t] * re[t] / OVERLAP
            } else {
                
                for (t in 0 until fftSize) acc[t] += x[t] * window[t] * window[t] / OVERLAP
            }
        }
        cutFrames = if (cut) cutFrames + 1 else maxOf(0, cutFrames - 1)
        for (c in 0 until channels) {
            val acc = sum[c]
            val x = history[c]
            if (cutFrames > fftSize / hop) {
                for (t in 0 until hop) ready[c][t] = acc[t]
            } else {
                for (t in 0 until hop) ready[c][t] = x[t]
            }
            acc.copyInto(acc, 0, hop, fftSize)
            acc.fill(0f, fftSize - hop, fftSize)
            x.copyInto(x, 0, hop, fftSize)
        }
    }

    companion object {
        const val LATENCY = 4096
        private const val GLIDE = 0.5f
        private const val GAIN_SMOOTH = 0.35f
        private const val OVERLAP = 1.5f
        fun fftSizeFor(sampleRate: Int): Int = when {
            sampleRate >= 352_800 -> 32_768
            sampleRate >= 176_400 -> 16_384
            sampleRate >= 88_200 -> 8_192
            else -> 4_096
        }
    }
}
