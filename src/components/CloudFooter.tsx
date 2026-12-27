/*
 * Ariya Music — Cloud Footer
 * Adapted from the cloud footer visual composition with Ariya branding,
 * real verified routes/links, scroll-triggered stagger cascade, and lazy
 * viewport-aware cloud video playback to preserve 100/100 Performance.
 */

"use client";

import { useEffect, useRef, useState } from "react";
import { AriyaLogoMark } from "./ui/AriyaLogoMark";
import "./CloudFooter.css";

function step(n: number): React.CSSProperties {
  return { "--step": String(n) } as React.CSSProperties;
}

const PRODUCT_LINKS: ReadonlyArray<{
  label: string;
  href: string;
  external?: boolean;
}> = [
  { label: "Web Player", href: "https://web.ariyamusic.app/", external: true },
  {
    label: "Google Play",
    href: "https://play.google.com/store/apps/details?id=com.ariya.music",
    external: true,
  },
  {
    label: "Releases",
    href: "https://github.com/vickyhubhai/Ariya/releases/latest",
    external: true,
  },
];

const ARIYA_LINKS: ReadonlyArray<{
  label: string;
  href: string;
  external?: boolean;
}> = [
  { label: "About", href: "/about" },
  { label: "Privacy Policy", href: "/privacy" },
  { label: "Terms", href: "/terms" },
  {
    label: "Contact",
    href: "https://github.com/vickyhubhai/Ariya/issues",
    external: true,
  },
];

const SOCIAL_LINKS: ReadonlyArray<{ label: string; href: string }> = [
  { label: "GitHub", href: "https://github.com/vickyhubhai/Ariya" },
  { label: "Discord", href: "https://discord.gg/RxctvdG8zR" },
  { label: "Instagram", href: "https://www.instagram.com/iamvicky.root/" },
];

