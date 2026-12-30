# Kokoro English TTS — model provenance and rights

## Selected model

- Model card: https://huggingface.co/hexgrad/Kokoro-82M
- Upstream discussion: https://huggingface.co/hexgrad/Kokoro-82M/discussions/14
- Android inference adapter: Sherpa-ONNX
- Packaged model files: `model.onnx`, `voices.bin`, `tokens.txt`
- Related shared lexicon: `Models/Speech/SherpaTts/lexicon-en-us.txt`

## Alpha asset integrity

| File | SHA-256 |
|---|---|
| `model.onnx` | `e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641` |
| `voices.bin` | `a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad` |
| `tokens.txt` | `4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b` |

These hashes identify the reviewed Alpha payloads. Re-verify against the exact package manifest and release artifact before distribution.

## Rights and attribution

The public base model card identifies Apache-2.0 for the Kokoro base model weights. This does not automatically establish rights for the exact ONNX conversion, speaker embeddings/voice pack, tokenizer sidecar, training data or phonemizer dependencies. Each component needs its own provenance, applicable terms and attribution review.

**Release status: rights review required.** The artifact-level disposition is in [the model rights register](../../../../docs/MODEL_ASSET_RIGHTS_REGISTER.md). Do not infer commercial redistribution permission from the base model's licence label alone.

## Runtime and readiness

The Android path uses Sherpa-ONNX for offline English synthesis and WAV output. A bundled file and registered runtime do not prove successful inference on every device. Verify initialization, voice selection, memory, latency, audio focus, cancellation and output correctness on the target device matrix. Do not advertise additional language/voice coverage unless the exact installed voice assets support it.
