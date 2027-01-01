#include <jni.h>

#include <memory>
#include <atomic>
#include <string>
#include <mutex>
#include <unordered_map>
#include <filesystem>
#include <system_error>
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <vector>
#include <cerrno>
#include <cstdint>
#include <limits>
#include <fcntl.h>
#include <iomanip>
#include <sstream>
#include <sys/stat.h>
#include <unistd.h>

#ifndef DIRECTORX_FFMPEG_AVAILABLE
#define DIRECTORX_FFMPEG_AVAILABLE 0
#endif
#if DIRECTORX_FFMPEG_AVAILABLE
extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libavutil/error.h>
#include <libavutil/avutil.h>
#include <libavutil/mathematics.h>
}
#endif

#include "../core/atomic_media_output.h"
#include "moli/engine/engine.hpp"
#include "moli/engine/sage_granite.hpp"
#include "moli/engine/workers.hpp"
#include <nlohmann/json.hpp>

namespace {
using nlohmann::json;

namespace fs = std::filesystem;

// JNI's Modified UTF-8 is not standard UTF-8. JSON/model text must cross this
// boundary through Java's explicit UTF-8 byte conversion.
std::string from_java_string(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    jclass type = env->FindClass("java/lang/String");
    if (type == nullptr) return {};
    jmethodID get_bytes = env->GetMethodID(type, "getBytes", "(Ljava/lang/String;)[B");
    jstring charset = env->NewStringUTF("UTF-8");
    if (get_bytes == nullptr || charset == nullptr) {
        if (charset != nullptr) env->DeleteLocalRef(charset);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return {};
    }
    auto bytes = static_cast<jbyteArray>(env->CallObjectMethod(value, get_bytes, charset));
    env->DeleteLocalRef(charset);
    if (env->ExceptionCheck() || bytes == nullptr) {
        if (bytes != nullptr) env->DeleteLocalRef(bytes);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return {};
    }
    const jsize size = env->GetArrayLength(bytes);
    std::string result;
    if (size > 0) {
        std::vector<jbyte> data(static_cast<std::size_t>(size));
        env->GetByteArrayRegion(bytes, 0, size, data.data());
        if (!env->ExceptionCheck()) result.assign(reinterpret_cast<const char*>(data.data()), data.size());
    }
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        result.clear();
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(type);
    return result;
}

jstring to_java_string(JNIEnv* env, const std::string& value) {
    if (value.size() > static_cast<std::size_t>(std::numeric_limits<jsize>::max())) return nullptr;
    jclass type = env->FindClass("java/lang/String");
    if (type == nullptr) return nullptr;
    jmethodID constructor = env->GetMethodID(type, "<init>", "([BLjava/lang/String;)V");
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(value.size()));
    jstring charset = env->NewStringUTF("UTF-8");
    if (constructor == nullptr || bytes == nullptr || charset == nullptr) {
        if (bytes != nullptr) env->DeleteLocalRef(bytes);
        if (charset != nullptr) env->DeleteLocalRef(charset);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    if (!value.empty()) {
        env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(value.size()),
            reinterpret_cast<const jbyte*>(value.data()));
    }
    jobject result = nullptr;
    if (!env->ExceptionCheck()) result = env->NewObject(type, constructor, bytes, charset);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        result = nullptr;
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(type);
    return static_cast<jstring>(result);
}
std::atomic<std::uint64_t> g_moli_output_sequence{0};
fs::path unique_output_staging_path(const fs::path& destination) {
    return fs::path(destination.string() + ".partial-" + std::to_string(::getpid()) + "-" +
        std::to_string(g_moli_output_sequence.fetch_add(1, std::memory_order_relaxed)));
}

#if DIRECTORX_FFMPEG_AVAILABLE
struct LensInterrupt {
    moli::engine::CancellationToken cancellation;
};
int interrupt_lens(void* opaque) {
    const auto* state = static_cast<const LensInterrupt*>(opaque);
    return state != nullptr && state->cancellation.stop_requested() ? 1 : 0;
}
std::string ffmpeg_error(int code) {
    char message[AV_ERROR_MAX_STRING_SIZE]{};
    av_strerror(code, message, sizeof(message));
    return message;
}

class AndroidLensWorker final : public moli::engine::Tool {
public:
    std::string name() const override { return "ffmpeg.media.probe"; }
    std::string codename() const override { return "LENS"; }
    std::string description() const override {
        return "Probe a staged app-private media file with the in-process FFmpeg C API";
    }
    moli::engine::Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", {"input_path", "allowed_root"}},
            {"properties", {
                {"input_path", {{"type", "string"}, {"format", "absolute-path"}}},
                {"allowed_root", {{"type", "string"}, {"format", "absolute-directory"}}}
            }}
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        return 32ULL * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (!inputs.is_object() || !inputs.contains("input_path") ||
            !inputs["input_path"].is_string() || !inputs.contains("allowed_root") ||
            !inputs["allowed_root"].is_string()) {
            return moli::engine::ToolResult::fail("LENS requires input_path and allowed_root");
        }
        if (context.cancellation.stop_requested()) {
            return moli::engine::ToolResult::fail("LENS cancelled before probing");
        }

        std::error_code error;
        const fs::path root = fs::canonical(inputs["allowed_root"].get<std::string>(), error);
        if (error || !fs::is_directory(root, error) || error) {
            return moli::engine::ToolResult::fail("LENS allowed_root is not an accessible directory");
        }
        const fs::path input = fs::canonical(inputs["input_path"].get<std::string>(), error);
        if (error || !fs::is_regular_file(input, error) || error) {
            return moli::engine::ToolResult::fail("LENS input_path is not an accessible regular file");
        }
        const fs::path relative = input.lexically_relative(root);
        if (relative.empty() || relative.is_absolute() ||
            (!relative.empty() && *relative.begin() == "..")) {
            return moli::engine::ToolResult::fail("LENS input must remain inside allowed_root");
        }

        LensInterrupt interrupt{context.cancellation};
        AVFormatContext* format = avformat_alloc_context();
        if (format == nullptr) {
            return moli::engine::ToolResult::fail("LENS could not allocate an FFmpeg format context");
        }
        if (context.report_progress) context.report_progress(0.05, "Opening media container");
        format->interrupt_callback.callback = interrupt_lens;
        format->interrupt_callback.opaque = &interrupt;
        int status = avformat_open_input(&format, input.c_str(), nullptr, nullptr);
        if (status >= 0) status = avformat_find_stream_info(format, nullptr);
        if (status < 0) {
            const std::string message = context.cancellation.stop_requested()
                ? "LENS cancelled while probing"
                : "FFmpeg probe failed: " + ffmpeg_error(status);
            if (format != nullptr) avformat_close_input(&format);
            return moli::engine::ToolResult::fail(message);
        }
        if (context.cancellation.stop_requested()) {
            avformat_close_input(&format);
            return moli::engine::ToolResult::fail("LENS cancelled after probing");
        }
        if (context.report_progress) context.report_progress(0.8, "Media streams and duration discovered");

        int video_index = av_find_best_stream(format, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
        int audio_index = av_find_best_stream(format, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
        int width = 0;
        int height = 0;
        std::string video_codec;
        if (video_index >= 0) {
            const AVCodecParameters* parameters = format->streams[video_index]->codecpar;
            width = parameters->width;
            height = parameters->height;
            video_codec = avcodec_get_name(parameters->codec_id);
        }
        std::string audio_codec;
        if (audio_index >= 0) {
            audio_codec = avcodec_get_name(format->streams[audio_index]->codecpar->codec_id);
        }
        const std::int64_t duration_ms = format->duration == AV_NOPTS_VALUE
            ? -1
            : av_rescale_q(format->duration, AV_TIME_BASE_Q, AVRational{1, 1000});
        const unsigned int stream_count = format->nb_streams;
        avformat_close_input(&format);
        return moli::engine::ToolResult::ok({
            {"worker", "LENS"},
            {"input_path", input.string()},
            {"duration_ms", duration_ms},
            {"width", width},
            {"height", height},
            {"has_video", video_index >= 0},
            {"has_audio", audio_index >= 0},
            {"video_codec", video_codec},
            {"audio_codec", audio_codec},
            {"stream_count", stream_count}
        });
    }
};

json orbit_rational_time(double seconds, double rate) {
    return {{"OTIO_SCHEMA", "RationalTime.1"}, {"value", seconds * rate}, {"rate", rate}};
}
json orbit_time_range(double start, double duration, double rate) {
    return {
        {"OTIO_SCHEMA", "TimeRange.1"},
        {"start_time", orbit_rational_time(start, rate)},
        {"duration", orbit_rational_time(duration, rate)}
    };
}

class AndroidOrbitWorker final : public moli::engine::Tool {
public:
    std::string name() const override { return "timeline.project.build"; }
    std::string codename() const override { return "ORBIT"; }
    std::string description() const override {
        return "Validate staged media ranges and build an OpenTimelineIO-compatible timeline";
    }
    moli::engine::Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", {"allowed_root", "name", "frame_rate", "clips"}},
            {"properties", {
                {"allowed_root", {{"type", "string"}}},
                {"name", {{"type", "string"}, {"minLength", 1}}},
                {"frame_rate", {{"type", "number"}, {"minimum", 1.0}, {"maximum", 240.0}}},
                {"clips", {{"type", "array"}, {"minItems", 1}, {"maxItems", 128}}},
                {"audio_tracks", {{"type", "array"}, {"maxItems", 32}}}
            }},
            {"additionalProperties", false}
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        return 96ULL * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (!inputs.is_object() || !inputs.contains("allowed_root") ||
            !inputs["allowed_root"].is_string() || !inputs.contains("name") ||
            !inputs["name"].is_string() || inputs["name"].get<std::string>().empty() ||
            !inputs.contains("frame_rate") || !inputs["frame_rate"].is_number() ||
            !inputs.contains("clips") || !inputs["clips"].is_array() ||
            inputs["clips"].empty() || inputs["clips"].size() > 128)
            return moli::engine::ToolResult::fail(
                "ORBIT requires allowed_root, name, frame_rate and 1..128 video clips");

