/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { DEFAULT_SYNTH_PRESET, type DemoTrack } from "./tracksCatalog";

const AUDIO_EXTENSIONS = new Set([
  "mp3",
  "flac",
  "ogg",
  "opus",
  "wav",
  "m4a",
  "aac",
  "webm",
  "aif",
  "aiff",
]);

const MAX_HEADER_SLICE_BYTES = 4 * 1024 * 1024;
const MAX_COVER_BYTES = 12 * 1024 * 1024;

export interface ParsedAudioTags {
  title?: string;
  artist?: string;
  coverBlob?: Blob;
}

export function isSupportedAudioFile(file: File): boolean {
  if (file.type && file.type.toLowerCase().startsWith("audio/")) {
    return true;
  }
  const ext = getFileExtension(file.name);
  return AUDIO_EXTENSIONS.has(ext);
}

function getFileExtension(filename: string): string {
  const parts = filename.split(".");
  return parts.length > 1 ? (parts.pop() ?? "").toLowerCase() : "";
}

function stripExtension(filename: string): string {
  return filename.replace(/\.[^.]+$/, "");
}

function cleanText(raw: string | undefined): string {
  if (!raw) return "";
  return raw.replace(/\0/g, "").replace(/\s+/g, " ").trim();
}

export function parseArtistTitleFromFilename(filename: string): {
  title: string;
  artist: string;
} {
  const stem = stripExtension(filename).replace(/_/g, " ").trim();
  const withoutLeadingTrackNum = stem.replace(/^\d{1,2}\s*[.)]\s+/, "");
  const separatorMatch = withoutLeadingTrackNum.match(/\s[-–—]\s/);

  if (separatorMatch && separatorMatch.index !== undefined) {
    const artistPart = withoutLeadingTrackNum
      .slice(0, separatorMatch.index)
      .trim();
    const titlePart = withoutLeadingTrackNum
      .slice(separatorMatch.index + separatorMatch[0].length)
      .trim();

    if (artistPart && titlePart) {
      return { artist: artistPart, title: titlePart };
    }
  }

  return {
    title: withoutLeadingTrackNum || "Untitled Track",
    artist: "Local File",
  };
}

function sniffImageMime(bytes: Uint8Array, declaredMime?: string): string {
  if (declaredMime && declaredMime.startsWith("image/")) {
    return declaredMime;
  }
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return "image/jpeg";
  }
  if (
    bytes.length >= 4 &&
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47
  ) {
    return "image/png";
  }
  if (
    bytes.length >= 12 &&
    bytes[0] === 0x52 &&
    bytes[1] === 0x49 &&
    bytes[2] === 0x46 &&
    bytes[3] === 0x46 &&
    bytes[8] === 0x57 &&
    bytes[9] === 0x45 &&
    bytes[10] === 0x42 &&
    bytes[11] === 0x50
  ) {
    return "image/webp";
  }
  return "image/jpeg";
}

function makeSafeCoverBlob(
  bytes: Uint8Array,
  declaredMime?: string
): Blob | undefined {
  if (bytes.byteLength < 64 || bytes.byteLength > MAX_COVER_BYTES) {
    return undefined;
  }
  const mime = sniffImageMime(bytes, declaredMime);
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return new Blob([copy], { type: mime });
}

function readSynchsafe32(view: DataView, offset: number): number {
  return (
    ((view.getUint8(offset) & 0x7f) << 21) |
    ((view.getUint8(offset + 1) & 0x7f) << 14) |
    ((view.getUint8(offset + 2) & 0x7f) << 7) |
    (view.getUint8(offset + 3) & 0x7f)
  );
}

function decodeId3Text(encoding: number, payload: Uint8Array): string {
  try {
    if (encoding === 0) {
      return cleanText(new TextDecoder("iso-8859-1").decode(payload));
    }
    if (encoding === 1) {
      if (payload.length >= 2 && payload[0] === 0xfe && payload[1] === 0xff) {
        return cleanText(new TextDecoder("utf-16be").decode(payload.subarray(2)));
      }
      if (payload.length >= 2 && payload[0] === 0xff && payload[1] === 0xfe) {
        return cleanText(new TextDecoder("utf-16le").decode(payload.subarray(2)));
      }
      return cleanText(new TextDecoder("utf-16le").decode(payload));
    }
    if (encoding === 2) {
      return cleanText(new TextDecoder("utf-16be").decode(payload));
    }
    return cleanText(new TextDecoder("utf-8").decode(payload));
  } catch {
    return "";
  }
}

