/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Character encoding: detection of the input (BOM, strict UTF-8 and, when
 * that fails, jschardet loaded on demand) and encoding of the output.
 */

/** Encodings offered for input and output (labels of the Encoding API). */
export const ENCODINGS = [
  'utf-8', 'utf-16le', 'utf-16be',
  'windows-1252', 'iso-8859-1', 'iso-8859-15', 'windows-1250', 'iso-8859-2',
  'windows-1251', 'koi8-r', 'iso-8859-5', 'windows-1253', 'iso-8859-7',
  'windows-1254', 'iso-8859-9', 'windows-1255', 'iso-8859-8', 'windows-1256',
  'iso-8859-6', 'windows-1257', 'iso-8859-13', 'windows-1258', 'windows-874',
  'shift_jis', 'euc-jp', 'iso-2022-jp', 'gbk', 'gb18030', 'big5', 'euc-kr',
];

/** Names reported by jschardet mapped to Encoding API labels. */
const CHARDET_LABELS = {
  ascii: 'utf-8',
  'utf-8': 'utf-8',
  'utf-16le': 'utf-16le',
  'utf-16be': 'utf-16be',
  'windows-1252': 'windows-1252',
  'iso-8859-1': 'windows-1252',
  'iso-8859-2': 'iso-8859-2',
  'windows-1250': 'windows-1250',
  'windows-1251': 'windows-1251',
  'koi8-r': 'koi8-r',
  'maccyrillic': 'x-mac-cyrillic',
  'ibm866': 'ibm866',
  'ibm855': 'windows-1251',
  'iso-8859-5': 'iso-8859-5',
  'iso-8859-7': 'iso-8859-7',
  'windows-1253': 'windows-1253',
  'iso-8859-8': 'iso-8859-8',
  'windows-1255': 'windows-1255',
  'iso-8859-9': 'windows-1254',
  'windows-1254': 'windows-1254',
  'tis-620': 'windows-874',
  'shift_jis': 'shift_jis',
  'euc-jp': 'euc-jp',
  'iso-2022-jp': 'iso-2022-jp',
  'gb2312': 'gbk',
  'gb18030': 'gb18030',
  'big5': 'big5',
  'euc-kr': 'euc-kr',
  'euc-tw': 'big5',
};

let chardet = null;

async function loadChardet() {
  if (!chardet) {
    const url = new URL('../../vendor/jschardet.esm.min.js', import.meta.url);
    const mod = await import(url.href);
    chardet = mod.default ?? mod;
  }
  return chardet;
}

function bomEncoding(bytes) {
  if (bytes[0] === 0xEF && bytes[1] === 0xBB && bytes[2] === 0xBF) return 'utf-8';
  if (bytes[0] === 0xFF && bytes[1] === 0xFE) return 'utf-16le';
  if (bytes[0] === 0xFE && bytes[1] === 0xFF) return 'utf-16be';
  return null;
}

/** UTF-16 without BOM: many zero bytes in odd (LE) or even (BE) positions. */
function utf16WithoutBom(bytes) {
  const n = Math.min(bytes.length, 4000) & ~1;
  if (n < 8) return null;
  let even = 0;
  let odd = 0;
  for (let i = 0; i < n; i += 2) {
    if (bytes[i] === 0) even++;
    if (bytes[i + 1] === 0) odd++;
  }
  const half = n / 2;
  if (odd > half * 0.4 && even < half * 0.05) return 'utf-16le';
  if (even > half * 0.4 && odd < half * 0.05) return 'utf-16be';
  return null;
}

function isUtf8(bytes) {
  try {
    new TextDecoder('utf-8', { fatal: true }).decode(bytes);
    return true;
  } catch {
    return false;
  }
}

/** Guesses the encoding of a subtitle file. */
export async function detectEncoding(bytes) {
  const bom = bomEncoding(bytes) || utf16WithoutBom(bytes);
  if (bom) {
    return { encoding: bom, confidence: 1 };
  }
  if (isUtf8(bytes)) {
    return { encoding: 'utf-8', confidence: 1 };
  }
  try {
    const detector = await loadChardet();
    // jschardet works with "binary strings" (one char per byte)
    let binary = '';
    const sample = bytes.subarray(0, 256 * 1024);
    for (let i = 0; i < sample.length; i += 8192) {
      binary += String.fromCharCode.apply(null, sample.subarray(i, i + 8192));
    }
    const result = detector.detect(binary) || {};
    const name = (result.encoding || '').toLowerCase();
    const label = CHARDET_LABELS[name];
    if (label && label !== 'utf-8') {
      return { encoding: label, confidence: result.confidence ?? 0 };
    }
  } catch (e) {
    console.warn('Encoding detection failed', e);
  }
  return { encoding: 'windows-1252', confidence: 0 };
}

export function decode(bytes, encoding) {
  return new TextDecoder(encoding).decode(bytes).replace(/^﻿/, '');
}

/** Output encodings (single-byte ones are encoded with a reverse table). */
export const OUTPUT_ENCODINGS = [
  'utf-8', 'utf-8-bom', 'utf-16le',
  'windows-1252', 'iso-8859-1', 'iso-8859-15', 'windows-1250', 'iso-8859-2',
  'windows-1251', 'koi8-r', 'windows-1253', 'windows-1254', 'windows-1255',
  'windows-1256', 'windows-1257', 'windows-1258', 'windows-874',
];

const tables = new Map();

function reverseTable(encoding) {
  if (!tables.has(encoding)) {
    const table = new Map();
    const all = new Uint8Array(256).map((_, i) => i);
    const chars = new TextDecoder(encoding).decode(all);
    // iso-8859-1 is windows-1252 in the Encoding API: use the real one
    for (let i = 0; i < 256; i++) {
      const ch = encoding === 'iso-8859-1' ? String.fromCharCode(i) : chars[i];
      if (ch !== '�' && !table.has(ch)) table.set(ch, i);
    }
    tables.set(encoding, table);
  }
  return tables.get(encoding);
}

/** Encodes a text. Characters not available are replaced by "?". */
export function encode(text, encoding) {
  if (encoding === 'utf-8' || encoding === 'utf-8-bom') {
    const body = new TextEncoder().encode(text);
    if (encoding === 'utf-8') return body;
    const out = new Uint8Array(body.length + 3);
    out.set([0xEF, 0xBB, 0xBF]);
    out.set(body, 3);
    return out;
  }
  if (encoding === 'utf-16le') {
    const out = new Uint8Array(2 + text.length * 2);
    out[0] = 0xFF;
    out[1] = 0xFE;
    for (let i = 0; i < text.length; i++) {
      const c = text.charCodeAt(i);
      out[2 + i * 2] = c & 0xFF;
      out[3 + i * 2] = c >> 8;
    }
    return out;
  }
  const table = reverseTable(encoding);
  const chars = [...text];
  const out = new Uint8Array(chars.length);
  chars.forEach((ch, i) => {
    const b = table.get(ch);
    out[i] = b === undefined ? 0x3F : b;
  });
  return out;
}
