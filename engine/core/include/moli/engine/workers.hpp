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
    {"PIXEL", "Image processing and frame transforms", "OpenCV"},
    {"WAVE", "Audio processing and mixing", "FFmpeg"},
    {"VOX", "Speech recognition and transcription", "whisper.cpp"},
    {"SCRIBE", "Subtitle alignment and caption generation", "MOLI caption pipeline"},
    {"SAGE", "Deterministic media-intent planning (local; model adapter optional)", "native planner"},
    {"VISION", "Object and scene understanding", "MediaPipe / ONNX Runtime"},
    {"TRACK", "Motion and object tracking", "OpenCV"},
    {"FLOW", "Frame interpolation and motion smoothing", "RIFE"},
    {"UPSCALE", "Super-resolution and restoration", "Real-ESRGAN"},
    {"CHROMA", "Color correction and grading", "OpenCV / FFmpeg"},
    {"DENOISE", "Audio and image noise reduction", "RNNoise / OpenCV"},
    {"FORGE", "Final render, mux and export validation", "FFmpeg"},
    {"GRANITE", "Advisory memory telemetry forecasting (optional worker)", "native bounded trend forecaster"}
}};
} // namespace moli::engine::workers
