/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Merge of two subtitle tracks ("top" and "bottom") into a list of segments.
 *
 * Every segment shows at most the cues that are really on screen at that
 * moment in each language, so sentences are never piled up. Algorithm:
 *   1. Normalize each track: offset, integer ms, sort, drop empty cues and
 *      give each cue an id (cues are never compared by text).
 *   2. Snap: starts (and ends) of both tracks closer than `snap` ms are set
 *      to a single value (by default the earliest start and the latest end).
 *   3. Sweep: split the timeline at every boundary, keeping the cues active
 *      in each language.
 *   4. Absorb: a segment shorter than `minDuration` whose cues are shown in
 *      other segments too is removed, and its time goes to a contiguous
 *      neighbor sharing a cue (the next one if a cue starts in it, so that
 *      no cue is delayed). The content of the neighbor does not change.
 *   5. Fill: when a segment lacks one language, the cue of a contiguous
 *      neighbor in that language is kept (or shown earlier) if it overlaps
 *      at least a quarter of the cue of the segment in the other language,
 *      i.e., if it is its translation, for up to `maxHold` ms (0 = disabled).
 *   6. Coalesce contiguous segments showing the same cues, and absorb again.
 *   7. Persistence: extend each segment up to `persistence` ms, never
 *      reaching the next one.
 */

export const STRATEGIES = ['auto', 'top', 'bottom', 'max', 'min'];

export const DEFAULT_MERGE_OPTIONS = Object.freeze({
  strategy: 'auto', // which boundary wins when snapping ('auto' = 'max')
  snap: 500, // ms: boundaries of both tracks closer than this are snapped
  minDuration: 700, // ms: shorter segments are removed when possible
  persistence: 1000, // ms: extension of each segment (0 = disabled)
  progressive: true, // persistence multiplied by the number of lines
  maxHold: 2000, // ms: a cue can be held (or shown early) next to its translation
  gap: 20, // ms: minimum gap kept before the next segment when extending
  offsetTop: 0, // ms added to the top track
  offsetBottom: 0, // ms added to the bottom track
});

function normalize(cues, offset, track) {
  return cues
    .map((c) => ({
      start: Math.round(c.start + offset),
      end: Math.round(c.end + offset),
      text: c.text,
    }))
    .filter((c) => c.text && c.text.trim() !== '' && c.end > c.start && c.end > 0)
    .map((c) => ({ ...c, start: Math.max(0, c.start) }))
    .sort((a, b) => a.start - b.start || a.end - b.end)
    .map((c, i) => ({ ...c, id: `${track}${i}`, track, index: i }));
}

/**
 * Snaps the boundaries (start or end, given by `key`) of both tracks that
 * are closer than `tolerance`. Pairs are matched nearest first, and every
 * boundary is paired at most once. A new value never makes a cue cross its
 * neighbors in the same track nor become empty.
 */
function snapBoundaries(top, bottom, key, tolerance, strategy) {
  if (tolerance <= 0 || top.length === 0 || bottom.length === 0) {
    return;
  }
  const isStart = key === 'start';
  const pairs = [];
  const sortedBottom = [...bottom].sort((a, b) => a[key] - b[key]);
  let lo = 0;
  for (const t of [...top].sort((a, b) => a[key] - b[key])) {
    while (lo < sortedBottom.length && sortedBottom[lo][key] < t[key] - tolerance) {
      lo++;
    }
    for (let k = lo; k < sortedBottom.length; k++) {
      const b = sortedBottom[k];
      const d = Math.abs(b[key] - t[key]);
      if (b[key] > t[key] + tolerance) {
        break;
      }
      if (d > 0) {
        pairs.push({ t, b, d });
      }
    }
  }
  pairs.sort((x, y) => x.d - y.d);
  const used = new Set();
  for (const { t, b } of pairs) {
    if (used.has(t.id) || used.has(b.id)) {
      continue;
    }
    used.add(t.id);
    used.add(b.id);
    let value;
    switch (strategy) {
      case 'top': value = t[key]; break;
      case 'bottom': value = b[key]; break;
      case 'min': value = isStart ? Math.max(t[key], b[key]) : Math.min(t[key], b[key]); break;
      default: value = isStart ? Math.min(t[key], b[key]) : Math.max(t[key], b[key]);
    }
    setBoundary(t, top, key, value);
    setBoundary(b, bottom, key, value);
  }
}

function setBoundary(cue, track, key, value) {
  let v = value;
  if (key === 'start') {
    const prev = track[cue.index - 1];
    if (prev && prev.end <= cue.start) {
      v = Math.max(v, prev.end); // do not overlap the previous cue
    }
    v = Math.min(v, cue.end - 1);
  } else {
    const next = track[cue.index + 1];
    if (next && next.start >= cue.end) {
      v = Math.min(v, next.start); // do not overlap the next cue
    }
    v = Math.max(v, cue.start + 1);
  }
  cue[key] = v;
}

