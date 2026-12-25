#pragma once

#include <cerrno>
#include <cstdio>
#include <string>
#include <utility>
#include <sys/stat.h>
#include <unistd.h>

namespace directorx::media {

// Owns a staging path. The destination is not touched until publish() succeeds.
// The caller must close the muxer and validate the staged artifact first.
class AtomicMediaOutput final {
public:
    AtomicMediaOutput(std::string temporary, std::string destination, bool overwrite)
        : temporary_(std::move(temporary)), destination_(std::move(destination)),
          overwrite_(overwrite) {
        if (temporary_.empty() || destination_.empty() || temporary_ == destination_) {
            valid_ = false;
            return;
        }
        struct stat temp_stat {};
        // Never adopt or delete a pre-existing path. A stale file, symlink, or
        // collision must fail closed rather than being reused as our staging file.
        if (lstat(temporary_.c_str(), &temp_stat) == 0 || errno != ENOENT) {
            valid_ = false;
            return;
        }
        if (!overwrite_) {
            struct stat destination_stat {};
            if (lstat(destination_.c_str(), &destination_stat) == 0 || errno != ENOENT) {
                valid_ = false;
                return;
            }
        }
        valid_ = true;
    }

    AtomicMediaOutput(const AtomicMediaOutput&) = delete;
    AtomicMediaOutput& operator=(const AtomicMediaOutput&) = delete;
    AtomicMediaOutput(AtomicMediaOutput&&) = delete;
    AtomicMediaOutput& operator=(AtomicMediaOutput&&) = delete;

    ~AtomicMediaOutput() {
        if (!published_ && !temporary_.empty()) unlink(temporary_.c_str());
    }

    bool valid() const noexcept { return valid_; }
    const std::string& path() const noexcept { return temporary_; }

    int publish() noexcept {
        if (!valid_ || published_) return -EINVAL;
        struct stat artifact {};
        // lstat is intentional: publishing a symlink, even one pointing at a
        // regular file, would escape the staging-file ownership contract.
        if (lstat(temporary_.c_str(), &artifact) != 0) return -errno;
        if (!S_ISREG(artifact.st_mode) || artifact.st_size <= 0) return -EINVAL;

        int result;
        if (overwrite_) {
            result = rename(temporary_.c_str(), destination_.c_str());
        } else {
            // link() is atomic and fails with EEXIST, preserving a destination
            // created concurrently after the initial preflight check.
            result = link(temporary_.c_str(), destination_.c_str());
            if (result == 0 && unlink(temporary_.c_str()) != 0) {
                // The final hard link is already complete; this is cleanup-only.
            }
        }
        if (result != 0) return -errno;
        published_ = true;
        return 0;
    }

private:
    std::string temporary_;
    std::string destination_;
    bool overwrite_ = false;
    bool valid_ = false;
    bool published_ = false;
};

} // namespace directorx::media