        const double rate = inputs["frame_rate"].get<double>();
        if (!std::isfinite(rate) || rate < 1.0 || rate > 240.0)
            return moli::engine::ToolResult::fail("ORBIT frame_rate must be finite and within 1..240 fps");

        std::error_code ec;
        const fs::path root = fs::canonical(inputs["allowed_root"].get<std::string>(), ec);
        if (ec || !fs::is_directory(root, ec) || ec)
            return moli::engine::ToolResult::fail("ORBIT allowed_root must be an accessible directory");

        auto resolve_source = [&](const json& clip, fs::path& source,
                                  std::string& reference, std::string& error) -> bool {
            if (!clip.is_object() || !clip.contains("input_path") ||
                !clip["input_path"].is_string() || !clip.contains("reference_url") ||
                !clip["reference_url"].is_string() || clip["reference_url"].get<std::string>().empty()) {
                error = "Each ORBIT clip requires input_path and reference_url strings";
                return false;
            }
            source = fs::canonical(clip["input_path"].get<std::string>(), ec);
            if (ec || !fs::is_regular_file(source, ec) || ec) {
                error = "An ORBIT source is unavailable or is not a regular file";
                return false;
            }
            const fs::path relative = source.lexically_relative(root);
            if (relative.empty() || relative.is_absolute() ||
                (!relative.empty() && *relative.begin() == "..")) {
                error = "ORBIT sources must remain inside allowed_root";
                return false;
            }
            reference = clip["reference_url"].get<std::string>();
            return true;
        };

        auto probe_source = [&](const fs::path& source, bool& has_video, bool& has_audio,
                                double& duration_seconds, std::string& error) -> bool {
            if (context.cancellation.stop_requested()) {
                error = "ORBIT cancelled before media probing";
                return false;
            }
            AVFormatContext* format = avformat_alloc_context();
            if (format == nullptr) {
                error = "ORBIT could not allocate an FFmpeg format context";
                return false;
            }
            LensInterrupt interrupt{context.cancellation};
            format->interrupt_callback.callback = interrupt_lens;
            format->interrupt_callback.opaque = &interrupt;
            int status = avformat_open_input(&format, source.c_str(), nullptr, nullptr);
            if (status >= 0) status = avformat_find_stream_info(format, nullptr);
            if (status < 0) {
                error = context.cancellation.stop_requested()
                    ? "ORBIT cancelled while probing media"
                    : "ORBIT media probe failed: " + ffmpeg_error(status);
                if (format != nullptr) avformat_close_input(&format);
                return false;
            }
            has_video = av_find_best_stream(format, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0) >= 0;
            has_audio = av_find_best_stream(format, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0) >= 0;
            std::int64_t duration_us = format->duration;
            if (duration_us == AV_NOPTS_VALUE) {
                duration_us = 0;
                for (unsigned int i = 0; i < format->nb_streams; ++i) {
                    const AVStream* stream = format->streams[i];
                    if (stream->duration == AV_NOPTS_VALUE) continue;
                    const std::int64_t stream_duration = av_rescale_q(
                        stream->duration, stream->time_base, AV_TIME_BASE_Q);
                    duration_us = std::max(duration_us, stream_duration);
                }
            }
            duration_seconds = duration_us > 0
                ? static_cast<double>(duration_us) / static_cast<double>(AV_TIME_BASE)
                : 0.0;
            avformat_close_input(&format);
            if (context.cancellation.stop_requested()) {
                error = "ORBIT cancelled after media probing";
                return false;
            }
            if (duration_seconds <= 0.0 || !std::isfinite(duration_seconds)) {
                error = "ORBIT could not determine a finite source duration";
                return false;
            }
            return true;
        };

        if (context.report_progress) context.report_progress(0.02, "Preparing timeline media validation");
        json video_children = json::array();
        json normalized_video = json::array();
        double video_cursor = 0.0;
        std::size_t video_index = 0;
        const double frame_tolerance = 1.0 / rate;
        for (const auto& clip : inputs["clips"]) {
            if (context.cancellation.stop_requested())
                return moli::engine::ToolResult::fail("ORBIT timeline construction cancelled");
            fs::path source;
            std::string reference, error;
            if (!resolve_source(clip, source, reference, error))
                return moli::engine::ToolResult::fail(error);
            if (!clip.contains("start_seconds") || !clip["start_seconds"].is_number() ||
                !clip.contains("duration_seconds") || !clip["duration_seconds"].is_number() ||
                (clip.contains("timeline_start_seconds") && !clip["timeline_start_seconds"].is_number()))
                return moli::engine::ToolResult::fail(
                    "Each ORBIT video clip requires numeric start_seconds and duration_seconds");
            const double source_start = clip["start_seconds"].get<double>();
            const double duration = clip["duration_seconds"].get<double>();
            const double timeline_start = clip.value("timeline_start_seconds", video_cursor);
            if (!std::isfinite(source_start) || !std::isfinite(duration) || !std::isfinite(timeline_start) ||
                source_start < 0.0 || duration <= 0.0 || duration > 86400.0 ||
                timeline_start < 0.0 || timeline_start + duration > 86400.0 ||
                timeline_start + frame_tolerance < video_cursor)
                return moli::engine::ToolResult::fail("ORBIT video source range is outside supported bounds");

            bool has_video = false, has_audio = false;
            double source_duration = 0.0;
            if (!probe_source(source, has_video, has_audio, source_duration, error))
                return moli::engine::ToolResult::fail(error);
            if (!has_video)
                return moli::engine::ToolResult::fail("ORBIT video lane contains a source without a video stream");
            if (source_start + duration > source_duration + frame_tolerance)
                return moli::engine::ToolResult::fail("ORBIT video clip exceeds its probed source duration");
            if (timeline_start > video_cursor + frame_tolerance) {
                video_children.push_back({
                    {"OTIO_SCHEMA", "Gap.1"}, {"name", "Video gap"},
                    {"source_range", orbit_time_range(0.0, timeline_start - video_cursor, rate)},
                    {"effects", json::array()}, {"markers", json::array()},
                    {"enabled", true}, {"metadata", json::object()}
                });
            }
            json media_reference{
                {"OTIO_SCHEMA", "ExternalReference.1"},
                {"target_url", reference},
                {"available_range", orbit_time_range(0.0, source_duration, rate)},
                {"metadata", json::object()}
            };
            video_children.push_back({
                {"OTIO_SCHEMA", "Clip.2"},
                {"name", source.stem().string()},
                {"media_reference", std::move(media_reference)},
                {"source_range", orbit_time_range(source_start, duration, rate)},
                {"effects", json::array()}, {"markers", json::array()},
                {"enabled", true}, {"metadata", json::object()}
            });
            normalized_video.push_back({
                {"index", video_index++}, {"reference_url", reference},
                {"start_seconds", source_start}, {"duration_seconds", duration},
                {"timeline_start_seconds", timeline_start}
            });
            video_cursor = timeline_start + duration;
            if (context.report_progress) {
                const double fraction = static_cast<double>(video_index) /
                    static_cast<double>(inputs["clips"].size());
                context.report_progress(0.1 + 0.6 * fraction,
                    "Validated video clip " + std::to_string(video_index) + " of " +
                    std::to_string(inputs["clips"].size()));
            }
        }