/** Event sweep: splits the timeline at every boundary of both tracks. */
export function sweep(top, bottom) {
  const all = [...top, ...bottom];
  const events = [];
  for (const c of all) {
    events.push({ time: c.start, type: 1, cue: c });
    events.push({ time: c.end, type: -1, cue: c });
  }
  events.sort((a, b) => a.time - b.time || a.type - b.type);
  const active = new Map();
  const segments = [];
  let i = 0;
  while (i < events.length) {
    const time = events[i].time;
    while (i < events.length && events[i].time === time) {
      const e = events[i];
      if (e.type > 0) {
        active.set(e.cue.id, e.cue);
      } else {
        active.delete(e.cue.id);
      }
      i++;
    }
    if (i < events.length && active.size > 0) {
      const cues = [...active.values()];
      segments.push({
        start: time,
        end: events[i].time,
        top: sortCues(cues.filter((c) => c.track === 't')),
        bottom: sortCues(cues.filter((c) => c.track === 'b')),
      });
    }
  }
  return segments.filter((s) => s.end > s.start);
}

function sortCues(cues) {
  return cues.sort((a, b) => a.index - b.index);
}

function cuesOf(segment) {
  return [...segment.top, ...segment.bottom];
}

function sharedCount(a, b) {
  const ids = new Set(cuesOf(a).map((c) => c.id));
  return cuesOf(b).filter((c) => ids.has(c.id)).length;
}

/**
 * Removes the segments shorter than `minDuration` whose cues are shown in
 * other segments too. The time of a removed segment goes to a contiguous
 * neighbor sharing a cue with it: the next one when a cue starts in the
 * removed segment (so that it is not delayed), otherwise the previous one.
 * The content of the neighbor never changes, so cues are never piled up.
 */
export function absorb(segments, minDuration) {
  if (!minDuration || minDuration <= 0) {
    return segments;
  }
  const segs = segments.map((s) => ({ ...s }));
  const count = new Map();
  for (const c of segs.flatMap(cuesOf)) {
    count.set(c.id, (count.get(c.id) || 0) + 1);
  }
  const duration = (i) => segs[i].end - segs[i].start;
  const order = segs.map((s, i) => i).sort((a, b) => duration(a) - duration(b) || a - b);
  const removed = new Set();
  for (const i of order) {
    const s = segs[i];
    if (duration(i) >= minDuration) {
      break;
    }
    const cues = cuesOf(s);
    if (cues.some((c) => count.get(c.id) < 2)) {
      continue; // it is the only segment of a cue
    }
    let prev = i - 1;
    while (removed.has(prev)) prev--;
    let next = i + 1;
    while (removed.has(next)) next++;
    const contiguous = (j) => segs[j]
      && (segs[j].end === s.start || segs[j].start === s.end) && sharedCount(segs[j], s) > 0;
    const prevOk = contiguous(prev);
    const nextOk = contiguous(next);
    if (!prevOk && !nextOk) {
      continue;
    }
    const nextIds = nextOk ? new Set(cuesOf(segs[next]).map((c) => c.id)) : new Set();
    const starts = cues.some((c) => c.start >= s.start && nextIds.has(c.id));
    let j;
    if (!prevOk || starts) {
      j = next;
    } else if (!nextOk) {
      j = prev;
    } else {
      j = sharedCount(segs[next], s) > sharedCount(segs[prev], s) ? next : prev;
    }
    if (j < i) {
      segs[j].end = s.end;
    } else {
      segs[j].start = s.start;
    }
    for (const c of cues) {
      count.set(c.id, count.get(c.id) - 1);
    }
    removed.add(i);
  }
  return segs.filter((s, i) => !removed.has(i));
}

// Minimum overlap (relative to the shorter cue) of two cues in different
// languages to consider that one is the translation of the other
const MIN_OVERLAP = 0.25;

function overlapRatio(a, b) {
  const overlap = Math.min(a.end, b.end) - Math.max(a.start, b.start);
  return overlap / Math.min(a.end - a.start, b.end - b.start);
}

/**
 * When a segment lacks one language, keeps the cue of a contiguous neighbor
 * in that language if it overlaps the cue of the segment in the other
 * language for at least a quarter of the shorter one (so they are
 * translations of each other). A cue is held
 * after its end, or shown before its start, for up to `maxHold` ms.
 */
