# AI Director language-model decision

**Status:** Android integration code exists on Alpha; release enablement remains blocked on verified model provisioning and physical-device acceptance  
**Target:** Android devices with 6 GB physical RAM  
**Decision:** IBM Granite 3.3 2B Instruct, GGUF Q4_K_M  
**Runtime target:** vendored llama.cpp through an Android NDK/JNI inference service  
**Execution owner:** MOLI C++20

## Selected model

- Model: `ibm-granite/granite-3.3-2b-instruct`
- GGUF repository: `ibm-granite/granite-3.3-2b-instruct-GGUF`
- Quantization: `Q4_K_M`
- Approximate file size: 1.55 GB (Hugging Face repository listing)
- Model-weight licence shown by IBM: Apache-2.0
- GGUF architecture: Granite; the official GGUF repository documents llama.cpp usage.
- Initial runtime profile for 6 GB devices: 4,096-token context, bounded output, one inference at a time, model loaded on demand, specialist models unloaded or paused when memory pressure requires it.

Download:
`https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF/resolve/main/granite-3.3-2b-instruct-Q4_K_M.gguf`

Model cards:
- `https://huggingface.co/ibm-granite/granite-3.3-2b-instruct`
- `https://huggingface.co/ibm-granite/granite-3.3-2b-instruct-GGUF`

The model card lists English, German, Spanish, French, Japanese, Portuguese, Arabic, Czech, Italian, Korean, Dutch and Chinese. Hindi and Bengali are not in that published supported-language list; test them explicitly before claiming support. Whisper multilingual transcription does not make the language model itself multilingual.

## Responsibility boundaries

- Granite 3.3 Instruct: interpret the user's request, reason about the edit, choose relevant specialist analyses and emit a bounded structured edit plan.
- MOLI C++20: validate the plan, enforce permissions and timeline invariants, execute transactions, retain undo/checkpoints and report actual outcomes.
- Granite TTM-R2: optional MADAM time-series memory/resource forecaster only. It is not a chat model, instruction planner or editing agent.
- Whisper, Silero VAD, YAMNet, SigLIP2, EfficientDet and Pose Landmarker: specialist perception/audio tasks. They do not replace the language model.

Never let model output invoke arbitrary shell commands, paths, native symbols or unrestricted C++ operations. Use a versioned JSON command schema, strict parser/schema validation, tool allowlists, explicit user authorization, idempotency, cancellation and undo.

## Current Alpha integration audit

The repository contains a vendored source tree at `third_party/AI/Inference/llama.cpp` and upstream licence/notice records. This is not evidence that the Android application uses it.

At the time of this decision:
- `app/src/main/cpp/CMakeLists.txt` builds MOLI core/JNI but does not add or link llama.cpp/ggml.
- `app/src/main/cpp/jni/moli_bridge.cpp` reports that llama.cpp model inference is not linked.
- `engine/host` has a `LlamaPlanner` that runs an external `llama-cli`; it is a host deployment adapter and is not the Android runtime.
- SAGE's Android implementation is deterministic planning, not Granite LLM inference.
- The Android JNI model-load/generate/unload API, local verified import path, tokenizer/chat-template contract and static integration tests now exist. Physical-device acceptance remains outstanding.

The current Alpha contains the Android JNI/runtime integration, strict plan validation and editor transaction path. It is **integrated in code but not release-accepted**: the staged GGUF does not match the official artifact digest, and physical-device inference/performance tests remain mandatory. Keep the capability unavailable unless a user imports a file matching the pinned official digest.

## Required Android integration gates

1. Pin the exact llama.cpp source revision already vendored; preserve its licence and third-party notices.
2. Build only the required llama.cpp/ggml libraries for supported Android ABIs with CMake/NDK; avoid shipping host CLI/server binaries.
3. Add a Kotlin lifecycle/download manager for the GGUF: resumable transfer, user consent, free-space preflight, SHA-256 verification, atomic install, replacement/rollback and deletion.
4. Add a JNI API for load, generate/stream, cancel, unload and error reporting. Keep JNI calls off the UI thread and release native contexts deterministically.
5. Use Granite's matching chat template and test tokenizer/special-token handling, stop sequences and bounded JSON output. Do not assume that generic JSON mode equals reliable tool calling.
6. Route only validated JSON tool requests into MOLI's existing registered Tools. Keep SAGE/MOLI as the execution authority; do not create a second editor engine.
7. Profile 6 GB devices with the preview decoder, timeline and active specialist workload. Record peak PSS/native heap, load time, tokens/sec, thermal throttling and cancellation latency. Reduce context or unload specialists under pressure; never assume the 1.55 GB file size equals total runtime memory.
8. Add JVM/native tests for malformed output, unknown tools, duplicate operations, invalid timeline ranges, prompt injection in media metadata, cancellation, low-memory refusal, model corruption and crash recovery.
9. Enable the capability only after physical-device acceptance on the minimum supported ABI/device class. Keep the deterministic planner as a fallback when the GGUF is absent or inference fails.

## Separate Granite TTM-R2 release warning

The TTM-R2 model is a distinct MADAM forecasting model. Its own licence-review document currently says model-weight redistribution/commercial rights require review. The TTM-R2 model is distinct from Granite 3.3. Its own model-weight redistribution/commercial-use review remains open; ensure packaging is disabled until the review is complete and do not infer its rights from the Granite 3.3 licence.

## Acceptance decision

Granite 3.3 2B Instruct Q4_K_M is the selected candidate for Director X's offline language-model role. It is not yet an approved release capability. The first release should use a 4K context profile and strict MOLI command validation; benchmark real editing prompts and memory behaviour before replacing any existing planner path.
