package com.music.bitchord.desktop

import com.music.bitchord.playback.karaoke.StemCut
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class DesktopKaraokePipelineTest {
    private fun run(rate: Int, vocalOnly: Boolean): Pair<Double, Double> {
        val seconds = 4
        val frames = rate * seconds
        val block = rate / 50
        val cut = StemCut(channels = 2, sampleRate = rate)
        cut.levels[3] = 0f
        cut.reset(0)
        var outEnergy = 0.0
        var counted = 0
        var minRms = Double.MAX_VALUE
        var maxRms = 0.0
        var pos = 0
        while (pos < frames) {
            val count = minOf(block, frames - pos)
            val input = FloatArray(count * 2)
            for (i in 0 until count) {
                val t = (pos + i).toDouble() / rate
                val vocal = 0.5 * sin(2 * PI * 1000 * t) * (0.5 + 0.5 * sin(2 * PI * 2 * t))
                val music = 0.5 * sin(2 * PI * 220 * t) + 0.35 * sin(2 * PI * 330 * t + 1)
                val sample = if (vocalOnly) vocal else vocal + music
                input[i * 2] = sample.toFloat()
                input[i * 2 + 1] = sample.toFloat()
            }
            val output = FloatArray(count * 2)
            cut.process(input, count, output) { _, _, into ->
                val bins = into.size / 4
                for (bin in 0 until bins) {
                    val freq = bin.toDouble() * rate / cut.fftSize
                    val v = exp(-((freq - 1000) / 90).let { it * it }).toFloat()
                    into[2 * bins + bin] = 1f - v
                    into[3 * bins + bin] = v
                }
                true
            }
            if (pos > rate) {
                var energy = 0.0
                for (value in output) energy += value * value
                val rms = sqrt(energy / output.size)
                outEnergy += energy; counted += output.size
                if (rms < minRms) minRms = rms
                if (rms > maxRms) maxRms = rms
            }
            pos += count
        }
        return sqrt(outEnergy / counted) to (minRms / maxRms)
    }

    @Test fun vocalSuppressedAndMusicContinuousAtEveryRate() {
        for (rate in listOf(44_100, 48_000, 88_200, 96_000, 176_400, 192_000, 384_000)) {
            val (mixRms, continuity) = run(rate, vocalOnly = false)
            val (vocalRms, _) = run(rate, vocalOnly = true)
            assertTrue(vocalRms < 0.03, "rate=$rate vocalRms=$vocalRms")
            assertTrue(mixRms in 0.25..0.55, "rate=$rate mixRms=$mixRms")
            assertTrue(continuity > 0.45, "rate=$rate continuity=$continuity")
        }
    }

    @Test fun fftScalesWithRateFamily() {
        assertTrue(StemCut.fftSizeFor(44_100) == 4096)
        assertTrue(StemCut.fftSizeFor(48_000) == 4096)
        assertTrue(StemCut.fftSizeFor(96_000) == 8192)
        assertTrue(StemCut.fftSizeFor(192_000) == 16384)
        assertTrue(StemCut.fftSizeFor(384_000) == 32768)
    }

    @Test fun playheadLatencyShiftIsNotClampedAway() {
        val playhead = DesktopPlayhead()
        playhead.reset(frame = 0, sourceUs = 1_000_000, usPerFrame = 1_000_000.0 / 48_000)
        playhead.change(frame = 960, usPerFrame = 1_000_000.0 / 48_000, skippedUs = -85_333.0)
        val heard = playhead.peek(960)
        assertTrue(heard in 930_000..940_000, "heard=$heard")
    }
    @Test fun gainAttackIsFastWhenVocalAppears() {
        val cut = StemCut(channels = 2, sampleRate = 48_000)
        cut.levels[3] = 0f
        cut.reset(0)
        var vocal = false
        val block = FloatArray(960 * 2) { 0.2f }
        val out = FloatArray(960 * 2)
        repeat(30) {
            cut.process(block, 960, out) { _, _, into ->
                into.fill(0f)
                val bins = into.size / 4
                val stem = if (vocal) 3 else 2
                for (bin in 0 until bins) into[stem * bins + bin] = 1f
                true
            }
        }
        assertTrue(cut.lastMeanGain > 0.9f, "music gain=${cut.lastMeanGain}")
        vocal = true
        repeat(3) {
            cut.process(block, 960, out) { _, _, into ->
                into.fill(0f)
                val bins = into.size / 4
                for (bin in 0 until bins) into[3 * bins + bin] = 1f
                true
            }
        }
        assertTrue(cut.lastMeanGain < 0.05f, "vocal gain=${cut.lastMeanGain}")
        assertTrue(cut.lastVocalShare > 0.99f)
    }
}