function parseId3v2(bytes: Uint8Array): ParsedAudioTags {
  const result: ParsedAudioTags = {};
  if (
    bytes.length < 10 ||
    bytes[0] !== 0x49 ||
    bytes[1] !== 0x44 ||
    bytes[2] !== 0x33
  ) {
    return result;
  }

  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const majorVersion = bytes[3];
  const flags = bytes[5];
  const tagSize = readSynchsafe32(view, 6);
  const end = Math.min(bytes.length, 10 + tagSize);

  let offset = 10;
  // Skip optional extended header
  if ((flags & 0x40) !== 0 && offset + 4 <= end) {
    const extSize =
      majorVersion === 4
        ? readSynchsafe32(view, offset)
        : view.getUint32(offset, false);
    offset += majorVersion === 4 ? extSize : extSize + 4;
  }

  while (offset + 10 <= end) {
    const id = String.fromCharCode(
      bytes[offset],
      bytes[offset + 1],
      bytes[offset + 2],
      bytes[offset + 3]
    );
    if (!/^[A-Z0-9]{4}$/.test(id)) break;

    const frameSize =
      majorVersion === 4
        ? readSynchsafe32(view, offset + 4)
        : view.getUint32(offset + 4, false);
    if (frameSize <= 0 || offset + 10 + frameSize > end) break;

    const frameData = bytes.subarray(offset + 10, offset + 10 + frameSize);

    if (id === "TIT2" && frameData.length > 1 && !result.title) {
      result.title = decodeId3Text(frameData[0], frameData.subarray(1));
    } else if (id === "TPE1" && frameData.length > 1 && !result.artist) {
      result.artist = decodeId3Text(frameData[0], frameData.subarray(1));
    } else if (id === "APIC" && frameData.length > 4 && !result.coverBlob) {
      const encoding = frameData[0];
      let cursor = 1;
      const mimeStart = cursor;
      while (cursor < frameData.length && frameData[cursor] !== 0) cursor++;
      const mime = cleanText(
        new TextDecoder("iso-8859-1").decode(frameData.subarray(mimeStart, cursor))
      );
      cursor += 1; // null terminator
      cursor += 1; // picture type byte

      // Skip description string
      if (encoding === 1 || encoding === 2) {
        while (cursor + 1 < frameData.length) {
          if (frameData[cursor] === 0 && frameData[cursor + 1] === 0) {
            cursor += 2;
            break;
          }
          cursor += 2;
        }
      } else {
        while (cursor < frameData.length && frameData[cursor] !== 0) cursor++;
        cursor += 1;
      }

      if (cursor < frameData.length) {
        result.coverBlob = makeSafeCoverBlob(frameData.subarray(cursor), mime);
      }
    }

    offset += 10 + frameSize;
    if (result.title && result.artist && result.coverBlob) break;
  }

  return result;
}

function parseFlacPictureBlock(block: Uint8Array): Blob | undefined {
  if (block.length < 32) return undefined;
  const view = new DataView(block.buffer, block.byteOffset, block.byteLength);
  let pos = 4; // skip picture type
  const mimeLen = view.getUint32(pos, false);
  pos += 4;
  if (pos + mimeLen + 4 > block.length) return undefined;
  const mime = cleanText(
    new TextDecoder("utf-8").decode(block.subarray(pos, pos + mimeLen))
  );
  pos += mimeLen;

  const descLen = view.getUint32(pos, false);
  pos += 4 + descLen;
  pos += 16; // width, height, depth, colors
  if (pos + 4 > block.length) return undefined;

  const dataLen = view.getUint32(pos, false);
  pos += 4;
  if (dataLen <= 0 || pos + dataLen > block.length) return undefined;

  return makeSafeCoverBlob(block.subarray(pos, pos + dataLen), mime);
}

function parseVorbisCommentPayload(
  payload: Uint8Array,
  result: ParsedAudioTags
): void {
  if (payload.length < 8) return;
  const view = new DataView(
    payload.buffer,
    payload.byteOffset,
    payload.byteLength
  );
  const decoder = new TextDecoder("utf-8");

  let pos = 0;
  const vendorLen = view.getUint32(pos, true);
  pos += 4 + vendorLen;
  if (pos + 4 > payload.length) return;

  const count = view.getUint32(pos, true);
  pos += 4;

  for (let i = 0; i < count && pos + 4 <= payload.length; i++) {
    const len = view.getUint32(pos, true);
    pos += 4;
    if (pos + len > payload.length) break;

    const entry = decoder.decode(payload.subarray(pos, pos + len));
    pos += len;

    const eqIdx = entry.indexOf("=");
    if (eqIdx <= 0) continue;
    const key = entry.slice(0, eqIdx).toUpperCase();
    const val = entry.slice(eqIdx + 1);

    if (key === "TITLE" && !result.title) {
      result.title = cleanText(val);
    } else if ((key === "ARTIST" || key === "ALBUMARTIST") && !result.artist) {
      result.artist = cleanText(val);
    } else if (key === "METADATA_BLOCK_PICTURE" && !result.coverBlob) {
      try {
        const binaryStr = atob(val.trim());
        const raw = new Uint8Array(binaryStr.length);
        for (let b = 0; b < binaryStr.length; b++) {
          raw[b] = binaryStr.charCodeAt(b);
        }
        result.coverBlob = parseFlacPictureBlock(raw);
      } catch {
        // Ignore malformed base64 picture
      }
    }
  }
}

