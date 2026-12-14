/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import { parseSubtitles } from './core/parse.js';
import { merge, estimateOffset, mergeStats, DEFAULT_MERGE_OPTIONS } from './core/merge.js';
import {
  layout, write, mergedFileName, formatTime, DEFAULT_FORMAT_OPTIONS,
} from './core/format.js';
import {
  detectEncoding, decode, encode, ENCODINGS, OUTPUT_ENCODINGS,
} from './core/encoding.js';
import { MkvFile, isMkvName, trackLabel } from './core/mkv.js';
import { setLanguage, getLanguage, t, languageName } from './i18n.js';
import {
  prepareCues, guessLanguage, route, translatedFileName,
} from './core/translation.js';
import {
  availableLanguages, downloadSize, translateTexts,
} from './translator.js';

const STORAGE_KEY = 'dualsub-online';

const DEFAULTS = {
  ...DEFAULT_MERGE_OPTIONS,
  ...DEFAULT_FORMAT_OPTIONS,
  persistence: 1, // seconds in the form
  useTopColor: false,
  topColor: '#ffffff',
  useBottomColor: true,
  bottomColor: '#ffd966',
  outEncoding: 'utf-8-bom', // TVs need the BOM to recognize UTF-8
};
delete DEFAULTS.signatureText;

const $ = (sel, root = document) => root.querySelector(sel);
const form = $('#options');

/** State of each input slot. */
const slots = [null, null];
let output = []; // laid out cues
let current = 0; // index of the previewed cue
let fileNameEdited = false;
let translation = { sources: [], targets: [], pairs: [] }; // languages

// ------------------------------------------------------------------ options

function loadSettings() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY)) || {};
  } catch {
    return {};
  }
}

function saveSettings(extra = {}) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ ...loadSettings(), ...extra }));
  } catch {
    // private mode: settings are not kept
  }
}

function fillForm(values) {
  for (const el of form.elements) {
    if (!el.name || !(el.name in values)) continue;
    if (el.type === 'checkbox') el.checked = Boolean(values[el.name]);
    else el.value = values[el.name];
  }
}

function readForm() {
  const v = {};
  for (const el of form.elements) {
    if (!el.name) continue;
    if (el.type === 'checkbox') v[el.name] = el.checked;
    else if (el.type === 'number') v[el.name] = el.value === '' ? DEFAULTS[el.name] : Number(el.value);
    else v[el.name] = el.value;
  }
  return v;
}

function mergeOptions(v) {
  return {
    strategy: v.strategy,
    snap: v.snap,
    minDuration: v.minDuration,
    persistence: Math.round(v.persistence * 1000),
    progressive: v.progressive,
    gap: v.gap,
    offsetTop: v.offsetTop,
    offsetBottom: v.offsetBottom,
  };
}

function formatOptions(v) {
  let { format } = v;
  if (v.layout === 'screen') format = 'ass';
  return {
    ...DEFAULT_FORMAT_OPTIONS,
    layout: v.layout,
    format,
    topColor: v.useTopColor ? v.topColor : null,
    bottomColor: v.useBottomColor ? v.bottomColor : null,
    joinLines: v.joinLines,
    separator: v.separator,
    separatorChar: v.separatorChar || ' ',
    keepPosition: v.keepPosition,
    width: v.width,
    hardSpace: v.hardSpace,
    fontFamily: v.fontFamily || 'Arial',
    fontSize: v.fontSize,
    signature: v.signature,
    signatureText: t('signatureText'),
  };
}

function updateVisibility(v) {
  const side = v.layout === 'side';
  const screen = v.layout === 'screen';
  for (const el of form.querySelectorAll('.only-stacked')) el.hidden = v.layout !== 'stacked';
  for (const el of form.querySelectorAll('.only-side')) el.hidden = !side;
  for (const el of form.querySelectorAll('.only-side-ass')) el.hidden = !side && !screen && v.format !== 'ass';
  for (const el of form.querySelectorAll('.only-text')) el.hidden = screen;
  form.elements.format.disabled = screen;
  if (screen) form.elements.format.value = 'ass';
  form.elements.topColor.disabled = !v.useTopColor;
  form.elements.bottomColor.disabled = !v.useBottomColor;
  form.elements.outEncoding.disabled = form.elements.format.value !== 'srt';
}

