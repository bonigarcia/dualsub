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
 * Algorithm (sweep with boundary snapping):
 *   1. Normalize each track: offset, integer ms, sort, drop empty cues and
 *      give each cue an id (cues are never compared by text).
 *   2. Persistence: extend each cue up to min(end + P, next start - gap) of
 *      the same track (never shortening it).
 *   3. Snap: starts (and ends) of both tracks closer than `snap` ms are set
 *      to a single value, chosen by the strategy (top, bottom, max, min).
 *   4. Sweep: split the timeline at every boundary, keeping the cues active
 *      in each language.
 *   5. Absorb: a segment shorter than `minDuration` is joined to a contiguous
 *      neighbor sharing a cue with it.
 *   6. Coalesce contiguous segments showing the same text.
 */

export const STRATEGIES = ['top', 'bottom', 'max', 'min'];

export const DEFAULT_MERGE_OPTIONS = Object.freeze({
  strategy: 'max', // which boundary wins when snapping (desync mode)
  snap: 500, // ms: boundaries of both tracks closer than this are snapped
  minDuration: 700, // ms: shorter segments are absorbed by a neighbor
  persistence: 1000, // ms: extension of each cue (0 = disabled)
  progressive: true, // persistence multiplied by the number of lines
  gap: 20, // ms: minimum gap kept before the next cue of the same track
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

/** Extends every cue (never shortening it), keeping `gap` to the next one. */
export function applyPersistence(cues, persistence, progressive, gap) {
  if (!persistence || persistence <= 0) {
    return cues;
  }
  return cues.map((c, i) => {
    const lines = progressive ? c.text.split('\n').length : 1;
    let end = c.end + persistence * lines;
    for (let j = i + 1; j < cues.length; j++) {
      if (cues[j].start > c.start) {
        end = Math.min(end, cues[j].start - gap);
        break;
      }
    }
    return { ...c, end: Math.max(c.end, end) };
  });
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

function union(a, b) {
  const map = new Map();
  for (const c of [...a, ...b]) {
    map.set(c.id, c);
  }
  return sortCues([...map.values()]);
}

function shares(a, b) {
  const ids = new Set([...a.top, ...a.bottom].map((c) => c.id));
  return [...b.top, ...b.bottom].some((c) => ids.has(c.id));
}

/** Joins every segment shorter than `minDuration` to a neighbor sharing a cue. */
export function absorb(segments, minDuration) {
  if (!minDuration || minDuration <= 0) {
    return segments;
  }
  const segs = segments.map((s) => ({ ...s }));
  let i = 0;
  while (i < segs.length) {
    const s = segs[i];
    if (s.end - s.start >= minDuration) {
      i++;
      continue;
    }
    const candidates = [i - 1, i + 1].filter((j) => {
      const n = segs[j];
      return n && (n.end === s.start || n.start === s.end) && shares(n, s);
    });
    if (candidates.length === 0) {
      i++;
      continue;
    }
    const j = candidates.reduce((best, k) =>
      (segs[k].end - segs[k].start > segs[best].end - segs[best].start ? k : best));
    const n = segs[j];
    segs[j] = {
      start: Math.min(n.start, s.start),
      end: Math.max(n.end, s.end),
      top: union(n.top, s.top),
      bottom: union(n.bottom, s.bottom),
    };
    segs.splice(i, 1);
    i = Math.max(0, Math.min(i, j) - 1);
  }
  return segs;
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
  let top = normalize(topCues, o.offsetTop, 't');
  let bottom = normalize(bottomCues, o.offsetBottom, 'b');
  top = applyPersistence(top, o.persistence, o.progressive, o.gap);
  bottom = applyPersistence(bottom, o.persistence, o.progressive, o.gap);
  snapBoundaries(top, bottom, 'start', o.snap, o.strategy);
  snapBoundaries(top, bottom, 'end', o.snap, o.strategy);
  const segments = coalesce(absorb(sweep(top, bottom), o.minDuration));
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
