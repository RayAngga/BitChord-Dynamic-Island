package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.system.exitProcess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full in-app update: download the Windows setup.exe here, verify it
 * against the GitHub asset digest (or exact size), then hand over to
 * a small PowerShell helper that waits for this process to exit, runs
 * the jpackage/WiX installer silently (/quiet /norestart, per-user),
 * and relaunches the app. Any failure before the handover leaves the
 * installed version untouched and offers the manual browser download.
 */
internal object DesktopUpdater {

    sealed interface State {
        data object Idle : State
        data class Downloading(val downloaded: Long, val total: Long) : State
        data object Verifying : State
        data object Installing : State
        data class Failed(val message: String) : State
    }

    fun canAutoInstall(update: DesktopUpdateChecker.UpdateInfo): Boolean =
        DesktopPlatform.isWindows &&
            update.downloadUrl?.endsWith(".exe", ignoreCase = true) == true

    private fun updateDir(): File =
        File(System.getProperty("java.io.tmpdir"), "BitChord-update").apply { mkdirs() }

    suspend fun downloadAndInstall(
        update: DesktopUpdateChecker.UpdateInfo,
        onState: (State) -> Unit,
    ) {
        val url = update.downloadUrl ?: error("no download url")
        val name = update.assetName ?: if (System.getProperty("bitchord.build.variant") == "windows10") "BitChord-windows10-x64-setup.exe" else "BitChord-windows-x64-setup.exe"
        val target = File(updateDir(), name)
        try {
            withContext(Dispatchers.IO) {
                download(url, target, update.assetSize, onState)
                onState(State.Verifying)
                verify(target, update)
            }
            onState(State.Installing)
            launchSilentInstaller(target)
            // The helper waits for this PID, installs, relaunches.
            exitProcess(0)
        } catch (e: CancellationException) {
            target.delete()
            onState(State.Idle)
            throw e
        } catch (e: Exception) {
            target.delete()
            onState(State.Failed(e.message ?: e.javaClass.simpleName))
        }
    }

    private suspend fun download(
        url: String,
        target: File,
        expectedSize: Long,
        onState: (State) -> Unit,
    ) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "BitChord-Desktop")
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        try {
            if (connection.responseCode !in 200..299) {
                error("HTTP " + connection.responseCode)
            }
            val total = when {
                expectedSize > 0 -> expectedSize
                connection.contentLengthLong > 0 -> connection.contentLengthLong
                else -> 0L
            }
            onState(State.Downloading(0L, total))
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        withContext(Dispatchers.IO) { ensureActive() }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onState(State.Downloading(downloaded, total))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun verify(file: File, update: DesktopUpdateChecker.UpdateInfo) {
        if (update.assetSize > 0 && file.length() != update.assetSize) {
            error(
                "size mismatch: " + file.length() + " != " + update.assetSize,
            )
        }
        val digest = update.assetDigest?.substringAfter(":")?.trim()
        if (!digest.isNullOrBlank()) {
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    sha.update(buffer, 0, read)
                }
            }
            val actual = sha.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(digest, ignoreCase = true)) {
                error("SHA-256 mismatch")
            }
        } else if (update.assetSize <= 0) {
            error("no digest or size to verify against")
        }
    }

    private fun appExecutable(): String? =
        System.getProperty("jpackage.app-path")
            ?: ProcessHandle.current().info().command().orElse(null)

    private fun launchSilentInstaller(setup: File) {
        val pid = ProcessHandle.current().pid()
        val appExe = appExecutable()
        val logDir = File(DesktopDiagnostics.logFile().parentFile, "update.log")
        logDir.parentFile?.mkdirs()
        val script = File(updateDir(), "install-update.ps1")
        val q = Char(34).toString()
        script.writeText(
            buildString {
                appendLine(Char(36).toString() + "ErrorActionPreference = " + q + "Continue" + q)
                appendLine("Wait-Process -Id " + pid + " -Timeout 120 -ErrorAction SilentlyContinue")
                appendLine("Start-Sleep -Seconds 1")
                appendLine(Char(36).toString() + "p = Start-Process -FilePath " + q + setup.absolutePath + q + " -ArgumentList /quiet,/norestart -Wait -PassThru")
                appendLine(
                    "Add-Content -Path " + q + logDir.absolutePath + q +
                        " -Value (" + q + "installer exit=" + q + " + " + Char(36) + "p.ExitCode)",
                )
                if (!appExe.isNullOrBlank()) {
                    appendLine("if (Test-Path " + q + appExe + q + ") { Start-Process -FilePath " + q + appExe + q + " }")
                }
            },
        )
        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-WindowStyle", "Hidden",
            "-ExecutionPolicy", "Bypass", "-File", script.absolutePath,
        ).start()
    }
}