function parseFlac(bytes: Uint8Array): ParsedAudioTags {
  const result: ParsedAudioTags = {};
  if (
    bytes.length < 8 ||
    bytes[0] !== 0x66 ||
    bytes[1] !== 0x4c ||
    bytes[2] !== 0x61 ||
    bytes[3] !== 0x43
  ) {
    return result;
  }

  let offset = 4;
  while (offset + 4 <= bytes.length) {
    const header = bytes[offset];
    const isLast = (header & 0x80) !== 0;
    const blockType = header & 0x7f;
    const blockSize =
      (bytes[offset + 1] << 16) | (bytes[offset + 2] << 8) | bytes[offset + 3];
    offset += 4;

    if (offset + blockSize > bytes.length) break;
    const block = bytes.subarray(offset, offset + blockSize);

    if (blockType === 4) {
      parseVorbisCommentPayload(block, result);
    } else if (blockType === 6 && !result.coverBlob) {
      result.coverBlob = parseFlacPictureBlock(block);
    }

    offset += blockSize;
    if (isLast) break;
  }

  return result;
}

function findSequence(
  haystack: Uint8Array,
  needle: readonly number[],
  maxScan: number
): number {
  const limit = Math.min(haystack.length - needle.length, maxScan);
  for (let i = 0; i <= limit; i++) {
    let matched = true;
    for (let j = 0; j < needle.length; j++) {
      if (haystack[i + j] !== needle[j]) {
        matched = false;
        break;
      }
    }
    if (matched) return i;
  }
  return -1;
}

function parseOggOrOpus(bytes: Uint8Array): ParsedAudioTags {
  const result: ParsedAudioTags = {};
  if (
    bytes.length < 32 ||
    bytes[0] !== 0x4f ||
    bytes[1] !== 0x67 ||
    bytes[2] !== 0x67 ||
    bytes[3] !== 0x53
  ) {
    return result;
  }

  const scanLimit = Math.min(bytes.length, 512 * 1024);
  const opusMagic = [0x4f, 0x70, 0x75, 0x73, 0x54, 0x61, 0x67, 0x73]; // "OpusTags"
  const vorbisMagic = [0x03, 0x76, 0x6f, 0x72, 0x62, 0x69, 0x73]; // "\x03vorbis"

  const opusIdx = findSequence(bytes, opusMagic, scanLimit);
  if (opusIdx >= 0) {
    parseVorbisCommentPayload(bytes.subarray(opusIdx + opusMagic.length), result);
    return result;
  }

  const vorbisIdx = findSequence(bytes, vorbisMagic, scanLimit);
  if (vorbisIdx >= 0) {
    parseVorbisCommentPayload(
      bytes.subarray(vorbisIdx + vorbisMagic.length),
      result
    );
  }

  return result;
}

function readAtomName(bytes: Uint8Array, offset: number): string {
  return String.fromCharCode(
    bytes[offset],
    bytes[offset + 1],
    bytes[offset + 2],
    bytes[offset + 3]
  );
}

function scanMp4Atoms(
  bytes: Uint8Array,
  start: number,
  end: number,
  result: ParsedAudioTags
): void {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const decoder = new TextDecoder("utf-8");
  let offset = start;

  while (offset + 8 <= end) {
    let size = view.getUint32(offset, false);
    const type = readAtomName(bytes, offset + 4);
    let headerSize = 8;

    if (size === 1 && offset + 16 <= end) {
      const high = view.getUint32(offset + 8, false);
      const low = view.getUint32(offset + 12, false);
      size = high * 0x100000000 + low;
      headerSize = 16;
    } else if (size === 0) {
      size = end - offset;
    }

    if (size < headerSize || offset + size > end) break;
    const contentStart = offset + headerSize;
    const contentEnd = offset + size;

    if (type === "moov" || type === "udta" || type === "ilst") {
      scanMp4Atoms(bytes, contentStart, contentEnd, result);
    } else if (type === "meta") {
      // MP4 meta box has 4 bytes of version/flags before child atoms
      if (contentStart + 4 < contentEnd) {
        scanMp4Atoms(bytes, contentStart + 4, contentEnd, result);
      }
    } else if (
      type === "\u00a9nam" ||
      type === "\u00a9ART" ||
      type === "covr"
    ) {
      // Find nested "data" atom inside tag container
      let sub = contentStart;
      while (sub + 16 <= contentEnd) {
        const subSize = view.getUint32(sub, false);
        const subType = readAtomName(bytes, sub + 4);
        if (subSize < 16 || sub + subSize > contentEnd) break;

        if (subType === "data") {
          const typeIndicator = view.getUint32(sub + 8, false);
          const payload = bytes.subarray(sub + 16, sub + subSize);

          if (type === "\u00a9nam" && !result.title) {
            result.title = cleanText(decoder.decode(payload));
          } else if (type === "\u00a9ART" && !result.artist) {
            result.artist = cleanText(decoder.decode(payload));
          } else if (type === "covr" && !result.coverBlob) {
            const mime =
              typeIndicator === 14
                ? "image/png"
                : typeIndicator === 13
                  ? "image/jpeg"
                  : undefined;
            result.coverBlob = makeSafeCoverBlob(payload, mime);
          }
          break;
        }
        sub += subSize;
      }
    }

    offset += size;
  }
}

