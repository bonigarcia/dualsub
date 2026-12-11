/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Layout of the merged segments and writers (SRT, WebVTT and ASS).
 *
 * Layouts:
 *   - "stacked": one language above the other (the "horizontal" mode of the
 *     desktop application).
 *   - "side": both languages side by side, padding each column with spaces
 *     up to half of the player width (the "vertical" mode of the desktop
 *     application). It needs a function that measures the width of a text.
 *   - "screen": top language at the top of the screen and bottom language
 *     at the bottom (only ASS output).
 */

export const DEFAULT_FORMAT_OPTIONS = Object.freeze({
  layout: 'stacked',
  format: 'srt', // srt, vtt, ass
  topColor: null, // e.g. "#ffffff" (null = no color)
  bottomColor: '#ffd966',
  joinLines: true, // stacked: each language in a single line
  separator: false, // stacked: line between languages; side: column border
  separatorChar: '.',
  keepPosition: false, // stacked: blank line for the missing language
  // side by side
  width: 720, // player width (px)
  guard: 40, // px kept free in the width
  hardSpace: false, // pad with "\h" instead of normal spaces
  // signature
  signature: true,
  signatureText: 'Subtitles merged by DualSub',
  signatureUrl: 'https://bonigarcia.dev/dualsub/',
  signatureGap: 2000,
  signatureTime: 12000,
  // ASS
  fontFamily: 'Arial',
  fontSize: 25,
});

const NBSP = '&nbsp;';
const HARD_SPACE = '\\h';

/** Removes HTML-like tags (used to measure and in side by side layout). */
export function stripTags(text) {
  return text.replace(/<\/?[a-zA-Z][^>]*>/g, '');
}

/** Removes every tag except <i>, <b> and <u>. */
function keepBasicTags(text) {
  return text.replace(/<(?!\/?[ibu]>)\/?[a-zA-Z][^>]*>/g, '');
}

function linesOf(texts, join, plain) {
  const lines = texts.flatMap((t) => t.split('\n'))
    .map((l) => (plain ? stripTags(l) : keepBasicTags(l)).trim())
    .filter((l) => l !== '');
  if (join && lines.length > 1) {
    return [lines.join(' ')];
  }
  return lines;
}

/**
 * Side by side layout, equivalent to the desktop one: each column is padded
 * up to half of the width, and long lines are split.
 */
export class SideBySide {
  constructor(measure, o) {
    this.measure = measure;
    this.padding = o.hardSpace ? HARD_SPACE : ' ';
    this.separator = o.separator ? o.separatorChar : '';
    const maxWidth = o.width - o.guard;
    const spaceWidth = measure(' ');
    const separatorWidth = this.separator ? measure(this.separator) : 0;
    this.spaceWidth = spaceWidth;
    this.halfWidth = maxWidth / 2 - 2 * (spaceWidth + separatorWidth);
    const numSpaces = Math.round(this.halfWidth / spaceWidth);
    this.blankLine = this.separator + this.padding.repeat(Math.max(0, numSpaces))
      + this.separator;
  }

  width(s) {
    return this.measure(s);
  }

  column(lines) {
    if (lines.some((l) => this.width(l) > this.halfWidth)) {
      return this.split(lines).map((l) => this.pad(l));
    }
    return lines.map((l) => this.pad(l));
  }

  split(lines) {
    const words = [];
    for (let w of lines.join(' ').split(' ').filter((x) => x !== '')) {
      while (w.length > 1 && this.width(w) > this.halfWidth) {
        let end = w.length - 1;
        while (end > 1 && this.width(w.substring(0, end)) > this.halfWidth) {
          end--;
        }
        words.push(w.substring(0, end));
        w = w.substring(end);
      }
      words.push(w);
    }
    const out = [];
    let line = '';
    for (const w of words) {
      if (line === '' || this.width(`${line} ${w}`) < this.halfWidth) {
        line = line === '' ? w : `${line} ${w}`;
      } else {
        out.push(line);
        line = w;
      }
    }
    if (line !== '') {
      out.push(line);
    }
    return out;
  }

  pad(line) {
    const diff = (this.halfWidth - this.width(line)) / this.spaceWidth / 2;
    const spaces = Math.max(0, Math.floor(diff));
    const extra = diff % 1 >= 0.5 ? this.padding : '';
    const pad = this.padding.repeat(spaces + 1);
    return this.separator + pad + extra + line + pad + this.separator;
  }
}

/**
 * Builds the output cues { start, end, top: [lines], bottom: [lines] } from
 * the merged segments. In the side by side layout, `top` and `bottom` have
 * the same number of lines (the columns).
 */