// ------------------------------------------------------------------ text measure

const canvas = document.createElement('canvas');
const ctx = canvas.getContext('2d');

function measurer(o) {
  ctx.font = `${o.fontSize}px "${o.fontFamily}", Arial, sans-serif`;
  const cache = new Map();
  return (s) => {
    let w = cache.get(s);
    if (w === undefined) {
      w = Math.round(ctx.measureText(s.replaceAll('\\h', ' ')).width);
      cache.set(s, w);
    }
    return w;
  };
}

// ------------------------------------------------------------------ inputs

function slotEl(i) {
  return $(`#slot-${i}`);
}

function fillEncodings(select, selected) {
  select.replaceChildren(...ENCODINGS.map((e) => new Option(e, e, false, e === selected)));
}

function renderSlot(i) {
  const el = slotEl(i);
  const s = slots[i];
  $('.drop', el).hidden = Boolean(s);
  $('.file', el).hidden = !s;
  $('.remove', el).hidden = !s;
  $('.remove', el).title = s && s.job ? t('translateCancel') : t('remove');
  renderTranslateRow(i);
  if (!s) return;
  $('.file-name', el).textContent = s.name;
  const progress = $('progress', el);
  progress.hidden = s.progress === undefined;
  if (s.progress !== undefined) progress.value = s.progress;
  const error = $('.error', el);
  error.hidden = !s.error;
  error.textContent = s.error || '';
  const trackField = $('.track-field', el);
  trackField.hidden = !s.mkv;
  if (s.mkv) {
    const select = $('.track', el);
    select.replaceChildren(...s.mkv.tracks.map((tr) => {
      const label = trackLabel(tr, languageName) + (tr.supported ? '' : ' ✕');
      const opt = new Option(label, tr.number, false, tr.number === s.track);
      opt.disabled = !tr.supported;
      return opt;
    }));
  }
  $('.encoding-field', el).hidden = Boolean(s.mkv) || !s.bytes;
  if (s.bytes) fillEncodings($('.encoding', el), s.encoding);
  const count = $('.count', el);
  count.textContent = s.cues
    ? `${t('cues', { n: s.cues.length })} · ${s.translation ? t('translation') : s.format.toUpperCase()}` : '';
  if (s.status) count.textContent = s.status;
}

function setSlot(i, value) {
  slots[i] = value;
  renderSlot(i);
}

function cuesOfTrack(s) {
  return s.mkv.cuesByTrack.get(s.track) || [];
}

function trackFormat(s) {
  const tr = s.mkv.tracks.find((x) => x.number === s.track);
  return tr ? tr.kind : '';
}

/** Chooses a default track, preferring one in another language than `avoid`. */
function chooseTrack(tracks, avoid) {
  const ok = tracks.filter((tr) => tr.supported);
  const pick = (list) => list.find((tr) => tr.default && !tr.forced) || list.find((tr) => !tr.forced) || list[0];
  if (avoid) {
    const other = ok.filter((tr) => tr.language !== avoid.language && tr.number !== avoid.number);
    if (other.length) return pick(other);
    return pick(ok.filter((tr) => tr.number !== avoid.number)) || pick(ok);
  }
  return pick(ok);
}

async function isMatroska(file) {
  if (isMkvName(file.name)) return true;
  const head = new Uint8Array(await file.slice(0, 4).arrayBuffer());
  return head[0] === 0x1A && head[1] === 0x45 && head[2] === 0xDF && head[3] === 0xA3;
}

async function loadFile(i, file) {
  if (!file) return;
  if (await isMatroska(file)) {
    await loadMkv(i, file);
  } else {
    await loadText(i, file);
  }
  fileNameEdited = false;
  refresh();
}

async function loadText(i, file) {
  setSlot(i, { name: file.name, status: t('reading', { name: file.name }) });
  try {
    const bytes = new Uint8Array(await file.arrayBuffer());
    const { encoding } = await detectEncoding(bytes);
    const s = { name: file.name, bytes, encoding };
    parseSlot(s);
    setSlot(i, s);
  } catch (e) {
    setSlot(i, { name: file.name, error: t('readError', { msg: e.message }) });
  }
}