        json track_children = json::array({
            {
                {"OTIO_SCHEMA", "Track.1"}, {"name", "Video 1"}, {"kind", "Video"},
                {"children", std::move(video_children)}, {"effects", json::array()},
                {"markers", json::array()}, {"metadata", json::object()}
            }
        });
        json normalized_audio = json::array();
        double timeline_duration = video_cursor;
        if (inputs.contains("audio_tracks")) {
            if (!inputs["audio_tracks"].is_array() || inputs["audio_tracks"].size() > 32)
                return moli::engine::ToolResult::fail("ORBIT audio_tracks must contain at most 32 entries");
            json audio_children = json::array();
            double audio_cursor = 0.0;
            std::size_t audio_index = 0;
            for (const auto& audio : inputs["audio_tracks"]) {
                if (context.cancellation.stop_requested())
                    return moli::engine::ToolResult::fail("ORBIT audio timeline construction cancelled");
                fs::path source;
                std::string reference, error;
                if (!resolve_source(audio, source, reference, error))
                    return moli::engine::ToolResult::fail(error);
                if (!audio.contains("start_seconds") || !audio["start_seconds"].is_number() ||
                    !audio.contains("duration_seconds") || !audio["duration_seconds"].is_number() ||
                    !audio.contains("timeline_start_seconds") || !audio["timeline_start_seconds"].is_number())
                    return moli::engine::ToolResult::fail(
                        "Each ORBIT audio clip requires source start, duration and timeline start");
                const double source_start = audio["start_seconds"].get<double>();
                const double duration = audio["duration_seconds"].get<double>();
                const double timeline_start = audio["timeline_start_seconds"].get<double>();
                if (!std::isfinite(source_start) || !std::isfinite(duration) ||
                    !std::isfinite(timeline_start) || source_start < 0.0 ||
                    duration <= 0.0 || duration > 86400.0 || timeline_start < 0.0 ||
                    timeline_start + duration > 86400.0 ||
                    timeline_start + frame_tolerance < audio_cursor)
                    return moli::engine::ToolResult::fail("ORBIT audio source range or lane placement is invalid");

                bool has_video = false, has_audio = false;
                double source_duration = 0.0;
                if (!probe_source(source, has_video, has_audio, source_duration, error))
                    return moli::engine::ToolResult::fail(error);
                if (!has_audio || source_start + duration > source_duration + frame_tolerance)
                    return moli::engine::ToolResult::fail(
                        "ORBIT audio source has no audio stream or exceeds its probed duration");

                if (timeline_start > audio_cursor + frame_tolerance) {
                    audio_children.push_back({
                        {"OTIO_SCHEMA", "Gap.1"}, {"name", "Audio gap"},
                        {"source_range", orbit_time_range(0.0, timeline_start - audio_cursor, rate)},
                        {"effects", json::array()}, {"markers", json::array()},
                        {"enabled", true}, {"metadata", json::object()}
                    });
                }
                audio_children.push_back({
                    {"OTIO_SCHEMA", "Clip.2"}, {"name", source.stem().string()},
                    {"media_reference", {
                        {"OTIO_SCHEMA", "ExternalReference.1"},
                        {"target_url", reference},
                        {"available_range", orbit_time_range(0.0, source_duration, rate)},
                        {"metadata", json::object()}
                    }},
                    {"source_range", orbit_time_range(source_start, duration, rate)},
                    {"effects", json::array()}, {"markers", json::array()},
                    {"enabled", true}, {"metadata", json::object()}
                });
                normalized_audio.push_back({
                    {"index", audio_index++}, {"reference_url", reference},
                    {"start_seconds", source_start}, {"duration_seconds", duration},
                    {"timeline_start_seconds", timeline_start}
                });
                audio_cursor = timeline_start + duration;
                timeline_duration = std::max(timeline_duration, audio_cursor);
                if (context.report_progress) {
                    const double fraction = static_cast<double>(audio_index) /
                        static_cast<double>(inputs["audio_tracks"].size());
                    context.report_progress(0.7 + 0.25 * fraction,
                        "Validated audio clip " + std::to_string(audio_index) + " of " +
                        std::to_string(inputs["audio_tracks"].size()));
                }
            }
            if (!normalized_audio.empty()) {
                track_children.push_back({
                    {"OTIO_SCHEMA", "Track.1"}, {"name", "Audio 1"}, {"kind", "Audio"},
                    {"children", std::move(audio_children)}, {"effects", json::array()},
                    {"markers", json::array()}, {"metadata", json::object()}
                });
            }
        }

        json timeline{
            {"OTIO_SCHEMA", "Timeline.1"},
            {"name", inputs["name"]},
            {"global_start_time", nullptr},
            {"tracks", {
                {"OTIO_SCHEMA", "Stack.1"}, {"name", "Tracks"},
                {"children", std::move(track_children)},
                {"effects", json::array()}, {"markers", json::array()},
                {"metadata", json::object()}
            }},
            {"metadata", {{"moli", {
                {"format", "otio-json"}, {"version", 1}, {"frame_rate", rate}
            }}}}
        };
        return moli::engine::ToolResult::ok({
            {"worker", "ORBIT"}, {"timeline_name", inputs["name"]},
            {"frame_rate", rate}, {"duration_seconds", timeline_duration},
            {"clip_count", normalized_video.size()}, {"clips", std::move(normalized_video)},
            {"audio_clip_count", normalized_audio.size()}, {"audio_clips", std::move(normalized_audio)},
            {"otio_document", std::move(timeline)}, {"validated", true}
        });
    }
};

class AndroidForgeWorker final : public moli::engine::Tool {
public:
    std::string name() const override { return "export.artifact.validate"; }
    std::string codename() const override { return "FORGE"; }
    std::string description() const override {
        return "Validate a completed export artifact and its required streams before publication";
    }
    moli::engine::Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", {"input_path", "allowed_root"}},
            {"properties", {
                {"input_path", {{"type", "string"}, {"format", "absolute-path"}}},
                {"allowed_root", {{"type", "string"}, {"format", "absolute-directory"}}},
                {"require_video", {{"type", "boolean"}}},
                {"require_audio", {{"type", "boolean"}}},
                {"minimum_duration_ms", {{"type", "integer"}, {"minimum", 0}, {"maximum", 86400000}}}
            }},
            {"additionalProperties", false}
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        return 48ULL * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (!inputs.is_object() || !inputs.contains("input_path") ||
            !inputs["input_path"].is_string() || !inputs.contains("allowed_root") ||
            !inputs["allowed_root"].is_string())
            return moli::engine::ToolResult::fail("FORGE requires input_path and allowed_root");
        const bool require_video = inputs.value("require_video", true);
        const bool require_audio = inputs.value("require_audio", false);
        const std::int64_t minimum_duration_ms = inputs.value("minimum_duration_ms", std::int64_t{1});
        if (minimum_duration_ms < 0 || minimum_duration_ms > 86400000)
            return moli::engine::ToolResult::fail("FORGE minimum_duration_ms is outside supported bounds");
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("FORGE cancelled before validation");

        std::error_code ec;
        const fs::path root = fs::canonical(inputs["allowed_root"].get<std::string>(), ec);
        if (ec || !fs::is_directory(root, ec) || ec)
            return moli::engine::ToolResult::fail("FORGE allowed_root is not an accessible directory");
        const fs::path input = fs::canonical(inputs["input_path"].get<std::string>(), ec);
        if (ec || !fs::is_regular_file(input, ec) || ec)
            return moli::engine::ToolResult::fail("FORGE input_path is not an accessible regular file");
        const fs::path relative = input.lexically_relative(root);
        if (relative.empty() || relative.is_absolute() ||
            (!relative.empty() && *relative.begin() == ".."))
            return moli::engine::ToolResult::fail("FORGE export artifact must remain inside allowed_root");
        const auto file_size = fs::file_size(input, ec);
        if (ec || file_size == 0)
            return moli::engine::ToolResult::fail("FORGE export artifact is empty or unreadable");

