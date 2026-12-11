/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

const MESSAGES = {
  en: {
    tagline: 'Merge two subtitles into one, to watch movies in two languages at the same time.',
    privacy: 'Everything runs in your browser: your files are never uploaded.',
    desktop: 'Desktop app',
    sub1: 'Subtitle 1',
    sub2: 'Subtitle 2',
    sub1Hint: 'shown on top',
    sub2Hint: 'shown below',
    drop: 'Drop a subtitle or a video here',
    dropOr: 'or',
    choose: 'choose a file',
    formats: 'SRT, VTT, ASS/SSA, or MKV/WebM with subtitles',
    swap: 'Swap subtitles',
    remove: 'Remove',
    encoding: 'Encoding',
    track: 'Track',
    cues: '{n} subtitles',
    reading: 'Reading {name}…',
    scanning: 'Looking for subtitles in the video… {p}%',
    noCues: 'No subtitles found in this file.',
    noTracks: 'This video has no text subtitle tracks (SRT, ASS or WebVTT). Image subtitles (PGS, VobSub) are not supported.',
    readError: 'This file could not be read: {msg}',
    preview: 'Preview',
    previewEmpty: 'Add one or two subtitles to see the result here.',
    prev: 'Previous',
    next: 'Next',
    stats: '{n} merged subtitles · {b}% of the time in both languages',
    download: 'Download',
    fileName: 'File name',
    layoutTitle: 'Layout',
    layout: 'Position',
    layoutStacked: 'One above the other',
    layoutSide: 'Side by side',
    layoutScreen: 'Top and bottom of the screen (ASS)',
    colors: 'Colors',
    color1: 'Subtitle 1',
    color2: 'Subtitle 2',
    useColor: 'Use color',
    joinLines: 'Each language in a single line',
    separator: 'Separator',
    keepPosition: 'Keep each language in its place when the other one is missing',
    width: 'Player width (px)',
    font: 'Font',
    fontSize: 'Font size',
    hardSpace: 'Pad with hard spaces (\\h)',
    timingTitle: 'Timing',
    strategy: 'When both subtitles start or end at slightly different times',
    strategyAuto: 'Automatic (recommended)',
    strategyTop: 'Use the timing of subtitle 1',
    strategyBottom: 'Use the timing of subtitle 2',
    strategyMax: 'Show them as long as possible',
    strategyMin: 'Show them only while both are there',
    persistence: 'Extend each subtitle (seconds)',
    progressive: 'Extend more the subtitles with more lines',
    offset1: 'Delay of subtitle 1 (ms)',
    offset2: 'Delay of subtitle 2 (ms)',
    estimate: 'Auto-sync subtitle 2',
    estimated: 'Subtitle 2 moved {ms} ms to match subtitle 1.',
    advanced: 'Advanced',
    snap: 'Join start/end times closer than (ms)',
    minDuration: 'Avoid fragments shorter than (ms)',
    gap: 'Gap before the next subtitle (ms)',
    outputTitle: 'Output',
    format: 'Format',
    outEncoding: 'Encoding',
    signature: 'Add a final credit to DualSub',
    signatureText: 'Subtitles merged by DualSub',
    reset: 'Restore defaults',
    help: 'How do I use it?',
    helpText: 'Download the merged file and load it in your video player as a regular subtitle (for example, give it the same name as the video). Most players (VLC, mpv, Kodi, MPC-HC, Plex…) support SRT with colors; for the "top and bottom of the screen" layout use the ASS format.',
    footer: 'DualSub is free software (GPL-3.0).',
    lang: 'Language',
    translateFrom: '…or translate subtitle {n} from',
    translateTo: 'to',
    translate: 'Translate',
    translateNote: 'The translation is done in your browser, free and without sending your subtitles anywhere.',
    translateDownload: 'The first time, it downloads the translation model ({mb} MB), which is kept for the next times.',
    translateCancel: 'Cancel the translation',
    downloadingModel: 'Downloading the translation model… {p}%',
    loadingModel: 'Preparing the translator…',
    translatingP: 'Translating… {p}%',
    translation: 'automatic translation',
    translationCanceled: 'The translation was canceled.',
    translationError: 'The translation failed: {msg}',
    footerTranslation: 'Translations are also made in your browser, with Firefox Translations (Mozilla).',
  },
  es: {
    tagline: 'Fusiona dos subtítulos en uno, para ver películas en dos idiomas a la vez.',
    privacy: 'Todo se ejecuta en tu navegador: tus ficheros nunca se suben a ningún sitio.',
    desktop: 'Aplicación de escritorio',
    sub1: 'Subtítulo 1',
    sub2: 'Subtítulo 2',
    sub1Hint: 'se muestra arriba',
    sub2Hint: 'se muestra debajo',
    drop: 'Arrastra aquí un subtítulo o un vídeo',
    dropOr: 'o',
    choose: 'elige un fichero',
    formats: 'SRT, VTT, ASS/SSA, o MKV/WebM con subtítulos',
    swap: 'Intercambiar subtítulos',
    remove: 'Quitar',
    encoding: 'Codificación',
    track: 'Pista',
    cues: '{n} subtítulos',
    reading: 'Leyendo {name}…',
    scanning: 'Buscando subtítulos en el vídeo… {p}%',
    noCues: 'No se han encontrado subtítulos en este fichero.',
    noTracks: 'Este vídeo no tiene pistas de subtítulos de texto (SRT, ASS o WebVTT). Los subtítulos en imagen (PGS, VobSub) no están soportados.',
    readError: 'No se ha podido leer el fichero: {msg}',
    preview: 'Vista previa',
    previewEmpty: 'Añade uno o dos subtítulos para ver aquí el resultado.',
    prev: 'Anterior',
    next: 'Siguiente',
    stats: '{n} subtítulos fusionados · {b}% del tiempo en los dos idiomas',
    download: 'Descargar',
    fileName: 'Nombre del fichero',
    layoutTitle: 'Disposición',
    layout: 'Posición',
    layoutStacked: 'Uno encima del otro',
    layoutSide: 'Uno al lado del otro',
    layoutScreen: 'Arriba y abajo de la pantalla (ASS)',
    colors: 'Colores',
    color1: 'Subtítulo 1',
    color2: 'Subtítulo 2',
    useColor: 'Usar color',
    joinLines: 'Cada idioma en una sola línea',
    separator: 'Separador',
    keepPosition: 'Mantener cada idioma en su sitio cuando falta el otro',
    width: 'Ancho del reproductor (px)',
    font: 'Fuente',
    fontSize: 'Tamaño de fuente',
    hardSpace: 'Rellenar con espacios duros (\\h)',
    timingTitle: 'Sincronización',
    strategy: 'Cuando los dos subtítulos empiezan o acaban en momentos algo distintos',
    strategyAuto: 'Automática (recomendada)',
    strategyTop: 'Usar los tiempos del subtítulo 1',
    strategyBottom: 'Usar los tiempos del subtítulo 2',
    strategyMax: 'Mostrarlos el mayor tiempo posible',
    strategyMin: 'Mostrarlos solo mientras estén los dos',
    persistence: 'Alargar cada subtítulo (segundos)',
    progressive: 'Alargar más los subtítulos con más líneas',
    offset1: 'Retardo del subtítulo 1 (ms)',
    offset2: 'Retardo del subtítulo 2 (ms)',
    estimate: 'Sincronizar el subtítulo 2 automáticamente',
    estimated: 'Subtítulo 2 desplazado {ms} ms para ajustarlo al subtítulo 1.',
    advanced: 'Avanzado',
    snap: 'Unir inicios/finales a menos de (ms)',
    minDuration: 'Evitar fragmentos de menos de (ms)',
    gap: 'Hueco antes del siguiente subtítulo (ms)',
    outputTitle: 'Salida',
    format: 'Formato',
    outEncoding: 'Codificación',
    signature: 'Añadir al final un crédito a DualSub',
    signatureText: 'Subtítulos fusionados por DualSub',
    reset: 'Valores por defecto',
    help: '¿Cómo se usa?',
    helpText: 'Descarga el fichero fusionado y cárgalo en tu reproductor como un subtítulo normal (por ejemplo, ponle el mismo nombre que al vídeo). La mayoría de reproductores (VLC, mpv, Kodi, MPC-HC, Plex…) soportan SRT con colores; para la disposición "arriba y abajo de la pantalla" usa el formato ASS.',
    footer: 'DualSub es software libre (GPL-3.0).',
    lang: 'Idioma',
    translateFrom: '…o traducir el subtítulo {n} de',
    translateTo: 'a',
    translate: 'Traducir',
    translateNote: 'La traducción se hace en tu navegador, gratis y sin enviar tus subtítulos a ningún sitio.',
    translateDownload: 'La primera vez se descarga el modelo de traducción ({mb} MB), que se guarda para las siguientes.',
    translateCancel: 'Cancelar la traducción',
    downloadingModel: 'Descargando el modelo de traducción… {p}%',
    loadingModel: 'Preparando el traductor…',
    translatingP: 'Traduciendo… {p}%',
    translation: 'traducción automática',
    translationCanceled: 'Se ha cancelado la traducción.',
    translationError: 'La traducción ha fallado: {msg}',
    footerTranslation: 'Las traducciones también se hacen en tu navegador, con Firefox Translations (Mozilla).',
  },
};

export const LANGUAGES = Object.keys(MESSAGES);

let current = 'en';

export function setLanguage(lang) {
  current = MESSAGES[lang] ? lang : 'en';
  document.documentElement.lang = current;
  for (const el of document.querySelectorAll('[data-i18n]')) {
    el.textContent = t(el.dataset.i18n);
  }
  for (const el of document.querySelectorAll('[data-i18n-title]')) {
    el.title = t(el.dataset.i18nTitle);
    el.setAttribute('aria-label', el.title);
  }
}

export function getLanguage() {
  return current;
}

export function t(key, params = {}) {
  const text = MESSAGES[current][key] ?? MESSAGES.en[key] ?? key;
  return text.replace(/\{(\w+)\}/g, (_, k) => params[k] ?? '');
}

/** Name of a language given its ISO 639 / BCP 47 code. */
export function languageName(code) {
  if (!code || code === 'und') {
    return '?';
  }
  try {
    const name = new Intl.DisplayNames([current], { type: 'language' }).of(code);
    return name && name !== code ? name : code;
  } catch {
    return code;
  }
}
