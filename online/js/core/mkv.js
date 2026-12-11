/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Extraction of the text subtitle tracks (SRT, ASS/SSA and WebVTT) of a
 * Matroska file (MKV, MKS, WebM) in the browser. The file is read in chunks
 * with Blob.slice, so it is never loaded in memory as a whole.
 */

import { assToText, cleanText } from './parse.js';

const ID = {
  EBML: 0x1A45DFA3,
  SEGMENT: 0x18538067,
  SEEK_HEAD: 0x114D9B74,
  SEEK: 0x4DBB,
  SEEK_ID: 0x53AB,
  SEEK_POSITION: 0x53AC,
  INFO: 0x1549A966,
  TIMESTAMP_SCALE: 0x2AD7B1,
  TRACKS: 0x1654AE6B,
  TRACK_ENTRY: 0xAE,
  TRACK_NUMBER: 0xD7,
  TRACK_TYPE: 0x83,
  FLAG_DEFAULT: 0x88,
  FLAG_FORCED: 0x55AA,
  DEFAULT_DURATION: 0x23E383,
  NAME: 0x536E,
  LANGUAGE: 0x22B59C,
  LANGUAGE_BCP47: 0x22B59D,
  CODEC_ID: 0x86,
  CODEC_PRIVATE: 0x63A2,
  CONTENT_ENCODINGS: 0x6D80,
  CONTENT_ENCODING: 0x6240,
  CONTENT_ENCODING_TYPE: 0x5033,
  CONTENT_COMPRESSION: 0x5034,
  CONTENT_COMP_ALGO: 0x4254,
  CONTENT_COMP_SETTINGS: 0x4255,
  CLUSTER: 0x1F43B675,
  TIMESTAMP: 0xE7,
  SIMPLE_BLOCK: 0xA3,
  BLOCK_GROUP: 0xA0,
  BLOCK: 0xA1,
  BLOCK_DURATION: 0x9B,
  CUES: 0x1C53BB6B,
  CHAPTERS: 0x1043A770,
  TAGS: 0x1254C367,
  ATTACHMENTS: 0x1941A469,
};

const TOP_LEVEL = new Set([ID.SEEK_HEAD, ID.INFO, ID.TRACKS, ID.CLUSTER,
  ID.CUES, ID.CHAPTERS, ID.TAGS, ID.ATTACHMENTS]);
const TRACK_TYPE_SUBTITLE = 0x11;
const UNKNOWN = -1;
const FALLBACK_DURATION_MS = 4000;
const CHUNK = 4 * 1024 * 1024;

export function isMkvName(name) {
  return /\.(mkv|mks|webm)$/i.test(name || '');
}

/** Sequential reader over a Blob with a buffered window. */
class BlobReader {
  constructor(blob) {
    this.blob = blob;
    this.length = blob.size;
    this.pos = 0;
    this.bufStart = 0;
    this.buf = new Uint8Array(0);
  }

  async ensure(n) {
    const end = Math.min(this.length, this.pos + n);
    if (this.pos >= this.bufStart && end <= this.bufStart + this.buf.length) {
      return;
    }
    const size = Math.max(n, CHUNK);
    const slice = this.blob.slice(this.pos, Math.min(this.length, this.pos + size));
    this.buf = new Uint8Array(await slice.arrayBuffer());
    this.bufStart = this.pos;
  }

  byteAt(p) {
    const i = p - this.bufStart;
    if (i < 0 || i >= this.buf.length) {
      throw new Error('Unexpected end of file');
    }
    return this.buf[i];
  }

  async readId() {
    await this.ensure(4);
    const first = this.byteAt(this.pos);
    let len = 1;
    while (len <= 4 && !(first & (0x80 >> (len - 1)))) len++;
    if (len > 4) throw new Error('Invalid EBML id');
    let value = 0;
    for (let i = 0; i < len; i++) value = value * 256 + this.byteAt(this.pos + i);
    this.pos += len;
    return value;
  }

  async readVint(isSize = true) {
    await this.ensure(8);
    const first = this.byteAt(this.pos);
    let len = 1;
    while (len <= 8 && !(first & (0x80 >> (len - 1)))) len++;
    if (len > 8) throw new Error('Invalid EBML size');
    let value = first & (0xFF >> len);
    let allOnes = value === (0xFF >> len);
    for (let i = 1; i < len; i++) {
      const b = this.byteAt(this.pos + i);
      if (b !== 0xFF) allOnes = false;
      value = value * 256 + b;
    }
    this.pos += len;
    return isSize && allOnes ? UNKNOWN : value;
  }

