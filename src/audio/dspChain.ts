/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export interface EqSettings {
  bassDb: number;
  midDb: number;
  trebleDb: number;
}

export class DspChain {
  readonly context: AudioContext;
  readonly input: GainNode;
  readonly analyser: AnalyserNode;

  private readonly bassFilter: BiquadFilterNode;
  private readonly midFilter: BiquadFilterNode;
  private readonly trebleFilter: BiquadFilterNode;
  private readonly dryLeftGain: GainNode;
  private readonly dryRightGain: GainNode;
  private readonly crossLeftToRight: GainNode;
  private readonly crossRightToLeft: GainNode;
  private readonly crossLowpassL: BiquadFilterNode;
  private readonly crossLowpassR: BiquadFilterNode;
  private readonly limiter: DynamicsCompressorNode;
  private readonly masterGain: GainNode;

  constructor(context: AudioContext) {
    this.context = context;

    this.input = context.createGain();
    this.input.gain.value = 0.88;

    // 3-band Biquad EQ
    this.bassFilter = context.createBiquadFilter();
    this.bassFilter.type = "lowshelf";
    this.bassFilter.frequency.value = 115;
    this.bassFilter.gain.value = 0;

    this.midFilter = context.createBiquadFilter();
    this.midFilter.type = "peaking";
    this.midFilter.frequency.value = 1000;
    this.midFilter.Q.value = 0.9;
    this.midFilter.gain.value = 0;

    this.trebleFilter = context.createBiquadFilter();
    this.trebleFilter.type = "highshelf";
    this.trebleFilter.frequency.value = 5800;
    this.trebleFilter.gain.value = 0;

    // Stereo Crossfeed Matrix (headphone natural imaging)
    const splitter = context.createChannelSplitter(2);
    const merger = context.createChannelMerger(2);

    this.dryLeftGain = context.createGain();
    this.dryRightGain = context.createGain();
    this.crossLeftToRight = context.createGain();
    this.crossRightToLeft = context.createGain();

    this.crossLowpassL = context.createBiquadFilter();
    this.crossLowpassL.type = "lowpass";
    this.crossLowpassL.frequency.value = 720;

    this.crossLowpassR = context.createBiquadFilter();
    this.crossLowpassR.type = "lowpass";
    this.crossLowpassR.frequency.value = 720;

    this.dryLeftGain.gain.value = 1;
    this.dryRightGain.gain.value = 1;
    this.crossLeftToRight.gain.value = 0;
    this.crossRightToLeft.gain.value = 0;

    // Gentle EBU-style true-peak guard
    this.limiter = context.createDynamicsCompressor();
    this.limiter.threshold.value = -4;
    this.limiter.knee.value = 12;
    this.limiter.ratio.value = 4;
    this.limiter.attack.value = 0.006;
    this.limiter.release.value = 0.14;

    this.masterGain = context.createGain();
    this.masterGain.gain.value = 0.86;

    this.analyser = context.createAnalyser();
    this.analyser.fftSize = 256;
    this.analyser.smoothingTimeConstant = 0.78;
    this.analyser.minDecibels = -88;
    this.analyser.maxDecibels = -14;

    // Route: input -> 3-band EQ -> Crossfeed Matrix -> Limiter -> Master -> Analyser -> Output
    this.input.connect(this.bassFilter);
    this.bassFilter.connect(this.midFilter);
    this.midFilter.connect(this.trebleFilter);
    this.trebleFilter.connect(splitter);

    splitter.connect(this.dryLeftGain, 0);
    splitter.connect(this.dryRightGain, 1);
    this.dryLeftGain.connect(merger, 0, 0);
    this.dryRightGain.connect(merger, 0, 1);

    splitter.connect(this.crossLowpassL, 0);
    this.crossLowpassL.connect(this.crossLeftToRight);
    this.crossLeftToRight.connect(merger, 0, 1);

    splitter.connect(this.crossLowpassR, 1);
    this.crossLowpassR.connect(this.crossRightToLeft);
    this.crossRightToLeft.connect(merger, 0, 0);

    merger.connect(this.limiter);
    this.limiter.connect(this.masterGain);
    this.masterGain.connect(this.analyser);
    this.analyser.connect(context.destination);
  }

  setEq(eq: EqSettings): void {
    const now = this.context.currentTime;
    this.bassFilter.gain.setTargetAtTime(eq.bassDb, now, 0.03);
    this.midFilter.gain.setTargetAtTime(eq.midDb, now, 0.03);
    this.trebleFilter.gain.setTargetAtTime(eq.trebleDb, now, 0.03);
  }

  setCrossfeed(enabled: boolean): void {
    const now = this.context.currentTime;
    const dry = enabled ? 0.82 : 1.0;
    const bleed = enabled ? 0.24 : 0.0;
    this.dryLeftGain.gain.setTargetAtTime(dry, now, 0.04);
    this.dryRightGain.gain.setTargetAtTime(dry, now, 0.04);
    this.crossLeftToRight.gain.setTargetAtTime(bleed, now, 0.04);
    this.crossRightToLeft.gain.setTargetAtTime(bleed, now, 0.04);
  }

  setVolume(volume: number): void {
    const clamped = Math.max(0, Math.min(1, volume));
    this.masterGain.gain.setTargetAtTime(clamped * 0.86, this.context.currentTime, 0.025);
  }

  dispose(): void {
    this.input.disconnect();
    this.analyser.disconnect();
  }
}
