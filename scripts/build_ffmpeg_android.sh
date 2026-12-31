#!/usr/bin/env bash
set -euo pipefail

ABI="${1:-}"
case "$ABI" in
  arm64-v8a) ARCH=aarch64; CPU=armv8-a; TRIPLE=aarch64-linux-android; MACHINE='AArch64'; MESON_CPU_FAMILY=aarch64; EXTRA=() ;;
  armeabi-v7a) ARCH=arm; CPU=armv7-a; TRIPLE=armv7a-linux-androideabi; MACHINE='ARM'; MESON_CPU_FAMILY=arm; EXTRA=(--enable-neon --enable-thumb) ;;
  x86) ARCH=x86; CPU=i686; TRIPLE=i686-linux-android; MACHINE='Intel 80386'; MESON_CPU_FAMILY=x86; EXTRA=(--disable-asm) ;;
  x86_64) ARCH=x86_64; CPU=x86-64; TRIPLE=x86_64-linux-android; MACHINE='Advanced Micro Devices X86-64'; MESON_CPU_FAMILY=x86_64; EXTRA=() ;;
  *) echo "Usage: $0 {arm64-v8a|armeabi-v7a|x86|x86_64}" >&2; exit 2 ;;
esac

ROOT="$(git rev-parse --show-toplevel)"
SOURCE="$ROOT/third_party/Media/Codecs/FFmpeg"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
API="${ANDROID_API_LEVEL:-26}"
JOBS="${FFMPEG_BUILD_JOBS:-2}"
if [[ ! "$API" =~ ^[0-9]+$ ]] || (( API < 26 )); then
  echo "ANDROID_API_LEVEL must be an integer >= 26 (received: $API)." >&2
  exit 2
fi
if [[ -z "$NDK" || ! -d "$NDK/toolchains/llvm" || ! -f "$NDK/source.properties" ]]; then
  echo "Set ANDROID_NDK_HOME to the pinned Android NDK 27.3.13750724." >&2
  exit 2
fi
NDK_VERSION="$(sed -n 's/^Pkg.Revision[[:space:]]*=[[:space:]]*//p' "$NDK/source.properties" | head -n 1)"
if [[ "$NDK_VERSION" != "27.3.13750724" ]]; then
  echo "Director X FFmpeg builds require Android NDK 27.3.13750724 (received: ${NDK_VERSION:-unknown})." >&2
  exit 2
fi
if [[ -n "$(git -C "$ROOT" status --porcelain -- third_party/Media/Codecs/FFmpeg)" ]]; then
  echo "The pinned FFmpeg source tree has local modifications; refusing to create misleading provenance." >&2
  exit 2
fi
if [[ ! -x "$SOURCE/configure" || ! -f "$SOURCE/RELEASE" ]]; then
  echo "The vendored Gamma FFmpeg source tree is incomplete." >&2
  exit 2
fi
HOST_TAG="${ANDROID_NDK_HOST_TAG:-}"
if [[ -z "$HOST_TAG" ]]; then
  case "$(uname -s)-$(uname -m)" in
    Linux-x86_64) HOST_TAG=linux-x86_64 ;;
    Darwin-arm64) HOST_TAG=darwin-x86_64 ;;
    Darwin-x86_64) HOST_TAG=darwin-x86_64 ;;
    *) echo "Unsupported NDK host: $(uname -s)-$(uname -m)" >&2; exit 2 ;;
  esac
fi
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG"
BIN="$TOOLCHAIN/bin"
CC="$BIN/${TRIPLE}${API}-clang"
CXX="$BIN/${TRIPLE}${API}-clang++"
for tool in "$CC" "$CXX" "$BIN/llvm-ar" "$BIN/llvm-ranlib" "$BIN/llvm-strip" "$BIN/llvm-nm" "$BIN/llvm-readelf"; do
  [[ -x "$tool" ]] || { echo "Missing NDK tool: $tool" >&2; exit 2; }
done

