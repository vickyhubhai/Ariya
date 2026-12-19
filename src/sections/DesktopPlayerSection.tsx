/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import {
  AudioLines,
  Blend,
  Keyboard,
  ListMusic,
  MessageSquareQuote,
  Plus,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type ChangeEvent,
  type DragEvent,
  type RefObject,
} from "react";
import type { AudioDeckState } from "../audio/useAudioDeck";
import { AudioToolsPopover } from "../components/ui/AudioToolsPopover";
import { BetterLyricsPanel } from "../components/ui/BetterLyricsPanel";
import { DotMatrixCanvas } from "../components/ui/DotMatrixCanvas";
import { KeyboardShortcutsModal } from "../components/ui/KeyboardShortcutsModal";
import { PlayerBackgroundLayer } from "../components/ui/PlayerBackgroundLayer";
import type {
  PlayerCustomizationState,
  PlayerLook,
} from "../components/ui/PlayerCustomizationTypes";
import { PlayerStyleMenu } from "../components/ui/PlayerStyleMenu";
import { PlayerTransportBar } from "../components/ui/PlayerTransportBar";
import { StardustSeekbar } from "../components/ui/StardustSeekbar";
import { TrackArtwork } from "../components/ui/TrackArtwork";
import { t } from "../locales/i18n";
import type { AmbientToneSet } from "../utils/extractAmbientTones";
import { usePlayerShortcuts } from "../utils/usePlayerShortcuts";
import { useSleepTimer } from "../utils/useSleepTimer";

type DesktopRightPanel = "lyrics" | "queue";
type BooleanCustomizationKey = Exclude<keyof PlayerCustomizationState, "playerLook">;

interface DesktopPlayerSectionProps {
  sectionRef: RefObject<HTMLElement | null>;
  deck: AudioDeckState;
  slideDirection: 1 | -1;
  customization: PlayerCustomizationState;
  tones: AmbientToneSet;
  introActive: boolean;
  onToggleCustomization: (key: BooleanCustomizationKey) => void;
  onSelectLook: (look: PlayerLook) => void;
  onCoverColorExtracted: (color: string | null) => void;
}

function formatCounter(index: number, total: number): string {
  return `${String(index + 1).padStart(2, "0")} / ${String(total).padStart(2, "0")}`;
}

