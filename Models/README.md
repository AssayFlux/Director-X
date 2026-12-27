# Director X model catalogue

This directory is the canonical repository-side catalogue for version-pinned model artifacts. It is not an Android assets directory: model weights must not be bundled into the APK. Runtime engines download accepted files into feature-owned app-private storage and verify SHA-256 before inference.

## Layout

- `Speech/WhisperTinyEn/` — Whisper tiny.en encoder and decoder.
- `Segmentation/Sam21HieraTiny/` — SAM 2.1 Hiera Tiny encoder and decoder.
- `Segmentation/SelfieSegmenter/` — MediaPipe Selfie Segmenter.
- `Matting/ModNet/` — quantized MODNet.
- `StyleTransfer/Udnie/` — Udnie style-transfer model.
- `Upscaling/RealEsrganX4Plus/` — Real-ESRGAN x4plus.
- `Interpolation/Rife49/` — RIFE 4.9.
- `Inpainting/LamaDilated/` — LaMa-Dilated.

Each model folder contains `Source.txt` and `Sha256Sums.txt` provenance records. Model-weight licensing, tensor-contract compatibility, device memory and performance must be validated independently before release. Granite TTM-R2 is MADAM-owned and remains under `MADAM/models/GraniteTTM/`.
