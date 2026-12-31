#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <algorithm>
#include <cstring>
#include <cctype>
#include <cmath>
#include <cerrno>
#include <cstdint>
#include <cstdio>
#include <utility>
#include <sys/types.h>
#include <memory>
#include <limits>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>
#include <filesystem>
#include <unistd.h>
#ifndef DIRECTORX_FFMPEG_AVAILABLE
#define DIRECTORX_FFMPEG_AVAILABLE 0
#endif
#if DIRECTORX_FFMPEG_AVAILABLE
#include <sys/stat.h>
extern "C" {
#include <libavcodec/avcodec.h>
#include <libavfilter/avfilter.h>
#include <libavfilter/buffersrc.h>
#include <libavfilter/buffersink.h>
#include <libavutil/opt.h>
#include <libavformat/avformat.h>
#include <libavformat/avio.h>
#include <libavutil/error.h>
#include <libavutil/channel_layout.h>
#include <libavutil/imgutils.h>
#include <libavutil/samplefmt.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>
}
#include "../core/ffmpeg_raii.h"
#include "../core/atomic_media_output.h"
#include "../core/subtitle_filter.h"
#endif

namespace {
struct JobState {
    std::atomic<bool> cancelled{false};
    std::atomic<double> progress{0.0};
};

#if DIRECTORX_FFMPEG_AVAILABLE
void updateJobProgress(const std::shared_ptr<JobState>& job, double progress) {
    if (!job) return;
    const double bounded = std::clamp(progress, 0.0, 0.99);
    double current = job->progress.load(std::memory_order_relaxed);
    while (bounded > current &&
           !job->progress.compare_exchange_weak(current, bounded,
                                                std::memory_order_release,
                                                std::memory_order_relaxed)) {}
}
#endif

std::mutex g_jobs_mutex;
std::unordered_map<jlong, std::shared_ptr<JobState>> g_jobs;
std::atomic<jlong> g_next_job_id{1};
#if DIRECTORX_FFMPEG_AVAILABLE
std::atomic<std::uint64_t> g_output_sequence{0};
#endif

void throwIllegalArgument(JNIEnv* env, const char* message) {
    jclass cls = env->FindClass("java/lang/IllegalArgumentException");
    if (cls != nullptr) env->ThrowNew(cls, message);
}
std::shared_ptr<JobState> findJob(JNIEnv* env, jlong id) {
    std::lock_guard<std::mutex> lock(g_jobs_mutex);
    const auto it = g_jobs.find(id);
    if (it == g_jobs.end()) {
        throwIllegalArgument(env, "Unknown native media job");
        return {};
    }
    return it->second;
}
#if DIRECTORX_FFMPEG_AVAILABLE
int interruptJob(void* opaque) {
    const auto* state = static_cast<JobState*>(opaque);
    return state != nullptr && state->cancelled.load(std::memory_order_acquire) ? 1 : 0;
}
std::string temporaryOutputPath(const std::string& destination) {
    const std::filesystem::path path(destination);
    const std::string filename = path.stem().string() + ".partial-" +
        std::to_string(::getpid()) + "-" +
        std::to_string(g_output_sequence.fetch_add(1, std::memory_order_relaxed)) +
        path.extension().string();
    return (path.parent_path() / filename).string();
}
std::string failureResult(int code) {
    const char* category = "MEDIA_PROCESSING";
    if (code == AVERROR(ENOSPC) || code == AVERROR(ENOMEM)) {
        category = "RESOURCE_LIMIT";
    } else if (code == AVERROR_EXIT) {
        category = "CANCELLED";
    } else if (code == AVERROR(EINVAL)) {
        category = "INVALID_INPUT";
    } else if (code == AVERROR(ENOENT) || code == AVERROR(EBADF)) {
        category = "INPUT_UNAVAILABLE";
    } else if (code == AVERROR(EACCES) || code == AVERROR(EPERM)) {
        category = "PERMISSION_DENIED";
    } else if (code == AVERROR_INVALIDDATA) {
        category = "UNSUPPORTED_MEDIA";
    } else if (code == AVERROR(ENOSYS) || code == AVERROR(ENOTSUP)) {
        category = "UNSUPPORTED_OPERATION";
    }
    char error_text[AV_ERROR_MAX_STRING_SIZE] = {};
    av_strerror(code, error_text, sizeof(error_text));
    std::string detail(error_text);
    for (char& character : detail) {
        if (character == '"' || character == '\\' || character == '\n' || character == '\r') {
            character = ' ';
        }
    }
    return "{\"success\":false,\"errorCode\":" + std::to_string(code) +
        ",\"failure\":\"" + category + "\",\"error\":\"" + detail + "\"}";
}
template <typename Operation>
int withAtomicOutput(const std::string& destination, Operation&& operation) {
    directorx::media::AtomicMediaOutput publication(
        temporaryOutputPath(destination), destination, true);
    if (!publication.valid()) return AVERROR(EEXIST);
    const int status = operation(publication.path());
    if (status < 0) return status;
    return publication.publish();
}
int streamCopyTrim(const std::string& input_path, const std::string& output_path,
                   int64_t start_ms, int64_t end_ms,
                   const std::shared_ptr<JobState>& job) {
    if (start_ms < 0 || end_ms <= start_ms) return AVERROR(EINVAL);
    AVFormatContext* input = avformat_alloc_context();
    AVFormatContext* output = nullptr;
    AVPacket* packet = nullptr;
    std::vector<int> stream_map;
    bool seek_succeeded = false;
    uint64_t packets_written = 0;
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    int status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    if (status < 0) goto cleanup;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup;
    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup;
    }
    // Keep each stream's presentation origin. H.264 B-frame decode preroll can
    // have negative DTS while video presentation starts at zero; a global make-zero
    // shift delays audio and creates artificial A/V duration drift. MP4 edit lists
    // preserve the decode preroll without shifting the other streams.
    output->avoid_negative_ts = AVFMT_AVOID_NEG_TS_DISABLED;
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();
    stream_map.assign(input->nb_streams, -1);
    for (unsigned int i = 0; i < input->nb_streams; ++i) {
        AVStream* in_stream = input->streams[i];
        if (in_stream->codecpar->codec_type == AVMEDIA_TYPE_ATTACHMENT ||
            in_stream->codecpar->codec_type == AVMEDIA_TYPE_DATA) continue;
        AVStream* out_stream = avformat_new_stream(output, nullptr);
        if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup; }
        status = avcodec_parameters_copy(out_stream->codecpar, in_stream->codecpar);
        if (status < 0) goto cleanup;
        out_stream->codecpar->codec_tag = 0;
        out_stream->time_base = in_stream->time_base;
        stream_map[i] = out_stream->index;
    }
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup;
    }
    av_dict_copy(&output->metadata, input->metadata, 0);
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup;
    {
        const int64_t input_origin = input->start_time == AV_NOPTS_VALUE ? 0 : input->start_time;
        const int64_t relative_start = av_rescale_q(start_ms, AVRational{1, 1000}, AV_TIME_BASE_Q);
        const int64_t seek_ts = input_origin + relative_start;
        status = avformat_seek_file(input, -1, INT64_MIN, seek_ts, seek_ts, AVSEEK_FLAG_BACKWARD);
        if (status < 0) {
            // Some non-indexed formats cannot seek. Restart from the beginning and
            // discard packets before the requested range instead of failing silently.
            avformat_flush(input);
            status = 0;
        } else {
            seek_succeeded = true;
            avformat_flush(input);
        }
    }
    packet = av_packet_alloc();
    if (packet == nullptr) { status = AVERROR(ENOMEM); goto cleanup; }
    while (!interruptJob(job.get())) {
        status = av_read_frame(input, packet);
        if (status == AVERROR_EOF) { status = 0; break; }
        if (status < 0) break;
        const int source_index = packet->stream_index;
        if (source_index < 0 || static_cast<unsigned int>(source_index) >= input->nb_streams ||
            stream_map[source_index] < 0) {
            av_packet_unref(packet);
            continue;
        }
        AVStream* in_stream = input->streams[source_index];
        AVStream* out_stream = output->streams[stream_map[source_index]];
        const int64_t timestamp = packet->dts != AV_NOPTS_VALUE ? packet->dts : packet->pts;
        const int64_t presentation_timestamp = packet->pts != AV_NOPTS_VALUE
            ? packet->pts : packet->dts;
        const int64_t stream_origin = in_stream->start_time != AV_NOPTS_VALUE
            ? in_stream->start_time
            : av_rescale_q(input->start_time == AV_NOPTS_VALUE ? 0 : input->start_time,
                           AV_TIME_BASE_Q, in_stream->time_base);
        const int64_t start_ts = stream_origin +
            av_rescale_q(start_ms, AVRational{1, 1000}, in_stream->time_base);
        const int64_t end_ts = stream_origin +
            av_rescale_q(end_ms, AVRational{1, 1000}, in_stream->time_base);
        // DTS may precede presentation by several frames on B-frame video.
        // Enforce the trim boundary on PTS, otherwise a packet with an earlier
        // decode timestamp can extend the video track past the shared A/V end.
        if (presentation_timestamp != AV_NOPTS_VALUE && presentation_timestamp >= end_ts) {
            av_packet_unref(packet);
            continue;
        }
        // A packet beginning before the end can still advertise a duration that
        // extends beyond it. Clamp that final packet so each stream ends at the
        // same requested presentation boundary (without re-encoding the sample).
        if (packet->duration > 0 && presentation_timestamp != AV_NOPTS_VALUE) {
            const int64_t remaining = end_ts - presentation_timestamp;
            if (remaining <= 0) {
                av_packet_unref(packet);
                continue;
            }
            if (packet->duration > remaining) packet->duration = remaining;
        }
        // Preserve the preceding video keyframe when seeking backward. It gives
        // stream-copy outputs a decodable GOP boundary, matching FFmpeg's -c copy
        // trim behavior; audio packets before the requested in-point are dropped.
        const bool video_preroll = seek_succeeded &&
                                   in_stream->codecpar->codec_type == AVMEDIA_TYPE_VIDEO &&
                                   timestamp != AV_NOPTS_VALUE && timestamp < start_ts;
        if (timestamp != AV_NOPTS_VALUE) {
            const double progress = static_cast<double>(timestamp - start_ts) /
                static_cast<double>(std::max<int64_t>(1, end_ts - start_ts));
            updateJobProgress(job, 0.05 + 0.9 * progress);
        }
        if (timestamp != AV_NOPTS_VALUE && timestamp < start_ts && !video_preroll) {
            av_packet_unref(packet);
            continue;
        }
        packet->stream_index = out_stream->index;
        packet->pos = -1;
        if (packet->pts != AV_NOPTS_VALUE) packet->pts -= start_ts;
        if (packet->dts != AV_NOPTS_VALUE) packet->dts -= start_ts;
        av_packet_rescale_ts(packet, in_stream->time_base, out_stream->time_base);
        status = av_interleaved_write_frame(output, packet);
        av_packet_unref(packet);
        if (status < 0) break;
        ++packets_written;
    }
    if (interruptJob(job.get())) status = AVERROR_EXIT;
    if (status >= 0 && packets_written == 0) status = AVERROR_INVALIDDATA;
    if (status >= 0) status = av_write_trailer(output);
cleanup:
    if (packet != nullptr) av_packet_free(&packet);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (input != nullptr) avformat_close_input(&input);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}


int extractSubtitleTrack(const std::string& input_path, const std::string& output_path,
                         int stream_index, const std::shared_ptr<JobState>& job) {
    AVFormatContext* input = avformat_alloc_context();
    AVFormatContext* output = nullptr;
    AVPacket* packet = nullptr;
    if (input == nullptr) return AVERROR(ENOMEM);
    // Install the cancellation callback before opening the source. Opening a
    // SAF-staged file can block on slow storage just as packet reads can.
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    int status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    if (status < 0) goto cleanup_subtitle;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_subtitle;
    if (stream_index < 0) {
        stream_index = av_find_best_stream(input, AVMEDIA_TYPE_SUBTITLE, -1, -1, nullptr, 0);
    }
    if (stream_index < 0 || static_cast<unsigned int>(stream_index) >= input->nb_streams ||
        input->streams[stream_index]->codecpar->codec_type != AVMEDIA_TYPE_SUBTITLE) {
        status = AVERROR_STREAM_NOT_FOUND;
        goto cleanup_subtitle;
    }
    // This operation is a packet-preserving sidecar extractor, not a subtitle
    // transcoder. Never write a MOV_TEXT/ASS/PGS packet stream into an SRT/VTT
    // container and report it as a valid text sidecar.
    {
        const AVCodecID source_codec = input->streams[stream_index]->codecpar->codec_id;
        std::string extension = std::filesystem::path(output_path).extension().string();
        std::transform(extension.begin(), extension.end(), extension.begin(),
                       [](unsigned char value) { return static_cast<char>(std::tolower(value)); });
        const bool srt_target = extension == ".srt" && source_codec == AV_CODEC_ID_SUBRIP;
        const bool vtt_target = extension == ".vtt" && source_codec == AV_CODEC_ID_WEBVTT;
        if (!srt_target && !vtt_target) {
            status = AVERROR(ENOSYS);
            goto cleanup_subtitle;
        }
    }
    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_subtitle;
    }
    {
        AVStream* out_stream = avformat_new_stream(output, nullptr);
        if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_subtitle; }
        status = avcodec_parameters_copy(out_stream->codecpar, input->streams[stream_index]->codecpar);
        if (status < 0) goto cleanup_subtitle;
        out_stream->codecpar->codec_tag = 0;
        out_stream->time_base = input->streams[stream_index]->time_base;
    }
    av_dict_copy(&output->metadata, input->metadata, 0);
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_subtitle;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_subtitle;
    packet = av_packet_alloc();
    if (packet == nullptr) { status = AVERROR(ENOMEM); goto cleanup_subtitle; }
    {
        uint64_t written = 0;
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            if (packet->stream_index != stream_index) {
                av_packet_unref(packet);
                continue;
            }
            const int64_t packet_timestamp = packet->pts != AV_NOPTS_VALUE
                ? packet->pts : packet->dts;
            if (input->duration > 0 && packet_timestamp != AV_NOPTS_VALUE) {
                const AVStream* subtitle_stream = input->streams[stream_index];
                const int64_t origin = subtitle_stream->start_time == AV_NOPTS_VALUE
                    ? 0 : subtitle_stream->start_time;
                const int64_t elapsed_us = av_rescale_q(packet_timestamp - origin,
                    subtitle_stream->time_base, AV_TIME_BASE_Q);
                updateJobProgress(job, 0.05 + 0.9 *
                    static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
            }
            av_packet_rescale_ts(packet, input->streams[stream_index]->time_base,
                                 output->streams[0]->time_base);
            packet->stream_index = 0;
            packet->pos = -1;
            status = av_interleaved_write_frame(output, packet);
            av_packet_unref(packet);
            if (status < 0) break;
            ++written;
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0 && written == 0) status = AVERROR_INVALIDDATA;
    }
    if (status >= 0) status = av_write_trailer(output);
cleanup_subtitle:
    if (packet != nullptr) av_packet_free(&packet);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (input != nullptr) avformat_close_input(&input);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}


