/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import {
  AudioLines,
  ChevronDown,
  ChevronRight,
  Heart,
  ListMusic,
  Loader2,
  MessageSquareQuote,
  Pause,
  Play,
  Plus,
  SkipBack,
  SkipForward,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ChangeEvent,
} from "react";
import type { AudioDeckState } from "../audio/useAudioDeck";
import { t } from "../locales/i18n";
import type { AmbientToneSet } from "../utils/extractAmbientTones";
import { BetterLyricsPanel } from "./ui/BetterLyricsPanel";
import { getInlineLyricSplit, useTrackLyrics } from "./ui/betterLyricsData";
import { PlayerBackgroundLayer } from "./ui/PlayerBackgroundLayer";
import type {
  PlayerCustomizationState,
  PlayerLook,
} from "./ui/PlayerCustomizationTypes";
import { PlayerStyleMenu } from "./ui/PlayerStyleMenu";
import { PlayerTransportBar } from "./ui/PlayerTransportBar";
import { StardustSeekbar } from "./ui/StardustSeekbar";
import { TrackArtwork } from "./ui/TrackArtwork";

type SheetView = "player" | "lyrics" | "queue";
type BooleanCustomizationKey = Exclude<keyof PlayerCustomizationState, "playerLook">;

interface MobilePlayerSheetProps {
  open: boolean;
  deck: AudioDeckState;
  slideDirection: 1 | -1;
  customization: PlayerCustomizationState;
  tones: AmbientToneSet;
  onToggleCustomization: (key: BooleanCustomizationKey) => void;
  onSelectLook: (look: PlayerLook) => void;
  onClose: () => void;
}