function parseSlot(s) {
  const { format, cues } = parseSubtitles(decode(s.bytes, s.encoding), s.name);
  s.format = format;
  s.cues = cues;
  s.error = cues.length ? null : t('noCues');
}

async function loadMkv(i, file) {
  const s = { name: file.name, progress: 0, status: t('scanning', { p: 0 }) };
  setSlot(i, s);
  try {
    const mkv = await MkvFile.open(file);
    if (!mkv.tracks.some((tr) => tr.supported)) {
      setSlot(i, { name: file.name, error: t('noTracks') });
      return;
    }
    const cuesByTrack = await mkv.extract(null, (p) => {
      s.progress = p;
      s.status = t('scanning', { p: Math.round(p * 100) });
      renderSlot(i);
    });
    const other = slots[1 - i];
    const avoid = other && other.mkv && other.file === file
      ? other.mkv.tracks.find((tr) => tr.number === other.track) : null;
    const track = chooseTrack(mkv.tracks, avoid);
    const loaded = {
      name: file.name, file, mkv: { tracks: mkv.tracks, cuesByTrack }, track: track.number,
    };
    loaded.cues = cuesOfTrack(loaded);
    loaded.format = trackFormat(loaded);
    setSlot(i, loaded);
    // The same video in the other slot, with another track
    const supported = mkv.tracks.filter((tr) => tr.supported);
    if (!slots[1 - i] && supported.length > 1) {
      const second = chooseTrack(mkv.tracks, track);
      const copy = { ...loaded, track: second.number };
      copy.cues = cuesOfTrack(copy);
      copy.format = trackFormat(copy);
      setSlot(1 - i, copy);
    }
  } catch (e) {
    setSlot(i, { name: file.name, error: t('readError', { msg: e.message }) });
  }
}

function setupSlot(i) {
  const el = slotEl(i);
  const input = $('input[type=file]', el);
  input.addEventListener('change', () => {
    loadFile(i, input.files[0]);
    input.value = '';
  });
  el.addEventListener('dragover', (e) => {
    e.preventDefault();
    el.classList.add('over');
  });
  el.addEventListener('dragleave', () => el.classList.remove('over'));
  el.addEventListener('drop', (e) => {
    e.preventDefault();
    el.classList.remove('over');
    const files = [...e.dataTransfer.files];
    loadFile(i, files[0]);
    if (files[1] && !slots[1 - i]) loadFile(1 - i, files[1]);
  });
  $('.remove', el).addEventListener('click', () => {
    if (slots[i] && slots[i].job) slots[i].job.abort();
    setSlot(i, null);
    refresh();
  });
  $('.translate', el).addEventListener('click', () => {
    translateInto(i, $('.translate-from', el).value, $('.translate-to', el).value);
  });
  $('.translate-from', el).addEventListener('change', (e) => {
    fillTargets(i, e.target.value, $('.translate-to', el).value);
    updateTranslateNote(i);
  });
  $('.translate-to', el).addEventListener('change', () => updateTranslateNote(i));
  $('.encoding', el).addEventListener('change', (e) => {
    const s = slots[i];
    s.encoding = e.target.value;
    parseSlot(s);
    renderSlot(i);
    refresh();
  });
  $('.track', el).addEventListener('change', (e) => {
    const s = slots[i];
    s.track = Number(e.target.value);
    s.cues = cuesOfTrack(s);
    s.format = trackFormat(s);
    renderSlot(i);
    refresh();
  });
}

// ------------------------------------------------------------------ translation

const ISO3 = {
  eng: 'en', spa: 'es', fre: 'fr', fra: 'fr', ger: 'de', deu: 'de', ita: 'it', por: 'pt',
};

/** Language of the subtitle of a slot (guessed once). */
function slotLanguage(s) {
  if (s.lang === undefined) {
    let lang = null;
    if (s.translation) lang = s.translation.to;
    else if (s.mkv) {
      const tr = s.mkv.tracks.find((x) => x.number === s.track);
      const code = tr && tr.language ? tr.language.toLowerCase() : '';
      lang = ISO3[code] || code.split('-')[0] || null;
      if (lang === 'und') lang = null;
    }
    s.lang = lang || guessLanguage(s.cues || [], s.name);
  }
  return s.lang;
}

