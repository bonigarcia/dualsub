/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Text side of the translation of subtitles (no engine here): how the text of
 * each cue is sent to the translator and how the result is turned into lines
 * again, the route of models for a pair of languages, and a guess of the
 * language of a subtitle.
 */

const TAGS = /<\/?[a-z][^>]*>|\{\\[^}]*\}/gi;
const DASH = /^[-–—]\s*/;

/** Longest line (in characters) before a translation is split in two lines. */
export const MAX_LINE = 42;

/**
 * Splits the text of a cue in the sentences to translate. The lines of a
 * sentence are joined (a sentence broken in two lines is translated as a
 * whole), and each line of a dialogue ("- Hi.\n- Hello.") is kept apart.
 * Formatting tags are removed, but an italic cue stays italic.
 */
export function toSource(text) {
  const lines = text.split('\n').map((l) => l.trim()).filter(Boolean);
  const italic = lines.length > 0 && /^<i>/i.test(lines[0]) && /<\/i>$/i.test(lines[lines.length - 1]);
  const plain = lines.map((l) => l.replace(TAGS, '').replace(/\s+/g, ' ').trim()).filter(Boolean);
  const dialogue = plain.length > 1 && plain.every((l) => DASH.test(l));
  const parts = dialogue ? plain.map((l) => l.replace(DASH, '')) : [plain.join(' ')].filter(Boolean);
  return { parts, dialogue, italic, lines: plain.length };
}

/** Builds the text of a cue from the translation of its parts. */
export function fromTranslation(source, translated) {
  let lines;
  if (source.dialogue) {
    lines = translated.map((t) => `- ${t.trim()}`);
  } else {
    const text = (translated[0] || '').trim();
    lines = source.lines > 1 || text.length > MAX_LINE ? splitLine(text) : [text];
  }
  lines = lines.filter(Boolean);
  return (source.italic ? lines.map((l) => `<i>${l}</i>`) : lines).join('\n');
}

/** Splits a line in two lines of similar length (when it is long enough). */
export function splitLine(text, max = MAX_LINE) {
  if (text.length <= max / 2 + 6) return [text];
  const middle = text.length / 2;
  let best = -1;
  for (let i = text.indexOf(' '); i !== -1; i = text.indexOf(' ', i + 1)) {
    // Prefer to break after a punctuation mark
    const bonus = /[,.;:?!]/.test(text[i - 1]) ? text.length / 8 : 0;
    const score = Math.abs(i - middle) - bonus;
    if (best === -1 || score < best.score) best = { i, score };
  }
  if (best === -1) return [text];
  return [text.slice(0, best.i).trim(), text.slice(best.i + 1).trim()];
}

/**
 * Prepares the cues of a subtitle: returns the list of unique texts to
 * translate and a function that builds the translated cues from their
 * translations (in the same order).
 */
export function prepareCues(cues) {
  const sources = cues.map((c) => toSource(c.text));
  const unique = new Map();
  for (const s of sources) {
    for (const p of s.parts) if (!unique.has(p)) unique.set(p, unique.size);
  }
  const texts = [...unique.keys()];
  const build = (translations) => cues.map((c, k) => ({
    ...c,
    text: fromTranslation(sources[k], sources[k].parts.map((p) => translations[unique.get(p)])),
  })).filter((c) => c.text);
  return { texts, build };
}

/**
 * Models needed to translate from one language to another, given the pairs
 * available ("en-es"...): the direct pair, or two pairs through English.
 * Returns null when there is no route.
 */
export function route(from, to, pairs) {
  if (from === to) return null;
  const has = (a, b) => pairs.includes(`${a}-${b}`);
  if (has(from, to)) return [{ from, to }];
  if (from !== 'en' && to !== 'en' && has(from, 'en') && has('en', to)) {
    return [{ from, to: 'en' }, { from: 'en', to }];
  }
  return null;
}

