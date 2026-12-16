> **Current status — 16 Dec 2026:** Model availability is controlled by `scripts/capability_registry.json` and runtime requirements. A model notice is not proof that a weight is bundled, licensed for commercial redistribution, or validated on-device. Do not add model files or change availability without provenance, checksum, runtime and license review. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# AI model notices and attribution

Director X does not bundle these model weights. Each model is downloaded only after the user chooses Download in the AI tools panel. The application verifies the pinned SHA-256 before creating an ONNX session.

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

## MODNet premium matting candidate — not active

The official [ZHKKKe/MODNet repository](https://github.com/ZHKKKe/MODNet) currently describes its code and models as Apache-2.0. However, the repository maintainer's historical [license clarification](https://github.com/ZHKKKe/MODNet/issues/25) states that the repository's pretrained models were provided for non-commercial use under CC BY-NC-SA 4.0. These statements conflict. Director X does not download, bundle, or execute MODNet weights, and must not enable them for paid/commercial use until the maintainer provides written clarification. No MODNet ONNX artifact, checksum, or native runtime is currently approved.

Robust Video Matting is explicitly excluded and must not be added.

## Important limitations

- A checksum proves the downloaded bytes match the pinned artifact; it does not prove inference correctness, model suitability, or device performance.
- Real-ESRGAN is generative super-resolution and may synthesize plausible details that were not present in the source.
- Model output may vary by device/runtime/provider. Director X currently uses its existing ONNX Runtime CPU/XNNPACK architecture; no NPU/GPU acceleration is claimed by these integrations.
- Do not mark any feature as release-ready until the current Alpha build, reference-output parity, editor round-trip, cancellation/recovery, memory/thermal, and supported API/device acceptance checks pass.
