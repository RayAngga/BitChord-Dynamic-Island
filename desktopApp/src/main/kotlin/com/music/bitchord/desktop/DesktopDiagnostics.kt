package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.time.Instant

/**
 * Island diagnostics for the Windows 10 report where the pill never
 * appears: a small log file plus a Settings section that shows and
 * copies it, so the next report comes with the machine facts instead
 * of a guess. This changes nothing about how the island behaves.
 */
internal object DesktopDiagnostics {

    private const val MAX_LOG_BYTES = 512 * 1024L

    fun logFile(): File {
        val appData = System.getenv("APPDATA")
        val base = if (!appData.isNullOrBlank()) {
            File(appData, "BitChord")
        } else {
            File(System.getProperty("user.home") ?: ".", ".bitchord")
        }
        return File(File(base, "logs"), "island.log")
    }

    private fun windowsBuild(): String {
        if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) {
            return "n/a"
        }
        return runCatching {
            val process = ProcessBuilder(
                "reg", "query",
                "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                "/v", "CurrentBuildNumber",
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            output.lineSequence()
                .firstOrNull { it.contains("CurrentBuildNumber") }
                ?.trim()?.substringAfterLast(" ")
                ?: "unknown"
        }.getOrElse { "unknown: " + it.message }
    }

    fun machineInfo(islandVisible: Boolean? = null): String = buildString {
        appendLine("BitChord " + DesktopUpdateChecker.currentVersion)
        appendLine(
            "os=" + System.getProperty("os.name") + " " + System.getProperty("os.version") +
                " build=" + windowsBuild() + " arch=" + System.getProperty("os.arch"),
        )
        appendLine("java=" + System.getProperty("java.version"))
        val monitors = DesktopIslandMonitor.availableMonitors()
        appendLine("monitors=" + monitors.size)
        monitors.forEachIndexed { index, monitor ->
            appendLine(
                "monitor[" + index + "] label=" + monitor.label +
                    " bounds=" + runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices[monitor.index].defaultConfiguration.bounds }.getOrNull() + " scale=" + runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices[monitor.index].defaultConfiguration.defaultTransform.scaleX }.getOrNull(),
            )
        }
        val selected = DesktopIslandMonitor.selectedIndex()
        appendLine("selectedMonitor=" + selected + " screen=" + DesktopIslandMonitor.selectedScreen())
        val size = islandStandbyWindowSize(twoLines = false)
        val anchor = DesktopIslandMonitor.islandTopCenter(size)
        appendLine("islandBounds x=" + anchor.x + " y=" + anchor.y + " size=" + size)
        appendLine("islandEnabled=" + DesktopIslandFeed.enabled.value)
        if (islandVisible != null) appendLine("islandVisible=" + islandVisible)
    }

    /** Append one island-window creation/showing record to the log. */
    fun logIslandWindow(setToolWindowResult: Boolean, visible: Boolean) {
        runCatching {
            val file = logFile()
            file.parentFile?.mkdirs()
            if (file.exists() && file.length() > MAX_LOG_BYTES) {
                val rotated = File(file.parentFile, "island.log.1")
                rotated.delete()
                file.renameTo(rotated)
            }
            file.appendText(
                buildString {
                    appendLine("--- " + Instant.now() + " island window")
                    append(machineInfo(islandVisible = visible))
                    appendLine("setToolWindow=" + setToolWindowResult)
                },
            )
        }
    }

    fun latestLog(): String = runCatching {
        val file = logFile()
        if (!file.exists()) "" else file.readText().takeLast(20_000)
    }.getOrDefault("")

    fun copyToClipboard(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)
}

@Composable
internal fun DiagnosticsSettingsRow() {
    var copied by remember { mutableStateOf(false) }
    val info = remember { DesktopDiagnostics.machineInfo() }
    val log = remember { DesktopDiagnostics.latestLog() }
    val karaokeLog = remember { DesktopKaraokeLog.latest() }
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        Text(
            DesktopStrings["d_diagnostics", "Diagnostik"],
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            DesktopStrings[
                "d_diagnostics_desc",
                "Info mesin dan log poni untuk laporan masalah",
            ],
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        SelectionContainer {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(info, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("karaoke.log: " + DesktopKaraokeLog.file().absolutePath, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text(karaokeLog.ifBlank { DesktopStrings["d_karaoke_log_empty", "Belum ada log karaoke."] }, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text(
                    log.ifBlank {
                        DesktopStrings["d_diagnostics_empty", "Belum ada log poni."]
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                copied = DesktopDiagnostics.copyToClipboard(info + log + "\n--- karaoke.log (" + DesktopKaraokeLog.file().absolutePath + ") ---\n" + karaokeLog)
            },
        ) {
            Text(DesktopStrings["d_copy_log", "Salin log"])
        }
        OutlinedButton(onClick = { copied = DesktopDiagnostics.copyToClipboard(karaokeLog) }) {
            Text(DesktopStrings["d_copy_karaoke_log", "Salin log karaoke"])
        }
        if (copied) {
            Text(
                DesktopStrings["d_log_copied", "Log tersalin."],
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
