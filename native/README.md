dualsub-translator
==================

Local translation engine of the desktop application of DualSub: a small program (`dualsub-translator.cpp`) built with [bergamot-translator](https://github.com/browsermt/bergamot-translator), the engine of Firefox Translations (MPL-2.0). It translates with the models of Mozilla, which DualSub downloads from the [Mozilla model registry](https://mozilla.github.io/translations/model-registry/) the first time each language is used (they are kept in `~/.dualsub/models`).

`build.sh` downloads the official sources of bergamot-translator (a fixed commit) and builds the program for the current system (Linux, macOS, or Windows with Visual Studio and Git Bash). The workflow `.github/workflows/translator.yml` builds it for Windows, macOS and Linux, and `release.yml` puts it in the installers, in the folder `translator` next to `dualsub.jar`.

To use it from the JAR or the command line, set its path in the environment variable `DUALSUB_TRANSLATOR`.

Protocol: `dualsub-translator [--threads N] model1.yml [model2.yml]` prints `ready` when the models are loaded; then it reads batches of texts (one per line, an empty line at the end of each batch) and writes the translations in the same way. With two models, the text goes through both (English as pivot).