SOURCE_TREE_SHA="$(git -C "$ROOT" rev-parse "HEAD:third_party/Media/Codecs/FFmpeg")"
FFMPEG_RELEASE="$(tr -d '\r\n' < "$SOURCE/RELEASE")"
BUILD_ROOT="$ROOT/build/ffmpeg-android/$ABI"
PREFIX="$BUILD_ROOT/install"
FINAL_LIB_DIR="$ROOT/app/src/main/jniLibs/$ABI"
FINAL_HEADER_DIR="$ROOT/app/src/main/cpp/third_party/ffmpeg/$ABI/include"
if [[ -e "$FINAL_LIB_DIR" || -e "$FINAL_HEADER_DIR" ]]; then
  echo "Refusing to replace existing FFmpeg ABI outputs for $ABI." >&2
  echo "Archive and verify the existing directories before promoting a new build." >&2
  exit 1
fi
STAGE_LIB_DIR="$BUILD_ROOT/package/jniLibs/$ABI"
STAGE_HEADER_DIR="$BUILD_ROOT/package/headers/$ABI/include"
rm -rf "$BUILD_ROOT"
mkdir -p "$BUILD_ROOT" "$STAGE_LIB_DIR" "$STAGE_HEADER_DIR"

# Subtitle rendering is an explicit, pinned native dependency chain. Keep
# libass, FreeType and FriBidi as shared libraries so LGPL components remain
# replaceable and the Android loader resolves each SONAME from the APK.
DEPS_SOURCE="$BUILD_ROOT/subtitle-deps-src"
DEPS_PREFIX="$BUILD_ROOT/subtitle-deps"
mkdir -p "$DEPS_SOURCE" "$DEPS_PREFIX"
SUBTITLE_CFLAGS="-O2 -fPIC -DANDROID -D__ANDROID_API__=$API"
SUBTITLE_LDFLAGS="-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"
fetch_pinned_archive() {
  local url="$1" filename="$2" expected_sha="$3"
  local archive="$DEPS_SOURCE/$filename"
  curl --fail --location --retry 3 --retry-all-errors "$url" --output "$archive"
  echo "$expected_sha  $archive" | sha256sum --check --status || {
    echo "SHA-256 mismatch for pinned subtitle dependency: $filename" >&2
    exit 1
  }
}
FREETYPE_VERSION="2.13.3"
FREETYPE_SHA256="0550350666d427c74daeb85d5ac7bb353acba5f76956395995311a9c6f063289"
FRIBIDI_VERSION="1.0.16"
FRIBIDI_SHA256="1b1cde5b235d40479e91be2f0e88a309e3214c8ab470ec8a2744d82a5a9ea05c"
LIBASS_VERSION="0.17.4"
LIBASS_SHA256="78f1179b838d025e9c26e8fef33f8092f65611444ffa1bfc0cfac6a33511a05a"
HARFBUZZ_VERSION="10.2.0"
HARFBUZZ_SHA256="620e3468faec2ea8685d32c46a58469b850ef63040b3565cde05959825b48227"

fetch_pinned_archive \
  "https://sourceforge.net/projects/freetype/files/freetype2/$FREETYPE_VERSION/freetype-$FREETYPE_VERSION.tar.xz/download" \
  "freetype-$FREETYPE_VERSION.tar.xz" "$FREETYPE_SHA256"
fetch_pinned_archive \
  "https://github.com/fribidi/fribidi/releases/download/v$FRIBIDI_VERSION/fribidi-$FRIBIDI_VERSION.tar.xz" \
  "fribidi-$FRIBIDI_VERSION.tar.xz" "$FRIBIDI_SHA256"
fetch_pinned_archive \
  "https://github.com/libass/libass/releases/download/$LIBASS_VERSION/libass-$LIBASS_VERSION.tar.xz" \
  "libass-$LIBASS_VERSION.tar.xz" "$LIBASS_SHA256"
fetch_pinned_archive \
  "https://github.com/harfbuzz/harfbuzz/releases/download/$HARFBUZZ_VERSION/harfbuzz-$HARFBUZZ_VERSION.tar.xz" \
  "harfbuzz-$HARFBUZZ_VERSION.tar.xz" "$HARFBUZZ_SHA256"

