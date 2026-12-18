/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Fine-pointer desktop cursor dot + trailing ring inspired by OpenTune web.
 * Only activates when `(hover: hover) and (pointer: fine)` and reduced motion is off.
 */

import { useEffect, useRef } from "react";

export function CustomCursor() {
  const dotRef = useRef<HTMLDivElement | null>(null);
  const ringRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const fine = window.matchMedia("(hover: hover) and (pointer: fine)").matches;
    const dot = dotRef.current;
    const ring = ringRef.current;
    if (reduce || !fine || !dot || !ring) return;

    document.documentElement.classList.add("ariya-fx-cursor");

    let mx = -100;
    let my = -100;
    let rx = -100;
    let ry = -100;
    let scale = 1;
    let targetScale = 1;
    let shown = false;
    let hovering = false;
    let pressed = false;
    let rafId = 0;

    const onMove = (e: PointerEvent) => {
      if (e.pointerType !== "mouse" && e.pointerType !== "pen") return;
      mx = e.clientX;
      my = e.clientY;
      if (!shown) {
        shown = true;
        rx = mx;
        ry = my;
        dot.style.opacity = "1";
        ring.style.opacity = "1";
      }
      dot.style.transform = `translate3d(${mx}px, ${my}px, 0)`;
    };

    const onOver = (e: PointerEvent) => {
      const target = e.target as HTMLElement | null;
      hovering = Boolean(
        target?.closest(
          'a, button, summary, [role="button"], [role="radio"], [role="switch"], input[type="range"]'
        )
      );
      if (!pressed) targetScale = hovering ? 1.65 : 1;
    };

    const onDown = () => {
      pressed = true;
      targetScale = 0.8;
    };

    const onUp = () => {
      pressed = false;
      targetScale = hovering ? 1.65 : 1;
    };

    const onLeave = () => {
      shown = false;
      dot.style.opacity = "0";
      ring.style.opacity = "0";
    };

    const tick = () => {
      if (!document.hidden && shown) {
        rx += (mx - rx) * 0.16;
        ry += (my - ry) * 0.16;
        scale += (targetScale - scale) * 0.22;
        ring.style.transform = `translate3d(${rx}px, ${ry}px, 0) scale(${scale.toFixed(3)})`;
        ring.style.background =
          scale > 1.3 ? "var(--accent-soft)" : "transparent";
        ring.style.borderColor =
          scale > 1.3 ? "var(--accent)" : "var(--accent-border)";
      }
      rafId = window.requestAnimationFrame(tick);
    };

    document.addEventListener("pointermove", onMove, { passive: true });
    document.addEventListener("pointerover", onOver, { passive: true });
    document.addEventListener("pointerdown", onDown, { passive: true });
    document.addEventListener("pointerup", onUp, { passive: true });
    document.documentElement.addEventListener("pointerleave", onLeave);
    rafId = window.requestAnimationFrame(tick);

    return () => {
      document.documentElement.classList.remove("ariya-fx-cursor");
      window.cancelAnimationFrame(rafId);
      document.removeEventListener("pointermove", onMove);
      document.removeEventListener("pointerover", onOver);
      document.removeEventListener("pointerdown", onDown);
      document.removeEventListener("pointerup", onUp);
      document.documentElement.removeEventListener("pointerleave", onLeave);
    };
  }, []);

  return (
    <>
      <div
        ref={dotRef}
        aria-hidden="true"
        className="pointer-events-none fixed top-0 left-0 z-[120] -mt-[3px] -ml-[3px] h-1.5 w-1.5 rounded-full bg-[var(--accent-luminous)] opacity-0 transition-opacity duration-150"
      />
      <div
        ref={ringRef}
        aria-hidden="true"
        className="pointer-events-none fixed top-0 left-0 z-[119] -mt-4 -ml-4 h-8 w-8 rounded-full border border-[var(--accent-border)] opacity-0 transition-opacity duration-200"
      />
    </>
  );
}
