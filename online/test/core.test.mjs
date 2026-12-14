import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseSrt, parseVtt, parseAss, parseSubtitles } from '../js/core/parse.js';
import { merge, estimateOffset, mergeStats, extendSegments } from '../js/core/merge.js';
import { detectEncoding, decode, encode } from '../js/core/encoding.js';
import {
  layout, write, writeVtt, writeAss, mergedFileName, formatTime, DEFAULT_FORMAT_OPTIONS,
} from '../js/core/format.js';
import { MkvFile } from '../js/core/mkv.js';

const here = path.dirname(fileURLToPath(import.meta.url));
const resources = path.join(here, '..', '..', 'src', 'test', 'resources');
const read = (name) => new Uint8Array(fs.readFileSync(path.join(resources, name)));

async function load(name) {
  const bytes = read(name);
  const { encoding } = await detectEncoding(bytes);
  return parseSubtitles(decode(bytes, encoding), name).cues;
}

const srt = (...cues) => cues.map(([s, e, t], i) => `${i + 1}\n${formatTime(s)} --> ${formatTime(e)}\n${t}\n`).join('\n');

// ---------------------------------------------------------------- parsers

test('SRT parser tolerates sloppy files', () => {
  const text = '﻿1\r\n00:00:01.5 --> 00:00:02,000 X1:10\r\n<i>Hi</i>\r\n'
    + '2\r\n00:00:03,000 --> 00:00:04,000\r\nNo blank line before\r\n'
    + '\r\n\r\n100:00:00,000 --> 100:00:01,000\r\nLong movie\r\n\r\n'
    + '4\n00:00:05,000 --> 00:00:05,000\nZero duration\n';
  const cues = parseSrt(text);
  assert.deepEqual(cues.map((c) => [c.start, c.end, c.text]), [
    [1500, 2000, '<i>Hi</i>'],
    [3000, 4000, 'No blank line before'],
    [5000, 5000, 'Zero duration'],
    [360000000, 360001000, 'Long movie'],
  ]);
});

test('WebVTT parser', () => {
  const text = 'WEBVTT - title\n\nNOTE a comment\n00:00:01.000 --> 00:00:02.000\n\n'
    + 'STYLE\n::cue { color: red }\n\n'
    + 'id-1\n00:01.000 --> 00:02.500 align:start\n<v Bob>Hello &amp; <c.loud>bye</c>\nsecond\n\n'
    + '01:00:00.000 --> 01:00:01.000\nAn hour\n';
  assert.deepEqual(parseVtt(text), [
    { start: 1000, end: 2500, text: 'Hello & bye\nsecond' },
    { start: 3600000, end: 3601000, text: 'An hour' },
  ]);
  assert.equal(parseSubtitles(text).format, 'vtt');
});

test('ASS parser', () => {
  const text = '[Script Info]\nTitle: x\n\n[Events]\n'
    + 'Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n'
    + 'Dialogue: 0,0:00:02.00,0:00:03.50,Default,,0,0,0,,{\\i1}Hi{\\i0}, there\\Nline 2\n'
    + 'Comment: 0,0:00:04.00,0:00:05.00,Default,,0,0,0,,ignored\n'
    + 'Dialogue: 0,0:00:01.00,0:00:01.50,Default,,0,0,0,,{\\p1}m 0 0 l 10 10{\\p0}\n'
    + 'Dialogue: 0,0:00:00.10,0:00:00.90,Default,,0,0,0,,First\n';
  assert.deepEqual(parseAss(text), [
    { start: 100, end: 900, text: 'First' },
    { start: 2000, end: 3500, text: 'Hi, there\nline 2' },
  ]);
  assert.equal(parseSubtitles(text).format, 'ass');
});

// ---------------------------------------------------------------- merge

const TOP = parseSrt(srt([1000, 2000, 'One'], [4000, 6000, 'Two'], [6500, 8000, 'Three'], [12000, 13000, 'Four']));
const BOTTOM = parseSrt(srt([1000, 2000, 'Uno'], [3800, 7000, 'Dos y tres'], [9000, 10000, 'Entre medias'], [12000, 13000, 'Cuatro']));
const NO_PERSISTENCE = { persistence: 0 };

test('identical timings give one bilingual segment per cue', () => {
  const segs = merge(TOP.slice(0, 1), BOTTOM.slice(0, 1), NO_PERSISTENCE);
  assert.deepEqual(segs, [{ start: 1000, end: 2000, top: ['One'], bottom: ['Uno'] }]);
});