tar -xf "$DEPS_SOURCE/freetype-$FREETYPE_VERSION.tar.xz" -C "$DEPS_SOURCE"
tar -xf "$DEPS_SOURCE/fribidi-$FRIBIDI_VERSION.tar.xz" -C "$DEPS_SOURCE"
tar -xf "$DEPS_SOURCE/libass-$LIBASS_VERSION.tar.xz" -C "$DEPS_SOURCE"
tar -xf "$DEPS_SOURCE/harfbuzz-$HARFBUZZ_VERSION.tar.xz" -C "$DEPS_SOURCE"

# FreeType is kept lean; optional zlib, PNG, BZip2, HarfBuzz and Brotli
# integrations are disabled because libass links its own pinned shaping stack.
(
  cd "$DEPS_SOURCE/freetype-$FREETYPE_VERSION"
  CC="$CC" AR="$BIN/llvm-ar" RANLIB="$BIN/llvm-ranlib" \
    CFLAGS="$SUBTITLE_CFLAGS" LDFLAGS="$SUBTITLE_LDFLAGS" \
    ./configure --host="$TRIPLE" --prefix="$DEPS_PREFIX" \
      --enable-shared --disable-static --without-zlib \
      --without-bzip2 --without-png --without-harfbuzz --without-brotli
  make -j"$JOBS"
  make install
)

# FriBidi's upstream release uses Meson. Cross-file paths are absolute and
# host-machine metadata is selected from the same ABI matrix as FFmpeg.
MESON_CROSS_FILE="$BUILD_ROOT/fribidi-android-cross.ini"
cat > "$MESON_CROSS_FILE" <<EOF
[binaries]
c = '$CC'
ar = '$BIN/llvm-ar'
strip = '$BIN/llvm-strip'
pkgconfig = 'pkg-config'

[host_machine]
system = 'android'
cpu_family = '$MESON_CPU_FAMILY'
cpu = '$CPU'
endian = 'little'

[properties]
needs_exe_wrapper = true

[built-in options]
c_args = ['-O2', '-fPIC', '-DANDROID', '-D__ANDROID_API__=$API']
c_link_args = ['-Wl,-z,max-page-size=16384', '-Wl,-z,common-page-size=16384']
default_library = 'shared'
EOF
meson setup "$BUILD_ROOT/fribidi-build" "$DEPS_SOURCE/fribidi-$FRIBIDI_VERSION" \
  --cross-file "$MESON_CROSS_FILE" --prefix "$DEPS_PREFIX" --libdir lib \
  --buildtype release -Ddefault_library=shared -Dbin=false -Ddocs=false \
  -Dtests=false -Ddeprecated=false
ninja -C "$BUILD_ROOT/fribidi-build" -j"$JOBS"
ninja -C "$BUILD_ROOT/fribidi-build" install

# HarfBuzz is cross-compiled as a static dependency of libass. This keeps the
# shaping engine (including complex-script shaping) inside libass.so and avoids
# adding a second C++ runtime SONAME to the APK.
HARFBUZZ_CROSS_FILE="$BUILD_ROOT/harfbuzz-android-cross.ini"
cat > "$HARFBUZZ_CROSS_FILE" <<EOF
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$BIN/llvm-ar'
strip = '$BIN/llvm-strip'
pkgconfig = 'pkg-config'

[host_machine]
system = 'android'
cpu_family = '$MESON_CPU_FAMILY'
cpu = '$CPU'
endian = 'little'

[properties]
needs_exe_wrapper = true

