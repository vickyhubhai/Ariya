/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export interface LyricLine {
  timeSec: number;
  text: string;
}

export interface SynthPreset {
  bpm: number;
  chords: number[][];
  bassNotes: number[];
  cutoffHz: number;
}

export interface DemoTrack {
  id: string;
  title: string;
  artist: string;
  albumName?: string;
  codecSpec: string;
  loudnessSpec: string;
  coverUrl?: string;
  canvasVideoUrl?: string;
  ttmlUrl?: string;
  audioUrls: readonly string[];
  itunesTrackId?: number;
  sourceProvider?: "local" | "apple-preview";
  disableSynthFallback?: boolean;
  loopStartSec: number;
  loopDurationSec: number;
  lyrics: readonly LyricLine[];
  synthPreset: SynthPreset;
  isUserTrack?: boolean;
  revokeUrls?: readonly string[];
}

export const DEFAULT_SYNTH_PRESET: SynthPreset = {
  bpm: 86,
  chords: [
    [220.0, 261.63, 329.63, 392.0],
    [174.61, 220.0, 261.63, 329.63],
    [196.0, 246.94, 293.66, 392.0],
    [164.81, 196.0, 246.94, 329.63],
  ],
  bassNotes: [55.0, 43.65, 49.0, 41.2],
  cutoffHz: 1120,
};