        if (context.report_progress) context.report_progress(0.05, "Opening completed export");
        LensInterrupt interrupt{context.cancellation};
        AVFormatContext* format = avformat_alloc_context();
        if (format == nullptr)
            return moli::engine::ToolResult::fail("FORGE could not allocate an FFmpeg format context");
        format->interrupt_callback.callback = interrupt_lens;
        format->interrupt_callback.opaque = &interrupt;
        int status = avformat_open_input(&format, input.c_str(), nullptr, nullptr);
        if (status >= 0) status = avformat_find_stream_info(format, nullptr);
        if (status < 0) {
            const std::string error = context.cancellation.stop_requested()
                ? "FORGE validation cancelled"
                : "FORGE could not parse the export artifact: " + ffmpeg_error(status);
            if (format != nullptr) avformat_close_input(&format);
            return moli::engine::ToolResult::fail(error);
        }
        const int video_index = av_find_best_stream(format, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
        const int audio_index = av_find_best_stream(format, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
        std::int64_t duration_us = format->duration;
        if (duration_us == AV_NOPTS_VALUE) {
            duration_us = 0;
            for (unsigned int i = 0; i < format->nb_streams; ++i) {
                const AVStream* stream = format->streams[i];
                if (stream->duration == AV_NOPTS_VALUE) continue;
                duration_us = std::max(duration_us, av_rescale_q(
                    stream->duration, stream->time_base, AV_TIME_BASE_Q));
            }
        }
        const std::int64_t duration_ms = duration_us > 0
            ? av_rescale_q(duration_us, AV_TIME_BASE_Q, AVRational{1, 1000}) : -1;
        const std::string container = format->iformat != nullptr ? format->iformat->name : "";
        const std::string video_codec = video_index >= 0
            ? avcodec_get_name(format->streams[video_index]->codecpar->codec_id) : "";
        const std::string audio_codec = audio_index >= 0
            ? avcodec_get_name(format->streams[audio_index]->codecpar->codec_id) : "";
        const unsigned int stream_count = format->nb_streams;
        avformat_close_input(&format);
        if (context.report_progress) context.report_progress(0.85, "Container and stream metadata inspected");

        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("FORGE validation cancelled after probing");
        if (require_video && video_index < 0)
            return moli::engine::ToolResult::fail("FORGE export is missing its required video stream");
        if (require_audio && audio_index < 0)
            return moli::engine::ToolResult::fail("FORGE export is missing its required audio stream");
        if (duration_ms < minimum_duration_ms)
            return moli::engine::ToolResult::fail("FORGE export duration is shorter than the required minimum");
        if (stream_count == 0 || container.empty())
            return moli::engine::ToolResult::fail("FORGE export has no recognized container streams");
        if (context.report_progress) context.report_progress(0.95, "Export contract validated");

        return moli::engine::ToolResult::ok({
            {"worker", "FORGE"}, {"validated", true},
            {"input_path", input.string()}, {"file_size_bytes", file_size},
            {"container", container}, {"duration_ms", duration_ms},
            {"video_codec", video_codec}, {"audio_codec", audio_codec},
            {"has_video", video_index >= 0}, {"has_audio", audio_index >= 0},
            {"stream_count", stream_count}
        });
    }
};
#endif

// SCRIBE is a portable in-process Android worker: it converts validated timestamped segments
// timestamped segments into an SRT artifact without a shell or external binary.
class AndroidScribeWorker final : public moli::engine::Tool {
public:
    std::string name() const override { return "moli.subtitle.write_srt"; }
    std::string codename() const override { return "SCRIBE"; }
    std::string description() const override { return "Write validated timestamped captions as SRT or WebVTT"; }
    moli::engine::Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", {"allowed_root", "output_path"}},
            {"properties", {
                {"allowed_root", {{"type", "string"}}},
                {"output_path", {{"type", "string"}}},
                {"format", {{"type", "string"}, {"enum", {"SRT", "VTT"}}}},
                {"segments", {{"type", "array"}, {"minItems", 1}, {"maxItems", 10000}}},
                {"use_previous_transcript", {{"type", "boolean"}}}
            }},
            {"additionalProperties", false}
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        // The 4 MiB output cap coexists with the parsed input JSON, copied
        // segment array, ostringstream and final encoded string during staging.
        return 32ULL * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("SCRIBE cancelled before writing");
        if (!inputs.is_object() || !inputs.contains("allowed_root") ||
            !inputs["allowed_root"].is_string() || !inputs.contains("output_path") ||
            !inputs["output_path"].is_string())
            return moli::engine::ToolResult::fail("SCRIBE requires allowed_root and output_path");
        json segments = json::array();
        if (inputs.contains("segments")) {
            if (!inputs["segments"].is_array() || inputs["segments"].empty() ||
                inputs["segments"].size() > 10000)
                return moli::engine::ToolResult::fail("SCRIBE segments must contain 1..10000 entries");
            segments = inputs["segments"];
        } else if (inputs.value("use_previous_transcript", false) &&
                   context.previous_output != nullptr && context.previous_output->is_object() &&
                   context.previous_output->contains("segments") &&
                   (*context.previous_output)["segments"].is_array()) {
            segments = (*context.previous_output)["segments"];
        } else {
            return moli::engine::ToolResult::fail(
                "SCRIBE requires segments or a preceding VOX transcript with use_previous_transcript=true");
        }
        if (segments.empty() || segments.size() > 10000)
            return moli::engine::ToolResult::fail("SCRIBE requires 1..10000 transcript segments");

        std::error_code ec;
        const fs::path root = fs::canonical(inputs["allowed_root"].get<std::string>(), ec);
        if (ec || !fs::is_directory(root, ec) || ec)
            return moli::engine::ToolResult::fail("SCRIBE allowed_root must be an existing directory");
        const std::string format = inputs.value("format", std::string("SRT"));
        if (format != "SRT" && format != "VTT")
            return moli::engine::ToolResult::fail("SCRIBE format must be SRT or VTT");
        const fs::path requested(inputs["output_path"].get<std::string>());
        const std::string expected_extension = format == "VTT" ? ".vtt" : ".srt";
        if (!requested.is_absolute() || requested.extension() != expected_extension || requested.filename().empty())
            return moli::engine::ToolResult::fail("SCRIBE output_path extension must match the selected SRT/VTT format");
        const fs::path parent = fs::canonical(requested.parent_path(), ec);
        if (ec || parent != root)
            return moli::engine::ToolResult::fail("SCRIBE output must be a direct child of allowed_root");

        auto timestamp = [&format](double seconds) {
            const auto millis = static_cast<std::int64_t>(std::llround(seconds * 1000.0));
            const auto hours = millis / 3600000;
            const auto minutes = (millis / 60000) % 60;
            const auto secs = (millis / 1000) % 60;
            const auto fraction = millis % 1000;
            std::ostringstream out;
            out << std::setfill('0') << std::setw(2) << hours << ':'
                << std::setw(2) << minutes << ':' << std::setw(2) << secs
                << (format == "VTT" ? '.' : ',') << std::setw(3) << fraction;
            return out.str();
        };

        if (context.report_progress) context.report_progress(0.05, "Validating subtitle segments");
        std::ostringstream document;
        if (format == "VTT") document << "WEBVTT\n\n";
        double previous_start = -1.0;
        for (std::size_t i = 0; i < segments.size(); ++i) {
            if (context.cancellation.stop_requested())
                return moli::engine::ToolResult::fail("SCRIBE cancelled while formatting captions");
            const auto& segment = segments[i];
            if (!segment.is_object() || !segment.contains("text") || !segment["text"].is_string())
                return moli::engine::ToolResult::fail("Each SCRIBE segment requires text and timestamps");
            const bool seconds = segment.contains("start_seconds") && segment["start_seconds"].is_number() &&
                segment.contains("end_seconds") && segment["end_seconds"].is_number();
            const bool milliseconds = segment.contains("start_ms") && segment["start_ms"].is_number_integer() &&
                segment.contains("end_ms") && segment["end_ms"].is_number_integer();
            if (!seconds && !milliseconds)
                return moli::engine::ToolResult::fail("SCRIBE timestamps must be start/end seconds or milliseconds");
            const double start = seconds ? segment["start_seconds"].get<double>()
                : segment["start_ms"].get<double>() / 1000.0;
            const double end = seconds ? segment["end_seconds"].get<double>()
                : segment["end_ms"].get<double>() / 1000.0;
            const std::string text = segment["text"].get<std::string>();
            // Keep millisecond conversion inside int64_t and avoid undefined
            // behaviour in llround for hostile or accidentally corrupted timestamps.
            constexpr double kMaximumSubtitleSeconds = 315576000.0; // ten years
            if (!std::isfinite(start) || !std::isfinite(end) || start < 0.0 ||
                end <= start || end > kMaximumSubtitleSeconds ||
                start < previous_start || text.empty() || text.size() > 16384)
                return moli::engine::ToolResult::fail("SCRIBE segment timing or text is outside supported bounds");
            previous_start = start;
            if (format == "SRT") document << (i + 1) << '\n';
            document << timestamp(start) << " --> " << timestamp(end) << '\n';
            for (const char ch : text) {
                if (ch != '\r') document << ch;
            }
            document << "\n\n";
            if (document.tellp() > static_cast<std::streamoff>(4U * 1024U * 1024U))
                return moli::engine::ToolResult::fail("SCRIBE output exceeds 4 MiB");
            if (context.report_progress &&
                ((i + 1) % 50 == 0 || i + 1 == segments.size())) {
                const double fraction = static_cast<double>(i + 1) /
                    static_cast<double>(segments.size());
                context.report_progress(0.05 + 0.65 * fraction,
                    "Formatted subtitle segment " + std::to_string(i + 1) + " of " +
                    std::to_string(segments.size()));
            }
        }

        const std::string contents = document.str();
        const fs::path output = parent / requested.filename();
        directorx::media::AtomicMediaOutput publication(
            unique_output_staging_path(output).string(), output.string(), false);
        if (!publication.valid())
            return moli::engine::ToolResult::fail("SCRIBE could not prepare an atomic output publication");
        const int fd = ::open(publication.path().c_str(), O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC,
                              S_IRUSR | S_IWUSR);
        if (fd < 0)
            return moli::engine::ToolResult::fail(errno == EEXIST
                ? "SCRIBE staging path already exists"
                : "SCRIBE could not create its staging file");
        if (context.report_progress) context.report_progress(0.78, "Writing staged subtitle artifact");
        std::size_t written = 0;
        bool ok = true;
        while (written < contents.size()) {
            if (context.cancellation.stop_requested()) { ok = false; break; }
            const ssize_t count = ::write(fd, contents.data() + written, contents.size() - written);
            if (count < 0 && errno == EINTR) continue;
            if (count <= 0) { ok = false; break; }
            written += static_cast<std::size_t>(count);
        }
        if (::close(fd) != 0) ok = false;
        if (!ok)
            return moli::engine::ToolResult::fail(context.cancellation.stop_requested()
                ? "SCRIBE cancelled while writing staged output" : "SCRIBE failed to write the complete staged output");
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("SCRIBE cancelled before output publication");
        if (publication.publish() != 0)
            return moli::engine::ToolResult::fail("SCRIBE could not atomically publish the completed subtitle output");
        if (context.report_progress) context.report_progress(0.95, "Subtitle artifact published");
        return moli::engine::ToolResult::ok({
            {"worker", "SCRIBE"}, {"output_path", output.string()}, {"format", format},
            {"segment_count", segments.size()}, {"size_bytes", contents.size()}
        });
    }
};


moli::engine::ToolResult dispatch_android_host_worker(
    const moli::engine::ToolContext& context,
    const moli::engine::Payload& inputs,
    const std::string& code);