function translatable(s) {
  return Boolean(s && s.cues && s.cues.length && !s.error && !s.job);
}

function fillTargets(i, from, selected) {
  const select = $('.translate-to', slotEl(i));
  const targets = translation.targets.filter((to) => route(from, to, translation.pairs));
  select.replaceChildren(...targets.map((to) => new Option(languageName(to), to, false, to === selected)));
  if (!targets.includes(selected)) {
    const ui = getLanguage();
    select.value = targets.includes(ui) && ui !== from ? ui
      : targets.includes('en') ? 'en' : (targets[0] || '');
  }
  $('.translate', slotEl(i)).disabled = !targets.length;
}

async function updateTranslateNote(i) {
  const el = slotEl(i);
  const from = $('.translate-from', el).value;
  const to = $('.translate-to', el).value;
  const note = $('.translate-note', el);
  note.textContent = t('translateNote');
  if (!from || !to) return;
  const bytes = await downloadSize(from, to);
  if (bytes && $('.translate-from', el).value === from && $('.translate-to', el).value === to) {
    note.textContent = `${t('translateNote')} ${t('translateDownload', { mb: Math.round(bytes / 1e6) })}`;
  }
}

/** Shows, in an empty slot, the option to translate the other subtitle. */
function renderTranslateRow(i) {
  const el = slotEl(i);
  const row = $('.translate-row', el);
  const source = slots[1 - i];
  const show = !slots[i] && translatable(source) && translation.sources.length > 0;
  row.hidden = !show;
  if (!show) {
    row.dataset.source = '';
    return;
  }
  $('.translate-from-label', el).textContent = t('translateFrom', { n: 2 - i });
  const key = `${source.name}#${source.track || ''}#${getLanguage()}`;
  if (row.dataset.source === key) return;
  row.dataset.source = key;
  const saved = loadSettings().translation || {};
  const detected = slotLanguage(source);
  const from = translation.sources.includes(detected) ? detected
    : translation.sources.includes(saved.from) ? saved.from : translation.sources[0];
  const fromSelect = $('.translate-from', el);
  fromSelect.replaceChildren(...translation.sources.map((l) => new Option(languageName(l), l, false, l === from)));
  const preferred = saved.to && saved.to !== from ? saved.to
    : from === getLanguage() ? (from === 'en' ? 'es' : 'en') : getLanguage();
  fillTargets(i, from, preferred);
  updateTranslateNote(i);
}

async function translateInto(i, from, to) {
  const source = slots[1 - i];
  if (!translatable(source) || !from || !to) return;
  saveSettings({ translation: { from, to } });
  const job = new AbortController();
  const s = {
    name: translatedFileName(source.name, to), job, progress: 0, status: t('downloadingModel', { p: 0 }),
  };
  setSlot(i, s);
  const { texts, build } = prepareCues(source.cues);
  const onProgress = ({ phase, done, total }) => {
    const p = total ? done / total : 0;
    if (phase === 'download') {
      s.progress = p;
      s.status = t('downloadingModel', { p: Math.floor(p * 100) });
    } else if (phase === 'load') {
      s.progress = undefined;
      s.status = t('loadingModel');
    } else {
      s.progress = p;
      s.status = t('translatingP', { p: Math.floor(p * 100) });
    }
    const k = slots.indexOf(s);
    if (k !== -1) renderSlot(k);
  };
  let result;
  try {
    const translations = await translateTexts(texts, from, to, { onProgress, signal: job.signal });
    result = {
      name: s.name, cues: build(translations), format: 'srt', translation: { from, to }, lang: to,
    };
  } catch (e) {
    result = {
      name: s.name,
      error: e.name === 'AbortError' ? t('translationCanceled') : t('translationError', { msg: e.message }),
    };
  }
  const k = slots.indexOf(s);
  if (k === -1) return; // removed meanwhile
  setSlot(k, result);
  fileNameEdited = false;
  refresh();
}

// ------------------------------------------------------------------ merge & preview

