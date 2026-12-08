package com.music.bitchord.desktop

import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Application-level feed for the Dynamic Island.
 *
 * The island Window lives outside the main window composition, so its inputs
 * cannot be collected there: the main window stops recomposing once it is
 * hidden, which used to freeze the island lyric, title, artist and artwork.
 * BitChordDesktopApp publishes the player state into this feed (its
 * collectors keep running while the main window is hidden), and the island
 * reads it from the application level in Main.kt.
 */
internal object DesktopIslandFeed {
  private val _playback = MutableStateFlow(DesktopPlaybackState())
  val playback: StateFlow<DesktopPlaybackState> = _playback.asStateFlow()

  private val _lyricLines = MutableStateFlow<List<LyricLine>?>(null)
  val lyricLines: StateFlow<List<LyricLine>?> = _lyricLines.asStateFlow()

  private val _enabled = MutableStateFlow(false)
  val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

  var onTogglePlayPause: () -> Unit = {}
  var onNext: () -> Unit = {}
  var onPrevious: () -> Unit = {}

  fun publishPlayback(state: DesktopPlaybackState) {
    _playback.value = state
  }

  fun publishLyricLines(lines: List<LyricLine>?) {
    _lyricLines.value = lines
  }

  fun publishEnabled(enabled: Boolean) {
    _enabled.value = enabled
  }
}
