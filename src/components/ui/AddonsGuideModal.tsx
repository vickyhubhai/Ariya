/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Interactive HTTP Audio Add-ons Guide & Testing Checklist ported from OpenTune (site/addons/index.html).
 */

import { Check, CheckSquare, Copy, Plug, Square, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import {
  modalBackdropVariants,
  modalPanelVariants,
} from "../../motion/motionSystem";

interface AddonsGuideModalProps {
  open: boolean;
  onClose: () => void;
}

const CHECKLIST_STORAGE_KEY = "ariya_addon_checklist_v1";

const ENDPOINT_SNIPPETS: ReadonlyArray<{
  id: string;
  title: string;
  code: string;
}> = [
  {
    id: "manifest",
    title: "GET /manifest.json",
    code: `{
  "id": "ariya-lossless-example",
  "name": "Lossless Source",
  "version": "1.0.0",
  "formats": ["flac", "opus"],
  "endpoints": { "search": "/search", "stream": "/stream/{id}" }
}`,
  },
  {
    id: "search",
    title: "GET /search?q=artist+title",
    code: `{
  "results": [
    { "id": "trk_101", "title": "Song Title", "artist": "Artist", "durationSec": 214, "format": "flac", "bitDepth": 24, "sampleRate": 48000 }
  ]
}`,
  },
  {
    id: "stream",
    title: "GET /stream/{id} (Range & CORS)",
    code: `HTTP/1.1 206 Partial Content
Access-Control-Allow-Origin: *
Accept-Ranges: bytes
Content-Type: audio/flac`,
  },
];

const CHECKLIST_ITEMS: ReadonlyArray<{ id: string; label: string }> = [
  { id: "manifest", label: "Returns valid JSON at GET /manifest.json over HTTPS" },
  { id: "search", label: "Matches title, performer, and duration in GET /search" },
  { id: "cors", label: "Sends Access-Control-Allow-Origin headers for browser playback" },
  { id: "range", label: "Supports HTTP Range (206 Partial Content) for instant seeking" },
  { id: "streaminfo", label: "Serves unencrypted FLAC / AAC with valid header metadata" },
];

export function AddonsGuideModal({ open, onClose }: AddonsGuideModalProps) {
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [checked, setChecked] = useState<Record<string, boolean>>(() => {
    try {
      const raw = localStorage.getItem(CHECKLIST_STORAGE_KEY);
      return raw ? (JSON.parse(raw) as Record<string, boolean>) : {};
    } catch {
      return {};
    }
  });

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose, open]);

  const toggleCheck = (id: string) => {
    setChecked((prev) => {
      const next = { ...prev, [id]: !prev[id] };
      try {
        localStorage.setItem(CHECKLIST_STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage errors
      }
      return next;
    });
  };

  const copyCode = async (id: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedId(id);
      window.setTimeout(() => setCopiedId((cur) => (cur === id ? null : cur)), 1600);
    } catch {
      // Clipboard unavailable
    }
  };

  if (typeof document === "undefined") return null;

  const doneCount = CHECKLIST_ITEMS.filter((i) => checked[i.id]).length;

  return createPortal(
    <AnimatePresence>
      {open && (
        <motion.div
          role="dialog"
          aria-modal="true"
          aria-label="Audio Add-ons Specification"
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
            className="glass-frosted yds-no-scrollbar max-h-[86vh] w-full max-w-2xl overflow-y-auto rounded-[var(--radius-segment-outer)] border p-6"
            onClick={(e) => e.stopPropagation()}
          >
        <div className="mb-4 flex items-center justify-between border-b border-[var(--border-hairline)] pb-3">
          <div className="flex items-center gap-2.5">
            <Plug className="h-4 w-4 text-[var(--accent)]" aria-hidden="true" />
            <h2 className="font-sans text-lg font-bold text-[var(--text-primary)]">
              Audio Add-ons Specification
            </h2>
          </div>
          <button
            type="button"
            aria-label="Close Audio Add-ons guide"
            onClick={onClose}
            className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <p className="mb-5 font-sans text-sm leading-relaxed text-[var(--text-secondary)]">
          Ariya supports modular HTTPS audio add-ons for lossless FLAC resolution.
          Audio streams stay directly on the listener&apos;s connection with zero hosted proxy.
        </p>

        <div className="space-y-4">
          {ENDPOINT_SNIPPETS.map((snippet) => (
            <div
              key={snippet.id}
              className="overflow-hidden rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]"
            >
              <div className="flex items-center justify-between border-b border-[var(--border-hairline)] px-3.5 py-2">
                <span className="font-mono text-xs font-semibold text-[var(--accent-luminous)]">
                  {snippet.title}
                </span>
                <button
                  type="button"
                  onClick={() => void copyCode(snippet.id, snippet.code)}
                  className="inline-flex cursor-pointer items-center gap-1 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-2.5 py-0.5 font-mono text-[10px] text-[var(--text-secondary)] hover:border-[var(--accent-border)] hover:text-[var(--text-primary)]"
                >
                  {copiedId === snippet.id ? (
                    <>
                      <Check className="h-3 w-3 text-[var(--accent)]" />
                      <span>Copied</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-3 w-3" />
                      <span>Copy</span>
                    </>
                  )}
                </button>
              </div>
              <pre className="overflow-x-auto p-3.5 font-mono text-[11px] leading-relaxed text-[var(--text-secondary)]">
                <code>{snippet.code}</code>
              </pre>
            </div>
          ))}
        </div>

        {/* Persistent 5-item verification checklist */}
        <div className="mt-6 rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-surface)]/80 p-4">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="font-mono text-xs font-semibold tracking-wider text-[var(--text-primary)] uppercase">
              Add-on Verification Checklist
            </h3>
            <span className="font-mono text-[11px] tabular-nums text-[var(--accent-luminous)]">
              {doneCount} / {CHECKLIST_ITEMS.length}
            </span>
          </div>
          <ul className="space-y-2">
            {CHECKLIST_ITEMS.map((item) => {
              const isChecked = Boolean(checked[item.id]);
              return (
                <li key={item.id}>
                  <button
                    type="button"
                    onClick={() => toggleCheck(item.id)}
                    className="flex w-full cursor-pointer items-start gap-2.5 text-left font-sans text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                  >
                    {isChecked ? (
                      <CheckSquare className="mt-0.5 h-4 w-4 shrink-0 text-[var(--accent)]" />
                    ) : (
                      <Square className="mt-0.5 h-4 w-4 shrink-0 text-[var(--text-muted)]" />
                    )}
                    <span className={isChecked ? "line-through opacity-75" : ""}>
                      {item.label}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>,
    document.body
  );
}