export function layout(segments, o, measure) {
  if (o.layout === 'side') {
    const side = new SideBySide(measure, o);
    return segments.map((s) => {
      const left = side.column(linesOf(s.top, false, true));
      const right = side.column(linesOf(s.bottom, false, true));
      const n = Math.max(left.length, right.length);
      while (left.length < n) left.push(side.blankLine);
      while (right.length < n) right.push(side.blankLine);
      return { start: s.start, end: s.end, top: left, bottom: right };
    });
  }
  return segments.map((s) => ({
    start: s.start,
    end: s.end,
    top: linesOf(s.top, o.joinLines, false),
    bottom: linesOf(s.bottom, o.joinLines, false),
  }));
}

function pad(n, size) {
  return String(n).padStart(size, '0');
}

export function formatTime(ms, sep = ',', hourDigits = 2) {
  const t = Math.max(0, Math.round(ms));
  const h = Math.floor(t / 3600000);
  const m = Math.floor(t / 60000) % 60;
  const s = Math.floor(t / 1000) % 60;
  return `${pad(h, hourDigits)}:${pad(m, 2)}:${pad(s, 2)}${sep}${pad(t % 1000, 3)}`;
}

function assTime(ms) {
  const cs = Math.max(0, Math.round(ms / 10));
  const h = Math.floor(cs / 360000);
  const m = Math.floor(cs / 6000) % 60;
  const s = Math.floor(cs / 100) % 60;
  return `${h}:${pad(m, 2)}:${pad(s, 2)}.${pad(cs % 100, 2)}`;
}

function font(text, color) {
  return color ? `<font color="${color}">${text}</font>` : text;
}

function signatureCue(cues, o) {
  if (!o.signature || cues.length === 0) {
    return null;
  }
  const end = cues[cues.length - 1].end;
  return {
    start: end + o.signatureGap,
    end: end + o.signatureTime,
    lines: [o.signatureText, o.signatureUrl],
  };
}

/** Lines of an output cue in SRT (HTML-like tags), as the desktop app. */
export function srtLines(cue, o) {
  if (o.layout === 'side') {
    return cue.top.map((l, i) => font(l, o.topColor) + font(cue.bottom[i], o.bottomColor));
  }
  const top = cue.top.map((l) => font(l, o.topColor));
  const bottom = cue.bottom.map((l) => font(l, o.bottomColor));
  if (o.keepPosition) {
    if (top.length === 0 && bottom.length > 0) top.push(NBSP);
    if (bottom.length === 0 && top.length > 0) bottom.push(NBSP);
  }
  const lines = [...top];
  if (o.separator && top.length && bottom.length) {
    lines.push(o.separatorChar.trim() === '' ? NBSP : o.separatorChar);
  }
  return lines.concat(bottom);
}

export function writeSrt(cues, o) {
  const eol = '\r\n';
  const blocks = [];
  let n = 0;
  for (const c of cues) {
    const lines = srtLines(c, o);
    if (lines.length === 0) continue;
    blocks.push([String(++n), `${formatTime(c.start)} --> ${formatTime(c.end)}`, ...lines].join(eol));
  }
  const sig = signatureCue(cues, o);
  if (sig) {
    blocks.push([String(++n), `${formatTime(sig.start)} --> ${formatTime(sig.end)}`, ...sig.lines].join(eol));
  }
  return blocks.join(eol + eol) + eol + eol;
}

function vttEscape(text) {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/&lt;(\/?[ibu])&gt;/g, '<$1>');
}

export function writeVtt(cues, o) {
  const out = ['WEBVTT', ''];
  if (o.topColor || o.bottomColor) {
    out.push('STYLE');
    if (o.topColor) out.push(`::cue(.top) { color: ${o.topColor}; }`);
    if (o.bottomColor) out.push(`::cue(.bottom) { color: ${o.bottomColor}; }`);
    out.push('');
  }
  const wrap = (text, cls, color) => (color ? `<c.${cls}>${text}</c>` : text);
  const hs = (l) => l.replaceAll(HARD_SPACE, '&nbsp;');
  const sig = signatureCue(cues, o);
  const all = sig ? [...cues, { ...sig, signature: true }] : cues;
  for (const c of all) {
    let lines;
    if (c.signature) {
      lines = c.lines.map(vttEscape);
    } else if (o.layout === 'side') {
      lines = c.top.map((l, i) => wrap(hs(vttEscape(l)), 'top', o.topColor)
        + wrap(hs(vttEscape(c.bottom[i])), 'bottom', o.bottomColor));
    } else {
      const top = c.top.map((l) => wrap(vttEscape(l), 'top', o.topColor));
      const bottom = c.bottom.map((l) => wrap(vttEscape(l), 'bottom', o.bottomColor));
      if (o.keepPosition) {
        if (top.length === 0 && bottom.length > 0) top.push('&nbsp;');
        if (bottom.length === 0 && top.length > 0) bottom.push('&nbsp;');
      }
      lines = [...top];
      if (o.separator && top.length && bottom.length) {
        lines.push(o.separatorChar.trim() === '' ? '&nbsp;' : vttEscape(o.separatorChar));
      }
      lines = lines.concat(bottom);
    }
    if (lines.length === 0) continue;
    out.push(`${formatTime(c.start, '.')} --> ${formatTime(c.end, '.')}`, ...lines, '');
  }
  return out.join('\n');
}