  async readBytes(n) {
    await this.ensure(n);
    const i = this.pos - this.bufStart;
    const out = this.buf.slice(i, i + n);
    if (out.length < n) throw new Error('Unexpected end of file');
    this.pos += n;
    return out;
  }

  async readUnsigned(n) {
    const bytes = await this.readBytes(n);
    let v = 0;
    for (const b of bytes) v = v * 256 + b;
    return v;
  }

  async readString(n) {
    const bytes = await this.readBytes(n);
    let end = bytes.indexOf(0);
    if (end < 0) end = bytes.length;
    return new TextDecoder('utf-8').decode(bytes.subarray(0, end));
  }

  seek(p) {
    this.pos = p;
  }

  skip(n) {
    this.pos += n;
  }
}

function codecKind(codecId) {
  if (codecId === 'S_TEXT/UTF8' || codecId === 'S_TEXT/ASCII') return 'srt';
  if (codecId === 'S_TEXT/ASS' || codecId === 'S_TEXT/SSA' || codecId === 'S_ASS' || codecId === 'S_SSA') return 'ass';
  if (codecId === 'S_TEXT/WEBVTT' || codecId === 'D_WEBVTT/SUBTITLES') return 'vtt';
  return null;
}

async function inflate(data) {
  const stream = new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate'));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}

export class MkvFile {
  constructor(blob) {
    this.reader = new BlobReader(blob);
    this.timestampScale = 1000000;
    this.tracks = [];
    this.firstCluster = -1;
  }

  /** Reads the header and returns the subtitle tracks of a Matroska file. */
  static async open(blob) {
    const mkv = new MkvFile(blob);
    await mkv.readHeader();
    return mkv;
  }

  async readHeader() {
    const r = this.reader;
    if (r.length < 4 || await r.readId() !== ID.EBML) {
      throw new Error('Not a Matroska file (EBML header not found)');
    }
    r.skip(await r.readVint());
    let segmentStart = -1;
    while (r.pos < r.length) {
      const id = await r.readId();
      const size = await r.readVint();
      if (id === ID.SEGMENT) {
        segmentStart = r.pos;
        this.segmentEnd = size === UNKNOWN ? r.length : Math.min(r.length, r.pos + size);
        break;
      }
      if (size === UNKNOWN) break;
      r.skip(size);
    }
    if (segmentStart < 0) throw new Error('Matroska segment not found');

    let tracksPosition = -1;
    let infoPosition = -1;
    let infoRead = false;
    let tracksRead = false;
    while (r.pos < this.segmentEnd) {
      const elementStart = r.pos;
      const id = await r.readId();
      const size = await r.readVint();
      const dataStart = r.pos;
      if (id === ID.CLUSTER) {
        this.firstCluster = elementStart;
        break;
      }
      if (size === UNKNOWN) throw new Error('Unexpected element of unknown size');
      const end = dataStart + size;
      if (id === ID.SEEK_HEAD) {
        const seeks = await this.readSeekHead(end, segmentStart);
        tracksPosition = seeks.tracks ?? tracksPosition;
        infoPosition = seeks.info ?? infoPosition;
      } else if (id === ID.INFO) {
        await this.readInfo(end);
        infoRead = true;
      } else if (id === ID.TRACKS) {
        await this.readTracks(end);
        tracksRead = true;
      }
      r.seek(end);
    }
    if (!infoRead && infoPosition > 0) await this.readElementAt(infoPosition, ID.INFO);
    if (!tracksRead && tracksPosition > 0) await this.readElementAt(tracksPosition, ID.TRACKS);
  }

  async readElementAt(position, expected) {
    const r = this.reader;
    r.seek(position);
    const id = await r.readId();
    const size = await r.readVint();
    if (id !== expected || size === UNKNOWN) return;
    if (id === ID.INFO) await this.readInfo(r.pos + size);
    else await this.readTracks(r.pos + size);
  }

  async readSeekHead(end, segmentStart) {
    const r = this.reader;
    const out = {};
    while (r.pos < end) {
      const id = await r.readId();
      const size = await r.readVint();
      const childEnd = r.pos + size;
      if (id === ID.SEEK) {
        let seekId = -1;
        let seekPos = -1;
        while (r.pos < childEnd) {
          const sid = await r.readId();
          const ssize = await r.readVint();
          if (sid === ID.SEEK_ID) seekId = await r.readUnsigned(ssize);
          else if (sid === ID.SEEK_POSITION) seekPos = await r.readUnsigned(ssize);
          else r.skip(ssize);
        }
        if (seekPos >= 0 && seekId === ID.TRACKS) out.tracks = segmentStart + seekPos;
        if (seekPos >= 0 && seekId === ID.INFO) out.info = segmentStart + seekPos;
      }
      r.seek(childEnd);
    }
    return out;
  }

  async readInfo(end) {
    const r = this.reader;
    while (r.pos < end) {
      const id = await r.readId();
      const size = await r.readVint();
      if (id === ID.TIMESTAMP_SCALE) {
        const scale = await r.readUnsigned(size);
        if (scale > 0) this.timestampScale = scale;
      } else {
        r.skip(size);
      }
    }
  }

  async readTracks(end) {
    const r = this.reader;
    this.tracks = [];
    while (r.pos < end) {
      const id = await r.readId();
      const size = await r.readVint();
      const childEnd = r.pos + size;
      if (id === ID.TRACK_ENTRY) {
        const track = await this.readTrackEntry(childEnd);
        if (track.type === TRACK_TYPE_SUBTITLE) this.tracks.push(track);
      }
      r.seek(childEnd);
    }
  }

  async readTrackEntry(end) {
    const r = this.reader;
    const t = {
      number: 0, type: 0, codecId: '', language: 'eng', name: '',
      default: true, forced: false, defaultDurationNs: 0,
      compression: null, compressionSettings: null, encrypted: false,
    };
    let bcp47 = null;
    while (r.pos < end) {
      const id = await r.readId();
      const size = await r.readVint();
      const childEnd = r.pos + size;
      switch (id) {
        case ID.TRACK_NUMBER: t.number = await r.readUnsigned(size); break;
        case ID.TRACK_TYPE: t.type = await r.readUnsigned(size); break;
        case ID.CODEC_ID: t.codecId = await r.readString(size); break;
        case ID.LANGUAGE: t.language = await r.readString(size); break;
        case ID.LANGUAGE_BCP47: bcp47 = await r.readString(size); break;
        case ID.NAME: t.name = await r.readString(size); break;
        case ID.FLAG_DEFAULT: t.default = await r.readUnsigned(size) === 1; break;
        case ID.FLAG_FORCED: t.forced = await r.readUnsigned(size) === 1; break;
        case ID.DEFAULT_DURATION: t.defaultDurationNs = await r.readUnsigned(size); break;
        case ID.CONTENT_ENCODINGS: await this.readContentEncodings(t, childEnd); break;
        default: break;
      }
      r.seek(childEnd);
    }
    if (bcp47) t.language = bcp47;
    t.kind = codecKind(t.codecId);
    t.supported = !t.encrypted && t.kind !== null
      && (t.compression === null || t.compression === 0 || t.compression === 3);
    return t;
  }

  async readContentEncodings(t, end) {
    const r = this.reader;
    while (r.pos < end) {
      const id = await r.readId();
      const size = await r.readVint();
      const childEnd = r.pos + size;
      if (id === ID.CONTENT_ENCODING) {
        let type = 0;
        let algo = null;
        let settings = null;
        while (r.pos < childEnd) {
          const cid = await r.readId();
          const csize = await r.readVint();
          const cend = r.pos + csize;
          if (cid === ID.CONTENT_ENCODING_TYPE) {
            type = await r.readUnsigned(csize);
          } else if (cid === ID.CONTENT_COMPRESSION) {
            algo = 0; // zlib is the default value
            while (r.pos < cend) {
              const did = await r.readId();
              const dsize = await r.readVint();
              if (did === ID.CONTENT_COMP_ALGO) algo = await r.readUnsigned(dsize);
              else if (did === ID.CONTENT_COMP_SETTINGS) settings = await r.readBytes(dsize);
              else r.skip(dsize);
            }
          }
          r.seek(cend);
        }
        if (type === 1) {
          t.encrypted = true;
        } else {
          t.compression = algo;
          t.compressionSettings = settings;
        }
      }
      r.seek(childEnd);
    }
  }

  /**
   * Extracts the given tracks (all supported ones by default) in one pass.
   * Returns a Map from track number to cues { start, end, text }.
   * `onProgress` receives a fraction between 0 and 1.
   */
  async extract(numbers = null, onProgress = () => {}) {
    const r = this.reader;
    const wanted = new Map();
    for (const t of this.tracks) {
      if (t.supported && (!numbers || numbers.includes(t.number))) {
        wanted.set(t.number, { track: t, items: [] });
      }
    }
    if (this.firstCluster >= 0 && wanted.size > 0) {
      r.seek(this.firstCluster);
      let lastReport = 0;
      while (r.pos < this.segmentEnd) {
        const id = await r.readId();
        const size = await r.readVint();
        const dataStart = r.pos;
        if (id === ID.CLUSTER) {
          const unknown = size === UNKNOWN;
          const end = unknown ? this.segmentEnd : Math.min(this.segmentEnd, dataStart + size);
          await this.readCluster(end, unknown, wanted);
        } else if (size === UNKNOWN) {
          break;
        } else {
          r.seek(dataStart + size);
        }
        if (r.pos - lastReport > CHUNK) {
          lastReport = r.pos;
          onProgress(Math.min(1, r.pos / this.segmentEnd));
          await new Promise((res) => setTimeout(res, 0));
        }
      }
    }
    onProgress(1);
    const out = new Map();
    for (const [number, { items }] of wanted) {
      out.set(number, buildCues(items));
    }
    return out;
  }

  async readCluster(end, unknown, wanted) {
    const r = this.reader;
    let clusterTs = 0;
    while (r.pos < end) {
      const childStart = r.pos;
      const id = await r.readId();
      const size = await r.readVint();
      if (unknown && TOP_LEVEL.has(id)) {
        r.seek(childStart);
        return;
      }
      if (size === UNKNOWN) throw new Error('Unexpected element of unknown size');
      const childEnd = r.pos + size;
      if (id === ID.TIMESTAMP) {
        clusterTs = await r.readUnsigned(size);
      } else if (id === ID.SIMPLE_BLOCK) {
        await this.readBlock(size, clusterTs, -1, wanted);
      } else if (id === ID.BLOCK_GROUP) {
        let blockPos = -1;
        let blockSize = 0;
        let duration = -1;
        while (r.pos < childEnd) {
          const gid = await r.readId();
          const gsize = await r.readVint();
          if (gid === ID.BLOCK) {
            blockPos = r.pos;
            blockSize = gsize;
            r.skip(gsize);
          } else if (gid === ID.BLOCK_DURATION) {
            duration = await r.readUnsigned(gsize);
          } else {
            r.skip(gsize);
          }
        }
        if (blockPos >= 0) {
          r.seek(blockPos);
          await this.readBlock(blockSize, clusterTs, duration, wanted);
        }
      }
      r.seek(childEnd);
    }
    r.seek(end);
  }

  async readBlock(size, clusterTs, duration, wanted) {
    const r = this.reader;
    const blockStart = r.pos;
    const number = await r.readVint(false);
    const entry = wanted.get(number);
    if (!entry) return; // video, audio or a track not wanted
    let relative = await r.readUnsigned(2);
    if (relative > 0x7FFF) relative -= 0x10000;
    const flags = await r.readUnsigned(1);
    if ((flags >> 1) & 0x03) return; // laced subtitle blocks are not used
    let data = await r.readBytes(size - (r.pos - blockStart));
    const t = entry.track;
    if (t.compression === 0) {
      data = await inflate(data);
    } else if (t.compression === 3 && t.compressionSettings) {
      const joined = new Uint8Array(t.compressionSettings.length + data.length);
      joined.set(t.compressionSettings);
      joined.set(data, t.compressionSettings.length);
      data = joined;
    }
    const scale = this.timestampScale;
    const startNs = (clusterTs + relative) * scale;
    let durationNs = -1;
    if (duration >= 0) durationNs = duration * scale;
    else if (t.defaultDurationNs > 0) durationNs = t.defaultDurationNs;
    const start = Math.floor(startNs / 1e6);
    const end = durationNs < 0 ? -1 : Math.floor((startNs + durationNs) / 1e6);
    let text = new TextDecoder('utf-8').decode(data);
    if (t.kind === 'ass') {
      const fields = text.split(',');
      text = assToText(fields.length >= 9 ? fields.slice(8).join(',') : text);
    }
    text = cleanText(text.replace(/\r\n?/g, '\n'));
    if (text) entry.items.push({ start, end, text });
  }
}

function buildCues(items) {
  const sorted = [...items].sort((a, b) => a.start - b.start);
  return sorted.map((c, k) => {
    let { end } = c;
    if (end < c.start) {
      end = c.start + FALLBACK_DURATION_MS;
      const next = sorted.slice(k + 1).find((n) => n.start > c.start);
      if (next) end = Math.min(end, next.start);
    }
    return { start: c.start, end, text: c.text };
  });
}

/** Human-readable label of a track. */
export function trackLabel(t, languageName = (l) => l) {
  const parts = [`#${t.number}`, languageName(t.language)];
  if (t.name) parts.push(`"${t.name}"`);
  parts.push(t.kind ? t.kind.toUpperCase() : t.codecId);
  if (t.forced) parts.push('forced');
  if (t.default) parts.push('default');
  return parts.join(' · ');
}
