package com.music.bitchord.desktop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.delay

/**
 * Mode Poni (Dynamic Island): pil lirik melayang di atas layar.
 * Jendela terpisah tanpa dekorasi, selalu di atas, di tengah atas layar utama.
 * Standby: pil kecil berisi not musik dan baris lirik berjalan (marquee).
 * Hover: pil membesar dan menampilkan artwork, judul, artis, kontrol, dan progres.
 * Klik latar pil menampilkan jendela utama BitChord.
 */
@Composable
fun DesktopIsland(
    playback: DesktopPlaybackState,
    lyricLines: List<LyricLine>?,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    val song = playback.song
    val currentLyric = remember(lyricLines, playback.positionMs) {
        lyricLines?.let { lines ->
            val index = lines.indexOfLast { it.timeMs <= playback.positionMs }
            lines.getOrNull(index)?.text
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val pillWidth by animateDpAsState(
        targetValue = if (isHovered) 318.dp else 168.dp,
        animationSpec = tween(250),
        label = "islandWidth",
    )
    val pillHeight by animateDpAsState(
        targetValue = if (isHovered) 76.dp else 28.dp,
        animationSpec = tween(250),
        label = "islandHeight",
    )
    var lyricOffsetPx by remember { mutableStateOf(0) }
    var lyricWidthPx by remember { mutableStateOf(0) }
    var marqueeWidthPx by remember { mutableStateOf(0) }
    // Marquee berbasis loop delay(50): offset maju selangkah tiap 50 md; berhenti saat dijeda.
    LaunchedEffect(currentLyric) {
        lyricOffsetPx = 0
        while (true) {
            delay(50)
            if (playback.isPlaying && currentLyric != null && lyricWidthPx > marqueeWidthPx) {
                lyricOffsetPx -= 3
                if (lyricOffsetPx < -lyricWidthPx) lyricOffsetPx = marqueeWidthPx
            }
        }
    }
    val progress = if (playback.durationMs > 0) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Window(
        onCloseRequest = {},
        title = "BitChord - Mode Poni",
        state = rememberWindowState(
            position = WindowPosition(Alignment.TopCenter),
            size = DpSize(340.dp, 96.dp),
        ),
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .width(pillWidth)
                    .height(pillHeight)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable(interactionSource = interactionSource, indication = null) {
                        DesktopWindowVisibility.show()
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isHovered) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            DesktopArtwork(
                                song?.thumbnailUrl,
                                Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(
                                    text = song?.title ?: "",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song?.artist ?: "",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = onPrevious, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "Sebelumnya",
                                    tint = Color.White,
                                )
                            }
                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Jeda" else "Putar",
                                    tint = Color.White,
                                )
                            }
                            IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Berikutnya",
                                    tint = Color.White,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(Color.White.copy(alpha = 0.25f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(2.dp)
                                    .background(Color.White),
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        if (currentLyric != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .onSizeChanged { marqueeWidthPx = it.width },
                            ) {
                                Text(
                                    text = currentLyric,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    modifier = Modifier
                                        .offset { IntOffset(lyricOffsetPx, 0) }
                                        .onTextLayout { lyricWidthPx = it.size.width },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
