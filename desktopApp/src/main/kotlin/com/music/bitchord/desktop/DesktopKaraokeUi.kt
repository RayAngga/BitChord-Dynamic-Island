package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// Locked karaoke preview palette, shared with the island dropdown.
internal val KaraokePanelColor = Color(0xFF101216)
internal val KaraokeBorderColor = Color(0xFF2A2E35)
internal val KaraokeGold = Color(0xFFE9C46A)
internal val KaraokeDivider = Color(0xFF1D1F24)

@Composable
internal fun karaokeString(key: String, fallback: String): String {
    val language = DesktopStrings.language
    return DesktopStrings.get(key, fallback)
}

/** Pill toggle for the main lyrics header. */
@Composable
internal fun DesktopKaraokePill(modifier: Modifier = Modifier) {
    val state by DesktopKaraoke.state.collectAsState()
    LaunchedEffect(Unit) { DesktopKaraoke.refreshModelState() }
    val active = state.enabled
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(KaraokePanelColor)
            .border(
                1.dp,
                if (active) KaraokeGold else KaraokeBorderColor,
                RoundedCornerShape(50),
            )
            .clickable { DesktopKaraoke.setEnabled(!active) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Rounded.Mic,
            contentDescription = karaokeString("d_karaoke", "Karaoke"),
            tint = if (active) KaraokeGold else Color(0xFFB8BDC7),
            modifier = Modifier.size(16.dp),
        )
        Text(
            karaokeString("d_karaoke", "Karaoke"),
            color = if (active) KaraokeGold else Color(0xFFE8E8E8),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (active) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(KaraokeGold))
        }
    }
}

/**
 * Karaoke panel used below the main lyrics and inside the island dropdown.
 * [compact] trims the footer for the 330 dp island dropdown.
 */
@Composable
internal fun DesktopKaraokePanel(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val state by DesktopKaraoke.state.collectAsState()
    LaunchedEffect(Unit) { DesktopKaraoke.refreshModelState() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KaraokePanelColor)
            .border(1.dp, KaraokeBorderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                karaokeString("d_karaoke", "Karaoke"),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    state.status == DesktopKaraokeStatus.TooSlow ->
                        karaokeString("d_karaoke_too_slow", "Device too slow")
                    state.status == DesktopKaraokeStatus.Error ->
                        karaokeString("d_karaoke_error", "Karaoke stopped")
                    !state.enabled -> ""
                    state.status == DesktopKaraokeStatus.Active ->
                        karaokeString("d_karaoke_active", "Vocals lowered · on")
                    else -> karaokeString("d_karaoke_preparing", "Preparing…")
                },
                color = KaraokeGold,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            state.modelState == DesktopKaraokeModelState.Downloading -> {
                val fraction = (state.downloadBytes.toFloat() /
                    DesktopKaraoke.MODEL_BYTES.toFloat()).coerceIn(0f, 1f)
                Text(
                    karaokeString("d_karaoke_downloading", "Downloading model…"),
                    color = Color(0xFFB8BDC7), fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(KaraokeDivider),
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction).height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(KaraokeGold),
                    )
                }
                Spacer(Modifier.height(8.dp))
                val downloadedMb = state.downloadBytes / 1_048_576.0
                Text(
                    String.format("%.1f MB %s 25.6 MB · %d%%", downloadedMb, if (DesktopStrings.language.value.startsWith("id")) "dari" else "of", (fraction * 100).roundToInt())
                        .replace(".", if (DesktopStrings.language.value.startsWith("id")) "," else "."),
                    color = Color(0xFFB8BDC7), fontSize = 12.sp,
                )
            }
            state.modelState != DesktopKaraokeModelState.Ready -> {
                Text(
                    karaokeString(
                        "d_karaoke_model_desc",
                        "Karaoke lowers the vocals on your device.",
                    ),
                    color = Color(0xFFB8BDC7), fontSize = 13.sp, lineHeight = 18.sp,
                )
                if (state.modelState == DesktopKaraokeModelState.Error) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        karaokeString(
                            "d_karaoke_download_failed",
                            "Model download failed.",
                        ),
                        color = Color(0xFFFF8A80), fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KaraokeGold)
                        .clickable {
                            if (!state.enabled) DesktopKaraoke.setEnabled(true)
                            DesktopKaraoke.downloadModel()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (state.modelState == DesktopKaraokeModelState.Error) {
                            karaokeString("d_karaoke_retry", "Try again")
                        } else {
                            karaokeString(
                                "d_karaoke_download_model",
                                "Download model · 25.6 MB",
                            )
                        },
                        color = Color(0xFF101216),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            !state.enabled -> {
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(KaraokeGold)
                        .clickable { DesktopKaraoke.setEnabled(true) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        karaokeString("d_karaoke", "Karaoke"),
                        color = Color(0xFF101216),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            else -> {
                KaraokeLevelRow(0, "d_karaoke_vocal", "Vocals", state.vocal)
                KaraokeLevelRow(1, "d_karaoke_drums", "Drums", state.drums)
                KaraokeLevelRow(2, "d_karaoke_bass", "Bass", state.bass)
                KaraokeLevelRow(3, "d_karaoke_other", "Other", state.other)
            }
        }
        if (state.enabled && state.modelState == DesktopKaraokeModelState.Ready) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(KaraokeDivider))
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    karaokeString(
                        "d_karaoke_auto_off",
                        "Turns off on the next song",
                    ),
                    color = Color(0xFF8A9099), fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    karaokeString("d_karaoke_reset", "Reset"),
                    color = Color(0xFFE8E8E8), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { DesktopKaraoke.resetLevels() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun KaraokeLevelRow(index: Int, key: String, fallback: String, value: Float) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            karaokeString(key, fallback),
            color = Color(0xFFE8E8E8), fontSize = 13.sp,
            modifier = Modifier.width(64.dp),
        )
        IslandVolumeSlider(
            level = value,
            onLevelChange = { DesktopKaraoke.setLevel(index, it) },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "${(value * 100).roundToInt()}%",
            color = Color(0xFFB8BDC7), fontSize = 12.sp,
            modifier = Modifier.width(40.dp),
        )
    }
}
