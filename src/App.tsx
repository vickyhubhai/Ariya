/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

"use client";

import { MotionConfig } from "motion/react";
import dynamic from "next/dynamic";
import { useCallback, useEffect, useRef, useState } from "react";
import { useAudioDeck } from "./audio/useAudioDeck";
import {
  AmbientBackdrop,
  type AmbientPreset,
} from "./components/AmbientBackdrop";
import { AmbientMeshGradient } from "./components/ui/AmbientMeshGradient";
import { FloatingMiniPlayer } from "./components/FloatingMiniPlayer";
import {
  DEFAULT_PLAYER_CUSTOMIZATION,
  type PlayerCustomizationState,
  type PlayerLook,
} from "./components/ui/PlayerCustomizationTypes";
import { DesktopPlayerSection } from "./sections/DesktopPlayerSection";
import {
  HeroDeckSection,
  type ReplayIntroShape,
} from "./sections/HeroDeckSection";
import type { LookPresetCard } from "./sections/PlayerLooksSection";
import { TopBar } from "./sections/TopBar";

const MobilePlayerSheet = dynamic(
  () =>
    import("./components/MobilePlayerSheet").then((m) => ({
      default: m.MobilePlayerSheet,
    })),
  { ssr: false }
);
const PlayerLooksSection = dynamic(
  () =>
    import("./sections/PlayerLooksSection").then((m) => ({
      default: m.PlayerLooksSection,
    })),
  { ssr: true }
);
const SoundEcosystemSection = dynamic(
  () =>
    import("./sections/SoundEcosystemSection").then((m) => ({
      default: m.SoundEcosystemSection,
    })),
  { ssr: true }
);
const AppShowcaseSection = dynamic(
  () =>
    import("./sections/AppShowcaseSection").then((m) => ({
      default: m.AppShowcaseSection,
    })),
  { ssr: true }
);
const DownloadPlatformSelector = dynamic(
  () =>
    import("./components/DownloadPlatformSelector").then((m) => ({
      default: m.DownloadPlatformSelector,
    })),
  { ssr: true }
);
const FaqSection = dynamic(
  () =>
    import("./sections/FaqSection").then((m) => ({
      default: m.FaqSection,
    })),
  { ssr: true }
);
const ReleaseFooterSection = dynamic(
  () =>
    import("./sections/ReleaseFooterSection").then((m) => ({
      default: m.ReleaseFooterSection,
    })),
  { ssr: true }
);
const CloudFooter = dynamic(
  () =>
    import("./components/CloudFooter").then((m) => ({
      default: m.default,
    })),
  { ssr: true }
);
import { ConstellationIntro } from "./splash/ConstellationIntro";
import type { SplashShape } from "./splash/splashConfig";
import {
  DEFAULT_AMBIENT_TONES,
  loadAmbientTones,
  type AmbientToneSet,
} from "./utils/extractAmbientTones";
import { applyDynamicAccent } from "./utils/extractDominantColor";

const INTRO_SHAPE_STORAGE_KEY = "ariya_intro_shape_v1";
const VALID_INTRO_SHAPES: readonly SplashShape[] = [
  "wave",
  "lightning",
  "constellation",
] as const;

function loadStoredIntroShape(): SplashShape | null {
  try {
    const raw = localStorage.getItem(INTRO_SHAPE_STORAGE_KEY);
    if (raw && (VALID_INTRO_SHAPES as readonly string[]).includes(raw)) {
      return raw as SplashShape;
    }
  } catch {
    // Storage unavailable — fall back to defaults
  }
  return null;
}

function storeIntroShape(shape: SplashShape): void {
  try {
    localStorage.setItem(INTRO_SHAPE_STORAGE_KEY, shape);
  } catch {
    // Ignore storage errors
  }
}