test('snap strategies choose the start of the segment', () => {
  const start = (strategy) => merge(TOP, BOTTOM, { ...NO_PERSISTENCE, strategy })
    .find((s) => s.top.includes('Two')).start;
  assert.equal(start('auto'), 3800);
  assert.equal(start('max'), 3800);
  assert.equal(start('min'), 4000);
  assert.equal(start('top'), 4000);
  assert.equal(start('bottom'), 3800);
});

test('one cue in a language and two in the other are never piled up', () => {
  const segs = merge(TOP, BOTTOM, NO_PERSISTENCE);
  assert.deepEqual(segs.map((s) => [s.start, s.end, s.top.join('|'), s.bottom.join('|')]), [
    [1000, 2000, 'One', 'Uno'],
    [3800, 6500, 'Two', 'Dos y tres'],
    [6500, 8000, 'Three', 'Dos y tres'],
    [9000, 10000, '', 'Entre medias'],
    [12000, 13000, 'Four', 'Cuatro'],
  ]);
});

test('sentences timed differently in each language are not piled up', () => {
  const top = parseSrt(srt(
    [34666, 36200, 'Cariño, ¿qué haces?'], [36300, 38400, 'Busco el aloe yodado.'],
    [38500, 40100, 'No está aquí.'], [40200, 43000, 'Ya, porque ese no es su sitio.'],
    [43916, 46500, '¿Esperas 12 segundos y te lo busco?'], [46700, 48900, 'Doce segundos es muy específico.'],
  ));
  const bottom = parseSrt(srt(
    [34900, 38000, 'Babe, what are you doing?\nI\'m looking for the aloe iodine.'],
    [38900, 42800, 'It\'s not here.\nYeah, because that\'s not where it is.'],
    [44300, 47300, 'Babe, c-can you give me 12 seconds,\nand I will come and get it for you?'],
    [47400, 49438, 'Twelve seconds is specific.'],
  ));
  const segs = merge(top, bottom);
  assert.ok(segs.every((s) => s.top.length <= 1 && s.bottom.length <= 1));
  assert.ok(segs.every((s, i) => i === 0 || segs[i - 1].end <= s.start));
  // Every sentence is shown, next to its translation
  for (const c of top) {
    assert.ok(segs.some((s) => s.top[0] === c.text && s.bottom.length === 1), c.text);
  }
  for (const c of bottom) {
    assert.ok(segs.some((s) => s.bottom[0] === c.text && s.top.length === 1), c.text);
  }
});

test('contiguous cues split differently in each language pair one to one', () => {
  // Same structure as a real pair: one track is contiguous (end = next start - 1)
  const top = parseSrt(srt(
    [16124, 18625, 'PLANET 9'], [34666, 35875, 'A1'], [35958, 37666, 'A2'], [38625, 39625, 'A3'],
    [39708, 41583, 'A4'], [43916, 46833, 'A5'], [46916, 48583, 'A6'], [49458, 51125, 'A7'],
  ));
  const bottom = parseSrt(srt(
    [34583, 35874, 'B1'], [35875, 37624, 'B2'], [37625, 39374, 'B3'], [39375, 41540, 'B4'],
    [43750, 45499, 'B5a'], [45500, 46832, 'B5b'], [46833, 48750, 'B6'], [49500, 51125, 'B7'],
  ));
  assert.deepEqual(merge(top, bottom).map((s) => `${s.top.join('|')}/${s.bottom.join('|')}`),
    ['PLANET 9/', 'A1/B1', 'A2/B2', 'A3/B3', 'A4/B4', 'A5/B5a', 'A5/B5b', 'A6/B6', 'A7/B7']);
});

test('a missing translation is held while its sentence is still there', () => {
  const top = parseSrt(srt([0, 4000, 'A long sentence']));
  const bottom = parseSrt(srt([0, 2500, 'Una frase larga'], [6000, 7000, 'Otra']));
  assert.deepEqual(merge(top, bottom, NO_PERSISTENCE).map((s) => [s.start, s.end, s.bottom.join('|')]),
    [[0, 4000, 'Una frase larga'], [6000, 7000, 'Otra']]);
  const far = parseSrt(srt([0, 1000, 'Una frase larga'], [6000, 7000, 'Otra']));
  assert.deepEqual(merge(top, far, { ...NO_PERSISTENCE, maxHold: 2000 }).map((s) => [s.start, s.end, s.bottom.join('|')]),
    [[0, 1000, 'Una frase larga'], [1000, 4000, ''], [6000, 7000, 'Otra']]);
});

test('without snap, absorption nor fill it is a plain event sweep', () => {
  const segs = merge(TOP, BOTTOM, { ...NO_PERSISTENCE, snap: 0, minDuration: 0, maxHold: 0 });
  assert.deepEqual(segs.slice(1, 5).map((s) => [s.start, s.end]),
    [[3800, 4000], [4000, 6000], [6000, 6500], [6500, 7000]]);
});