// WAVE is an in-process PCM16 WAV gain/normalization processor and dispatches
// the MIX operation into the Android streaming PCM16 mixer after FFmpeg decode. It
// intentionally keeps a narrow deterministic PCM16 contract; compressed audio
// remains the responsibility of the typed FFmpeg media layer. Input/output are
// confined to app-private roots and publication never replaces an existing file.
class AndroidWaveWorker final : public moli::engine::Tool {
public:
    std::string name() const override { return "audio.pcm16.apply_gain"; }
    std::string codename() const override { return "WAVE"; }
    std::string description() const override {
        return "Apply bounded PCM16 gain/peak normalization or dispatch multitrack MIX to the Android streaming mixer";
    }
    moli::engine::Payload input_schema() const override {
        return {
            {"type", "object"},
            {"required", json::array()},
            {"properties", {
                {"allowed_root", {{"type", "string"}}},
                {"input_path", {{"type", "string"}}},
                {"output_path", {{"type", "string"}}},
                {"operation", {{"type", "string"}, {"enum", {"GAIN", "NORMALIZE_PEAK", "MIX"}}}},
                {"gain_db", {{"type", "number"}, {"minimum", -24.0}, {"maximum", 12.0}}},
                {"target_peak_dbfs", {{"type", "number"}, {"minimum", -12.0}, {"maximum", 0.0}}},
                {"tracks", {{"type", "array"}, {"minItems", 1}, {"maxItems", 16}}}
            }},
            {"additionalProperties", false}
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        return 256ULL * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("WAVE cancelled before processing");
        if (!inputs.is_object())
            return moli::engine::ToolResult::fail("WAVE inputs must be an object");
        const std::string operation = inputs.value("operation", std::string("GAIN"));
        if (operation == "MIX")
            return dispatch_android_host_worker(context, inputs, "WAVE");
        if (operation != "GAIN" && operation != "NORMALIZE_PEAK")
            return moli::engine::ToolResult::fail("WAVE operation must be GAIN, NORMALIZE_PEAK or MIX");
        if (!inputs.contains("allowed_root") || !inputs["allowed_root"].is_string() ||
            !inputs.contains("input_path") || !inputs["input_path"].is_string() ||
            !inputs.contains("output_path") || !inputs["output_path"].is_string())
            return moli::engine::ToolResult::fail("WAVE GAIN/NORMALIZE_PEAK requires allowed_root, input_path and output_path");
        const double gain_db = inputs.value("gain_db", 0.0);
        const double target_peak_dbfs = inputs.value("target_peak_dbfs", -1.0);
        if (operation == "GAIN" &&
            (!inputs.contains("gain_db") || !std::isfinite(gain_db) || gain_db < -24.0 || gain_db > 12.0))
            return moli::engine::ToolResult::fail("WAVE gain_db must be finite and within -24..12 dB");
        if (operation == "NORMALIZE_PEAK" &&
            (!std::isfinite(target_peak_dbfs) || target_peak_dbfs < -12.0 || target_peak_dbfs > 0.0))
            return moli::engine::ToolResult::fail("WAVE target_peak_dbfs must be finite and within -12..0 dBFS");

        std::error_code ec;
        const fs::path root = fs::canonical(inputs["allowed_root"].get<std::string>(), ec);
        if (ec || !fs::is_directory(root, ec) || ec)
            return moli::engine::ToolResult::fail("WAVE allowed_root must be an accessible directory");
        const fs::path input = fs::canonical(inputs["input_path"].get<std::string>(), ec);
        if (ec || !fs::is_regular_file(input, ec) || ec)
            return moli::engine::ToolResult::fail("WAVE input_path must be an accessible regular file");
        const fs::path relative = input.lexically_relative(root);
        if (relative.empty() || relative.is_absolute() ||
            (!relative.empty() && *relative.begin() == ".."))
            return moli::engine::ToolResult::fail("WAVE input must remain inside allowed_root");
        const fs::path requested(inputs["output_path"].get<std::string>());
        if (!requested.is_absolute() || requested.extension() != ".wav" || requested.filename().empty())
            return moli::engine::ToolResult::fail("WAVE output_path must be an absolute .wav file");
        const fs::path parent = fs::canonical(requested.parent_path(), ec);
        if (ec || parent != root)
            return moli::engine::ToolResult::fail("WAVE output must be a direct child of allowed_root");

        constexpr std::uintmax_t kMaximumBytes = 128ULL * 1024ULL * 1024ULL;
        const auto input_size = fs::file_size(input, ec);
        if (ec || input_size < 44 || input_size > kMaximumBytes)
            return moli::engine::ToolResult::fail("WAVE input must be a WAV file between 44 bytes and 128 MiB");
        std::vector<std::uint8_t> bytes(static_cast<std::size_t>(input_size));
        std::ifstream stream(input, std::ios::binary);
        if (!stream.read(reinterpret_cast<char*>(bytes.data()), static_cast<std::streamsize>(bytes.size())))
            return moli::engine::ToolResult::fail("WAVE could not read the complete input file");
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("WAVE cancelled while reading input");
        if (context.report_progress) context.report_progress(0.15, "PCM16 WAV input staged in memory");

        const auto u16 = [&bytes](std::size_t p) -> std::uint16_t {
            return static_cast<std::uint16_t>(bytes[p]) |
                static_cast<std::uint16_t>(static_cast<std::uint16_t>(bytes[p + 1]) << 8U);
        };
        const auto u32 = [&bytes](std::size_t p) -> std::uint32_t {
            return static_cast<std::uint32_t>(bytes[p]) |
                (static_cast<std::uint32_t>(bytes[p + 1]) << 8U) |
                (static_cast<std::uint32_t>(bytes[p + 2]) << 16U) |
                (static_cast<std::uint32_t>(bytes[p + 3]) << 24U);
        };
        if (std::memcmp(bytes.data(), "RIFF", 4) != 0 ||
            std::memcmp(bytes.data() + 8, "WAVE", 4) != 0)
            return moli::engine::ToolResult::fail("WAVE accepts RIFF/WAVE containers only");

        const std::uint32_t riff_payload_size = u32(4);
        if (riff_payload_size < 4 || static_cast<std::uint64_t>(riff_payload_size) + 8ULL != bytes.size())
            return moli::engine::ToolResult::fail("WAVE RIFF size is truncated or inconsistent");
        const std::size_t riff_end = static_cast<std::size_t>(riff_payload_size) + 8U;
        std::size_t cursor = 12, data_offset = 0, data_size = 0;
        std::uint16_t format = 0, channels = 0, bits = 0, block_align = 0;
        std::uint32_t sample_rate = 0, byte_rate = 0;
        bool has_format_chunk = false;
        bool has_data_chunk = false;
        while (cursor <= riff_end && riff_end - cursor >= 8) {
            const std::uint32_t chunk_size = u32(cursor + 4);
            const std::size_t payload = cursor + 8;
            if (chunk_size > riff_end - payload || (chunk_size & 1U) > riff_end - payload - chunk_size)
                return moli::engine::ToolResult::fail("WAVE contains a truncated RIFF chunk");
            if (std::memcmp(bytes.data() + cursor, "fmt ", 4) == 0) {
                if (has_format_chunk)
                    return moli::engine::ToolResult::fail("WAVE contains duplicate format chunks");
                if (chunk_size < 16)
                    return moli::engine::ToolResult::fail("WAVE format chunk is incomplete");
                has_format_chunk = true;
                format = u16(payload);
                channels = u16(payload + 2);
                sample_rate = u32(payload + 4);
                byte_rate = u32(payload + 8);
                block_align = u16(payload + 12);
                bits = u16(payload + 14);
            } else if (std::memcmp(bytes.data() + cursor, "data", 4) == 0) {
                if (has_data_chunk)
                    return moli::engine::ToolResult::fail("WAVE contains duplicate data chunks");
                has_data_chunk = true;
                data_offset = payload;
                data_size = chunk_size;
            }
            cursor = payload + chunk_size + (chunk_size & 1U);
        }
        if (cursor != riff_end)
            return moli::engine::ToolResult::fail("WAVE RIFF chunk table is malformed");
        if (!has_format_chunk || !has_data_chunk || format != 1 || bits != 16 || channels == 0 || channels > 8 ||
            sample_rate < 8000 || sample_rate > 192000 ||
            block_align != channels * 2 ||
            byte_rate != sample_rate * static_cast<std::uint32_t>(block_align) ||
            data_offset == 0 || data_size == 0 ||
            data_size % block_align != 0)
            return moli::engine::ToolResult::fail("WAVE supports PCM16 WAV with 1..8 channels only");

        const std::size_t sample_count = data_size / 2;
        double peak_before = 0.0;
        for (std::size_t i = 0; i < sample_count; ++i) {
            if ((i & 0x3fffU) == 0 && context.cancellation.stop_requested())
                return moli::engine::ToolResult::fail("WAVE cancelled while measuring input peak");
            if ((i % 1048576U) == 0 && context.report_progress) {
                const double fraction = sample_count == 0 ? 1.0 :
                    static_cast<double>(i) / static_cast<double>(sample_count);
                context.report_progress(0.15 + 0.15 * fraction, "Measuring PCM16 peak level");
            }
            const auto sample = static_cast<std::int16_t>(u16(data_offset + i * 2));
            peak_before = std::max(peak_before, std::abs(static_cast<double>(sample)));
        }
        double multiplier = std::pow(10.0, gain_db / 20.0);
        if (operation == "NORMALIZE_PEAK" && peak_before > 0.0) {
            const double target_linear = std::pow(10.0, target_peak_dbfs / 20.0) * 32767.0;
            // Avoid extreme amplification of near-silence and noise floors.
            multiplier = std::min(target_linear / peak_before, std::pow(10.0, 24.0 / 20.0));
        }
        double peak_after = 0.0;
        for (std::size_t i = 0; i < sample_count; ++i) {
            if ((i & 0x3fffU) == 0 && context.cancellation.stop_requested())
                return moli::engine::ToolResult::fail("WAVE cancelled while applying gain");
            if ((i % 1048576U) == 0 && context.report_progress) {
                const double fraction = sample_count == 0 ? 1.0 :
                    static_cast<double>(i) / static_cast<double>(sample_count);
                context.report_progress(0.30 + 0.50 * fraction, "Applying PCM16 gain");
            }
            const std::size_t p = data_offset + i * 2;
            const std::uint16_t raw = u16(p);
            const auto sample = static_cast<std::int16_t>(raw);
            const double scaled = std::clamp(static_cast<double>(sample) * multiplier, -32768.0, 32767.0);
            const auto result = static_cast<std::int16_t>(std::lrint(scaled));
            peak_after = std::max(peak_after, std::abs(static_cast<double>(result)));
            bytes[p] = static_cast<std::uint8_t>(result & 0xff);
            bytes[p + 1] = static_cast<std::uint8_t>((static_cast<std::uint16_t>(result) >> 8U) & 0xff);
        }

        const fs::path output = parent / requested.filename();
        directorx::media::AtomicMediaOutput publication(
            unique_output_staging_path(output).string(), output.string(), false);
        if (!publication.valid())
            return moli::engine::ToolResult::fail("WAVE could not prepare an atomic output publication");
        const int fd = ::open(publication.path().c_str(), O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC,
                              S_IRUSR | S_IWUSR);
        if (fd < 0)
            return moli::engine::ToolResult::fail(errno == EEXIST
                ? "WAVE staging path already exists"
                : "WAVE could not create its staging file");
        if (context.report_progress) context.report_progress(0.83, "Writing staged WAV artifact");
        std::size_t written = 0;
        std::size_t last_progress_bytes = 0;
        bool ok = true;
        while (written < bytes.size()) {
            if (context.cancellation.stop_requested()) { ok = false; break; }
            const ssize_t count = ::write(fd, bytes.data() + written, bytes.size() - written);
            if (count < 0 && errno == EINTR) continue;
            if (count <= 0) { ok = false; break; }
            written += static_cast<std::size_t>(count);
            if (context.report_progress &&
                (written - last_progress_bytes >= 1024U * 1024U || written == bytes.size())) {
                const double fraction = static_cast<double>(written) /
                    static_cast<double>(bytes.size());
                context.report_progress(0.83 + 0.12 * fraction, "Publishing WAV bytes");
                last_progress_bytes = written;
            }
        }
        if (::close(fd) != 0) ok = false;
        if (!ok)
            return moli::engine::ToolResult::fail(context.cancellation.stop_requested()
                ? "WAVE cancelled while writing staged output" : "WAVE failed to write complete staged output");
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail("WAVE cancelled before output publication");
        if (publication.publish() != 0)
            return moli::engine::ToolResult::fail("WAVE could not atomically publish the completed WAV output");
        if (context.report_progress) context.report_progress(0.95, "WAV artifact published");
        return moli::engine::ToolResult::ok({
            {"worker", "WAVE"}, {"operation", operation}, {"output_path", output.string()},
            {"gain_db", operation == "GAIN" ? gain_db : 20.0 * std::log10(std::max(multiplier, 1e-12))},
            {"target_peak_dbfs", operation == "NORMALIZE_PEAK" ? json(target_peak_dbfs) : json(nullptr)},
            {"peak_before", peak_before / 32768.0}, {"peak_after", peak_after / 32768.0},
            {"channels", channels}, {"sample_rate", sample_rate},
            {"samples_processed", sample_count}, {"size_bytes", bytes.size()}
        });
    }
};

std::mutex g_cancellations_mutex;
std::unordered_map<std::string, moli::engine::CancellationSource> g_cancellations;
std::mutex g_job_events_mutex;
std::unordered_map<std::string, std::vector<json>> g_job_events;

JavaVM* g_java_vm = nullptr;
std::mutex g_host_dispatcher_mutex;
jobject g_host_dispatcher = nullptr;
jmethodID g_host_execute_method = nullptr;

class AndroidHostWorker final : public moli::engine::Tool {
public:
    explicit AndroidHostWorker(std::string code) : code_(std::move(code)) {}
    std::string name() const override { return "android.host." + code_; }
    std::string codename() const override { return code_; }
    std::string description() const override {
        return "Dispatch a registered MOLI worker to its Android Kotlin engine adapter";
    }
    moli::engine::Payload input_schema() const override {
        if (code_ == "GRANITE_EDIT") {
            return {
                {"type", "object"},
                {"properties", {
                    {"prompt", {{"type", "string"}, {"minLength", 1}, {"maxLength", 80000}}},
                    {"max_tokens", {{"type", "integer"}, {"minimum", 64}, {"maximum", 2048}}}
                }},
                {"required", {"prompt", "max_tokens"}},
                {"additionalProperties", false}
            };
        }
        return {
            {"type", "object"},
            {"properties", {
                {"uri", {{"type", "string"}, {"minLength", 1}}},
                {"tracks", {{"type", "array"}, {"minItems", 1}, {"maxItems", 16}}},
                {"text", {{"type", "string"}, {"minLength", 1}, {"maxLength", 2048}}},
                {"queries", {{"type", "array"}, {"minItems", 1}, {"maxItems", 32},
                    {"items", {{"type", "string"}, {"minLength", 1}, {"maxLength", 2048}}}}},
                {"timestamp_ms", {{"type", "integer"}, {"minimum", 0}}},
                {"is_video", {{"type", "boolean"}}}
            }},
        };
    }
    std::uint64_t estimated_memory_bytes(const moli::engine::Payload&) const noexcept override {
        // Unknown Android host codenames must fail closed in Engine::run;
        // never let a newly registered worker inherit a generic 128 MiB guess.
        std::uint64_t mebibytes = 0;
        if (code_ == "PIXEL") mebibytes = 96;
        else if (code_ == "VOX") mebibytes = 256;
        // PCM chunk assembly temporarily holds both chunk and contiguous copies.
        // Budgets include that peak plus model/session and mono-resample buffers.
        else if (code_ == "VAD") mebibytes = 192;
        else if (code_ == "YAMNET") mebibytes = 192;
        else if (code_ == "OBJECTS") mebibytes = 192;
        else if (code_ == "POSE") mebibytes = 256;
        else if (code_ == "VISION") mebibytes = 192;
        // SigLIP2 keeps two quantized encoders, QNN runtime buffers and one frame resident.
        else if (code_ == "SIGLIP2") mebibytes = 2300;
        else if (code_ == "TRACK") mebibytes = 64;
        else if (code_ == "FLOW") mebibytes = 384;
        else if (code_ == "UPSCALE") mebibytes = 512;
        else if (code_ == "CHROMA") mebibytes = 128;
        else if (code_ == "DENOISE") mebibytes = 256;
        else if (code_ == "BEAT") mebibytes = 256;
        else if (code_ == "SCENE") mebibytes = 256;
        else if (code_ == "GRANITE_EDIT") mebibytes = 2200;
        return mebibytes == 0 ? 0 : mebibytes * 1024ULL * 1024ULL;
    }
    moli::engine::ToolResult execute(
        const moli::engine::ToolContext& context,
        const moli::engine::Payload& inputs) override {
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail(code_ + " cancelled before Android dispatch");
        JavaVM* vm = g_java_vm;
        if (vm == nullptr)
            return moli::engine::ToolResult::fail(code_ + " Android host runtime is not attached");
        JNIEnv* env = nullptr;
        bool attached = false;
        const jint state = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
        if (state == JNI_EDETACHED) {
            if (vm->AttachCurrentThread(&env, nullptr) != JNI_OK)
                return moli::engine::ToolResult::fail(code_ + " could not attach to the Android JVM");
            attached = true;
        } else if (state != JNI_OK || env == nullptr) {
            return moli::engine::ToolResult::fail(code_ + " could not access the Android JVM");
        }
        jobject dispatcher = nullptr;
        jmethodID method = nullptr;
        {
            std::lock_guard<std::mutex> lock(g_host_dispatcher_mutex);
            if (g_host_dispatcher != nullptr && g_host_execute_method != nullptr) {
                dispatcher = env->NewLocalRef(g_host_dispatcher);
                method = g_host_execute_method;
            }
        }
        if (dispatcher == nullptr || method == nullptr) {
            if (attached) vm->DetachCurrentThread();
            return moli::engine::ToolResult::fail(code_ + " Android host adapter has not been initialized");
        }
        jstring job_id = env->NewStringUTF(context.job.id.c_str());
        jstring step_id = env->NewStringUTF(context.step.id.c_str());
        jstring code = env->NewStringUTF(code_.c_str());
        const std::string payload = inputs.dump();
        jstring encoded_inputs = to_java_string(env, payload);
        if (context.report_progress) context.report_progress(0.05, "Dispatching to Android host engine");
        jobject raw = env->CallObjectMethod(dispatcher, method, job_id, step_id, code, encoded_inputs);
        env->DeleteLocalRef(job_id);
        env->DeleteLocalRef(step_id);
        env->DeleteLocalRef(code);
        env->DeleteLocalRef(encoded_inputs);
        env->DeleteLocalRef(dispatcher);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            if (attached) vm->DetachCurrentThread();
            return moli::engine::ToolResult::fail(code_ + " Android engine raised an exception");
        }
        if (raw == nullptr) {
            if (attached) vm->DetachCurrentThread();
            return moli::engine::ToolResult::fail(code_ + " Android engine returned no result");
        }
        const std::string result_text = from_java_string(env, static_cast<jstring>(raw));
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            env->DeleteLocalRef(raw);
            if (attached) vm->DetachCurrentThread();
            return moli::engine::ToolResult::fail(code_ + " Android result could not be decoded");
        }
        env->DeleteLocalRef(raw);
        if (attached) vm->DetachCurrentThread();
        if (context.cancellation.stop_requested())
            return moli::engine::ToolResult::fail(code_ + " cancelled after Android execution");
        try {
            const json result = json::parse(result_text);
            if (!result.is_object())
                return moli::engine::ToolResult::fail(code_ + " Android result is not a JSON object");
            if (context.report_progress) context.report_progress(0.95, "Android worker completed");
            return moli::engine::ToolResult::ok(result);
        } catch (const std::exception&) {
            return moli::engine::ToolResult::fail(code_ + " Android result is malformed JSON");
        }
    }
