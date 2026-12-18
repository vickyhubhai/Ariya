/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { MoreVertical, SlidersHorizontal, X } from "lucide-react";
import { useCallback, useEffect, useId, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { t, type LocaleKey } from "../../locales/i18n";
import { GooFilterDefs, GooSwitchIndicator } from "./GooSwitch";
import type {
  PlayerCustomizationState,
  PlayerLook,
} from "./PlayerCustomizationTypes";

const COACHMARK_SYNC_EVENT = "ariya-style-coachmark-dismissed";
let sessionCoachmarkDismissed = false;

type BooleanCustomizationKey = Exclude<keyof PlayerCustomizationState, "playerLook">;

const LOOK_OPTIONS: ReadonlyArray<{ id: PlayerLook; label: string }> = [
  { id: "classic", label: "Classic" },
  { id: "vinyl", label: "Vinyl" },
  { id: "cassette", label: "Cassette" },
  { id: "halo", label: "Halo" },
  { id: "polaroid", label: "Polaroid" },
  { id: "minimal", label: "Minimal" },
];

function markCoachmarkSeen(): void {
  sessionCoachmarkDismissed = true;
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event(COACHMARK_SYNC_EVENT));
  }
}

interface PlayerStyleMenuProps {
  customization: PlayerCustomizationState;
  onToggle: (key: BooleanCustomizationKey) => void;
  onSelectLook?: (look: PlayerLook) => void;
  onInteract?: () => void;
  coachmarkReady?: boolean;
  stepLabel?: string;
  onOpenChange?: (open: boolean) => void;
  onCoachmarkDismiss?: () => void;
}

interface ToggleRowConfig {
  key: BooleanCustomizationKey;
  titleKey: LocaleKey;
  subtitleOnKey: LocaleKey;
  subtitleOffKey: LocaleKey;
}

const TOGGLE_ROWS: readonly ToggleRowConfig[] = [
  {
    key: "isBlurBackgroundEnabled",
    titleKey: "custom_theme_title",
    subtitleOnKey: "custom_theme_blur_desc",
    subtitleOffKey: "custom_theme_gradient_desc",
  },
  {
    key: "isLiveBackgroundEnabled",
    titleKey: "custom_live_bg_title",
    subtitleOnKey: "custom_live_bg_desc",
    subtitleOffKey: "custom_live_bg_desc",
  },
  {
    key: "isCanvasEnabled",
    titleKey: "custom_canvas_title",
    subtitleOnKey: "custom_canvas_on_desc",
    subtitleOffKey: "custom_canvas_off_desc",
  },
  {
    key: "isImmersiveEnabled",
    titleKey: "custom_immersive_title",
    subtitleOnKey: "custom_immersive_on_desc",
    subtitleOffKey: "custom_immersive_off_desc",
  },
  {
    key: "showCodecInfo",
    titleKey: "custom_codec_title",
    subtitleOnKey: "custom_codec_desc",
    subtitleOffKey: "custom_codec_desc",
  },
  {
    key: "isAlbumCoverGlowEnabled",
    titleKey: "custom_glow_title",
    subtitleOnKey: "custom_glow_desc",
    subtitleOffKey: "custom_glow_desc",
  },
  {
    key: "showInlineLyrics",
    titleKey: "custom_inline_lyrics_title",
    subtitleOnKey: "custom_inline_lyrics_desc",
    subtitleOffKey: "custom_inline_lyrics_desc",
  },
];

function getVerticalSegClass(idx: number, total: number): string {
  if (total <= 1) return "yds-seg-outer";
  if (idx === 0) return "yds-seg-top";
  if (idx === total - 1) return "yds-seg-bottom";
  return "yds-seg-mid";
}

/**
 * Authentic web port of Ariya's CustomizationMenuContent.kt:
 * ⋮ button opening a YDS 2.2 segmented 6-toggle menu with Elastic GooSwitch toggles.
 * - Mobile (< lg): smooth slide-up Bottom Sheet with soft accent-tinted surface.
 * - Desktop (lg+): smooth scale+fade popover with soft accent-tinted surface.
 */