function parseMp4(bytes: Uint8Array): ParsedAudioTags {
  const result: ParsedAudioTags = {};
  if (bytes.length < 16) return result;
  scanMp4Atoms(bytes, 0, bytes.length, result);
  return result;
}

async function extractEmbeddedTags(file: File): Promise<ParsedAudioTags> {
  try {
    const headLen = Math.min(file.size, MAX_HEADER_SLICE_BYTES);
    const headBuf = await file.slice(0, headLen).arrayBuffer();
    const headBytes = new Uint8Array(headBuf);

    // 1. ID3v2 (MP3, WAV/ID3, AIFF)
    if (
      headBytes.length >= 10 &&
      headBytes[0] === 0x49 &&
      headBytes[1] === 0x44 &&
      headBytes[2] === 0x33
    ) {
      return parseId3v2(headBytes);
    }

    // 2. FLAC
    if (
      headBytes.length >= 8 &&
      headBytes[0] === 0x66 &&
      headBytes[1] === 0x4c &&
      headBytes[2] === 0x61 &&
      headBytes[3] === 0x43
    ) {
      return parseFlac(headBytes);
    }

    // 3. OGG / OPUS
    if (
      headBytes.length >= 32 &&
      headBytes[0] === 0x4f &&
      headBytes[1] === 0x67 &&
      headBytes[2] === 0x67 &&
      headBytes[3] === 0x53
    ) {
      return parseOggOrOpus(headBytes);
    }

    // 4. MP4 / M4A (check header, then tail slice if moov sits after mdat)
    if (headBytes.length >= 12 && readAtomName(headBytes, 4) === "ftyp") {
      const fromHead = parseMp4(headBytes);
      if (fromHead.title || fromHead.artist || fromHead.coverBlob) {
        return fromHead;
      }
      if (file.size > MAX_HEADER_SLICE_BYTES) {
        const tailStart = Math.max(0, file.size - MAX_HEADER_SLICE_BYTES);
        const tailBuf = await file.slice(tailStart, file.size).arrayBuffer();
        const tailBytes = new Uint8Array(tailBuf);
        const moovIdx = findSequence(
          tailBytes,
          [0x6d, 0x6f, 0x6f, 0x76], // "moov"
          tailBytes.length
        );
        if (moovIdx >= 4) {
          return parseMp4(tailBytes.subarray(moovIdx - 4));
        }
      }
    }
  } catch {
    // Gracefully fall back to filename metadata
  }

  return {};
}

/**
 * Converts a browser-selected File into an in-memory DemoTrack backed strictly
 * by URL.createObjectURL, extracting embedded tags + cover art when available
 * and falling back cleanly to "Artist - Title" filename parsing.
 */
export async function buildUserLocalTrack(file: File): Promise<DemoTrack> {
  const audioObjectUrl = URL.createObjectURL(file);
  const revokeUrls: string[] = [audioObjectUrl];

  const tags = await extractEmbeddedTags(file);
  const fallback = parseArtistTitleFromFilename(file.name);

  let coverUrl: string | undefined;
  if (tags.coverBlob) {
    coverUrl = URL.createObjectURL(tags.coverBlob);
    revokeUrls.push(coverUrl);
  }

  const ext = getFileExtension(file.name).toUpperCase() || "AUDIO";
  const uniqueId = `user-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 7)}`;

  return {
    id: uniqueId,
    title: tags.title || fallback.title,
    artist: tags.artist || fallback.artist,
    codecSpec: `${ext} · LOCAL · BROWSER`,
    loudnessSpec: "CLIENT MEMORY",
    coverUrl,
    audioUrls: [audioObjectUrl],
    loopStartSec: 0,
    loopDurationSec: 40,
    lyrics: [],
    synthPreset: DEFAULT_SYNTH_PRESET,
    isUserTrack: true,
    revokeUrls,
  };
}