function escapeHtml(s) {
  return s.replace(/&(?!nbsp;)/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/&lt;(\/?[ibu])&gt;/g, '<$1>');
}

function lineHtml(line, color) {
  const html = escapeHtml(line).replaceAll('\\h', '&nbsp;');
  return color ? `<span style="color:${color}">${html}</span>` : html;
}

function cueHtml(lines, color) {
  return lines.map((l) => lineHtml(l, color)).join('<br>');
}

function renderPreview() {
  const o = formatOptions(readForm());
  const cue = output[current];
  const top = $('#cue-top');
  const bottom = $('#cue-bottom');
  const screen = $('#screen');
  screen.classList.toggle('empty', !cue);
  screen.classList.toggle('side', o.layout === 'side');
  screen.style.setProperty('--font', `"${o.fontFamily}", Arial, sans-serif`);
  screen.style.setProperty('--size', `${o.layout === 'side' ? o.fontSize : 25}px`);
  top.innerHTML = '';
  bottom.innerHTML = '';
  $('#screen-time').textContent = cue ? `${formatTime(cue.start, '.')} → ${formatTime(cue.end, '.')}` : '';
  if (!cue) return;
  if (o.layout === 'screen') {
    top.innerHTML = cueHtml(cue.top, o.topColor);
    bottom.innerHTML = cueHtml(cue.bottom, o.bottomColor);
  } else if (o.layout === 'side') {
    bottom.innerHTML = cue.top.map((l, k) => lineHtml(l, o.topColor) + lineHtml(cue.bottom[k], o.bottomColor)).join('<br>');
  } else {
    const parts = [];
    let topLines = cue.top;
    let bottomLines = cue.bottom;
    if (o.keepPosition) {
      if (!topLines.length && bottomLines.length) topLines = ['&nbsp;'];
      if (!bottomLines.length && topLines.length) bottomLines = ['&nbsp;'];
    }
    if (topLines.length) parts.push(cueHtml(topLines, o.topColor));
    if (o.separator && cue.top.length && cue.bottom.length) parts.push(lineHtml(o.separatorChar.trim() ? o.separatorChar : '&nbsp;'));
    if (bottomLines.length) parts.push(cueHtml(bottomLines, o.bottomColor));
    bottom.innerHTML = parts.join('<br>');
  }
}

function scaleScreen() {
  const wrap = $('.screen-wrap');
  const v = readForm();
  const width = v.layout === 'side' ? v.width : 720;
  const scale = wrap.clientWidth / width;
  const screen = $('#screen');
  screen.style.width = `${width}px`;
  screen.style.height = `${width * 9 / 16}px`;
  screen.style.transform = `scale(${scale})`;
  wrap.style.height = `${(width * 9 / 16) * scale}px`;
}

function refresh() {
  renderTranslateRow(0);
  renderTranslateRow(1);
  const v = readForm();
  updateVisibility(v);
  const o = formatOptions(v);
  const [a, b] = slots.map((s) => (s && s.cues && !s.error && !s.job ? s.cues : null));
  const ready = Boolean(a || b);
  if (ready) {
    const segments = merge(a || [], b || [], mergeOptions(v));
    output = layout(segments, o, o.layout === 'side' ? measurer(o) : null);
    const stats = mergeStats(segments);
    $('#stats').textContent = a && b
      ? t('stats', { n: stats.segments, b: Math.round(stats.bilingual * 100) })
      : t('cues', { n: stats.segments });
  } else {
    output = [];
    $('#stats').textContent = '';
  }
  current = Math.min(current, Math.max(0, output.length - 1));
  const scrub = $('#scrub');
  scrub.max = Math.max(0, output.length - 1);
  scrub.value = current;
  scrub.disabled = !ready;
  $('#download').disabled = !ready;
  $('#estimate').disabled = !(a && b);
  const fileName = $('#file-name');
  if (!fileNameEdited) {
    const names = slots.map((s) => (s ? s.name : ''));
    fileName.value = ready ? mergedFileName(names[0] || names[1], names[1] || names[0], o.format,
      getLanguage() === 'es' ? 'fusionado' : 'merged') : '';
  } else {
    fileName.value = fileName.value.replace(/\.(srt|vtt|ass)$/i, '') + `.${o.format}`;
  }
  scaleScreen();
  renderPreview();
  saveSettings({ options: v, bomDefault: true });
}

