package com.music.bitchord.desktop

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import java.awt.GraphicsEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Morphs the main window into the Dynamic Island and back.
 *
 * The red caption button hides the window to the tray. With Mode Poni on, the window first
 * shrinks and slides to the island anchor (top-center of the screen) and only then hides;
 * clicking the island (or the tray) grows it back to the bounds it had before the shrink.
 * The bounds are saved before the shrink and restored exactly. A cancelled animation
 * always leaves the window fully restored at those bounds, never mid-flight. Maximized
 * and full-screen windows keep the plain hide path: their size is not theirs to animate.
 * The main window cannot shrink below its 900 by 600 dp minimum, so the shrink stops
 * there on the way to the pill; the restore is still exact.
 */
internal object DesktopWindowMorph {

    /** How long one way of the morph takes. */
    private const val DURATION_MILLIS = 300L

    /** The frame cadence of the animation loop. */
    private const val FRAME_MILLIS = 16L

    /** The island pill size: what the window shrinks toward. */
    private val islandSize = DpSize(340.dp, 120.dp)

    private var windowState: WindowState? = null
    private var scope: CoroutineScope? = null

    /** The bounds the window had before the shrink; null outside a morph. */
    private var savedSize: DpSize? = null
    private var savedPosition: WindowPosition? = null

    private var job: Job? = null

    /** True while a shrink is running, as opposed to a grow-back. */
    private var shrinking = false

    fun attach(state: WindowState, coroutineScope: CoroutineScope) {
        windowState = state
        scope = coroutineScope
    }

    /**
     * Starts the shrink toward the island, calling onHidden once the window has arrived
     * there. Returns false when there is nothing to animate (island off, maximized or
     * full-screen, no window attached) and the caller should hide at once. A shrink that
     * is already running is left to finish and hide on its own.
     */
    fun hide(onHidden: () -> Unit): Boolean {
        val state = windowState ?: return false
        val coroutineScope = scope ?: return false
        if (!DesktopIslandFeed.enabled.value) return false
        if (state.placement != WindowPlacement.Floating) return false
        if (job?.isActive == true && shrinking) return true
        // Capture the bounds to return to before cancelling: a running grow-back clears
        // them when it is cut short, and the current size is mid-flight then.
        val keepSize = savedSize ?: state.size
        val keepPosition = savedPosition ?: state.position
        job?.cancel()
        savedSize = keepSize
        savedPosition = keepPosition
        val fromSize = state.size
        val fromPosition = resolve(state.position, state.size)
        val targetPosition = islandTopCenter(islandSize)
        shrinking = true
        job = coroutineScope.launch {
            try {
                animate(state, fromSize, fromPosition, islandSize, targetPosition)
                state.size = islandSize
                state.position = WindowPosition.Absolute(x = targetPosition.x, y = targetPosition.y)
            } finally {
                shrinking = false
            }
            onHidden()
        }
        return true
    }

    /** Grows the window back from the island anchor to the bounds saved by hide. */
    fun show() {
        val state = windowState ?: return
        val coroutineScope = scope ?: return
        val targetSize = savedSize ?: return
        val targetPosition = savedPosition ?: return
        if (job?.isActive == true && !shrinking) return
        job?.cancel()
        val fromSize = state.size
        val fromPosition = resolve(state.position, state.size)
        val toPosition = resolve(targetPosition, targetSize)
        job = coroutineScope.launch {
            try {
                animate(state, fromSize, fromPosition, targetSize, toPosition)
            } finally {
                // A cancelled grow-back still leaves the window fully restored.
                state.size = targetSize
                state.position = targetPosition
                savedSize = null
                savedPosition = null
            }
        }
    }

    /**
     * Interpolates size and position from the from values to the to values over
     * DURATION_MILLIS with an ease-in-out curve, one frame at a time.
     */
    private suspend fun animate(
        state: WindowState,
        fromSize: DpSize,
        fromPosition: DpOffset,
        toSize: DpSize,
        toPosition: DpOffset,
    ) {
        val startNanos = System.nanoTime()
        while (true) {
            val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000f
            val progress = (elapsedMillis / DURATION_MILLIS).coerceIn(0f, 1f)
            val eased = easeInOut(progress)
            state.size = DpSize(
                width = lerp(fromSize.width, toSize.width, eased),
                height = lerp(fromSize.height, toSize.height, eased),
            )
            state.position = WindowPosition.Absolute(
                x = lerp(fromPosition.x, toPosition.x, eased),
                y = lerp(fromPosition.y, toPosition.y, eased),
            )
            if (progress >= 1f) break
            delay(FRAME_MILLIS)
        }
    }

    /** Ease-in-out (smoothstep): slow at both ends, fastest in the middle. */
    private fun easeInOut(progress: Float): Float = progress * progress * (3f - 2f * progress)

    private fun lerp(from: Dp, to: Dp, progress: Float): Dp = from + (to - from) * progress

    /** The island anchor: top-center of the primary screen, for a window of size. */
    private fun islandTopCenter(size: DpSize): DpOffset {
        val screen = primaryScreen()
        return DpOffset(
            x = screen.left + (screen.width - size.width) / 2f,
            y = screen.top,
        )
    }

    /** Resolves a WindowPosition to absolute dp coordinates on the primary screen. */
    private fun resolve(position: WindowPosition, size: DpSize): DpOffset {
        return when (position) {
            is WindowPosition.Absolute -> DpOffset(position.x, position.y)
            is WindowPosition.Aligned -> {
                val screen = primaryScreen()
                val offset = position.alignment.align(
                    IntSize(size.width.value.roundToInt(), size.height.value.roundToInt()),
                    IntSize(screen.width.value.roundToInt(), screen.height.value.roundToInt()),
                    LayoutDirection.Ltr,
                )
                DpOffset(screen.left + offset.x.dp, screen.top + offset.y.dp)
            }
        is WindowPosition.PlatformDefault -> islandTopCenter(size)
        }
    }

    /** The primary screen bounds in dp. */
    private fun primaryScreen(): ScreenRect {
        val configuration = GraphicsEnvironment.getLocalGraphicsEnvironment()
            .defaultScreenDevice.defaultConfiguration
        val bounds = configuration.bounds
        val scale = configuration.defaultTransform.scaleX.toFloat().coerceAtLeast(1f)
        return ScreenRect(
            left = (bounds.x / scale).dp,
            top = (bounds.y / scale).dp,
            width = (bounds.width / scale).dp,
            height = (bounds.height / scale).dp,
        )
    }

    private data class ScreenRect(val left: Dp, val top: Dp, val width: Dp, val height: Dp)
}
