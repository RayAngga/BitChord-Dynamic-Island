package com.music.bitchord.desktop
import com.music.bitchord.playback.karaoke.StemSeparator
import com.music.bitchord.playback.karaoke.TrackMasks
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assume.assumeTrue
import org.junit.Test
class KaraokeSimTest {
private fun rssMb(): Long = File("/proc/self/status").readLines().first { it.startsWith("VmRSS") }.filter { it.isDigit() }.toLong() / 1024
@Test fun simulate() {
assumeTrue(System.getenv("KARAOKE_SIM") == "1")
val model = System.getenv("KARAOKE_MODEL") ?: "/tmp/model.onnx"
val delayMs = (System.getenv("KARAOKE_DELAY_MS") ?: "0").toLong()
val threads = (System.getenv("KARAOKE_THREADS") ?: "2").toInt()
val sr = (System.getenv("KARAOKE_SR") ?: "44100").toInt(); val seconds = (System.getenv("KARAOKE_SECONDS") ?: "75").toInt()
val left = FloatArray(sr * seconds); val right = FloatArray(sr * seconds)
for (i in left.indices) { val t = i.toDouble() / sr; val v = (0.3 * sin(2 * PI * 220 * t) + 0.2 * sin(2 * PI * 440 * t) + 0.15 * sin(2 * PI * (300 + 200 * sin(2 * PI * 0.1 * t)) * t)).toFloat(); left[i] = v; right[i] = v * 0.9f }
println("SIM rssBeforeMb=" + rssMb())
val separator = StemSeparator({ model }, threads)
val windowMs = mutableListOf<Long>()
val masks = TrackMasks { index ->
val began = System.nanoTime()
if (delayMs > 0) Thread.sleep(delayMs)
val startSec = index * TrackMasks.STEP_SECONDS
val from = (startSec * sr).toInt(); val len = StemSeparator.SEGMENT_SAMPLES
val l = FloatArray(len); val r = FloatArray(len)
val n = minOf(len, left.size - from)
if (n <= 0) return@TrackMasks TrackMasks.Result.PastEnd
System.arraycopy(left, from, l, 0, n); System.arraycopy(right, from, r, 0, n)
val result = separator.separate(l, r) ?: return@TrackMasks TrackMasks.Result.PastEnd
windowMs.add((System.nanoTime() - began) / 1000000)
println("SIM window=" + index + " startSec=" + startSec + " totalMs=" + windowMs.last() + " inferMs=" + result.millis)
TrackMasks.Result.Ready(TrackMasks.Window(startSec, result.stems))
}
masks.seedComputeSeconds = (System.getenv("KARAOKE_SEED") ?: "7.5").toDouble(); val stop = java.util.concurrent.atomic.AtomicBoolean(false)
val worker = Thread { while (stop.get() == false) { if (masks.step()) masks.adaptLookahead((windowMs.lastOrNull() ?: 0L) / 1000.0) else Thread.sleep(50) } }
val t0 = System.nanoTime(); worker.start()
var firstReadyAt = -1.0; var failOpen = 0.0; var gaps = 0; var inGap = false
var maxGap = 0.0; var gapStart = 0.0; var maxJump = 0.0
var prev: FloatArray? = null; val into = FloatArray(4 * 2049); var pos = 0.0
while (pos < 62.0) {
pos = (System.nanoTime() - t0) / 1e9
masks.playheadAt(pos)
val ok = masks.sharesAt((pos * sr).toLong(), sr, 0, into)
if (ok) {
if (firstReadyAt < 0) firstReadyAt = pos
if (inGap) { inGap = false; maxGap = maxOf(maxGap, pos - gapStart) }
val p = prev
if (p != null) maxJump = maxOf(maxJump, kotlin.math.abs(into[1000] - p[1000]).toDouble())
prev = into.copyOf()
} else if (firstReadyAt >= 0) {
failOpen += 0.05
if (inGap == false) { inGap = true; gaps++; gapStart = pos }
}
Thread.sleep(50)
}
stop.set(true); worker.join(30000)
println("SIM rssDuringMb=" + rssMb())
separator.close()
System.gc(); Thread.sleep(500); System.gc()
println("SIM firstReadyAt=" + firstReadyAt + " failOpenAfterReadySec=" + failOpen + " gaps=" + gaps + " maxGapSec=" + maxGap + " maxShareJump=" + maxJump)
println("SIM sr=$sr delayMs=$delayMs seed=${masks.seedComputeSeconds} lookahead=${masks.lookaheadWindows} windows=" + windowMs.size + " windowMs=" + windowMs)
println("SIM rssAfterCloseMb=" + rssMb())
}
}
