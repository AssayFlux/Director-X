#pragma once

#include <algorithm>
#include <cmath>
#include <cctype>
#include <initializer_list>
#include <numeric>
#include <stdexcept>
#include <cstdint>
#include <limits>
#include <set>
#include <string>
#include <string_view>
#include <vector>
#include <utility>
#include <nlohmann/json.hpp>
#include "moli/engine/engine.hpp"

namespace moli::engine {

// SAGE is deliberately deterministic and local. It converts explicit worker
// requests or well-known media intents into a validated executable plan. It
// never invents input paths, grants storage access, or silently substitutes a
// worker that is not registered. A future llama.cpp adapter can replace the
// intent resolver without changing this planner contract.
class SagePlanner final : public JobPlanner {
public:
    JobPlan create_plan(const JobRequest& job, const ToolRegistry& tools) override {
        return create_plan(job, tools, {});
    }

    JobPlan create_plan(const JobRequest& job, const ToolRegistry& tools,
                        CancellationToken cancellation) override {
        if (cancellation.stop_requested())
            throw std::runtime_error("SAGE planning cancelled");
        if (!job.inputs.is_object())
            throw std::invalid_argument("SAGE inputs must be a JSON object");
        if (job.goal.size() > 4096 || job.inputs.dump().size() > 1024U * 1024U)
            throw std::invalid_argument("SAGE goal or planner inputs exceed the 1 MiB planning budget");

        std::vector<std::string> requested;
        const std::string goal = normalize(job.goal);
        const auto explicit_workers = job.inputs.find("requested_workers");
        if (explicit_workers != job.inputs.end()) {
            if (!explicit_workers->is_array() || explicit_workers->empty() ||
                explicit_workers->size() > 16)
                throw std::invalid_argument("SAGE requested_workers must contain 1..16 worker codenames");
            for (const auto& value : *explicit_workers) {
                if (!value.is_string()) throw std::invalid_argument("SAGE worker codenames must be strings");
                std::string code = normalize(value.get<std::string>());
                std::transform(code.begin(), code.end(), code.begin(), [](unsigned char c) {
                    return static_cast<char>(std::toupper(c));
                });
                requested.push_back(std::move(code));
            }
        } else {
            // Ordered pipeline rules. Matching is conservative: a requested
            // capability must be named by the task rather than guessed from
            // an arbitrary prompt.
            if (contains_any(goal, {"transcrib", "transcript", "transcription", "speech to text", "voice to text", "auto caption", "speech caption", "captions from audio"})) requested.push_back("VOX");
            if (contains_any(goal, {"subtitle", "captions", "srt"})) requested.push_back("SCRIBE");
            if (contains_any(goal, {"reframe", "portrait", "subject tracking", "face tracking"})) requested.push_back("VISION");
            if (contains_any(goal, {"stabiliz", "camera shake", "motion track", "object track", "object tracking"})) requested.push_back("TRACK");
            if (contains_any(goal, {"slow motion", "interpolat", "frame rate"})) requested.push_back("FLOW");
            if (contains_any(goal, {"upscale", "super resolution", "increase resolution"})) requested.push_back("UPSCALE");
            if (contains_any(goal, {"denois", "noise reduction", "remove noise", "clean audio"})) requested.push_back("DENOISE");
            if (contains_any(goal, {"color correct", "colour correct", "color grade", "colour grade", "color grading", "colour grading", "chroma key", "green screen"})) requested.push_back("CHROMA");
            if (contains_any(goal, {"crop", "resize image", "image transform"})) requested.push_back("PIXEL");
            if (contains_any(goal, {"audio gain", "volume gain", "normalize audio", "audio normalization", "peak normalize", "peak normalization", "mix audio", "mix tracks", "multitrack mix", "combine audio tracks", "audio mixing"})) requested.push_back("WAVE");
            if (contains_any(goal, {"probe media", "inspect media", "media metadata"})) requested.push_back("LENS");
            if (contains_any(goal, {"build timeline", "create timeline", "edit timeline"})) requested.push_back("ORBIT");
            if (contains_any(goal, {"render", "export validation", "validate export"})) requested.push_back("FORGE");
        }
        if (requested.empty())
            throw std::invalid_argument("SAGE could not map the goal to a known media capability; provide requested_workers");

        JobPlan plan;
        std::set<std::string> seen;
        const auto worker_inputs = job.inputs.find("worker_inputs");
        if (worker_inputs != job.inputs.end() &&
            (!worker_inputs->is_object() || worker_inputs->size() > 16))
            throw std::invalid_argument("SAGE worker_inputs must be an object with at most 16 worker entries");
        for (const auto& code : requested) {
            if (cancellation.stop_requested()) throw std::runtime_error("SAGE planning cancelled");
            if (!seen.insert(code).second) continue;
            auto tool = tools.find(code);
            if (!tool) throw std::invalid_argument("SAGE requested worker is not registered: " + code);
            Payload step_inputs = Payload::object();
            if (worker_inputs != job.inputs.end() && worker_inputs->is_object()) {
                const auto specific = worker_inputs->find(code);
                if (specific != worker_inputs->end()) {
                    if (!specific->is_object()) throw std::invalid_argument("SAGE worker_inputs entries must be objects");
                    step_inputs = *specific;
                }
            }
            if (code == "WAVE" && !step_inputs.contains("operation") &&
                contains_any(goal, {"mix audio", "mix tracks", "multitrack mix", "combine audio tracks", "audio mixing"})) {
                step_inputs["operation"] = "MIX";
                if (!step_inputs.contains("target_peak_dbfs"))
                    step_inputs["target_peak_dbfs"] = -1.0;
            } else if (code == "WAVE" && !step_inputs.contains("gain_db") &&
                !step_inputs.contains("operation") &&
                contains_any(goal, {"normalize audio", "peak normalize", "peak normalization", "audio normalization"})) {
                step_inputs["operation"] = "NORMALIZE_PEAK";
                step_inputs["target_peak_dbfs"] = -1.0;
            }
            if (code == "DENOISE" && !step_inputs.contains("media_kind") &&
                contains_any(goal, {"image denoise", "denoise image", "remove image noise"}))
                step_inputs["media_kind"] = "IMAGE";
            if (code == "CHROMA" && !step_inputs.contains("mode") &&
                contains_any(goal, {"chroma key", "green screen"}))
                step_inputs["mode"] = "AUTO_KEY";
            if (code == "TRACK" && !step_inputs.contains("mode") &&
                contains_any(goal, {"object track", "object tracking"}))
                step_inputs["mode"] = "OBJECT";

            // When VOX precedes SCRIBE, pass the transcript as the native
            // engine's previous_output instead of forcing the caller to copy
            // timestamped segments through an intermediate JSON round-trip.
            if (code == "SCRIBE" && !plan.steps.empty() && plan.steps.back().tool == "VOX" &&
                !step_inputs.contains("segments"))
                step_inputs["use_previous_transcript"] = true;
            const std::string step_id = "sage-" + std::to_string(plan.steps.size() + 1) + "-" + code;
            plan.steps.push_back(Step{step_id, code, std::move(step_inputs), 1});
            if (plan.steps.size() > 16) throw std::invalid_argument("SAGE plan exceeds 16 steps");
        }
        if (plan.steps.empty()) throw std::invalid_argument("SAGE produced an empty plan");
        return plan;
    }

private:
    static std::string normalize(std::string value) {
        std::transform(value.begin(), value.end(), value.begin(), [](unsigned char c) {
            return static_cast<char>(std::tolower(c));
        });
        return value;
    }
    static bool contains_any(const std::string& value,
                             std::initializer_list<std::string_view> needles) {
        return std::any_of(needles.begin(), needles.end(), [&](std::string_view needle) {
            return value.find(needle) != std::string::npos;
        });
    }
};

// GRANITE is an optional, advisory memory-pressure forecaster. It performs
// bounded least-squares trend extrapolation over caller-supplied telemetry;
// it does not claim to run IBM TTM-R2 or an ONNX model. Predictions are
// informational only and must never be used as the sole admission decision.
class GraniteTelemetryWorker final : public Tool {
public:
    std::string name() const override { return "moli.memory.forecast"; }
    std::string codename() const override { return "GRANITE"; }
    std::string description() const override {
        return "Forecast near-term available-memory pressure from bounded telemetry samples";
    }
    Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", {"samples"}},
            {"properties", {
                {"samples", {{"type", "array"}, {"minItems", 3}, {"maxItems", 256}}},
                {"horizon_ms", {{"type", "integer"}, {"minimum", 1000}, {"maximum", 3600000}}},
                {"warning_available_ratio", {{"type", "number"}, {"minimum", 0.01}, {"maximum", 0.5}}}
            }},
            {"additionalProperties", false}
        };
    }
    std::uint64_t estimated_memory_bytes(const Payload&) const noexcept override {
        return 4ULL * 1024ULL * 1024ULL;
    }
    ToolResult execute(const ToolContext& context, const Payload& inputs) override {
        if (!inputs.is_object() || !inputs.contains("samples") ||
            !inputs["samples"].is_array() || inputs["samples"].size() < 3 ||
            inputs["samples"].size() > 256)
            return ToolResult::fail("GRANITE requires 3..256 telemetry samples");
        const auto samples = inputs["samples"];
        const std::int64_t horizon = inputs.value("horizon_ms", std::int64_t{60000});
        const double warning_ratio = inputs.value("warning_available_ratio", 0.12);
        if (horizon < 1000 || horizon > 3600000 ||
            !std::isfinite(warning_ratio) || warning_ratio < 0.01 || warning_ratio > 0.5)
            return ToolResult::fail("GRANITE forecast parameters are outside supported bounds");

        std::vector<double> times, available;
        times.reserve(samples.size());
        available.reserve(samples.size());
        std::uint64_t total_bytes = 0;
        std::int64_t previous_time = -1;
        for (const auto& sample : samples) {
            if (context.cancellation.stop_requested())
                return ToolResult::fail("GRANITE forecast cancelled");
            if (!sample.is_object() || !sample.contains("timestamp_ms") ||
                !sample["timestamp_ms"].is_number_integer() ||
                !sample.contains("available_bytes") || !sample["available_bytes"].is_number_integer() ||
                !sample.contains("total_bytes") || !sample["total_bytes"].is_number_integer())
                return ToolResult::fail("Each GRANITE sample requires integer timestamp_ms, available_bytes and total_bytes");
            const auto timestamp = sample["timestamp_ms"].get<std::int64_t>();
            const auto free_signed = sample["available_bytes"].get<std::int64_t>();
            const auto capacity_signed = sample["total_bytes"].get<std::int64_t>();
            if (timestamp < 0 || timestamp <= previous_time || free_signed < 0 ||
                capacity_signed <= 0 || free_signed > capacity_signed)
                return ToolResult::fail("GRANITE samples must be non-negative, chronological and memory values must be valid");
            previous_time = timestamp;
            const auto free_bytes = static_cast<std::uint64_t>(free_signed);
            const auto capacity = static_cast<std::uint64_t>(capacity_signed);
            if (total_bytes != 0 && capacity != total_bytes)
                return ToolResult::fail("GRANITE total memory capacity must remain constant across one forecast window");
            total_bytes = capacity;
            const auto first_timestamp = samples[0]["timestamp_ms"].get<std::int64_t>();
            const auto elapsed_ms = timestamp - first_timestamp;
            if (elapsed_ms > 86'400'000)
                return ToolResult::fail("GRANITE telemetry window must not exceed 24 hours");
            times.push_back(static_cast<double>(elapsed_ms) / 1000.0);
            available.push_back(static_cast<double>(free_bytes));
        }
        const double n = static_cast<double>(times.size());
        const double mean_t = std::accumulate(times.begin(), times.end(), 0.0) / n;
        const double mean_y = std::accumulate(available.begin(), available.end(), 0.0) / n;
        double covariance = 0.0, variance = 0.0;
        for (std::size_t i = 0; i < times.size(); ++i) {
            covariance += (times[i] - mean_t) * (available[i] - mean_y);
            variance += (times[i] - mean_t) * (times[i] - mean_t);
        }
        if (variance <= 0.0)
            return ToolResult::fail("GRANITE telemetry timestamps do not span a measurable interval");
        const double slope = covariance / variance;
        const double intercept = mean_y - slope * mean_t;
        double residual_sum_squares = 0.0;
        double total_sum_squares = 0.0;
        for (std::size_t i = 0; i < times.size(); ++i) {
            const double residual = available[i] - (intercept + slope * times[i]);
            residual_sum_squares += residual * residual;
            const double centered = available[i] - mean_y;
            total_sum_squares += centered * centered;
        }
        const double fit_r_squared = total_sum_squares > 0.0
            ? std::clamp(1.0 - residual_sum_squares / total_sum_squares, 0.0, 1.0)
            : 0.0;
        const double observation_coverage = std::clamp(
            static_cast<double>(times.back() - times.front()) / 60.0, 0.0, 1.0);
        const double future_t = times.back() + static_cast<double>(horizon) / 1000.0;
        const double predicted = std::clamp(intercept + slope * future_t, 0.0, static_cast<double>(total_bytes));
        const double current = available.back();
        const double ratio = predicted / static_cast<double>(total_bytes);
        const double current_ratio = current / static_cast<double>(total_bytes);
        const double confidence = std::clamp(fit_r_squared * observation_coverage * 0.85, 0.0, 0.85);
        std::string risk = ratio <= warning_ratio * 0.5 ? "critical" :
            (ratio <= warning_ratio ? "high" :
            (ratio <= warning_ratio * 1.5 ? "elevated" : "normal"));
        if (context.report_progress) context.report_progress(1.0, "GRANITE advisory forecast completed");
        return ToolResult::ok({
            {"worker", "GRANITE"}, {"forecast_kind", "linear_memory_pressure_advisory"},
            {"model_backend", "native_bounded_least_squares"},
            {"current_available_bytes", static_cast<std::uint64_t>(current)},
            {"predicted_available_bytes", static_cast<std::uint64_t>(predicted)},
            {"total_bytes", total_bytes}, {"current_available_ratio", current_ratio},
            {"predicted_available_ratio", ratio}, {"available_bytes_per_second", slope},
            {"horizon_ms", horizon}, {"risk", risk}, {"confidence", confidence},
            {"fit_r_squared", fit_r_squared}, {"sample_count", samples.size()},
            {"observation_window_ms", static_cast<std::int64_t>(times.back() * 1000.0)},
            {"advisory_only", true}, {"requires_admission_controller", true}
        });
    }
};

} // namespace moli::engine
