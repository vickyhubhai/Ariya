# Yuma Web → Ariya Migration Audit Report

## Project Overview

**Source Project:** `C:\Users\dell\OneDrive\Desktop\AI PROMPT\yuma-web`
**Target Identity:** Ariya
**Android Package:** `com.ariya.music`
**Play Store URL:** https://play.google.com/store/apps/details?id=com.ariya.music
**Website:** https://ariyamusic.us.ci/
**Privacy Policy:** https://ariyamusic.us.ci/privacy
**GitHub Repo:** https://github.com/vickyhubhai/Ariya
**Brand:** Astrix | Credits: TerrorBhai & Astrix Team

## 1. Complete Folder Structure

```
yuma-web/
├── .github/
│   └── workflows/
│       └── deploy.yml              # GitHub Pages deploy
├── .gitignore
├── index.html                      # Entry HTML (Yuma branding, SEO meta)
├── LICENSE                         # GPL-3.0
├── package.json                    # Vite + React 19 + Tailwind v4 + Express + dotenv
├── package-lock.json
├── public/
│   ├── assets/
│   │   ├── mascot/
│   │   │   ├── chibi-idea.png
│   │   │   ├── chibi-wave.png
│   │   │   └── hero-portrait.png
│   │   ├── screenshots/
│   │   │   ├── screen-1.png  → screen-6.png
│   │   │   └── tracks/
│   │   │       ├── demons_shot_canvas.mp4
│   │   │       ├── demons_shot_cover.jpg
│   │   │       ├── demons_shot.m4a
│   │   │       ├── demons_shot.ttml
│   │   │       ├── eloy2_cover.png
│   │   │       ├── eloy2.opus
│   │   │       ├── luz_roja_cover.png
│   │   │       ├── luz_roja.mp3
│   │   │       ├── luz_roja.ttml
│   │   │       ├── oyasa_cover.png
│   │   │       └── oyasa.opus
│   │   └── google764656c7b1c9083b.html  # Google site verification
├── README.md
├── src/
│   ├── App.tsx                     # Root app (audio deck, all sections)
│   ├── index.css                   # Global styles + Tailwind theme
│   ├── main.tsx                    # React entry point
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── audio/
│   │   ├── dspChain.ts             # 3-band EQ, crossfeed, limiter, analyser
│   │   ├── localAudioSource.ts     # Browser AudioBuffer playback (Dual-Deck)
│   │   ├── parseLocalAudioFile.ts  # ID3/FLAC/OGG/MP4 tag + cover extraction
│   │   ├── parseTtmlLyrics.ts      # TTML lyrics parser (word/line sync)
│   │   ├── tracksCatalog.ts        # 4 demo tracks + dynamic asset discovery
│   │   ├── uiClickSynth.ts         # Tactile UI click synthesizer
│   │   ├── warmSynthEngine.ts      # Warm ambient synth fallback
│   │   ├── useAudioDeck.ts         # Main audio hook (579 lines)
│   │   └── yumaLyricsMath.ts       # Lyrics timing/motion/visual tokens
│   ├── components/
│   │   ├── AmbientBackdrop.tsx     # Canvas aurora/snow/dot-grid backdrop
│   │   ├── FloatingMiniPlayer.tsx  # Bottom mini player (mobile + desktop)
│   │   ├── MobilePlayerSheet.tsx   # Full-screen mobile player (player/lyrics/queue)
│   │   └── ui/
│   │       ├── BetterLyricsPanel.tsx      # Kinetic synced lyrics renderer
│   │       ├── betterLyricsData.ts        # Lyrics hook + inline split
│   │       ├── DotButton.tsx              # Themed button component
│   │       ├── DotMatrixCanvas.tsx        # LED FFT visualizer
│   │       ├── DotSlider.tsx              # Range slider
│   │       ├── DotSwitch.tsx              # Segmented toggle switch
│   │       ├── GooSwitch.tsx              # SVG metaball goo switch
│   │       ├── MagneticButton.tsx         # Magnetic pull button
│   │       ├── PlayerBackgroundLayer.tsx  # Multi-layer backdrop (gradient/live/blur/immersive)
│   │       ├── PlayerLiveBackdropCanvas.tsx # 4-tone ambient canvas
│   │       ├── PlayerStyleMenu.tsx        # ⋮ customization menu (7 toggles)
│   │       ├── PlayerTransportBar.tsx     # Shuffle | Prev | Play | Next | Repeat
│   │       ├── ScrollReveal.tsx           # IntersectionObserver reveal
│   │       ├── SectionHeader.tsx          # Section heading helper
│   │       ├── StardustSeekbar.tsx        # Cover-accented seekbar with stardust
│   │       ├── TrackArtwork.tsx           # Artwork + cover glow + canvas video
│   │       ├── TrackCanvasVideo.tsx       # Looped muted canvas video
│   │       └── YumaLogoMark.tsx           # Yuma logo SVG
│   ├── locales/
│   │   ├── en.json                  # All UI strings (145 keys)
│   │   └── i18n.ts                  # Translation helper
│   ├── sections/
│   │   ├── AppShowcaseSection.tsx   # 6-screen screenshot gallery + lightbox
│   │   ├── DesktopPlayerSection.tsx # Desktop player (drag-drop, EQ, lyrics, queue)
│   │   ├── FaqSection.tsx           # 6-item FAQ accordion
│   │   ├── HeroDeckSection.tsx      # Hero section (download, source, canvas presets)
│   │   ├── ReleaseFooterSection.tsx # Footer (GitHub stats, download, source, links)
│   │   └── TopBar.tsx               # Sticky header (logo, nav, download CTA)
│   ├── splash/
│   │   ├── ConstellationIntro.tsx   # Canvas constellation splash animation
│   │   ├── splashConfig.ts          # Splash timing/shape config
│   │   ├── splashPhysics.ts         # Splash particle physics engine
│   │   ├── splashRenderer.ts        # Splash canvas renderer
│   │   └── splashShapes.ts          # SVG shape slot generation (wave/lightning)
│   ├── styles/
│   │   └── tokens.css               # YDS 2.2 design tokens (colors, radii, motion)
│   └── utils/
│       ├── extractAmbientTones.ts   # 4-tone ambient palette extraction
│       ├── extractDominantColor.ts  # Dominant accent color extraction
│       └── useGithubStats.ts        # GitHub API stats fetcher (stars/downloads/tag)
```

