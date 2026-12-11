/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

// Downloads the translation models of Firefox Translations (Mozilla, MPL-2.0)
// used by the local translation of DualSub online, and writes models/index.json.
// The Mozilla bucket has no CORS headers, so the models are served from the
// same site as the page (they are deployed to gh-pages, not kept in master).
//
// Usage: node tools/fetch-models.mjs [pairs...]   (default: en-es es-en)

import { mkdir, writeFile, readdir, rm } from 'node:fs/promises';
import { join, dirname, basename } from 'node:path';
import { fileURLToPath } from 'node:url';

const REGISTRY = 'https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data';
const OUT = join(dirname(fileURLToPath(import.meta.url)), '..', 'models');
const pairs = process.argv.slice(2).length ? process.argv.slice(2) : ['en-es', 'es-en'];

const db = await (await fetch(`${REGISTRY}/db/models.json`)).json();
const index = { source: `${REGISTRY}/db/models.json`, license: 'MPL-2.0', models: {} };

for (const pair of pairs) {
  const candidates = (db.models[pair] || []).filter((m) => m.releaseStatus === 'Release');
  if (!candidates.length) throw new Error(`No released model for ${pair}`);
  const model = candidates[0];
  const run = model.files.model.path.split('/')[2];
  const dir = join(OUT, pair, run);
  await mkdir(dir, { recursive: true });
  const entry = { from: model.sourceLanguage, to: model.targetLanguage, files: {}, size: 0 };
  const files = { model: model.files.model, lex: model.files.lexicalShortlist };
  if (model.files.vocab) files.vocab = model.files.vocab;
  else {
    files.srcvocab = model.files.srcVocab;
    files.trgvocab = model.files.trgVocab;
  }
  for (const [kind, file] of Object.entries(files)) {
    const res = await fetch(`${REGISTRY}/${file.path}`);
    if (!res.ok) throw new Error(`${res.status} ${file.path}`);
    const bytes = new Uint8Array(await res.arrayBuffer());
    await writeFile(join(dir, basename(file.path)), bytes);
    entry.files[kind] = `${pair}/${run}/${basename(file.path)}`;
    entry.size += bytes.length;
    console.log(`${entry.files[kind]} ${(bytes.length / 1e6).toFixed(1)} MB`);
  }
  index.models[pair] = entry;
  // Old versions of this pair
  for (const old of await readdir(join(OUT, pair))) {
    if (old !== run) await rm(join(OUT, pair, old), { recursive: true });
  }
}

await writeFile(join(OUT, 'index.json'), `${JSON.stringify(index, null, 2)}\n`);
console.log(`Written ${join(OUT, 'index.json')}`);
