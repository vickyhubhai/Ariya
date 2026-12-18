/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Interactive 3D perspective tilt + specular sheen engine inspired by OpenTune web (player3d.js).
 * Sleeps when offscreen or tab is hidden, mouse/pen only, respects prefers-reduced-motion.
 */

import { useEffect, type RefObject } from "react";

interface UseTilt3dOptions {
  maxDeg?: number;
  sheenRef?: RefObject<HTMLElement | null>;
}

export function useTilt3d(
  targetRef: RefObject<HTMLElement | null>,
  { maxDeg = 10, sheenRef }: UseTilt3dOptions = {}
): void {
  useEffect(() => {
    const el = targetRef.current;
    if (!el || typeof window === "undefined") return;

    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const fine = window.matchMedia("(hover: hover) and (pointer: fine)").matches;
    if (reduce || !fine) return;

    let tx = 0;
    let ty = 0;
    let cx = 0;
    let cy = 0;
    let rafId = 0;
    let away = false;

    const frame = () => {
      cx += (tx - cx) * 0.085;
      cy += (ty - cy) * 0.085;
      if (Math.abs(tx - cx) <= 0.01 && Math.abs(ty - cy) <= 0.01) {
        cx = tx;
        cy = ty;
      }

      el.style.transform = `perspective(900px) rotateX(${cy.toFixed(2)}deg) rotateY(${cx.toFixed(2)}deg)`;

      const sheen = sheenRef?.current;
      if (sheen) {
        const rect = el.getBoundingClientRect();
        const lx = (cx * 0.004 * rect.width).toFixed(1);
        const ly = (cy * 0.004 * rect.height).toFixed(1);
        sheen.style.transform = `translate3d(${-Number(lx)}px, ${ly}px, 0)`;
        sheen.style.opacity = String(
          Math.min(0.65, (Math.hypot(cx, cy) / maxDeg) * 0.55)
        );
      }

      if (cx !== tx || cy !== ty) {
        rafId = window.requestAnimationFrame(frame);
      } else {
        rafId = 0;
      }
    };

    const kick = () => {
      if (away || document.hidden) return;
      if (!rafId) rafId = window.requestAnimationFrame(frame);
    };

    const sleep = () => {
      if (rafId) {
        window.cancelAnimationFrame(rafId);
        rafId = 0;
      }
    };

    const onMove = (e: PointerEvent) => {
      if (e.pointerType === "touch") return;
      const r = el.getBoundingClientRect();
      if (!r.width || !r.height) return;
      const nx = Math.max(-1.1, Math.min(1.1, ((e.clientX - r.left) / r.width - 0.5) * 2));
      const ny = Math.max(-1.1, Math.min(1.1, ((e.clientY - r.top) / r.height - 0.5) * 2));
      tx = nx * maxDeg;
      ty = -ny * maxDeg;
      kick();
    };

    const onLeave = () => {
      tx = 0;
      ty = 0;
      kick();
    };

    el.addEventListener("pointermove", onMove, { passive: true });
    el.addEventListener("pointerleave", onLeave);

    const observer =
      typeof IntersectionObserver !== "undefined"
        ? new IntersectionObserver(
            (entries) => {
              away = !entries[0]?.isIntersecting;
              if (away) {
                tx = 0;
                ty = 0;
                sleep();
              } else {
                kick();
              }
            },
            { threshold: 0 }
          )
        : null;
    observer?.observe(el);

    const onVisibility = () => {
      if (document.hidden) sleep();
      else kick();
    };
    document.addEventListener("visibilitychange", onVisibility);

    return () => {
      sleep();
      el.style.transform = "";
      el.removeEventListener("pointermove", onMove);
      el.removeEventListener("pointerleave", onLeave);
      observer?.disconnect();
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, [maxDeg, sheenRef, targetRef]);
}
