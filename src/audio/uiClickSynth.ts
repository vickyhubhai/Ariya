/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

let clickContext: AudioContext | null = null;

/**
 * Tactile Doto UI micro-click synthesizer (subtle, zero-latency hardware feel).
 */
export function playTactileClick(enabled: boolean, pitchMultiplier = 1): void {
  if (!enabled || typeof window === "undefined") return;
  try {
    const AudioCtx =
      window.AudioContext ||
      (window as unknown as { webkitAudioContext: typeof AudioContext })
        .webkitAudioContext;
    if (!AudioCtx) return;

    if (!clickContext) {
      clickContext = new AudioCtx();
    }
    if (clickContext.state === "suspended") {
      void clickContext.resume();
    }

    const now = clickContext.currentTime;
    const osc = clickContext.createOscillator();
    const filter = clickContext.createBiquadFilter();
    const gain = clickContext.createGain();

    osc.type = "triangle";
    osc.frequency.setValueAtTime(1450 * pitchMultiplier, now);
    osc.frequency.exponentialRampToValueAtTime(340 * pitchMultiplier, now + 0.022);

    filter.type = "bandpass";
    filter.frequency.value = 1800 * pitchMultiplier;
    filter.Q.value = 1.4;

    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.linearRampToValueAtTime(0.045, now + 0.003);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.024);

    osc.connect(filter);
    filter.connect(gain);
    gain.connect(clickContext.destination);

    osc.start(now);
    osc.stop(now + 0.028);
  } catch {
    // Non-critical UI feedback
  }
}