function download() {
  const v = readForm();
  const o = formatOptions(v);
  const text = write(output, o);
  const encoding = o.format === 'srt' ? v.outEncoding : 'utf-8';
  const blob = new Blob([encode(text, encoding)], {
    type: o.format === 'vtt' ? 'text/vtt' : 'text/plain',
  });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = $('#file-name').value || `merged.${o.format}`;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 10000);
}

function estimate() {
  const [a, b] = slots.map((s) => s && s.cues);
  if (!a || !b) return;
  const v = readForm();
  const top = a.map((c) => ({ ...c, start: c.start + v.offsetTop }));
  const offset = Math.round(estimateOffset(top, b) / 10) * 10;
  form.elements.offsetBottom.value = offset;
  const note = $('#estimate-note');
  note.hidden = false;
  note.textContent = t('estimated', { ms: offset });
  refresh();
}

function swap() {
  slots.reverse();
  // Offsets and colors follow their subtitles
  const v = readForm();
  fillForm({
    offsetTop: v.offsetBottom,
    offsetBottom: v.offsetTop,
    topColor: v.bottomColor,
    bottomColor: v.topColor,
    useTopColor: v.useBottomColor,
    useBottomColor: v.useTopColor,
  });
  renderSlot(0);
  renderSlot(1);
  fileNameEdited = false;
  refresh();
}

// ------------------------------------------------------------------ init

function init() {
  const settings = loadSettings();
  const lang = settings.lang || (navigator.language || 'en').slice(0, 2);
  setLanguage(lang);
  $('#ui-lang').value = getLanguage();
  $('#ui-lang').addEventListener('change', (e) => {
    setLanguage(e.target.value);
    saveSettings({ lang: e.target.value });
    for (const row of document.querySelectorAll('.translate-row')) row.dataset.source = '';
    renderSlot(0);
    renderSlot(1);
    fileNameEdited = false;
    refresh();
  });

  form.elements.outEncoding.replaceChildren(...OUTPUT_ENCODINGS.map((e) => new Option(
    e === 'utf-8-bom' ? 'utf-8 (BOM)' : e, e,
  )));
  const savedOptions = { ...(settings.options || {}) };
  if (!settings.bomDefault && savedOptions.outEncoding === 'utf-8') {
    delete savedOptions.outEncoding; // utf-8 was the default before utf-8-bom
  }
  fillForm({ ...DEFAULTS, ...savedOptions, offsetTop: 0, offsetBottom: 0 });

  setupSlot(0);
  setupSlot(1);
  form.addEventListener('input', refresh);
  form.addEventListener('change', refresh);
  form.addEventListener('submit', (e) => e.preventDefault());
  $('#reset').addEventListener('click', () => {
    fillForm(DEFAULTS);
    $('#estimate-note').hidden = true;
    refresh();
  });
  $('#swap').addEventListener('click', swap);
  $('#estimate').addEventListener('click', estimate);
  $('#download').addEventListener('click', download);
  $('#file-name').addEventListener('input', () => {
    fileNameEdited = true;
  });
  $('#scrub').addEventListener('input', (e) => {
    current = Number(e.target.value);
    renderPreview();
  });
  const step = (d) => {
    current = Math.max(0, Math.min(output.length - 1, current + d));
    $('#scrub').value = current;
    renderPreview();
  };
  $('#prev').addEventListener('click', () => step(-1));
  $('#next').addEventListener('click', () => step(1));
  document.addEventListener('keydown', (e) => {
    if (e.target.closest('input, select, textarea')) return;
    if (e.key === 'ArrowLeft') step(-1);
    if (e.key === 'ArrowRight') step(1);
  });
  // Dropping a file out of the slots must not open it in the browser
  window.addEventListener('dragover', (e) => e.preventDefault());
  window.addEventListener('drop', (e) => e.preventDefault());
  window.addEventListener('resize', scaleScreen);
  refresh();
  availableLanguages().then((languages) => {
    translation = languages;
    refresh();
  });
}

init();
