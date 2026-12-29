#!/usr/bin/env bash
# Refaz app/libs/libretrodroid.aar a partir do commit original e do patch desta pasta.
# Precisa de JDK 17 e, no SDK do Android: ndk;26.1.10909125, cmake;3.22.1, platforms;android-35, build-tools;34.0.0
set -euo pipefail
aqui="$(cd "$(dirname "$0")" && pwd)"
trabalho="$(mktemp -d)"
trap 'rm -rf "$trabalho"' EXIT
git clone https://github.com/Swordfish90/LibretroDroid "$trabalho"
cd "$trabalho"
git checkout ff29deb257cf835d20a44676f1c84c374778e855
git submodule update --init --depth 1
git apply "$aqui"/*.patch
./gradlew :libretrodroid:assembleRelease
cp libretrodroid/build/outputs/aar/libretrodroid-release.aar "$aqui/../../app/libs/libretrodroid.aar"
