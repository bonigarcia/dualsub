DualSub online
==============

DualSub online is the web version of DualSub: it merges two subtitles into a dual subtitle **in the browser**, with no server (files never leave the user's device). It is published with GitHub Pages at https://bonigarcia.dev/dualsub/online/.

Features
--------

- Input: SRT, WebVTT and ASS/SSA files, and the text subtitle tracks (SRT, ASS, WebVTT) of MKV/MKS/WebM videos. The video is read in chunks, so big files work too. When a video has several tracks, the second slot is filled with another language automatically.
- Encoding detection: BOM, strict UTF-8 and, when that fails, [jschardet](https://github.com/aadsm/jschardet) (loaded only when needed). It can be changed by hand.
- Layouts: one language above the other (the "horizontal" mode of the desktop app), side by side (the "vertical" mode, padding each column with the width of the chosen font) and top and bottom of the screen (ASS only).
- Colors, separator, persistence (with progressive extension), delays per subtitle with automatic estimation of the delay of subtitle 2.
- Output: SRT (several encodings), WebVTT and ASS.
- Translation: when only one subtitle is loaded, the other slot can be filled with its automatic translation, made in the browser (see below).

Translation
-----------

The translation is local: it uses the engine of Firefox Translations ([Bergamot](https://github.com/browsermt/bergamot-translator), WebAssembly, in `vendor/bergamot/`) and the models of Mozilla ([model registry](https://mozilla.github.io/translations/model-registry/)), both under MPL-2.0. It needs no key, no account and no server, and the subtitles never leave the device.

- `js/core/translation.js` prepares the text (the lines of a sentence are joined, each line of a dialogue is translated apart, tags are removed but italics are kept, long translations are split in two lines), chooses the models (English is the pivot between two other languages) and guesses the language of a subtitle.
- `js/translator.js` downloads the models of the pair (about 25 MB, gzipped) the first time and keeps them in the Cache Storage of the browser; the text is translated in batches by up to three web workers.
- The models are not kept in master. The Mozilla bucket does not allow requests from other sites (no CORS), so they are published with the site, in `models/` (with `models/index.json`, which says which pairs there are). Now the site has English ↔ Spanish, French, German, Italian and Portuguese (any pair of them, through English); each language adds about 50 MB to `gh-pages`, so only the most common ones are published (the desktop application downloads any language from the registry). To download them (by default English ↔ Spanish; other pairs can be added, for instance `en-fr fr-en`):

```
cd online
node tools/fetch-models.mjs en-es es-en en-fr fr-en en-de de-en en-it it-en en-pt pt-en
```

Merge algorithm
---------------

`js/core/merge.js` implements the merge algorithm, which is the same as the one of the desktop application (`Synchronizer.java`). Every segment of the output shows only the cues that are on screen at that moment, so sentences are never piled up, even when each subtitle splits the sentences in a different way:

1. Normalize each track (offset, integer ms, sort, ids for every cue: cues are never compared by text).
2. Snap: starts (and ends) of both tracks closer than `snap` ms (500 by default) are set to a single value. The automatic strategy uses the earliest start and the latest end; the advanced options also allow the timing of subtitle 1, of subtitle 2, or the minimum.
3. Event sweep: the timeline is split at every boundary, keeping the cues active in each language.
4. Absorption: a segment shorter than `minDuration` (700 ms by default) whose cues are also shown in other segments is removed, and its time goes to a contiguous neighbor that shares a cue with it (the next one if a cue starts in it, so that it is not delayed). The content of the neighbor does not change.
5. Fill: when a segment lacks one language, the cue of a contiguous neighbor is kept (or shown earlier) if it overlaps at least a quarter of the cue of the other language (it is its translation), for up to `maxHold` ms (2 s by default).
6. Contiguous segments with the same text are joined, and short segments are absorbed again.
7. Persistence: each segment is extended up to `persistence` ms (per line if progressive), never reaching the next one.

With subtitles that share the same timing, the result is the same as the desktop application (`test/parity.test.mjs` checks the output against the expected files of the Java tests). With subtitles timed independently (the Django Unchained pair of the tests), the output has 2,199 segments, none of them with more than one cue per language, instead of the 6,380 segments of a plain sweep (3,317 shorter than 300 ms).

Development
-----------

There is no build step: the page uses plain ES modules. To try it, serve this folder with any static server, for instance:

```
cd online
python3 -m http.server 8080
```

and open http://localhost:8080/. The tests use the Node.js test runner (Node 20 or newer) and the subtitles of `src/test/resources`:

```
cd online
npm test
```

Deployment
----------

The site is the `online/` folder of the `gh-pages` branch. To publish a new version, download the models (see above) and copy the content of this folder (except `test/`, `tools/`, `package.json` and this README) to that folder of `gh-pages`. The models only need to be copied again when they change (they are big, so it is better not to commit them again with the same content):

```
git worktree add /tmp/gh-pages gh-pages
rm -rf /tmp/gh-pages/online && mkdir /tmp/gh-pages/online
cp -r online/index.html online/css online/js online/img online/vendor online/models /tmp/gh-pages/online/
cd /tmp/gh-pages && git add -A online && git commit -m "Update DualSub online" && git push
```
