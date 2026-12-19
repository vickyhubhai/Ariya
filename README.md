<div align="center">

<img src="assets/ariya_logo.png" width="240" height="240" alt="Ariya Icon" style="border-radius: 28px; box-shadow: 0 8px 24px rgba(0,0,0,0.3);" />

  <h1>Ariya</h1>

   <p align="center">
    <a href="README.md">
      <img src="https://img.shields.io/badge/🇺🇸%20English-6366f1?style=for-the-badge&labelColor=1e1e2e" alt="English" />
    </a>
  </p>

  <p>
    <strong>A hybrid music client for Android focused on usability, clean aesthetics, and audiophile-grade sound.</strong><br>
    <em>Spotify UI + Discovery Algorithms + YouTube Music Library + Hi-Res Lossless (FLAC) + Smart Automix.</em>
  </p>

  <p>
    <a href="#-showcase">Showcase</a> •
    <a href="#-key-features">Features</a> •
    <a href="#-architecture--tech-stack">Architecture</a> •
    <a href="#-download--installation">Download</a> •
    <a href="#-contributing">Contributing</a> •
    <a href="#-support-the-project">Support</a>
  </p>

 <div>
      <img src="https://img.shields.io/github/v/release/vickyhubhai/Ariya?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="Latest Release" />
      <img src="https://img.shields.io/github/stars/vickyhubhai/Ariya?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="GitHub Stars" />
      <img src="https://img.shields.io/github/downloads/vickyhubhai/Ariya/total?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="Downloads" />
      <img src="https://img.shields.io/badge/License-GPLv3-6366f1?style=for-the-badge&logo=gnu&logoColor=white&labelColor=1e1e2e" alt="License: GPLv3" />
      <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=1e1e2e" alt="Android 8.0+" />
      <a href="https://www.instagram.com/_sleepy.vicky/"><img src="https://img.shields.io/badge/Instagram-@_sleepy.vicky-E4405F?style=for-the-badge&logo=instagram&logoColor=white&labelColor=1e1e2e" alt="Instagram" /></a>
    </div>
  
  </div>

---

## 🌟 About the Project

**Ariya** is an independent, open-source Android music player that unites the libraries and recommendation features of two leading streaming services alongside standalone local playback in Hi-Res quality.

The project evolved as a comprehensive rebuild of **ArchiveTune** (with foundations from **Metrolist** and **SimpMusic**), inspired by **PixelPlayer's** queue mechanics, **Meld's** Spotify integration pipeline, and **Stash's** FLAC architecture. On top of this base, Ariya implements a modular 20-module architecture, a dedicated low-level audio DSP engine, fluid gesture physics, and an expressive modern UI.

No subscriptions. No advertisements. Zero telemetry, crash reporters, or third-party trackers. All credentials live exclusively on your device, encrypted with AES-256-GCM via Google Tink, and the codebase is completely open under the GNU General Public License v3.0.

---

<div align="center">
  <a href="https://ariyamusic.us.ci/">
    <img src="assets/ariya_logo.png" alt="Ariya" width="200" />
  </a>
</div>

---

## 📸 Showcase
<div align="center">
  <table>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/fullplayer.png" alt="Full Player" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Main Player (FLAC & Glass)</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/lyrics_screen.png" alt="3-Tier Lyrics" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>3-Tier Synced Lyrics</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/queue.png" alt="Queue Management" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Queue</b></sub>
      </td>
    </tr>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/artist_screen.png" alt="Artist Header" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Immersive Artist Poster</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/artist_screen2.png" alt="Morphing Collapse" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Morphing Navigation Dock</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/main_screen.png" alt="Home Screen" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Home (Quick Picks & Modern UI)</b></sub>
      </td>
    </tr>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify.png" alt="Spotify Screen" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Spotify Feed & Recommendations</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify_radio.png" alt="Spotify Radio" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Spotify Radio & Mixes</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify_dailymix.png" alt="Spotify Daily" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Spotify Daily Mixes</b></sub>
      </td>
    </tr>
  </table>
</div>

---

## ✨ Key Features

