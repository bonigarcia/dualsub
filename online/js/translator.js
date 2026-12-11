/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

/**
 * Local translation, in the browser: the engine of Firefox Translations
 * (Bergamot, WebAssembly) with the models of Mozilla. Nothing is sent to any
 * server. The models (about 25 MB per pair of languages) are downloaded from
 * this site the first time and kept in the cache of the browser.
 */

import { route, languagesOf } from './core/translation.js';

const BASE = new URL('../', import.meta.url);
const MODELS = new URL('models/', BASE);
const WORKER = new URL('vendor/bergamot/translator-worker.js', BASE);
const CACHE = 'dualsub-models';
const BATCH = 16;

let indexPromise = null;

/** Index of the models available on the site (models/index.json). */
export function loadIndex() {
  if (!indexPromise) {
    indexPromise = fetch(new URL('index.json', MODELS))
      .then((r) => (r.ok ? r.json() : { models: {} }))
      .catch(() => ({ models: {} }));
  }
  return indexPromise;
}

/** Languages that can be translated: { sources, targets, pairs }. */
export async function availableLanguages() {
  if (typeof WebAssembly !== 'object' || typeof Worker !== 'function') {
    return { sources: [], targets: [], pairs: [] };
  }
  const pairs = Object.keys((await loadIndex()).models);
  return { ...languagesOf(pairs), pairs };
}

/** True when the browser keeps the models of a pair (no download needed). */
export async function isDownloaded(from, to) {
  const index = await loadIndex();
  const models = route(from, to, Object.keys(index.models));
  if (!models || !('caches' in self)) return false;
  const cache = await caches.open(CACHE);
  for (const m of models) {
    for (const file of Object.values(index.models[`${m.from}-${m.to}`].files)) {
      if (!(await cache.match(new URL(file, MODELS)))) return false;
    }
  }
  return true;
}

/** Bytes to download to translate a pair (0 if the models are cached). */
export async function downloadSize(from, to) {
  if (await isDownloaded(from, to)) return 0;
  const index = await loadIndex();
  const models = route(from, to, Object.keys(index.models)) || [];
  return models.reduce((n, m) => n + index.models[`${m.from}-${m.to}`].size, 0);
}

// ------------------------------------------------------------------ download

async function fetchCached(url, onBytes, signal) {
  const cache = 'caches' in self ? await caches.open(CACHE).catch(() => null) : null;
  let res = cache ? await cache.match(url) : null;
  if (!res) {
    res = await fetch(url, { signal });
    if (!res.ok) throw new Error(`HTTP ${res.status} (${url.pathname.split('/').pop()})`);
    const reader = res.body.getReader();
    const chunks = [];
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      chunks.push(value);
      onBytes(value.length);
    }
    const blob = new Blob(chunks);
    if (cache) {
      await cache.put(url, new Response(blob)).catch(() => {});
    }
    return gunzip(blob, url);
  }
  const blob = await res.blob();
  onBytes(blob.size);
  return gunzip(blob, url);
}

async function gunzip(blob, url) {
  if (!url.pathname.endsWith('.gz')) return blob.arrayBuffer();
  const stream = blob.stream().pipeThrough(new DecompressionStream('gzip'));
  return new Response(stream).arrayBuffer();
}

/** Removes from the cache the models that are no longer on the site. */
async function cleanCache(index) {
  if (!('caches' in self)) return;
  const cache = await caches.open(CACHE);
  const current = new Set(Object.values(index.models)
    .flatMap((m) => Object.values(m.files)).map((f) => new URL(f, MODELS).href));
  for (const req of await cache.keys()) {
    if (!current.has(req.url)) await cache.delete(req);
  }
}

// ------------------------------------------------------------------ workers

class Engine {
  constructor() {
    this.worker = new Worker(WORKER);
    this.serial = 0;
    this.pending = new Map();
    this.loaded = new Set();
    this.failed = null;
    this.worker.addEventListener('message', ({ data: { id, result, error } }) => {
      const p = this.pending.get(id);
      if (!p) return;
      this.pending.delete(id);
      if (error) p.reject(Object.assign(new Error(error.message), { name: error.name }));
      else p.resolve(result);
    });
    this.worker.addEventListener('error', (e) => {
      this.failed = new Error(e.message || 'The translation engine could not be started');
      for (const p of this.pending.values()) p.reject(this.failed);
      this.pending.clear();
    });
    this.ready = this.call('initialize', { cacheSize: 0 });
  }