const BUILTIN_TRACKS: readonly DemoTrack[] = [
  {
    id: "demons-shot",
    title: "DEMON'S SHOT",
    artist: "Aiobahn +81 · DEMONDICE",
    codecSpec: "AAC · 192 kbps · STEREO",
    loudnessSpec: "-13.5 LUFS",
    coverUrl: "assets/tracks/demons_shot_cover.webp",
    canvasVideoUrl: "assets/tracks/demons_shot_canvas.mp4",
    ttmlUrl: "assets/tracks/demons_shot.ttml",
    audioUrls: ["assets/tracks/demons_shot.m4a"],
    loopStartSec: 0,
    loopDurationSec: 33,
    lyrics: [],
    synthPreset: {
      bpm: 132,
      chords: [
        [246.94, 293.66, 369.99, 440.0],
        [196.0, 246.94, 293.66, 369.99],
        [220.0, 277.18, 329.63, 440.0],
        [185.0, 220.0, 277.18, 369.99],
      ],
      bassNotes: [61.74, 49.0, 55.0, 46.25],
      cutoffHz: 1480,
    },
  },
  {
    id: "1",
    title: "LUZ ROJA (Slowed)",
    artist: "bxkq",
    codecSpec: "MP3 · 192 kbps · STEREO",
    loudnessSpec: "-14.0 LUFS",
    coverUrl: "assets/tracks/luz_roja_cover.webp",
    ttmlUrl: "assets/tracks/luz_roja.ttml",
    audioUrls: ["assets/tracks/luz_roja.mp3"],
    loopStartSec: 0,
    loopDurationSec: 26,
    lyrics: [],
    synthPreset: {
      bpm: 84,
      chords: [
        [220.0, 261.63, 329.63, 392.0],
        [174.61, 220.0, 261.63, 329.63],
        [196.0, 246.94, 293.66, 392.0],
        [164.81, 196.0, 246.94, 329.63],
      ],
      bassNotes: [55.0, 43.65, 49.0, 41.2],
      cutoffHz: 1150,
    },
  },
  {
    id: "2",
    title: "OYASA (Slowed)",
    artist: "DJ RAYO MUSIC · MUSICROLE · CRYSTALBOY",
    codecSpec: "OPUS · 160 kbps · STEREO",
    loudnessSpec: "-13.8 LUFS",
    coverUrl: "assets/tracks/oyasa_cover.webp",
    audioUrls: ["assets/tracks/oyasa.opus"],
    loopStartSec: 0,
    loopDurationSec: 26,
    lyrics: [],
    synthPreset: {
      bpm: 92,
      chords: [
        [196.0, 233.08, 293.66, 349.23],
        [155.56, 196.0, 233.08, 349.23],
        [174.61, 220.0, 261.63, 349.23],
        [146.83, 174.61, 220.0, 293.66],
      ],
      bassNotes: [49.0, 38.89, 43.65, 36.71],
      cutoffHz: 1320,
    },
  },
  {
    id: "3",
    title: "ELOY 2 (Super Slowed)",
    artist: "NVXUS",
    codecSpec: "OPUS · 160 kbps · STEREO",
    loudnessSpec: "-14.2 LUFS",
    coverUrl: "assets/tracks/eloy2_cover.webp",
    audioUrls: ["assets/tracks/eloy2.opus"],
    loopStartSec: 0,
    loopDurationSec: 38,
    lyrics: [],
    synthPreset: {
      bpm: 76,
      chords: [
        [164.81, 196.0, 246.94, 329.63],
        [130.81, 164.81, 196.0, 246.94],
        [146.83, 174.61, 220.0, 261.63],
        [123.47, 146.83, 196.0, 246.94],
      ],
      bassNotes: [41.2, 32.7, 36.71, 30.87],
      cutoffHz: 980,
    },
  },
  {
    id: "metamorphosis",
    title: "METAMORPHOSIS",
    artist: "INTERWORLD",
    albumName: "METAMORPHOSIS - Single",
    codecSpec: "AAC · ~279 kbps · 30s PREVIEW",
    loudnessSpec: "44.1 kHz · APPLE MUSIC",
    coverUrl:
      "https://is1-ssl.mzstatic.com/image/thumb/Music116/v4/f8/11/27/f8112775-b320-2f77-b5de-a2d2139c0237/689690360221.jpg/600x600bb.jpg",
    audioUrls: [
      "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/94/ce/7d/94ce7d52-4732-896c-4d09-866d116755eb/mzaf_16702756641712523922.plus.aac.p.m4a",
    ],
    itunesTrackId: 1610017784,
    sourceProvider: "apple-preview",
    disableSynthFallback: true,
    loopStartSec: 0,
    loopDurationSec: 30,
    lyrics: [],
    synthPreset: DEFAULT_SYNTH_PRESET,
  },
  {
    id: "murder-in-my-mind",
    title: "Murder In My Mind",
    artist: "Kordhell",
    albumName: "Murder In My Mind - Single",
    codecSpec: "AAC · ~271 kbps · 30s PREVIEW",
    loudnessSpec: "44.1 kHz · APPLE MUSIC",
    coverUrl:
      "https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/5b/68/20/5b682007-36fb-0b26-633c-531d36f1cc67/196626290502.jpg/600x600bb.jpg",
    audioUrls: [
      "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/2f/18/9c/2f189c77-781c-ce1a-f07e-33ea93181e94/mzaf_4723051846735525688.plus.aac.p.m4a",
    ],
    itunesTrackId: 1604263038,
    sourceProvider: "apple-preview",
    disableSynthFallback: true,
    loopStartSec: 0,
    loopDurationSec: 30,
    lyrics: [],
    synthPreset: DEFAULT_SYNTH_PRESET,
  },
  {
    id: "neon-blade",
    title: "NEON BLADE",
    artist: "MoonDeity",
    albumName: "NEON BLADE - Single",
    codecSpec: "AAC · ~269 kbps · 30s PREVIEW",
    loudnessSpec: "44.1 kHz · APPLE MUSIC",
    coverUrl:
      "https://is1-ssl.mzstatic.com/image/thumb/Music112/v4/af/87/1e/af871ead-b35e-31c2-46bc-820ab014ab68/7316215313433.jpg/600x600bb.jpg",
    audioUrls: [
      "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview211/v4/40/59/e0/4059e0ff-c2a4-7c8b-41c6-00c7ee3b7579/mzaf_6565042906784657415.plus.aac.p.m4a",
    ],
    itunesTrackId: 1627535463,
    sourceProvider: "apple-preview",
    disableSynthFallback: true,
    loopStartSec: 0,
    loopDurationSec: 30,
    lyrics: [],
    synthPreset: DEFAULT_SYNTH_PRESET,
  },
  {
    id: "memory-reboot",
    title: "Memory Reboot",
    artist: "VØJ, Narvent",
    albumName: "Memory Reboot - Single",
    codecSpec: "AAC · ~263 kbps · 30s PREVIEW",
    loudnessSpec: "44.1 kHz · APPLE MUSIC",
    coverUrl:
      "https://is1-ssl.mzstatic.com/image/thumb/Music123/v4/a7/ae/ac/a7aeace8-8bcc-700d-44d4-e2983248c054/197187819003.jpg/600x600bb.jpg",
    audioUrls: [
      "https://audio-ssl.itunes.apple.com/itunes-assets/AudioPreview221/v4/6d/98/20/6d9820e4-4453-20c4-3706-8407511183cc/mzaf_17555219195355900917.plus.aac.p.m4a",
    ],
    itunesTrackId: 1663317235,
    sourceProvider: "apple-preview",
    disableSynthFallback: true,
    loopStartSec: 0,
    loopDurationSec: 30.02,
    lyrics: [],
    synthPreset: DEFAULT_SYNTH_PRESET,
  },
];

export const DEMO_TRACKS: readonly DemoTrack[] = BUILTIN_TRACKS;
