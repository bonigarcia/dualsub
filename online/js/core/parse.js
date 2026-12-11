/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Subtitle parsers (SRT, WebVTT and ASS/SSA). Every parser returns a list of
 * cues { start, end, text } with times in milliseconds and the lines of the
 * text separated by "\n", sorted by start time.
 */

const SRT_TIME = /(\d+)\s*:\s*(\d{1,2})\s*:\s*(\d{1,2})(?:\s*[,.:;]\s*(\d{1,3}))?/;
const SRT_TIMING = new RegExp(
  SRT_TIME.source + /\s*-+>\s*/.source + SRT_TIME.source);
const VTT_TIME = /(?:(\d+):)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})/;
const VTT_TIMING = new RegExp(VTT_TIME.source + /\s+-->\s+/.source + VTT_TIME.source);

export function detectFormat(text, fileName = '') {
  const head = text.replace(/^﻿/, '').trimStart().slice(0, 2000);
  const ext = fileName.toLowerCase().split('.').pop();
  if (/^WEBVTT/.test(head)) {
    return 'vtt';
  }
  if (/^\[Script Info\]/im.test(head) || /^\[V4\+? Styles\]/im.test(text)
      || /^Dialogue:/m.test(head) || ext === 'ass' || ext === 'ssa') {
    return 'ass';
  }
  if (ext === 'vtt' && VTT_TIMING.test(head)) {
    return 'vtt';
  }
  return 'srt';
}

export function parseSubtitles(text, fileName = '') {
  const format = detectFormat(text, fileName);
  const cues = format === 'vtt' ? parseVtt(text)
    : format === 'ass' ? parseAss(text) : parseSrt(text);
  return { format, cues };
}

function fraction(ms) {
  // "1" means 100 ms and "12" means 120 ms (decimal fraction of a second)
  if (ms === undefined) {
    return 0;
  }
  return Math.round(Number(ms.padEnd(3, '0')));
}

function toMs(h, m, s, ms) {
  return ((Number(h || 0) * 60 + Number(m)) * 60 + Number(s)) * 1000 + fraction(ms);
}

function splitLines(text) {
  return text.replace(/^﻿/, '').replace(/\r\n?/g, '\n').split('\n');
}

/** Cleans the text of a cue: trims lines and drops the empty ones. */
export function cleanText(text) {
  return text.split('\n').map((l) => l.trim()).filter((l) => l !== '').join('\n');
}

function finish(cues) {
  const out = cues
    .map((c) => ({ start: c.start, end: c.end, text: cleanText(c.text) }))
    .filter((c) => c.text !== '');
  out.sort((a, b) => a.start - b.start || a.end - b.end);
  return out;
}

/**
 * SRT parser that tolerates missing blank lines between cues, missing
 * numbers, "." instead of "," for milliseconds, hours with several digits
 * and coordinates after the timing.
 */
export function parseSrt(text) {
  const lines = splitLines(text);
  const cues = [];
  let current = null;
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const m = SRT_TIMING.exec(line);
    if (m) {
      if (current) {
        cues.push(current);
      }
      current = {
        start: toMs(m[1], m[2], m[3], m[4]),
        end: toMs(m[5], m[6], m[7], m[8]),
        lines: [],
      };
      continue;
    }
    if (!current) {
      continue;
    }
    // A number followed by a timing line starts the next cue
    if (/^\s*\d+\s*$/.test(line) && i + 1 < lines.length
        && SRT_TIMING.test(lines[i + 1])) {
      continue;
    }
    current.lines.push(line);
  }
  if (current) {
    cues.push(current);
  }
  return finish(cues.map((c) => ({
    start: c.start, end: c.end, text: c.lines.join('\n'),
  })));
}

const HTML_ENTITIES = {
  '&amp;': '&', '&lt;': '<', '&gt;': '>', '&nbsp;': ' ',
  '&lrm;': '‎', '&rlm;': '‏', '&quot;': '"', '&#39;': "'",
};

/** WebVTT parser: skips NOTE, STYLE and REGION blocks and cue settings. */
export function parseVtt(text) {
  const blocks = splitLines(text).join('\n').split(/\n[ \t]*\n/);
  const cues = [];
  for (const block of blocks) {
    const lines = block.split('\n');
    const idx = lines.findIndex((l) => VTT_TIMING.test(l));
    if (idx < 0 || /^(NOTE|STYLE|REGION)\b/.test(lines[0])) {
      continue;
    }
    const m = VTT_TIMING.exec(lines[idx]);
    const body = lines.slice(idx + 1).join('\n')
      .replace(/<\d+:\d+[:.\d]*>/g, '') // karaoke timestamps
      .replace(/<\/?(c|v|lang|ruby|rt)(\.[^ >]*)?( [^>]*)?>/g, '')
      .replace(/&[a-z]+;|&#\d+;/g, (e) => HTML_ENTITIES[e] ?? e);
    cues.push({
      start: toMs(m[1], m[2], m[3], m[4]),
      end: toMs(m[5], m[6], m[7], m[8]),
      text: body,
    });
  }
  return finish(cues);
}

/** Converts the text field of an ASS event to plain text. */
export function assToText(text) {
  if (/\{[^}]*\\p[1-9][^}]*\}/.test(text)) {
    return ''; // vector drawing, not text
  }
  return text
    .replace(/\{[^}]*\}/g, '')
    .replace(/\\N/g, '\n').replace(/\\n/g, '\n').replace(/\\h/g, ' ');
}

function assTime(value) {
  const m = /(\d+):(\d{1,2}):(\d{1,2})(?:[.,](\d{1,3}))?/.exec(value);
  return m ? toMs(m[1], m[2], m[3], m[4]) : NaN;
}

/** ASS/SSA parser: reads the Dialogue events of the [Events] section. */
export function parseAss(text) {
  const cues = [];
  let format = ['layer', 'start', 'end', 'style', 'name', 'marginl',
    'marginr', 'marginv', 'effect', 'text'];
  let inEvents = false;
  for (const line of splitLines(text)) {
    const section = /^\s*\[(.+)\]\s*$/.exec(line);
    if (section) {
      inEvents = section[1].toLowerCase() === 'events';
      continue;
    }
    if (!inEvents) {
      continue;
    }
    const field = /^\s*(\w+)\s*:\s?(.*)$/.exec(line);
    if (!field) {
      continue;
    }
    const kind = field[1].toLowerCase();
    if (kind === 'format') {
      format = field[2].split(',').map((f) => f.trim().toLowerCase());
    } else if (kind === 'dialogue') {
      const values = field[2].split(',');
      const n = format.length;
      const parts = values.slice(0, n - 1);
      parts.push(values.slice(n - 1).join(','));
      const get = (name) => parts[format.indexOf(name)] ?? '';
      const start = assTime(get('start'));
      const end = assTime(get('end'));
      if (!Number.isNaN(start) && !Number.isNaN(end)) {
        cues.push({ start, end, text: assToText(get('text')) });
      }
    }
  }
  return finish(cues);
}
