// Parity with the desktop application: for subtitles with the same timing,
// the output must be the one of the Java tests (src/test/resources/merge).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseSrt } from '../js/core/parse.js';
import { merge } from '../js/core/merge.js';
import { layout, write, DEFAULT_FORMAT_OPTIONS } from '../js/core/format.js';

const here = path.dirname(fileURLToPath(import.meta.url));
const expectedDir = path.join(here, '..', '..', 'src', 'test', 'resources', 'merge');

const LEFT = '1\n00:00:01,000 --> 00:00:03,000\nHello there\n\n'
  + '2\n00:00:05,000 --> 00:00:07,500\nThis line is long enough to be split in several lines\n\n'
  + '3\n00:00:10,000 --> 00:00:12,000\nFirst line\nSecond line\n\n'
  + '4\n00:00:20,000 --> 00:00:21,000\nOnly on the left\n';
const RIGHT = '1\n00:00:01,000 --> 00:00:03,000\nHola\n\n'
  + '2\n00:00:05,000 --> 00:00:07,500\nEsta línea es suficientemente larga para partirla\n\n'
  + '3\n00:00:10,000 --> 00:00:12,000\nPrimera\n\n'
  + '4\n00:00:30,000 --> 00:00:31,000\nSolo a la derecha\n';

// Same settings as the Java test: width 600, guard 40, 10 px per character
function run(format, left = LEFT, right = RIGHT) {
  const o = {
    ...DEFAULT_FORMAT_OPTIONS, width: 600, guard: 40, separatorChar: '|',
    topColor: null, bottomColor: null, ...format,
  };
  const segments = merge(parseSrt(left), parseSrt(right), { persistence: 0 });
  return write(layout(segments, o, (s) => s.length * 10), o);
}

function expected(name) {
  return fs.readFileSync(path.join(expectedDir, name), 'utf8');
}

test('side by side with spaces', () => {
  assert.equal(run({ layout: 'side' }), expected('vertical-space.srt'));
});

test('side by side with hard spaces and separator', () => {
  assert.equal(run({ layout: 'side', hardSpace: true, separator: true }),
    expected('vertical-hardspace-separator.srt'));
});

test('stacked', () => {
  assert.equal(run({ layout: 'stacked' }), expected('horizontal.srt'));
});

test('stacked with separator and colors', () => {
  assert.equal(run({
    layout: 'stacked', separator: true, topColor: '#ffff00', bottomColor: '#ffffff',
  }), expected('horizontal-separator-colors.srt'));
});

test('single subtitle (stacked)', () => {
  assert.equal(run({ layout: 'stacked', signatureText: 'Subtitles translated by DualSub' }, LEFT, ''),
    expected('single.srt'));
});
