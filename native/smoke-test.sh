#!/usr/bin/env bash
#
# (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# Translates two sentences from English to Spanish with dualsub-translator
# and the Mozilla model. Usage: native/smoke-test.sh path/to/dualsub-translator

set -euo pipefail

ENGINE="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
REGISTRY=https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data
DIR="$(mktemp -d)"
PY=$(command -v python3 || command -v python)
FILES=$(curl -fsSL "$REGISTRY/db/models.json" | "$PY" -c '
import json, sys
m = [x for x in json.load(sys.stdin)["models"]["en-es"] if x["releaseStatus"] == "Release"][0]["files"]
print(m["model"]["path"], m["lexicalShortlist"]["path"], m["vocab"]["path"])')
for f in $FILES; do
  curl -fsSL "$REGISTRY/$f" | gunzip > "$DIR/$(basename "$f" .gz)"
done
cd "$DIR"
cat > config.yml <<YML
relative-paths: true
models:
- $(ls model.*)
vocabs:
- $(ls vocab.*)
- $(ls vocab.*)
shortlist:
- $(ls lex.*)
- false
beam-size: 1
normalize: 1.0
word-penalty: 0
max-length-break: 128
mini-batch-words: 1024
workspace: 128
max-length-factor: 2.0
skip-cost: true
cpu-threads: 0
quiet: true
quiet-translation: true
gemm-precision: int8shiftAlphaAll
alignment: soft
YML
OUT=$(printf 'Where are you going?\nI told you, I do not want to talk about it.\n\n' | "$ENGINE" --threads 2 config.yml 2>/dev/null | tr -d '\r')
echo "$OUT"
echo "$OUT" | head -1 | grep -qx ready
echo "$OUT" | grep -qi "vas"
echo "Smoke test passed"