### 🎛️ Audio Engine & Smart Automix 
- **Dual-Deck Continuous Crossfade:** True gapless and overlapping playback using two independent, synchronized audio deck controllers with atomic role swapping. Zero silence between tracks.
- **DJ Transition Intelligence:** Automated outro/intro cue detection, energy cliff analysis, BPM matching, and complementary bass-swap filters (0.45–0.55 window).
- **Audiophile Codec Pipeline:** Dedicated 24-bit packed PCM processing, Kopus-first Opus decoding with MediaCodec fallback, and native FLAC length resolution.
- **Smart Stall Recovery:** Automatic degradation to hard cut on buffer underruns, automated stream revival upon network reconnection, and strict source-scoped cache identities.
- **N+1 Prefetching:** Seamless background caching of upcoming tracks into the local download cache.

### 🔄 Dual Mode (Spotify + YouTube Music)
- **Spotify Catalog:** In-app browsing of Spotify albums, Daily Mixes, Discover Weekly, and playlists with cross-script deduplication and locale-aware metadata.
- **YouTube Music Catalog:** Full-catalog search across YouTube Music, charts, mood & genre categories, radio stations, and fast channel switching.
- **SponsorBlock Integration:** Configurable in-app segment skipping for sponsor messages, music hooks, fillers, and subscription reminders.

### 🎧 Lossless Playback & Local Audio
- **Lossless FLAC:** Stream and download true lossless FLAC tracks (via Qobuz / QBDLX backbone integration) using your own credentials or open community resolvers.
- **Seamless Fallback:** If a track is unavailable in lossless catalogs, playback instantly routes through YouTube Music's high-bitrate stream (Opus / AAC).
- **Local Audio Engine:** Built-in player for standalone files stored on your device (FLAC, MP3, AAC, OGG, WAV).
- **Audio Tuning:** Built-in 5-band equalizer, EBU R128 loudness normalization, tempo and pitch adjustment, and a sleep timer.

### 🎨 Modern Design & Fluid Motion
- **Draggable Navigation Island:** Compact floating navigation dock, featuring dynamic corner morphing, scroll-hide sync, and local haptic feedback.
- **Unified Player Sheet V2:** Re-engineered gesture physics with GPU-accelerated backdrop blur (`Haze`), isolated drag layers, and independent artwork scaling.
- **Canvas Video Backdrops:** Hardware-accelerated background video loops supporting up to 4K resolution with an isolated cache.
- **Spoiler Veil:** Interactive particle engine to obscure tokens and sensitive settings.
- **Dynamic Monet Theming:** Adaptive palette extraction powered by the currently playing track's artwork, tuned for strict WCAG contrast compliance.

### 🎤 Synchronized Lyrics & AI Translation
- **3-Tier Synchronized Display:** Simultaneous live display of original lyrics (Kanji / Hangul), pronunciation guide (Romaji), and translated lines.
- **Live Karaoke Scrolling:** Word-by-word and line-by-line sync pulled from 6+ providers (LRCLIB, Kugou, BetterLyrics, SimpMusic, Unison, YouLyPlus) with bounded memory allocation to prevent OOM.
- **On-the-Fly AI Translation:** Instant translation of lyrics into your preferred language right inside the player.
- **Lyrics Card Sharing:** Export and share formatted lyrics quote cards as clean images.

---

## 📥 Download & Installation

<div align="center">
  <table>
    <thead>
      <tr>
        <th align="center">Website</th>
        <th align="center">Instagram</th>
        <th align="center">Privacy Policy</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td align="center">
          <a href="https://ariyamusic.us.ci/">
            <img src="https://img.shields.io/badge/Website-ariyamusic.us.ci-6366f1?style=for-the-badge" height="40" alt="Website">
          </a>
        </td>
        <td align="center">
          <a href="https://www.instagram.com/_sleepy.vicky/">
            <img src="https://img.shields.io/badge/Instagram-@_sleepy.vicky-E4405F?style=for-the-badge&logo=instagram&logoColor=white" height="40" alt="Instagram">
          </a>
        </td>
        <td align="center">
          <a href="https://ariyamusic.us.ci/privacy">
            <img src="https://img.shields.io/badge/Privacy_Policy-ariyamusic.us.ci-3DDC84?style=for-the-badge" height="40" alt="Privacy Policy">
          </a>
        </td>
      </tr>
    </tbody>
  </table>
</div>

