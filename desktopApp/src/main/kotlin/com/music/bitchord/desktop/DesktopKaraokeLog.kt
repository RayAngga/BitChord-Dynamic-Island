package com.music.bitchord.desktop

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Diagnostic log for karaoke sessions, next to island.log. Callers only
 * enqueue a line; a dedicated daemon writer thread does every file
 * operation, so neither the audio thread nor the mask worker ever blocks
 * on disk. Rotates at [MAX_BYTES] to karaoke.log.1 (one generation).
 */
internal object DesktopKaraokeLog {
    private const val MAX_BYTES = 512L * 1024L
    private val queue = ConcurrentLinkedQueue<String>()
    private val writerStarted = AtomicBoolean(false)

    fun file(): File = File(DesktopDiagnostics.logFile().parentFile, "karaoke.log")

    fun log(line: String) {
        queue.add(line)
        ensureWriter()
    }

    private fun ensureWriter() {
        if (!writerStarted.compareAndSet(false, true)) return
        Thread({
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
            while (true) {
                val first = queue.poll()
                if (first == null) {
                    Thread.sleep(200)
                    continue
                }
                runCatching {
                    val target = file()
                    target.parentFile?.mkdirs()
                    if (shouldRotate(target.length())) {
                        val rotated = File(target.parentFile, "karaoke.log.1")
                        rotated.delete()
                        target.renameTo(rotated)
                    }
                    target.appendText(buildString {
                        append(stamp.format(Date())).append(" ").append(first).append("\n")
                        while (true) {
                            val next = queue.poll() ?: break
                            append(stamp.format(Date())).append(" ").append(next).append("\n")
                        }
                    })
                }
            }
        }, "karaoke-log").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }

    internal fun shouldRotate(bytes: Long): Boolean = bytes >= MAX_BYTES

    /** Tail of karaoke.log for the Settings diagnostics section. */
    fun latest(maxChars: Int = 12_000): String = runCatching {
        val target = file()
        if (!target.isFile) "" else target.readText().takeLast(maxChars)
    }.getOrDefault("")

    /** JVM heap in use / max, MB; -1 when the runtime cannot say. */
    fun rssMb(): Long = DesktopWindowsAudio.workingSetBytes().let { if (it < 0) -1 else it / (1024 * 1024) }
    fun heapMb(): Pair<Long, Long> = runCatching {
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
        used to runtime.maxMemory() / (1024L * 1024L)
    }.getOrDefault(-1L to -1L)

    internal fun windowLine(index: Int, decodeMs: Long, inferMs: Long, totalMs: Long, stepMs: Long, bufferAheadSec: Double, lookahead: Int): String =
        "window idx=$index decodeMs=$decodeMs inferMs=$inferMs totalMs=$totalMs stepMs=$stepMs bufferAheadSec=${"%.2f".format(Locale.US, bufferAheadSec)} lookaheadWindows=$lookahead"

    internal fun failOpenLine(positionSec: Double, gapMs: Long, recovered: Boolean): String =
        if (recovered) "fail-open recovered positionSec=${"%.2f".format(Locale.US, positionSec)} gapMs=$gapMs"
        else "fail-open start positionSec=${"%.2f".format(Locale.US, positionSec)}"
}
