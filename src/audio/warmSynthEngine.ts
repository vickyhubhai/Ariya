/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { DemoTrack } from "./tracksCatalog";

/**
 * Automatic warm ambient synthesizer fallback routed into the shared DspChain
 * when a local audio file is missing or cannot be decoded by the browser.
 */
export class WarmSynthEngine {
  private readonly context: AudioContext;
  private readonly outputBus: GainNode;
  private readonly filter: BiquadFilterNode;
  private readonly delayL: DelayNode;
  private readonly delayR: DelayNode;
  private readonly delayFeedback: GainNode;
  private readonly delayWet: GainNode;

  private activeTrack: DemoTrack | null = null;
  private timerId: number | null = null;
  private stepIndex = 0;
  private playing = false;
  private startContextTime = 0;
  private pausedOffset = 0;

  constructor(context: AudioContext, destination: AudioNode) {
    this.context = context;

    this.outputBus = context.createGain();
    this.outputBus.gain.value = 0.0001;

    // Warm analog-style lowpass filter (zero harsh 8-bit buzz)
    this.filter = context.createBiquadFilter();
    this.filter.type = "lowpass";
    this.filter.frequency.value = 1100;
    this.filter.Q.value = 0.85;

    // Subtle ping-pong stereo delay
    this.delayL = context.createDelay(1.2);
    this.delayR = context.createDelay(1.2);
    this.delayL.delayTime.value = 0.28;
    this.delayR.delayTime.value = 0.42;

    this.delayFeedback = context.createGain();
    this.delayFeedback.gain.value = 0.26;

    this.delayWet = context.createGain();
    this.delayWet.gain.value = 0.22;

    const merger = context.createChannelMerger(2);

    this.filter.connect(this.outputBus);

    this.filter.connect(this.delayL);
    this.delayL.connect(this.delayR);
    this.delayR.connect(this.delayFeedback);
    this.delayFeedback.connect(this.delayL);

    this.delayL.connect(merger, 0, 0);
    this.delayR.connect(merger, 0, 1);
    merger.connect(this.delayWet);
    this.delayWet.connect(this.outputBus);

    this.outputBus.connect(destination);
  }

  start(
    track: DemoTrack,
    offsetSec: number,
    crossfadeEnabled: boolean
  ): void {
    this.activeTrack = track;
    const duration = track.loopDurationSec;
    const safeOffset = ((offsetSec % duration) + duration) % duration;
    this.pausedOffset = safeOffset;
    this.startContextTime = this.context.currentTime - safeOffset;
    this.playing = true;

    const now = this.context.currentTime;
    const fadeSec = crossfadeEnabled ? 0.65 : 0.1;
    this.filter.frequency.setTargetAtTime(track.synthPreset.cutoffHz, now, 0.15);
    this.outputBus.gain.cancelScheduledValues(now);
    this.outputBus.gain.setValueAtTime(Math.max(0.0001, this.outputBus.gain.value), now);
    this.outputBus.gain.linearRampToValueAtTime(0.68, now + fadeSec);

    const stepSec = (60 / track.synthPreset.bpm) * 2;
    this.stepIndex = Math.floor(safeOffset / stepSec);

    this.clearTimer();
    this.triggerVoice(track, this.stepIndex, stepSec);
    this.timerId = window.setInterval(() => {
      if (!this.playing || !this.activeTrack) return;
      this.stepIndex++;
      this.triggerVoice(this.activeTrack, this.stepIndex, stepSec);
    }, stepSec * 1000);
  }

  private triggerVoice(
    track: DemoTrack,
    step: number,
    stepSec: number
  ): void {
    const now = this.context.currentTime;
    const preset = track.synthPreset;
    const chord = preset.chords[step % preset.chords.length];
    const bassFreq = preset.bassNotes[step % preset.bassNotes.length];

    // Warm sub-bass sine
    const bassOsc = this.context.createOscillator();
    const bassGain = this.context.createGain();
    bassOsc.type = "sine";
    bassOsc.frequency.setValueAtTime(bassFreq, now);

    bassGain.gain.setValueAtTime(0.0001, now);
    bassGain.gain.linearRampToValueAtTime(0.32, now + 0.12);
    bassGain.gain.exponentialRampToValueAtTime(0.0001, now + stepSec * 1.15);

    bassOsc.connect(bassGain);
    bassGain.connect(this.filter);
    bassOsc.start(now);
    bassOsc.stop(now + stepSec * 1.2);

    // Detuned warm triangle pad voices
    chord.forEach((freq, idx) => {
      const osc = this.context.createOscillator();
      const voiceGain = this.context.createGain();
      osc.type = idx % 2 === 0 ? "triangle" : "sine";
      osc.frequency.setValueAtTime(freq, now);
      osc.detune.setValueAtTime((idx - 1.5) * 6, now);

      const peak = 0.085 / Math.sqrt(chord.length);
      voiceGain.gain.setValueAtTime(0.0001, now);
      voiceGain.gain.linearRampToValueAtTime(peak, now + stepSec * 0.28);
      voiceGain.gain.exponentialRampToValueAtTime(0.0001, now + stepSec * 1.3);

      osc.connect(voiceGain);
      voiceGain.connect(this.filter);
      osc.start(now);
      osc.stop(now + stepSec * 1.35);
    });
  }

  seek(offsetSec: number): void {
    if (!this.activeTrack) return;
    const duration = this.activeTrack.loopDurationSec;
    this.pausedOffset = ((offsetSec % duration) + duration) % duration;
    if (this.playing) {
      this.start(this.activeTrack, this.pausedOffset, false);
    }
  }

  pause(): number {
    if (!this.playing) return this.pausedOffset;
    const current = this.getCurrentTime();
    this.pausedOffset = current;
    this.playing = false;
    this.clearTimer();
    const now = this.context.currentTime;
    this.outputBus.gain.cancelScheduledValues(now);
    this.outputBus.gain.setTargetAtTime(0.0001, now, 0.04);
    return current;
  }

  stop(): void {
    this.playing = false;
    this.pausedOffset = 0;
    this.clearTimer();
    const now = this.context.currentTime;
    this.outputBus.gain.cancelScheduledValues(now);
    this.outputBus.gain.setTargetAtTime(0.0001, now, 0.05);
  }

  getCurrentTime(): number {
    if (!this.activeTrack) return 0;
    const duration = this.activeTrack.loopDurationSec;
    if (!this.playing) return this.pausedOffset;
    const elapsed = this.context.currentTime - this.startContextTime;
    return ((elapsed % duration) + duration) % duration;
  }

  private clearTimer(): void {
    if (this.timerId !== null) {
      window.clearInterval(this.timerId);
      this.timerId = null;
    }
  }
}