  call(name, ...args) {
    if (this.failed) return Promise.reject(this.failed);
    return new Promise((resolve, reject) => {
      const id = ++this.serial;
      this.pending.set(id, { resolve, reject });
      this.worker.postMessage({ id, name, args });
    });
  }

  async load(key, buffers) {
    await this.ready;
    if (this.loaded.has(key)) return;
    const [from, to] = key.split('-');
    await this.call('loadTranslationModel', { from, to }, buffers);
    this.loaded.add(key);
  }

  terminate() {
    this.worker.terminate();
    const error = Object.assign(new Error('canceled'), { name: 'AbortError' });
    for (const p of this.pending.values()) p.reject(error);
    this.pending.clear();
  }
}

let engines = [];

function poolSize() {
  const cores = navigator.hardwareConcurrency || 2;
  const memory = navigator.deviceMemory || 8;
  if (memory <= 4) return 1;
  return Math.max(1, Math.min(3, cores - 1));
}

/** Stops the engines (to cancel a translation or to free memory). */
export function shutdown() {
  for (const e of engines) e.terminate();
  engines = [];
}

/**
 * Translates a list of texts. `onProgress({ phase, done, total })` is called
 * with phase "download" (bytes), "load" and "translate" (texts).
 */
export async function translateTexts(texts, from, to, { onProgress = () => {}, signal } = {}) {
  const index = await loadIndex();
  const models = route(from, to, Object.keys(index.models));
  if (!models) throw new Error(`${from} → ${to}`);
  const abort = () => shutdown();
  signal?.addEventListener('abort', abort);
  try {
    // Download (or read from the cache) the models
    const keys = models.map((m) => `${m.from}-${m.to}`);
    const total = keys.reduce((n, k) => n + index.models[k].size, 0);
    let done = 0;
    onProgress({ phase: 'download', done, total });
    const buffers = {};
    for (const key of keys) {
      const { files } = index.models[key];
      const get = (f) => fetchCached(new URL(f, MODELS), (n) => {
        done += n;
        onProgress({ phase: 'download', done: Math.min(done, total), total });
      }, signal);
      const [model, shortlist, ...vocabs] = await Promise.all([
        get(files.model), get(files.lex),
        ...(files.vocab ? [get(files.vocab)] : [get(files.srcvocab), get(files.trgvocab)]),
      ]);
      buffers[key] = { model, shortlist, vocabs: vocabs.length === 1 ? [vocabs[0], vocabs[0]] : vocabs };
    }
    cleanCache(index).catch(() => {});
    signal?.throwIfAborted();

    // Start the engines and load the models in them
    onProgress({ phase: 'load', done: 0, total: texts.length });
    const size = Math.min(poolSize(), Math.max(1, Math.ceil(texts.length / (BATCH * 4))));
    while (engines.length < size) engines.push(new Engine());
    const pool = engines.slice(0, size);
    await Promise.all(pool.map((e) => Promise.all(keys.map((k) => e.load(k, buffers[k])))));
    signal?.throwIfAborted();

    // Translate in batches, shared by the engines
    const out = new Array(texts.length);
    let next = 0;
    let translated = 0;
    onProgress({ phase: 'translate', done: 0, total: texts.length });
    await Promise.all(pool.map(async (engine) => {
      while (next < texts.length) {
        const start = next;
        next += BATCH;
        const batch = texts.slice(start, start + BATCH);
        const result = await engine.call('translate', {
          models,
          texts: batch.map((text) => ({ text, html: false })),
        });
        result.forEach((r, k) => {
          out[start + k] = r.target.text;
        });
        translated += batch.length;
        onProgress({ phase: 'translate', done: translated, total: texts.length });
      }
    }));
    return out;
  } catch (e) {
    if (signal?.aborted) throw Object.assign(new Error('canceled'), { name: 'AbortError' });
    throw e;
  } finally {
    signal?.removeEventListener('abort', abort);
  }
}