export default function App() {
  const deck = useAudioDeck();
  const desktopPlayerRef = useRef<HTMLElement | null>(null);
  const prevTrackIndexRef = useRef<number>(deck.activeIndex);

  const [introActive, setIntroActive] = useState(true);
  const [introRunId, setIntroRunId] = useState(0);
  // False for the automatic page-load intro (respects reduced-motion);
  // set true on explicit Replay / WAVE / LIGHTNING clicks so the
  // user-requested animation always plays.
  const [introForced, setIntroForced] = useState(false);
  const [introShape, setIntroShape] = useState<SplashShape>("lightning");
  const [replayShape, setReplayShape] = useState<ReplayIntroShape>("lightning");
  const [ambientPreset, setAmbientPreset] =
    useState<AmbientPreset>("aurora-snow");
  const [customization, setCustomization] = useState<PlayerCustomizationState>(
    DEFAULT_PLAYER_CUSTOMIZATION
  );
  const [ambientTones, setAmbientTones] = useState<AmbientToneSet>(
    DEFAULT_AMBIENT_TONES
  );
  const [mobileSheetOpen, setMobileSheetOpen] = useState(false);

  // Restore the last selected intro logo (Wave / Lightning / Constellation)
  // after mount so the refresh intro plays the user's shape. Applied in an
  // effect (not the initializer) to keep SSR and first client render equal.
  useEffect(() => {
    const stored = loadStoredIntroShape();
    if (!stored) return;
    setIntroShape(stored);
    if (stored !== "constellation") {
      setReplayShape(stored);
    }
    // The user explicitly chose this logo before, so play it on refresh
    // even under reduced-motion. Also re-activate: on reduced-motion
    // devices the intro's own effect already dismissed itself (child
    // effects run before this parent effect), which would otherwise
    // leave the restored shape with no visible intro.
    setIntroForced(true);
    setIntroActive(true);
  }, []);
  const [accentRevision, setAccentRevision] = useState("default");
  const [showDesktopMiniPlayer, setShowDesktopMiniPlayer] = useState(false);
  const [mobileScrolled, setMobileScrolled] = useState(false);
  const [slideDirection, setSlideDirection] = useState<1 | -1>(1);

  // Enforce strict start at the very top of Hero on initial page load (never jump to #demo)
  useEffect(() => {
    let userInteractedScroll = false;
    const markUserScrolled = () => {
      userInteractedScroll = true;
    };

    const snapTop = () => {
      if (userInteractedScroll) return;
      if (window.location.hash) {
        window.history.replaceState(
          null,
          "",
          window.location.pathname + window.location.search
        );
      }
      window.scrollTo({ top: 0, left: 0, behavior: "instant" as ScrollBehavior });
      document.documentElement.scrollTop = 0;
    };

    if ("scrollRestoration" in window.history) {
      window.history.scrollRestoration = "manual";
    }

    snapTop();
    const rafId = window.requestAnimationFrame(snapTop);

    window.addEventListener("wheel", markUserScrolled, { passive: true, once: true });
    window.addEventListener("touchmove", markUserScrolled, { passive: true, once: true });
    window.addEventListener("load", snapTop, { once: true });
    window.addEventListener("pageshow", snapTop);

    return () => {
      window.cancelAnimationFrame(rafId);
      window.removeEventListener("wheel", markUserScrolled);
      window.removeEventListener("touchmove", markUserScrolled);
      window.removeEventListener("load", snapTop);
      window.removeEventListener("pageshow", snapTop);
    };
  }, []);

  // Track horizontal artwork slide direction whenever active track index changes
  useEffect(() => {
    const prev = prevTrackIndexRef.current;
    const next = deck.activeIndex;
    if (prev !== next) {
      const len = deck.tracks.length;
      const wrappedForward = prev === len - 1 && next === 0;
      const wrappedBackward = prev === 0 && next === len - 1;
      const dir: 1 | -1 = wrappedForward
        ? 1
        : wrappedBackward
          ? -1
          : next > prev
            ? 1
            : -1;
      setSlideDirection(dir);
      prevTrackIndexRef.current = next;
    }
  }, [deck.activeIndex, deck.tracks.length]);

  const handleIntroComplete = useCallback(() => {
    setIntroActive(false);
  }, []);

  // Constellation "A" formation (reference animation): plays without
  // changing the selected WAVE/LIGHTNING replay shape.
  const handlePlayConstellation = useCallback(() => {
    storeIntroShape("constellation");
    setIntroShape("constellation");
    setIntroActive(true);
    setIntroForced(true);
    setIntroRunId((id) => id + 1);
  }, []);

  const handleReplayIntro = useCallback((shape: ReplayIntroShape) => {
    storeIntroShape(shape);
    setReplayShape(shape);
    setIntroShape(shape);
    setIntroActive(true);
    setIntroForced(true);
    // Bump the run id so ConstellationIntro remounts and restarts even when
    // the same shape is replayed while the intro is already playing.
    setIntroRunId((id) => id + 1);
  }, []);

  const handleCoverColorExtracted = useCallback((color: string | null) => {
    applyDynamicAccent(color);
    setAccentRevision(color ?? "default");
  }, []);

  const handleToggleCustomization = useCallback(
    (key: Exclude<keyof PlayerCustomizationState, "playerLook">) => {
      setCustomization((prev) => ({ ...prev, [key]: !prev[key] }));
    },
    []
  );

  const handleSelectLook = useCallback((look: PlayerLook) => {
    setCustomization((prev) => ({
      ...prev,
      playerLook: look,
      isImmersiveEnabled: false,
    }));
  }, []);

  const handleApplyLookCard = useCallback(
    (card: LookPresetCard) => {
      deck.triggerClick(1.08);
      setCustomization((prev) => ({
        ...prev,
        playerLook: card.look ?? prev.playerLook,
        isImmersiveEnabled: Boolean(card.immersive),
        showInlineLyrics: card.lyricsFocus ? true : prev.showInlineLyrics,
      }));
      if (typeof window !== "undefined") {
        const isDesktop = window.matchMedia("(min-width: 1024px)").matches;
        if (isDesktop) {
          desktopPlayerRef.current?.scrollIntoView({
            behavior: "smooth",
            block: "center",
          });
        } else {
          setMobileSheetOpen(true);
        }
      }
    },
    [deck]
  );

  const handleOpenMobilePlayerFromHero = useCallback(() => {
    setMobileSheetOpen(true);
    if (!deck.isPlaying) {
      deck.togglePlay();
    }
  }, [deck]);

  // Extract 4-tone ambient palette whenever active track cover changes
  useEffect(() => {
    let cancelled = false;
    void loadAmbientTones(deck.activeTrack.coverUrl).then((tones) => {
      if (!cancelled) {
        setAmbientTones(tones);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [deck.activeTrack.coverUrl]);

  // Reveal FloatingMiniPlayer smoothly on desktop (lg+) once scrolled past DesktopPlayerSection
  useEffect(() => {
    const playerEl = desktopPlayerRef.current;
    if (!playerEl || typeof IntersectionObserver === "undefined") return;

    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];
        if (!entry) return;
        setShowDesktopMiniPlayer(
          !entry.isIntersecting && entry.boundingClientRect.top < 0
        );
      },
      { threshold: 0.08 }
    );

    observer.observe(playerEl);
    return () => observer.disconnect();
  }, []);

  // Reveal FloatingMiniPlayer smoothly on mobile (< lg) after a light scroll down (> 80px)
  useEffect(() => {
    const updateScroll = () => {
      setMobileScrolled(window.scrollY > 80);
    };
    updateScroll();
    window.addEventListener("scroll", updateScroll, { passive: true });
    return () => window.removeEventListener("scroll", updateScroll);
  }, []);

  const showMobileMiniPlayer = mobileScrolled || deck.isPlaying;

  return (
    <MotionConfig reducedMotion="user">
    <div
      id="top"
      className="relative min-h-screen bg-[var(--bg-canvas)] text-[var(--text-primary)]"
    >
      <AmbientBackdrop
        preset={ambientPreset}
        accentRevision={accentRevision}
      />

      {/* Atmospheric ambient light orbs for frosted glass depth.
          Hidden in Canvas OFF mode so no visual effects remain. */}
      {ambientPreset !== "off" && (
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-0 overflow-hidden"
      >
        <div
          className="ariya-orb-float accent-transition absolute -top-32 left-[-8%] h-[420px] w-[420px] rounded-full opacity-22"
          style={{
            background:
              "radial-gradient(circle, var(--accent-glow) 0%, transparent 68%)",
          }}
        />
        <div
          className="ariya-orb-float accent-transition absolute top-[45%] right-[-10%] h-[380px] w-[380px] rounded-full opacity-18"
          style={{
            animationDelay: "-4.5s",
            background:
              "radial-gradient(circle, var(--accent-soft) 0%, transparent 68%)",
          }}
        />
      </div>
      )}

      {/* Premium animated mesh gradient background for glass depth.
          Disabled together with the preset canvas when Canvas mode is OFF. */}
      <AmbientMeshGradient
        enabled={ambientPreset !== "off"}
        accentColor={accentRevision ? "var(--accent)" : undefined}
      />

      <ConstellationIntro
        key={introRunId}
        active={introActive}
        shape={introShape}
        forcePlay={introForced}
        onComplete={handleIntroComplete}
      />

      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-4 focus:left-4 focus:z-[100] focus:rounded-[var(--radius-full)] focus:border focus:border-[var(--accent)] focus:bg-[var(--bg-canvas)] focus:px-4 focus:py-2 focus:font-mono focus:text-xs focus:font-semibold focus:text-[var(--text-primary)] focus:shadow-[var(--elev-3)]"
      >
        Skip to main content
      </a>

      <TopBar onNavClick={() => deck.triggerClick(1)} />

      <main id="main-content" className="relative z-10">
        <HeroDeckSection
          replayShape={replayShape}
          ambientPreset={ambientPreset}
          isPlaying={deck.isPlaying}
          onSelectAmbientPreset={setAmbientPreset}
          onSelectReplayShape={setReplayShape}
          onReplayIntro={handleReplayIntro}
          onPlayConstellation={handlePlayConstellation}
          onOpenMobilePlayer={handleOpenMobilePlayerFromHero}
          onActionClick={deck.triggerClick}
        />

        <DesktopPlayerSection
          sectionRef={desktopPlayerRef}
          deck={deck}
          slideDirection={slideDirection}
          customization={customization}
          tones={ambientTones}
          introActive={introActive}
          onToggleCustomization={handleToggleCustomization}
          onSelectLook={handleSelectLook}
          onCoverColorExtracted={handleCoverColorExtracted}
        />

        <div className="below-fold-section">
          <PlayerLooksSection
            activeLook={customization.playerLook}
            isImmersive={customization.isImmersiveEnabled}
            onApplyLook={handleApplyLookCard}
          />
        </div>

        <div className="below-fold-section">
          <SoundEcosystemSection onInteract={deck.triggerClick} />
        </div>

        <div className="below-fold-section">
          <AppShowcaseSection onInteract={deck.triggerClick} />
        </div>

        <div className="below-fold-section">
          <DownloadPlatformSelector />
        </div>

        <div className="below-fold-section">
          <FaqSection onToggleItem={() => deck.triggerClick(1.04)} />
        </div>

        <div className="below-fold-section">
          <ReleaseFooterSection onActionClick={() => deck.triggerClick(1.1)} />
        </div>

        {/* Ariya cloud footer — interactive animated brand experience */}
        <CloudFooter />
      </main>

      <FloatingMiniPlayer
        visibleMobile={showMobileMiniPlayer}
        visibleDesktop={showDesktopMiniPlayer}
        mobileSheetOpen={mobileSheetOpen}
        deck={deck}
        onOpenMobileSheet={() => setMobileSheetOpen(true)}
        onCoverColorExtracted={handleCoverColorExtracted}
      />

      {mobileSheetOpen && (
        <MobilePlayerSheet
          open={mobileSheetOpen}
          deck={deck}
          slideDirection={slideDirection}
          customization={customization}
          tones={ambientTones}
          onToggleCustomization={handleToggleCustomization}
          onSelectLook={handleSelectLook}
          onClose={() => setMobileSheetOpen(false)}
        />
      )}
    </div>
    </MotionConfig>
  );
}