[built-in options]
c_args = ['-O2', '-fPIC', '-DANDROID', '-D__ANDROID_API__=$API']
cpp_args = ['-O2', '-fPIC', '-DANDROID', '-D__ANDROID_API__=$API']
c_link_args = ['-Wl,-z,max-page-size=16384', '-Wl,-z,common-page-size=16384']
cpp_link_args = ['-Wl,-z,max-page-size=16384', '-Wl,-z,common-page-size=16384']
default_library = 'static'
EOF
meson setup "$BUILD_ROOT/harfbuzz-build" "$DEPS_SOURCE/harfbuzz-$HARFBUZZ_VERSION" \
  --cross-file "$HARFBUZZ_CROSS_FILE" --prefix "$DEPS_PREFIX" --libdir lib \
  --buildtype release -Ddefault_library=static -Dtests=disabled -Ddocs=disabled \
  -Dutilities=disabled -Dintrospection=disabled -Dglib=disabled -Dgobject=disabled \
  -Dcairo=disabled -Dchafa=disabled -Dicu=disabled -Dfreetype=disabled \
  -Dgraphite2=disabled -Dbenchmark=disabled
ninja -C "$BUILD_ROOT/harfbuzz-build" -j"$JOBS"
ninja -C "$BUILD_ROOT/harfbuzz-build" install
test -s "$DEPS_PREFIX/lib/libharfbuzz.a"
PKG_CONFIG_PATH="$DEPS_PREFIX/lib/pkgconfig" PKG_CONFIG_LIBDIR="$DEPS_PREFIX/lib/pkgconfig" pkg-config --exists harfbuzz

# libass uses the app's Android system-font directory. HarfBuzz is enabled for
# correct Arabic, Indic and other complex-script shaping; Fontconfig is not
# required or linked into the Android package.
(
  cd "$DEPS_SOURCE/libass-$LIBASS_VERSION"
  PKG_CONFIG_PATH="$DEPS_PREFIX/lib/pkgconfig" \
  PKG_CONFIG_LIBDIR="$DEPS_PREFIX/lib/pkgconfig" \
  CC="$CC" AR="$BIN/llvm-ar" RANLIB="$BIN/llvm-ranlib" \
  CFLAGS="$SUBTITLE_CFLAGS" LDFLAGS="$SUBTITLE_LDFLAGS -L$DEPS_PREFIX/lib" \
  LIBS="-lc++_static -lc++abi -lunwind -lm" \
    ./configure --host="$TRIPLE" --prefix="$DEPS_PREFIX" \
      --enable-shared --disable-static --disable-fontconfig \
      --disable-require-system-font-provider
  PKG_CONFIG_PATH="$DEPS_PREFIX/lib/pkgconfig" \
  PKG_CONFIG_LIBDIR="$DEPS_PREFIX/lib/pkgconfig" \
    make -j"$JOBS"
  PKG_CONFIG_PATH="$DEPS_PREFIX/lib/pkgconfig" \
  PKG_CONFIG_LIBDIR="$DEPS_PREFIX/lib/pkgconfig" \
    make install
)

cd "$SOURCE"
make distclean >/dev/null 2>&1 || true
CONFIGURE_ARGS=(
  "--prefix=$PREFIX"
  "--target-os=android" "--arch=$ARCH" "--cpu=$CPU"
  "--enable-cross-compile" "--sysroot=$TOOLCHAIN/sysroot"
  "--cc=$CC" "--cxx=$CXX"
  "--ar=$BIN/llvm-ar" "--ranlib=$BIN/llvm-ranlib"
  "--strip=$BIN/llvm-strip" "--nm=$BIN/llvm-nm"
  "--enable-shared" "--disable-static" "--enable-pic"
  "--disable-programs" "--disable-doc" "--disable-debug"
  "--disable-autodetect" "--disable-network" "--disable-x86asm"
  "--disable-gpl" "--disable-version3" "--disable-nonfree"
  "--enable-avutil" "--enable-swresample" "--enable-swscale"
  "--enable-avcodec" "--enable-avformat" "--enable-avfilter"
  "--enable-libass" "--enable-filter=subtitles" "--enable-filter=ass"
  "--extra-cflags=-fPIC -DANDROID -D__ANDROID_API__=$API -I$DEPS_PREFIX/include"
  "--extra-ldflags=-L$DEPS_PREFIX/lib -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"
  "${EXTRA[@]}"
)
printf '%q ' "$SOURCE/configure" "${CONFIGURE_ARGS[@]}" > "$BUILD_ROOT/configure-command.txt"
printf '\n' >> "$BUILD_ROOT/configure-command.txt"
PKG_CONFIG_PATH="$DEPS_PREFIX/lib/pkgconfig" \
PKG_CONFIG_LIBDIR="$DEPS_PREFIX/lib/pkgconfig" \
  "$SOURCE/configure" "${CONFIGURE_ARGS[@]}"
