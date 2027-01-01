#!/usr/bin/env bash
set -euo pipefail

: "${DJL_TOKENIZERS_SOURCE:?Set DJL_TOKENIZERS_SOURCE to the DJL extensions/tokenizers source directory}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the installed Android NDK}"
: "${OUTPUT_DIR:?Set OUTPUT_DIR for the generated jniLibs directory}"

TOKENIZER_ROOT="$(cd "${DJL_TOKENIZERS_SOURCE}" && pwd)"
BUILD_DIR="${TOKENIZER_ROOT}/build"
mkdir -p "${BUILD_DIR}/classes" "${BUILD_DIR}/include" "${OUTPUT_DIR}/arm64-v8a"

export ANDROID_NDK_ROOT="${ANDROID_NDK_HOME}"
export NDK_HOME="${ANDROID_NDK_HOME}"
export RUSTFLAGS="${RUSTFLAGS:+${RUSTFLAGS} }-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384 -C link-arg=-Wl,-z,separate-loadable-segments"

javac -sourcepath "${TOKENIZER_ROOT}/src/main/java/" \
  "${TOKENIZER_ROOT}/src/main/java/ai/djl/huggingface/tokenizers/jni/TokenizersLibrary.java" \
  -h "${BUILD_DIR}/include" -d "${BUILD_DIR}/classes"
javac -sourcepath "${TOKENIZER_ROOT}/src/main/java/" \
  "${TOKENIZER_ROOT}/src/main/java/ai/djl/engine/rust/RustLibrary.java" \
  -h "${BUILD_DIR}/include" -d "${BUILD_DIR}/classes"

(
  cd "${TOKENIZER_ROOT}/rust"
  cargo ndk -t arm64-v8a -o "${BUILD_DIR}/jnilib" --platform 21 build --release --locked
)

BUILT_LIBRARY="${BUILD_DIR}/jnilib/arm64-v8a/libdjl_tokenizer.so"
test -s "${BUILT_LIBRARY}"
install -m 0644 "${BUILT_LIBRARY}" "${OUTPUT_DIR}/arm64-v8a/libdjl_tokenizer.so"
