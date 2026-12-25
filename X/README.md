# Model Library Relocation

The model artifacts formerly staged in this temporary `X/` handoff directory have moved to `Assets/Models/<Capability>/<ModelName>/`.

- Directory and filename stems use PascalCase (for example, `WhisperTinyEn/EncoderModel.onnx`).
- Large ONNX/TFLite files remain Git LFS objects; `Assets/Models/.gitattributes` applies LFS tracking.
- Each model directory retains `Source.txt` and `Sha256Sums.txt`.
- Android engines continue downloading pinned upstream artifacts into app-private storage and verifying SHA-256. These repository copies are not APK assets and are not loaded directly by the app.
- Granite TTM-R2 remains under `MAAM/models/GraniteTTM/`.

See [the model registry](../docs/models.md) and [the model-library/runtime map](../docs/model-assets-integration.md).
