/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Keyboard Shortcuts Help Modal ported from OpenTune web (ShortcutsHelp.tsx).
 */

import { Keyboard, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useEffect } from "react";
import { createPortal } from "react-dom";
import {
  modalBackdropVariants,
  modalPanelVariants,
} from "../../motion/motionSystem";

interface KeyboardShortcutsModalProps {
  open: boolean;
  onClose: () => void;
}

const SHORTCUT_ITEMS: ReadonlyArray<{ keys: string[]; action: string }> = [
  { keys: ["Space"], action: "Play / Pause" },
  { keys: ["←", "→"], action: "Seek ±10 seconds" },
  { keys: ["Shift", "← / →"], action: "Previous / Next track" },
  { keys: ["↑", "↓"], action: "Volume up / down" },
  { keys: ["M"], action: "Mute / Unmute" },
  { keys: ["S"], action: "Toggle Shuffle" },
  { keys: ["R"], action: "Toggle Repeat" },
  { keys: ["L"], action: "Switch Lyrics / Queue" },
  { keys: ["?"], action: "Show / Hide shortcuts" },
];

export function KeyboardShortcutsModal({
  open,
  onClose,
}: KeyboardShortcutsModalProps) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose, open]);

  if (typeof document === "undefined") return null;

  return createPortal(
    <AnimatePresence>
      {open && (
        <motion.div
          role="dialog"
          aria-modal="true"
          aria-label="Keyboard Shortcuts"
          variants={modalBackdropVariants}
          initial="hidden"
          animate="visible"
          exit="exit"
          className="glass-blurred fixed inset-0 z-[80] flex items-center justify-center p-4"
          onClick={onClose}
        >
          <motion.div
            variants={modalPanelVariants}
            initial="hidden"
            animate="visible"
            exit="exit"
            className="glass-frosted w-full max-w-md rounded-[var(--radius-segment-outer)] border p-6"
            onClick={(e) => e.stopPropagation()}
          >
        <div className="mb-4 flex items-center justify-between border-b border-[var(--border-hairline)] pb-3">
          <div className="flex items-center gap-2">
            <Keyboard className="h-4 w-4 text-[var(--accent)]" aria-hidden="true" />
            <h2 className="font-sans text-base font-bold text-[var(--text-primary)]">
              Keyboard Shortcuts
            </h2>
          </div>
          <button
            type="button"
            aria-label="Close keyboard shortcuts"
            onClick={onClose}
            className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <ul className="space-y-2.5">
          {SHORTCUT_ITEMS.map((item) => (
            <li
              key={item.action}
              className="flex items-center justify-between gap-4 border-b border-[var(--border-hairline)]/50 pb-2 last:border-b-0 last:pb-0"
            >
              <span className="font-sans text-sm text-[var(--text-secondary)]">
                {item.action}
              </span>
              <span className="flex items-center gap-1">
                {item.keys.map((k) => (
                  <kbd
                    key={k}
                    className="rounded-md border border-[var(--border-strong)] bg-[var(--bg-canvas)] px-2 py-0.5 font-mono text-[11px] font-semibold text-[var(--text-primary)]"
                  >
                    {k}
                  </kbd>
                ))}
              </span>
            </li>
          ))}
        </ul>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>,
    document.body
  );
}
