#pragma once

// Director X native media engine: single-owner FFmpeg resource wrappers.
// Include this header only from native translation units that link FFmpeg.

#include <memory>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavfilter/avfilter.h>
#include <libavutil/buffer.h>
#include <libavutil/frame.h>
#include <libavcodec/packet.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>
}

namespace directorx::media {

struct CodecContextDeleter {
    void operator()(AVCodecContext* value) const noexcept {
        if (value != nullptr) avcodec_free_context(&value);
    }
};
struct FrameDeleter {
    void operator()(AVFrame* value) const noexcept {
        if (value != nullptr) av_frame_free(&value);
    }
};
struct PacketDeleter {
    void operator()(AVPacket* value) const noexcept {
        if (value != nullptr) av_packet_free(&value);
    }
};
struct InputFormatDeleter {
    void operator()(AVFormatContext* value) const noexcept {
        if (value != nullptr) avformat_close_input(&value);
    }
};
struct OutputFormatDeleter {
    void operator()(AVFormatContext* value) const noexcept {
        if (value != nullptr) {
            if (value->pb != nullptr && value->oformat != nullptr &&
                (value->oformat->flags & AVFMT_NOFILE) == 0) {
                avio_closep(&value->pb);
            }
            avformat_free_context(value);
        }
    }
};
struct FilterGraphDeleter {
    void operator()(AVFilterGraph* value) const noexcept {
        if (value != nullptr) avfilter_graph_free(&value);
    }
};
struct ResamplerDeleter {
    void operator()(SwrContext* value) const noexcept {
        if (value != nullptr) swr_free(&value);
    }
};
struct ScalerDeleter {
    void operator()(SwsContext* value) const noexcept {
        if (value != nullptr) sws_freeContext(value);
    }
};
struct BufferRefDeleter {
    void operator()(AVBufferRef* value) const noexcept {
        if (value != nullptr) av_buffer_unref(&value);
    }
};

using CodecContextPtr = std::unique_ptr<AVCodecContext, CodecContextDeleter>;
using FramePtr = std::unique_ptr<AVFrame, FrameDeleter>;
using PacketPtr = std::unique_ptr<AVPacket, PacketDeleter>;
using InputFormatPtr = std::unique_ptr<AVFormatContext, InputFormatDeleter>;
using OutputFormatPtr = std::unique_ptr<AVFormatContext, OutputFormatDeleter>;
using FilterGraphPtr = std::unique_ptr<AVFilterGraph, FilterGraphDeleter>;
using ResamplerPtr = std::unique_ptr<SwrContext, ResamplerDeleter>;
using ScalerPtr = std::unique_ptr<SwsContext, ScalerDeleter>;
using BufferRefPtr = std::unique_ptr<AVBufferRef, BufferRefDeleter>;

inline FramePtr makeFrame() {
    return FramePtr(av_frame_alloc());
}
inline PacketPtr makePacket() {
    return PacketPtr(av_packet_alloc());
}
inline CodecContextPtr makeCodecContext(const AVCodec* codec) {
    return CodecContextPtr(avcodec_alloc_context3(codec));
}
inline FilterGraphPtr makeFilterGraph() {
    return FilterGraphPtr(avfilter_graph_alloc());
}

} // namespace directorx::media
