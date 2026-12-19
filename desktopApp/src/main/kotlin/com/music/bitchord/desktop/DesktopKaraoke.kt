package com.music.bitchord.desktop

import com.music.bitchord.playback.karaoke.StemCut
import com.music.bitchord.playback.karaoke.StemSeparator
import com.music.bitchord.playback.karaoke.TrackMasks
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DesktopKaraokeModelState { Missing, Downloading, Ready, Error }

enum class DesktopKaraokeStatus { Off, Preparing, Active, TooSlow, Error }

data class DesktopKaraokeUiState(
    val enabled: Boolean = false,
    val vocal: Float = DesktopKaraoke.DEFAULT_VOCAL,
    val drums: Float = 1f,
    val bass: Float = 1f,
    val other: Float = 1f,
    val modelState: DesktopKaraokeModelState = DesktopKaraokeModelState.Missing,
    val downloadBytes: Long = 0L,
    val status: DesktopKaraokeStatus = DesktopKaraokeStatus.Off,
    val errorMessage: String? = null,
)

/**
 * Desktop karaoke controller: model download, device benchmark, mask worker
 * ahead of the playhead, and the audio-thread StemCut stage.
 *
 * Behaviour mirrors upstream Android: masks are computed ahead per 7.8 s
 * window (7.3 s step), seek and track changes fail open with the original
 * audio until the next window mask is ready, karaoke turns itself off on
 * the next song, and it is bypassed while a crossfade/automix mix runs.
 */
object DesktopKaraoke {
    const val DEFAULT_VOCAL = 0.2f
    const val MODEL_FILE_NAME = "model_stems_scnet_q8.onnx"
    const val MODEL_URL =
        "https://github.com/kushagrasinghx/BitChord/releases/download/v1.11.1/model_stems_scnet_q8.onnx"
    const val MODEL_BYTES = 26_844_182L
    const val MODEL_SHA256 =
        "2b7ea1b451dc18a4c51d25ffbd4e4b3d4570bd9a1798425ba421f05b29abede5"
    const val LATENCY_FRAMES = StemCut.LATENCY
    fun latencyFrames(sampleRate: Int): Int = StemCut.fftSizeFor(sampleRate)
    // A window must be inferred well inside the 7.3 s step to stay ahead.
    // Inference alone must leave room for decode inside the 7.3 s
    // window step; 6.5 s passed PCs whose total per window then
    // exceeded the step and dropped in and out.
    const val BENCHMARK_LIMIT_MILLIS = 5_800L
    const val DECODE_ALLOWANCE_SECONDS = 1.0
    const val STEP_SAMPLES = 321_930

