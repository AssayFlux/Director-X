# Director X model catalogue

This directory is the canonical repository-side catalogue for version-pinned model artifacts. It is not an Android assets directory. Model weights must not be copied into the APK by default; delivery is governed by the model-pack design, licensing gates and runtime registry.

## Layout

- `Speech/WhisperTinyEn/` — existing Whisper tiny.en encoder and decoder.
- `Speech/WhisperTinyMultilingual/` — newly staged multilingual Whisper encoder and decoder; tokenizer, vocabulary, generation configuration, language-token handling and runtime adapter still require verification.
- `Vision/EfficientDetLite0/` — newly staged INT8 object detector; labels, preprocessing and output contract still require verification.
- `Vision/PoseLandmarkerLite/` — newly staged MediaPipe pose task model; task metadata, runtime API and device acceptance still require verification.
- `Vision/SigLIP2W8A16/` — newly staged archive; archive contents, both encoder paths, tokenizer, processor configuration and ONNX Runtime/device compatibility require verification.
- `Audio/YAMNet/` — newly staged audio-event classifier; class labels, sample-rate/window contract and runtime adapter require verification.
- `Audio/SileroVAD/` — staged ONNX payload identified by the project owner as Silero VAD; graph metadata, tensor/state contract, source and runtime compatibility still require verification.
- `Language/Granite3.3-2B-Instruct/` — newly staged GGUF weights; tokenizer, chat template, llama.cpp compatibility, context limits and device-memory acceptance require verification.
- `Segmentation/Sam21HieraTiny/` — SAM 2.1 Hiera Tiny encoder and decoder.
- `Segmentation/SelfieSegmenter/` — MediaPipe Selfie Segmenter.
- `Matting/ModNet/` — quantized MODNet.
- `StyleTransfer/Udnie/` — Udnie style-transfer model.
- `Upscaling/RealEsrganX4Plus/` — Real-ESRGAN x4plus.
- `Interpolation/Rife49/` — RIFE 4.9.
- `Inpainting/LamaDilated/` — LaMa-Dilated.

## Integration and release status

The newly staged artifacts are **catalogue intake only**, not production-enabled integrations. Their Git LFS object IDs and byte lengths are recorded in `INCOMING_MODEL_ASSETS.md`. Those hashes establish payload identity, not upstream provenance or redistribution rights.

Before enabling or distributing any model, add immutable upstream source/revision, exact weight and sidecar licenses, required attribution/NOTICE files, complete payload inventory, preprocessing/postprocessing and tensor contracts, runtime/delegate compatibility, peak-memory budgets, device acceptance results and model-specific tests. Do not infer model-weight licensing from a runtime library license.

Whisper multilingual must remain separate from the existing tiny.en implementation and tokenizer. Granite 3.3 2B Instruct is distinct from MADAM's Granite TTM-R2 forecaster. FFmpeg remains the media pipeline; it is not an inference runtime. MOLI C++20 remains the editing execution authority.

Granite TTM-R2 is MADAM-owned and remains under `MADAM/models/GraniteTTM/`.