test('repeated texts are kept apart (cues have ids)', () => {
  const top = parseSrt(srt([0, 2000, 'Yes.'], [1000, 3000, 'Yes.']));
  const segs = merge(top, [], { ...NO_PERSISTENCE, minDuration: 0 });
  assert.deepEqual(segs.map((s) => [s.start, s.end, s.top.length]), [[0, 1000, 1], [1000, 2000, 2], [2000, 3000, 1]]);
});

test('an empty track gives the other one as it is', () => {
  const segs = merge([], TOP, NO_PERSISTENCE);
  assert.equal(segs.length, TOP.length);
  assert.ok(segs.every((s) => s.top.length === 0 && s.bottom.length === 1));
});

test('persistence extends segments but never shortens them', () => {
  const seg = (start, end, text) => ({ start, end, top: [{ text }], bottom: [] });
  const out = extendSegments([seg(0, 1000, 'a'), seg(1500, 2000, 'b\nc'), seg(2000, 3000, 'd'),
    seg(9000, 9500, 'e')], 1000, true, 20);
  assert.deepEqual(out.map((s) => s.end), [1480, 2000, 4000, 10500]);
});

test('offsets move the tracks and can be estimated', async () => {
  const top = await load('Django Unchained (English).srt');
  const bottom = await load('Django Unchained (Spanish).srt');
  const shifted = bottom.map((c) => ({ ...c, start: c.start + 2500, end: c.end + 2500 }));
  const natural = estimateOffset(top, bottom); // ~100 ms in this pair
  const offset = estimateOffset(top, shifted);
  assert.ok(Math.abs(natural) < 200, `natural offset ${natural}`);
  assert.ok(Math.abs(offset - natural + 2500) < 50, `offset ${offset}`);
  const segs = merge(TOP, BOTTOM.map((c) => ({ ...c, start: c.start + 2500, end: c.end + 2500 })),
    { ...NO_PERSISTENCE, offsetBottom: -2500 });
  assert.deepEqual(segs, merge(TOP, BOTTOM, NO_PERSISTENCE));
});

test('real subtitles timed independently have no micro segments', async () => {
  const top = await load('Django Unchained (English).srt');
  const bottom = await load('Django Unchained (Spanish).srt');
  const pure = mergeStats(merge(top, bottom, { snap: 0, minDuration: 0, maxHold: 0, persistence: 0 }));
  const smart = mergeStats(merge(top, bottom));
  assert.ok(pure.short > 3000, `pure sweep: ${pure.short}`);
  assert.equal(smart.short, 0);
  assert.ok(smart.bilingual > 0.9);
  assert.ok(smart.segments < pure.segments / 2);
});

test('real subtitles timed independently are never piled up', async () => {
  for (const name of ['Django Unchained', 'Game of Thrones 1x01 - Winter Is Coming', 'Exceptions']) {
    const top = await load(`${name} (English).srt`);
    const bottom = await load(`${name} (Spanish).srt`);
    for (const strategy of ['auto', 'top', 'bottom', 'min']) {
      const segs = merge(top, bottom, { strategy });
      const piled = segs.filter((s) => s.top.length > 1 || s.bottom.length > 1);
      assert.equal(piled.length, 0, `${name} ${strategy}: ${JSON.stringify(piled[0])}`);
    }
  }
});

// ---------------------------------------------------------------- encoding

test('encodings are detected', async () => {
  assert.equal((await detectEncoding(read('Django Unchained (Spanish).srt'))).encoding, 'utf-8');
  const latin = read('Breaking Bad 5x09 - Blood Money (Spanish).srt');
  const { encoding } = await detectEncoding(latin);
  assert.equal(encoding, 'windows-1252');
  assert.match(decode(latin, encoding), /ñ/);
  const utf16 = encode('1\n00:00:01,000 --> 00:00:02,000\nÑandú\n', 'utf-16le');
  assert.equal((await detectEncoding(utf16)).encoding, 'utf-16le');
  assert.match(decode(utf16, 'utf-16le'), /^1\n.*Ñandú/s);
  assert.equal((await detectEncoding(utf16.subarray(2))).encoding, 'utf-16le');
});

test('single-byte output encodings replace missing characters', () => {
  assert.deepEqual([...encode('Hola €ñ', 'iso-8859-1')], [72, 111, 108, 97, 32, 63, 241]);
  assert.deepEqual([...encode('€', 'windows-1252')], [0x80]);
  assert.deepEqual([...encode('a', 'utf-8-bom')], [0xEF, 0xBB, 0xBF, 97]);
});