export default function CloudFooter() {
  const rootRef = useRef<HTMLElement>(null);
  const [entered, setEntered] = useState(false);
  const [videoReadyToLoad, setVideoReadyToLoad] = useState(false);

  // Trigger stagger entrance cascade & start loading cloud.mp4 only when near viewport
  useEffect(() => {
    const root = rootRef.current;
    if (!root) return;

    if (typeof IntersectionObserver === "undefined") {
      setEntered(true);
      setVideoReadyToLoad(true);
      return;
    }

    const loadObserver = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          setVideoReadyToLoad(true);
          loadObserver.disconnect();
        }
      },
      { rootMargin: "350px 0px" }
    );

    const enterObserver = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          setEntered(true);
          enterObserver.disconnect();
        }
      },
      { threshold: 0.15 }
    );

    loadObserver.observe(root);
    enterObserver.observe(root);

    return () => {
      loadObserver.disconnect();
      enterObserver.disconnect();
    };
  }, []);

  useEffect(() => {
    const root = rootRef.current;
    if (!root) return;

    const video = root.querySelector(".scene-video") as HTMLVideoElement | null;
    const scene = root.querySelector(".scene") as HTMLElement | null;
    if (!video) return;

    const motion = window.matchMedia("(prefers-reduced-motion: reduce)");
    const syncMotion = () => {
      video.defaultMuted = true;
      video.muted = true;
      video.playsInline = true;
      if (motion.matches) {
        video.pause();
      } else if (videoReadyToLoad) {
        void video.play().catch(() => {
          // Poster fallback remains cleanly visible if autoplay is blocked
        });
      }
    };
    motion.addEventListener("change", syncMotion);
    syncMotion();

    // Match the extended mobile sky to the current lighting in the video.
    const mobile = window.matchMedia("(max-width: 600px)");
    const sample = document.createElement("canvas");
    sample.width = 1;
    sample.height = 1;
    const brush = sample.getContext("2d", { willReadFrequently: true });
    function matchSky() {
      if (!mobile.matches || !brush || !video || video.readyState < 2) return;
      try {
        brush.drawImage(
          video,
          (video.videoWidth * 0.43) | 0,
          (video.videoHeight * 0.02) | 0,
          (video.videoWidth * 0.14) | 0,
          (video.videoHeight * 0.06) | 0,
          0,
          0,
          1,
          1
        );
        const [r, g, b] = brush.getImageData(0, 0, 1, 1).data;
        scene?.style.setProperty("--sky", `rgb(${r}, ${g}, ${b})`);
      } catch {
        /* The static blue fallback remains available. */
      }
    }
    video.addEventListener("loadeddata", matchSky);
    video.addEventListener("timeupdate", matchSky);
    mobile.addEventListener("change", matchSky);

    return () => {
      motion.removeEventListener("change", syncMotion);
      video.removeEventListener("loadeddata", matchSky);
      video.removeEventListener("timeupdate", matchSky);
      mobile.removeEventListener("change", matchSky);
    };
  }, [videoReadyToLoad]);

  return (
    <footer
      ref={rootRef}
      className={`cloud-footer${entered ? " is-visible" : ""}`}
      aria-label="Ariya Music footer"
    >
      <div className="scene" aria-hidden="true">
        <video
          className="scene-video"
          autoPlay={videoReadyToLoad}
          muted
          loop
          playsInline
          preload={videoReadyToLoad ? "auto" : "none"}
          poster="/assets/footer-cloud/cloud-poster.webp"
          tabIndex={-1}
        >
          {videoReadyToLoad && (
            <source src="/assets/footer-cloud/cloud.mp4" type="video/mp4" />
          )}
        </video>
      </div>
      <div className="footer-content">
        <div className="brand">
          <a
            className="brand-link enter"
            href="#top"
            aria-label="Ariya Music — back to top"
            style={step(0)}
          >
            <AriyaLogoMark className="brand-logo-mark" />
            <span className="brand-wordmark">Ariya</span>
          </a>
          <p className="description enter" style={step(1)}>
            Your music, one hybrid player.
            <br className="desktop-break" />
            Synced lyrics &amp; Dual-Deck crossfade.
          </p>
          <small className="copyright enter" style={step(2)}>
            © 2026 Ariya Music · GPL-3.0
          </small>
        </div>
        <nav className="footer-nav" aria-label="Footer navigation">
          <section aria-labelledby="cloud-product-heading">
            <h2 className="enter" id="cloud-product-heading" style={step(3)}>
              Product
            </h2>
            <ul>
              {PRODUCT_LINKS.map((item, idx) => (
                <li key={item.label} className="enter" style={step(4 + idx)}>
                  <a
                    href={item.href}
                    {...(item.external
                      ? { target: "_blank", rel: "noopener noreferrer" }
                      : {})}
                  >
                    {item.label}
                  </a>
                </li>
              ))}
            </ul>
          </section>
          <section aria-labelledby="cloud-ariya-heading">
            <h2 className="enter" id="cloud-ariya-heading" style={step(5)}>
              Ariya
            </h2>
            <ul>
              {ARIYA_LINKS.map((item, idx) => (
                <li key={item.label} className="enter" style={step(6 + idx)}>
                  <a
                    href={item.href}
                    {...(item.external
                      ? { target: "_blank", rel: "noopener noreferrer" }
                      : {})}
                  >
                    {item.label}
                  </a>
                </li>
              ))}
            </ul>
          </section>
          <section aria-labelledby="cloud-social-heading">
            <h2 className="enter" id="cloud-social-heading" style={step(7)}>
              Social
            </h2>
            <ul>
              {SOCIAL_LINKS.map((item, idx) => (
                <li key={item.label} className="enter" style={step(8 + idx)}>
                  <a
                    href={item.href}
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    {item.label}
                  </a>
                </li>
              ))}
            </ul>
          </section>
        </nav>
      </div>
    </footer>
  );
}