    private val _state = MutableStateFlow(DesktopKaraokeUiState())
    val state: StateFlow<DesktopKaraokeUiState> = _state.asStateFlow()

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "bitchord-karaoke").apply { isDaemon = true }
    }

    @Volatile private var enabled = false
    @Volatile private var vocalLevel = DEFAULT_VOCAL
    @Volatile private var drumsLevel = 1f
    @Volatile private var bassLevel = 1f
    @Volatile private var otherLevel = 1f
    @Volatile private var boundTrackId: String? = null
    @Volatile private var snapshot: TrackSnapshot? = null
    @Volatile private var generation = 0
    @Volatile private var benchmarkPassed = false
    @Volatile private var benchmarkMillis = 0L
    @Volatile private var sinkSampleRate = 0
    @Volatile private var lastWindowIndex = -1
    @Volatile private var lastDecodeMs = 0L
    @Volatile private var lastInferMs = 0L
    @Volatile private var lastTotalMs = 0L
    @Volatile private var failOpenSinceMs = 0L
    @Volatile private var inFailOpen = false
    @Volatile private var firstWindowTotalMs = -1L
    @Volatile private var workerThread: Thread? = null
    // One decoder reused across windows of a track, plus the 0.5 s tail
    // the next window overlaps. Opening and seeking a fresh network
    // decoder per window added seconds the benchmark never measured.
    private var windowDecoder: DesktopAudioDecoder? = null
    private var windowDecoderIndex = Int.MIN_VALUE
    private var windowDecoderUrl: String? = null
    private var tailLeft: FloatArray? = null
    private var tailRight: FloatArray? = null
    @Volatile private var masks: TrackMasks? = null
    @Volatile private var maskTrackId: String? = null

    internal data class TrackSnapshot(
        val id: String,
        val stream: DesktopStream,
        val durationSeconds: Double,
        val positionUs: Long,
        val playing: Boolean,
        val mixing: Boolean,
    )

    fun modelFile(): File {
        val appData = System.getenv("APPDATA")
        val base = if (!appData.isNullOrBlank()) {
            File(appData, "BitChord")
        } else {
            File(System.getProperty("user.home"), ".bitchord")
        }
        return File(File(base, "models"), MODEL_FILE_NAME)
    }

    fun refreshModelState() {
        val file = modelFile()
        val ready = file.isFile && file.length() == MODEL_BYTES
        _state.update { current ->
            if (current.modelState == DesktopKaraokeModelState.Downloading) current
            else current.copy(
                modelState = if (ready) DesktopKaraokeModelState.Ready
                else DesktopKaraokeModelState.Missing,
                downloadBytes = if (ready) MODEL_BYTES else 0L,
            )
        }
    }

    fun setEnabled(value: Boolean) {
        refreshModelState()
        if (value) {
            vocalLevel = DEFAULT_VOCAL
            drumsLevel = 1f
            bassLevel = 1f
            otherLevel = 1f
            boundTrackId = snapshot?.id
            enabled = true
            generation++
            val gen = generation
            _state.update {
                it.copy(
                    enabled = true, vocal = vocalLevel, drums = drumsLevel,
                    bass = bassLevel, other = otherLevel,
                    status = DesktopKaraokeStatus.Preparing, errorMessage = null,
                )
            }
            if (_state.value.modelState == DesktopKaraokeModelState.Ready) {
                executor.execute { runWorker(gen) }
            }
        } else {
            disableInternal(DesktopKaraokeStatus.Off, null)
        }
    }

    private fun disableInternal(status: DesktopKaraokeStatus, error: String?) {
        val heapAfter = DesktopKaraokeLog.heapMb(); log("session end status=$status heapUsedMb=${heapAfter.first} heapMaxMb=${heapAfter.second} rssMb=${DesktopKaraokeLog.rssMb()} firstWindowTotalMs=$firstWindowTotalMs"); firstWindowTotalMs = -1; inFailOpen = false
        enabled = false
        generation++
        // Wake the worker now instead of letting it finish the current
        // window; its finally block closes the decoder and the ONNX
        // session and asks for the memory back.
        workerThread?.interrupt()
        masks = null
        maskTrackId = null
        boundTrackId = null
        _state.update { it.copy(enabled = false, status = status, errorMessage = error) }
    }

    /** UI order: 0 vocal, 1 drums, 2 bass, 3 other. */
    fun setLevel(index: Int, value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        when (index) {
            0 -> vocalLevel = clamped
            1 -> drumsLevel = clamped
            2 -> bassLevel = clamped
            else -> otherLevel = clamped
        }
        _state.update {
            when (index) {
                0 -> it.copy(vocal = clamped)
                1 -> it.copy(drums = clamped)
                2 -> it.copy(bass = clamped)
                else -> it.copy(other = clamped)
            }
        }
    }

    fun resetLevels() {
        vocalLevel = DEFAULT_VOCAL
        drumsLevel = 1f
        bassLevel = 1f
        otherLevel = 1f
        _state.update { it.copy(vocal = vocalLevel, drums = 1f, bass = 1f, other = 1f) }
    }

    fun downloadModel() {
        refreshModelState()
        if (_state.value.modelState == DesktopKaraokeModelState.Ready ||
            _state.value.modelState == DesktopKaraokeModelState.Downloading
        ) return
        _state.update {
            it.copy(
                modelState = DesktopKaraokeModelState.Downloading,
                downloadBytes = 0L, errorMessage = null,
            )
        }
        executor.execute {
            try {
                downloadModelBlocking()
                _state.update {
                    it.copy(
                        modelState = DesktopKaraokeModelState.Ready,
                        downloadBytes = MODEL_BYTES,
                    )
                }
                if (enabled) {
                    generation++
                    runWorker(generation)
                }
            } catch (error: Throwable) {
                log("model download failed: " + error.message)
                _state.update {
                    it.copy(
                        modelState = DesktopKaraokeModelState.Error,
                        errorMessage = error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }

    private fun downloadModelBlocking() {
        val target = modelFile()
        val dir = target.parentFile
        if (!dir.exists()) dir.mkdirs()
        val temp = File(dir, MODEL_FILE_NAME + ".part")
        var connection: HttpURLConnection? = null
        try {
            connection = URL(MODEL_URL).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "BitChord-Desktop")
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP " + code)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        total += read
                        _state.update { it.copy(downloadBytes = total) }
                    }
                }
            }
            if (total != MODEL_BYTES) error("Ukuran model " + total + " dari " + MODEL_BYTES)
            val sha = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            if (sha != MODEL_SHA256) error("SHA-256 model tidak cocok")
            try {
                Files.move(
                    temp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (ignored: Throwable) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            connection?.disconnect()
            if (temp.exists() && modelFile().length() != MODEL_BYTES) temp.delete()
        }
    }

    /** Called by the playback engine whenever its published state moves. */
    internal fun onTrackSnapshot(next: TrackSnapshot?) {
        val previous = snapshot
        snapshot = next
        if (!enabled) return
        val bound = boundTrackId
        if (next != null && bound == null) {
            boundTrackId = next.id
            return
        }
        if (next != null && bound != null && next.id != bound) {
            // Karaoke is per-song: it switches itself off on the next track.
            disableInternal(DesktopKaraokeStatus.Off, null)
            return
        }
        if (next != null && previous != null && next.id == previous.id) {
            val jumpUs = abs(next.positionUs - previous.positionUs)
            if (jumpUs > 2_000_000L) {
                // Seek: drop masks so playback fails open until the new
                // window mask is ready, without pausing or buffering.
                masks = null
                maskTrackId = null
                generation++
                val gen = generation
                executor.execute { runWorker(gen) }
            }
        }
    }

    private fun log(message: String) {
        DesktopKaraokeLog.log(message)
        try {
            val file = DesktopDiagnostics.logFile()
            file.parentFile?.mkdirs()
            file.appendText("karaoke: " + message + System.lineSeparator())
        } catch (ignored: Throwable) {
            System.err.println("karaoke: " + message)
        }
    }

    internal fun isBenchmarkFastEnough(millis: Long): Boolean = millis <= BENCHMARK_LIMIT_MILLIS

    private fun runBenchmark(separator: StemSeparator): Boolean {
        val left = FloatArray(StemSeparator.SEGMENT_SAMPLES)
        val right = FloatArray(StemSeparator.SEGMENT_SAMPLES)
        var phase = 0.0
        for (i in left.indices) {
            val value = (kotlin.math.sin(phase) * 0.3).toFloat()
            left[i] = value
            right[i] = value * 0.9f
            phase += 0.05
        }
        val started = System.nanoTime()
        val result = separator.separate(left, right) ?: return false
        val wallMillis = (System.nanoTime() - started) / 1_000_000L
        val millis = maxOf(result.millis, wallMillis)
        benchmarkMillis = millis
        log("benchmark inference " + millis + " ms for a 7.8 s window")
        return isBenchmarkFastEnough(millis)
    }

    private fun runWorker(gen: Int) {
        workerThread = Thread.currentThread()
        Thread.currentThread().priority = Thread.MAX_PRIORITY
        var separator: StemSeparator? = null
        try {
            if (!enabled || gen != generation) return
                    val cores = Runtime.getRuntime().availableProcessors()
        val heapBefore = DesktopKaraokeLog.heapMb()
        log("session start cores=$cores ortThreads=${karaokeThreads(cores)} benchmarkMs=$benchmarkMillis gateMs=$BENCHMARK_LIMIT_MILLIS decodeAllowanceSec=$DECODE_ALLOWANCE_SECONDS sinkSampleRate=$sinkSampleRate decoderSampleRate=${StemSeparator.RATE.toInt()} heapUsedMb=${heapBefore.first} heapMaxMb=${heapBefore.second}")
        separator = StemSeparator({ modelFile().absolutePath }, threads = karaokeThreads())
            if (!benchmarkPassed) {
                if (!runBenchmark(separator)) {
                    if (gen == generation) {
                        disableInternal(DesktopKaraokeStatus.TooSlow, null)
                    }
                    return
                }
                benchmarkPassed = true
            }
            while (enabled && gen == generation) {
                val current = snapshot
                if (current == null) {
                    Thread.sleep(200)
                    continue
                }
                var trackMasks = masks
                if (trackMasks == null || maskTrackId != current.id) {
                    val stream = current.stream
                    val duration = current.durationSeconds
                    val sep = separator
                    trackMasks = TrackMasks { index ->
                        computeWindow(sep, stream, duration, index)
                    }
                    // Seed the schedule with the measured inference time plus a
        // decode allowance so the first window builds a buffer instead
        // of landing under the playhead and running dry.
        trackMasks.seedComputeSeconds = benchmarkMillis / 1000.0 + DECODE_ALLOWANCE_SECONDS
        masks = trackMasks
                    maskTrackId = current.id
                }
                val positionSeconds = current.positionUs / 1_000_000.0
                trackMasks.playheadAt(positionSeconds)
                val ready = trackMasks.ready
                _state.update {
                    if (!it.enabled) it else it.copy(
                        status = if (ready) DesktopKaraokeStatus.Active
                        else DesktopKaraokeStatus.Preparing,
                    )
                }
                if (trackMasks.step()) {
                        val lookahead = trackMasks.adaptLookahead(lastTotalMs / 1000.0)
                        log(DesktopKaraokeLog.windowLine(lastWindowIndex, lastDecodeMs, lastInferMs, lastTotalMs, (TrackMasks.STEP_SECONDS * 1000).toLong(), trackMasks.bufferAheadSeconds(positionSeconds), lookahead))
                    } else Thread.sleep(120)
            }
        } catch (error: Throwable) {
            if (gen == generation && enabled) {
                log("worker failed: " + error.message)
                disableInternal(
                    DesktopKaraokeStatus.Error,
                    error.message ?: error.javaClass.simpleName,
                )
            }
        } finally {
            closeWindowDecoder()
            try { separator?.close() } catch (ignored: Throwable) { }
            if (generation == gen) masks = null
            if (workerThread === Thread.currentThread()) workerThread = null
            Thread.interrupted()
            // The session, masks and decoder buffers are unreachable now;
            // ask the JVM to collect and uncommit so RAM falls back
            // towards the pre-karaoke baseline instead of staying at the
            // karaoke peak until some later allocation forces a GC.
            System.gc()
                DesktopWindowsAudio.trimWorkingSet()
                DesktopKaraokeLog.log("session closed rssMb=${DesktopKaraokeLog.rssMb()} heapUsedMb=${DesktopKaraokeLog.heapMb().first}")
        }
    }

    private fun computeWindow(
        separator: StemSeparator,
        stream: DesktopStream,
        durationSeconds: Double,
        index: Int,
    ): TrackMasks.Result {
        val windowStartNs = System.nanoTime()
        val startSeconds = index * TrackMasks.STEP_SECONDS
        if (durationSeconds > 0.0 && startSeconds >= durationSeconds) {
            return TrackMasks.Result.PastEnd
        }
        val left = FloatArray(StemSeparator.SEGMENT_SAMPLES)
        val right = FloatArray(StemSeparator.SEGMENT_SAMPLES)
        // Sequential windows reuse one decoder and the 0.5 s tail the
        // next window overlaps, decoding only the new 7.3 s step. A
        // fresh decoder per window re-opened the network stream and
        // seeked every step, adding unmeasured seconds that made masks
        // arrive late. Only a jump (seek, track change, first window)
        // opens and seeks.
        val overlap = StemSeparator.SEGMENT_SAMPLES - STEP_SAMPLES
        val sequential = windowDecoder != null && windowDecoderUrl == stream.url &&
            index == windowDecoderIndex + 1 && tailLeft != null && tailRight != null
        try {
            val decoder: DesktopAudioDecoder
            var filled = 0
            if (sequential) {
                decoder = windowDecoder!!
                System.arraycopy(tailLeft!!, 0, left, 0, overlap)
                System.arraycopy(tailRight!!, 0, right, 0, overlap)
                filled = overlap
            } else {
                closeWindowDecoder()
                decoder = DesktopAudioDecoder()
                val opened = decoder.open(
                    stream.url,
                    stream.headers,
                    DesktopPcmFormat(
                        sampleRate = 44_100,
                        channels = 2,
                        bytesPerSample = 4,
                        isFloat = true,
                    ),
                    stream.windowedReads,
                    stream.transport,
                )
                if (opened.isFailure) {
                    decoder.close()
                    return TrackMasks.Result.Failed
                }
                windowDecoder = decoder
                windowDecoderUrl = stream.url
                if (startSeconds > 0.0) {
                    decoder.seek((startSeconds * 1_000_000.0).toLong())
                }
            }
            while (filled < StemSeparator.SEGMENT_SAMPLES) {
                val block = decoder.readSamples() ?: break
                val frames = minOf(block.size / 2, StemSeparator.SEGMENT_SAMPLES - filled)
                if (frames <= 0) break
                for (i in 0 until frames) {
                    left[filled + i] = block[i * 2]
                    right[filled + i] = block[i * 2 + 1]
                }
                filled += frames
            }
            if (filled == 0) {
                closeWindowDecoder()
                return TrackMasks.Result.PastEnd
            }
            tailLeft = left.copyOfRange(STEP_SAMPLES, StemSeparator.SEGMENT_SAMPLES)
            tailRight = right.copyOfRange(STEP_SAMPLES, StemSeparator.SEGMENT_SAMPLES)
            windowDecoderIndex = index
        } catch (failure: Throwable) {
            closeWindowDecoder()
            if (failure is InterruptedException) throw failure
            return TrackMasks.Result.Failed
        }
        val decodeDoneNs = System.nanoTime()
        val result = separator.separate(left, right)
            ?: return TrackMasks.Result.Failed
                val totalMs = (System.nanoTime() - windowStartNs) / 1_000_000
        lastWindowIndex = index
        lastDecodeMs = (decodeDoneNs - windowStartNs) / 1_000_000
        lastTotalMs = totalMs
        lastInferMs = totalMs - lastDecodeMs
        if (firstWindowTotalMs < 0) {
            firstWindowTotalMs = totalMs
            log("first-window totalMs=$totalMs decodeMs=$lastDecodeMs inferMs=$lastInferMs benchmarkMs=$benchmarkMillis stepMs=${(TrackMasks.STEP_SECONDS * 1000).toLong()} sustainable=${totalMs <= TrackMasks.STEP_SECONDS * 1000}")
        }
        return TrackMasks.Result.Ready(TrackMasks.Window(startSeconds, result.stems))
    }

    private fun closeWindowDecoder() {
        try { windowDecoder?.close() } catch (ignored: Throwable) { }
        windowDecoder = null
        windowDecoderUrl = null
        windowDecoderIndex = Int.MIN_VALUE
        tailLeft = null
        tailRight = null
    }


    // Audio-thread stage. Only touched from the playback engine thread.
    private var cut = StemCut(channels = 2, sampleRate = 44_100)
    private var cutOutput = FloatArray(0)
    private var cutTrackId: String? = null
    private var cutNextFrame = 0L
private var lastCutLogSec = -100.0
    private var cutSampleRate = 0

    /**
     * Processes the current-track block in place. Returns true while the
     * 4096-frame StemCut latency is in the signal path, so the engine can
     * hold its reported position back by the same amount.
     */
    private fun noteFailOpen(covered: Boolean, positionSec: Double) {
        if (!covered && !inFailOpen) {
            inFailOpen = true
            failOpenSinceMs = System.currentTimeMillis()
            DesktopKaraokeLog.log(DesktopKaraokeLog.failOpenLine(positionSec, 0, false))
        } else if (covered && inFailOpen) {
            inFailOpen = false
            DesktopKaraokeLog.log(DesktopKaraokeLog.failOpenLine(positionSec, System.currentTimeMillis() - failOpenSinceMs, true))
        }
    }

    fun process(
        block: FloatArray,
        count: Int,
        channels: Int,
        sampleRate: Int,
        trackId: String?,
        trackFrameStart: Long,
        mixing: Boolean,
        speed: Float,
    ): Boolean {
        if (!enabled || mixing || channels != 2 || count <= 0 ||
            abs(speed - 1f) > 0.001f || trackId == null || trackId != boundTrackId
        ) {
            cutTrackId = null
            return false
        }
        val frames = count / channels
        if (frames <= 0) return false
        if (cutOutput.size < count) cutOutput = FloatArray(count)
        if (cutTrackId != trackId || cutSampleRate != sampleRate ||
            abs(trackFrameStart - cutNextFrame) > frames + cut.latencyFrames
        ) {
            if (cutSampleRate != sampleRate) cut = StemCut(channels = 2, sampleRate = sampleRate)
            DesktopKaraokeLog.log("cut reset rate=$sampleRate fft=${cut.fftSize} hop=${cut.hop} latencyFrames=${cut.latencyFrames} trackFrameStart=$trackFrameStart cutNextFrame=$cutNextFrame vocal=${vocalLevel} prevTrack=${cutTrackId} prevRate=${cutSampleRate} offsetFrames=${trackFrameStart - cutNextFrame}")
            cut.reset(trackFrameStart)
            cutTrackId = trackId
            cutSampleRate = sampleRate
        }
        cut.levels[0] = drumsLevel
        cut.levels[1] = bassLevel
        cut.levels[2] = otherLevel
        cut.levels[3] = vocalLevel
        val currentMasks = masks
        if (sampleRate != sinkSampleRate) {
            sinkSampleRate = sampleRate
            DesktopKaraokeLog.log("sink sampleRate=$sampleRate decoderSampleRate=${StemSeparator.RATE.toInt()} blockFrames=$frames cutFft=${cut.fftSize} cutHop=${cut.hop} cutLatencyFrames=${cut.latencyFrames}")
        }
        val positionSec = trackFrameStart.toDouble() / sampleRate
        noteFailOpen(currentMasks != null && maskTrackId == trackId && currentMasks.hasMaskAt(positionSec), positionSec)
        cut.process(block, frames, cutOutput) { sample, channel, into ->
            currentMasks != null && maskTrackId == trackId &&
                currentMasks.sharesAt(sample, sampleRate, channel, into)
        }
        System.arraycopy(cutOutput, 0, block, 0, count)
if (positionSec - lastCutLogSec >= 5.0) { lastCutLogSec = positionSec; DesktopKaraokeLog.log("cut stats pos=$positionSec vocal=$vocalLevel drums=$drumsLevel bass=$bassLevel other=$otherLevel meanGain=${cut.lastMeanGain} vocalShare=${cut.lastVocalShare} centre=${cut.lastCentreSample} trackFrameStart=$trackFrameStart") }
        cutNextFrame = trackFrameStart + frames
        return true
    }
}


/**
 * ONNX intra-op threads for the mask worker. Two threads (the phone
 * setting this was ported from) left desktop cores idle while
 * inference ran close to the window step; use most cores but keep
 * two free for playback, decode and the island UI.
 */
fun karaokeThreads(cores: Int = Runtime.getRuntime().availableProcessors()): Int =
(cores - 2).coerceIn(2, 6)
