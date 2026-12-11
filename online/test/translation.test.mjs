/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  toSource, fromTranslation, splitLine, prepareCues, route, languagesOf, guessLanguage,
  translatedFileName,
} from '../js/core/translation.js';
import { parseSubtitles } from '../js/core/parse.js';

const RES = new URL('../../src/test/resources/', import.meta.url);
const cuesOf = (name) => parseSubtitles(readFileSync(new URL(name, RES), 'utf8'), name).cues;

test('a sentence in two lines is translated as a whole', () => {
  const s = toSource("I told you, I don't\nwant to talk about it.");
  assert.deepEqual(s.parts, ["I told you, I don't want to talk about it."]);
  const text = fromTranslation(s, ['Te lo dije, no quiero hablar de eso.']);
  assert.equal(text, 'Te lo dije,\nno quiero hablar de eso.');
});

test('each line of a dialogue is translated apart', () => {
  const s = toSource('- Hey!\n- What is up?');
  assert.deepEqual(s.parts, ['Hey!', 'What is up?']);
  assert.equal(fromTranslation(s, ['¡Oye!', '¿Qué pasa?']), '- ¡Oye!\n- ¿Qué pasa?');
});

test('tags are removed, but italics are kept', () => {
  const s = toSource('<i>Previously on</i>\n<i><font color="#fff">the show...</font></i>');
  assert.deepEqual(s.parts, ['Previously on the show...']);
  assert.equal(fromTranslation(s, ['Anteriormente...']), '<i>Anteriormente...</i>');
  assert.deepEqual(toSource('{\\an8}Hello').parts, ['Hello']);
});

test('long lines are split near the middle', () => {
  assert.deepEqual(splitLine('Short line'), ['Short line']);
  const [a, b] = splitLine('We need to get out of here, before the police arrive.');
  assert.equal(a, 'We need to get out of here,');
  assert.equal(b, 'before the police arrive.');
});

test('cues are translated once per unique text', () => {
  const cues = [
    { start: 0, end: 1000, text: 'Yes.' },
    { start: 2000, end: 3000, text: '- Yes.\n- No.' },
    { start: 4000, end: 5000, text: '<b></b>' },
  ];
  const { texts, build } = prepareCues(cues);
  assert.deepEqual(texts, ['Yes.', 'No.']);
  const out = build(['Sí.', 'No.']);
  assert.deepEqual(out.map((c) => c.text), ['Sí.', '- Sí.\n- No.']);
  assert.equal(out[1].start, 2000);
});

test('routes use English as pivot', () => {
  const pairs = ['en-es', 'es-en', 'en-fr', 'fr-en'];
  assert.deepEqual(route('es', 'en', pairs), [{ from: 'es', to: 'en' }]);
  assert.deepEqual(route('es', 'fr', pairs), [{ from: 'es', to: 'en' }, { from: 'en', to: 'fr' }]);
  assert.equal(route('es', 'de', pairs), null);
  assert.equal(route('es', 'es', pairs), null);
  assert.deepEqual(languagesOf(['en-es', 'es-en']), { sources: ['en', 'es'], targets: ['en', 'es'] });
  assert.deepEqual(languagesOf(['en-es']), { sources: ['en'], targets: ['es'] });
});

test('the language of a subtitle is guessed', () => {
  const en = cuesOf('Breaking Bad 5x09 - Blood Money (English).srt');
  const es = cuesOf('Breaking Bad 5x09 - Blood Money (Spanish).srt');
  assert.equal(guessLanguage(en, 'Breaking Bad 5x09 - Blood Money (English).srt'), 'en');
  assert.equal(guessLanguage(en, 'movie.srt'), 'en');
  assert.equal(guessLanguage(es, 'movie.srt'), 'es');
  assert.equal(guessLanguage(es, 'movie.es.srt'), 'es');
  assert.equal(guessLanguage([], 'movie.srt'), null);
});

test('the name of a translation replaces the language', () => {
  assert.equal(translatedFileName('Movie (English).srt', 'es'), 'Movie (Spanish).srt');
  assert.equal(translatedFileName('Movie [Spanish].vtt', 'en'), 'Movie (English).srt');
  assert.equal(translatedFileName('movie.en.srt', 'es'), 'movie.es.srt');
  assert.equal(translatedFileName('movie.mkv', 'es'), 'movie.es.srt');
  assert.equal(translatedFileName('Movie (2020).srt', 'es'), 'Movie (2020).es.srt');
});
