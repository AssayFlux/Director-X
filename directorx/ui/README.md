# UI integration boundary

The existing Alpha-derived Android UI remains authoritative under `app/src/main`. Screens render application state and dispatch typed intents; they must not invoke FFmpeg, JNI, worker executables or MOLI internals directly. Migration requires screen and navigation parity, accessibility/resource parity and UI regression tests. No UI files are relocated by this scaffold.
