# Granite 3.3 2B Instruct GGUF — provenance and release gate

## Selected upstream artifact

- Publisher/repository: IBM Granite, `ibm-granite/granite-3.3-2b-instruct-GGUF`
- File: `granite-3.3-2b-instruct-Q4_K_M.gguf`
- Upstream file page: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/blob/main/granite-3.3-2b-instruct-Q4_K_M.gguf
- Direct source: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/resolve/main/granite-3.3-2b-instruct-Q4_K_M.gguf
- Upstream file SHA-256 reported by the file page: `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`
- The current repository intake size is 1,545,303,328 bytes (estimate only, not an upstream-verified exact byte count). The importer uses a 2,000,000,000-byte safety ceiling and treats SHA-256 as the authoritative content check.
- Repository model metadata declares Apache-2.0. Review the base model card and applicable notices at the time of redistribution; do not infer weight rights from llama.cpp's source-code licence.

## Staged repository payload

The Git LFS object currently present at `Models/Language/Granite3.3-2B-Instruct/granite-3.3-2b-instruct-Q4_K_M.gguf` has SHA-256 `787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10` and is **not the same byte-for-byte artifact** as the upstream file above.

It is intake-only. Do not package, distribute, or import it into the production runtime. The Android importer is pinned to the upstream digest and rejects the staged payload.

## Pinning and remaining gates

- The importer pins the upstream file digest, not the mutable `main` branch name.
- Immutable upstream revision for the selected file: `5696108c96089f29893129f14ab5b1c66c32f3e2` (verified from the Hugging Face file page on 2026-12-27). This pins the source revision independently of the mutable `main` branch.
- The upstream file page reports SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`. This is the publisher-reported digest; the official binary has not yet been downloaded into the repository and independently re-hashed here.
- Replace the staged LFS object only after downloading the official file and independently verifying its exact size and SHA-256. Do not change the expected digest to make the current staged object pass.
- Confirm the Apache-2.0 terms and attribution/NOTICE obligations for the exact model and base model before redistribution.
- Complete Android ABI/device inference, memory, thermal, cancellation and latency acceptance before enabling this model for release.

**Release status: BLOCKED.** The importer integrity pin is corrected, but the staged file has not been replaced and physical-device acceptance has not been completed.
