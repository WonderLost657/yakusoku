#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
ndk=$1
abi=$2
out=$3
jni=${4:-$out/jni}
case "$abi" in
  arm64-v8a) target=aarch64-linux-android ;;
  armeabi-v7a) target=armv7-linux-androideabi ;;
  x86) target=i686-linux-android ;;
  x86_64) target=x86_64-linux-android ;;
  *) echo "Unsupported ABI $abi" >&2; exit 1 ;;
esac
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
clang="$bin/${target/armv7-/armv7a-}26-clang"
[[ -x "$clang" ]] || { echo "Missing NDK linker $clang" >&2; exit 1; }
rustup target list --installed | grep -qx "$target" || { echo "Run rustup target add $target in native/" >&2; exit 1; }
export CARGO_TARGET_DIR="$out/cargo"
export RUSTFLAGS="--remap-path-prefix=$PWD=/velocity -C linker=$clang -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-soname,libyakusoku_core.so -C link-arg=-Wl,--build-id=sha1"
cargo build --locked --offline --release --target "$target" -j 2
lib=libyakusoku_core.so
mkdir -p "$jni/$abi"
"$bin/llvm-strip" --strip-unneeded -o "$jni/$abi/$lib" "$CARGO_TARGET_DIR/$target/release/$lib"
"$bin/llvm-readelf" -h -d -n "$jni/$abi/$lib" | grep -E 'Machine:|SONAME|NEEDED|Build ID'
