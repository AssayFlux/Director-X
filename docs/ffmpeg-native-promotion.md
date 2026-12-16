# FFmpegKitNext 9.0.2 native promotion

Director X vendors FFmpegKitNext 9.0.2 as a local AAR. The checked-in binary is not promoted from an arbitrary upstream run: it must be built by the pinned Director X workflow and verified against that workflow's retained artifact.

## Build

1. Merge the reviewed workflow/tooling PR into Alpha after its validation checks pass.
2. Open **Actions → FFmpegKitNext 9.0.2 native build** on **Alpha** and run **workflow_dispatch**.
3. Wait for all five ABI jobs and the final assembly job to succeed:
   - armeabi-v7a
   - armeabi-v7a-neon
   - arm64-v8a
   - x86
   - x86_64
4. Download the single artifact named `ffmpeg-kit-next-9.0.2-native-promotion`. Do not combine ABI artifacts manually.

The workflow checks out the wrapper at `9f04bf1e3c97def70b98e198cb80a57b43ef5b45`, uses its pinned `android-r27d` Nix development shell (NDK 27.3.13750724), verifies and applies the Director X source preparation/security changes, builds each ABI separately, then merges only the JNI payloads. The assembler rejects missing/extra ABIs, inconsistent non-native AAR contents, mismatched POMs and duplicate native paths.

## Promote a successful run

Extract the complete promotion artifact into a directory, then create a promotion branch from the exact Alpha commit used by that successful run. Run the promotion script from that checkout. Use the run's exact **head SHA**, **created_at** timestamp and **head_branch** from the GitHub Actions run page/API (the expected branch is Alpha):

```bash
python3 scripts/promote_ffmpeg_kit_next_9_artifact.py \
  --artifact-dir /path/to/ffmpeg-kit-next-9.0.2-native-promotion \
  --run-id 123456789 \
  --head-sha 0123456789abcdef0123456789abcdef01234567 \
  --built-at 2026-12-16T00:00:00Z \
  --branch Alpha
```

The script checks the artifact metadata and SHA256SUMS before updating the vendored AAR/POM, Gradle checksum, native lock, source offer, notices, registry and model documentation. It does not invent run IDs or timestamps.

After promotion, run:

```bash
python3 -m unittest scripts/test_merge_ffmpeg_kit_next_9_aar.py scripts/test_verify_ffmpeg_promotion_provenance.py
python3 scripts/verify_native_supply_chain.py --self-test
```

Review and commit the promoted binary and metadata on the promotion branch, then merge that reviewed change into Alpha.

## Production signing gate

The production AAB workflow checks that:

- the lock names a successful, manually dispatched native build in `AssayFlux/Director-X`;
- the run executed this exact workflow, on the recorded branch and head SHA, at the recorded timestamp;
- the workflow and source-preparation files at that run's head match the reviewed release sources;
- the retained promotion artifact is present and unexpired;
- the retained AAR/POM bytes, SHA256SUMS, five-ABI metadata and vendored AAR/POM all match.

The verifier runs before the signing step. Missing, expired, failed, stale, mismatched or untrusted evidence blocks signing. Do not bypass this gate or replace provenance values by hand.
