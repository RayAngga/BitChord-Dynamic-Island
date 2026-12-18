package com.music.bitchord.playback

/**
 * Source of per-stem power shares for the karaoke cut, ported from upstream
 * KaraokeProcessor so TrackMasks can live in shared JVM code.
 */
interface KaraokeMaskSource {
    /**
     * Fills [into] with the share of each stem (drums, bass, other, vocals)
     * for the frame centred on [trackSample] at [sampleRate], on [channel].
     * Returns false when no mask covers that sample yet (fail-open).
     */
    fun sharesAt(trackSample: Long, sampleRate: Int, channel: Int, into: FloatArray): Boolean
}