### Building from Source
```bash
git clone https://github.com/vickyhubhai/Ariya.git
cd Ariya
./gradlew assembleRelease
# Built APK will be located at: app/build/outputs/apk/release/
```
*Prerequisites:* Android Studio with AGP 9.x support, JDK 21, Android SDK 37 (compileSdk/targetSdk 37, minSdk 26).

---

## 🏛️ Architecture & Tech Stack

Ariya is organized as a modular Clean Architecture project following Unidirectional Data Flow (UDF):

- **UI & Presentation:** Jetpack Compose, expressive design tokens, GPU-accelerated Haze overlays, fluid gesture physics.
- **Audio Engine:** Media3 (ExoPlayer), `:core:audio-dsp` (Smart Automix, dual-deck continuous crossfader, DJ filter cascade).
- **Network & Ingestion:** `:core:innertube` (YouTube Music engine), Ktor/Retrofit, SOCKS5 proxy support with JVM Authenticator.
- **Storage & Security:** Room ORM, hardware-backed secure preferences (AES-256-GCM via Google Tink).

---

## ⚙️ Account Setup

Ariya is fully functional out of the box without signing in. Logging in is optional and only required to sync personal playlists, likes, and recommendations:

### 🎵 Connecting Spotify
1. Open **Settings** → **Account** → **Spotify** → Tap **Log In**.
2. Sign in with your standard Spotify credentials in the secure in-app browser window.
3. Your session cookie (`sp_dc`) will be automatically captured and encrypted on your device.

### 📺 Connecting YouTube Music
Two login methods are supported:
- **Method 1 (Google Account):** Open **Settings** → **Account** → **YouTube** → Sign in using the secure in-app authentication sheet.
- **Method 2 (Token / Cookie Input):** If you use two-factor authentication or prefer manual setup, navigate to **Settings** → **Account** → **Token Editor** and paste your session cookies directly.

---

## 📈 Star History

<p align="center">
  <a href="https://star-history.com/#vickyhubhai/Ariya&Date">
    <img src="https://api.star-history.com/svg?repos=vickyhubhai/Ariya&type=Date&theme=dark" alt="Star History Chart" width="100%" />
  </a>
</p>

---

## 💡 Contributing

Contributions make open-source projects thrive! Whether you are fixing bugs, proposing new features, or improving docs:

- Read our **[Contribution Guidelines](CONTRIBUTING.md)** before submitting code or PRs.

### 👥 Contributors

<div align="center">
  <a href="https://github.com/vickyhubhai/Ariya/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=vickyhubhai/Ariya" alt="Contributors" />
  </a>
</div>

---

## 🤝 Acknowledgments (Open-Source Credits)

Ariya is built on the shoulders of the open-source community:

- **[ArchiveTune](https://github.com/rukamori/ArchiveTune)** — for the solid playback foundations, rich settings base, and core architecture.
- **[Meld](https://github.com/FrancescoGrazioso/Meld)** — for the conceptual breakthrough and implementation of the Spotify hybrid integration.
- **[Stash](https://github.com/rawnaldclark/Stash)** — for inspiration in organizing lossless FLAC streaming and download pipelines.
- **[Metrolist](https://github.com/mostafaalagamy/Metrolist)** & **[SimpMusic](https://github.com/maxrave-dev/SimpMusic)** — for early lyrics parsing and interface inspirations.
- **[PixelPlayer](https://github.com/theovilardo/PixelPlayer)** — for swipe kinematics ideas and queue structure.
- **[QBDLX](https://github.com/ImAiiR/QobuzDownloaderX)** — for the lossless audio streaming infrastructure.
- **[LRCLIB](https://lrclib.net/)** & **[BetterLyrics](https://better-lyrics.boidu.dev/)** — for the open synchronized lyrics databases.

---

## ⚖️ License & Legal Disclaimer

### License
Ariya is free software licensed under the **GNU General Public License v3.0 (GPLv3)**.  
You may freely copy, modify, and redistribute the source code provided you preserve copyright notices and distribute derivative works under the same GPL-3.0 license.

### Disclaimer
Ariya is an independent third-party client. It is **not affiliated with, endorsed by, or sponsored by Google LLC, YouTube Music, or Spotify AB**. The application is provided for personal use only as a tool for managing your own library.

---

<div align="center">
  Crafted with ❤️ and attention to every frame. Enjoy the music! 🎵
</div>
