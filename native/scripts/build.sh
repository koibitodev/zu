#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
root="$PWD"
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:?}/ndk/27.2.12479018}"
tool="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
curl --fail --location --retry 3 https://bellard.org/quickjs/quickjs-2024-01-13.tar.xz -o "$work/q.tar.xz"
tar -xJf "$work/q.tar.xz" -C "$work"
q="$work/quickjs-2024-01-13"
out="$root/patches/src/main/resources/zarchiver/scripts/native"
mkdir -p "$out"
cp "$q/LICENSE" "$out/QUICKJS-LICENSE.txt"
for pair in 'arm64-v8a:aarch64-linux-android' 'armeabi-v7a:armv7a-linux-androideabi' 'x86_64:x86_64-linux-android' 'x86:i686-linux-android'; do
  abi="${pair%%:*}"; target="${pair#*:}"
  "$tool/${target}23-clang" -shared -fPIC -O2 -D_GNU_SOURCE -DCONFIG_BIGNUM '-DCONFIG_VERSION="2024-01-13"' \
    -I"$q" "$root/native/scripts/bridge.c" "$q/quickjs.c" "$q/libregexp.c" "$q/libunicode.c" "$q/cutils.c" "$q/libbf.c" \
    -Wl,-z,max-page-size=16384 -lm -ldl -o "$out/$abi.so"
done
