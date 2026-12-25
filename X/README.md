# X model upload staging

`X/` is reserved for temporary model uploads and review only. Accepted artifacts are promoted into the repository-level `Models/` catalogue. Do not add production runtime dependencies to this staging directory.

Model weights are not packaged in the APK. Android engines download verified artifacts into app-private storage and validate SHA-256 before inference. See [Models/README.md](../Models/README.md) and [docs/models.md](../docs/models.md).
