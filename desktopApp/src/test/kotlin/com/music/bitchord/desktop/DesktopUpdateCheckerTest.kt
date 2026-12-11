package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopUpdateCheckerTest {
    @Test
    fun `normal windows build selects only the exact normal setup asset`() {
        val candidates = DesktopUpdateChecker.installerAssetCandidates(
            version = "1.9.3", isWindows = true, isLinux = false, windows10Build = false,
        )
        assertEquals(listOf("BitChord-1.9.3-windows-x64-setup.exe"), candidates)
        assertTrue(candidates.none { "windows10" in it })
    }

    @Test
    fun `windows10 build selects only the exact windows10 setup asset`() {
        val candidates = DesktopUpdateChecker.installerAssetCandidates(
            version = "1.9.3", isWindows = true, isLinux = false, windows10Build = true,
        )
        assertEquals(listOf("BitChord-1.9.3-windows10-x64-setup.exe"), candidates)
    }

    @Test
    fun `linux candidates are unchanged`() {
        assertEquals(
            listOf("-linux-x86_64.AppImage", "-linux-amd64.deb"),
            DesktopUpdateChecker.installerAssetCandidates("1.9.3", false, true, false),
        )
    }
}
