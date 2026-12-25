# Model upload handoff (archived)

The model artifacts have been relocated to the root [`models/`](../models/README.md) catalog. Do not upload model weights here.

New artifacts must be placed in their feature-owned directory under `models/`, with `Source.txt` and `Sha256Sums.txt`. Preserve upstream provenance, verify hashes against the exact bytes, and keep large model weights out of APK assets. Runtime engines download into app-private storage and verify their pinned checksums before activation.
