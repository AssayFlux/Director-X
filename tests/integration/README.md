# Gamma integration acceptance

Integration tests must prove the application-to-MOLI path, not just that a shared library loads.

Required gates:
- Native engine construction and JNI/Kotlin contract round-trip.
- At least one registered in-process worker executes a real operation.
- Job progress, failure propagation and cancellation.
- SAF/MediaStore descriptor I/O and output publication.
- Memory admission under valid, unavailable and pressured telemetry.
- Worker availability only after runtime initialization and self-tests.
- ABI-specific native load and 16 KB page-size checks.
- End-to-end UI workflow using the real application integration layer.

A catalogue entry, source directory or diagnostic JNI response is not an acceptance pass.