export function fill(segments, maxHold) {
  if (!maxHold || maxHold <= 0) {
    return segments;
  }
  const segs = segments.map((s) => ({ ...s }));
  for (const lang of ['top', 'bottom']) {
    const other = lang === 'top' ? 'bottom' : 'top';
    const translates = (n, s) => s[other].length > 0
      && n[lang].some((c) => s[other].some((d) => overlapRatio(c, d) >= MIN_OVERLAP));
    // Forward pass (hold the previous cue), then backward (show the next one)
    for (const forward of [true, false]) {
      for (let k = 0; k < segs.length; k++) {
        const i = forward ? k : segs.length - 1 - k;
        const s = segs[i];
        const n = segs[forward ? i - 1 : i + 1];
        if (s[lang].length > 0 || !n || n[lang].length === 0
            || !(n.end === s.start || n.start === s.end) || !translates(n, s)) {
          continue;
        }
        const held = forward
          ? s.end - Math.max(...n[lang].map((c) => c.end))
          : Math.min(...n[lang].map((c) => c.start)) - s.start;
        if (held <= maxHold) {
          s[lang] = n[lang];
        }
      }
    }
  }
  return segs;
}

/**
 * Extends every segment up to `persistence` ms (multiplied by its number of
 * lines if `progressive`), keeping `gap` before the next one and never
 * shortening it.
 */
export function extendSegments(segments, persistence, progressive, gap) {
  if (!persistence || persistence <= 0) {
    return segments;
  }
  return segments.map((s, i) => {
    const lines = (cues) => cues.reduce((n, c) => n + c.text.split('\n').length, 0);
    const factor = progressive ? Math.max(1, lines(s.top), lines(s.bottom)) : 1;
    const next = segments[i + 1];
    const limit = next ? next.start - gap : Infinity;
    return { ...s, end: Math.max(s.end, Math.min(s.end + persistence * factor, limit)) };
  });
}

function textOf(cues) {
  return cues.map((c) => c.text).join('\n');
}

/** Joins contiguous segments that show exactly the same text. */
export function coalesce(segments) {
  const out = [];
  for (const s of segments) {
    const last = out[out.length - 1];
    if (last && last.end === s.start && textOf(last.top) === textOf(s.top)
        && textOf(last.bottom) === textOf(s.bottom)) {
      last.end = s.end;
    } else {
      out.push({ ...s });
    }
  }
  return out;
}

/**
 * Merges two lists of cues. Returns a list of segments
 * { start, end, top: [text], bottom: [text] }, sorted by time.
 */
export function merge(topCues, bottomCues, options = {}) {
  const o = { ...DEFAULT_MERGE_OPTIONS, ...options };
  const top = normalize(topCues, o.offsetTop, 't');
  const bottom = normalize(bottomCues, o.offsetBottom, 'b');
  snapBoundaries(top, bottom, 'start', o.snap, o.strategy);
  snapBoundaries(top, bottom, 'end', o.snap, o.strategy);
  const first = coalesce(fill(absorb(sweep(top, bottom), o.minDuration), o.maxHold));
  const segments = extendSegments(coalesce(absorb(first, o.minDuration)), o.persistence, o.progressive, o.gap);
  return segments.map((s) => ({
    start: s.start,
    end: s.end,
    top: s.top.map((c) => c.text),
    bottom: s.bottom.map((c) => c.text),
  }));
}

/**
 * Estimates the constant offset (ms) to add to the bottom track so that it
 * matches the top one. Every pair of starts closer than `window` votes for
 * its difference (in bins of 100 ms); the winner is refined with the median
 * of the differences near it.
 */
export function estimateOffset(topCues, bottomCues, window = 60000) {
  if (topCues.length === 0 || bottomCues.length === 0) {
    return 0;
  }
  const bin = 100;
  const starts = bottomCues.map((c) => c.start).sort((a, b) => a - b);
  const votes = new Map();
  const diffs = [];
  let lo = 0;
  for (const t of topCues.map((c) => c.start).sort((a, b) => a - b)) {
    while (lo < starts.length && starts[lo] < t - window) lo++;
    for (let k = lo; k < starts.length && starts[k] <= t + window; k++) {
      const d = t - starts[k];
      diffs.push(d);
      const key = Math.round(d / bin);
      // A vote also counts for the neighbor bins, to be robust to jitter
      for (const b of [key - 1, key, key + 1]) {
        votes.set(b, (votes.get(b) || 0) + (b === key ? 2 : 1));
      }
    }
  }
  let best = 0;
  let bestVotes = -1;
  for (const [key, n] of votes) {
    if (n > bestVotes || (n === bestVotes && Math.abs(key) < Math.abs(best))) {
      best = key;
      bestVotes = n;
    }
  }
  const near = diffs.filter((d) => Math.abs(d - best * bin) <= 1.5 * bin).sort((a, b) => a - b);
  return near.length ? near[near.length >> 1] : best * bin;
}

/** Statistics of a merge, used in the preview. */
export function mergeStats(segments) {
  let total = 0;
  let both = 0;
  let short = 0;
  for (const s of segments) {
    const d = s.end - s.start;
    total += d;
    if (s.top.length && s.bottom.length) {
      both += d;
    }
    if (d < 300) {
      short++;
    }
  }
  return {
    segments: segments.length,
    bilingual: total ? both / total : 0,
    short,
  };
}
