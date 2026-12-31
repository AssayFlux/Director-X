#!/usr/bin/env bash
set -euo pipefail

ABI="${1:-}"
PREFIX="${2:-}"
case "$ABI" in
  arm64-v8a) TRIPLE=aarch64-linux-android; CPU_FAMILY=aarch64; CPU=aarch64 ;;
  armeabi-v7a) TRIPLE=armv7a-linux-androideabi; CPU_FAMILY=arm; CPU=armv7 ;;
  x86) TRIPLE=i686-linux-android; CPU_FAMILY=x86; CPU=i686 ;;
  x86_64) TRIPLE=x86_64-linux-android; CPU_FAMILY=x86_64; CPU=x86_64 ;;
  *) echo "Unsupported Android ABI: $ABI" >&2; exit 2 ;;
esac
[[ -n "$PREFIX" ]] || { echo "Usage: $0 ABI PREFIX" >&2; exit 2; }
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
API="${ANDROID_API_LEVEL:-26}"
JOBS="${FFMPEG_BUILD_JOBS:-2}"
HOST_TAG="${ANDROID_NDK_HOST_TAG:-linux-x86_64}"
BIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
CC="$BIN/${TRIPLE}${API}-clang"
CXX="$BIN/${TRIPLE}${API}-clang++"
AR="$BIN/llvm-ar"
RANLIB="$BIN/llvm-ranlib"
STRIP="$BIN/llvm-strip"
for tool in "$CC" "$CXX" "$AR" "$RANLIB" "$STRIP" git autoreconf make meson ninja pkg-config; do
  command -v "$tool" >/dev/null 2>&1 || { echo "Missing subtitle dependency build tool: $tool" >&2; exit 2; }
done

BUILD_ROOT="$(dirname "$PREFIX")/subtitle-deps"
SOURCE_ROOT="$BUILD_ROOT/sources"
mkdir -p "$SOURCE_ROOT" "$PREFIX"
export CC CXX AR RANLIB STRIP
export CFLAGS="-O2 -fPIC"
export CXXFLAGS="-O2 -fPIC"
export CPPFLAGS=""
export LDFLAGS=""
export PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig:$PREFIX/share/pkgconfig"
export PKG_CONFIG_LIBDIR="$PKG_CONFIG_PATH"
unset PKG_CONFIG_SYSROOT_DIR || true

clone_pinned() {
  local repo="$1" tag="$2" expected="$3" directory="$4"
  if [[ ! -d "$directory/.git" ]]; then
    git clone --quiet --depth 1 --branch "$tag" "https://github.com/$repo.git" "$directory"
  fi
  local actual
  actual="$(git -C "$directory" rev-parse HEAD)"
  if [[ "$actual" != "$expected" ]]; then
    echo "$repo $tag resolved to $actual; expected pinned commit $expected" >&2
    exit 1
  fi
}

# LGPL dependencies for the FFmpeg subtitles filter. All are built static and
# linked into libavfilter, so the APK has no extra runtime DT_NEEDED libraries.
FREETYPE="$SOURCE_ROOT/freetype"
clone_pinned "freetype/freetype" "VER-2-13-3" \
  "42608f77f20749dd6ddc9e0536788eaad70ea4b5" "$FREETYPE"
(
  cd "$FREETYPE"
  ./configure --host="$TRIPLE" --prefix="$PREFIX" \
    --disable-shared --enable-static --with-zlib=no --with-bzip2=no \
    --with-png=no --with-harfbuzz=no
  make -j"$JOBS"
  make install
)

FRIBIDI="$SOURCE_ROOT/fribidi"
clone_pinned "fribidi/fribidi" "v1.0.16" \
  "68162babff4f39c4e2dc164a5e825af93bda9983" "$FRIBIDI"
(
  cd "$FRIBIDI"
  autoreconf -fi
  ./configure --host="$TRIPLE" --prefix="$PREFIX" --disable-shared --enable-static
  make -j"$JOBS"
  make install
)

LIBASS="$SOURCE_ROOT/libass"
clone_pinned "libass/libass" "0.17.3" \
  "e46aedea0a0d17da4c4ef49d84b94a7994664ab5" "$LIBASS"
(
  cd "$LIBASS"
  autoreconf -fi
  ./configure --host="$TRIPLE" --prefix="$PREFIX" \
    --disable-shared --enable-static --disable-fontconfig \
    --disable-require-system-font-provider --disable-asm
  make -j"$JOBS"
  make install
)

test -s "$PREFIX/lib/libfreetype.a"
test -s "$PREFIX/lib/libfribidi.a"
test -s "$PREFIX/lib/libass.a"
test -s "$PREFIX/lib/pkgconfig/libass.pc"
pkg-config --exists libass
echo "Pinned LGPL subtitle dependencies built for $ABI (FreeType 2.13.3, FriBidi 1.0.16, libass 0.17.3)."