export function PlayerStyleMenu({
  customization,
  onToggle,
  onSelectLook,
  onInteract,
  coachmarkReady = false,
  stepLabel,
  onOpenChange,
  onCoachmarkDismiss,
}: PlayerStyleMenuProps) {
  const [open, setOpen] = useState(false);
  const [coachmarkSeen, setCoachmarkSeen] = useState<boolean>(
    () => sessionCoachmarkDismissed
  );
  const [coachmarkVisible, setCoachmarkVisible] = useState(false);
  const rootRef = useRef<HTMLDivElement | null>(null);
  const mobileSheetRef = useRef<HTMLDivElement | null>(null);
  const rawId = useId();
  const safeId = rawId.replace(/[^a-zA-Z0-9_-]/g, "");
  const desktopFilterId = `ariya-goo-desktop-${safeId}`;
  const mobileFilterId = `ariya-goo-mobile-${safeId}`;

  useEffect(() => {
    onOpenChange?.(open);
  }, [onOpenChange, open]);

  const dismissCoachmark = useCallback(() => {
    setCoachmarkVisible(false);
    setCoachmarkSeen(true);
    markCoachmarkSeen();
    onCoachmarkDismiss?.();
  }, [onCoachmarkDismiss]);

  // Keep Desktop and Mobile PlayerStyleMenu instances in sync once the tip is seen
  useEffect(() => {
    const onSync = () => {
      setCoachmarkVisible(false);
      setCoachmarkSeen(true);
      onCoachmarkDismiss?.();
    };
    window.addEventListener(COACHMARK_SYNC_EVENT, onSync);
    return () => window.removeEventListener(COACHMARK_SYNC_EVENT, onSync);
  }, [onCoachmarkDismiss]);

  // Reveal coachmark smoothly once the player becomes visible for first-time visitors
  useEffect(() => {
    if (coachmarkSeen || open || !coachmarkReady) {
      setCoachmarkVisible(false);
      return;
    }
    const timer = window.setTimeout(() => {
      setCoachmarkVisible(true);
    }, 450);
    return () => window.clearTimeout(timer);
  }, [coachmarkReady, coachmarkSeen, open]);

  useEffect(() => {
    if (!open) return;

    const handlePointerDown = (e: MouseEvent) => {
      const target = e.target as Node;
      const inRoot = rootRef.current?.contains(target) ?? false;
      const inMobileSheet = mobileSheetRef.current?.contains(target) ?? false;
      if (!inRoot && !inMobileSheet) {
        setOpen(false);
      }
    };

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.stopPropagation();
        setOpen(false);
      }
    };

    window.addEventListener("mousedown", handlePointerDown);
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.removeEventListener("mousedown", handlePointerDown);
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [open]);

  const handleToggleRow = (key: BooleanCustomizationKey) => {
    onInteract?.();
    navigator.vibrate?.(10);
    onToggle(key);
  };

  const renderToggleList = (filterId: string) => (
    <>
      {onSelectLook && (
        <div className="mb-3 rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-custom-sheet-row)] p-2.5">
          <p className="mb-2 px-0.5 font-mono text-[10px] tracking-wider text-[var(--text-muted)] uppercase">
            Now Playing Layout
          </p>
          <div className="grid grid-cols-3 gap-1.5">
            {LOOK_OPTIONS.map((opt) => {
              const active = customization.playerLook === opt.id;
              return (
                <button
                  key={opt.id}
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    onInteract?.();
                    onSelectLook(opt.id);
                  }}
                  className={`cursor-pointer rounded-full border px-2 py-1 font-mono text-[10px] transition-colors ${
                    active
                      ? "border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)]"
                      : "border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  {opt.label}
                </button>
              );
            })}
          </div>
        </div>
      )}

      <div className="yds-segment-stack">
        {TOGGLE_ROWS.map((row, idx) => {
          const checked = Boolean(customization[row.key]);
          const subtitleKey = checked ? row.subtitleOnKey : row.subtitleOffKey;

          return (
            <button
              key={row.key}
              type="button"
              role="switch"
              aria-checked={checked}
              onClick={(e) => {
                e.stopPropagation();
                handleToggleRow(row.key);
              }}
              className={`accent-transition active:scale-[0.98] flex w-full cursor-pointer items-center justify-between gap-3 border px-3.5 py-2.5 text-left ${getVerticalSegClass(
                idx,
                TOGGLE_ROWS.length
              )} ${
                checked
                  ? "border-[var(--accent-border)] bg-[var(--bg-custom-sheet-row-active)]"
                  : "border-[var(--border-hairline)] bg-[var(--bg-custom-sheet-row)] hover:border-[var(--border-strong)]"
              }`}
            >
              <div className="min-w-0 flex-1">
                <p className="font-sans text-[13px] font-bold leading-snug text-[var(--text-primary)]">
                  {t(row.titleKey)}
                </p>
                <p className="font-sans text-[11px] leading-snug text-[var(--text-secondary)]">
                  {t(subtitleKey)}
                </p>
              </div>

              <GooSwitchIndicator checked={checked} filterId={filterId} />
            </button>
          );
        })}
      </div>

      <p className="px-1.5 pt-2.5 font-sans text-[11px] leading-snug text-[var(--text-muted)]">
        {t("custom_more_coming")}
      </p>
    </>
  );

  const mobileBottomSheet =
    typeof document !== "undefined"
      ? createPortal(
          <div
            aria-hidden={!open}
            className={`fixed inset-0 z-[60] lg:hidden transition-opacity duration-300 ${
              open
                ? "pointer-events-auto opacity-100"
                : "pointer-events-none opacity-0"
            }`}
          >
            {/* Clickable dimmed scrim */}
            <div
              onClick={() => setOpen(false)}
              className="absolute inset-0 bg-[var(--bg-sheet-backdrop)]"
            />

            {/* Floating Popup Card Sheet (side margins + all 4 corners rounded + upward slide) */}
            <div
              ref={mobileSheetRef}
              role="dialog"
              aria-modal={open}
              aria-label={t("custom_heading")}
              onClick={(e) => e.stopPropagation()}
              className={`yds-no-scrollbar accent-transition absolute inset-x-3 bottom-[calc(0.85rem+env(safe-area-inset-bottom,0px))] max-h-[78vh] overflow-y-auto overscroll-contain rounded-[var(--radius-artwork)] border border-[var(--border-custom-sheet)] bg-[var(--bg-custom-sheet)] px-4 pt-3 pb-4 shadow-[var(--shadow-deck)] transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                open
                  ? "translate-y-0 opacity-100"
                  : "translate-y-[115%] opacity-0"
              }`}
            >
              <GooFilterDefs id={mobileFilterId} />

              {/* Bottom sheet grab indicator */}
              <div className="mb-3 flex justify-center">
                <span
                  aria-hidden="true"
                  className="h-1 w-10 rounded-[var(--radius-full)] bg-[var(--border-strong)]"
                />
              </div>

              <p className="px-1 pb-3 font-sans text-base font-bold tracking-tight text-[var(--text-primary)]">
                {t("custom_heading")}
              </p>

              {renderToggleList(mobileFilterId)}
            </div>
          </div>,
          document.body
        )
      : null;

  const showTip = coachmarkVisible && !open && !coachmarkSeen;

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        aria-label={t("custom_menu_label")}
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={(e) => {
          e.stopPropagation();
          onInteract?.();
          if (!coachmarkSeen) dismissCoachmark();
          setOpen((prev) => !prev);
        }}
        className={`accent-transition active:scale-[0.96] flex h-9 w-9 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border ${
          open
            ? "border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--text-primary)]"
            : showTip
              ? "border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent-luminous)] shadow-[0_0_0_3px_var(--accent-soft)]"
              : "border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
        }`}
      >
        <MoreVertical className="h-4 w-4" aria-hidden="true" />
      </button>

      {/* First-visit anchored micro-onboarding coachmark pointing to ⋮ */}
      <div
        role="region"
        aria-label={t("custom_coachmark_title")}
        aria-hidden={!showTip}
        className={`accent-transition absolute right-0 top-full z-40 mt-3 w-64 origin-top-right transition-[opacity,transform] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
          showTip
            ? "pointer-events-auto translate-y-0 scale-100 opacity-100"
            : "pointer-events-none -translate-y-1.5 scale-95 opacity-0"
        }`}
      >
        {/* Caret pointing directly to the ⋮ button */}
        <span
          aria-hidden="true"
          className="absolute -top-1.5 right-3.5 h-3 w-3 rotate-45 border-t border-l border-[var(--accent)] bg-[var(--bg-surface-elevated)]"
        />

        <div className="relative flex items-start gap-2.5 rounded-[var(--radius-md)] border border-[var(--accent)] bg-[var(--bg-surface-elevated)] p-3.5 shadow-[0_14px_38px_-10px_var(--accent-glow),var(--shadow-deck)]">
          <button
            type="button"
            tabIndex={showTip ? 0 : -1}
            onClick={(e) => {
              e.stopPropagation();
              onInteract?.();
              dismissCoachmark();
              setOpen(true);
            }}
            className="flex min-w-0 flex-1 cursor-pointer items-start gap-2.5 text-left"
          >
            <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent)] text-[var(--text-on-accent)]">
              <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
            </span>
            <span className="min-w-0 flex-1 space-y-0.5">
              <span className="flex items-center gap-2">
                <span className="font-sans text-xs font-bold tracking-tight text-[var(--text-primary)]">
                  {t("custom_coachmark_title")}
                </span>
                {stepLabel && (
                  <span className="font-mono text-[10px] tabular-nums text-[var(--accent-luminous)]">
                    {stepLabel}
                  </span>
                )}
              </span>
              <span className="block font-sans text-[11px] leading-snug text-[var(--text-secondary)]">
                {t("custom_coachmark_desc")}
              </span>
            </span>
          </button>

          <button
            type="button"
            tabIndex={showTip ? 0 : -1}
            aria-label={t("custom_coachmark_dismiss")}
            onClick={(e) => {
              e.stopPropagation();
              onInteract?.();
              dismissCoachmark();
            }}
            className="active:scale-[0.9] flex h-6 w-6 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-muted)] transition-colors hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          >
            <X className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        </div>
      </div>

      {/* Desktop (lg+): smooth scale+fade popover with soft accent-tinted surface */}
      <div
        role="dialog"
        aria-hidden={!open}
        aria-label={t("custom_heading")}
        className={`yds-no-scrollbar accent-transition absolute right-0 z-40 mt-2 hidden max-h-[75vh] w-[22rem] origin-top-right overflow-y-auto overscroll-contain rounded-[var(--radius-segment-outer)] border border-[var(--border-custom-sheet)] bg-[var(--bg-custom-sheet)] p-3.5 shadow-[var(--shadow-deck)] transition-[opacity,transform] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)] lg:block ${
          open
            ? "pointer-events-auto translate-y-0 scale-100 opacity-100"
            : "pointer-events-none -translate-y-1.5 scale-95 opacity-0"
        }`}
      >
        <GooFilterDefs id={desktopFilterId} />

        <p className="px-1 pb-3 font-sans text-base font-bold tracking-tight text-[var(--text-primary)]">
          {t("custom_heading")}
        </p>

        {renderToggleList(desktopFilterId)}
      </div>

      {mobileBottomSheet}
    </div>
  );
}