grep -Fx "#define CONFIG_SUBTITLES_FILTER 1" "$SOURCE/config_components.h"
grep -Fx "#define CONFIG_ASS_FILTER 1" "$SOURCE/config_components.h"
grep -Fx "#define CONFIG_LIBASS 1" "$SOURCE/config.h"
make -j"$JOBS"
make install

# FFmpeg is installed into PREFIX, while the independently built LGPL
# subtitle libraries live in DEPS_PREFIX. Merge their shared objects into the
# final ABI install tree before SONAME, ELF and dependency-closure validation.
for component in ass freetype fribidi; do
  dependency_library="$DEPS_PREFIX/lib/lib${component}.so"
  [[ -f "$dependency_library" ]] || {
    echo "Missing built subtitle dependency: $dependency_library" >&2
    exit 1
  }
  cp -a "$DEPS_PREFIX/lib/lib${component}.so"* "$PREFIX/lib/"
done

declare -a FFMPEG_SONAMES=()
declare -a RUNTIME_COMPONENTS=(avutil swresample swscale avcodec avformat avfilter ass freetype fribidi)
for component in "${RUNTIME_COMPONENTS[@]}"; do
  installed="$PREFIX/lib/lib${component}.so"
  [[ -f "$installed" ]] || { echo "Missing built library: $installed" >&2; exit 1; }
  soname="$("$BIN/llvm-readelf" -d "$installed" | sed -n 's/.*(SONAME).*\[\(.*\)\].*/\1/p' | head -n 1)"
  if [[ ! "$soname" =~ ^lib${component}\.so(\.[0-9]+)?$ ]]; then
    echo "Unexpected FFmpeg SONAME for $component: ${soname:-missing}" >&2
    exit 1
  fi
  FFMPEG_SONAMES+=("$soname")
  # Android resolves DT_NEEDED by SONAME, not by the CMake import filename.
  cp -L "$installed" "$STAGE_LIB_DIR/lib${component}.so"
  cp -L "$installed" "$STAGE_LIB_DIR/$soname"
done
cp -a "$PREFIX/include/." "$STAGE_HEADER_DIR/"
[[ -f "$SOURCE/config.h" ]] || { echo "FFmpeg configure did not produce config.h" >&2; exit 1; }
cp "$SOURCE/config.h" "$STAGE_HEADER_DIR/config.h"
if [[ -f "$SOURCE/config_components.h" ]]; then cp "$SOURCE/config_components.h" "$STAGE_HEADER_DIR/config_components.h"; fi

for component in "${RUNTIME_COMPONENTS[@]}"; do
  library="$STAGE_LIB_DIR/lib${component}.so"
  actual="$("$BIN/llvm-readelf" -h "$library" | sed -n 's/^[[:space:]]*Machine:[[:space:]]*//p')"
  [[ "$actual" == "$MACHINE" ]] || { echo "$library has unexpected ELF machine: $actual (expected $MACHINE)" >&2; exit 1; }
  python3 - "$BIN/llvm-readelf" "$library" <<'PY'
import re, subprocess, sys
text = subprocess.check_output([sys.argv[1], "-l", sys.argv[2]], text=True)
alignments = [int(value, 16) for value in re.findall(r"^\s*LOAD\s+.*?\s+(0x[0-9a-fA-F]+)\s*$", text, re.MULTILINE)]
if not alignments or any(value < 0x4000 for value in alignments):
    raise SystemExit(f"{sys.argv[2]} has a LOAD segment below 16 KB alignment: {alignments}")
PY
done

