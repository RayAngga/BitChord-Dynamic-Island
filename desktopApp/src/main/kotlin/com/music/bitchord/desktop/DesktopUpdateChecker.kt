package com.music.bitchord.desktop

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Looks at the repo's "latest release" on GitHub once per launch and says whether it is newer
 * than the running build. The installer is not run from here: the dialog opens the asset in the
 * browser, so the user installs it the way they installed the first one.
 *
 * GitHub's "latest" skips pre-releases and drafts, so a `-beta` desktop build is only ever
 * nudged toward a published release.
 */
internal object DesktopUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        /** The installer for this platform, or null when the release has none. */
        val downloadUrl: String?,
        val notes: String?,
        val assetName: String? = null,
        val assetSize: Long = 0L,
        val assetDigest: String? = null,
    )

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/RayAngga/BitChord-Dynamic-Island/releases/latest"

    val currentVersion: String = System.getProperty("bitchord.version") ?: "1.9.3"

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient(CIO) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
        }
    }

    suspend fun check(): UpdateInfo? = runCatching {
        val response = http.get(LATEST_RELEASE_URL) {
            header("Accept", "application/vnd.github+json")
        }
        if (!response.status.isSuccess()) return@runCatching null
        val release = json.parseToJsonElement(response.bodyAsText()) as? JsonObject
            ?: return@runCatching null
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val url = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val latest = tag.removePrefix("v")
        if (!isNewer(latest, currentVersion)) return@runCatching null
        UpdateInfo(
            version = latest,
            releaseUrl = url,
            downloadUrl = installerAsset(release)?.get("browser_download_url")
                    ?.jsonPrimitive?.contentOrNull,
                assetName = installerAsset(release)?.get("name")?.jsonPrimitive?.contentOrNull,
                assetSize = installerAsset(release)?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                assetDigest = installerAsset(release)?.get("digest")?.jsonPrimitive?.contentOrNull,
            notes = release["body"]?.jsonPrimitive?.contentOrNull,
        )
    }.getOrNull()

        /**
         * Installer asset candidate(s) for [version] on this platform.
         *
         * Windows candidates are exact asset names, never suffixes: the normal
         * build must never select the windows10 (software-rendering) asset, and
         * a windows10 build (marked -Dbitchord.build.variant=windows10 by the
         * packager) must keep updating to the windows10 asset instead of
         * silently switching back to the GPU build. If the exact asset is
         * absent there is no direct download and the UI opens the release page.
         */
        fun installerAssetCandidates(
            version: String,
            isWindows: Boolean,
            isLinux: Boolean,
            windows10Build: Boolean,
        ): List<String> = when {
            isWindows -> listOf(
                "BitChord-$version-${if (windows10Build) "windows10" else "windows"}-x64-setup.exe",
            )
            isLinux -> listOf("-linux-x86_64.AppImage", "-linux-amd64.deb")
            else -> emptyList()
        }

    private fun installerAsset(release: JsonObject): JsonObject? {
        val assets = release["assets"] as? JsonArray ?: return null
        val version = release["tag_name"]?.jsonPrimitive?.contentOrNull
            ?.removePrefix("v")?.trim().orEmpty()
        val candidates = installerAssetCandidates(
            version = version,
            isWindows = DesktopPlatform.isWindows,
            isLinux = DesktopPlatform.isLinux,
            windows10Build = System.getProperty("bitchord.build.variant") == "windows10",
        )
        // A leading BitChord- marks an exact-name (Windows) candidate;
        // Linux candidates remain suffixes as before.
        return candidates.firstNotNullOfOrNull { candidate ->
            assets.firstOrNull { element ->
                val name = (element as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull ?: return@firstOrNull false
                if (candidate.startsWith("BitChord-")) {
                    name.equals(candidate, ignoreCase = true)
                } else {
                    name.endsWith(candidate, ignoreCase = true)
                }
            } as? JsonObject
        }
    }

    private class Parsed(val parts: List<Int>, val preRelease: Boolean)

    private fun parse(raw: String): Parsed {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return Parsed(base.split('.').map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    /** Numeric comparison, with a `-betaN` build counted as older than the plain release it leads up to. */
    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest)
        val c = parse(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.preRelease && !l.preRelease
    }
}
