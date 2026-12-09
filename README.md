# BitChord-Dynamic-Island

**Bahasa Indonesia** | [English version below](#english)

Fork BitChord (Kotlin/JVM, berbasis v1.8) khusus Windows dengan **Mode Poni (Dynamic Island)**: pil lirik melayang di atas-tengah layar, mirip Dynamic Island. Fokus fork ini: memperbaiki bug versi 1.8 dan menambahkan fitur poni.

**Performa:** Pemakaian RAM terukur **±515 MB** (Task Manager, Windows) saat aplikasi berjalan — di mesin yang sama, Google Chrome terukur ±1,3 GB dan WhatsApp ±815 MB.

![Pemakaian RAM BitChord-Dynamic-Island di Task Manager](docs/screenshots/ram-task-manager.png)


## Mode Poni (Dynamic Island)

- Pil kecil selalu paling atas di atas-tengah layar, menampilkan baris lirik yang sedang dimainkan sebagai ticker menyamping yang mulus.
- Arahkan kursor ke pil: pil melebar menampilkan sampul, judul, artis, tombol lagu sebelumnya / putar-jeda / berikutnya, dan garis progres.
- Klik pil di bagian mana saja: jendela utama terbuka.
- Menutup jendela utama (tombol merah) membuat jendela **menyusut dengan animasi ke arah poni**; mengklik poni membuat jendela **melebar kembali**. Poni hanya tampil saat jendela utama tersembunyi, dan tetap aktif (lirik berjalan terus) selama aplikasi hidup di tray.
- Poni tidak muncul sebagai jendela terpisah di Alt-Tab.

![Mode Poni melebar](docs/screenshots/poni-animasi.gif)
![Morph jendela utama menjadi poni](docs/screenshots/poni-morph.gif)

### Cara mengaktifkan Mode Poni

1. Buka **Pengaturan**.
2. Gulir ke seksi **Lainnya** (MISCELLANEOUS), tepat di bawah saklar **Ikon baki**.
3. Nyalakan saklar **Mode Poni (Dynamic Island)**.
4. Putar lagu, lalu sembunyikan jendela utama dengan tombol merah: poni muncul di atas-tengah layar.

Sejak versi 1.9.1, Mode Poni **menyala secara bawaan** pada pemasangan baru. Matikan dari saklar yang sama bila tidak ingin dipakai.

## Perbaikan bug (dari v1.8)

1. Pemeriksa pembaruan kini menunjuk ke rilis fork ini, bukan lagi halaman rilis yang hanya berisi unduhan Android.
2. Lirik tidak lagi macet saat jendela aplikasi tidak fokus.
3. "Not Responding" saat pertama kali memutar lagu diperbaiki: pemeriksaan mesin analisis dipindah dari utas UI dan dipanaskan di latar saat aplikasi mulai.

## Perubahan lain

- Modul Android dibuang; repo ini khusus desktop (Windows). Untuk unduhan Android, gunakan rilis upstream.
- Rilis Windows saja: `.msi`, `setup.exe`, dan `.zip` portabel.
- Tidak ada versi iOS di fork ini.

## Riwayat versi

- **1.9.1** — Lirik tetap berjalan saat jendela tidak fokus; ticker lirik poni mulus; material jendela (Mica/Acrylic) dan saklar tampilan berfungsi lagi; poni tidak muncul di Alt-Tab; poni tetap aktif saat jendela utama tersembunyi; animasi jendela menyusut ke poni dan melebar kembali; Mode Poni menyala secara bawaan.
- **1.9.0** — Rilis pertama: Mode Poni, tiga perbaikan bug di atas, repo khusus Windows.

## Unduh

Ambil installer dari halaman **Releases** repo ini (file `setup.exe`).

Lisensi GPL-3.0, sama seperti proyek asalnya: [kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord).

---

<a id="english"></a>

## English

BitChord-Dynamic-Island is a Windows-only fork of BitChord (Kotlin/JVM, based on v1.8) featuring **Dynamic Island Mode ("Mode Poni")**: a floating lyric pill at the top-center of the screen. This fork focuses on fixing v1.8 bugs and adding the island.

**Performance:** Measured RAM usage is **≈515 MB** (Windows Task Manager) while running — on the same machine, Google Chrome measured ≈1.3 GB and WhatsApp ≈815 MB.


![BitChord-Dynamic-Island RAM usage in Task Manager](docs/screenshots/ram-task-manager.png)

### Dynamic Island Mode

- A small always-on-top pill at the top-center of the screen showing the current lyric line as a smooth sideways ticker.
- Hover the pill to expand it: artwork, title, artist, previous / play-pause / next controls, and a progress bar.
- Click anywhere on the pill to open the main window.
- Closing the main window (red button) **animates it shrinking toward the island**; clicking the island **expands the window back**. The island is only visible while the main window is hidden, and it stays live (lyrics keep scrolling) while the app runs in the tray.
- The island does not appear as a separate window in Alt-Tab.

![Dynamic Island expanded](docs/screenshots/poni-animasi.gif)
![Main window morphing into the island](docs/screenshots/poni-morph.gif)

### How to enable Dynamic Island Mode

1. Open **Settings**.
2. Scroll to the **MISCELLANEOUS** section, right below the **Tray icon** toggle.
3. Turn on **Mode Poni (Dynamic Island)**.
4. Play a song, then hide the main window with the red button: the pill appears at the top-center of the screen.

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

- **1.9.1** — Lyrics keep moving while the window is unfocused; smooth island lyric ticker; window material (Mica/Acrylic) and the appearance toggles work again; island hidden from Alt-Tab; island stays live while the main window is hidden; window-to-island morph animation; Dynamic Island Mode on by default.
- **1.9.0** — First release: Dynamic Island Mode, the three bug fixes above, Windows-only repo.

### Download

Get the installer from this repo's **Releases** page (the `setup.exe` file).

GPL-3.0, same as the original project: [kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord).

<div align="center">

<br/>
<br/>

<img src="Logo.png" alt="BitChord app icon" width="200" />

# BitChord

### Aesthetic YouTube Music Client

<br/>

[![Latest release](https://img.shields.io/github/v/release/kushagrasinghx/BitChord?style=for-the-badge&labelColor=0d1117)](https://github.com/kushagrasinghx/BitChord/releases)
[![License](https://img.shields.io/github/license/kushagrasinghx/BitChord?style=for-the-badge&labelColor=0d1117)](https://github.com/kushagrasinghx/BitChord/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/kushagrasinghx/BitChord/total?style=for-the-badge&labelColor=0d1117)](https://github.com/kushagrasinghx/BitChord/releases)
[![Listening now](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fapi.bitchord.kushagrasingh.in%2Fapi%2Fstats%2Flive&query=%24.online&label=listening%20now&color=fb4f67&labelColor=0d1117&style=for-the-badge&cacheSeconds=300)](https://api.bitchord.kushagrasingh.in/api/stats/live)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Contributing**](#contributing) · [**Support**](#support) · [**Disclaimer**](#disclaimer)

<br/>

<a href="https://fmhy.net/mobile#youtube-music" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/available/fmhy/cozy.svg" alt="Featured on FMHY" height="55"/></a>
<a href="https://trendshift.io/repositories/177639?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-177639" target="_blank" rel="noopener noreferrer"><img src="https://trendshift.io/api/badge/trendshift/repositories/177639/daily?language=Kotlin" alt="kushagrasinghx%2FBitChord | Trendshift" width="250" height="55"/></a>
<a href="https://trendshift.io/repositories/177639?utm_source=trendshift-badge&utm_medium=badge&utm_campaign=badge-trendshift-177639" target="_blank" rel="noopener noreferrer"><img src="https://trendshift.io/api/badge/trendshift/repositories/177639/weekly?language=Kotlin" alt="kushagrasinghx%2FBitChord | Trendshift" width="250" height="55"/></a>

</div>

> [!IMPORTANT]
> BitChord is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

<div align="center">

<img src="Banner.png" alt="BitChord banner" width="100%" />

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback
- **Search, browse and play** anything available on YouTube Music.
- **Hi-Res lossless audio** — FLAC/ALAC from a configured module source, with YouTube Music as fallback.
- **Gapless playback with true crossfade**, adjustable 0–12s.
- **Automix [Beta]** — DJ-style transitions with beat-matching and tempo-stretching.
- **Offline downloads** — save tracks with embedded metadata.
- **Local music library** integration.
- **Background playback** via a proper foreground media session.
- **Apple-like lyrics animation** — credit to [binimum](https://github.com/binimum/am-lyrics).

#### Connectivity & Accounts
- **Sign in with your Google account** for personalized content.
- **Spotify integration** — connect your account to play your playlists and Liked Songs.
- **Discord Rich Presence** — in-app login, live track/artist/album and progress.
- **Scrobbling** to Last.fm and ListenBrainz.
- **Pluggable sources** — add, edit, test and health-check module sources.

    </td>
    <td width="50%" valign="top">

#### Experience
- **Animated album canvas** — motion artwork on the now-playing screen.
- **Word-synced lyrics** — word/syllable-level highlighting from multiple sources.
- **Lyrics providers** — credit to [lrc.red](https://lrc.red), [BiniLyrics](https://github.com/binimum), [BetterLyrics](https://github.com/better-lyrics/better-lyrics), [PaxSenix](https://lyrics.paxsenix.org), [LyricsPlus](https://github.com/ibratabian17/YouLyPlus), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Unison](https://unison.boidu.dev), [Megalobiz](https://www.megalobiz.com), [KuGou](https://www.kugou.com), [LRCLIB](https://lrclib.net), [Musixmatch](https://www.musixmatch.com) and [Genius](https://genius.com).
- **Dynamic, artwork-driven theming** — Material palette extracted from album art.
- **Frosted-glass UI** — Telegram-style translucent bars via Haze, Material 3 theming.

#### Controls & Tweaks
- **Per-network audio quality** — separate quality ceilings for Wi-Fi and mobile data.
- **Playback speed control** (0.5×–2.0×) and **skip silence**.
- **Sleep timer** — fixed presets or "stop after this track".
- **System equalizer** integration.
- **Stats for nerds** — codec, bit depth, sample rate, and more on the now-playing screen.

    </td>
  </tr>
</table>

</div>

---

<div align="center">

<h1><a id="download"></a>Download</h1>

<a href="https://github.com/RayAngga/BitChord-Dynamic-Island/releases" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/supported/windows/cozy.svg" alt="Download for Windows" height="55"/></a>

For the Windows and Linux desktop app, see [DESKTOP.md](DESKTOP.md).

</div>

---

<div align="center">

<h1><a id="contributing"></a>Contributing</h1>

We welcome contributions to BitChord! Please review our [Contributing Guide](CONTRIBUTING.md) and [Code of Conduct](CODE_OF_CONDUCT.md) before submitting a Pull Request.

[**Contributing Guide**](CONTRIBUTING.md) · [**Code of Conduct**](CODE_OF_CONDUCT.md) · [**Maintainers**](MAINTAINERS.md) · [**Additional Docs**](ADDITIONAL.md)

### Thanks to all contributors ❤

<a href="https://github.com/kushagrasinghx/BitChord/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=kushagrasinghx/BitChord" />
</a>

</div>

---

<div align="center">

<h1><a id="support"></a>Support</h1>

BitChord is free and always will be — if it's earned a spot in your rotation, you can chip in here:

<a href="https://ko-fi.com/kushagrasinghx" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/donate/kofi-singular-alt/cozy.svg" alt="Support me on Ko-fi" height="55"/></a>
<a href="https://paypal.me/kuxhagrasingh" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/donate/paypal-plural/cozy.svg" alt="Support us on PayPal" height="55"/></a>

<br/>
<img src="upi_support.jpg" alt="UPI Support" width="250" />

</div>

---

<div align="center">

<h1><a id="disclaimer"></a>Disclaimer & Legal Notice</h1>

BitChord is an independent, community-driven third-party audio player and client. It is **not** associated with Google LLC, YouTube Music, Deezer, Telegram, or any of their parent companies.

* **No Media Hosting:** BitChord does not host, upload, or store copyrighted music files. It operates strictly as an interface to scan local device storage or stream media directly from public, public-facing, or user-authenticated APIs.
* **Fair Use & API Usage:** This software is created solely for personal research, educational, and fair-use purposes. The user is entirely responsible for ensuring their usage aligns with their local copyright laws and YouTube Terms of Service.
* **No Ad-Blocking Guarantee:** While BitChord focuses on providing a clean listening environment, it does not guarantee permanent bypasses or modifications to commercial third-party platform conditions.
* **Copyleft:** BitChord is free software under the GPLv3. The license does not let anyone forbid others from selling or redistributing copies, but any distribution must come with the Corresponding Source under the same license.

</div>

---

<div align="center">

<h1><a id="license"></a>License</h1>

This project is licensed under the **GNU General Public License v3.0 (GPLv3)**. See the [LICENSE](LICENSE) file for details.

</div>
