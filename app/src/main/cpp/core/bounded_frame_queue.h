#pragma once

#include <cerrno>
#include <cstddef>
#include <deque>
#include <limits>
#include <utility>

extern "C" {
#include <libavutil/error.h>
#include <libavutil/frame.h>
#include <libavutil/mem.h>
}

#include "ffmpeg_raii.h"

namespace directorx::media {

// Reverse filters require access to frames in reverse presentation order.
// This queue makes the memory ceiling explicit instead of allowing an
// unbounded vector of decoded frames to exhaust the Android process.
class BoundedFrameQueue final {
public:
    explicit BoundedFrameQueue(std::size_t byte_limit = 256U * 1024U * 1024U,
                               std::size_t frame_limit = 1800U) noexcept
        : byte_limit_(byte_limit), frame_limit_(frame_limit) {}

    BoundedFrameQueue(const BoundedFrameQueue&) = delete;
    BoundedFrameQueue& operator=(const BoundedFrameQueue&) = delete;

    int push(const AVFrame* frame) noexcept {
        if (frame == nullptr) return AVERROR(EINVAL);
        if (frames_.size() >= frame_limit_) return AVERROR(ENOBUFS);
        const std::size_t bytes = frameBytes(frame);
        if (bytes == 0 || bytes > byte_limit_ || used_bytes_ > byte_limit_ - bytes) {
            return AVERROR(ENOMEM);
        }
        AVFrame* clone = av_frame_clone(frame);
        if (clone == nullptr) return AVERROR(ENOMEM);
        frames_.emplace_back(clone);
        used_bytes_ += bytes;
        return 0;
    }

    FramePtr popBack() noexcept {
        if (frames_.empty()) return {};
        FramePtr result = std::move(frames_.back());
        frames_.pop_back();
        used_bytes_ -= frameBytes(result.get());
        return result;
    }

    bool empty() const noexcept { return frames_.empty(); }
    std::size_t size() const noexcept { return frames_.size(); }
    std::size_t usedBytes() const noexcept { return used_bytes_; }

private:
    static std::size_t frameBytes(const AVFrame* frame) noexcept {
        if (frame == nullptr) return 0;
        std::size_t total = 0;
        for (int i = 0; i < AV_NUM_DATA_POINTERS; ++i) {
            if (frame->buf[i] != nullptr) {
                const auto size = static_cast<std::size_t>(frame->buf[i]->size);
                if (size > std::numeric_limits<std::size_t>::max() - total) return 0;
                total += size;
            }
        }
        for (int i = 0; i < frame->nb_extended_buf; ++i) {
            if (frame->extended_buf != nullptr && frame->extended_buf[i] != nullptr) {
                const auto size = static_cast<std::size_t>(frame->extended_buf[i]->size);
                if (size > std::numeric_limits<std::size_t>::max() - total) return 0;
                total += size;
            }
        }
        return total;
    }

    std::deque<FramePtr> frames_;
    std::size_t byte_limit_;
    std::size_t frame_limit_;
    std::size_t used_bytes_ = 0;
};

} // namespace directorx::media
