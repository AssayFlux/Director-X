# Upstream software licence inventory

This directory preserves third-party software licence texts and project-specific licence records for upstream components used, evaluated or vendored by Director X.

The corresponding distribution-facing notice records are under `Notices/Upstream/`; acknowledgement records are under `Acknowledgements/Upstream/`. Pinned submodule licence material is indexed in `Submodules/README.md`.

The presence of a licence file or source tree does not prove that a component is linked into a particular Android variant. Determine release obligations from the exact source revision, build configuration, resolved dependencies and packaged artifact. Preserve nested third-party notices from every upstream source tree.

See [licensing, attribution and notices](../../docs/LICENSING_ATTRIBUTION_AND_NOTICES.md).

## FFmpeg subtitle-rendering dependencies

The Android FFmpeg packages include pinned subtitle-rendering dependencies. Their complete upstream licence texts (libass, FreeType, FriBidi, HarfBuzz and HarfBuzz's UCDN component) are preserved in [UPSTREAM_LICENSES.md](UPSTREAM_LICENSES.md), under the dedicated subtitle-rendering section. The user-facing notice is in `Notices/Upstream/FFmpeg/Subtitle-Dependencies.md`.
