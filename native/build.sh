#!/usr/bin/env bash
#
# (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# Builds dualsub-translator (the local translation engine of DualSub) with the
# official sources of bergamot-translator, for the operating system where it
# runs (Linux, macOS or Windows with Visual Studio). Usage:
#
#   native/build.sh [output-folder]   (default: native/dist)

set -euo pipefail

BERGAMOT_REPO=https://github.com/browsermt/bergamot-translator
BERGAMOT_COMMIT=9271618ebbdc5d21ac4dc4df9e72beb7ce644774 # v0.4.5 + fixes (May 2024)

HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$(mkdir -p "${1:-$HERE/dist}" && cd "${1:-$HERE/dist}" && pwd)"
WORK="${WORK:-$HERE/work}"
SRC="$WORK/bergamot-translator"
BUILD="$WORK/build"

if [ ! -d "$SRC/.git" ]; then
  git clone --quiet "$BERGAMOT_REPO" "$SRC"
fi
git -C "$SRC" fetch --quiet --depth 1 origin "$BERGAMOT_COMMIT" || true
git -C "$SRC" checkout --quiet "$BERGAMOT_COMMIT"
git -C "$SRC" submodule update --quiet --init --recursive

# Fixes for current compilers and CMake 4 (also for the projects that are
# configured during the build, such as PCRE2)
export CMAKE_POLICY_VERSION_MINIMUM=3.5
perl -pi -e 's/constexpr unicode_script::ScriptType kAnyType/const unicode_script::ScriptType kAnyType/' \
  "$SRC/3rd_party/marian-dev/src/3rd_party/sentencepiece/src/trainer_interface.cc"
# Warnings of current compilers must not stop the build
perl -pi -e 's/-Werror; -Wextra;/-Wextra;/' "$SRC/3rd_party/marian-dev/CMakeLists.txt"
# Old zlib: on current macOS SDKs, TARGET_OS_MAC must not be taken as classic Mac OS
perl -pi -e 's/^#if defined\(MACOS\) \|\| defined\(TARGET_OS_MAC\)$/#if defined(MACOS)/' \
  "$SRC/3rd_party/marian-dev/src/3rd_party/zlib/zutil.h"

cp "$HERE/dualsub-translator.cpp" "$SRC/app/"
if ! grep -q dualsub-translator "$SRC/app/CMakeLists.txt"; then
  printf '\nadd_executable(dualsub-translator dualsub-translator.cpp)\ntarget_link_libraries(dualsub-translator PRIVATE bergamot-translator)\n' >> "$SRC/app/CMakeLists.txt"
fi

OPTIONS=(-DCMAKE_BUILD_TYPE=Release -DGIT_SUBMODULE=OFF -DSSPLIT_USE_INTERNAL_PCRE2=ON
         -DCOMPILE_TESTS=OFF -DCMAKE_POLICY_VERSION_MINIMUM=3.5)
EXE=dualsub-translator
case "$(uname -s)" in
  Linux*)
    OPTIONS+=(-DUSE_WASM_COMPATIBLE_SOURCE=ON -DBUILD_ARCH=x86-64-v2
              "-DCMAKE_EXE_LINKER_FLAGS=-static-libstdc++ -static-libgcc")
    ;;
  Darwin*)
    if [ "$(uname -m)" = "arm64" ]; then
      # The minimal (WASM compatible) sources use Eigen, which does not build
      # on ARM with Marian; the matrix products use Apple Accelerate instead
      OPTIONS+=(-DUSE_WASM_COMPATIBLE_SOURCE=OFF -DCOMPILE_LIBRARY_ONLY=ON -DUSE_MKL=OFF
                -DBUILD_ARCH=armv8-a -DUSE_APPLE_ACCELERATE=ON -DCOMPILE_CPU=ON -DCOMPILE_CUDA=OFF)
    else
      OPTIONS+=(-DUSE_WASM_COMPATIBLE_SOURCE=ON -DBUILD_ARCH=x86-64-v2 -DUSE_APPLE_ACCELERATE=OFF)
    fi
    OPTIONS+=(-DUSE_FBGEMM=OFF -DUSE_STATIC_LIBS=ON -DCMAKE_OSX_DEPLOYMENT_TARGET=11.0)
    ;;
  MINGW*|MSYS*|CYGWIN*)
    # PCRE2 is linked statically (MSVC reads extra options from CL)
    export CL="-DPCRE2_STATIC"
    OPTIONS+=(-DUSE_WASM_COMPATIBLE_SOURCE=ON -DBUILD_ARCH=x86-64-v2 -DUSE_STATIC_LIBS=ON)
    EXE=dualsub-translator.exe
    ;;
esac

cmake -S "$SRC" -B "$BUILD" "${OPTIONS[@]}"
JOBS="$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo "${NUMBER_OF_PROCESSORS:-2}")"
if [ "$EXE" = "dualsub-translator.exe" ]; then
  # With MSVC, the internal PCRE2 is built as pcre2-8-static.lib, but it is
  # linked as pcre2-8.lib
  cmake --build "$BUILD" --config Release --target pcre2 --parallel "$JOBS"
  PCRE2_LIB="$(find "$BUILD" -iname 'pcre2-8-static*.lib' | head -1)"
  cp "$PCRE2_LIB" "$BUILD/lib/pcre2-8.lib"
fi
cmake --build "$BUILD" --config Release --target dualsub-translator --parallel "$JOBS"

BIN="$(find "$BUILD" -name "$EXE" -type f | head -1)"
cp "$BIN" "$OUT/$EXE"
case "$EXE" in
  *.exe) ;;
  *) strip "$OUT/$EXE" 2>/dev/null || strip -x "$OUT/$EXE" || true ;;
esac
cp "$SRC/LICENSE" "$OUT/LICENSE-bergamot-translator.txt"
"$OUT/$EXE" --version
ls -l "$OUT"
