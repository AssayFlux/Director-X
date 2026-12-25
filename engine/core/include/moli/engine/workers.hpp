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
inline constexpr std::array<Codename, 15> catalog{{
    {"ORBIT", "Timeline and project orchestration", "OpenTimelineIO"},
    {"LENS", "Media probing, decode and encode", "FFmpeg"},
    {"PIXEL", "Still-image crop, resize and PNG output", "Android Bitmap"},
    {"WAVE", "Bounded PCM16 WAV gain processing", "Native PCM16"},
    {"VOX", "Speech recognition and transcription", "whisper.cpp"},
    {"SCRIBE", "Timestamped caption segment export to SRT", "Native SRT writer"},
    {"SAGE", "Deterministic media-intent planning (local; model adapter optional)", "native planner"},
    {"VISION", "Consent-gated face analysis and smart reframe", "MediaPipe"},
    {"TRACK", "Motion analysis and stabilization transforms", "Android StabilizationEngine"},
    {"FLOW", "Frame interpolation and motion smoothing", "RIFE"},
    {"UPSCALE", "Super-resolution and restoration", "Real-ESRGAN"},
    {"CHROMA", "Automatic color analysis and editor effect suggestions", "Android AiFeatures"},
    {"DENOISE", "Audio noise reduction", "NoiseReductionEngine / FFmpeg"},
    {"FORGE", "Final render, mux and export validation", "FFmpeg"},
    {"GRANITE", "Advisory memory telemetry forecasting (optional worker)", "native bounded trend forecaster"}
}};
} // namespace moli::engine::workers