bool compatibleStream(const AVCodecParameters* a, const AVCodecParameters* b) {
    if (a->codec_type != b->codec_type || a->codec_id != b->codec_id ||
        a->profile != b->profile || a->level != b->level ||
        a->format != b->format || a->width != b->width || a->height != b->height ||
        a->sample_rate != b->sample_rate || a->bits_per_raw_sample != b->bits_per_raw_sample ||
        a->extradata_size != b->extradata_size) return false;
    if (a->codec_type == AVMEDIA_TYPE_AUDIO &&
        av_channel_layout_compare(&a->ch_layout, &b->ch_layout) != 0) return false;
    if (a->extradata_size > 0 &&
        std::memcmp(a->extradata, b->extradata, static_cast<size_t>(a->extradata_size)) != 0) return false;
    return true;
}
int concatenateInputs(const std::vector<std::string>& input_paths, const std::string& output_path,
                      const std::shared_ptr<JobState>& job) {
    if (input_paths.size() < 2) return AVERROR(EINVAL);
    AVFormatContext* output = nullptr;
    AVPacket* packet = av_packet_alloc();
    if (packet == nullptr) return AVERROR(ENOMEM);
    int status = 0;
    int stream_count = -1;
    std::vector<int> stream_map;
    int64_t global_offset_us = 0;
    uint64_t packets_written = 0;
    for (size_t input_index = 0; input_index < input_paths.size(); ++input_index) {
        const std::string& path = input_paths[input_index];
        updateJobProgress(job, 0.05 + 0.9 *
            static_cast<double>(input_index) / static_cast<double>(input_paths.size()));
        if (interruptJob(job.get())) { status = AVERROR_EXIT; break; }
        AVFormatContext* input = avformat_alloc_context();
        if (input == nullptr) { status = AVERROR(ENOMEM); break; }
        input->interrupt_callback.callback = interruptJob;
        input->interrupt_callback.opaque = job.get();
        status = avformat_open_input(&input, path.c_str(), nullptr, nullptr);
        if (status >= 0) status = avformat_find_stream_info(input, nullptr);
        if (status < 0) {
            if (input != nullptr) avformat_close_input(&input);
            break;
        }
        if (stream_count < 0) {
            stream_count = static_cast<int>(input->nb_streams);
            status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
            if (status < 0 || output == nullptr) {
                if (status >= 0) status = AVERROR(EINVAL);
                avformat_close_input(&input);
                break;
            }
            stream_map.assign(input->nb_streams, -1);
            for (unsigned int i = 0; i < input->nb_streams; ++i) {
                AVStream* in_stream = input->streams[i];
                if (in_stream->codecpar->codec_type != AVMEDIA_TYPE_VIDEO &&
                    in_stream->codecpar->codec_type != AVMEDIA_TYPE_AUDIO &&
                    in_stream->codecpar->codec_type != AVMEDIA_TYPE_SUBTITLE) continue;
                AVStream* out_stream = avformat_new_stream(output, nullptr);
                if (out_stream == nullptr) { status = AVERROR(ENOMEM); break; }
                status = avcodec_parameters_copy(out_stream->codecpar, in_stream->codecpar);
                if (status < 0) break;
                out_stream->codecpar->codec_tag = 0;
                out_stream->time_base = in_stream->time_base;
                stream_map[i] = out_stream->index;
            }
            if (status >= 0 && !(output->oformat->flags & AVFMT_NOFILE))
                status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
            if (status >= 0) status = avformat_write_header(output, nullptr);
        } else {
            if (static_cast<int>(input->nb_streams) != stream_count) status = AVERROR_INVALIDDATA;
            for (int i = 0; status >= 0 && i < stream_count; ++i) {
                if (stream_map[static_cast<size_t>(i)] < 0) continue;
                if (!compatibleStream(input->streams[i]->codecpar,
                                      output->streams[stream_map[static_cast<size_t>(i)]]->codecpar))
                    status = AVERROR_INVALIDDATA;
            }
        }
        if (status >= 0) {
            int64_t input_origin_us = input->start_time == AV_NOPTS_VALUE ? 0 : input->start_time;
            int64_t file_duration_us = input->duration == AV_NOPTS_VALUE ? 0 : input->duration;
            while (!interruptJob(job.get())) {
                status = av_read_frame(input, packet);
                if (status == AVERROR_EOF) { status = 0; break; }
                if (status < 0) break;
                const int index = packet->stream_index;
                if (index < 0 || static_cast<size_t>(index) >= stream_map.size() ||
                    stream_map[static_cast<size_t>(index)] < 0) {
                    av_packet_unref(packet);
                    continue;
                }
                AVStream* in_stream = input->streams[index];
                AVStream* out_stream = output->streams[stream_map[static_cast<size_t>(index)]];
                const int64_t stream_origin = in_stream->start_time == AV_NOPTS_VALUE ? 0 : in_stream->start_time;
                if (packet->pts != AV_NOPTS_VALUE) {
                    const int64_t pts_us = av_rescale_q(packet->pts - stream_origin, in_stream->time_base, AV_TIME_BASE_Q) + global_offset_us;
                    packet->pts = av_rescale_q(pts_us, AV_TIME_BASE_Q, out_stream->time_base);
                }
                if (packet->dts != AV_NOPTS_VALUE) {
                    const int64_t dts_us = av_rescale_q(packet->dts - stream_origin, in_stream->time_base, AV_TIME_BASE_Q) + global_offset_us;
                    packet->dts = av_rescale_q(dts_us, AV_TIME_BASE_Q, out_stream->time_base);
                }
                if (packet->duration > 0) {
                    const int64_t duration_us = av_rescale_q(packet->duration, in_stream->time_base, AV_TIME_BASE_Q);
                    packet->duration = av_rescale_q(duration_us, AV_TIME_BASE_Q, out_stream->time_base);
                }
                packet->stream_index = out_stream->index;
                packet->pos = -1;
                status = av_interleaved_write_frame(output, packet);
                av_packet_unref(packet);
                if (status < 0) break;
                ++packets_written;
            }
            if (interruptJob(job.get())) status = AVERROR_EXIT;
            if (file_duration_us <= 0) {
                for (unsigned int i = 0; i < input->nb_streams; ++i) {
                    AVStream* stream = input->streams[i];
                    if (stream->duration != AV_NOPTS_VALUE) {
                        const int64_t end_us = av_rescale_q(stream->start_time == AV_NOPTS_VALUE ? stream->duration : stream->start_time + stream->duration,
                                                           stream->time_base, AV_TIME_BASE_Q);
                        file_duration_us = std::max(file_duration_us, end_us - input_origin_us);
                    }
                }
            }
            if (file_duration_us <= 0 && status >= 0) status = AVERROR_INVALIDDATA;
            if (status >= 0) global_offset_us += file_duration_us;
        }
        avformat_close_input(&input);
        if (status < 0) break;
        updateJobProgress(job, 0.05 + 0.9 *
            static_cast<double>(input_index + 1) / static_cast<double>(input_paths.size()));
    }
    if (status >= 0 && packets_written == 0) status = AVERROR_INVALIDDATA;
    if (status >= 0 && output != nullptr) status = av_write_trailer(output);
    if (packet != nullptr) av_packet_free(&packet);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}


int extractAudioPcm(const std::string& input_path, const std::string& output_path,
                    int sample_rate, int channels, bool raw_pcm,
                    const std::shared_ptr<JobState>& job) {
    if (sample_rate != 0 && (sample_rate < 8000 || sample_rate > 192000)) return AVERROR(EINVAL);
    if (channels != 0 && (channels < 1 || channels > 8)) return AVERROR(EINVAL);
    AVFormatContext* input = nullptr;
    AVFormatContext* output = nullptr;
    AVCodecContext* decoder = nullptr;
    AVCodecContext* encoder = nullptr;
    SwrContext* resampler = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded_packet = nullptr;
    AVFrame* decoded_frame = nullptr;
    AVFrame* converted_frame = nullptr;
    int audio_index = -1;
    input = avformat_alloc_context();
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    int status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    if (status < 0) goto cleanup_audio;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_audio;
    audio_index = av_find_best_stream(input, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
    if (audio_index < 0) { status = audio_index; goto cleanup_audio; }
    {
        const AVCodec* codec = avcodec_find_decoder(input->streams[audio_index]->codecpar->codec_id);
        if (codec == nullptr) { status = AVERROR_DECODER_NOT_FOUND; goto cleanup_audio; }
        decoder = avcodec_alloc_context3(codec);
        if (decoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_audio; }
        status = avcodec_parameters_to_context(decoder, input->streams[audio_index]->codecpar);
        if (status < 0) goto cleanup_audio;
        status = avcodec_open2(decoder, codec, nullptr);
        if (status < 0) goto cleanup_audio;
    }
    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_PCM_S16LE);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_audio; }
        encoder = avcodec_alloc_context3(codec);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_audio; }
        encoder->sample_rate = sample_rate > 0 ? sample_rate : decoder->sample_rate;
        if (encoder->sample_rate < 8000 || encoder->sample_rate > 192000) { status = AVERROR(EINVAL); goto cleanup_audio; }
        encoder->sample_fmt = AV_SAMPLE_FMT_S16;
        encoder->time_base = AVRational{1, encoder->sample_rate};
        if (channels > 0) av_channel_layout_default(&encoder->ch_layout, channels);
        else if (decoder->ch_layout.nb_channels > 0)
            status = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout);
        else {
            av_channel_layout_default(&decoder->ch_layout, 2);
            status = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout);
        }
        if (status < 0) goto cleanup_audio;
        status = avcodec_open2(encoder, codec, nullptr);
        if (status < 0) goto cleanup_audio;
    }
    status = avformat_alloc_output_context2(&output, nullptr, raw_pcm ? "s16le" : nullptr, output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_audio;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();
    av_dict_copy(&output->metadata, input->metadata, 0);
    {
        AVStream* out_stream = avformat_new_stream(output, nullptr);
        if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_audio; }
        status = avcodec_parameters_from_context(out_stream->codecpar, encoder);
        if (status < 0) goto cleanup_audio;
        out_stream->time_base = encoder->time_base;
    }
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_audio;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_audio;
    status = swr_alloc_set_opts2(&resampler, &encoder->ch_layout, encoder->sample_fmt,
                                 encoder->sample_rate, &decoder->ch_layout,
                                 decoder->sample_fmt, decoder->sample_rate, 0, nullptr);
    if (status < 0 || resampler == nullptr) {
        if (status >= 0) status = AVERROR(ENOMEM);
        goto cleanup_audio;
    }
    status = swr_init(resampler);
    if (status < 0) goto cleanup_audio;
    packet = av_packet_alloc();
    encoded_packet = av_packet_alloc();
    decoded_frame = av_frame_alloc();
    converted_frame = av_frame_alloc();
    if (packet == nullptr || encoded_packet == nullptr || decoded_frame == nullptr || converted_frame == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_audio;
    }
    {
        auto drain_encoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_packet(encoder, encoded_packet);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded_packet, encoder->time_base, output->streams[0]->time_base);
                encoded_packet->stream_index = 0;
                ret = av_interleaved_write_frame(output, encoded_packet);
                av_packet_unref(encoded_packet);
                if (ret < 0) return ret;
            }
        };
        int64_t next_pts = 0;
        auto convert_and_encode = [&](AVFrame* source_frame) -> int {
            const int output_samples = av_rescale_rnd(
                swr_get_delay(resampler, decoder->sample_rate) + source_frame->nb_samples,
                encoder->sample_rate, decoder->sample_rate, AV_ROUND_UP);
            av_frame_unref(converted_frame);
            converted_frame->format = encoder->sample_fmt;
            converted_frame->sample_rate = encoder->sample_rate;
            converted_frame->nb_samples = output_samples;
            int ret = av_channel_layout_copy(&converted_frame->ch_layout, &encoder->ch_layout);
            if (ret < 0) return ret;
            ret = av_frame_get_buffer(converted_frame, 0);
            if (ret < 0) return ret;
            ret = swr_convert(resampler, converted_frame->data, output_samples,
                              const_cast<const uint8_t**>(source_frame->extended_data),
                              source_frame->nb_samples);
            if (ret < 0) return ret;
            converted_frame->nb_samples = ret;
            converted_frame->pts = next_pts;
            next_pts += ret;
            if (input->duration > 0) {
                const int64_t elapsed_us = av_rescale_q(next_pts,
                    AVRational{1, encoder->sample_rate}, AV_TIME_BASE_Q);
                updateJobProgress(job, 0.05 + 0.9 *
                    static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
            }
            if (ret == 0) return 0;
            ret = avcodec_send_frame(encoder, converted_frame);
            if (ret < 0) return ret;
            return drain_encoder();
        };
        auto drain_decoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_frame(decoder, decoded_frame);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                ret = convert_and_encode(decoded_frame);
                av_frame_unref(decoded_frame);
                if (ret < 0) return ret;
            }
        };
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            if (packet->stream_index == audio_index) {
                status = avcodec_send_packet(decoder, packet);
                av_packet_unref(packet);
                if (status >= 0) status = drain_decoder();
                if (status < 0) break;
            } else {
                av_packet_unref(packet);
            }
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_packet(decoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_decoder();
        }
        if (status >= 0) {
            while (swr_get_delay(resampler, decoder->sample_rate) > 0) {
                const int pending = swr_get_out_samples(resampler, 0);
                if (pending <= 0) break;
                av_frame_unref(converted_frame);
                converted_frame->format = encoder->sample_fmt;
                converted_frame->sample_rate = encoder->sample_rate;
                converted_frame->nb_samples = pending;
                status = av_channel_layout_copy(&converted_frame->ch_layout, &encoder->ch_layout);
                if (status < 0) break;
                status = av_frame_get_buffer(converted_frame, 0);
                if (status < 0) break;
                const int samples = swr_convert(resampler, converted_frame->data, pending, nullptr, 0);
                if (samples < 0) { status = samples; break; }
                if (samples == 0) break;
                converted_frame->nb_samples = samples;
                converted_frame->pts = next_pts;
                next_pts += samples;
                status = avcodec_send_frame(encoder, converted_frame);
                if (status < 0) break;
                status = drain_encoder();
                if (status < 0) break;
            }
        }
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0) status = av_write_trailer(output);
cleanup_audio:
    if (packet != nullptr) av_packet_free(&packet);
    if (encoded_packet != nullptr) av_packet_free(&encoded_packet);
    if (decoded_frame != nullptr) av_frame_free(&decoded_frame);
    if (converted_frame != nullptr) av_frame_free(&converted_frame);
    if (resampler != nullptr) swr_free(&resampler);
    if (decoder != nullptr) avcodec_free_context(&decoder);
    if (encoder != nullptr) avcodec_free_context(&encoder);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (input != nullptr) avformat_close_input(&input);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}