export function DesktopPlayerSection({
  sectionRef,
  deck,
  slideDirection,
  customization,
  tones,
  introActive,
  onToggleCustomization,
  onSelectLook,
  onCoverColorExtracted,
}: DesktopPlayerSectionProps) {
  const [rightPanel, setRightPanel] = useState<DesktopRightPanel>("lyrics");
  const [queueOpenWhenLyricsOff, setQueueOpenWhenLyricsOff] = useState(false);
  const [shortcutsOpen, setShortcutsOpen] = useState(false);
  const [isDragOver, setIsDragOver] = useState(false);
  const [sandboxNotice, setSandboxNotice] = useState<string | null>(null);
  const [isPlayerVisible, setIsPlayerVisible] = useState(true);
  const [isPlayerInView, setIsPlayerInView] = useState(false);
  const [hasUserScrolledToPlayer, setHasUserScrolledToPlayer] = useState(false);
  const [styleMenuOpen, setStyleMenuOpen] = useState(false);
  const [styleTipDone, setStyleTipDone] = useState(false);
  const [addTipDismissed, setAddTipDismissed] = useState(false);
  const [addTipVisible, setAddTipVisible] = useState(false);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const dragDepthRef = useRef(0);
  const noticeTimerRef = useRef<number | null>(null);

  // Track real downward scroll so tall viewports never show player coachmark while sitting at top of Hero (scrollY = 0)
  useEffect(() => {
    const onScroll = () => {
      if (window.scrollY > 40) {
        setHasUserScrolledToPlayer(true);
      }
    };
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  useEffect(() => {
    const el = sectionRef.current;
    if (!el || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];
        if (!entry) return;
        setIsPlayerVisible(entry.isIntersecting);
        setIsPlayerInView(entry.isIntersecting && entry.intersectionRatio >= 0.35);
      },
      { threshold: [0.02, 0.35] }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [sectionRef]);

  const desktopCoachmarkReady =
    !introActive && hasUserScrolledToPlayer && isPlayerInView;

  // Reveal Step 2 (+ Add Tracks) cleanly after Step 1 (⋮) is dismissed and the ⋮ menu is closed
  useEffect(() => {
    if (
      !desktopCoachmarkReady ||
      !styleTipDone ||
      styleMenuOpen ||
      addTipDismissed ||
      deck.userTrackCount > 0
    ) {
      setAddTipVisible(false);
      return;
    }
    const timer = window.setTimeout(() => {
      setAddTipVisible(true);
    }, 380);
    return () => window.clearTimeout(timer);
  }, [
    addTipDismissed,
    deck.userTrackCount,
    desktopCoachmarkReady,
    styleMenuOpen,
    styleTipDone,
  ]);

  const { activeTrack } = deck;
  const {
    isImmersiveEnabled,
    isAlbumCoverGlowEnabled,
    showCodecInfo,
    showInlineLyrics,
    playerLook,
  } = customization;

  const pauseIfPlaying = useCallback(() => {
    if (deck.isPlaying) {
      deck.togglePlay();
    }
  }, [deck]);

  const sleepTimer = useSleepTimer(
    activeTrack.id,
    deck.isPlaying,
    pauseIfPlaying
  );

  const handleToggleLyricsPanel = useCallback(() => {
    if (showInlineLyrics) {
      setRightPanel((prev) => (prev === "queue" ? "lyrics" : "queue"));
    } else {
      setQueueOpenWhenLyricsOff((prev) => !prev);
    }
  }, [showInlineLyrics]);

  usePlayerShortcuts({
    deck,
    introActive,
    onToggleLyricsPanel: handleToggleLyricsPanel,
    onToggleShortcutsHelp: () => setShortcutsOpen((v) => !v),
  });

  const isQueueActive = showInlineLyrics
    ? rightPanel === "queue"
    : queueOpenWhenLyricsOff;
  const showRightPanel = showInlineLyrics || queueOpenWhenLyricsOff;
  const isSideImmersiveSplit = isImmersiveEnabled && !showRightPanel;
  const isSandboxFull = deck.userTrackCount >= deck.maxUserTracks;

  const showNotice = useCallback((message: string) => {
    setSandboxNotice(message);
    if (noticeTimerRef.current !== null) {
      window.clearTimeout(noticeTimerRef.current);
    }
    noticeTimerRef.current = window.setTimeout(() => {
      setSandboxNotice(null);
      noticeTimerRef.current = null;
    }, 4200);
  }, []);

  useEffect(() => {
    return () => {
      if (noticeTimerRef.current !== null) {
        window.clearTimeout(noticeTimerRef.current);
      }
    };
  }, []);

  const handleIncomingFiles = useCallback(
    async (files: FileList | File[]) => {
      if (!files || files.length === 0) return;
      const result = await deck.addUserTracks(files);

      if (result.addedCount === 0 && result.skippedLimit > 0) {
        showNotice(t("sandbox_limit_notice"));
      } else if (result.addedCount > 0 && result.skippedLimit > 0) {
        showNotice(t("sandbox_partial_limit_notice"));
      } else if (result.skippedUnsupported > 0) {
        showNotice(t("sandbox_unsupported_notice"));
      }
    },
    [deck, showNotice]
  );

  const handleFileInputChange = (e: ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files.length > 0) {
      void handleIncomingFiles(e.target.files);
    }
    e.target.value = "";
  };

  const openFilePicker = () => {
    deck.triggerClick(1.06);
    setAddTipDismissed(true);
    setAddTipVisible(false);
    if (isSandboxFull) {
      showNotice(t("sandbox_limit_notice"));
      return;
    }
    fileInputRef.current?.click();
  };

  const hasDraggedFiles = (e: DragEvent<HTMLDivElement>): boolean =>
    Array.from(e.dataTransfer.types).includes("Files");

  const handleDragEnter = (e: DragEvent<HTMLDivElement>) => {
    if (!hasDraggedFiles(e)) return;
    e.preventDefault();
    dragDepthRef.current += 1;
    setIsDragOver(true);
  };

  const handleDragOver = (e: DragEvent<HTMLDivElement>) => {
    if (!hasDraggedFiles(e)) return;
    e.preventDefault();
    e.dataTransfer.dropEffect = isSandboxFull ? "none" : "copy";
  };

  const handleDragLeave = (e: DragEvent<HTMLDivElement>) => {
    if (!hasDraggedFiles(e)) return;
    e.preventDefault();
    dragDepthRef.current = Math.max(0, dragDepthRef.current - 1);
    if (dragDepthRef.current === 0) {
      setIsDragOver(false);
    }
  };

  const handleDrop = (e: DragEvent<HTMLDivElement>) => {
    if (!hasDraggedFiles(e)) return;
    e.preventDefault();
    dragDepthRef.current = 0;
    setIsDragOver(false);
    if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
      void handleIncomingFiles(e.dataTransfer.files);
    }
  };

  return (
    <section
      ref={sectionRef}
      id="demo"
      className="relative z-10 hidden py-16 lg:block"
    >
      <div className="mx-auto max-w-7xl px-8">
        <div
          onDragEnter={handleDragEnter}
          onDragOver={handleDragOver}
          onDragLeave={handleDragLeave}
          onDrop={handleDrop}
          className="relative overflow-hidden rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] shadow-[var(--shadow-deck)] glass-panel accent-transition"
        >
          <input
            ref={fileInputRef}
            type="file"
            accept="audio/*,.mp3,.flac,.ogg,.opus,.wav,.m4a,.aac"
            multiple
            className="hidden"
            onChange={handleFileInputChange}
          />

          <PlayerBackgroundLayer
            customization={customization}
            tones={tones}
            coverUrl={activeTrack.coverUrl}
            canvasVideoUrl={activeTrack.canvasVideoUrl}
            trackKey={activeTrack.id}
            slideDirection={slideDirection}
            immersivePlacement="left"
            immersiveBottomScrim={isImmersiveEnabled && showRightPanel}
            isPlaying={deck.isPlaying}
            running={isPlayerVisible}
          />

          {/* Tactile Drag-and-Drop Overlay (zero blur, compositor-only transition) */}
          <div
            aria-hidden={!isDragOver}
            className={`pointer-events-none absolute inset-0 z-30 flex items-center justify-center bg-[var(--bg-canvas)]/92 p-6 transition-[opacity,transform] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)] ${
              isDragOver ? "scale-100 opacity-100" : "scale-[0.98] opacity-0"
            }`}
          >
            <div className="flex h-full w-full flex-col items-center justify-center gap-3 rounded-[var(--radius-segment-inner)] border border-dashed border-[var(--accent)] bg-[var(--accent-soft)]/50 px-6 text-center">
              <div className="flex h-12 w-12 items-center justify-center rounded-[var(--radius-full)] border border-[var(--accent-border)] bg-[var(--bg-canvas)]/80 text-[var(--accent-luminous)]">
                <Upload className="h-5 w-5" aria-hidden="true" />
              </div>
              <p className="font-sans text-lg font-bold tracking-tight text-[var(--text-primary)]">
                {isSandboxFull
                  ? t("sandbox_limit_notice")
                  : t("drop_zone_title")}
              </p>
              <p className="font-mono text-xs tabular-nums text-[var(--text-secondary)]">
                {t("drop_zone_subtitle")} · {deck.userTrackCount}/
                {deck.maxUserTracks}
              </p>
            </div>
          </div>

          <div className="relative z-10">
            {/* Console Top Strip (z-20 ensures ⋮ coachmark & customization popover stay above grid panels) */}
            <div className="relative z-20 flex items-center justify-between gap-4 border-b border-[var(--border-hairline)] bg-[var(--bg-canvas)]/55 px-6 py-3.5 glass-card accent-transition">
              <div className="flex items-center gap-3">
                <span className="font-mono text-xs font-semibold tracking-[0.18em] text-[var(--text-primary)] uppercase">
                  {t("deck_title")}
                </span>
                <span aria-hidden="true" className="text-[var(--text-muted)]">
                  ·
                </span>
                <span className="font-mono text-xs tabular-nums tracking-wider text-[var(--text-secondary)]">
                  {t("deck_queue_label")}{" "}
                  {formatCounter(deck.activeIndex, deck.tracks.length)}
                </span>
              </div>

              <div className="flex items-center gap-2.5">
                {deck.userTrackCount > 0 && (
                  <span className="font-mono text-[11px] tabular-nums tracking-wider text-[var(--text-muted)] uppercase">
                    {t("queue_local_label")} {deck.userTrackCount}/
                    {deck.maxUserTracks}
                  </span>
                )}

                <div className="relative">
                  <button
                    type="button"
                    aria-label={t("add_tracks_aria")}
                    onClick={openFilePicker}
                    className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1.5 rounded-[var(--radius-full)] border px-3.5 py-1.5 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-colors ${
                      isSandboxFull
                        ? "border-[var(--border-hairline)] bg-[var(--bg-surface)]/70 text-[var(--text-muted)]"
                        : addTipVisible
                          ? "border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent-luminous)] shadow-[0_0_0_3px_var(--accent-soft)]"
                          : "border-[var(--border-strong)] bg-[var(--bg-surface-elevated)] text-[var(--text-primary)] hover:border-[var(--accent-border)] hover:text-[var(--accent-luminous)]"
                    }`}
                  >
                    <Plus className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    <span>
                      {isSandboxFull
                        ? t("add_tracks_full")
                        : t("add_tracks_button")}
                    </span>
                  </button>

                  {/* Step 2 micro-onboarding coachmark pointing to + Add Tracks */}
                  <div
                    role="region"
                    aria-label={t("add_tracks_coachmark_title")}
                    aria-hidden={!addTipVisible}
                    className={`accent-transition absolute right-0 top-full z-40 mt-3 w-72 origin-top-right transition-[opacity,transform] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                      addTipVisible
                        ? "pointer-events-auto translate-y-0 scale-100 opacity-100"
                        : "pointer-events-none -translate-y-1.5 scale-95 opacity-0"
                    }`}
                  >
                    <span
                      aria-hidden="true"
                      className="absolute -top-1.5 right-6 h-3 w-3 rotate-45 border-t border-l border-[var(--accent)] bg-[var(--bg-surface-elevated)]"
                    />
                    <div className="glass-blur-only relative flex items-start gap-2.5 rounded-[var(--radius-md)] border border-[var(--accent)] bg-[var(--bg-surface-elevated)] p-3.5 shadow-[0_14px_38px_-10px_var(--accent-glow),var(--shadow-deck)]">
                      <button
                        type="button"
                        tabIndex={addTipVisible ? 0 : -1}
                        onClick={openFilePicker}
                        className="flex min-w-0 flex-1 cursor-pointer items-start gap-2.5 text-left"
                      >
                        <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent)] text-[var(--text-on-accent)]">
                          <Upload className="h-3.5 w-3.5" aria-hidden="true" />
                        </span>
                        <span className="min-w-0 flex-1 space-y-0.5">
                          <span className="flex items-center gap-2">
                            <span className="font-sans text-xs font-bold tracking-tight text-[var(--text-primary)]">
                              {t("add_tracks_coachmark_title")}
                            </span>
                            <span className="font-mono text-[10px] tabular-nums text-[var(--accent-luminous)]">
                              {t("coachmark_step_2")}
                            </span>
                          </span>
                          <span className="block font-sans text-[11px] leading-snug text-[var(--text-secondary)]">
                            {t("add_tracks_coachmark_desc")}
                          </span>
                        </span>
                      </button>

                      <button
                        type="button"
                        tabIndex={addTipVisible ? 0 : -1}
                        aria-label={t("custom_coachmark_dismiss")}
                        onClick={(e) => {
                          e.stopPropagation();
                          deck.triggerClick(0.95);
                          setAddTipDismissed(true);
                          setAddTipVisible(false);
                        }}
                        className="active:scale-[0.9] flex h-6 w-6 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-muted)] transition-colors hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
                      >
                        <X className="h-3.5 w-3.5" aria-hidden="true" />
                      </button>
                    </div>
                  </div>
                </div>

                <button
                  type="button"
                  aria-pressed={deck.crossfade}
                  onClick={deck.toggleCrossfade}
                  className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1.5 border px-3.5 py-1.5 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-[border-radius,background-color,color,border-color,transform] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                    deck.crossfade
                      ? "rounded-[var(--radius-morph-active)] border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)]"
                      : "rounded-[var(--radius-full)] border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-secondary)]"
                  }`}
                >
                  <Blend className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span>{t("deck_crossfade")}</span>
                </button>

                <AudioToolsPopover deck={deck} sleepTimer={sleepTimer} />

                <button
                  type="button"
                  aria-label="Keyboard shortcuts (?)"
                  title="Keyboard shortcuts (?)"
                  onClick={() => {
                    deck.triggerClick(1.04);
                    setShortcutsOpen(true);
                  }}
                  className="active:scale-[0.95] flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)] text-[var(--text-secondary)] transition-colors hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                >
                  <Keyboard className="h-4 w-4" aria-hidden="true" />
                </button>

                <PlayerStyleMenu
                  customization={customization}
                  onToggle={onToggleCustomization}
                  onSelectLook={onSelectLook}
                  onInteract={() => deck.triggerClick(1.06)}
                  coachmarkReady={desktopCoachmarkReady}
                  stepLabel={t("coachmark_step_1")}
                  onOpenChange={setStyleMenuOpen}
                  onCoachmarkDismiss={() => setStyleTipDone(true)}
                />
              </div>
            </div>

            {/* Quiet inline notice for 5-track cap, unsupported files, or unavailable audio */}
            {(sandboxNotice || deck.playbackError) && (
              <div
                role="status"
                aria-live="polite"
                className="flex flex-wrap items-center justify-center gap-2 border-b border-[var(--accent-border)] bg-[var(--bg-canvas)]/85 px-6 py-2 text-center font-sans text-xs font-medium text-[var(--text-primary)]"
              >
                <span>{deck.playbackError ?? sandboxNotice}</span>
                {deck.playbackError && (
                  <button
                    type="button"
                    onClick={deck.retryTrack}
                    className="cursor-pointer rounded-[var(--radius-full)] border border-[var(--accent-border)] bg-[var(--accent-soft)] px-2.5 py-0.5 font-mono text-[10px] tracking-wider text-[var(--accent-luminous)] uppercase transition-colors hover:bg-[var(--accent)] hover:text-[var(--text-on-accent)]"
                  >
                    Retry
                  </button>
                )}
              </div>
            )}

            {/* Adaptive Desktop Grid:
                - Right panel active: Left 5 cols (max-w-420px, left-aligned meta) + clean gap + Right 6 cols (col-start-7)
                - Immersive without right panel: Left 5 cols open cover bleed + Right 7 cols centered compact 440px deck
                - Standard without right panel: Centered compact 440px deck */}
            <div
              className={`grid items-stretch gap-6 p-7 ${
                showRightPanel || isSideImmersiveSplit
                  ? "grid-cols-12"
                  : "mx-auto max-w-xl grid-cols-1"
              }`}
            >
              {/* Side Immersive Open Art Column when Right Panel is hidden */}
              {isSideImmersiveSplit && (
                <div
                  aria-hidden="true"
                  className="col-span-5 min-h-[450px]"
                />
              )}

              {/* Player Controls Column (capped width so seekbar & FFT never over-stretch) */}
              <div
                className={`mx-auto flex w-full flex-col justify-between gap-5 ${
                  isSideImmersiveSplit
                    ? "col-span-7 max-w-[440px] justify-center"
                    : showRightPanel
                      ? "col-span-5 max-w-[420px]"
                      : "col-span-1 max-w-[440px]"
                }`}
              >
                <div className="flex flex-col items-center gap-5">
                  {isImmersiveEnabled ? (
                    !isSideImmersiveSplit ? (
                      <div
                        aria-hidden="true"
                        className="min-h-[200px] w-full shrink-0"
                      />
                    ) : null
                  ) : (
                    <TrackArtwork
                      coverUrl={activeTrack.coverUrl}
                      canvasVideoUrl={activeTrack.canvasVideoUrl}
                      canvasEnabled={customization.isCanvasEnabled}
                      isPlaying={deck.isPlaying}
                      running={isPlayerVisible}
                      alt={activeTrack.title}
                      size="xl"
                      playerLook={playerLook}
                      trackKey={activeTrack.id}
                      slideDirection={slideDirection}
                      glowEnabled={isAlbumCoverGlowEnabled}
                      onColorExtracted={onCoverColorExtracted}
                    />
                  )}

                  {/* Left-aligned when right panel (Lyrics/Queue) is open, centered when standalone */}
                  <div
                    className={`w-full space-y-1 ${
                      showRightPanel ? "text-left" : "text-center"
                    }`}
                  >
                    <h3 className="font-sans truncate text-2xl font-bold tracking-tight text-[var(--text-primary)]">
                      {activeTrack.title}
                    </h3>
                    <p className="font-sans truncate text-sm font-medium text-[var(--text-secondary)]">
                      {activeTrack.artist}
                    </p>
                    {showCodecInfo && (
                      <p className="font-mono text-[11px] tracking-wider text-[var(--text-muted)]">
                        {activeTrack.codecSpec} · {activeTrack.loudnessSpec}
                      </p>
                    )}
                  </div>
                </div>

                {/* Cover-Accented Stardust Seekbar */}
                <StardustSeekbar
                  currentTimeSec={deck.currentTimeSec}
                  durationSec={deck.durationSec}
                  isPlaying={deck.isPlaying}
                  crossfadeEnabled={deck.crossfade}
                  onSeek={deck.seekTo}
                  onScrubClick={deck.triggerClick}
                />

                {/* Authentic Ariya Custom Transport Bar */}
                <PlayerTransportBar
                  isPlaying={deck.isPlaying}
                  isLoading={deck.isLoading}
                  shuffle={deck.shuffle}
                  repeatOne={deck.repeatOne}
                  onTogglePlay={deck.togglePlay}
                  onPrev={deck.prevTrack}
                  onNext={deck.nextTrack}
                  onToggleShuffle={deck.toggleShuffle}
                  onToggleRepeat={deck.toggleRepeat}
                  compact
                />

                {/* Compact Fixed-Width LED Dot-Matrix FFT */}
                <DotMatrixCanvas
                  analyser={deck.analyser}
                  isPlaying={deck.isPlaying}
                  accentKey={activeTrack.id}
                />

                {/* Desktop Bottom Dock Switcher: Lyrics | Up Next Queue */}
                <div className="flex items-center justify-center gap-2 pt-1">
                  {showInlineLyrics && (
                    <button
                      type="button"
                      aria-pressed={!isQueueActive}
                      onClick={() => {
                        deck.triggerClick(1.06);
                        setRightPanel("lyrics");
                      }}
                      className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1.5 border px-3.5 py-1.5 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-[border-radius,background-color,color,border-color,transform] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                        !isQueueActive
                          ? "rounded-[var(--radius-morph-active)] border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)]"
                          : "rounded-[var(--radius-full)] border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)]/80 text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                      }`}
                    >
                      <MessageSquareQuote
                        className="h-3.5 w-3.5 shrink-0"
                        aria-hidden="true"
                      />
                      <span>{t("player_dock_lyrics")}</span>
                    </button>
                  )}

                  <button
                    type="button"
                    aria-pressed={isQueueActive}
                    onClick={() => {
                      deck.triggerClick(1.06);
                      if (showInlineLyrics) {
                        setRightPanel((prev) =>
                          prev === "queue" ? "lyrics" : "queue"
                        );
                      } else {
                        setQueueOpenWhenLyricsOff((prev) => !prev);
                      }
                    }}
                    className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1.5 border px-3.5 py-1.5 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-[border-radius,background-color,color,border-color,transform] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                      isQueueActive
                        ? "rounded-[var(--radius-morph-active)] border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)]"
                        : "rounded-[var(--radius-full)] border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)]/80 text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                    }`}
                  >
                    <ListMusic
                      className="h-3.5 w-3.5 shrink-0"
                      aria-hidden="true"
                    />
                    <span>{t("queue_heading")}</span>
                  </button>
                </div>
              </div>

              {/* RIGHT PANEL (col-start-7 leaves breathing room from the Immersive cover fade) */}
              {showRightPanel && (
                <div className="col-span-6 col-start-7 flex flex-col">
                  {isQueueActive ? (
                    <div className="flex h-full flex-col rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/82 p-5 glass-panel accent-transition">
                      <div className="mb-3 flex items-center justify-between gap-2 border-b border-[var(--border-hairline)] pb-3">
                        <span className="font-mono text-xs font-medium tracking-[0.16em] text-[var(--text-primary)] uppercase">
                          {t("queue_heading")}
                        </span>
                        <div className="flex items-center gap-3">
                          <button
                            type="button"
                            aria-label={t("add_tracks_aria")}
                            onClick={openFilePicker}
                            className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-colors ${
                              isSandboxFull
                                ? "text-[var(--text-muted)]"
                                : "text-[var(--accent-luminous)] hover:text-[var(--text-primary)]"
                            }`}
                          >
                            <Plus
                              className="h-3.5 w-3.5 shrink-0"
                              aria-hidden="true"
                            />
                            <span>
                              {isSandboxFull
                                ? t("add_tracks_full")
                                : t("add_tracks_short")}
                            </span>
                          </button>
                          <span
                            aria-hidden="true"
                            className="text-[var(--text-muted)]"
                          >
                            ·
                          </span>
                          <span className="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
                            {formatCounter(deck.activeIndex, deck.tracks.length)}
                          </span>
                        </div>
                      </div>

                      <div className="yds-no-scrollbar flex flex-1 flex-col gap-2 overflow-y-auto overscroll-contain py-1">
                        {deck.tracks.map((track, idx) => {
                          const isCurrent = idx === deck.activeIndex;
                          return (
                            <div
                              key={track.id}
                              className={`accent-transition flex w-full items-center gap-2 rounded-[var(--radius-md)] border pr-2 ${
                                isCurrent
                                  ? "border-[var(--accent-border)] bg-[var(--accent-soft)]"
                                  : "border-transparent bg-[var(--bg-surface)]/75 hover:border-[var(--border-hairline)]"
                              }`}
                            >
                              <button
                                type="button"
                                onClick={() => {
                                  deck.selectTrack(idx);
                                  if (!deck.isPlaying) {
                                    deck.togglePlay();
                                  }
                                }}
                                className="active:translate-y-[1px] flex min-w-0 flex-1 cursor-pointer items-center gap-3.5 p-3 text-left"
                              >
                                <TrackArtwork
                                  coverUrl={track.coverUrl}
                                  alt={track.title}
                                  size="sm"
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="font-sans truncate text-sm font-bold text-[var(--text-primary)]">
                                    {track.title}
                                  </p>
                                  <p className="font-sans truncate text-xs text-[var(--text-secondary)]">
                                    {track.artist}
                                    {track.isUserTrack ? (
                                      <span className="font-mono text-[10px] tracking-wider text-[var(--text-muted)] uppercase">
                                        {" "}
                                        · {t("queue_local_label")}
                                      </span>
                                    ) : null}
                                  </p>
                                </div>
                                {isCurrent && (
                                  <span className="flex shrink-0 items-center gap-1.5 font-mono text-[10px] tracking-wider text-[var(--accent-luminous)] uppercase">
                                    <AudioLines
                                      className="h-3.5 w-3.5"
                                      aria-hidden="true"
                                    />
                                    <span>{t("queue_now_playing")}</span>
                                  </span>
                                )}
                              </button>

                              {track.isUserTrack && (
                                <button
                                  type="button"
                                  aria-label={t("queue_remove_track")}
                                  onClick={() => deck.removeUserTrack(track.id)}
                                  className="active:scale-[0.92] flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-muted)] transition-colors hover:bg-[var(--bg-canvas)]/70 hover:text-[var(--text-primary)]"
                                >
                                  <Trash2
                                    className="h-3.5 w-3.5"
                                    aria-hidden="true"
                                  />
                                </button>
                              )}
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  ) : (
                    <BetterLyricsPanel
                      trackId={activeTrack.id}
                      ttmlUrl={activeTrack.ttmlUrl}
                      isUserTrack={activeTrack.isUserTrack}
                      currentTimeSec={deck.currentTimeSec}
                      isPlaying={deck.isPlaying}
                      onSeek={deck.seekTo}
                    />
                  )}
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
      <KeyboardShortcutsModal
        open={shortcutsOpen}
        onClose={() => setShortcutsOpen(false)}
      />
    </section>
  );
}
