#pragma once

#include <cerrno>
#include <string>
#include <string_view>

namespace directorx::media {

// FFmpeg filtergraph option values use FFmpeg's single-quoted token syntax.
// Backslashes and single quotes must be escaped even inside a quoted token.
inline bool isSafeFilterPath(std::string_view path) noexcept {
    if (path.empty() || path.size() > 16 * 1024) return false;
    for (const unsigned char ch : path) {
        if (ch == 0 || ch == '\n' || ch == '\r') return false;
    }
    return true;
}

inline std::string quoteFilterValue(std::string_view value) {
    std::string quoted;
    quoted.reserve(value.size() + 2);
    quoted.push_back('\'');
    for (const char ch : value) {
        if (ch == '\\' || ch == '\'') quoted.push_back('\\');
        quoted.push_back(ch);
    }
    quoted.push_back('\'');
    return quoted;
}

inline bool buildSubtitleFilter(std::string_view subtitle_path,
                                std::string_view fonts_directory,
                                std::string* expression) {
    if (expression == nullptr || !isSafeFilterPath(subtitle_path) ||
        !isSafeFilterPath(fonts_directory)) return false;
    expression->assign("subtitles=filename=");
    expression->append(quoteFilterValue(subtitle_path));
    expression->append(":fontsdir=");
    expression->append(quoteFilterValue(fonts_directory));
    return true;
}

} // namespace directorx::media