int encodePcm16leToM4a(const std::string& input_path, const std::string& output_path,
                    int sample_rate, int channels, int bitrate,
                    const std::shared_ptr<JobState>& job) {
    if (sample_rate < 8000 || sample_rate > 192000) return AVERROR(EINVAL);
    if (channels < 1 || channels > 8) return AVERROR(EINVAL);
    AVFormatContext* input = nullptr;
    AVFormatContext* output = nullptr;
    AVCodecContext* decoder = nullptr;
    AVCodecContext* encoder = nullptr;
    SwrContext* resampler = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded_packet = nullptr;
    AVFrame* decoded_frame = nullptr;
    AVFrame* converted_frame = nullptr;
    AVFrame* chunk_frame = nullptr;
    int audio_index = -1;
    AVDictionary* input_options = nullptr;
    const AVInputFormat* raw_input_format = av_find_input_format("s16le");
    if (raw_input_format == nullptr) return AVERROR_DEMUXER_NOT_FOUND;
    input = avformat_alloc_context();
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    av_dict_set_int(&input_options, "sample_rate", sample_rate, 0);
    av_dict_set_int(&input_options, "channels", channels, 0);
    int status = avformat_open_input(&input, input_path.c_str(), raw_input_format, &input_options);
    av_dict_free(&input_options);
    if (status < 0) goto cleanup_pcm_m4a;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_pcm_m4a;
    audio_index = av_find_best_stream(input, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
    if (audio_index < 0) { status = audio_index; goto cleanup_pcm_m4a; }
    {
        const AVCodec* codec = avcodec_find_decoder(input->streams[audio_index]->codecpar->codec_id);
        if (codec == nullptr) { status = AVERROR_DECODER_NOT_FOUND; goto cleanup_pcm_m4a; }
        decoder = avcodec_alloc_context3(codec);
        if (decoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_pcm_m4a; }
        status = avcodec_parameters_to_context(decoder, input->streams[audio_index]->codecpar);
        if (status < 0) goto cleanup_pcm_m4a;
        status = avcodec_open2(decoder, codec, nullptr);
        if (status < 0) goto cleanup_pcm_m4a;
    }
    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_AAC);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_pcm_m4a; }
        encoder = avcodec_alloc_context3(codec);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_pcm_m4a; }
        encoder->sample_rate = sample_rate > 0 ? sample_rate : decoder->sample_rate;
        if (encoder->sample_rate < 8000 || encoder->sample_rate > 192000) { status = AVERROR(EINVAL); goto cleanup_pcm_m4a; }
        // FFmpeg 8+ keeps encoder format capabilities out of AVCodec's public struct.
        // The native AAC encoder used by this runtime accepts planar float PCM.
        encoder->sample_fmt = AV_SAMPLE_FMT_FLTP;
        encoder->bit_rate = bitrate > 0 ? bitrate : 128000;
        encoder->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
        encoder->time_base = AVRational{1, encoder->sample_rate};
        if (channels > 0) av_channel_layout_default(&encoder->ch_layout, channels);
        else if (decoder->ch_layout.nb_channels > 0)
            status = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout);
        else {
            av_channel_layout_default(&decoder->ch_layout, 2);
            status = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout);
        }
        if (status < 0) goto cleanup_pcm_m4a;
        status = avcodec_open2(encoder, codec, nullptr);
        if (status < 0) goto cleanup_pcm_m4a;
    }
    status = avformat_alloc_output_context2(&output, nullptr, "ipod", output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_pcm_m4a;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();

    {
        AVStream* out_stream = avformat_new_stream(output, nullptr);
        if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_pcm_m4a; }
        status = avcodec_parameters_from_context(out_stream->codecpar, encoder);
        if (status < 0) goto cleanup_pcm_m4a;
        out_stream->time_base = encoder->time_base;
    }
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_pcm_m4a;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_pcm_m4a;
    status = swr_alloc_set_opts2(&resampler, &encoder->ch_layout, encoder->sample_fmt,
                                 encoder->sample_rate, &decoder->ch_layout,
                                 decoder->sample_fmt, decoder->sample_rate, 0, nullptr);
    if (status < 0 || resampler == nullptr) {
        if (status >= 0) status = AVERROR(ENOMEM);
        goto cleanup_pcm_m4a;
    }
    status = swr_init(resampler);
    if (status < 0) goto cleanup_pcm_m4a;
    packet = av_packet_alloc();
    encoded_packet = av_packet_alloc();
    decoded_frame = av_frame_alloc();
    converted_frame = av_frame_alloc();
    chunk_frame = av_frame_alloc();
    if (packet == nullptr || encoded_packet == nullptr || decoded_frame == nullptr || converted_frame == nullptr || chunk_frame == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_pcm_m4a;
    }
    {
        auto drain_encoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_packet(encoder, encoded_packet);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded_packet, encoder->time_base, output->streams[0]->time_base);
                encoded_packet->stream_index = 0;
                ret = av_interleaved_write_frame(output, encoded_packet);
                av_packet_unref(encoded_packet);
                if (ret < 0) return ret;
            }
        };
        int64_t next_pts = 0;
        auto send_converted = [&](int samples) -> int {
            const int frame_limit = encoder->frame_size > 0 ? encoder->frame_size : samples;
            for (int offset = 0; offset < samples; offset += frame_limit) {
                const int count = std::min(frame_limit, samples - offset);
                av_frame_unref(chunk_frame);
                chunk_frame->format = encoder->sample_fmt;
                chunk_frame->sample_rate = encoder->sample_rate;
                chunk_frame->nb_samples = count;
                int ret = av_channel_layout_copy(&chunk_frame->ch_layout, &encoder->ch_layout);
                if (ret < 0) return ret;
                ret = av_frame_get_buffer(chunk_frame, 0);
                if (ret < 0) return ret;
                ret = av_samples_copy(chunk_frame->extended_data, converted_frame->extended_data,
                                      0, offset, count, encoder->ch_layout.nb_channels,
                                      encoder->sample_fmt);
                if (ret < 0) return ret;
                chunk_frame->pts = next_pts;
                next_pts += count;
                if (input->duration > 0) {
                    const int64_t elapsed_us = av_rescale_q(next_pts,
                        AVRational{1, encoder->sample_rate}, AV_TIME_BASE_Q);
                    updateJobProgress(job, 0.05 + 0.9 *
                        static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
                }
                ret = avcodec_send_frame(encoder, chunk_frame);
                if (ret < 0) return ret;
                ret = drain_encoder();
                if (ret < 0) return ret;
            }
            return 0;
        };
        auto convert_and_encode = [&](AVFrame* source_frame) -> int {
            const int output_samples = av_rescale_rnd(
                swr_get_delay(resampler, decoder->sample_rate) + source_frame->nb_samples,
                encoder->sample_rate, decoder->sample_rate, AV_ROUND_UP);
            av_frame_unref(converted_frame);
            converted_frame->format = encoder->sample_fmt;
            converted_frame->sample_rate = encoder->sample_rate;
            converted_frame->nb_samples = output_samples;
            int ret = av_channel_layout_copy(&converted_frame->ch_layout, &encoder->ch_layout);
            if (ret < 0) return ret;
            ret = av_frame_get_buffer(converted_frame, 0);
            if (ret < 0) return ret;
            ret = swr_convert(resampler, converted_frame->data, output_samples,
                              const_cast<const uint8_t**>(source_frame->extended_data),
                              source_frame->nb_samples);
            if (ret < 0) return ret;
            converted_frame->nb_samples = ret;
            if (ret == 0) return 0;
            return send_converted(ret);
        };
        auto drain_decoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_frame(decoder, decoded_frame);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                ret = convert_and_encode(decoded_frame);
                av_frame_unref(decoded_frame);
                if (ret < 0) return ret;
            }
        };
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            if (packet->stream_index == audio_index) {
                status = avcodec_send_packet(decoder, packet);
                av_packet_unref(packet);
                if (status >= 0) status = drain_decoder();
                if (status < 0) break;
            } else {
                av_packet_unref(packet);
            }
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_packet(decoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_decoder();
        }
        if (status >= 0) {
            while (swr_get_delay(resampler, decoder->sample_rate) > 0) {
                const int pending = swr_get_out_samples(resampler, 0);
                if (pending <= 0) break;
                av_frame_unref(converted_frame);
                converted_frame->format = encoder->sample_fmt;
                converted_frame->sample_rate = encoder->sample_rate;
                converted_frame->nb_samples = pending;
                status = av_channel_layout_copy(&converted_frame->ch_layout, &encoder->ch_layout);
                if (status < 0) break;
                status = av_frame_get_buffer(converted_frame, 0);
                if (status < 0) break;
                const int samples = swr_convert(resampler, converted_frame->data, pending, nullptr, 0);
                if (samples < 0) { status = samples; break; }
                if (samples == 0) break;
                converted_frame->nb_samples = samples;
                status = send_converted(samples);
                if (status < 0) break;
            }
        }
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0) status = av_write_trailer(output);
cleanup_pcm_m4a:
    if (packet != nullptr) av_packet_free(&packet);
    if (encoded_packet != nullptr) av_packet_free(&encoded_packet);
    if (decoded_frame != nullptr) av_frame_free(&decoded_frame);
    if (converted_frame != nullptr) av_frame_free(&converted_frame);
    if (chunk_frame != nullptr) av_frame_free(&chunk_frame);
    if (resampler != nullptr) swr_free(&resampler);
    if (decoder != nullptr) avcodec_free_context(&decoder);
    if (encoder != nullptr) avcodec_free_context(&encoder);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    av_dict_free(&input_options);
    if (input != nullptr) avformat_close_input(&input);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}



int transcodeVideo(const std::string& input_path, const std::string& output_path,
                   int target_height, int target_fps, const std::shared_ptr<JobState>& job) {
    if (target_height < 0 || target_height > 2160 || (target_height > 0 && target_height < 144) ||
        target_fps < 1 || target_fps > 120) return AVERROR(EINVAL);
    AVFormatContext* input = nullptr;
    AVFormatContext* output = nullptr;
    AVCodecContext* decoder = nullptr;
    AVCodecContext* encoder = nullptr;
    SwsContext* scaler = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded = nullptr;
    AVFrame* decoded = nullptr;
    AVFrame* scaled = nullptr;
    AVFrame* last_scaled = nullptr;
    int video_index = -1;
    std::vector<int> stream_map;
    int status = 0;
    uint64_t encoded_frames = 0;
    input = avformat_alloc_context();
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    if (status < 0) goto cleanup_transcode;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_transcode;
    video_index = av_find_best_stream(input, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (video_index < 0) { status = video_index; goto cleanup_transcode; }
    {
        const AVCodec* codec = avcodec_find_decoder(input->streams[video_index]->codecpar->codec_id);
        if (codec == nullptr) { status = AVERROR_DECODER_NOT_FOUND; goto cleanup_transcode; }
        decoder = avcodec_alloc_context3(codec);
        if (decoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_transcode; }
        status = avcodec_parameters_to_context(decoder, input->streams[video_index]->codecpar);
        if (status < 0) goto cleanup_transcode;
        status = avcodec_open2(decoder, codec, nullptr);
        if (status < 0) goto cleanup_transcode;
    }
    // Create the muxer before opening the encoder so its global-header
    // requirement can be applied. MP4 stores MPEG-4 VOL configuration in
    // the sample description; opening without GLOBAL_HEADER can leave an
    // incomplete one-byte CSD that Android's MediaCodec cannot initialize.
    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_transcode;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();
    av_dict_copy(&output->metadata, input->metadata, 0);
    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_MPEG4);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_transcode; }
        encoder = avcodec_alloc_context3(codec);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_transcode; }
        int height = target_height > 0 ? std::max(144, std::min(2160, target_height)) : decoder->height;
        height = std::max(2, (height / 2) * 2);
        int width = (decoder->width * height / std::max(1, decoder->height) / 2) * 2;
        encoder->width = std::max(2, width);
        encoder->height = height;
        encoder->pix_fmt = AV_PIX_FMT_YUV420P;
        encoder->time_base = AVRational{1, target_fps};
        encoder->framerate = AVRational{target_fps, 1};
        encoder->bit_rate = 12000000;
        encoder->gop_size = target_fps * 2;
        encoder->max_b_frames = 0;
        if (output->oformat->flags & AVFMT_GLOBALHEADER) {
            encoder->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
        }
        status = avcodec_open2(encoder, codec, nullptr);
        if (status < 0) goto cleanup_transcode;
    }
    stream_map.assign(input->nb_streams, -1);
    for (unsigned int i = 0; i < input->nb_streams; ++i) {
        AVStream* in_stream = input->streams[i];
        if (static_cast<int>(i) != video_index &&
            in_stream->codecpar->codec_type != AVMEDIA_TYPE_AUDIO) continue;
        AVStream* out_stream = avformat_new_stream(output, nullptr);
        if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_transcode; }
        if (static_cast<int>(i) == video_index) {
            status = avcodec_parameters_from_context(out_stream->codecpar, encoder);
            if (status < 0) goto cleanup_transcode;
            // Let the MP4 muxer select its canonical MPEG-4 Visual sample entry.
            out_stream->codecpar->codec_tag = 0;
            out_stream->time_base = encoder->time_base;
        } else if (in_stream->codecpar->codec_type == AVMEDIA_TYPE_AUDIO) {
            status = avcodec_parameters_copy(out_stream->codecpar, in_stream->codecpar);
            if (status < 0) goto cleanup_transcode;
            out_stream->codecpar->codec_tag = 0;
            out_stream->time_base = in_stream->time_base;
        } else {
            avformat_free_context(output);
            output = nullptr;
            status = AVERROR(EINVAL);
            goto cleanup_transcode;
        }
        stream_map[i] = out_stream->index;
    }
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_transcode;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_transcode;
    scaler = sws_getContext(decoder->width, decoder->height, decoder->pix_fmt,
                            encoder->width, encoder->height, encoder->pix_fmt,
                            SWS_BICUBIC, nullptr, nullptr, nullptr);
    if (scaler == nullptr) { status = AVERROR(ENOMEM); goto cleanup_transcode; }
    packet = av_packet_alloc();
    encoded = av_packet_alloc();
    decoded = av_frame_alloc();
    scaled = av_frame_alloc();
    if (packet == nullptr || encoded == nullptr || decoded == nullptr || scaled == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_transcode;
    }
    scaled->format = encoder->pix_fmt;
    scaled->width = encoder->width;
    scaled->height = encoder->height;
    status = av_frame_get_buffer(scaled, 32);
    if (status < 0) goto cleanup_transcode;
    {
        int64_t last_pts = AV_NOPTS_VALUE;
        auto drain_encoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_packet(encoder, encoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded, encoder->time_base, output->streams[stream_map[video_index]]->time_base);
                encoded->stream_index = stream_map[video_index];
                ret = av_interleaved_write_frame(output, encoded);
                av_packet_unref(encoded);
                if (ret < 0) return ret;
            }
        };
        auto encode_scaled = [&](AVFrame* frame) -> int {
            int ret = avcodec_send_frame(encoder, frame);
            if (ret < 0) return ret;
            ret = drain_encoder();
            if (ret >= 0) ++encoded_frames;
            return ret;
        };
        auto process_decoded = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_frame(decoder, decoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                ret = av_frame_make_writable(scaled);
                if (ret < 0) { av_frame_unref(decoded); return ret; }
                sws_scale(scaler, decoded->data, decoded->linesize, 0, decoder->height,
                          scaled->data, scaled->linesize);
                const int64_t source_pts = decoded->best_effort_timestamp != AV_NOPTS_VALUE
                    ? decoded->best_effort_timestamp : decoded->pts;
                int64_t target_pts = last_pts == AV_NOPTS_VALUE ? 0 : last_pts + 1;
                if (source_pts != AV_NOPTS_VALUE) {
                    const int64_t origin = input->streams[video_index]->start_time == AV_NOPTS_VALUE
                        ? 0 : input->streams[video_index]->start_time;
                    target_pts = av_rescale_q(source_pts - origin,
                                              input->streams[video_index]->time_base, encoder->time_base);
                    if (input->duration > 0) {
                        const int64_t elapsed_us = av_rescale_q(source_pts - origin,
                            input->streams[video_index]->time_base, AV_TIME_BASE_Q);
                        updateJobProgress(job, 0.05 + 0.9 *
                            static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
                    }
                }
                if (last_pts != AV_NOPTS_VALUE && target_pts <= last_pts) {
                    av_frame_unref(decoded);
                    continue;
                }
                if (last_pts != AV_NOPTS_VALUE && target_pts - last_pts > 1 && last_scaled != nullptr) {
                    while (target_pts - last_pts > 1) {
                        AVFrame* duplicate = av_frame_clone(last_scaled);
                        if (duplicate == nullptr) { av_frame_unref(decoded); return AVERROR(ENOMEM); }
                        duplicate->pts = last_pts + 1;
                        ret = encode_scaled(duplicate);
                        av_frame_free(&duplicate);
                        if (ret < 0) { av_frame_unref(decoded); return ret; }
                        ++last_pts;
                    }
                }
                scaled->pts = target_pts;
                ret = encode_scaled(scaled);
                if (ret < 0) { av_frame_unref(decoded); return ret; }
                last_pts = target_pts;
                if (last_scaled == nullptr) last_scaled = av_frame_clone(scaled);
                else {
                    av_frame_unref(last_scaled);
                    av_frame_ref(last_scaled, scaled);
                }
                av_frame_unref(decoded);
                if (ret < 0) return ret;
            }
        };
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            if (packet->stream_index == video_index) {
                status = avcodec_send_packet(decoder, packet);
                av_packet_unref(packet);
                if (status >= 0) status = process_decoded();
                if (status < 0) break;
            } else if (packet->stream_index >= 0 &&
                       static_cast<size_t>(packet->stream_index) < stream_map.size() &&
                       stream_map[static_cast<size_t>(packet->stream_index)] >= 0) {
                AVStream* in_stream = input->streams[packet->stream_index];
                AVStream* out_stream = output->streams[stream_map[packet->stream_index]];
                av_packet_rescale_ts(packet, in_stream->time_base, out_stream->time_base);
                packet->stream_index = out_stream->index;
                packet->pos = -1;
                status = av_interleaved_write_frame(output, packet);
                av_packet_unref(packet);
                if (status < 0) break;
            } else {
                av_packet_unref(packet);
            }
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_packet(decoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = process_decoded();
        }
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0 && encoded_frames == 0) status = AVERROR_INVALIDDATA;
    if (status >= 0) status = av_write_trailer(output);