test('a UTF-8 file with BOM is detected and read without the BOM', async () => {
  const bytes = encode('1\n00:00:01,000 --> 00:00:02,000\nCañón\n', 'utf-8-bom');
  const { encoding } = await detectEncoding(bytes);
  assert.equal(encoding, 'utf-8');
  assert.match(decode(bytes, encoding), /^1\n.*Cañón/s);
});

// ---------------------------------------------------------------- output

const SEGMENTS = [
  { start: 1000, end: 2000, top: ['<i>One</i>'], bottom: ['Uno'] },
  { start: 3000, end: 4000, top: ['Only top'], bottom: [] },
];

test('WebVTT output uses classes for colors', () => {
  const o = { ...DEFAULT_FORMAT_OPTIONS, format: 'vtt', topColor: '#ffffff', signature: false };
  assert.equal(writeVtt(layout(SEGMENTS, o), o), 'WEBVTT\n\nSTYLE\n::cue(.top) { color: #ffffff; }\n'
    + '::cue(.bottom) { color: #ffd966; }\n\n00:00:01.000 --> 00:00:02.000\n<c.top><i>One</i></c>\n'
    + '<c.bottom>Uno</c>\n\n00:00:03.000 --> 00:00:04.000\n<c.top>Only top</c>\n');
});

test('ASS output with each language at one edge of the screen', () => {
  const o = { ...DEFAULT_FORMAT_OPTIONS, format: 'ass', layout: 'screen', signature: false };
  const ass = writeAss(layout(SEGMENTS, o), o);
  assert.match(ass, /Style: Top,Arial,45,&H00FFFFFF,.*,8,40,40,30,1/);
  assert.match(ass, /Style: Bottom,Arial,45,&H0066D9FF,.*,2,40,40,30,1/);
  assert.match(ass, /Dialogue: 0,0:00:01.00,0:00:02.00,Top,,0,0,0,,\{\\i1\}One\{\\i0\}\r\n/);
  assert.match(ass, /Dialogue: 0,0:00:01.00,0:00:02.00,Bottom,,0,0,0,,Uno\r\n/);
  assert.equal(parseAss(ass).length, 3);
});

test('stacked output can keep the position of a missing language', () => {
  const o = { ...DEFAULT_FORMAT_OPTIONS, keepPosition: true, bottomColor: null, signature: false };
  assert.match(write(layout(SEGMENTS, o), o), /Only top\r\n&nbsp;\r\n/);
});

test('merged file name keeps the common part of both names', () => {
  assert.equal(mergedFileName('Movie.2019.720p.en.srt', 'Movie.2019.720p.es.srt'), 'Movie.2019.720p.srt');
  assert.equal(mergedFileName('Show (English).srt', 'Show (Spanish).srt'), 'Show.srt');
  assert.equal(mergedFileName('a.srt', 'b.srt', 'vtt'), 'merged.vtt');
  assert.equal(mergedFileName('Film.mkv', 'Film.mkv', 'srt'), 'Film.srt');
});

// ---------------------------------------------------------------- MKV

for (const name of ['sample.mkv', 'sample-unknown-size.mkv']) {
  test(`MKV subtitle tracks (${name})`, async () => {
    const mkv = await MkvFile.open(new Blob([read(`mkv/${name}`)]));
    assert.deepEqual(mkv.tracks.map((t) => [t.number, t.language, t.kind]), [[3, 'eng', 'srt'], [4, 'spa', 'ass']]);
    const cues = await mkv.extract();
    assert.deepEqual(cues.get(3)[0], { start: 1000, end: 3500, text: 'Hello, <i>world</i>!' });
    assert.deepEqual(cues.get(3)[2], { start: 65250, end: 67000, text: 'Late subtitle' });
    // The ASS drawing is discarded
    assert.deepEqual(cues.get(4).map((c) => c.text),
      ['¡Hola, mundo!', 'Segunda línea uno\nSegunda línea dos', 'Subtítulo tardío']);
  });
}

test('MKV WebVTT track', async () => {
  const mkv = await MkvFile.open(new Blob([read('mkv/sample-live.mkv')]));
  const vtt = mkv.tracks[2];
  assert.deepEqual([vtt.language, vtt.kind, mkv.tracks.length], ['fre', 'vtt', 3]);
  const cues = (await mkv.extract([vtt.number])).get(vtt.number);
  assert.equal(cues.length, 3);
  assert.deepEqual(cues[0], { start: 1000, end: 3500, text: 'Hello, <i>world</i>!' });
});

test('not a Matroska file', async () => {
  await assert.rejects(MkvFile.open(new Blob([read('Exceptions (English).srt')])), /EBML/);
});
