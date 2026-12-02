#!/bin/sh
# Builds libopumadblock.so for the four Android ABIs into app/src/main/jniLibs (checked in, so a normal Gradle build
# needs no Rust) and a host library into target/release for the JVM unit tests (UboEngineTest).
#
# Reproducible: F-Droid runs this script too and must get the same libraries. So the versions are fixed (Rust in
# rust-toolchain.toml, the NDK below, cargo-ndk below) and no folder of the machine ends up in the libraries
# (--remap-path-prefix). Needs: rustup, cargo-ndk, the NDK version below in the Android SDK.
#   cargo install cargo-ndk --version 4.1.2 --locked
#   ./build.sh            (Android libraries + tests + host library)
#   ./build.sh android    (Android libraries only; what F-Droid runs)
set -eu
cd "$(dirname "$0")"
HERE="$(pwd)"
ROOT="$(cd ../.. && pwd)"
[ -f "$HOME/.cargo/env" ] && . "$HOME/.cargo/env"

NDK_VERSION=29.0.14206865
if [ -z "${ANDROID_NDK_HOME:-}" ]; then
    SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk\.dir=//p' "$ROOT/local.properties" 2>/dev/null)}}"
    ANDROID_NDK_HOME="$SDK/ndk/$NDK_VERSION"
fi
[ -d "$ANDROID_NDK_HOME" ] || { echo "NDK $NDK_VERSION not found at $ANDROID_NDK_HOME" >&2; exit 1; }
export ANDROID_NDK_HOME

# the crates' source folder and this folder appear in panic messages: replace them with fixed names
CARGO_DIR="${CARGO_HOME:-$HOME/.cargo}"
# (CARGO_ENCODED_RUSTFLAGS: flags separated by 0x1f, so a folder name with spaces stays one flag)
SEP="$(printf '\037')"
export CARGO_ENCODED_RUSTFLAGS="--remap-path-prefix=$CARGO_DIR/registry/src=/cargo/registry/src$SEP--remap-path-prefix=$HERE=/build/adblock-jni"
export SOURCE_DATE_EPOCH=0

if [ "${1:-}" != "android" ]; then cargo test --release; fi
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -t x86 -P 32 -o "$ROOT/app/src/main/jniLibs" build --release --locked
if [ "${1:-}" != "android" ]; then cargo build --release --locked; fi   # host library for the JVM unit tests
ls -l "$ROOT"/app/src/main/jniLibs/*/libopumadblock.so
