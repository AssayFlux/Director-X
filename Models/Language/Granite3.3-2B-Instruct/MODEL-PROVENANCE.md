# Granite 3.3 2B Instruct GGUF — provenance and release gate

## Selected upstream artifact

- Publisher/repository: IBM Granite, `ibm-granite/granite-3.3-2b-instruct-GGUF`
- File: `granite-3.3-2b-instruct-Q4_K_M.gguf`
- Immutable upstream revision: `5696108c96089f29893129f14ab5b1c66c32f3e2`
- Upstream file page: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/blob/5696108c96089f29893129f14ab5b1c66c32f3e2/granite-3.3-2b-instruct-Q4_K_M.gguf
- Direct source: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/resolve/5696108c96089f29893129f14ab5b1c66c32f3e2/granite-3.3-2b-instruct-Q4_K_M.gguf
- Upstream file SHA-256 reported by the file page: `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`
- The immutable upstream file page reports an exact size of 1,545,303,328 bytes and SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`. The importer uses a 2,000,000,000-byte safety ceiling and treats SHA-256 as the authoritative content check.
- Repository model metadata declares Apache-2.0. Review the base model card and applicable notices at the time of redistribution; do not infer weight rights from llama.cpp's source-code licence.

## Staged repository payload

The previous intake-only LFS object (`787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10`) was replaced on Alpha by the exact IBM publisher artifact. The current Git LFS pointer is `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`, size 1,545,303,328 bytes. The GitHub Actions download step independently checked both exact size and SHA-256 before the LFS upload; the committed pointer and sidecar were then fetched back from Alpha and verified.

## Pinning and remaining gates

- The importer pins the upstream file digest, not the mutable `main` branch name.
- The pinned immutable revision and publisher-reported byte count/digest are used by `.github/workflows/download-model-binaries.yml`. That manual workflow downloads only the pinned URL, verifies exact bytes and SHA-256, then stages the verified binary through the existing Git LFS rule.
- The workflow has been engineered but has not yet been dispatched in this session. Until it completes and Alpha contains the new LFS pointer, the old object remains intake-only and must not be redistributed.
- Do not change the expected digest to make the current staged object pass.
- Confirm the Apache-2.0 terms and attribution/NOTICE obligations for the exact model and base model before redistribution.
- Complete Android ABI/device inference, memory, thermal, cancellation and latency acceptance before enabling this model for release.

**Model artifact integrity status: VERIFIED.** The official bytes are now stored in Git LFS on Alpha. Runtime inference, memory/thermal/latency and physical-device acceptance remain separate release gates.