cleanup_transcode:
    if (packet != nullptr) av_packet_free(&packet);
    if (encoded != nullptr) av_packet_free(&encoded);
    if (decoded != nullptr) av_frame_free(&decoded);
    if (scaled != nullptr) av_frame_free(&scaled);
    if (last_scaled != nullptr) av_frame_free(&last_scaled);
    if (scaler != nullptr) sws_freeContext(scaler);
    if (decoder != nullptr) avcodec_free_context(&decoder);
    if (encoder != nullptr) avcodec_free_context(&encoder);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (input != nullptr) avformat_close_input(&input);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}



int encodeImageSequenceNative(const std::vector<std::string>& frame_paths,
                              const std::vector<int64_t>& frame_times_ms,
                              int width, int height, int frame_rate,
                              const std::string& audio_path,
                              int64_t audio_offset_ms, int64_t audio_duration_ms,
                              const std::string& output_path,
                              const std::shared_ptr<JobState>& job) {
    if (frame_paths.empty() || frame_paths.size() != frame_times_ms.size() ||
        width <= 0 || height <= 0 || width > 8192 || height > 8192 ||
        frame_rate < 1 || frame_rate > 120 || audio_offset_ms < 0 ||
        audio_duration_ms < -1) return AVERROR(EINVAL);

    AVFormatContext* output = nullptr;
    AVFormatContext* audio_input = nullptr;
    AVCodecContext* encoder = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded = nullptr;
    AVFrame* converted = nullptr;
    SwsContext* scaler = nullptr;
    int audio_index = -1;
    int audio_out_index = -1;
    int status = 0;
    int64_t last_pts = AV_NOPTS_VALUE;
    uint64_t encoded_count = 0;
    int64_t video_duration_ms = 0;

    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_image_sequence;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();

    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_MPEG4);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_image_sequence; }
        encoder = avcodec_alloc_context3(codec);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_image_sequence; }
        encoder->width = width;
        encoder->height = height;
        encoder->pix_fmt = AV_PIX_FMT_YUV420P;
        encoder->time_base = AVRational{1, frame_rate};
        encoder->framerate = AVRational{frame_rate, 1};
        encoder->bit_rate = std::max<int64_t>(2'000'000, static_cast<int64_t>(width) * height * frame_rate / 3);
        encoder->gop_size = frame_rate * 2;
        encoder->max_b_frames = 0;
        if (output->oformat->flags & AVFMT_GLOBALHEADER) encoder->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
        status = avcodec_open2(encoder, codec, nullptr);
        if (status < 0) goto cleanup_image_sequence;
    }
    {
        AVStream* video_stream = avformat_new_stream(output, nullptr);
        if (video_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_image_sequence; }
        status = avcodec_parameters_from_context(video_stream->codecpar, encoder);
        if (status < 0) goto cleanup_image_sequence;
        video_stream->time_base = encoder->time_base;
    }

    for (size_t i = 0; i < frame_times_ms.size(); ++i) {
        if (frame_times_ms[i] < 0 || (i > 0 && frame_times_ms[i] <= frame_times_ms[i - 1])) {
            status = AVERROR(EINVAL);
            goto cleanup_image_sequence;
        }
        video_duration_ms = std::max<int64_t>(video_duration_ms, frame_times_ms[i] + static_cast<int64_t>(1000 / frame_rate));
    }
    if (!audio_path.empty()) {
        status = avformat_open_input(&audio_input, audio_path.c_str(), nullptr, nullptr);
        if (status < 0) goto cleanup_image_sequence;
        audio_input->interrupt_callback.callback = interruptJob;
        audio_input->interrupt_callback.opaque = job.get();
        status = avformat_find_stream_info(audio_input, nullptr);
        if (status < 0) goto cleanup_image_sequence;
        audio_index = av_find_best_stream(audio_input, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
        if (audio_index < 0) goto cleanup_image_sequence;
        AVStream* audio_out = avformat_new_stream(output, nullptr);
        if (audio_out == nullptr) { status = AVERROR(ENOMEM); goto cleanup_image_sequence; }
        status = avcodec_parameters_copy(audio_out->codecpar, audio_input->streams[audio_index]->codecpar);
        if (status < 0) goto cleanup_image_sequence;
        audio_out->codecpar->codec_tag = 0;
        audio_out->time_base = audio_input->streams[audio_index]->time_base;
        audio_out_index = audio_out->index;
    }
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_image_sequence;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_image_sequence;

    packet = av_packet_alloc();
    encoded = av_packet_alloc();
    converted = av_frame_alloc();
    if (packet == nullptr || encoded == nullptr || converted == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_image_sequence;
    }
    converted->format = encoder->pix_fmt;
    converted->width = encoder->width;
    converted->height = encoder->height;
    status = av_frame_get_buffer(converted, 32);
    if (status < 0) goto cleanup_image_sequence;

    {
        auto drain_encoder = [&]() -> int {
            while (true) {
                int ret = avcodec_receive_packet(encoder, encoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded, encoder->time_base, output->streams[0]->time_base);
                encoded->stream_index = 0;
                ret = av_interleaved_write_frame(output, encoded);
                av_packet_unref(encoded);
                if (ret < 0) return ret;
            }
        };

        for (size_t i = 0; i < frame_paths.size(); ++i) {
            if (interruptJob(job.get())) { status = AVERROR_EXIT; break; }
            AVFormatContext* image_input = nullptr;
            AVCodecContext* image_decoder = nullptr;
            AVPacket* image_packet = nullptr;
            AVFrame* image_frame = nullptr;
            status = avformat_open_input(&image_input, frame_paths[i].c_str(), nullptr, nullptr);
            if (status >= 0) status = avformat_find_stream_info(image_input, nullptr);
            int image_index = status >= 0
                ? av_find_best_stream(image_input, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0)
                : status;
            if (status >= 0 && image_index < 0) status = image_index;
            if (status >= 0) {
                const AVCodec* decoder = avcodec_find_decoder(image_input->streams[image_index]->codecpar->codec_id);
                if (decoder == nullptr) status = AVERROR_DECODER_NOT_FOUND;
                else {
                    image_decoder = avcodec_alloc_context3(decoder);
                    if (image_decoder == nullptr) status = AVERROR(ENOMEM);
                    else status = avcodec_parameters_to_context(image_decoder, image_input->streams[image_index]->codecpar);
                    if (status >= 0) status = avcodec_open2(image_decoder, decoder, nullptr);
                }
            }
            if (status >= 0) {
                image_packet = av_packet_alloc();
                image_frame = av_frame_alloc();
                if (image_packet == nullptr || image_frame == nullptr) status = AVERROR(ENOMEM);
            }
            bool got_frame = false;
            while (status >= 0 && !got_frame && !interruptJob(job.get())) {
                status = av_read_frame(image_input, image_packet);
                if (status == AVERROR_EOF) { status = AVERROR_INVALIDDATA; break; }
                if (status < 0) break;
                if (image_packet->stream_index == image_index) {
                    status = avcodec_send_packet(image_decoder, image_packet);
                    av_packet_unref(image_packet);
                    if (status >= 0) {
                        status = avcodec_receive_frame(image_decoder, image_frame);
                        if (status >= 0) got_frame = true;
                        else if (status == AVERROR(EAGAIN)) status = 0;
                    }
                } else {
                    av_packet_unref(image_packet);
                }
            }
            if (interruptJob(job.get()) && status >= 0) status = AVERROR_EXIT;
            if (status >= 0 && got_frame) {
                scaler = sws_getCachedContext(scaler, image_decoder->width, image_decoder->height,
                    static_cast<AVPixelFormat>(image_decoder->pix_fmt), width, height, encoder->pix_fmt,
                    SWS_BICUBIC, nullptr, nullptr, nullptr);
                if (scaler == nullptr) status = AVERROR(ENOMEM);
                else {
                    status = av_frame_make_writable(converted);
                    if (status >= 0) {
                        sws_scale(scaler, image_frame->data, image_frame->linesize, 0,
                                  image_decoder->height, converted->data, converted->linesize);
                        int64_t pts = av_rescale_q(frame_times_ms[i], AVRational{1, 1000}, encoder->time_base);
                        if (last_pts != AV_NOPTS_VALUE && pts <= last_pts) pts = last_pts + 1;
                        converted->pts = pts;
                        status = avcodec_send_frame(encoder, converted);
                        if (status >= 0) status = drain_encoder();
                        if (status >= 0) { last_pts = pts; ++encoded_count; }
                    }
                }
            }
            if (image_packet != nullptr) av_packet_free(&image_packet);
            if (image_frame != nullptr) av_frame_free(&image_frame);
            if (image_decoder != nullptr) avcodec_free_context(&image_decoder);
            if (image_input != nullptr) avformat_close_input(&image_input);
            if (status < 0) break;
            updateJobProgress(job, 0.05 + 0.8 *
                static_cast<double>(i + 1) / static_cast<double>(frame_paths.size()));
        }
        if (status >= 0 && interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0 && encoded_count == 0) status = AVERROR_INVALIDDATA;

    if (status >= 0 && audio_input != nullptr) {
        const int64_t max_audio_ms = audio_duration_ms >= 0
            ? std::min<int64_t>(audio_duration_ms, std::max<int64_t>(0, video_duration_ms - audio_offset_ms))
            : std::max<int64_t>(0, video_duration_ms - audio_offset_ms);
        const int64_t offset_ts = av_rescale_q(audio_offset_ms, AVRational{1, 1000},
                                               output->streams[audio_out_index]->time_base);
        const int64_t limit_ts = av_rescale_q(max_audio_ms, AVRational{1, 1000},
                                              output->streams[audio_out_index]->time_base);
        while (!interruptJob(job.get())) {
            status = av_read_frame(audio_input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            if (packet->stream_index != audio_index) { av_packet_unref(packet); continue; }
            av_packet_rescale_ts(packet, audio_input->streams[audio_index]->time_base,
                                 output->streams[audio_out_index]->time_base);
            if (packet->pts != AV_NOPTS_VALUE) packet->pts += offset_ts;
            if (packet->dts != AV_NOPTS_VALUE) packet->dts += offset_ts;
            const int64_t packet_time = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
            if (packet_time != AV_NOPTS_VALUE && packet_time >= offset_ts + limit_ts) {
                av_packet_unref(packet);
                break;
            }
            packet->stream_index = audio_out_index;
            packet->pos = -1;
            status = av_interleaved_write_frame(output, packet);
            av_packet_unref(packet);
            if (status < 0) break;
            if (limit_ts > 0 && packet_time != AV_NOPTS_VALUE) {
                updateJobProgress(job, 0.85 + 0.14 *
                    static_cast<double>(packet_time - offset_ts) / static_cast<double>(limit_ts));
            }
        }
    }
    if (interruptJob(job.get())) status = AVERROR_EXIT;
    if (status >= 0) status = av_write_trailer(output);

cleanup_image_sequence:
    if (packet != nullptr) av_packet_free(&packet);
    if (encoded != nullptr) av_packet_free(&encoded);
    if (converted != nullptr) av_frame_free(&converted);
    if (scaler != nullptr) sws_freeContext(scaler);
    if (encoder != nullptr) avcodec_free_context(&encoder);
    if (audio_input != nullptr) avformat_close_input(&audio_input);
    if (output != nullptr && output->oformat != nullptr &&
        !(output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
    if (output != nullptr) avformat_free_context(output);
    if (status < 0) std::remove(output_path.c_str());
    return status;
}



int burnSubtitlesNative(const std::string& input_path, const std::string& subtitle_path,
                        const std::string& output_path, const std::string& fonts_directory,
                        const std::shared_ptr<JobState>& job) {
    if (!directorx::media::isSafeFilterPath(subtitle_path) ||
        !directorx::media::isSafeFilterPath(fonts_directory)) return AVERROR(EINVAL);
    struct stat subtitle_stat {};
    struct stat fonts_stat {};
    if (stat(subtitle_path.c_str(), &subtitle_stat) != 0 || !S_ISREG(subtitle_stat.st_mode) ||
        stat(fonts_directory.c_str(), &fonts_stat) != 0 || !S_ISDIR(fonts_stat.st_mode))
        return AVERROR(ENOENT);

    AVFormatContext* input = avformat_alloc_context();
    AVFormatContext* output = nullptr;
    AVCodecContext* decoder = nullptr;
    AVCodecContext* encoder = nullptr;
    AVFilterGraph* graph = nullptr;
    AVFilterContext* source = nullptr;
    AVFilterContext* subtitle_filter = nullptr;
    AVFilterContext* pixel_format_filter = nullptr;
    AVFilterContext* sink = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded = nullptr;
    AVFrame* decoded = nullptr;
    AVFrame* filtered = nullptr;
    directorx::media::InputFormatPtr input_guard;
    directorx::media::OutputFormatPtr output_guard;
    directorx::media::CodecContextPtr decoder_guard, encoder_guard;
    directorx::media::FilterGraphPtr graph_guard;
    directorx::media::PacketPtr packet_guard, encoded_guard;
    directorx::media::FramePtr decoded_guard, filtered_guard;
    int video_index = -1;
    int output_video_index = -1;
    std::vector<int> stream_map;
    int status = 0;
    uint64_t video_frames = 0;
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    input_guard.reset(input);
    if (status < 0) goto cleanup_burn;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_burn;
    video_index = av_find_best_stream(input, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (video_index < 0) { status = video_index; goto cleanup_burn; }
    {
        const AVCodec* codec = avcodec_find_decoder(input->streams[video_index]->codecpar->codec_id);
        if (codec == nullptr) { status = AVERROR_DECODER_NOT_FOUND; goto cleanup_burn; }
        decoder = avcodec_alloc_context3(codec);
        decoder_guard.reset(decoder);
        if (decoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_burn; }
        status = avcodec_parameters_to_context(decoder, input->streams[video_index]->codecpar);
        decoder->pkt_timebase = input->streams[video_index]->time_base;
        if (status < 0) goto cleanup_burn;
        status = avcodec_open2(decoder, codec, nullptr);
        if (status < 0) goto cleanup_burn;
    }
    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_MPEG4);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_burn; }
        encoder = avcodec_alloc_context3(codec);
        encoder_guard.reset(encoder);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_burn; }
        encoder->width = decoder->width;
        encoder->height = decoder->height;
        encoder->pix_fmt = AV_PIX_FMT_YUV420P;
        AVRational rate = av_guess_frame_rate(input, input->streams[video_index], nullptr);
        if (rate.num <= 0 || rate.den <= 0) rate = AVRational{30, 1};
        encoder->framerate = rate;
        encoder->time_base = av_inv_q(rate);
        encoder->bit_rate = std::max<int64_t>(2'000'000, static_cast<int64_t>(encoder->width) * encoder->height * rate.num / rate.den / 3);
        encoder->gop_size = std::max(1, rate.num * 2 / rate.den);
        encoder->max_b_frames = 0;
    }
    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    output_guard.reset(output);
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_burn;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();
    stream_map.assign(input->nb_streams, -1);
    for (unsigned int i = 0; i < input->nb_streams; ++i) {
        AVStream* in_stream = input->streams[i];
        if (static_cast<int>(i) == video_index) {
            AVStream* out_stream = avformat_new_stream(output, nullptr);
            if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_burn; }
            if (output->oformat->flags & AVFMT_GLOBALHEADER) encoder->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
            status = avcodec_open2(encoder, avcodec_find_encoder(AV_CODEC_ID_MPEG4), nullptr);
            if (status < 0) goto cleanup_burn;
            status = avcodec_parameters_from_context(out_stream->codecpar, encoder);
            if (status < 0) goto cleanup_burn;
            out_stream->time_base = encoder->time_base;
            output_video_index = out_stream->index;
            stream_map[i] = out_stream->index;
        } else if (in_stream->codecpar->codec_type == AVMEDIA_TYPE_AUDIO) {
            AVStream* out_stream = avformat_new_stream(output, nullptr);
            if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_burn; }
            status = avcodec_parameters_copy(out_stream->codecpar, in_stream->codecpar);
            if (status < 0) goto cleanup_burn;
            out_stream->codecpar->codec_tag = 0;
            out_stream->time_base = in_stream->time_base;
            stream_map[i] = out_stream->index;
        }
    }
    av_dict_copy(&output->metadata, input->metadata, 0);
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_burn;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_burn;

    graph = avfilter_graph_alloc();
    graph_guard.reset(graph);
    if (graph == nullptr) { status = AVERROR(ENOMEM); goto cleanup_burn; }
    {
        const AVFilter* buffer_filter = avfilter_get_by_name("buffer");
        const AVFilter* subtitles = avfilter_get_by_name("subtitles");
        const AVFilter* format_filter = avfilter_get_by_name("format");
        const AVFilter* buffersink = avfilter_get_by_name("buffersink");
        if (buffer_filter == nullptr || subtitles == nullptr || format_filter == nullptr || buffersink == nullptr) {
            status = AVERROR_FILTER_NOT_FOUND;
            goto cleanup_burn;
        }
        AVRational sar = decoder->sample_aspect_ratio.num > 0
            ? decoder->sample_aspect_ratio : AVRational{1, 1};
        char args[512];
        std::snprintf(args, sizeof(args),
            "video_size=%dx%d:pix_fmt=%d:time_base=%d/%d:pixel_aspect=%d/%d",
            decoder->width, decoder->height, decoder->pix_fmt,
            input->streams[video_index]->time_base.num, input->streams[video_index]->time_base.den,
            sar.num, sar.den);
        status = avfilter_graph_create_filter(&source, buffer_filter, "in", args, nullptr, graph);
        if (status < 0) goto cleanup_burn;
        std::string subtitle_args = "filename=" + directorx::media::quoteFilterValue(subtitle_path) +
            ":fontsdir=" + directorx::media::quoteFilterValue(fonts_directory);
        status = avfilter_graph_create_filter(&subtitle_filter, subtitles, "burn_subtitles",
                                              subtitle_args.c_str(), nullptr, graph);
        if (status < 0) goto cleanup_burn;
        status = avfilter_graph_create_filter(&pixel_format_filter, format_filter, "output_format", "pix_fmts=yuv420p", nullptr, graph);
        if (status < 0) goto cleanup_burn;
        status = avfilter_graph_create_filter(&sink, buffersink, "out", nullptr, nullptr, graph);
        if (status < 0) goto cleanup_burn;
        status = avfilter_link(source, 0, subtitle_filter, 0);
        if (status >= 0) status = avfilter_link(subtitle_filter, 0, pixel_format_filter, 0);
        if (status >= 0) status = avfilter_link(pixel_format_filter, 0, sink, 0);
        if (status >= 0) status = avfilter_graph_config(graph, nullptr);
        if (status < 0) goto cleanup_burn;
    }
    packet = av_packet_alloc(); packet_guard.reset(packet);
    encoded = av_packet_alloc(); encoded_guard.reset(encoded);
    decoded = av_frame_alloc(); decoded_guard.reset(decoded);
    filtered = av_frame_alloc(); filtered_guard.reset(filtered);
    if (packet == nullptr || encoded == nullptr || decoded == nullptr || filtered == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_burn;
    }
    {
        auto drain_encoder = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = avcodec_receive_packet(encoder, encoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded, encoder->time_base, output->streams[output_video_index]->time_base);
                encoded->stream_index = output_video_index;
                ret = av_interleaved_write_frame(output, encoded);
                av_packet_unref(encoded);
                if (ret < 0) return ret;
            }
        };
        auto drain_sink = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = av_buffersink_get_frame(sink, filtered);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                if (filtered->pts != AV_NOPTS_VALUE) {
                    if (input->duration > 0) {
                        const int64_t elapsed_us = av_rescale_q(filtered->pts,
                            av_buffersink_get_time_base(sink), AV_TIME_BASE_Q);
                        updateJobProgress(job, 0.05 + 0.9 *
                            static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
                    }
                    filtered->pts = av_rescale_q(filtered->pts, av_buffersink_get_time_base(sink), encoder->time_base);
                }
                ret = avcodec_send_frame(encoder, filtered);
                av_frame_unref(filtered);
                if (ret < 0) return ret;
                ret = drain_encoder();
                if (ret < 0) return ret;
                ++video_frames;
            }
        };
        auto drain_decoder = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = avcodec_receive_frame(decoder, decoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                ret = av_buffersrc_add_frame_flags(source, decoded, AV_BUFFERSRC_FLAG_KEEP_REF);
                av_frame_unref(decoded);
                if (ret >= 0) ret = drain_sink();
                if (ret < 0) return ret;
            }
        };
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            const int stream_index = packet->stream_index;
            if (stream_index == video_index) {
                status = avcodec_send_packet(decoder, packet);
                av_packet_unref(packet);
                if (status >= 0) status = drain_decoder();
                if (status < 0) break;
            } else if (stream_index >= 0 && static_cast<unsigned int>(stream_index) < input->nb_streams &&
                       stream_map[stream_index] >= 0) {
                AVStream* in_stream = input->streams[stream_index];
                AVStream* out_stream = output->streams[stream_map[stream_index]];
                packet->stream_index = out_stream->index;
                packet->pos = -1;
                av_packet_rescale_ts(packet, in_stream->time_base, out_stream->time_base);
                status = av_interleaved_write_frame(output, packet);
                av_packet_unref(packet);
                if (status < 0) break;
            } else {
                av_packet_unref(packet);
            }
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_packet(decoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_decoder();
        }
        if (status >= 0) status = av_buffersrc_add_frame_flags(source, nullptr, 0);
        if (status >= 0) status = drain_sink();
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0 && video_frames == 0) status = AVERROR_INVALIDDATA;
    if (status >= 0) status = av_write_trailer(output);
    if (output != nullptr && output->oformat != nullptr &&
        !( output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
cleanup_burn:

    if (status < 0) std::remove(output_path.c_str());
    return status;
}



int normalizeLoudnessNative(const std::string& input_path, const std::string& output_path,
                            double target_lufs, double true_peak_db,
                            const std::shared_ptr<JobState>& job) {
    if (!std::isfinite(target_lufs) || target_lufs < -36.0 || target_lufs > -5.0 ||
        !std::isfinite(true_peak_db) || true_peak_db < -9.0 || true_peak_db > 0.0)
        return AVERROR(EINVAL);
    AVFormatContext* input = avformat_alloc_context();
    AVFormatContext* output = nullptr;
    AVCodecContext* decoder = nullptr;
    AVCodecContext* encoder = nullptr;
    AVFilterGraph* graph = nullptr;
    AVFilterContext* source = nullptr;
    AVFilterContext* loudnorm = nullptr;
    AVFilterContext* audio_format_filter = nullptr;
    AVFilterContext* sink = nullptr;
    AVPacket* packet = nullptr;
    AVPacket* encoded = nullptr;
    AVFrame* decoded = nullptr;
    AVFrame* filtered = nullptr;
    directorx::media::InputFormatPtr input_guard;
    directorx::media::OutputFormatPtr output_guard;
    directorx::media::CodecContextPtr decoder_guard, encoder_guard;
    directorx::media::FilterGraphPtr graph_guard;
    directorx::media::PacketPtr packet_guard, encoded_guard;
    directorx::media::FramePtr decoded_guard, filtered_guard;
    int audio_index = -1;
    int output_audio_index = -1;
    int status = 0;
    uint64_t audio_frames = 0;
    std::vector<int> stream_map;
    if (input == nullptr) return AVERROR(ENOMEM);
    input->interrupt_callback.callback = interruptJob;
    input->interrupt_callback.opaque = job.get();
    status = avformat_open_input(&input, input_path.c_str(), nullptr, nullptr);
    input_guard.reset(input);
    if (status < 0) goto cleanup_loudnorm;
    status = avformat_find_stream_info(input, nullptr);
    if (status < 0) goto cleanup_loudnorm;
    audio_index = av_find_best_stream(input, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
    if (audio_index < 0) { status = audio_index; goto cleanup_loudnorm; }
    {
        const AVCodec* codec = avcodec_find_decoder(input->streams[audio_index]->codecpar->codec_id);
        if (codec == nullptr) { status = AVERROR_DECODER_NOT_FOUND; goto cleanup_loudnorm; }
        decoder = avcodec_alloc_context3(codec);
        decoder_guard.reset(decoder);
        if (decoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_loudnorm; }
        status = avcodec_parameters_to_context(decoder, input->streams[audio_index]->codecpar);
        decoder->pkt_timebase = input->streams[audio_index]->time_base;
        if (status < 0) goto cleanup_loudnorm;
        status = avcodec_open2(decoder, codec, nullptr);
        if (status < 0) goto cleanup_loudnorm;
    }
    {
        const AVCodec* codec = avcodec_find_encoder(AV_CODEC_ID_AAC);
        if (codec == nullptr) { status = AVERROR_ENCODER_NOT_FOUND; goto cleanup_loudnorm; }
        encoder = avcodec_alloc_context3(codec);
        encoder_guard.reset(encoder);
        if (encoder == nullptr) { status = AVERROR(ENOMEM); goto cleanup_loudnorm; }
        encoder->sample_rate = 48000;
        encoder->sample_fmt = AV_SAMPLE_FMT_FLTP;
        encoder->time_base = AVRational{1, encoder->sample_rate};
        if (decoder->ch_layout.nb_channels > 0)
            status = av_channel_layout_copy(&encoder->ch_layout, &decoder->ch_layout);
        else
            av_channel_layout_default(&encoder->ch_layout, 2);
        if (status < 0) goto cleanup_loudnorm;
        encoder->bit_rate = 192000;
    }
    status = avformat_alloc_output_context2(&output, nullptr, nullptr, output_path.c_str());
    output_guard.reset(output);
    if (status < 0 || output == nullptr) {
        if (status >= 0) status = AVERROR(EINVAL);
        goto cleanup_loudnorm;
    }
    output->interrupt_callback.callback = interruptJob;
    output->interrupt_callback.opaque = job.get();
    stream_map.assign(input->nb_streams, -1);
    for (unsigned int i = 0; i < input->nb_streams; ++i) {
        AVStream* in_stream = input->streams[i];
        if (static_cast<int>(i) == audio_index) {
            AVStream* out_stream = avformat_new_stream(output, nullptr);
            if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_loudnorm; }
            if (output->oformat->flags & AVFMT_GLOBALHEADER) encoder->flags |= AV_CODEC_FLAG_GLOBAL_HEADER;
            status = avcodec_open2(encoder, avcodec_find_encoder(AV_CODEC_ID_AAC), nullptr);
            if (status < 0) goto cleanup_loudnorm;
            status = avcodec_parameters_from_context(out_stream->codecpar, encoder);
            if (status < 0) goto cleanup_loudnorm;
            out_stream->time_base = encoder->time_base;
            output_audio_index = out_stream->index;
            stream_map[i] = out_stream->index;
        } else if (in_stream->codecpar->codec_type == AVMEDIA_TYPE_VIDEO ||
                   in_stream->codecpar->codec_type == AVMEDIA_TYPE_SUBTITLE) {
            AVStream* out_stream = avformat_new_stream(output, nullptr);
            if (out_stream == nullptr) { status = AVERROR(ENOMEM); goto cleanup_loudnorm; }
            status = avcodec_parameters_copy(out_stream->codecpar, in_stream->codecpar);
            if (status < 0) goto cleanup_loudnorm;
            out_stream->codecpar->codec_tag = 0;
            out_stream->time_base = in_stream->time_base;
            stream_map[i] = out_stream->index;
        }
    }
    av_dict_copy(&output->metadata, input->metadata, 0);
    if (!(output->oformat->flags & AVFMT_NOFILE)) {
        status = avio_open(&output->pb, output_path.c_str(), AVIO_FLAG_WRITE);
        if (status < 0) goto cleanup_loudnorm;
    }
    status = avformat_write_header(output, nullptr);
    if (status < 0) goto cleanup_loudnorm;

    graph = avfilter_graph_alloc();
    graph_guard.reset(graph);
    if (graph == nullptr) { status = AVERROR(ENOMEM); goto cleanup_loudnorm; }
    {
        const AVFilter* abuffer = avfilter_get_by_name("abuffer");
        const AVFilter* loudnorm_filter = avfilter_get_by_name("loudnorm");
        const AVFilter* aformat_filter = avfilter_get_by_name("aformat");
        const AVFilter* abuffersink = avfilter_get_by_name("abuffersink");
        if (abuffer == nullptr || loudnorm_filter == nullptr || aformat_filter == nullptr || abuffersink == nullptr) {
            status = AVERROR_FILTER_NOT_FOUND;
            goto cleanup_loudnorm;
        }
        char layout[128] = {};
        status = av_channel_layout_describe(&decoder->ch_layout, layout, sizeof(layout));
        if (status < 0) goto cleanup_loudnorm;
        const AVRational tb{1, decoder->sample_rate};
        char args[512];
        std::snprintf(args, sizeof(args), "time_base=%d/%d:sample_rate=%d:sample_fmt=%s:channel_layout=%s",
                      tb.num, tb.den, decoder->sample_rate,
                      av_get_sample_fmt_name(decoder->sample_fmt), layout);
        status = avfilter_graph_create_filter(&source, abuffer, "audio_in", args, nullptr, graph);
        if (status < 0) goto cleanup_loudnorm;
        char options[256];
        std::snprintf(options, sizeof(options), "I=%.2f:TP=%.2f:LRA=11",
                      target_lufs, true_peak_db);
        status = avfilter_graph_create_filter(&loudnorm, loudnorm_filter, "ebu_r128", options, nullptr, graph);
        if (status < 0) goto cleanup_loudnorm;
        char audio_format_args[128];
        std::snprintf(audio_format_args, sizeof(audio_format_args), "sample_fmts=%s:sample_rates=%d",
                      av_get_sample_fmt_name(encoder->sample_fmt), encoder->sample_rate);
        status = avfilter_graph_create_filter(&audio_format_filter, aformat_filter, "output_format",
                                              audio_format_args, nullptr, graph);
        if (status < 0) goto cleanup_loudnorm;
        status = avfilter_graph_create_filter(&sink, abuffersink, "audio_out", nullptr, nullptr, graph);
        if (status < 0) goto cleanup_loudnorm;
        status = avfilter_link(source, 0, loudnorm, 0);
        if (status >= 0) status = avfilter_link(loudnorm, 0, audio_format_filter, 0);
        if (status >= 0) status = avfilter_link(audio_format_filter, 0, sink, 0);
        if (status >= 0) status = avfilter_graph_config(graph, nullptr);
        if (status < 0) goto cleanup_loudnorm;
    }
    packet = av_packet_alloc(); packet_guard.reset(packet);
    encoded = av_packet_alloc(); encoded_guard.reset(encoded);
    decoded = av_frame_alloc(); decoded_guard.reset(decoded);
    filtered = av_frame_alloc(); filtered_guard.reset(filtered);
    if (packet == nullptr || encoded == nullptr || decoded == nullptr || filtered == nullptr) {
        status = AVERROR(ENOMEM);
        goto cleanup_loudnorm;
    }
    {
        auto drain_encoder = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = avcodec_receive_packet(encoder, encoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                av_packet_rescale_ts(encoded, encoder->time_base, output->streams[output_audio_index]->time_base);
                encoded->stream_index = output_audio_index;
                ret = av_interleaved_write_frame(output, encoded);
                av_packet_unref(encoded);
                if (ret < 0) return ret;
            }
        };
        auto drain_sink = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = av_buffersink_get_frame(sink, filtered);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                if (filtered->pts != AV_NOPTS_VALUE) {
                    if (input->duration > 0) {
                        const int64_t elapsed_us = av_rescale_q(filtered->pts,
                            av_buffersink_get_time_base(sink), AV_TIME_BASE_Q);
                        updateJobProgress(job, 0.05 + 0.9 *
                            static_cast<double>(elapsed_us) / static_cast<double>(input->duration));
                    }
                    filtered->pts = av_rescale_q(filtered->pts, av_buffersink_get_time_base(sink), encoder->time_base);
                }
                ret = avcodec_send_frame(encoder, filtered);
                av_frame_unref(filtered);
                if (ret < 0) return ret;
                ret = drain_encoder();
                if (ret < 0) return ret;
                ++audio_frames;
            }
        };
        auto drain_decoder = [&]() -> int {
            while (true) {
                if (interruptJob(job.get())) return AVERROR_EXIT;
                int ret = avcodec_receive_frame(decoder, decoded);
                if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return 0;
                if (ret < 0) return ret;
                if (decoded->pts != AV_NOPTS_VALUE) {
                    decoded->pts = av_rescale_q(decoded->pts,
                        input->streams[audio_index]->time_base, AVRational{1, decoder->sample_rate});
                }
                ret = av_buffersrc_add_frame_flags(source, decoded, AV_BUFFERSRC_FLAG_KEEP_REF);
                av_frame_unref(decoded);
                if (ret >= 0) ret = drain_sink();
                if (ret < 0) return ret;
            }
        };
        while (!interruptJob(job.get())) {
            status = av_read_frame(input, packet);
            if (status == AVERROR_EOF) { status = 0; break; }
            if (status < 0) break;
            const int stream_index = packet->stream_index;
            if (stream_index == audio_index) {
                status = avcodec_send_packet(decoder, packet);
                av_packet_unref(packet);
                if (status >= 0) status = drain_decoder();
                if (status < 0) break;
            } else if (stream_index >= 0 && static_cast<unsigned int>(stream_index) < input->nb_streams &&
                       stream_map[stream_index] >= 0) {
                AVStream* in_stream = input->streams[stream_index];
                AVStream* out_stream = output->streams[stream_map[stream_index]];
                packet->stream_index = out_stream->index;
                packet->pos = -1;
                av_packet_rescale_ts(packet, in_stream->time_base, out_stream->time_base);
                status = av_interleaved_write_frame(output, packet);
                av_packet_unref(packet);
                if (status < 0) break;
            } else {
                av_packet_unref(packet);
            }
        }
        if (interruptJob(job.get())) status = AVERROR_EXIT;
        if (status >= 0) {
            status = avcodec_send_packet(decoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_decoder();
        }
        if (status >= 0) status = av_buffersrc_add_frame_flags(source, nullptr, 0);
        if (status >= 0) status = drain_sink();
        if (status >= 0) {
            status = avcodec_send_frame(encoder, nullptr);
            if (status >= 0 || status == AVERROR_EOF) status = drain_encoder();
        }
    }
    if (status >= 0 && audio_frames == 0) status = AVERROR_INVALIDDATA;
    if (status >= 0) status = av_write_trailer(output);
    if (output != nullptr && output->oformat != nullptr &&
        !( output->oformat->flags & AVFMT_NOFILE) && output->pb != nullptr) {
        const int close_status = avio_closep(&output->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
cleanup_loudnorm:

    if (status < 0) std::remove(output_path.c_str());
    return status;
}



int reverseClipNative(const std::string& input_path, const std::string& output_path,
                      int64_t start_ms, int64_t end_ms, double speed, bool with_audio,
                      const std::shared_ptr<JobState>& job) {
    if (start_ms < 0 || end_ms <= start_ms || !std::isfinite(speed) || speed < 0.125 || speed > 8.0)
        return AVERROR(EINVAL);
    constexpr uint64_t kMemoryLimit = 256ULL * 1024ULL * 1024ULL;
    AVFormatContext* in = avformat_alloc_context();
    AVFormatContext* out = nullptr;
    AVCodecContext *vd = nullptr, *ad = nullptr, *ve = nullptr, *ae = nullptr;
    AVFilterGraph *vg = nullptr, *ag = nullptr;
    AVFilterContext *vs = nullptr, *vr = nullptr, *vpts = nullptr, *vset = nullptr, *vformat = nullptr;
    AVFilterContext *as = nullptr, *ar = nullptr, *apts = nullptr, *aspeed = nullptr, *aformat = nullptr, *asamples = nullptr;
    AVFilterContext *vout = nullptr, *aout = nullptr;
    AVPacket *pkt = nullptr, *enc = nullptr;
    AVFrame *frame = nullptr, *filtered = nullptr;
    directorx::media::InputFormatPtr input_guard;
    directorx::media::OutputFormatPtr output_guard;
    directorx::media::CodecContextPtr vd_guard, ad_guard, ve_guard, ae_guard;
    directorx::media::FilterGraphPtr vg_guard, ag_guard;
    directorx::media::PacketPtr pkt_guard, enc_guard;
    directorx::media::FramePtr frame_guard, filtered_guard;
    int vi = -1, ai = -1, voi = -1, aoi = -1, status = 0;
    int64_t media_origin_us = 0;
    uint64_t vframes = 0, aframes = 0;
    const char* failure_stage = "allocate input";
    if (!in) return AVERROR(ENOMEM);
    in->interrupt_callback.callback = interruptJob;
    in->interrupt_callback.opaque = job.get();
    failure_stage = "open input";
    status = avformat_open_input(&in, input_path.c_str(), nullptr, nullptr);
    input_guard.reset(in);
    if (status < 0) goto reverse_cleanup;
    failure_stage = "read stream info";
    status = avformat_find_stream_info(in, nullptr);
    if (status < 0) goto reverse_cleanup;
    if (end_ms == std::numeric_limits<int64_t>::max()) {
        int64_t duration = AV_NOPTS_VALUE;
        const int candidate = av_find_best_stream(in, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
        if (candidate >= 0 && in->streams[candidate]->duration != AV_NOPTS_VALUE) {
            duration = av_rescale_q(in->streams[candidate]->duration,
                in->streams[candidate]->time_base, AVRational{1, 1000});
        } else if (in->duration != AV_NOPTS_VALUE) {
            duration = av_rescale_q(in->duration, AV_TIME_BASE_Q, AVRational{1, 1000});
        }
        if (duration <= 0) { status = AVERROR_INVALIDDATA; goto reverse_cleanup; }
        end_ms = duration;
    }
    if (end_ms <= start_ms) { status = AVERROR(EINVAL); goto reverse_cleanup; }
    vi = av_find_best_stream(in, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (vi < 0) { status = vi; goto reverse_cleanup; }
    // The requested range is relative to the common media presentation origin,
    // not to each stream's independent start_time. Audio may begin after video.
    media_origin_us = in->start_time != AV_NOPTS_VALUE
        ? in->start_time
        : (in->streams[vi]->start_time != AV_NOPTS_VALUE
            ? av_rescale_q(in->streams[vi]->start_time, in->streams[vi]->time_base, AV_TIME_BASE_Q)
            : 0);
    ai = with_audio ? av_find_best_stream(in, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0) : AVERROR_STREAM_NOT_FOUND;
    if (with_audio && ai < 0) {
        // The caller may have observed an audio track before trimming. Treat a
        // missing stream as video-only rather than failing an otherwise valid
        // reverse render.
        with_audio = false;
    }
    if (with_audio && ai >= 0) {
        const AVStream* audio_stream = in->streams[ai];
        if (audio_stream->duration != AV_NOPTS_VALUE && audio_stream->duration > 0) {
            const int64_t media_origin_audio_ts = av_rescale_q(
                media_origin_us, AV_TIME_BASE_Q, audio_stream->time_base);
            const int64_t audio_start_ts = audio_stream->start_time != AV_NOPTS_VALUE
                ? audio_stream->start_time : media_origin_audio_ts;
            const int64_t audio_start_ms = av_rescale_q(
                audio_start_ts - media_origin_audio_ts,
                audio_stream->time_base, AVRational{1, 1000});
            const int64_t audio_duration_ms = av_rescale_q(
                audio_stream->duration, audio_stream->time_base, AVRational{1, 1000});
            const int64_t audio_end_ms = audio_start_ms + audio_duration_ms;
            // A selected range with no overlap remains a valid video-only reverse.
            if (end_ms <= audio_start_ms || start_ms >= audio_end_ms) {
                with_audio = false;
                ai = AVERROR_STREAM_NOT_FOUND;
            }
        }
    }
    {
        const AVCodec* c = avcodec_find_decoder(in->streams[vi]->codecpar->codec_id);
        if (!c) { status = AVERROR_DECODER_NOT_FOUND; goto reverse_cleanup; }
        vd = avcodec_alloc_context3(c); vd_guard.reset(vd);
        if (!vd) { status = AVERROR(ENOMEM); goto reverse_cleanup; }
        status = avcodec_parameters_to_context(vd, in->streams[vi]->codecpar);
        vd->pkt_timebase = in->streams[vi]->time_base;
        if (status >= 0) {
            failure_stage = "open video decoder";
            status = avcodec_open2(vd, c, nullptr);
        }
        if (status < 0) goto reverse_cleanup;
    }
    if (with_audio) {
        const AVCodec* c = avcodec_find_decoder(in->streams[ai]->codecpar->codec_id);
        if (!c) { status = AVERROR_DECODER_NOT_FOUND; goto reverse_cleanup; }
        ad = avcodec_alloc_context3(c); ad_guard.reset(ad);
        if (!ad) { status = AVERROR(ENOMEM); goto reverse_cleanup; }
        status = avcodec_parameters_to_context(ad, in->streams[ai]->codecpar);
        ad->pkt_timebase = in->streams[ai]->time_base;
        failure_stage = "open audio decoder";
        if (status >= 0) status = avcodec_open2(ad, c, nullptr);
        if (status < 0) goto reverse_cleanup;
    }
    {
        AVRational rate = av_guess_frame_rate(in, in->streams[vi], nullptr);
        if (rate.num <= 0 || rate.den <= 0) rate = AVRational{30,1};
        if (vd->width <= 0 || vd->height <= 0) {
            status = AVERROR(EINVAL); goto reverse_cleanup;
        }
        const int frame_bytes_result = av_image_get_buffer_size(vd->pix_fmt, vd->width, vd->height, 32);
        if (frame_bytes_result <= 0) { status = AVERROR(EINVAL); goto reverse_cleanup; }
        const uint64_t conservative_frame_bytes = static_cast<uint64_t>(vd->width) *
            static_cast<uint64_t>(vd->height) * 4ULL;
        const uint64_t frame_bytes = std::max<uint64_t>(
            static_cast<uint64_t>(frame_bytes_result), conservative_frame_bytes);
        const long double estimated_count = static_cast<long double>(end_ms-start_ms) *
            rate.num / (1000.0L * rate.den) + 2.0L;
        if (estimated_count > static_cast<long double>(kMemoryLimit / frame_bytes)) {
            status = AVERROR(ENOSPC); goto reverse_cleanup;
        }
        const uint64_t count = static_cast<uint64_t>(estimated_count);
        uint64_t estimate = count * frame_bytes;
        if (with_audio) {
            const uint64_t samples = static_cast<uint64_t>(end_ms-start_ms) *
                static_cast<uint64_t>(std::max(1,ad->sample_rate)) / 1000ULL + 4096ULL;
            const uint64_t bytes_per_sample = static_cast<uint64_t>(
                std::max(4, av_get_bytes_per_sample(ad->sample_fmt)));
            const uint64_t audio_bytes = samples *
                static_cast<uint64_t>(std::max(1,ad->ch_layout.nb_channels)) * bytes_per_sample;
            if (audio_bytes > kMemoryLimit || estimate > kMemoryLimit-audio_bytes) {
                status = AVERROR(ENOSPC); goto reverse_cleanup;
            }
        }
    }
    {
        const AVCodec* c = avcodec_find_encoder(AV_CODEC_ID_MPEG4);
        if (!c) { status = AVERROR_ENCODER_NOT_FOUND; goto reverse_cleanup; }
        ve = avcodec_alloc_context3(c); ve_guard.reset(ve);
        if (!ve) { status = AVERROR(ENOMEM); goto reverse_cleanup; }
        ve->width = vd->width; ve->height = vd->height; ve->pix_fmt = AV_PIX_FMT_YUV420P;
        AVRational rate = av_guess_frame_rate(in, in->streams[vi], nullptr);
        if (rate.num <= 0 || rate.den <= 0) rate = AVRational{30,1};
        ve->framerate = rate; ve->time_base = av_inv_q(rate); ve->bit_rate = 8'000'000;
        ve->gop_size = std::max(1, rate.num*2/rate.den); ve->max_b_frames = 0;
    }
    if (with_audio) {
        const AVCodec* c = avcodec_find_encoder(AV_CODEC_ID_AAC);
        if (!c) { status = AVERROR_ENCODER_NOT_FOUND; goto reverse_cleanup; }
        ae = avcodec_alloc_context3(c); ae_guard.reset(ae);
        if (!ae) { status = AVERROR(ENOMEM); goto reverse_cleanup; }
        ae->sample_rate = 48000;
        ae->sample_fmt = AV_SAMPLE_FMT_FLTP;
        ae->time_base = AVRational{1,ae->sample_rate}; ae->bit_rate=192000;
        status = ad->ch_layout.nb_channels > 0 ? av_channel_layout_copy(&ae->ch_layout,&ad->ch_layout) : 0;
        if (status < 0) goto reverse_cleanup;
        if (ad->ch_layout.nb_channels <= 0) av_channel_layout_default(&ae->ch_layout,2);
    }
    status = avformat_alloc_output_context2(&out,nullptr,nullptr,output_path.c_str());
    output_guard.reset(out);
    if (status<0 || !out) { if(status>=0) status=AVERROR(EINVAL); goto reverse_cleanup; }
    out->interrupt_callback.callback=interruptJob; out->interrupt_callback.opaque=job.get();
    {
        AVStream* st=avformat_new_stream(out,nullptr); if(!st){status=AVERROR(ENOMEM);goto reverse_cleanup;}
        if(out->oformat->flags&AVFMT_GLOBALHEADER) ve->flags|=AV_CODEC_FLAG_GLOBAL_HEADER;
        failure_stage = "open video encoder";
        status=avcodec_open2(ve,avcodec_find_encoder(AV_CODEC_ID_MPEG4),nullptr); if(status<0)goto reverse_cleanup;
        status=avcodec_parameters_from_context(st->codecpar,ve); if(status<0)goto reverse_cleanup;
        st->time_base=ve->time_base; voi=st->index;
    }
    if(with_audio){
        AVStream* st=avformat_new_stream(out,nullptr); if(!st){status=AVERROR(ENOMEM);goto reverse_cleanup;}
        if(out->oformat->flags&AVFMT_GLOBALHEADER) ae->flags|=AV_CODEC_FLAG_GLOBAL_HEADER;
        failure_stage = "open audio encoder";
        status=avcodec_open2(ae,avcodec_find_encoder(AV_CODEC_ID_AAC),nullptr); if(status<0)goto reverse_cleanup;
        status=avcodec_parameters_from_context(st->codecpar,ae); if(status<0)goto reverse_cleanup;
        st->time_base=ae->time_base; aoi=st->index;
    }
    if(!(out->oformat->flags&AVFMT_NOFILE)){status=avio_open(&out->pb,output_path.c_str(),AVIO_FLAG_WRITE);if(status<0)goto reverse_cleanup;}
    status=avformat_write_header(out,nullptr); if(status<0)goto reverse_cleanup;

    vg=avfilter_graph_alloc(); vg_guard.reset(vg); if(!vg){status=AVERROR(ENOMEM);goto reverse_cleanup;}
    {
        const AVFilter* bf=avfilter_get_by_name("buffer");
        const AVFilter* rf=avfilter_get_by_name("reverse");
        const AVFilter* sf=avfilter_get_by_name("setpts");
        const AVFilter* ff=avfilter_get_by_name("format");
        const AVFilter* sk=avfilter_get_by_name("buffersink");
        if(!bf||!rf||!sf||!ff||!sk){status=AVERROR_FILTER_NOT_FOUND;goto reverse_cleanup;}
        AVRational tb=in->streams[vi]->time_base;
        AVRational sar=vd->sample_aspect_ratio.num>0?vd->sample_aspect_ratio:AVRational{1,1};
        char args[512]; std::snprintf(args,sizeof(args),"video_size=%dx%d:pix_fmt=%d:time_base=%d/%d:pixel_aspect=%d/%d",
            vd->width,vd->height,vd->pix_fmt,tb.num,tb.den,sar.num,sar.den);
        status=avfilter_graph_create_filter(&vs,bf,"vsrc",args,nullptr,vg);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&vr,rf,"reverse",nullptr,nullptr,vg);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&vpts,sf,"vpts","expr=PTS-STARTPTS",nullptr,vg);if(status<0)goto reverse_cleanup;
        char speed_arg[64];std::snprintf(speed_arg,sizeof(speed_arg),"expr=PTS/%.9f",speed);
        status=avfilter_graph_create_filter(&vset,sf,"vspeed",speed_arg,nullptr,vg);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&vformat,ff,"vformat","pix_fmts=yuv420p",nullptr,vg);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&vout,sk,"vsink",nullptr,nullptr,vg);if(status<0)goto reverse_cleanup;
        status=avfilter_link(vs,0,vr,0);if(status>=0)status=avfilter_link(vr,0,vpts,0);
        if (status >= 0) {
            status = avfilter_link(vpts, 0, vset, 0);
        }
        if (status >= 0) {
            status = avfilter_link(vset, 0, vformat, 0);
        }
        if (status >= 0) {
            status = avfilter_link(vformat, 0, vout, 0);
        }
        if (status >= 0) {
            failure_stage = "configure video filter graph";
            status = avfilter_graph_config(vg, nullptr);
        }
        if (status < 0) goto reverse_cleanup;
    }
    if(with_audio){
        ag=avfilter_graph_alloc();ag_guard.reset(ag);if(!ag){status=AVERROR(ENOMEM);goto reverse_cleanup;}
        const AVFilter* bf=avfilter_get_by_name("abuffer");const AVFilter* rf=avfilter_get_by_name("areverse");
        const AVFilter* sf=avfilter_get_by_name("asetpts");const AVFilter* tf=avfilter_get_by_name("atempo");
        const AVFilter* af=avfilter_get_by_name("aformat");
        const AVFilter* ns=avfilter_get_by_name("asetnsamples");
        const AVFilter* sk=avfilter_get_by_name("abuffersink");
        if(!bf||!rf||!sf||!tf||!af||!ns||!sk){status=AVERROR_FILTER_NOT_FOUND;goto reverse_cleanup;}
        char layout[128]={};status=av_channel_layout_describe(&ad->ch_layout,layout,sizeof(layout));if(status<0)goto reverse_cleanup;
        char args[512];std::snprintf(args,sizeof(args),"time_base=1/%d:sample_rate=%d:sample_fmt=%s:channel_layout=%s",
            ad->sample_rate,ad->sample_rate,av_get_sample_fmt_name(ad->sample_fmt),layout);
        status=avfilter_graph_create_filter(&as,bf,"asrc",args,nullptr,ag);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&ar,rf,"areverse",nullptr,nullptr,ag);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&apts,sf,"apts","expr=PTS-STARTPTS",nullptr,ag);if(status<0)goto reverse_cleanup;
        char tempo[64];AVFilterContext* previous_audio = apts;
        double remaining_speed = speed;
        while (remaining_speed > 2.0 + 1e-9 || remaining_speed < 0.5 - 1e-9) {
            const double factor = remaining_speed > 2.0 ? 2.0 : 0.5;
            char factor_arg[64]; std::snprintf(factor_arg,sizeof(factor_arg),"tempo=%.6f",factor);
            AVFilterContext* tempo_node = nullptr;
            status=avfilter_graph_create_filter(&tempo_node,tf,nullptr,factor_arg,nullptr,ag);
            if(status<0)goto reverse_cleanup;
            status=avfilter_link(previous_audio,0,tempo_node,0);if(status<0)goto reverse_cleanup;
            previous_audio=tempo_node;remaining_speed/=factor;
        }
        std::snprintf(tempo,sizeof(tempo),"tempo=%.6f",remaining_speed);
        status=avfilter_graph_create_filter(&aspeed,tf,"aspeed",tempo,nullptr,ag);if(status<0)goto reverse_cleanup;
        char audio_format_args[128];std::snprintf(audio_format_args,sizeof(audio_format_args),"sample_fmts=%s:sample_rates=%d",av_get_sample_fmt_name(ae->sample_fmt),ae->sample_rate);
        status=avfilter_graph_create_filter(&aformat,af,"aformat",audio_format_args,nullptr,ag);if(status<0)goto reverse_cleanup;
        // AAC encoders expect fixed 1024-sample frames; atempo can emit
        // variable-sized frames, so normalize them before encoding.
        status=avfilter_graph_create_filter(&asamples,ns,"asamples","n=1024:p=1",nullptr,ag);if(status<0)goto reverse_cleanup;
        status=avfilter_graph_create_filter(&aout,sk,"asink",nullptr,nullptr,ag);if(status<0)goto reverse_cleanup;
        status=avfilter_link(as,0,ar,0);if(status>=0)status=avfilter_link(ar,0,apts,0);
        if (status >= 0) {
            status = avfilter_link(previous_audio, 0, aspeed, 0);
        }
        if (status >= 0) {
            status = avfilter_link(aspeed, 0, aformat, 0);
        }
        if (status >= 0) {
            status = avfilter_link(aformat, 0, asamples, 0);
        }
        if (status >= 0) {
            status = avfilter_link(asamples, 0, aout, 0);
        }
        if (status >= 0) {
            failure_stage = "configure audio filter graph";
            status = avfilter_graph_config(ag, nullptr);
        }
        if (status < 0) goto reverse_cleanup;
    }
    pkt=av_packet_alloc();pkt_guard.reset(pkt);enc=av_packet_alloc();enc_guard.reset(enc);
    frame=av_frame_alloc();frame_guard.reset(frame);filtered=av_frame_alloc();filtered_guard.reset(filtered);
    if(!pkt||!enc||!frame||!filtered){status=AVERROR(ENOMEM);goto reverse_cleanup;}
    {
        auto drain_enc=[&](AVCodecContext* codec,int out_index)->int{
            while(true){if(interruptJob(job.get()))return AVERROR_EXIT;int r=avcodec_receive_packet(codec,enc);if(r==AVERROR(EAGAIN)||r==AVERROR_EOF)return 0;if(r<0)return r;
                av_packet_rescale_ts(enc,codec->time_base,out->streams[out_index]->time_base);enc->stream_index=out_index;
                r=av_interleaved_write_frame(out,enc);av_packet_unref(enc);if(r<0)return r;}
        };
        auto drain_sink=[&](AVFilterContext* sink,AVCodecContext* codec,int out_index,uint64_t* count)->int{
            while(true){if(interruptJob(job.get()))return AVERROR_EXIT;int r=av_buffersink_get_frame(sink,filtered);if(r==AVERROR(EAGAIN)||r==AVERROR_EOF)return 0;if(r<0)return r;
                if(filtered->pts!=AV_NOPTS_VALUE)filtered->pts=av_rescale_q(filtered->pts,av_buffersink_get_time_base(sink),codec->time_base);
                r=avcodec_send_frame(codec,filtered);av_frame_unref(filtered);if(r<0)return r;
                r=drain_enc(codec,out_index);if(r<0)return r;++*count;
                if (out_index == voi) {
                    AVRational rate = av_guess_frame_rate(in, in->streams[vi], nullptr);
                    if (rate.num > 0 && rate.den > 0) {
                        const double expected = std::max(1.0,
                            static_cast<double>(end_ms - start_ms) * rate.num /
                            (1000.0 * rate.den));
                        updateJobProgress(job, 0.5 + 0.49 *
                            static_cast<double>(*count) / expected);
                    }
                }}
        };
        auto decode=[&](AVCodecContext* decoder,AVFilterContext* src,AVFilterContext* sink,
                        AVCodecContext* encoder,int out_index,uint64_t* count,AVStream* stream)->int{
            while(true){if(interruptJob(job.get()))return AVERROR_EXIT;int r=avcodec_receive_frame(decoder,frame);if(r==AVERROR(EAGAIN)||r==AVERROR_EOF)return 0;if(r<0)return r;
                int64_t ts=frame->best_effort_timestamp;
                if(ts==AV_NOPTS_VALUE)ts=frame->pts;
                const int64_t origin = av_rescale_q(
                    media_origin_us, AV_TIME_BASE_Q, stream->time_base);
                const int64_t start = origin + av_rescale_q(
                    start_ms, AVRational{1, 1000}, stream->time_base);
                const int64_t end = origin + av_rescale_q(
                    end_ms, AVRational{1, 1000}, stream->time_base);
                if(ts!=AV_NOPTS_VALUE && (ts<start || ts>=end)){av_frame_unref(frame);continue;}
                if(ts!=AV_NOPTS_VALUE) {
                    frame->pts = stream->codecpar->codec_type == AVMEDIA_TYPE_AUDIO
                        ? av_rescale_q(ts, stream->time_base, AVRational{1, std::max(1, decoder->sample_rate)})
                        : ts;
                }
                r=av_buffersrc_add_frame_flags(src,frame,AV_BUFFERSRC_FLAG_KEEP_REF);av_frame_unref(frame);
                if (r >= 0) {
                    r = drain_sink(sink, encoder, out_index, count);
                }
                if (r < 0) return r;
            }
        };
        // Seek close to the requested start, then discard pre-roll frames by timestamp.
        const int64_t input_origin = media_origin_us;
        const int64_t seek_ts = input_origin +
            av_rescale_q(start_ms, AVRational{1,1000}, AV_TIME_BASE_Q);
        failure_stage = "seek input";
        status=avformat_seek_file(in,-1,INT64_MIN,seek_ts,seek_ts,AVSEEK_FLAG_BACKWARD);
        if(status<0){avformat_flush(in);status=0;}else avformat_flush(in);
        while(!interruptJob(job.get())){
            failure_stage = "read input packet";
            status=av_read_frame(in,pkt);if(status==AVERROR_EOF){status=0;break;}if(status<0)break;
            if (pkt->stream_index == vi) {
                const int64_t timestamp = pkt->pts != AV_NOPTS_VALUE ? pkt->pts : pkt->dts;
                if (timestamp != AV_NOPTS_VALUE) {
                    const int64_t origin = in->streams[vi]->start_time == AV_NOPTS_VALUE
                        ? 0 : in->streams[vi]->start_time;
                    const int64_t range_start = origin + av_rescale_q(start_ms, AVRational{1,1000}, in->streams[vi]->time_base);
                    const int64_t range_end = origin + av_rescale_q(end_ms, AVRational{1,1000}, in->streams[vi]->time_base);
                    updateJobProgress(job, 0.05 + 0.45 *
                        static_cast<double>(timestamp - range_start) /
                        static_cast<double>(std::max<int64_t>(1, range_end - range_start)));
                }
                failure_stage = "decode video packet";
                status=avcodec_send_packet(vd,pkt);av_packet_unref(pkt);
                if(status>=0)status=decode(vd,vs,vout,ve,voi,&vframes,in->streams[vi]);}
            else if(with_audio&&pkt->stream_index==ai){failure_stage = "decode audio packet";status=avcodec_send_packet(ad,pkt);av_packet_unref(pkt);
                if(status>=0)status=decode(ad,as,aout,ae,aoi,&aframes,in->streams[ai]);}
            else{av_packet_unref(pkt);status=0;}
            if(status<0)break;
        }
        if(interruptJob(job.get()))status=AVERROR_EXIT;
        if(status>=0){status=avcodec_send_packet(vd,nullptr);if(status>=0||status==AVERROR_EOF)status=decode(vd,vs,vout,ve,voi,&vframes,in->streams[vi]);}
        if(with_audio&&status>=0){status=avcodec_send_packet(ad,nullptr);if(status>=0||status==AVERROR_EOF)status=decode(ad,as,aout,ae,aoi,&aframes,in->streams[ai]);}
        failure_stage = "flush video filter graph";
        if(status>=0)status=av_buffersrc_add_frame_flags(vs,nullptr,0);
        if(status>=0)status=drain_sink(vout,ve,voi,&vframes);
        failure_stage = "send EOF to audio filter source";
        if(with_audio&&status>=0)status=av_buffersrc_add_frame_flags(as,nullptr,0);
        failure_stage = "drain reversed audio filter sink";
        if(with_audio&&status>=0)status=drain_sink(aout,ae,aoi,&aframes);
        if (status >= 0) {
            failure_stage = "send video encoder flush";
            status = avcodec_send_frame(ve, nullptr);
            if (status >= 0 || status == AVERROR_EOF) {
                if (status >= 0) {
                    failure_stage = "drain video encoder after flush";
                    status = drain_enc(ve, voi);
                }
            }
        }
        if (with_audio && status >= 0) {
            failure_stage = "send audio encoder flush";
            status = avcodec_send_frame(ae, nullptr);
            if (status >= 0 || status == AVERROR_EOF) {
                if (status >= 0) {
                    failure_stage = "drain audio encoder after flush";
                    status = drain_enc(ae, aoi);
                }
            }
        }
    }
    if(status>=0&&vframes==0)status=AVERROR_INVALIDDATA;
    if(status>=0&&with_audio&&aframes==0)status=AVERROR_INVALIDDATA;
    if(status>=0)status=av_write_trailer(out);
    if (out != nullptr && out->oformat != nullptr &&
        !( out->oformat->flags & AVFMT_NOFILE) && out->pb != nullptr) {
        const int close_status = avio_closep(&out->pb);
        if (status >= 0 && close_status < 0) status = close_status;
    }
