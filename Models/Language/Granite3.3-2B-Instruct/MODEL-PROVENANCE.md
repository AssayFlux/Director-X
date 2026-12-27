# Granite 3.3 2B Instruct GGUF — provenance and release gate

## Selected upstream artifact

- Publisher/repository: IBM Granite, `ibm-granite/granite-3.3-2b-instruct-GGUF`
- File: `granite-3.3-2b-instruct-Q4_K_M.gguf`
- Immutable upstream revision: `5696108c96089f29893129f14ab5b1c66c32f3e2`
- Upstream file page: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/blob/5696108c96089f29893129f14ab5b1c66c32f3e2/granite-3.3-2b-instruct-Q4_K_M.gguf
- Direct source: https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/resolve/5696108c96089f29893129f14ab5b1c66c32f3e2/granite-3.3-2b-instruct-Q4_K_M.gguf
- Exact publisher-reported size: 1,545,303,328 bytes
- Publisher-reported SHA-256: `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`
- Repository model metadata declares Apache-2.0. Review the base model card and applicable notices before redistribution; do not infer weight rights from llama.cpp's source-code licence.

## Alpha Git LFS payload — verified

The previous intake-only LFS object (`787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10`) was replaced on Alpha by the exact IBM publisher artifact.

The current Git LFS pointer is:

```
version https://git-lfs.github.com/spec/v1
oid sha256:ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852
size 1545303328
```

The isolated Granite repair workflow downloaded the immutable URL, checked the exact byte count and SHA-256, wrote provenance/checksum sidecars, uploaded the LFS object and pushed the commit directly to Alpha. Workflow run #52136166245 completed successfully. The committed pointer and checksum sidecar were fetched back from Alpha and independently matched the expected values.

## Application integrity controls

- `GraniteEditModel` pins the publisher SHA-256 and rechecks the complete model payload before native loading.
- The importer accepts only local `content://` or `file://` URIs, enforces a 2,000,000,000-byte safety ceiling, stages the import, verifies the digest and publishes the file under app-private storage.
- The native runtime uses llama.cpp CPU inference with a bounded 4,096-token context and an explicit cancellation path.
- The large GGUF is not silently embedded in the base APK/AAB. Model delivery and Google Play distribution require a separate product/distribution decision.

## Remaining release gates

- Confirm Apache-2.0 terms, base-model provenance, attribution and NOTICE obligations for the exact file before redistribution.
- Complete Android ABI/device inference, prompt/template correctness, JSON reliability, memory, thermal, cancellation and latency acceptance.
- Validate model import interruption, insufficient-storage handling, replacement rollback and MADAM unload/reload on physical devices.

**Model artifact integrity status: VERIFIED.** This is not a claim of runtime acceptance, legal clearance or release readiness.
