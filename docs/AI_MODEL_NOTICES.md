> **Alpha packaging and rights note — 28 December 2026:** This file contains artifact-specific historical and current model provenance notes. Alpha's `app/build.gradle.kts` copies selected model assets from `Models/Audio`, `Models/Vision`, `Models/Speech` and `Models/Segmentation` into the Android app assets; other catalogue entries may be optional downloads or candidates. Do not use the old blanket claim that all model weights are download-only or that none are bundled. The Gradle include list, exact release variant and final APK/AAB contents are authoritative for packaging.
>
> Model-weight, tokenizer, voice, lexicon, class-map and converted-artifact rights are separate from source-code licenses. A checksum proves byte identity only. Do not enable public redistribution until each exact artifact's pinned source, model card/license, commercial-use and redistribution terms, required attribution, and release packaging have been reviewed. Granite TTM-R2 remains separately gated under `Licences/Models/GraniteTTM/`. This file is not legal clearance or device-validation evidence.
>
# AI model notices and attribution

This file contains per-artifact provenance and rights notes for bundled, optional-download and candidate models. It is not a statement that every listed model is currently packaged or installed. The current 17-file Android bundle is enumerated in [model asset integration](model-assets-integration.md); other catalogue entries may remain user-installed downloads or gated candidates. Runtime download/install paths verify pinned hashes before model use. Review the packaging and rights status of each row before making a distribution claim.

## Real-ESRGAN x4plus

- Artifact: `bukuroo/RealESRGAN-ONNX`, `real-esrgan-x4plus-128.onnx`, revision `a1f365e2ef85ca5d4c66325e76bc7e26374c9642`.
- SHA-256: `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d`.
- License: BSD-3-Clause. Preserve the original Real-ESRGAN copyright and license notices.
- Attribution: Real-ESRGAN by Xintao Wang, Liangbin Xie, Chao Dong, and Ying Shan (Tencent ARC Lab / partner research institutions). The ONNX tile export is a format conversion/re-host; the re-host model card identifies the file as byte-identical to the pinned upstream artifact.
- Source: https://huggingface.co/bukuroo/RealESRGAN-ONNX

## RIFE v4.9

- Artifact: `edgetools/rife/rife49.onnx`, revision `18dcfbe2c349d5922e353708153581d2039c576c`.
- Size: 21,458,882 bytes.
- SHA-256: `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f`.
- License: MIT. The ONNX model card attributes the v4.9 weights to hzwer/Practical-RIFE and the algorithm to Megvii's RIFE work. Retain the MIT license and attribution.
- Source: https://huggingface.co/edgetools/rife

## Fast Neural Style Transfer — Udnie

- Artifact: `onnxmodelzoo/udnie-9/udnie-9.onnx`, revision `ab74109f694dc8117f5e39a8571ac53bf83618f6`.
- Size: 6,728,029 bytes.
- SHA-256: `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d`.
- License notice: the model README contains `SPDX-License-Identifier: BSD-3-Clause`; Hugging Face model metadata and the ONNX Model Zoo repository identify Apache-2.0. Preserve both notices and obtain owner/legal confirmation on the applicable model-weight terms before commercial redistribution. Only Udnie is currently exposed; other styles are not enabled.
- Source: https://huggingface.co/onnxmodelzoo/udnie-9

## SAM 2.1 Hiera Tiny (image mode)

- Artifacts: `cstr/sam2.1-hiera-tiny-ONNX`, `encoder.onnx` and `decoder.onnx`, revision `faf41b83f58802f81d241f941bc71490799871bc`.
- Encoder: 109,473,919 bytes; SHA-256 `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5`.
- Decoder: 20,655,795 bytes; SHA-256 `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247`.
- License: Apache-2.0. SAM 2.1 is copyright Meta Platforms, Inc. and affiliates. The ONNX files are converted weights, not retrained weights.
- Scope: this ONNX export supports image-mode point prompts. Director X samples the clip and re-runs image-mode SAM at block-matched points to create mask keyframes; this is not SAM2's learned video-memory propagation.
- Source: https://huggingface.co/cstr/sam2.1-hiera-tiny-ONNX

## MODNet portrait matting — upstream Apache-2.0; converted artifact review pending

- Upstream implementation and pretrained model licence: Apache-2.0. The maintainer's 2020 clarification described the then-current repository as CC BY-NC-SA 4.0, but the maintainer later confirmed the licence was changed after the paper was accepted; the current repository README and LICENSE are Apache-2.0. See [license history issue #25](https://github.com/ZHKKKe/MODNet/issues/25), [licence change discussion #53](https://github.com/ZHKKKe/MODNet/issues/53), and the current [LICENSE](https://github.com/ZHKKKe/MODNet/blob/master/LICENSE).
- ONNX conversion candidate: [Xenova/modnet](https://huggingface.co/Xenova/modnet), pinned repository revision `fa2fa546052fba4c08921230a26cc69a333fca12`.
- Candidate file: `onnx/model_quantized.onnx`; SHA-256 `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a`; approximate size 6.63 MiB. The file must be re-downloaded and independently verified before activation.
- The exported ONNX graph and conversion recipe must be validated against a trusted MODNet reference, including input/output names, normalization, spatial dimensions, aspect-preserving padding/mapping, and output-mask parity. A source repository licence does not automatically establish the converted artifact's provenance or commercial redistribution rights.
- The model is not bundled. Download is explicit, checksum-pinned, on-device, and gated to Pro HD matting. Beta uses Kotlin + ONNX Runtime; C++/JNI and Rust/JNI are not required. Commercial availability remains blocked on owner/legal confirmation for the exact converted artifact.

Robust Video Matting is explicitly excluded and must not be added.

## Important limitations

- A checksum proves the downloaded bytes match the pinned artifact; it does not prove inference correctness, model suitability, or device performance.
- Real-ESRGAN is generative super-resolution and may synthesize plausible details that were not present in the source.
- Model output may vary by device/runtime/provider. Director X currently uses its existing ONNX Runtime CPU/XNNPACK architecture; no NPU/GPU acceleration is claimed by these integrations.
- Do not mark any feature as release-ready until the current Beta build, reference-output parity, editor round-trip, cancellation/recovery, memory/thermal, and supported API/device acceptance checks pass.