/** Languages that can be translated (as source and as target). */
export function languagesOf(pairs) {
  const sources = new Set();
  const targets = new Set();
  const all = new Set(pairs.flatMap((p) => p.split('-')));
  for (const a of all) {
    for (const b of all) {
      if (route(a, b, pairs)) {
        sources.add(a);
        targets.add(b);
      }
    }
  }
  return { sources: [...sources].sort(), targets: [...targets].sort() };
}

const NAMES = {
  en: /\b(english|eng|ingl[eé]s)\b|[._-]en$/i,
  es: /\b(spanish|spa|esp|español|espanol|castellano|latino)\b|[._-]es$/i,
  fr: /\b(french|fre|fra|français|francais|franc[eé]s)\b|[._-]fr$/i,
  de: /\b(german|ger|deu|deutsch|alem[aá]n)\b|[._-]de$/i,
  it: /\b(italian|ita|italiano)\b|[._-]it$/i,
  pt: /\b(portuguese|por|portugu[eê]s)\b|[._-](pt|pt-br)$/i,
};

const WORDS = {
  en: ['the', 'you', 'and', 'is', 'to', 'what', 'it', 'that', 'this', 'of', 'have', 'are', 'we', 'your', 'my', 'was'],
  es: ['que', 'de', 'no', 'el', 'la', 'es', 'y', 'en', 'lo', 'un', 'por', 'qué', 'me', 'se', 'los', 'una', 'está'],
  fr: ['le', 'de', 'je', 'est', 'pas', 'vous', 'la', 'et', 'que', 'les', 'un', 'il', 'tu', 'ce', 'qui', 'une'],
  de: ['ich', 'die', 'der', 'und', 'nicht', 'das', 'ist', 'du', 'sie', 'es', 'zu', 'wir', 'ein', 'mit', 'den'],
  it: ['non', 'che', 'di', 'è', 'il', 'la', 'un', 'per', 'mi', 'ho', 'sono', 'ti', 'cosa', 'una', 'questo'],
  pt: ['que', 'não', 'de', 'o', 'a', 'é', 'um', 'e', 'você', 'eu', 'do', 'para', 'se', 'uma', 'isso', 'em'],
};

/**
 * Guesses the language of a subtitle, from its name ("Movie (English).srt",
 * "movie.es.srt") or else from its most common words. Returns null when it
 * cannot tell.
 */
export function guessLanguage(cues, fileName = '') {
  const base = fileName.replace(/\.[^.]+$/, '');
  for (const [lang, re] of Object.entries(NAMES)) {
    if (re.test(base)) return lang;
  }
  const counts = new Map();
  for (const c of cues.slice(0, 400)) {
    for (const w of c.text.replace(TAGS, ' ').toLowerCase().split(/[^\p{L}]+/u)) {
      if (w) counts.set(w, (counts.get(w) || 0) + 1);
    }
  }
  let best = null;
  let bestScore = 0;
  for (const [lang, words] of Object.entries(WORDS)) {
    const score = words.reduce((n, w) => n + (counts.get(w) || 0), 0);
    if (score > bestScore) {
      best = lang;
      bestScore = score;
    }
  }
  return bestScore >= 5 ? best : null;
}

/**
 * Name of the translation of a subtitle: "Movie (English).srt" gives
 * "Movie (Spanish).srt" and "movie.en.srt" gives "movie.es.srt".
 */
export function translatedFileName(name, to) {
  const base = name.replace(/^.*[\\/]/, '').replace(/\.[^.]{2,4}$/, '');
  const marker = base.match(/^(.*?)\s*[([]\s*([^()[\]]+?)\s*[)\]]$/);
  if (marker && Object.values(NAMES).some((re) => re.test(` ${marker[2]} `))) {
    const english = new Intl.DisplayNames(['en'], { type: 'language' }).of(to);
    return `${marker[1]} (${english}).srt`;
  }
  const code = base.match(/^(.*)[._-]([a-z]{2,3}(-[a-z]{2})?)$/i);
  if (code && Object.values(NAMES).some((re) => re.test(`x.${code[2]}`))) {
    return `${code[1]}.${to}.srt`;
  }
  return `${base}.${to}.srt`;
}
