[![Build Status](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml/badge.svg)](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Twitter](https://img.shields.io/badge/follow-@boni_gg-green.svg)](https://twitter.com/boni_gg)

[![][Logo]][Site]

Copyright &copy; 2014-2026 Boni Garcia. Licensed under [GPL v3].

DualSub
=======

DualSub is a tool which allows you to **merge two subtitles** in a single file. The idea of using merged subtitles (let's call them *dual subtitles* or *bilingual subtitles*) is to watch movies/series in original version with two sets of subtitles. This can be used to learn a second language while watching movies/series. Watching movies/series with dual subtitles you will never be in doubt anymore of those expressions you do not understand, since the translation is instantaneous.

If you want to create your own dual subtitles, you need two subtitles for a single video (for instance, the first SRT subtitle in English and the second one in other language). There are plenty of web sites available to collect SRT files, for example [opensubtitles]. DualSub can also read the subtitles embedded in **MKV files**, letting you choose the subtitle tracks to merge.

DualSub also allows you to **translate subtitles**. Sometimes, it is difficult to find the subtitles for a given content in two different languages. For that reason, DualSub is able to translate subtitles using an online translation service: [DeepL] (which offers a free API key) or [LibreTranslate] (open source, which can be self-hosted).

A picture is worth a thousand words:

![][screenshot]


Source
------

DualSub is open source, released under the terms of [GPL v3]. The source code of this project can be cloned from the [GitHub Repository].

DualSub is a **Java** application built with **Maven**. It requires Java 21 or newer. To build the application (including all its dependencies in a single JAR file), run the command `mvn clean package`. The resulting file is `target/dualsub-<version>-jar-with-dependencies.jar`.

Downloads
---------

Binary releases for Windows, Linux, and Mac OS X are available on [GitHub Releases].

About
-----

DualSub is a personal project of [Boni Garcia], currently being updated for version 2.0.0. Comments, questions, and suggestions are always very welcome in [GitHub Issues]!

[Logo]: https://bonigarcia.dev/dualsub/img/dualsub.png
[GPL v3]: https://www.gnu.org/copyleft/gpl.html
[Site]: https://bonigarcia.dev/dualsub/
[Boni Garcia]: https://bonigarcia.dev/
[GitHub Releases]: https://github.com/bonigarcia/dualsub/releases
[opensubtitles]: https://www.opensubtitles.org/
[DeepL]: https://www.deepl.com/pro-api
[LibreTranslate]: https://github.com/LibreTranslate/LibreTranslate
[GitHub Issues]: https://github.com/bonigarcia/dualsub/issues
[screenshot]: https://bonigarcia.dev/dualsub/img/dualsub-collage.png
