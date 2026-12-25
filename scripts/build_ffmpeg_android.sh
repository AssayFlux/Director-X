#!/usr/bin/env bash
set -euo pipefail

ABI="${1:-}"
case "$ABI" in
  arm64-v8a) ARCH=aarch64; CPU=armv8-a; TRIPLE=aarch64-linux-android; MACHINE='AArch64'; EXTRA=() ;;
  armeabi-v7a) ARCH=arm; CPU=armv7-a; TRIPLE=armv7a-linux-androideabi; MACHINE='ARM'; EXTRA=(--enable-neon --enable-thumb) ;;
  x86) ARCH=x86; CPU=i686; TRIPLE=i686-linux-android; MACHINE='Intel 80386'; EXTRA=(--disable-asm) ;;
  x86_64) ARCH=x86_64; CPU=x86_64; TRIPLE=x86_64-linux-android; MACHINE='Advanced Micro Devices X86-64'; EXTRA=() ;;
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
  "--extra-cflags=-fPIC -DANDROID -D__ANDROID_API__=$API"
  "--extra-ldflags=-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"
  "${EXTRA[@]}"
)
printf '%q ' "$SOURCE/configure" "${CONFIGURE_ARGS[@]}" > "$BUILD_ROOT/configure-command.txt"
printf '\n' >> "$BUILD_ROOT/configure-command.txt"
"$SOURCE/configure" "${CONFIGURE_ARGS[@]}"
make -j"$JOBS"
make install

declare -a FFMPEG_SONAMES=()
for component in avutil swresample swscale avcodec avformat avfilter; do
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

for component in avutil swresample swscale avcodec avformat avfilter; do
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
components = ('avutil', 'swresample', 'swscale', 'avcodec', 'avformat', 'avfilter')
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
    'schemaVersion': 2, 'abi': abi, 'ffmpegRelease': release,
    'sourceTreeSha': source_sha, 'ndkVersion': pathlib.Path(ndk).name,
    'androidApi': int(api), 'licenseProfile': 'LGPL-only; GPL/version3/nonfree disabled',
    'autodetect': False, 'network': False, 'librariesSha256': libraries,
    'librariesSoname': sonames,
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