@Composable
internal fun UpdateDialog(
    update: DesktopUpdateChecker.UpdateInfo,
    onDismiss: () -> Unit,
) {
    var state by remember { mutableStateOf<DesktopUpdater.State>(DesktopUpdater.State.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val body = DesktopStrings[
        "d_update_body",
        "BitChord %1\$s sudah tersedia — kamu memakai %2\$s.",
    ].replace("%1\$s", update.version)
        .replace("%2\$s", DesktopUpdateChecker.currentVersion)
    AlertDialog(
        onDismissRequest = {
            if (state is DesktopUpdater.State.Idle ||
                state is DesktopUpdater.State.Failed
            ) {
                onDismiss()
            }
        },
        title = { Text(DesktopStrings["d_update_available", "Pembaruan tersedia"]) },
        text = {
            Column {
                Text(body)
                update.notes?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it.take(600))
                }
                when (val current = state) {
                    is DesktopUpdater.State.Downloading -> {
                        Spacer(Modifier.height(12.dp))
                        val fraction = if (current.total > 0) {
                            (current.downloaded.toFloat() / current.total).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            DesktopStrings["d_downloading_update", "Mengunduh pembaruan"] +
                                " " + (fraction * 100).toInt() + "% (" +
                                "%.1f".format(current.downloaded / 1048576.0) + " / " +
                                "%.1f".format(current.total / 1048576.0) + " MB)",
                        )
                    }
                    DesktopUpdater.State.Verifying -> {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(DesktopStrings["d_verifying_update", "Memverifikasi unduhan…"])
                    }
                    DesktopUpdater.State.Installing -> {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            DesktopStrings[
                                "d_installing_update",
                                "Memasang pembaruan, aplikasi akan dibuka lagi…",
                            ],
                        )
                    }
                    is DesktopUpdater.State.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            DesktopStrings["d_update_failed", "Pembaruan gagal:"] +
                                " " + current.message,
                        )
                    }
                    DesktopUpdater.State.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is DesktopUpdater.State.Downloading -> TextButton(
                    onClick = { job?.cancel() },
                ) { Text(DesktopStrings["cancel_download", "Batalkan unduhan"]) }
                is DesktopUpdater.State.Failed -> TextButton(
                    onClick = {
                        DesktopExternalLinks.open(update.downloadUrl ?: update.releaseUrl)
                        onDismiss()
                    },
                ) { Text(DesktopStrings["d_download_manual", "Unduh manual"]) }
                DesktopUpdater.State.Verifying,
                DesktopUpdater.State.Installing -> TextButton(
                    onClick = {},
                    enabled = false,
                ) { Text(DesktopStrings["d_download", "Unduh"]) }
                DesktopUpdater.State.Idle -> TextButton(
                    onClick = {
                        if (DesktopUpdater.canAutoInstall(update)) {
                            job = scope.launch {
                                DesktopUpdater.downloadAndInstall(update) { state = it }
                            }
                        } else {
                            DesktopExternalLinks.open(
                                update.downloadUrl ?: update.releaseUrl,
                            )
                            onDismiss()
                        }
                    },
                ) { Text(DesktopStrings["d_download", "Unduh"]) }
            }
        },
        dismissButton = {
            if (state is DesktopUpdater.State.Idle ||
                state is DesktopUpdater.State.Failed
            ) {
                TextButton(onClick = onDismiss) {
                    Text(DesktopStrings["d_later", "Nanti"])
                }
            }
        },
    )
}
