# BitChord-Dynamic-Island

[![License](https://img.shields.io/github/license/RayAngga/BitChord-Dynamic-Island?style=for-the-badge)](LICENSE) [![Stars](https://img.shields.io/github/stars/RayAngga/BitChord-Dynamic-Island?style=for-the-badge)](https://github.com/RayAngga/BitChord-Dynamic-Island/stargazers) ![Platform](https://img.shields.io/badge/platform-Windows-blue?style=for-the-badge)

[Bahasa Indonesia](README.md) | **English**

BitChord-Dynamic-Island is a Windows-only fork of BitChord (Kotlin/JVM, based on v1.8) featuring **Dynamic Island Mode ("Mode Poni")**: a floating lyric pill at the top-center of the screen. An **ad-free YouTube Music** and **ad-free YouTube** player for Windows with synced lyrics. This fork focuses on fixing v1.8 bugs and adding the island.

**Performance:** Measured RAM usage is **≈515 MB** (Windows Task Manager) while running — on the same machine, Google Chrome measured ≈1.3 GB and WhatsApp ≈815 MB.


![BitChord-Dynamic-Island RAM usage in Task Manager](docs/screenshots/ram-task-manager.png)

| | |
|---|---|
| **Platform** | Windows (x64) |
| **Based on** | BitChord v1.8 — Kotlin/JVM + Compose Desktop |
| **Headline feature** | Dynamic Island Mode (Mode Poni) |
| **Measured RAM** | ≈515 MB (Task Manager) |
| **Downloads** | setup.exe · .msi · portable .zip |
| **License** | GPL-3.0 |

**Contents:** [Dynamic Island Mode](#dynamic-island-mode) · [How to enable](#how-to-enable-dynamic-island-mode) · [Bug fixes](#bug-fixes-from-v18) · [Changelog](#changelog) · [Download](#download)

### Dynamic Island Mode

![Dynamic Island expanded](docs/screenshots/poni-animasi.gif)

- A small always-on-top pill at the top-center of the screen showing the current lyric line (1–2 full wrapped lines; lines change with a smooth slide-up, no sideways ticker).
- Hover the pill to expand it: artwork, title, artist, previous / play-pause / next controls, and a progress bar.
- Click anywhere on the pill to open the main window.
- Closing the main window (red button) **snapshots the window; the snapshot shrinks at screen center, then flies up to the island position**; clicking the island **expands the window back**. The island is only visible while the main window is hidden, and it stays live (lyrics keep scrolling) while the app runs in the tray.
- The island does not appear as a separate window in Alt-Tab.
- Full automatic in-app updates (download + silent install, then the app reopens), and a **Diagnostics** section in Settings to copy the island log when something is wrong.
- **Karaoke** — lower the vocals or adjust Drums/Bass/Other levels in real time from the lyrics panel and the island; the 25.6 MB SCNet model downloads once on first use (not bundled in the installer) and is verified by SHA-256

### How to enable Dynamic Island Mode

![Main window morphing into the island](docs/screenshots/poni-morph.gif)

1. Open **Settings**.
2. Scroll to the **MISCELLANEOUS** section, right below the **Tray icon** toggle.
3. Turn on **Mode Poni (Dynamic Island)**.
4. Play a song, then hide the main window with the red button: the pill appears at the top-center of the screen.

> [!TIP]
Since version 1.9.1, Dynamic Island Mode is **enabled by default** on fresh installs. Turn it off from the same toggle if you don't want it.

### Bug fixes (from v1.8)

1. The update checker now points to this fork's releases instead of a release page with Android-only downloads.
2. Lyrics no longer freeze when the app window loses focus.
3. Fixed "Not Responding" on first play: the analysis-engine check was moved off the UI thread and is warmed up in the background at startup.

### Other changes

- The Android module was removed; this repo is desktop-only (Windows). For Android downloads, use the upstream releases.
- Windows releases only: `.msi`, `setup.exe`, and portable `.zip`.
- No iOS version in this fork.

### Changelog

- **1.9.7** — Karaoke: mask gain smoothing is now asymmetric (instant attack when vocals appear, release stays smooth) so vocals no longer leak through the symmetric smoothing from 1.9.6, a single missing mask frame no longer cancels the effect for several hops, and `karaoke.log` now records the slider levels reaching the DSP, mean gain, and vocal share every 5 seconds.
- **1.9.6** — Karaoke: mask gain is now interpolated (time+frequency) and smoothed per bin, StemCut FFT/hop scale with the output sample rate (44.1–384 kHz) so the window duration matches the model, playhead latency compensation is actually applied, inference buffers are reused + Windows working set is trimmed after the session closes (heap+RSS log), and the main window is force-repainted after frame/backdrop install so it no longer shows broken on first launch.
- **1.9.5** — Karaoke: diagnostic `karaoke.log` in the logs folder (cores/ORT threads, benchmark, sink/decoder sample rates, per-window decode+inference time vs the 7.3s step, buffer depth, fail-open events, JVM heap) + Copy karaoke log button in Settings > Diagnostics; adaptive mask lookahead grows when a window total nears/exceeds the step so the buffer runs deeper without stutter.
- **1.9.4** — Karaoke: 4-stem SCNet separation (Vocals/Drums/Bass/Other) in the lyrics panel and the island, one-time model download verified by SHA-256, turns itself off on the next track
- **1.9.3** — Island click area fixed: the island window is now only as big as the pill/card/dropdown, so clicks beside the standby pill pass through to the app behind it; the main-window open animation now uses the main-window snapshot taken when it was hidden — starting small at the island position at the top of the screen, then flying down to the centre while growing at the main window aspect ratio to full size; an island position guard keeps the pill inside the chosen monitor, plus a **Diagnostics** section in Settings (machine info + island log in %APPDATA%\BitChord\logs, copyable from inside the app) for the Windows 10 no-island report; and full automatic in-app updates — Download fetches setup.exe in the background with progress, verifies SHA-256/size, installs silently, and reopens the app as the new version (manual browser download remains as a fallback). A dedicated Windows 10 build (`*-windows10-x64-setup.exe`, software/CPU rendering) is now available - use it if the island does not appear on Windows 10.
- **1.9.2** — Two-stage snapshot morph (the window photo shrinks in place, then flies to the island, and back); island volume and lyrics now run at the application level, lyrics now switch immediately with the track; wider island with a volume slider, audio output picker, lyrics toggle, and queue; monitor picker for the island in Settings.

- **1.9.1** — Lyrics keep moving while the window is unfocused; island lyrics shown as 1–2 full lines; window material (Mica/Acrylic) and the appearance toggles work again; island hidden from Alt-Tab; island stays live while the main window is hidden; window-to-island morph animation; Dynamic Island Mode on by default.
- **1.9.0** — First release: Dynamic Island Mode, the three bug fixes above, Windows-only repo.

### Download

Get the installer from this repo's **Releases** page (the `setup.exe` file).

| File | Notes |
|---|---|
| `*-setup.exe` | Installer — **recommended**, just run it |
| `*-windows10-x64-setup.exe` | Windows 10 installer (software/CPU rendering) - use this if the island does not appear on Windows 10 |
| `*.msi` | MSI installer package |
| `*-portable.zip` | Portable, extract and run, no install |

GPL-3.0, same as the original project: [kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord).

## Support Development

This fork is free and always will be. If it helps you, support its development via Tako:

[![Support via Tako](https://img.shields.io/badge/Support_via-Tako-orange?style=for-the-badge)](https://tako.id/ilhmmmmn)

## Original Upstream README

The original project's full features and documentation live in its original README (kept as-is for reference & attribution):

[![View Original Upstream README](https://img.shields.io/badge/View_Original_README-Upstream-blue?style=for-the-badge)](README.upstream.md)