/** "#rrggbb" to the ASS "&H00BBGGRR" notation. */
export function assColor(hex, fallback = '&H00FFFFFF') {
  const m = /^#?([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})$/i.exec(hex || '');
  return m ? `&H00${m[3]}${m[2]}${m[1]}`.toUpperCase() : fallback;
}

function colorTag(hex) {
  return `{\\c${assColor(hex).replace('&H00', '&H')}&}`;
}

function assText(lines) {
  return lines.map((l) => l
    .replace(/<i>/g, '{\\i1}').replace(/<\/i>/g, '{\\i0}')
    .replace(/<b>/g, '{\\b1}').replace(/<\/b>/g, '{\\b0}')
    .replace(/<u>/g, '{\\u1}').replace(/<\/u>/g, '{\\u0}')
    .replace(/<[^>]*>/g, '')
    .replace(/[{}]/g, (ch) => (ch === '{' ? '(' : ')'))
    .replace(/\(\\([ibu][01])\)/g, '{\\$1}'))
    .join('\\N');
}

export function writeAss(cues, o) {
  const size = o.fontSize;
  const styles = [
    ['Top', assColor(o.topColor), o.layout === 'screen' ? 8 : 2],
    ['Bottom', assColor(o.bottomColor), 2],
  ];
  const out = [
    '[Script Info]',
    '; Generated by DualSub online (https://bonigarcia.dev/dualsub/online/)',
    'ScriptType: v4.00+',
    'WrapStyle: 0',
    'ScaledBorderAndShadow: yes',
    'PlayResX: 1280',
    'PlayResY: 720',
    '',
    '[V4+ Styles]',
    'Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding',
    ...styles.map(([name, color, align]) => `Style: ${name},${o.fontFamily},${Math.round(size * 1.8)},${color},&H000000FF,&H00000000,&H80000000,0,0,0,0,100,100,0,0,1,2,1,${align},40,40,30,1`),
    '',
    '[Events]',
    'Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text',
  ];
  const event = (c, style, text) => `Dialogue: 0,${assTime(c.start)},${assTime(c.end)},${style},,0,0,0,,${text}`;
  for (const c of cues) {
    if (o.layout === 'screen') {
      if (c.top.length) out.push(event(c, 'Top', assText(c.top)));
      if (c.bottom.length) out.push(event(c, 'Bottom', assText(c.bottom)));
    } else if (o.layout === 'side') {
      const lines = c.top.map((l, i) => colorTag(o.topColor) + assText([l])
        + colorTag(o.bottomColor) + assText([c.bottom[i]]));
      if (lines.length) out.push(event(c, 'Bottom', lines.join('\\N')));
    } else {
      const parts = [];
      if (c.top.length) parts.push(colorTag(o.topColor) + assText(c.top));
      if (o.separator && c.top.length && c.bottom.length) parts.push(o.separatorChar.trim() || '\\h');
      if (c.bottom.length) parts.push(colorTag(o.bottomColor) + assText(c.bottom));
      if (parts.length) out.push(event(c, 'Bottom', parts.join('\\N')));
    }
  }
  const sig = signatureCue(cues, o);
  if (sig) {
    out.push(event(sig, 'Bottom', `{\\c&HFFFFFF&}${sig.lines.join('\\N')}`));
  }
  return out.join('\r\n') + '\r\n';
}

export function write(cues, o) {
  if (o.format === 'vtt') return writeVtt(cues, o);
  if (o.format === 'ass') return writeAss(cues, o);
  return writeSrt(cues, o);
}

/**
 * Name of the merged file: common beginning of both names, without cutting
 * a word ("Movie.en.srt" + "Movie.es.srt" = "Movie.srt"), as the desktop app.
 */
export function mergedFileName(name1, name2, ext = 'srt', fallback = 'merged') {
  const base = (n) => (n || '').replace(/^.*[\\/]/, '').replace(/\.[^.]{2,4}$/, '');
  const a = base(name1);
  const b = base(name2);
  let i = 0;
  while (i < a.length && i < b.length && a[i] === b[i]) i++;
  let name = a.substring(0, i);
  const word = /[\p{L}\p{N}]/u;
  const cuts = (s) => i > 0 && i < s.length && word.test(s[i - 1]) && word.test(s[i]);
  if (i < a.length || i < b.length) {
    if (cuts(a) || cuts(b)) {
      name = name.replace(/[\p{L}\p{N}]+$/u, '');
    }
    name = name.replace(/[\s._\-([{]+$/, '');
  }
  if (a === b && a !== '') name = a;
  return `${name || fallback}.${ext}`;
}