# Reject unresolved DT_NEEDED dependencies before creating a promotable package.
for library in "$STAGE_LIB_DIR"/*.so; do
  while IFS= read -r needed; do
    [[ -z "$needed" ]] && continue
    case "$needed" in
      libc.so|libm.so|libdl.so|liblog.so|libandroid.so|libz.so|libjnigraphics.so|libmediandk.so|libOpenSLES.so|libatomic.so) ;;
      *)
        resolved=false
        for soname in "${FFMPEG_SONAMES[@]}"; do
          [[ "$needed" == "$soname" ]] && resolved=true
        done
        [[ "$resolved" == true ]] || { echo "Unresolved/non-system dependency $needed in $library" >&2; exit 1; }
        ;;
    esac
  done < <("$BIN/llvm-readelf" -d "$library" | sed -n 's/.*(NEEDED).*\[\(.*\)\].*/\1/p')
done

python3 - "$ROOT" "$ABI" "$SOURCE_TREE_SHA" "$FFMPEG_RELEASE" "$NDK" "$API" "$STAGE_LIB_DIR" "$BUILD_ROOT" "$BIN/llvm-readelf" <<'PY'
import hashlib, json, pathlib, sys
root, abi, source_sha, release, ndk, api, lib_dir, build_root, readelf = sys.argv[1:]
lib_dir = pathlib.Path(lib_dir)
components = ('avutil', 'swresample', 'swscale', 'avcodec', 'avformat', 'avfilter', 'ass', 'freetype', 'fribidi')
import re, subprocess
libraries = {name: hashlib.sha256((lib_dir / f'lib{name}.so').read_bytes()).hexdigest() for name in components}
sonames = {}
for name in components:
    dynamic = subprocess.check_output([readelf, '-d', str(lib_dir / f'lib{name}.so')], text=True)
    match = re.search(r'\(SONAME\).*?\[([^]]+)\]', dynamic)
    if not match:
        raise SystemExit(f'missing SONAME for lib{name}.so')
    sonames[name] = match.group(1)
manifest = {
    'schemaVersion': 3, 'abi': abi, 'ffmpegRelease': release,
    'sourceTreeSha': source_sha, 'ndkVersion': pathlib.Path(ndk).name,
    'androidApi': int(api),
    'licenseProfile': 'LGPL-only; GPL/version3/nonfree disabled; libass ISC; FreeType FTL; FriBidi LGPL-2.1+; HarfBuzz MIT/ISC',
    'autodetect': False, 'network': False, 'librariesSha256': libraries,
    'librariesSoname': sonames,
    'subtitleRenderer': {
        'enabled': True, 'renderer': 'libass', 'linkage': 'shared',
        'libassVersion': '0.17.4', 'libassSha256': '78f1179b838d025e9c26e8fef33f8092f65611444ffa1bfc0cfac6a33511a05a',
        'freetypeVersion': '2.13.3', 'freetypeSha256': '0550350666d427c74daeb85d5ac7bb353acba5f76956395995311a9c6f063289',
        'fribidiVersion': '1.0.16', 'fribidiSha256': '1b1cde5b235d40479e91be2f0e88a309e3214c8ab470ec8a2744d82a5a9ea05c',
        'fontconfig': False, 'harfbuzz': True, 'harfbuzzVersion': '10.2.0', 'harfbuzzSha256': '620e3468faec2ea8685d32c46a58469b850ef63040b3565cde05959825b48227'
    },
    'configureCommand': (pathlib.Path(build_root) / 'configure-command.txt').read_text().strip(),
}
(lib_dir / 'directorx-ffmpeg-build-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
PY

make distclean >/dev/null 2>&1 || true

mkdir -p "$(dirname "$FINAL_LIB_DIR")" "$(dirname "$FINAL_HEADER_DIR")"
mv "$STAGE_LIB_DIR" "$FINAL_LIB_DIR"
mv "$STAGE_HEADER_DIR" "$FINAL_HEADER_DIR"
echo "FFmpeg $FFMPEG_RELEASE built for $ABI; libraries, configured headers and manifest are ready."
echo "Libraries: $FINAL_LIB_DIR"
echo "Headers:   $FINAL_HEADER_DIR"