private:
    std::string code_;
};

moli::engine::ToolResult dispatch_android_host_worker(
    const moli::engine::ToolContext& context,
    const moli::engine::Payload& inputs,
    const std::string& code) {
    AndroidHostWorker worker(code);
    return worker.execute(context, inputs);
}

std::vector<json> drain_job_events(const std::string& job_id) {
    std::lock_guard<std::mutex> lock(g_job_events_mutex);
    const auto found = g_job_events.find(job_id);
    if (found == g_job_events.end()) return {};
    auto events = std::move(found->second);
    found->second.clear();
    return events;
}

moli::engine::EngineOptions android_engine_options() {
    moli::engine::EngineOptions options;
    // MOLI serializes its own jobs; allow one direct FFmpeg reservation alongside
    // one MOLI step when the live memory budget says both are safe.
    options.memory_policy.max_concurrent_jobs = 2;
    return options;
}

// Keep the registry alive longer than Engine: Engine intentionally retains a
// reference to the registry. This is the process-wide Android MOLI runtime.
struct AndroidMoliRuntime {
    moli::engine::ToolRegistry workers;
    moli::engine::SagePlanner sage_planner;
    moli::engine::Engine engine;
    AndroidMoliRuntime() : engine(workers, [](const moli::engine::EngineEvent& event) {
        std::string status;
        switch (event.status) {
            case moli::engine::StepStatus::pending: status = "pending"; break;
            case moli::engine::StepStatus::running: status = "running"; break;
            case moli::engine::StepStatus::succeeded: status = "succeeded"; break;
            case moli::engine::StepStatus::failed: status = "failed"; break;
            case moli::engine::StepStatus::skipped: status = "skipped"; break;
        }
        std::lock_guard<std::mutex> lock(g_job_events_mutex);
        g_job_events[event.job_id].push_back({
            {"jobId", event.job_id}, {"stepId", event.step_id},
            {"status", status}, {"attempt", event.attempt},
            {"message", event.message}, {"progress", event.progress}
        });
    }, android_engine_options()) {
#if DIRECTORX_FFMPEG_AVAILABLE
        workers.add(std::make_shared<AndroidLensWorker>());
        workers.add(std::make_shared<AndroidOrbitWorker>());
        workers.add(std::make_shared<AndroidForgeWorker>());
#endif
        workers.add(std::make_shared<AndroidScribeWorker>());
        workers.add(std::make_shared<AndroidWaveWorker>());
        workers.add(std::make_shared<moli::engine::GraniteTelemetryWorker>());
        for (const char* code : {"PIXEL", "VOX", "VISION", "SIGLIP2", "VAD", "YAMNET", "OBJECTS", "POSE", "TRACK", "FLOW", "UPSCALE", "CHROMA", "DENOISE", "BEAT", "SCENE", "GRANITE_EDIT"})
            workers.add(std::make_shared<AndroidHostWorker>(code));
    }
};

