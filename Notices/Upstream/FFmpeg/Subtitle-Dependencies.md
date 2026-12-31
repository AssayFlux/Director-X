# FFmpeg subtitle-rendering dependencies — third-party notice

Director X enables FFmpeg's `subtitles` and `ass` filters through the following pinned native components:

| Component | Version | Licence | Android linkage |
|---|---:|---|---|
| libass | 0.17.4 | ISC | Shared `libass.so` |
| FreeType | 2.13.3 | FreeType Project License (FTL) | Shared `libfreetype.so` |
| FriBidi | 1.0.16 | GNU LGPL 2.1 | Shared `libfribidi.so` |
| HarfBuzz | 10.2.0 | Old MIT | Static inside `libass.so` |
| UCDN | bundled with HarfBuzz | ISC | Static inside HarfBuzz/libass |

Preserve all copyright and permission notices. Full upstream licence texts are reproduced in `Licences/Upstream/UPSTREAM_LICENSES.md`. Source release URLs, SHA-256 pins and the Android NDK build recipe are maintained in `scripts/build_ffmpeg_android.sh` and each ABI's build manifest.

The FFmpeg, libass, FreeType and FriBidi components are distributed as shared libraries; HarfBuzz is statically linked into the shared libass library. FriBidi remains dynamically linked to preserve the LGPL relinking boundary. This subtitle stack does not enable GPL-only FFmpeg components.

FreeType attribution: portions of this software are copyright © 2024 The FreeType Project (www.freetype.org). All rights reserved.
