# Director X assets

The repository has one shared source-asset library, organized by purpose rather than by internal engine or subsystem.

- `Branding/` — approved Director X marks, lockups, signature artwork and attribution graphics.
- `Models/` — versioned machine-learning weights and runtime model artifacts; model cards and inference documentation live under `docs/models/`.
- `Icons/` — approved interface and product icons.
- `Images/` — illustrations, interface imagery and sample stills.
- `Fonts/` — fonts with their redistribution notices.
- `Presets/` — reusable editing, export, color and audio presets.
- `Media/` — approved shared media resources.

Android runtime resources remain under `app/src/main/res/` and `app/src/main/assets/`. This directory is the shared source/brand asset library, not a replacement for Android resource packaging.

Retain provenance, licence, attribution and modification records for every external asset. Do not add private user media, credentials or generated build caches.