export function MobilePlayerSheet({
  open,
  deck,
  slideDirection,
  customization,
  tones,
  onToggleCustomization,
  onSelectLook,
  onClose,
}: MobilePlayerSheetProps) {
  const [activeView, setActiveView] = useState<SheetView>("player");
  const [likedIds, setLikedIds] = useState<Record<string, boolean>>({});
  const [sandboxNotice, setSandboxNotice] = useState<string | null>(null);
  const [addTipDismissed, setAddTipDismissed] = useState(false);
  const [addTipVisible, setAddTipVisible] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const noticeTimerRef = useRef<number | null>(null);

  const { activeTrack } = deck;
  const {
    isImmersiveEnabled,
    isAlbumCoverGlowEnabled,
    showCodecInfo,
    showInlineLyrics,
  } = customization;

  const isLiked = Boolean(likedIds[activeTrack.id]);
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

  useEffect(() => {
    if (
      !open ||
      activeView !== "queue" ||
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
  }, [activeView, addTipDismissed, deck.userTrackCount, open]);

  const handleFileInputChange = async (e: ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    if (files && files.length > 0) {
      const result = await deck.addUserTracks(files);
      if (result.addedCount === 0 && result.skippedLimit > 0) {
        showNotice(t("sandbox_limit_notice"));
      } else if (result.addedCount > 0 && result.skippedLimit > 0) {
        showNotice(t("sandbox_partial_limit_notice"));
      } else if (result.skippedUnsupported > 0) {
        showNotice(t("sandbox_unsupported_notice"));
      }
    }
    e.target.value = "";
  };

  // Load real TTML lyrics and compute compact inline preview (Word-sync splits by span; Line-sync shows whole line)
  const trackLyrics = useTrackLyrics(
    activeTrack.ttmlUrl,
    activeTrack.isUserTrack
  );
  const activeInlineLyric = useMemo(
    () => getInlineLyricSplit(trackLyrics, deck.currentTimeSec),
    [deck.currentTimeSec, trackLyrics]
  );

  // Auto-close sheet & release scroll lock if viewport resizes to desktop (>= 1024px)
  useEffect(() => {
    if (typeof window === "undefined") return;
    const mq = window.matchMedia("(min-width: 1024px)");
    const handleResize = () => {
      if (mq.matches && open) {
        onClose();
      }
    };
    handleResize();
    mq.addEventListener("change", handleResize);
    return () => mq.removeEventListener("change", handleResize);
  }, [onClose, open]);

  // Lock background page scroll cleanly while the full-screen mobile sheet is open
  useEffect(() => {
    if (!open) return;

    const prevBodyOverflow = document.body.style.overflow;
    const prevHtmlOverflow = document.documentElement.style.overflow;
    document.body.style.overflow = "hidden";
    document.documentElement.style.overflow = "hidden";

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        onClose();
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => {
      document.body.style.overflow = prevBodyOverflow;
      document.documentElement.style.overflow = prevHtmlOverflow;
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [onClose, open]);

  const isLyricsView = activeView === "lyrics";
  const isQueueView = activeView === "queue";

  return (
    <div
      role="dialog"
      aria-modal={open}
      aria-hidden={!open}
      aria-label={t("deck_title")}
      className={`yds-chrome-blur fixed inset-0 z-50 flex origin-bottom flex-col overflow-hidden overscroll-contain bg-[var(--bg-mobile-sheet)] transition-[transform,opacity,border-radius] duration-[420ms] ease-[cubic-bezier(0.22,1,0.36,1)] lg:hidden ${
        open
          ? "pointer-events-auto translate-y-0 scale-100 rounded-none opacity-100"
          : "pointer-events-none translate-y-full scale-[0.96] rounded-t-[var(--radius-mini-player)] opacity-0"
      }`}
    >
      <PlayerBackgroundLayer
        customization={customization}
        tones={tones}
        coverUrl={activeTrack.coverUrl}
        canvasVideoUrl={activeTrack.canvasVideoUrl}
        trackKey={activeTrack.id}
        slideDirection={slideDirection}
        isLyricsOverlay={isLyricsView}
        immersivePlacement="top"
        isPlaying={deck.isPlaying}
        running={open}
      />

      <input
        ref={fileInputRef}
        type="file"
        accept="audio/*,.mp3,.flac,.ogg,.opus,.wav,.m4a,.aac"
        multiple
        className="hidden"
        onChange={handleFileInputChange}
      />

      <div className="relative z-10 flex h-full flex-col">
        {/* Authentic Android Top Bar: v | Now Playing + Mix/Track | ⋮ */}
        <div className="relative z-20 flex items-center justify-between gap-3 px-4 pt-3 pb-2">
          <button
            type="button"
            tabIndex={open ? 0 : -1}
            aria-label={t("mobile_sheet_close")}
            onClick={() => {
              deck.triggerClick(0.92);
              onClose();
            }}
            className="active:translate-y-[1px] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-transport-capsule)]"
          >
            <ChevronDown className="h-6 w-6" aria-hidden="true" />
          </button>

          <div className="min-w-0 flex-1 text-center">
            <p className="font-mono text-[11px] tracking-wider text-[var(--text-secondary)]">
              {t("player_now_playing")}
            </p>
            <p className="font-sans truncate text-xs font-bold tracking-tight text-[var(--text-primary)]">
              {activeTrack.title}
            </p>
          </div>

          <PlayerStyleMenu
            customization={customization}
            onToggle={onToggleCustomization}
            onSelectLook={onSelectLook}
            onInteract={() => deck.triggerClick(1.06)}
            coachmarkReady={open}
          />
        </div>

        {/* Sheet Body: Main Player | Full-Screen Lyrics | Dynamic Up Next Queue */}
        {activeView === "player" && (
          <div className="flex flex-1 flex-col justify-between gap-4 overflow-y-auto overscroll-contain px-6 pt-3 pb-2">
            {/* Artwork Area */}
            <div className="flex flex-1 flex-col items-center justify-center">
              {isImmersiveEnabled ? (
                <div
                  aria-hidden="true"
                  className="min-h-[240px] w-full shrink-0"
                />
              ) : (
                <TrackArtwork
                  coverUrl={activeTrack.coverUrl}
                  canvasVideoUrl={activeTrack.canvasVideoUrl}
                  canvasEnabled={customization.isCanvasEnabled}
                  isPlaying={deck.isPlaying}
                  running={open && activeView === "player"}
                  alt={activeTrack.title}
                  size="mobile-lg"
                  playerLook={customization.playerLook}
                  trackKey={activeTrack.id}
                  slideDirection={slideDirection}
                  glowEnabled={isAlbumCoverGlowEnabled}
                />
              )}
            </div>

            {/* Lower Controls Stack matching Ariya Android screenshot */}
            <div className="space-y-4">
              {/* Left-aligned inline lyrics + Title/Artist + Heart */}
              <div className="space-y-2">
                {showInlineLyrics && activeInlineLyric && (
                  <button
                    type="button"
                    tabIndex={open ? 0 : -1}
                    aria-label={t("mobile_inline_lyrics_open")}
                    onClick={() => {
                      deck.triggerClick(1.06);
                      setActiveView("lyrics");
                    }}
                    className="active:translate-y-[1px] flex w-full cursor-pointer items-center gap-1 text-left"
                  >
                    <span className="font-sans truncate text-[13px] font-semibold">
                      <span className="text-[var(--text-primary)]">
                        {activeInlineLyric.sungText}
                      </span>
                      {activeInlineLyric.remainingText ? (
                        <span className="text-[var(--text-secondary)] opacity-65">
                          {" "}
                          {activeInlineLyric.remainingText}
                        </span>
                      ) : null}
                    </span>
                    <ChevronRight
                      className="h-4 w-4 shrink-0 text-[var(--text-secondary)]"
                      aria-hidden="true"
                    />
                  </button>
                )}

                <div className="flex items-center justify-between gap-3">
                  <div className="min-w-0 flex-1 text-left">
                    <h3 className="font-sans truncate text-2xl font-bold tracking-tight text-[var(--text-primary)]">
                      {activeTrack.title}
                    </h3>
                    <p className="font-sans truncate text-sm font-medium text-[var(--text-secondary)]">
                      {activeTrack.artist}
                    </p>
                    {showCodecInfo && (
                      <p className="mt-0.5 font-mono text-[10px] tracking-wider text-[var(--text-muted)]">
                        {activeTrack.codecSpec} · {activeTrack.loudnessSpec}
                      </p>
                    )}
                  </div>

                  <button
                    type="button"
                    tabIndex={open ? 0 : -1}
                    aria-label={t("player_like")}
                    aria-pressed={isLiked}
                    onClick={() => {
                      deck.triggerClick(isLiked ? 0.92 : 1.15);
                      navigator.vibrate?.(10);
                      setLikedIds((prev) => ({
                        ...prev,
                        [activeTrack.id]: !prev[activeTrack.id],
                      }));
                    }}
                    className="accent-transition active:scale-[0.9] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)]"
                  >
                    <Heart
                      className={`h-6 w-6 transition-colors ${
                        isLiked
                          ? "fill-[var(--accent-luminous)] text-[var(--accent-luminous)]"
                          : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                      }`}
                      aria-hidden="true"
                    />
                  </button>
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

              {/* Authentic Custom Player Transport Capsule */}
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
              />
            </div>
          </div>
        )}

        {isLyricsView && (
          <div className="flex min-h-0 flex-1 flex-col gap-3 px-4 pt-2 pb-1">
            <BetterLyricsPanel
              trackId={activeTrack.id}
              ttmlUrl={activeTrack.ttmlUrl}
              isUserTrack={activeTrack.isUserTrack}
              currentTimeSec={deck.currentTimeSec}
              isPlaying={deck.isPlaying}
              onSeek={deck.seekTo}
              fullHeight
            />

            {/* Compact Seekbar + Mini Transport inside Lyrics View */}
            <div className="glass-blur-only flex shrink-0 flex-col gap-2 rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/70 px-4 py-3">
              <StardustSeekbar
                currentTimeSec={deck.currentTimeSec}
                durationSec={deck.durationSec}
                isPlaying={deck.isPlaying}
                crossfadeEnabled={deck.crossfade}
                onSeek={deck.seekTo}
                onScrubClick={deck.triggerClick}
              />

              <div className="flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="font-sans truncate text-sm font-bold text-[var(--text-primary)]">
                    {activeTrack.title}
                  </p>
                  <p className="font-mono truncate text-[11px] text-[var(--text-muted)]">
                    {activeTrack.artist}
                  </p>
                </div>

                <div className="flex shrink-0 items-center gap-2">
                  <button
                    type="button"
                    aria-label={t("deck_prev")}
                    onClick={deck.prevTrack}
                    className="active:translate-y-[1px] flex h-9 w-9 cursor-pointer items-center justify-center rounded-[var(--radius-full)] bg-[var(--bg-transport-capsule)] text-[var(--text-primary)]"
                  >
                    <SkipBack className="h-4 w-4 fill-current" aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    aria-label={
                      deck.isPlaying ? t("deck_pause") : t("deck_play")
                    }
                    onClick={deck.togglePlay}
                    className="accent-transition active:scale-[0.94] flex h-10 w-10 cursor-pointer items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent-luminous)] text-[var(--player-base)]"
                  >
                    {deck.isLoading ? (
                      <Loader2
                        className="h-4 w-4 animate-spin"
                        aria-hidden="true"
                      />
                    ) : deck.isPlaying ? (
                      <Pause className="h-4 w-4 fill-current" aria-hidden="true" />
                    ) : (
                      <Play
                        className="h-4 w-4 translate-x-0.5 fill-current"
                        aria-hidden="true"
                      />
                    )}
                  </button>
                  <button
                    type="button"
                    aria-label={t("deck_next")}
                    onClick={deck.nextTrack}
                    className="active:translate-y-[1px] flex h-9 w-9 cursor-pointer items-center justify-center rounded-[var(--radius-full)] bg-[var(--bg-transport-capsule)] text-[var(--text-primary)]"
                  >
                    <SkipForward className="h-4 w-4 fill-current" aria-hidden="true" />
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}

        {isQueueView && (
          <div className="flex min-h-0 flex-1 flex-col gap-3 px-4 pt-2 pb-1">
            <div className="glass-blur-only flex min-h-0 flex-1 flex-col rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/75 p-4">
              <div className="relative z-20 mb-3 flex items-center justify-between gap-2 border-b border-[var(--border-hairline)] pb-3">
                <div className="flex items-center gap-2">
                  <span className="font-mono text-xs font-semibold tracking-[0.16em] text-[var(--text-primary)] uppercase">
                    {t("queue_heading")}
                  </span>
                  <span className="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
                    {String(deck.activeIndex + 1).padStart(2, "0")} /{" "}
                    {String(deck.tracks.length).padStart(2, "0")}
                  </span>
                </div>

                <div className="relative">
                  <button
                    type="button"
                    tabIndex={open ? 0 : -1}
                    aria-label={t("add_tracks_aria")}
                    onClick={() => {
                      deck.triggerClick(1.06);
                      setAddTipDismissed(true);
                      setAddTipVisible(false);
                      if (isSandboxFull) {
                        showNotice(t("sandbox_limit_notice"));
                      } else {
                        fileInputRef.current?.click();
                      }
                    }}
                    className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1 rounded-[var(--radius-full)] border px-3 py-1 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-colors ${
                      isSandboxFull
                        ? "border-[var(--border-hairline)] bg-[var(--bg-surface)]/70 text-[var(--text-muted)]"
                        : addTipVisible
                          ? "border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent-luminous)] shadow-[0_0_0_3px_var(--accent-soft)]"
                          : "border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
                    }`}
                  >
                    <Plus className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    <span>
                      {isSandboxFull
                        ? t("add_tracks_full")
                        : `${t("add_tracks_short")} ${deck.userTrackCount}/${deck.maxUserTracks}`}
                    </span>
                  </button>

                  {/* Mobile + Add Tracks coachmark tooltip */}
                  <div
                    role="region"
                    aria-label={t("add_tracks_coachmark_title")}
                    aria-hidden={!addTipVisible}
                    className={`accent-transition absolute right-0 top-full z-40 mt-2.5 w-64 origin-top-right transition-[opacity,transform] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                      addTipVisible
                        ? "pointer-events-auto translate-y-0 scale-100 opacity-100"
                        : "pointer-events-none -translate-y-1.5 scale-95 opacity-0"
                    }`}
                  >
                    <span
                      aria-hidden="true"
                      className="absolute -top-1.5 right-6 h-3 w-3 rotate-45 border-t border-l border-[var(--accent)] bg-[var(--bg-surface-elevated)]"
                    />
                    <div className="glass-blur-only relative flex items-start gap-2.5 rounded-[var(--radius-md)] border border-[var(--accent)] bg-[var(--bg-surface-elevated)] p-3 shadow-[0_14px_38px_-10px_var(--accent-glow),var(--shadow-deck)]">
                      <button
                        type="button"
                        tabIndex={addTipVisible ? 0 : -1}
                        onClick={() => {
                          deck.triggerClick(1.06);
                          setAddTipDismissed(true);
                          setAddTipVisible(false);
                          fileInputRef.current?.click();
                        }}
                        className="flex min-w-0 flex-1 cursor-pointer items-start gap-2.5 text-left"
                      >
                        <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent)] text-[var(--text-on-accent)]">
                          <Upload className="h-3.5 w-3.5" aria-hidden="true" />
                        </span>
                        <span className="min-w-0 flex-1 space-y-0.5">
                          <span className="block font-sans text-xs font-bold tracking-tight text-[var(--text-primary)]">
                            {t("add_tracks_coachmark_title")}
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
              </div>

              {sandboxNotice && (
                <p
                  role="status"
                  aria-live="polite"
                  className="mb-2.5 rounded-[var(--radius-sm)] border border-[var(--accent-border)] bg-[var(--bg-surface-elevated)] px-3 py-2 text-center font-sans text-xs text-[var(--text-primary)]"
                >
                  {sandboxNotice}
                </p>
              )}

              <div className="yds-no-scrollbar flex flex-1 flex-col gap-1.5 overflow-y-auto overscroll-contain">
                {deck.tracks.map((track, idx) => {
                  const isCurrent = idx === deck.activeIndex;
                  return (
                    <div
                      key={track.id}
                      className={`accent-transition flex w-full items-center gap-1.5 rounded-[var(--radius-md)] border pr-1.5 ${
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
                        className="active:translate-y-[1px] flex min-w-0 flex-1 cursor-pointer items-center gap-3 p-2.5 text-left"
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
                          <span className="flex shrink-0 items-center gap-1 font-mono text-[10px] tracking-wider text-[var(--accent-luminous)] uppercase">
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
                          tabIndex={open ? 0 : -1}
                          aria-label={t("queue_remove_track")}
                          onClick={() => deck.removeUserTrack(track.id)}
                          className="active:scale-[0.92] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-muted)] transition-colors hover:bg-[var(--bg-canvas)]/70 hover:text-[var(--text-primary)]"
                        >
                          <Trash2 className="h-4 w-4" aria-hidden="true" />
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        )}

        {/* Authentic Android Bottom Action Dock: Lyrics (left) | Up Next Queue (right) */}
        <div className="flex shrink-0 items-center justify-around px-10 pt-2 pb-[calc(1rem+env(safe-area-inset-bottom,0px))]">
          <button
            type="button"
            tabIndex={open ? 0 : -1}
            aria-label={t("player_dock_lyrics")}
            aria-pressed={isLyricsView}
            onClick={() => {
              deck.triggerClick(1.06);
              setActiveView((prev) => (prev === "lyrics" ? "player" : "lyrics"));
            }}
            className={`accent-transition active:translate-y-[1px] flex h-11 w-16 cursor-pointer items-center justify-center rounded-[var(--radius-full)] ${
              isLyricsView
                ? "bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
                : "text-[var(--text-secondary)] hover:bg-[var(--bg-transport-capsule)] hover:text-[var(--text-primary)]"
            }`}
          >
            <MessageSquareQuote className="h-5 w-5" aria-hidden="true" />
          </button>

          <button
            type="button"
            tabIndex={open ? 0 : -1}
            aria-label={t("player_dock_queue")}
            aria-pressed={isQueueView}
            onClick={() => {
              deck.triggerClick(1.06);
              setActiveView((prev) => (prev === "queue" ? "player" : "queue"));
            }}
            className={`accent-transition active:translate-y-[1px] flex h-11 w-16 cursor-pointer items-center justify-center rounded-[var(--radius-full)] ${
              isQueueView
                ? "bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
                : "text-[var(--text-secondary)] hover:bg-[var(--bg-transport-capsule)] hover:text-[var(--text-primary)]"
            }`}
          >
            <ListMusic className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>
      </div>
    </div>
  );
}