reverse_cleanup:

    if (status < 0) {
        char error_text[AV_ERROR_MAX_STRING_SIZE] = {};
        av_strerror(status, error_text, sizeof(error_text));
        __android_log_print(ANDROID_LOG_ERROR, "FFmpegEngine",
                            "reverse pipeline failed at %s: %s (%d), video_frames=%llu, audio_frames=%llu",
                            failure_stage, error_text, status,
                            static_cast<unsigned long long>(vframes),
                            static_cast<unsigned long long>(aframes));
        std::remove(output_path.c_str());
    }
    return status;
}

#endif
} // namespace



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeReverseClip(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jlong start_ms, jlong end_ms, jdouble speed, jboolean include_audio) {
    if(!java_input||!java_output){throwIllegalArgument(env,"Input and output paths are required");return nullptr;}
    if(start_ms<0||end_ms<=start_ms||!std::isfinite(speed)||speed<0.125||speed>8.0){
        throwIllegalArgument(env,"Invalid reverse range or speed");return nullptr;}
    auto job=findJob(env,job_id);if(!job)return nullptr;
    const char* a=env->GetStringUTFChars(java_input,nullptr);if(!a)return nullptr;std::string input(a);env->ReleaseStringUTFChars(java_input,a);
    const char* b=env->GetStringUTFChars(java_output,nullptr);if(!b)return nullptr;std::string output(b);env->ReleaseStringUTFChars(java_output,b);
#if DIRECTORX_FFMPEG_AVAILABLE
    int result_code=withAtomicOutput(output, [&](const std::string& staged) { return reverseClipNative(input,staged,start_ms,end_ms,speed,include_audio==JNI_TRUE,job); });
    const std::string result=result_code<0?failureResult(result_code):"{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)include_audio; // The FFmpeg-disabled build cannot consume this option.
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeBurnSubtitles(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_subtitles,
    jstring java_output, jstring java_fonts) {
    if (java_input == nullptr || java_subtitles == nullptr || java_output == nullptr || java_fonts == nullptr) {
        throwIllegalArgument(env, "Input, subtitle, output and font paths are required");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    auto read_string = [&](jstring value, std::string* target) -> bool {
        const char* chars = env->GetStringUTFChars(value, nullptr);
        if (chars == nullptr) return false;
        target->assign(chars);
        env->ReleaseStringUTFChars(value, chars);
        return true;
    };
    std::string input_path, subtitle_path, output_path, fonts_path;
    if (!read_string(java_input, &input_path) || !read_string(java_subtitles, &subtitle_path) ||
        !read_string(java_output, &output_path) || !read_string(java_fonts, &fonts_path)) return nullptr;
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return burnSubtitlesNative(input_path, subtitle_path, staged, fonts_path, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeNormalizeLoudness(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jdouble target_lufs, jdouble true_peak_db) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    if (!std::isfinite(target_lufs) || !std::isfinite(true_peak_db)) {
        throwIllegalArgument(env, "Loudness targets must be finite");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return normalizeLoudnessNative(input_path, staged, target_lufs, true_peak_db, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeBuildInfo(JNIEnv* env, jobject) {
#if DIRECTORX_FFMPEG_AVAILABLE
    return env->NewStringUTF("DirectorXNativeMedia/0.3.2;phase=3;jni=ready;ffmpeg=c-api-linked;saf=fd-avio;cancel=interrupt");
#else
    return env->NewStringUTF("DirectorXNativeMedia/0.3.2;phase=3;jni=ready;ffmpeg=runtime-not-installed");
#endif
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeFilterCapabilities(JNIEnv* env, jobject) {
#if DIRECTORX_FFMPEG_AVAILABLE
    const bool reverse = avfilter_get_by_name("reverse") != nullptr;
    const bool areverse = avfilter_get_by_name("areverse") != nullptr;
    const bool subtitles = avfilter_get_by_name("subtitles") != nullptr;
    const bool loudnorm = avfilter_get_by_name("loudnorm") != nullptr;
    const std::string result =
        std::string(R"json({"filters":{"reverse":)json") + (reverse ? "true" : "false") +
        R"json(,"areverse":)json" + (areverse ? "true" : "false") +
        R"json(,"subtitles":)json" + (subtitles ? "true" : "false") +
        R"json(,"loudnorm":)json" + (loudnorm ? "true" : "false") +
        R"json(},"operations":{"probe":true,"streamCopyTrim":true,"extractSubtitles":true,"concatenate":true,"extractAudioWav":true,"extractAudioPcm16le":true,"encodePcm16leToM4a":true,"transcodeVideo":true,"reverse":)json" +
        (reverse ? "true" : "false") +
        R"json(,"encodeImageSequence":true,"burnSubtitles":)json" +
        (subtitles ? "true" : "false") +
        R"json(,"normalizeLoudness":)json" +
        (loudnorm ? "true" : "false") + "}}";
    return env->NewStringUTF(result.c_str());
#else
    return env->NewStringUTF(R"json({"filters":{"reverse":false,"areverse":false,"subtitles":false,"loudnorm":false},"operations":{"probe":false,"streamCopyTrim":false,"extractSubtitles":false,"concatenate":false,"extractAudioWav":false,"extractAudioPcm16le":false,"encodePcm16leToM4a":false,"transcodeVideo":false,"reverse":false,"encodeImageSequence":false,"burnSubtitles":false,"normalizeLoudness":false}})json");
#endif
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeCreateJob(JNIEnv*, jobject) {
    const jlong id = g_next_job_id.fetch_add(1, std::memory_order_relaxed);
    auto state = std::make_shared<JobState>();
    std::lock_guard<std::mutex> lock(g_jobs_mutex);
    g_jobs.emplace(id, std::move(state));
    return id;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeCancelJob(JNIEnv* env, jobject, jlong id) {
    auto state = findJob(env, id);
    if (!state) return JNI_FALSE;
    state->cancelled.store(true, std::memory_order_release);
    return JNI_TRUE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeReleaseJob(JNIEnv* env, jobject, jlong id) {
    std::lock_guard<std::mutex> lock(g_jobs_mutex);
    const auto it = g_jobs.find(id);
    if (it == g_jobs.end()) {
        throwIllegalArgument(env, "Unknown native media job");
        return JNI_FALSE;
    }
    g_jobs.erase(it);
    return JNI_TRUE;
}
extern "C" JNIEXPORT jfloat JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeGetJobProgress(JNIEnv*, jobject, jlong id) {
    std::lock_guard<std::mutex> lock(g_jobs_mutex);
    const auto it = g_jobs.find(id);
    if (it == g_jobs.end()) return -1.0f;
    return static_cast<jfloat>(it->second->progress.load(std::memory_order_acquire));
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeStreamCopyTrim(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jlong start_ms, jlong end_ms) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return streamCopyTrim(input_path, staged, start_ms, end_ms, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)start_ms;
    (void)end_ms;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeExtractSubtitleTrack(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output, jint stream_index) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);

#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return extractSubtitleTrack(input_path, staged, stream_index, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)stream_index;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeConcatenate(
    JNIEnv* env, jobject, jlong job_id, jobjectArray java_inputs, jstring java_output) {
    if (java_inputs == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input list and output path must not be null");
        return nullptr;
    }
    const jsize count = env->GetArrayLength(java_inputs);
    if (count < 2) {
        throwIllegalArgument(env, "Concatenation requires at least two inputs");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    std::vector<std::string> input_paths;
    input_paths.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(java_inputs, i));
        if (item == nullptr) {
            throwIllegalArgument(env, "Input paths must not contain null values");
            return nullptr;
        }
        const char* chars = env->GetStringUTFChars(item, nullptr);
        if (chars == nullptr) {
            env->DeleteLocalRef(item);
            return nullptr;
        }
        input_paths.emplace_back(chars);
        env->ReleaseStringUTFChars(item, chars);
        env->DeleteLocalRef(item);
    }
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return concatenateInputs(input_paths, staged, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeExtractAudioWav(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jint sample_rate, jint channels) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return extractAudioPcm(input_path, staged, sample_rate, channels, false, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)sample_rate;
    (void)channels;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeExtractAudioPcm16le(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jint sample_rate, jint channels) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return extractAudioPcm(input_path, staged, sample_rate, channels, true, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)sample_rate;
    (void)channels;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeEncodePcm16leToM4a(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jint sample_rate, jint channels, jint bitrate) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return encodePcm16leToM4a(input_path, staged, sample_rate, channels, bitrate, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)sample_rate;
    (void)channels;
    (void)bitrate;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeTranscodeVideo(
    JNIEnv* env, jobject, jlong job_id, jstring java_input, jstring java_output,
    jint target_height, jint target_fps) {
    if (java_input == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Input and output paths must not be null");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    const char* input_chars = env->GetStringUTFChars(java_input, nullptr);
    if (input_chars == nullptr) return nullptr;
    const std::string input_path(input_chars);
    env->ReleaseStringUTFChars(java_input, input_chars);
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return transcodeVideo(input_path, staged, target_height, target_fps, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    (void)target_height;
    (void)target_fps;
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}



extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_NativeMediaBridge_nativeEncodeImageSequence(
    JNIEnv* env, jobject, jlong job_id, jobjectArray java_frame_paths, jlongArray java_frame_times,
    jint width, jint height, jint frame_rate, jstring java_audio_path,
    jlong audio_offset_ms, jlong audio_duration_ms, jstring java_output) {
    if (java_frame_paths == nullptr || java_frame_times == nullptr || java_output == nullptr) {
        throwIllegalArgument(env, "Frame paths, frame timestamps, and output path are required");
        return nullptr;
    }
    const jsize count = env->GetArrayLength(java_frame_paths);
    if (count <= 0 || count > 100000 || env->GetArrayLength(java_frame_times) != count) {
        throwIllegalArgument(env, "Image sequence must contain 1 to 100000 matching frames and timestamps");
        return nullptr;
    }
    if (width <= 0 || height <= 0 || width > 8192 || height > 8192 ||
        frame_rate < 1 || frame_rate > 120 || audio_offset_ms < 0 || audio_duration_ms < -1) {
        throwIllegalArgument(env, "Invalid image sequence encoding parameters");
        return nullptr;
    }
    auto job = findJob(env, job_id);
    if (!job) return nullptr;
    std::vector<std::string> paths;
    std::vector<int64_t> times(static_cast<size_t>(count));
    paths.reserve(static_cast<size_t>(count));
    env->GetLongArrayRegion(java_frame_times, 0, count, reinterpret_cast<jlong*>(times.data()));
    if (env->ExceptionCheck()) return nullptr;
    for (jsize i = 0; i < count; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(java_frame_paths, i));
        if (item == nullptr) {
            throwIllegalArgument(env, "Image sequence frame paths cannot be null");
            return nullptr;
        }
        const char* chars = env->GetStringUTFChars(item, nullptr);
        if (chars == nullptr) { env->DeleteLocalRef(item); return nullptr; }
        paths.emplace_back(chars);
        env->ReleaseStringUTFChars(item, chars);
        env->DeleteLocalRef(item);
    }
    std::string audio_path;
    if (java_audio_path != nullptr) {
        const char* chars = env->GetStringUTFChars(java_audio_path, nullptr);
        if (chars == nullptr) return nullptr;
        audio_path.assign(chars);
        env->ReleaseStringUTFChars(java_audio_path, chars);
    }
    const char* output_chars = env->GetStringUTFChars(java_output, nullptr);
    if (output_chars == nullptr) return nullptr;
    const std::string output_path(output_chars);
    env->ReleaseStringUTFChars(java_output, output_chars);
#if DIRECTORX_FFMPEG_AVAILABLE
    const int status = withAtomicOutput(output_path, [&](const std::string& staged) { return encodeImageSequenceNative(paths, times, width, height, frame_rate,
        audio_path, audio_offset_ms, audio_duration_ms, staged, job); });
    const std::string result = status < 0 ? failureResult(status) : "{\"success\":true}";
    return env->NewStringUTF(result.c_str());
#else
    return env->NewStringUTF("{\"success\":false,\"errorCode\":-1}");
#endif
}