## 2. Framework and Dependencies

| Dependency | Version | Purpose |
|---|---|---|
| react | ^19.0.1 | UI framework |
| react-dom | ^19.0.1 | React DOM |
| vite | ^8.3.0 | Build tool / dev server |
| @vitejs/plugin-react | ^6.1.1 | React Vite plugin |
| @tailwindcss/vite | ^4.3.3 | Tailwind CSS v4 Vite plugin |
| tailwindcss | ^4.3.3 | CSS framework |
| lucide-react | ^0.546.0 | Icon library |
| motion | ^12.23.24 | Animation library (installed, check usage) |
| @google/genai | ^2.4.0 | Google GenAI SDK |
| express | ^4.21.2 | Web server (check usage) |
| dotenv | ^17.2.3 | Environment variables |

**Dev Deps:** TypeScript, tsx, esbuild, autoprefixer, @types/*

**Build Scripts:** `dev` (vite on port 3000), `build` (vite build), `preview`, `lint` (tsc --noEmit), `clean`

## 3. Frontend Architecture

- **SPA** with hash-based anchor navigation (#top, #demo, #showcase, #faq, #open-source)
- **Single-page** layout: all sections rendered on one page
- **Audio deck hook** (`useAudioDeck`) manages playback state globally
- **Component hierarchy:** App → TopBar, HeroDeckSection, DesktopPlayerSection, AppShowcaseSection, FaqSection, ReleaseFooterSection, FloatingMiniPlayer, MobilePlayerSheet, ConstellationIntro, AmbientBackdrop
- **CSS:** Tailwind v4 + CSS custom properties (design tokens in tokens.css)
- **Animations:** Framer Motion (motion package), CSS transitions, Canvas animations

## 4. Backend Architecture

- **No traditional backend.** The project is a static SPA deployed to GitHub Pages.
- **express** is listed as a dependency but no server.js or Express server code exists in src/.
- **dotenv** listed but no .env file exists (.gitignore excludes .env*).
- **External APIs:** GitHub Releases API (useGithubStats.ts fetches from api.github.com/repos/MuwMx/YumaPlayer)
- **Local audio:** Browser Web Audio API for playback, no server-side audio processing.

## 5. API Integrations

| API | Endpoint | Purpose | Auth |
|---|---|---|---|
| GitHub Releases API | api.github.com/repos/MuwMx/YumaPlayer | Stars, latest tag | None (public) |
| GitHub Releases API | api.github.com/repos/MuwMx/YumaPlayer/releases | Download counts | None (public) |

## 6. Authentication Systems

- **No authentication system exists.** The FAQ mentions Google/Spotify sign-in for the Android app, but the web project has no auth.
- Local-only session (browser-based), no user accounts, no tokens.

## 7. Database Configuration

- **No database.** All data is in-memory (React state) or browser localStorage (GitHub stats cache).
- User tracks stored in memory only (5-track limit per session).

## 8. Routing and Navigation

- **Hash-based anchors:** #top, #demo, #showcase, #faq, #open-source
- TopBar navigation links scroll to sections
- FloatingMiniPlayer links to #demo (desktop) or opens MobilePlayerSheet (mobile)
- No client-side router (React Router not installed)

## 9. Components and Widgets

- **TopBar:** Sticky header with logo, nav links, download CTA button
- **HeroDeckSection:** Hero headline, download/source CTAs, canvas presets, replay intro, Yuma portrait
- **DesktopPlayerSection:** Full desktop player with drag-drop, EQ, seekbar, transport, lyrics/queue panels
- **AppShowcaseSection:** 6-screenshot gallery with lightbox modal
- **FaqSection:** 6-item segmented accordion FAQ
- **ReleaseFooterSection:** Footer with GitHub stats pills, download/source CTAs, community links
- **FloatingMiniPlayer:** Bottom mini player with artwork, play/pause, next, seekbar
- **MobilePlayerSheet:** Full-screen mobile player (player/lyrics/queue views)
- **AmbientBackdrop:** Canvas-based animated background (aurora, snow, dot grid)
- **ConstellationIntro:** Canvas constellation splash animation
- **PlayerStyleMenu:** ⋮ menu with 7 customization toggles (GooSwitch)
- **BetterLyricsPanel:** Kinetic synced lyrics with word-sync and line-sync modes
- **StardustSeekbar:** Cover-accented seekbar with stardust particle canvas
- **DotMatrixCanvas:** LED dot-matrix FFT visualizer
- **TrackArtwork:** Artwork rendering with dominant color extraction and cover glow
- **PlayerBackgroundLayer:** Multi-layer backdrop switcher (gradient/live/blur/immersive)

## 10. Download Management

- **Current:** All download CTAs link to `https://github.com/MuwMx/YumaPlayer/releases/latest`
- **Label:** "Download APK" (cta_download_apk)
- **No platform detection** - single link for all platforms
- **No Play Store integration**
- **GitHub stats** (stars, downloads, latest tag) fetched via GitHub API and cached in localStorage

## 11. Platform Detection

- **None** - no User-Agent parsing or platform-specific download logic exists
- CSS media queries handle responsive layout only

## 12. Build and Deployment Configuration

- **Vite build** → outputs to `dist/`
- **GitHub Pages** deployment via `.github/workflows/deploy.yml`
- **Base path:** `./` (relative)
- **Node version:** 22
- **No PWA manifest** found
- **No service worker**

## 13. Environment Variables

- **None configured.** No .env file exists. dotenv is installed but unused.

## 14. External URLs and Deep Links

| URL | Purpose | File |
|---|---|---|
| github.com/MuwMx/YumaPlayer | Repository | TopBar.tsx, ReleaseFooterSection.tsx |
| github.com/MuwMx/YumaPlayer/releases/latest | Download APK | TopBar.tsx, ReleaseFooterSection.tsx, HeroDeckSection.tsx |
| github.com/MuwMx/YumaPlayer/blob/main/LICENSE | License | ReleaseFooterSection.tsx |
| t.me/yumaplayer | Telegram | ReleaseFooterSection.tsx |
| obtainium.imranr.dev | Obtainium updater | ReleaseFooterSection.tsx |
| hosted.weblate.org/engage/yumaplayer/ | Translations | ReleaseFooterSection.tsx |
| api.github.com/repos/MuwMx/YumaPlayer | GitHub stats | useGithubStats.ts |
| fonts.googleapis.com | Google Fonts (Doto, JetBrains Mono, Manrope) | index.html |

## 15. Assets, Icons, Logos and Fonts

- **YumaLogoMark.svg:** Inline SVG logo in YumaLogoMark.tsx
- **Mascot images:** chibi-idea.png, chibi-wave.png, hero-portrait.png (public/assets/mascot/)
- **Screenshots:** screen-1.png through screen-6.png (public/assets/screenshots/)
- **Audio tracks:** demons_shot, luz_roja, oyasa, eloy2 (public/assets/tracks/)
- **Fonts:** Doto, JetBrains Mono, Manrope (Google Fonts)
- **Favicon:** None found (no favicon.ico or manifest.json)

## 16. Responsive and Mobile Layouts

- **Mobile (< 1024px):** MobilePlayerSheet, FloatingMiniPlayer at bottom
- **Desktop (1024px+):** DesktopPlayerSection, FloatingMiniPlayer on scroll
- **Breakpoints:** sm, md, lg (Tailwind defaults)
- **Touch support:** Pointer events, touchmove handling

## 17. All Yuma-Specific References Identified

### Branding:
- "Yuma" / "YumaPlayer" - brand name throughout
- "MuwMix" / "MuwMx" - author names
- "yumaplayer" - Telegram handle
- YumaLogoMark - logo SVG
- Yuma chibi mascot images
- Yuma portrait image

### URLs:
- github.com/MuwMx/YumaPlayer (repo)
- github.com/MuwMx/YumaPlayer/releases/latest (downloads)
- github.com/MuwMx/YumaPlayer/blob/main/LICENSE
- t.me/yumaplayer (Telegram)
- obtainium.imranr.dev/.../MuwMx/YumaPlayer (Obtainium)
- hosted.weblate.org/engage/yumaplayer/ (Weblate)
- api.github.com/repos/MuwMx/YumaPlayer (API)

### Metadata:
- index.html title: "Yuma — Open-Source Android Hybrid Music Player"
- og:title: "YumaPlayer — Open-Source Android Hybrid Music Player"
- package.json name: "react-example"
- README: "yuma-web", references YumaPlayer

### File strings (en.json):
- brand_name: "YumaPlayer"
- release_meta_repo: "github.com/MuwMx/YumaPlayer"
- footer_copyright: "YumaPlayer · MuwMix · GPL-3.0"
- showcase_title: "See Yuma on Android."
- hero_headline: "Your music, one hybrid Android player."
- FAQ answers reference Yuma throughout
- yuma_portrait_alt, yuma_chibi_idea_alt, yuma_chibi_wave_alt

### Code comments:
- "YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License" in every source file
- YDS 2.2 design system references

## 18. Preserved Features Inventory

| Feature | Status |
|---|---|
| Dual-Deck Audio Engine with crossfade | Preserved |
| Dynamic Cover Colors / Ambient Backdrop | Preserved |
| Synced Lyrics (TTML, word/line sync) | Preserved |
| Browser Audio Sandbox (5 local tracks) | Preserved |
| 3-Band EQ + Crossfeed DSP | Preserved |
| Warm Synth fallback engine | Preserved |
| Stardust Seekbar with particles | Preserved |
| Dot Matrix FFT visualizer | Preserved |
| Floating Mini Player (mobile + desktop) | Preserved |
| Mobile Player Sheet (player/lyrics/queue) | Preserved |
| Desktop Player Section | Preserved |
| App Showcase (6 screenshots + lightbox) | Preserved |
| FAQ Section | Preserved |
| Release Footer with GitHub stats | Preserved (URLs updated) |
| Splash / Constellation Intro animation | Preserved |
| Player Customization (7 toggles) | Preserved |
| i18n support | Preserved |
| Responsive design | Preserved |
| Animations and transitions | Preserved |
| GitHub release integration | Enhanced (multi-platform) |
| Android Play Store download | NEW (Phase 3) |
| Intelligent device detection | NEW (Phase 4) |
| Privacy Policy page link | NEW (Phase 7) |
| Terms/Legal links | NEW (Phase 7) |

## Migration Success Criteria

- [ ] 100% of original features preserved under Ariya branding
- [ ] All existing pages and routes retained
- [ ] Android downloads open official Google Play Store listing
- [ ] Other platforms receive verified GitHub release downloads
- [ ] Dynamic platform detection works
- [ ] API integrations remain functional (GitHub API updated to vickyhubhai/Ariya)
- [ ] Responsive UI works at 360px, 390px, 768px, 1024px, 1366px, 1920px
- [ ] Production build succeeds
- [ ] No secrets exposed
- [ ] No existing functionality silently removed