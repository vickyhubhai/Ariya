/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { DemoTrack } from "./tracksCatalog";

interface ActiveBufferDeck {
  source: AudioBufferSourceNode;
  gain: GainNode;
}

export class LocalAudioSource {
  private readonly context: AudioContext;
  private readonly destination: AudioNode;
  private readonly bufferCache = new Map<string, AudioBuffer | null>();
  private activeDeck: ActiveBufferDeck | null = null;
  private currentTrack: DemoTrack | null = null;
  private currentBuffer: AudioBuffer | null = null;
  private segmentStart = 0;
  private segmentDuration = 38;
  private startContextTime = 0;
  private pausedOffset = 0;
  private playing = false;

  constructor(context: AudioContext, destination: AudioNode) {
    this.context = context;
    this.destination = destination;
  }

  private async tryFetchAndDecode(url: string): Promise<AudioBuffer | null> {
    try {
      const res = await fetch(url);
      if (!res.ok) return null;
      const contentType = res.headers.get("content-type") ?? "";
      if (contentType.includes("text/html")) return null;
      const arrayBuffer = await res.arrayBuffer();
      if (arrayBuffer.byteLength < 1024) return null;
      const decoded = await this.context.decodeAudioData(arrayBuffer.slice(0));
      if (decoded && decoded.duration > 1) {
        return decoded;
      }
    } catch {
      // Try next candidate URL or report unavailable
    }
    return null;
  }

  private async lookupFreshItunesPreview(
    trackId: number
  ): Promise<string | null> {
    try {
      const res = await fetch(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(String(trackId))}`
      );
      if (!res.ok) return null;
      const json = (await res.json()) as {
        results?: Array<{ previewUrl?: string }>;
      };
      const previewUrl = json.results?.[0]?.previewUrl;
      return typeof previewUrl === "string" && previewUrl.length > 0
        ? previewUrl
        : null;
    } catch {
      return null;
    }
  }

  private async loadBufferForTrack(
    track: DemoTrack
  ): Promise<AudioBuffer | null> {
    const cached = this.bufferCache.get(track.id);
    if (cached) {
      return cached;
    }
    if (this.bufferCache.has(track.id) && !track.disableSynthFallback) {
      return null;
    }

    for (const url of track.audioUrls) {
      const decoded = await this.tryFetchAndDecode(url);
      if (decoded) {
        this.bufferCache.set(track.id, decoded);
        return decoded;
      }
    }

    if (track.itunesTrackId) {
      const freshUrl = await this.lookupFreshItunesPreview(track.itunesTrackId);
      if (freshUrl && !track.audioUrls.includes(freshUrl)) {
        const decoded = await this.tryFetchAndDecode(freshUrl);
        if (decoded) {
          this.bufferCache.set(track.id, decoded);
          return decoded;
        }
      }
    }

    if (!track.disableSynthFallback) {
      this.bufferCache.set(track.id, null);
    }
    return null;
  }

  private computeWindow(track: DemoTrack, buffer: AudioBuffer): void {
    const total = Math.max(1, buffer.duration);
    const desiredStart = Math.max(0, Math.min(track.loopStartSec, total - 1));
    this.segmentStart = desiredStart;
    this.segmentDuration = Math.max(1, total - desiredStart);
  }

  private fadeOutDeck(deck: ActiveBufferDeck | null, fadeSec: number): void {
    if (!deck) return;
    const now = this.context.currentTime;
    try {
      deck.gain.gain.cancelScheduledValues(now);
      deck.gain.gain.setValueAtTime(
        Math.max(0.0001, deck.gain.gain.value),
        now
      );
      deck.gain.gain.linearRampToValueAtTime(0.0001, now + fadeSec);
      deck.source.stop(now + fadeSec + 0.05);
    } catch {
      // Ignore already-stopped nodes
    }
  }

  async playTrack(
    track: DemoTrack,
    offsetSec: number,
    crossfadeEnabled: boolean
  ): Promise<boolean> {
    const buffer = await this.loadBufferForTrack(track);
    if (!buffer) return false;

    const fadeSec = crossfadeEnabled && this.activeDeck ? 1.1 : 0.08;
    const previousDeck = this.activeDeck;

    this.currentTrack = track;
    this.currentBuffer = buffer;
    this.computeWindow(track, buffer);

    const safeOffset = Math.max(
      0,
      Math.min(this.segmentDuration - 0.25, offsetSec)
    );
    this.pausedOffset = safeOffset;

    const source = this.context.createBufferSource();
    source.buffer = buffer;
    source.loop = false;

    const gain = this.context.createGain();
    const now = this.context.currentTime;
    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.linearRampToValueAtTime(1.0, now + fadeSec);

    source.connect(gain);
    gain.connect(this.destination);

    // Give a small tail buffer so Dual-Deck crossfade has smooth overlap at the end
    const playDuration = Math.max(
      0.5,
      Math.min(
        buffer.duration - (this.segmentStart + safeOffset),
        this.segmentDuration - safeOffset + 1.4
      )
    );
    source.start(now, this.segmentStart + safeOffset, playDuration);

    this.fadeOutDeck(previousDeck, fadeSec);

    this.activeDeck = { source, gain };
    this.startContextTime = now - safeOffset;
    this.playing = true;
    return true;
  }

  seek(offsetSec: number): void {
    if (!this.currentTrack || !this.currentBuffer) return;
    const safeOffset = Math.max(
      0,
      Math.min(this.segmentDuration - 0.25, offsetSec)
    );
    this.pausedOffset = safeOffset;
    if (this.playing) {
      void this.playTrack(this.currentTrack, safeOffset, false);
    }
  }

  pause(): number {
    if (!this.playing) return this.pausedOffset;
    const current = this.getCurrentTime();
    this.pausedOffset = current;
    this.playing = false;
    this.fadeOutDeck(this.activeDeck, 0.06);
    this.activeDeck = null;
    return current;
  }

  stop(fadeSec = 0.14): void {
    this.playing = false;
    this.pausedOffset = 0;
    this.fadeOutDeck(this.activeDeck, fadeSec);
    this.activeDeck = null;
  }

  getCurrentTime(): number {
    if (!this.playing) return this.pausedOffset;
    const elapsed = this.context.currentTime - this.startContextTime;
    return Math.max(0, Math.min(this.segmentDuration, elapsed));
  }

  getDuration(): number {
    return this.segmentDuration;
  }

  evictTrack(trackId: string): void {
    this.bufferCache.delete(trackId);
    if (this.currentTrack?.id === trackId) {
      this.currentTrack = null;
      this.currentBuffer = null;
    }
  }
}
