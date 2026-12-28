#pragma once

#include <array>
#include <string_view>

namespace moli::engine::workers {
// Stable worker codenames. Concrete Tool plugins register under the matching codename.
// A codename is an address, not a claim that the corresponding backend is installed.
struct Codename {
    std::string_view code;
    std::string_view role;
    std::string_view primary_backend;
};
inline constexpr std::array<Codename, 22> catalog{{
    {"ORBIT", "Timeline and project orchestration", "OpenTimelineIO"},
    {"LENS", "Media probing, decode and encode", "FFmpeg"},
    {"PIXEL", "Still-image crop, resize and PNG output", "Android Bitmap"},
    {"WAVE", "PCM16 gain, peak normalization and multitrack mix", "Native PCM16 / Android streaming mixer"},
    {"VOX", "Speech recognition and transcription", "whisper.cpp"},
    {"VAD", "Speech activity detection and silence segmentation", "Silero VAD ONNX"},
    {"YAMNET", "Audio event classification", "YAMNet TFLite / AudioSet"},
    {"OBJECTS", "Object detection", "MediaPipe EfficientDet-Lite0 INT8"},
    {"POSE", "Human pose landmarks", "MediaPipe Pose Landmarker Lite"},
    {"BEAT", "Spectral-flux beat and onset analysis", "Android BeatDetectionEngine"},
    {"SCENE", "Bounded scene-change sampling", "Android MediaMetadataRetriever"},
    {"SCRIBE", "Timestamped caption export with VOX handoff", "Native SRT / WebVTT writer"},
    {"SAGE", "Deterministic media-intent planning (local; model adapter optional)", "native planner"},
    {"VISION", "Consent-gated face analysis and smart reframe", "MediaPipe"},
    {"TRACK", "Object-region tracking and stabilization analysis", "Android AiFeatures / StabilizationEngine"},
    {"FLOW", "Frame interpolation and motion smoothing", "RIFE"},
    {"UPSCALE", "Super-resolution and restoration", "Real-ESRGAN"},
    {"CHROMA", "Auto-colour analysis and chroma-key effect descriptors", "Android AiFeatures / Media3 shader"},
    {"DENOISE", "Still-image bilateral and audio noise reduction", "Android bilateral filter / DeepFilterNet"},
    {"FORGE", "Final render, mux and export validation", "FFmpeg"},
    {"GRANITE", "Advisory memory telemetry forecasting (optional worker)", "native bounded trend forecaster"},
    {"GRANITE_EDIT", "Local structured AI video-edit planning", "Granite 3.3 2B GGUF / llama.cpp"}
}};
} // namespace moli::engine::workers
