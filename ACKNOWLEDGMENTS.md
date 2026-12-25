# Director X — Upstream acknowledgments

This file is the project-level attribution index for the Gamma integration branch. It is not a complete software bill of materials, a legal opinion, or proof that every component, model, or asset is cleared for redistribution. The exact release variant must be reconciled against its resolved dependencies, native build manifest, model inventory, and packaged notices.

## Application lineage

Director X incorporates portions of **ClearCut** (formerly NovaCut), authored by **SysAdminDoc**:

- Source: https://github.com/SysAdminDoc/ClearCut
- License: MIT
- Preserve the original copyright and permission notice in [UPSTREAM-LICENSE-MIT.txt](UPSTREAM-LICENSE-MIT.txt) with all covered copies and substantial portions.

The Alpha-derived application/UI lineage remains distinct from the third-party components listed below. AssayFlux ownership claims do not extend to upstream contributions.

## Director X processing engine and upstream catalogue

Gamma incorporates the C++ processing engine and selected source mirrors. The engine's upstream catalogue identifies these projects; a catalogue entry does not mean the project is built, linked, packaged, or enabled as an Android worker:

1. GGML
2. llama.cpp
3. ONNX Runtime
4. SentencePiece
5. MediaPipe
6. FAISS
7. whisper.cpp
8. Real-ESRGAN
9. RIFE
10. SAM2
11. RNNoise
12. spdlog
13. FlatBuffers
14. nlohmann/json
15. fmt
16. Google Benchmark
17. CLI11
18. GoogleTest
19. Taskflow
20. FFmpeg
21. libplacebo
22. XNNPACK
23. OpenTimelineIO
24. Open3D
25. OpenCV

The source mirrors and copied upstream notices are under `third_party/` and `LICENSES/Upstream/`. The collected upstream licence texts are indexed in [LICENSES/Upstream/UPSTREAM_LICENSES.md](LICENSES/Upstream/UPSTREAM_LICENSES.md). Preserve per-file notices and nested third-party notices; the root licence of a project may not cover every file in its source tree.

## FFmpeg — direct upstream source

Gamma contains the FFmpeg source tree at `third_party/Media/Codecs/FFmpeg/`. Its `RELEASE` file identifies the checked-in source as `9.1.git`. The upstream `LICENSE.md` states that the default FFmpeg codebase is generally LGPL-2.1-or-later, while explicitly enabling certain optional components can change the resulting licence to GPL. The repository retains FFmpeg's LGPL and GPL licence texts under `LICENSES/Upstream/MOLI 03 - FFMPEG/`.

The intended Gamma integration is a direct native libav* build and JNI bridge, not FFmpegKit. Do not infer that the Android runtime is ready merely because the source tree exists: the required per-ABI shared libraries, configured headers, build provenance, enabled-component list, and operation-level tests must all be present before release. Until that gate passes, do not claim FFmpeg is available in the Android app.

## Other software, models, and assets

- Android/Gradle runtime dependencies: generate notices from the exact resolved release dependency graph.
- Native libraries: retain each upstream licence, third-party notice, build configuration, and source/provenance record.
- Models, weights, datasets, fonts, icons, sample media, and generated assets: record their exact source and independent terms. A source-code licence does not automatically license model weights or media assets.

See [NOTICE](NOTICE), [LICENSES/README.md](LICENSES/README.md), and [docs/LICENSING_STATUS.md](docs/LICENSING_STATUS.md).

## Release requirements

Before distributing a build, verify the exact components actually shipped, all applicable licence and attribution texts, source/corresponding-source availability, any required relinking materials or written offers, model/asset rights, and the release-specific notice bundle. Obtain owner and qualified legal review. This file alone is not release clearance.
