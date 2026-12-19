/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useCallback, useEffect, useRef, useState } from "react";

interface TrackCanvasVideoProps {
  src: string;
  posterUrl?: string;
  playing?: boolean;
  running?: boolean;
  className?: string;
}

/**
 * Resource-disciplined looping muted Canvas video layer.
 * - Plays strictly when `playing === true` (audio playing), `running === true` (visible),
 *   tab is active (`!document.hidden`), and reduced motion is off.
 * - Immediately calls `video.pause()` when audio pauses, freezing cleanly on the current frame.
 * - Releases the underlying video decoder buffer on unmount.
 */
export function TrackCanvasVideo({
  src,
  posterUrl,
  playing = false,
  running = true,
  className = "h-full w-full object-cover object-center",
}: TrackCanvasVideoProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    setReady(false);
  }, [src]);

  const syncPlayback = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;

    // Some browsers ignore the JSX `muted` attribute before first play;
    // set the DOM properties imperatively so autoplay is allowed.
    video.muted = true;
    video.playsInline = true;

    const reducedMotion =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    if (playing && running && !document.hidden && !reducedMotion) {
      const playPromise = video.play();
      if (playPromise && typeof playPromise.catch === "function") {
        playPromise.catch(() => {
          // Autoplay may be deferred; poster/frozen frame remains cleanly visible
        });
      }
    } else {
      video.pause();
    }
  }, [playing, running]);

  useEffect(() => {
    const video = videoRef.current;
    syncPlayback();
    document.addEventListener("visibilitychange", syncPlayback);

    return () => {
      document.removeEventListener("visibilitychange", syncPlayback);
      video?.pause();
    };
  }, [syncPlayback, src]);

  // Release decoder memory explicitly on unmount
  useEffect(() => {
    const video = videoRef.current;
    return () => {
      if (!video) return;
      video.pause();
      video.removeAttribute("src");
      video.load();
    };
  }, []);

  const handleReady = () => {
    setReady(true);
    syncPlayback();
  };

  return (
    <video
      ref={videoRef}
      src={src}
      poster={posterUrl}
      muted
      loop
      playsInline
      preload={playing && running ? "auto" : "metadata"}
      aria-hidden="true"
      onLoadedData={handleReady}
      onCanPlay={handleReady}
      onError={() => setReady(false)}
      className={`${className} pointer-events-none select-none transition-opacity duration-500 ${
        ready ? "opacity-100" : "opacity-0"
      }`}
    />
  );
}
