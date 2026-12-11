[![Build Status](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml/badge.svg)](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![X](https://img.shields.io/badge/follow-@boni__gg-black?logo=x)](https://x.com/boni_gg)

[![][Logo]][Site]

Copyright &copy; 2014-2026 Boni Garcia. Licensed under [GPL v3].

DualSub
=======

DualSub is a tool that **merges two subtitles** into a single file. Merged subtitles (let's call them *dual* or *bilingual subtitles*) let you watch movies and series in their original language with two sets of subtitles on screen at the same time. This is a handy way to learn a second language: whenever you miss a word or an expression, its translation is right there.

To create dual subtitles, you need two subtitle files for the same video, for instance one SRT file in English and another one in Spanish. You can get them from any subtitle website, or let DualSub read the subtitles embedded in an **MKV file** and choose which tracks to merge.

There is also **[DualSub online]**, a web version that merges subtitles (SRT, VTT, ASS, or the tracks of an MKV) directly in the browser, without installing anything and without uploading your files anywhere.

Sometimes it is hard to find subtitles for a video in both languages. For that reason, DualSub can also **translate subtitles** using an online service: [DeepL] (which offers a free API key) or [LibreTranslate] (open source, and you can host it yourself).

A picture is worth a thousand words:

![][screenshot]


Source
------

DualSub is open source, released under the terms of [GPL v3]. Its source code is available in the [GitHub Repository].

DualSub is a **Java** application built with **Maven**, and it requires Java 21 or newer. To build it (packing the application and all its dependencies in a single JAR file), run `mvn clean package`. Then, you can start DualSub with `java -jar target/dualsub-<version>-jar-with-dependencies.jar`.

Downloads
---------

Released versions of DualSub are available on [GitHub Releases].

About
-----

DualSub is a personal project of [Boni Garcia], currently being updated to version 2.0.0. Comments, questions, and suggestions are always welcome in [GitHub Issues]!

[Logo]: https://bonigarcia.dev/dualsub/img/dualsub.png
[GPL v3]: https://www.gnu.org/licenses/gpl-3.0.html
[Site]: https://bonigarcia.dev/dualsub/
[DualSub online]: https://bonigarcia.dev/dualsub/online/
[Boni Garcia]: https://bonigarcia.dev/
[GitHub Repository]: https://github.com/bonigarcia/dualsub
[GitHub Releases]: https://github.com/bonigarcia/dualsub/releases
[DeepL]: https://www.deepl.com/pro-api
[LibreTranslate]: https://github.com/LibreTranslate/LibreTranslate
[GitHub Issues]: https://github.com/bonigarcia/dualsub/issues
[screenshot]: https://bonigarcia.dev/dualsub/img/dualsub-collage.png
