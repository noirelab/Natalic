#!/usr/bin/env bash
# Refaz app/src/main/jniLibs/arm64-v8a/libmelondsds.so com o renderizador em OpenGL ES 3.2.
# Precisa, no SDK do Android, de: ndk;26.1.10909125 e cmake;3.22.1
set -euo pipefail
aqui="$(cd "$(dirname "$0")" && pwd)"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
ndk="$sdk/ndk/26.1.10909125"
cmake="$sdk/cmake/3.22.1/bin"
trabalho="$(mktemp -d)"
trap 'rm -rf "$trabalho"' EXIT
cd "$trabalho"
baixar() { git init -q "$1"; git -C "$1" fetch -q --depth 1 "$2" "$3"; git -C "$1" checkout -q FETCH_HEAD; }
baixar melondsds https://github.com/JesseTG/melonds-ds f394adbacb5722ee97c1b37c8064da9a25818310
baixar melonds https://github.com/JesseTG/melonDS 16f127dbb587a73371827ce79689c5d237c4b59b
git -C melondsds apply "$aqui/melondsds-opengl-es.patch"
git -C melonds apply "$aqui/melonds-opengl-es.patch"
includes="$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include"
libs="$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/26"
"$cmake/cmake" -G Ninja -DCMAKE_MAKE_PROGRAM="$cmake/ninja" -S melondsds -B build \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release -DBUILD_TESTING=OFF \
    -DENABLE_OPENGL=ON -DOPENGL_PROFILE=OpenGLES32 -DFETCHCONTENT_SOURCE_DIR_MELONDS="$trabalho/melonds" \
    -DOpenGLES_V1_INCLUDE_DIR="$includes" -DOpenGLES_V2_INCLUDE_DIR="$includes" -DOpenGLES_V3_INCLUDE_DIR="$includes" \
    -DOpenGLES_V31_INCLUDE_DIR="$includes" -DOpenGLES_V32_INCLUDE_DIR="$includes" \
    -DOpenGLES_V1_LIBRARY="$libs/libGLESv1_CM.so" -DOpenGLES_V2_LIBRARY="$libs/libGLESv2.so" -DOpenGLES_V3_LIBRARY="$libs/libGLESv3.so"
# O NDK 26 não compila o SHA por hardware desta dependência sem elevar o processador mínimo
sed -i 's/__clang_major__ >= 16/__clang_major__ >= 99/' build/_deps/libretro-common-src/hash/lrc_hash.c
"$cmake/ninja" -C build
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" \
    -o "$aqui/../../app/src/main/jniLibs/arm64-v8a/libmelondsds.so" build/src/libretro/melondsds_libretro_android.so
