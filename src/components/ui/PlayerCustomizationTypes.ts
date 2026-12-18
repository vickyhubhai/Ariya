/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export type PlayerLook =
  | "classic"
  | "vinyl"
  | "cassette"
  | "halo"
  | "polaroid"
  | "minimal";

export interface PlayerCustomizationState {
  isBlurBackgroundEnabled: boolean;
  isLiveBackgroundEnabled: boolean;
  isCanvasEnabled: boolean;
  isImmersiveEnabled: boolean;
  showCodecInfo: boolean;
  isAlbumCoverGlowEnabled: boolean;
  showInlineLyrics: boolean;
  playerLook: PlayerLook;
}

/**
 * Default visual combination confirmed by user:
 * Live Background + Track Canvas + Ambient Glow (+ Codec Info & Inline Lyrics enabled).
 */
export const DEFAULT_PLAYER_CUSTOMIZATION: PlayerCustomizationState = {
  isBlurBackgroundEnabled: false,
  isLiveBackgroundEnabled: true,
  isCanvasEnabled: true,
  isImmersiveEnabled: false,
  showCodecInfo: true,
  isAlbumCoverGlowEnabled: true,
  showInlineLyrics: true,
  playerLook: "classic",
};