AndroidMoliRuntime& runtime() {
    static AndroidMoliRuntime instance;
    return instance;
}

jstring to_java(JNIEnv* env, const std::string& value) {
    return to_java_string(env, value);
}

std::string engine_info() {
    auto& active = runtime();
    const auto registered = active.workers.describe();
    const auto memory = moli::memory::read_system_memory();
    return json{
        {"engine", "MOLI"},
        {"version", "0.1.0"},
        {"runtime", "Android NDK"},
        {"coreLinked", true},
        {"engineConstructed", true},
        {"registryConstructed", true},
        {"registeredWorkerCount", registered.size()},
        {"memoryTelemetryAvailable", memory.valid},
        {"status", registered.empty()
            ? "MOLI orchestration engine and registry are live; Android worker adapters are not registered"
            : "MOLI orchestration engine is live"}
    }.dump();
}

std::string worker_catalog() {
    // Catalogue identities are deliberately distinct from registered tools.
    // Only a concrete registered Tool can be reported as available.
    auto& active = runtime();
    const auto registered = active.workers.describe();
    bool host_dispatcher_ready = false;
    {
        std::lock_guard<std::mutex> lock(g_host_dispatcher_mutex);
        host_dispatcher_ready = g_host_dispatcher != nullptr && g_host_execute_method != nullptr;
    }
    json result = json::array();
    for (const auto& worker : moli::engine::workers::catalog) {
        const std::string code(worker.code);
        bool registered_tool = false;
        std::string registered_name;
        for (const auto& descriptor : registered) {
            if (descriptor.codename == code) {
                registered_tool = true;
                registered_name = descriptor.name;
                break;
            }
        }
        const bool android_host_worker =
            code == "PIXEL" || code == "VOX" || code == "VISION" || code == "SIGLIP2" ||
            code == "VAD" || code == "YAMNET" || code == "OBJECTS" || code == "POSE" ||
            code == "TRACK" || code == "FLOW" || code == "UPSCALE" ||
            code == "CHROMA" || code == "DENOISE" || code == "BEAT" || code == "SCENE" || code == "GRANITE_EDIT";
        const bool sage_planner = code == "SAGE";
        const bool available = sage_planner || (registered_tool && (!android_host_worker || host_dispatcher_ready));
        result.push_back({
            {"codename", code},
            {"role", std::string(worker.role)},
            {"upstreamBackend", std::string(worker.primary_backend)},
            {"kind", code == "SAGE" ? "planner" : "worker"},
            {"optional", code == "SIGLIP2" || code == "GRANITE" || code == "GRANITE_EDIT"},
            {"available", available},
            {"availability", available ? (sage_planner ? "planner_ready" : "registered") :
                (registered_tool ? "host_not_attached" : "not_integrated")},
            {"registeredTool", sage_planner ? "SAGE planner" : registered_name},
            {"reason", sage_planner ? "Local deterministic planner is ready; llama.cpp model inference is not linked." :
                (available ? "" : (registered_tool
                    ? "Native Tool is registered but the Android Kotlin host dispatcher is not attached."
                    : "Catalogue identity only; no executable native Tool is registered."))}
        });
    }
    return result.dump();
}
} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeAttachHostDispatcher(
    JNIEnv* env, jobject, jobject dispatcher) {
    if (dispatcher == nullptr) return;
    jclass type = env->GetObjectClass(dispatcher);
    if (type == nullptr) return;
    jmethodID method = env->GetMethodID(type, "executeNativeWorker",
        "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
    env->DeleteLocalRef(type);
    if (method == nullptr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return;
    }
    jobject global = env->NewGlobalRef(dispatcher);
    if (global == nullptr) return;
    std::lock_guard<std::mutex> lock(g_host_dispatcher_mutex);
    if (g_host_dispatcher != nullptr) env->DeleteGlobalRef(g_host_dispatcher);
    g_host_dispatcher = global;
    g_host_execute_method = method;
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_java_vm = vm;
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeIsJobCancelled(
    JNIEnv* env, jobject, jstring java_job_id) {
    if (java_job_id == nullptr) return JNI_TRUE;
    const char* chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (chars == nullptr) return JNI_TRUE;
    const std::string job_id(chars);
    env->ReleaseStringUTFChars(java_job_id, chars);
    std::lock_guard<std::mutex> lock(g_cancellations_mutex);
    const auto found = g_cancellations.find(job_id);
    return found == g_cancellations.end() || found->second.stop_requested()
        ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeReportWorkerProgress(
    JNIEnv* env, jobject, jstring java_job_id, jstring java_step_id,
    jfloat progress, jstring java_message) {
    if (java_job_id == nullptr || java_step_id == nullptr) return;
    const char* job_chars = env->GetStringUTFChars(java_job_id, nullptr);
    const char* step_chars = env->GetStringUTFChars(java_step_id, nullptr);
    const char* message_chars = java_message != nullptr
        ? env->GetStringUTFChars(java_message, nullptr) : nullptr;
    if (job_chars == nullptr || step_chars == nullptr) {
        if (job_chars != nullptr) env->ReleaseStringUTFChars(java_job_id, job_chars);
        if (step_chars != nullptr) env->ReleaseStringUTFChars(java_step_id, step_chars);
        if (message_chars != nullptr) env->ReleaseStringUTFChars(java_message, message_chars);
        return;
    }
    const std::string job_id(job_chars), step_id(step_chars);
    const std::string message = message_chars != nullptr ? message_chars : "Android worker progress";
    env->ReleaseStringUTFChars(java_job_id, job_chars);
    env->ReleaseStringUTFChars(java_step_id, step_chars);
    if (message_chars != nullptr) env->ReleaseStringUTFChars(java_message, message_chars);
    const double bounded = std::isfinite(progress)
        ? std::clamp(static_cast<double>(progress), 0.0, 1.0) : 0.0;
    std::lock_guard<std::mutex> lock(g_job_events_mutex);
    g_job_events[job_id].push_back({
        {"jobId", job_id}, {"stepId", step_id}, {"status", "running"},
        {"attempt", 1}, {"message", message}, {"progress", bounded}
    });
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeEngineInfo(
    JNIEnv* env, jobject) {
    return to_java(env, engine_info());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeWorkerCatalog(
    JNIEnv* env, jobject) {
    return to_java(env, worker_catalog());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeAcquireExternalMemory(
    JNIEnv* env, jobject, jstring java_reservation_id, jlong requested_bytes) {
    const std::string reservation_id = from_java_string(env, java_reservation_id);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return to_java(env, "Unable to read MADAM reservation identity");
    }
    if (reservation_id.empty() || requested_bytes <= 0) {
        return to_java(env, "MADAM requires a non-empty reservation ID and positive memory estimate");
    }
    try {
        const auto admission = runtime().engine.acquire_external_memory(
            reservation_id, static_cast<std::uint64_t>(requested_bytes));
        return to_java(env, admission.allowed ? std::string{} : admission.reason);
    } catch (const std::exception& failure) {
        return to_java(env, failure.what());
    } catch (...) {
        return to_java(env, "MADAM memory admission failed unexpectedly");
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeReleaseExternalMemory(
    JNIEnv* env, jobject, jstring java_reservation_id) {
    const std::string reservation_id = from_java_string(env, java_reservation_id);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return JNI_FALSE;
    }
    if (reservation_id.empty()) return JNI_FALSE;
    try {
        return runtime().engine.release_external_memory(reservation_id) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeBeginJob(
    JNIEnv* env, jobject, jstring java_job_id) {
    if (java_job_id == nullptr) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (chars == nullptr) return JNI_FALSE;
    const std::string job_id(chars);
    env->ReleaseStringUTFChars(java_job_id, chars);
    if (job_id.empty()) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_cancellations_mutex);
    const bool inserted = g_cancellations.emplace(job_id, moli::engine::CancellationSource{}).second;
    if (inserted) {
        std::lock_guard<std::mutex> events_lock(g_job_events_mutex);
        g_job_events[job_id].clear();
    }
    return inserted ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeRunJob(
    JNIEnv* env, jobject, jstring java_job_id, jstring java_request) {
    if (java_job_id == nullptr || java_request == nullptr) {
        return to_java(env, json{{"success", false}, {"error", "jobId and requestJson are required"}}.dump());
    }
    const char* job_id_chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (job_id_chars == nullptr) return nullptr;
    const std::string job_id(job_id_chars);
    env->ReleaseStringUTFChars(java_job_id, job_id_chars);
    const std::string request_text = from_java_string(env, java_request);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }

    bool registered = false;
    moli::engine::CancellationSource cancellation;
    try {
        if (job_id.empty()) throw std::invalid_argument("jobId must not be empty");
        {
            // Kotlin registers the stop source before launching its worker
            // thread. Cancellation can therefore win even before this JNI
            // entry point starts executing.
            std::lock_guard<std::mutex> lock(g_cancellations_mutex);
            const auto found = g_cancellations.find(job_id);
            if (found == g_cancellations.end()) {
                throw std::invalid_argument("MOLI job was not registered before execution");
            }
            cancellation = found->second;
            registered = true;
        }

        const json request = json::parse(request_text);
        if (!request.is_object())
            throw std::invalid_argument("requestJson must be a JSON object");
        const bool use_sage = request.value("planner", std::string{}) == "SAGE";
        if (use_sage) {
            if (request.contains("steps"))
                throw std::invalid_argument("SAGE requests must omit steps; the planner owns plan construction");
        } else if (!request.contains("steps") || !request["steps"].is_array()) {
            throw std::invalid_argument("requestJson must contain a steps array or planner=SAGE");
        }

        moli::engine::JobRequest job;
        job.id = job_id;
        job.goal = request.value("goal", std::string("Director X Android media job"));
        job.inputs = request.value("inputs", json::object());
        moli::engine::JobPlan plan;
        if (!use_sage) {
            if (request["steps"].size() > 128)
                throw std::invalid_argument("MOLI request exceeds the 128-step limit");
            for (const auto& raw_step : request["steps"]) {
                if (!raw_step.is_object()) throw std::invalid_argument("Every step must be an object");
                moli::engine::Step step;
                step.id = raw_step.value("id", std::string{});
                step.tool = raw_step.value("tool", std::string{});
                step.inputs = raw_step.value("inputs", json::object());
                step.max_attempts = raw_step.value("maxAttempts", std::size_t{1});
                plan.steps.push_back(std::move(step));
            }
        }

        auto& active_runtime = runtime();
        moli::engine::JobResult result = use_sage
            ? active_runtime.engine.run(job, active_runtime.sage_planner, cancellation.get_token())
            : active_runtime.engine.run(job, plan, cancellation.get_token());
        const auto events = drain_job_events(job_id);
        {
            std::lock_guard<std::mutex> lock(g_cancellations_mutex);
            g_cancellations.erase(job_id);
            registered = false;
        }

        json steps = json::array();
        for (const auto& step : result.steps) {
            std::string status;
            switch (step.status) {
                case moli::engine::StepStatus::pending: status = "pending"; break;
                case moli::engine::StepStatus::running: status = "running"; break;
                case moli::engine::StepStatus::succeeded: status = "succeeded"; break;
                case moli::engine::StepStatus::failed: status = "failed"; break;
                case moli::engine::StepStatus::skipped: status = "skipped"; break;
            }
            steps.push_back({
                {"stepId", step.step_id}, {"tool", step.tool}, {"status", status},
                {"attempts", step.attempts}, {"outputs", step.outputs}, {"error", step.error}
            });
        }
        json outputs = json::object();
        for (const auto& [step_id, payload] : result.outputs) outputs[step_id] = payload;
        return to_java(env, json{
            {"success", result.success}, {"cancelled", result.cancelled},
            {"jobId", result.job_id}, {"error", result.error},
            {"steps", std::move(steps)}, {"outputs", std::move(outputs)},
            {"events", events}
        }.dump());
    } catch (const std::exception& error) {
        if (registered) {
            std::lock_guard<std::mutex> lock(g_cancellations_mutex);
            g_cancellations.erase(job_id);
        }
        const auto events = drain_job_events(job_id);
        return to_java(env, json{{"success", false}, {"jobId", job_id}, {"error", error.what()}, {"events", events}}.dump());
    } catch (...) {
        if (registered) {
            std::lock_guard<std::mutex> lock(g_cancellations_mutex);
            g_cancellations.erase(job_id);
        }
        const auto events = drain_job_events(job_id);
        return to_java(env, json{{"success", false}, {"jobId", job_id}, {"error", "Unknown native MOLI error"}, {"events", events}}.dump());
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativePollJobEvents(
    JNIEnv* env, jobject, jstring java_job_id) {
    if (java_job_id == nullptr) return to_java(env, "[]");
    const char* chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (chars == nullptr) return to_java(env, "[]");
    const std::string job_id(chars);
    env->ReleaseStringUTFChars(java_job_id, chars);
    json events = json::array();
    for (auto& event : drain_job_events(job_id)) events.push_back(std::move(event));
    return to_java(env, events.dump());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeCancelJob(
    JNIEnv* env, jobject, jstring java_job_id) {
    if (java_job_id == nullptr) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (chars == nullptr) return JNI_FALSE;
    const std::string job_id(chars);
    env->ReleaseStringUTFChars(java_job_id, chars);
    if (job_id.empty()) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_cancellations_mutex);
    const auto found = g_cancellations.find(job_id);
    if (found == g_cancellations.end()) return JNI_FALSE;
    found->second.request_stop();
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeFinishJob(
    JNIEnv* env, jobject, jstring java_job_id) {
    if (java_job_id == nullptr) return;
    const char* chars = env->GetStringUTFChars(java_job_id, nullptr);
    if (chars == nullptr) return;
    const std::string job_id(chars);
    env->ReleaseStringUTFChars(java_job_id, chars);
    if (job_id.empty()) return;

    {
        std::lock_guard<std::mutex> lock(g_cancellations_mutex);
        g_cancellations.erase(job_id);
    }
    {
        std::lock_guard<std::mutex> lock(g_job_events_mutex);
        g_job_events.erase(job_id);
    }
}
