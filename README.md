[![Build Status](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml/badge.svg)](https://github.com/bonigarcia/dualsub/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/bonigarcia/dualsub.svg)](https://github.com/bonigarcia/dualsub/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/bonigarcia/dualsub/total.svg)](https://github.com/bonigarcia/dualsub/releases)
[![badge-jdk](https://img.shields.io/badge/jdk-21-green.svg)](https://www.oracle.com/java/technologies/downloads/)
[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![X](https://img.shields.io/badge/follow-@boni__gg-black?logo=x)](https://x.com/boni_gg)

[![][Logo]][Site]

Copyright &copy; 2014-2027 Boni Garcia. Licensed under [GPL v3].

DualSub
=======

DualSub is a tool that **merges two subtitles** into a single file. Merged subtitles (let's call them *dual* or *bilingual subtitles*) let you watch movies and series in their original language with two sets of subtitles on screen at the same time. This is a handy way to learn a second language: whenever you miss a word or an expression, its translation is right there.

To create dual subtitles, you need two subtitle files for the same video, for instance one SRT file in English and another one in Spanish. You can get them from any subtitle website, or let DualSub read the subtitles embedded in an **MKV file** and choose which tracks to merge.

There is also **[DualSub online]**, a web version that merges subtitles (SRT, VTT, ASS, or the tracks of an MKV) directly in the browser, without installing anything and without uploading your files anywhere.

Sometimes it is hard to find subtitles for a video in both languages. For that reason, DualSub can also **translate subtitles**, for free and with nothing to set up: the translation is made on your own computer (or in your browser, with DualSub online) with [Firefox Translations], the translation engine and models of Mozilla. The model of each language is downloaded the first time it is used (about 25 MB).

![DualSub][screenshot]


Usage
-----

DualSub has a graphical interface with the same design as DualSub online: add the subtitle shown on top and the one shown below (drop the files or choose them), check the result in the **preview**, adjust the options if you want, and save the merged file. Some highlights of version 2.0.0:

* Input subtitles in **SRT**, **WebVTT** or **ASS/SSA** format, or the subtitle tracks of an **MKV** video (choosing the track of each language).
* Output in **SRT**, **WebVTT** or **ASS** format. With ASS, each language can be shown at a different edge of the screen.
* Automatic synchronization of subtitles timed in a different way, and an automatic estimation of the delay between them. Each subtitle can also be delayed (or advanced) by hand.
* Translation of a subtitle when you only have one language, on your computer and with no key (many languages, downloaded when they are needed).
* Light and dark themes, in English or Spanish, and a resizable window that looks sharp on HiDPI screens.

DualSub also has a **command line interface**, used when it is started with arguments:

```
java -jar dualsub.jar movie.en.srt movie.es.srt
java -jar dualsub.jar --layout vertical -o out.srt movie.en.vtt movie.es.vtt
java -jar dualsub.jar --layout screen -o out.ass movie.en.srt movie.es.srt
java -jar dualsub.jar --list-tracks movie.mkv
java -jar dualsub.jar --top-track 3 --bottom-track 4 movie.mkv movie.mkv
java -jar dualsub.jar --translate en:es movie.en.srt
```

The translation engine comes with the installers. With the plain JAR, it is downloaded the first time you translate, on Windows and Linux (x86-64) and macOS (Apple silicon); on other systems, you can translate with [DualSub online], or set the path of an engine built by yourself (see the folder `native`) in the environment variable `DUALSUB_TRANSLATOR`. Run `java -jar dualsub.jar --help` to see all the options (output format and charset, colors, fonts, delays, persistence, and translation, among others).

Source
------

DualSub is open source, released under the terms of [GPL v3]. Its source code is available in the [GitHub Repository].

DualSub is a **Java** application built with **Maven**, and it requires Java 21 or newer. To build it (packing the application and all its dependencies in a single JAR file), run `mvn clean package`. Then, you can start DualSub with `java -jar target/dualsub-<version>-jar-with-dependencies.jar`.

Downloads
---------

The current version is **DualSub 2.0.2**. Its installers include everything DualSub needs (also Java), so you don't have to install anything else:

| System | Download |
|--------|----------|
| Windows (10 or newer, 64 bits) | Installer (`.msi`) or portable version (`-windows-portable.zip`, unzip it and open `DualSub.exe`) |
| macOS (Apple silicon) | Disk image (`.dmg`) |
| Linux (Debian/Ubuntu, x86-64) | Package (`.deb`), installed with `sudo apt install ./dualsub_*.deb` |
| Any system with Java 21+ | Executable JAR (`dualsub-<version>.jar`), started with `java -jar` |

All of them are available on [GitHub Releases] and on the [website][Site]. DualSub is not signed with a paid certificate, so the first time you open it, Windows may show a SmartScreen warning (*More info* > *Run anyway*) and macOS may ask you to confirm it (right-click the application > *Open*).

About
-----

DualSub is a personal project of [Boni Garcia]. Comments, questions, and suggestions are always welcome in [GitHub Issues]!

[Logo]: https://bonigarcia.dev/dualsub/img/dualsub.png
[GPL v3]: https://www.gnu.org/licenses/gpl-3.0.html
[Site]: https://bonigarcia.dev/dualsub/
[DualSub online]: https://bonigarcia.dev/dualsub/online/
[Boni Garcia]: https://bonigarcia.dev/
[GitHub Repository]: https://github.com/bonigarcia/dualsub
[GitHub Releases]: https://github.com/bonigarcia/dualsub/releases
[Firefox Translations]: https://github.com/mozilla/translations
[GitHub Issues]: https://github.com/bonigarcia/dualsub/issues
[screenshot]: https://bonigarcia.dev/dualsub/img/dualsub-light.png
