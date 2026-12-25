# AI model upload staging (Gamma)

Upload downloaded model artifacts into this directory so they can be reviewed and moved into their feature-owned runtime locations.

## Upload rules

- Upload the original upstream artifact files; do not rename, recompress, or modify them.
- Do not upload `vocab.json` for the staged Whisper encoder/decoder revision: `WhisperEngine` downloads and verifies its own pinned vocabulary separately.
- Keep each model in its own subfolder using the names below.
- Include a `SHA256SUMS.txt` file in each folder, generated from the exact uploaded bytes.
- Include the upstream model-card URL and immutable revision in a `SOURCE.txt` file.
- Do not upload API keys, private user data, or unrelated files.
- Large model binaries may exceed GitHub's normal file-size limits. If so, provide release assets or a secure external download URL instead; do not split binaries manually.

## Expected upload layout

```
X/
  whisper-tiny-en/
    encoder_model.onnx
    decoder_model.onnx
    # vocab.json is fetched separately by WhisperEngine
    SOURCE.txt
    SHA256SUMS.txt
  selfie-segmenter/
    selfie_segmenter.tflite
    SOURCE.txt
    SHA256SUMS.txt
  modnet/
    model_quantized.onnx
    SOURCE.txt
    SHA256SUMS.txt
  udnie/
    udnie-9.onnx
    SOURCE.txt
    SHA256SUMS.txt
  real-esrgan-x4plus/
    real-esrgan-x4plus-128.onnx
    SOURCE.txt
    SHA256SUMS.txt
  rife-4.9/
    rife49.onnx
    SOURCE.txt
    SHA256SUMS.txt
  lama-dilated/
    LaMa-Dilated.onnx
    SOURCE.txt
    SHA256SUMS.txt
  sam2.1-hiera-tiny/
    encoder.onnx
    decoder.onnx
    SOURCE.txt
    SHA256SUMS.txt
  granite-ttm-r2/
    [checkpoint/export files]
    SOURCE.txt
    SHA256SUMS.txt
```

## What happens after upload

The model files are staging inputs only. They are not automatically bundled into the APK. Each artifact must pass filename, size, SHA-256, tensor-contract, runtime compatibility, licence and device-memory checks. Accepted files will be moved into their documented feature-owned locations and the engines/registry updated accordingly.

For normal app runtime, model assets belong in app-private storage managed by `ModelDownloadManager`; the `X/` directory is only a temporary repository handoff area.
