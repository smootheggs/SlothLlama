// (2.95.11) Text between Java and llama.cpp. Java's strings are UTF-16 and llama.cpp's are UTF-8;
// JNI's own "UTF" calls use neither (modified UTF-8: a character outside the basic plane, such as an
// emoji, is two three-byte halves, and U+0000 is two bytes). Android has let real UTF-8 through both
// ways, but its source calls that a bug to fix, so the app converts for itself.
// No JNI or llama.cpp in here: host_test/ checks it on any computer.
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

namespace text_codec {

constexpr char32_t REPLACEMENT = 0xFFFD;

inline void put_utf8(std::string &out, char32_t c) {
    if (c < 0x80) {
        out += (char) c;
    } else if (c < 0x800) {
        out += (char) (0xC0 | (c >> 6));
        out += (char) (0x80 | (c & 0x3F));
    } else if (c < 0x10000) {
        out += (char) (0xE0 | (c >> 12));
        out += (char) (0x80 | ((c >> 6) & 0x3F));
        out += (char) (0x80 | (c & 0x3F));
    } else {
        out += (char) (0xF0 | (c >> 18));
        out += (char) (0x80 | ((c >> 12) & 0x3F));
        out += (char) (0x80 | ((c >> 6) & 0x3F));
        out += (char) (0x80 | (c & 0x3F));
    }
}

/** UTF-16 as UTF-8. Half of a pair (text cut through an emoji) and U+0000 become U+FFFD. */
inline std::string to_utf8(const uint16_t *s, size_t n) {
    std::string out;
    out.reserve(n + n / 2);
    for (size_t i = 0; i < n; i++) {
        char32_t c = s[i];
        if (c >= 0xD800 && c <= 0xDBFF && i + 1 < n && s[i + 1] >= 0xDC00 && s[i + 1] <= 0xDFFF) {
            c = 0x10000 + ((c - 0xD800) << 10) + (s[++i] - 0xDC00);
        } else if (c == 0 || (c >= 0xD800 && c <= 0xDFFF)) {
            c = REPLACEMENT;
        }
        put_utf8(out, c);
    }
    return out;
}

/** What [read_character] found at a place in some bytes. */
struct character {
    char32_t code;   // U+FFFD when the bytes aren't a character
    size_t length;   // bytes it takes (at least 1), or 0 when it's cut short by the end
};

/**
 * The character at [s][at] (at < n). Strict: no overlong forms, no surrogates, nothing past
 * U+10FFFF. Bytes that can't begin or go on as a character are one U+FFFD, up to the first byte
 * that doesn't belong to it. Length 0: right so far, but its end hasn't come yet.
 */
inline character read_character(const char *s, size_t n, size_t at) {
    const auto byte = [&](size_t i) { return (unsigned char) s[at + i]; };
    const unsigned char first = byte(0);
    if (first < 0x80) { return { first, 1 }; }
    size_t length;
    char32_t code;
    unsigned char low = 0x80, high = 0xBF;   // what the second byte may be
    if (first >= 0xC2 && first <= 0xDF) { length = 2; code = first & 0x1F; }
    else if (first >= 0xE0 && first <= 0xEF) {
        length = 3; code = first & 0x0F;
        if (first == 0xE0) { low = 0xA0; }
        if (first == 0xED) { high = 0x9F; }
    } else if (first >= 0xF0 && first <= 0xF4) {
        length = 4; code = first & 0x07;
        if (first == 0xF0) { low = 0x90; }
        if (first == 0xF4) { high = 0x8F; }
    } else {
        return { REPLACEMENT, 1 };
    }
    for (size_t i = 1; i < length; i++) {
        if (at + i >= n) { return { REPLACEMENT, 0 }; }
        const unsigned char b = byte(i);
        if (b < (i == 1 ? low : 0x80) || b > (i == 1 ? high : 0xBF)) { return { REPLACEMENT, i }; }
        code = (code << 6) | (b & 0x3F);
    }
    return { code, length };
}

/** UTF-8 as UTF-16; anything that isn't a character becomes U+FFFD. */
inline std::u16string to_utf16(const std::string &s) {
    std::u16string out;
    out.reserve(s.size());
    for (size_t at = 0; at < s.size();) {
        const character c = read_character(s.data(), s.size(), at);
        if (c.code >= 0x10000) {
            out += (char16_t) (0xD800 + ((c.code - 0x10000) >> 10));
            out += (char16_t) (0xDC00 + ((c.code - 0x10000) & 0x3FF));
        } else {
            out += (char16_t) c.code;
        }
        if (c.length == 0) { break; }   // cut short: one U+FFFD for what there is of it
        at += c.length;
    }
    return out;
}

/**
 * Takes the whole characters off the front of [held], the bytes a model has written so far. A
 * character still being written stays in [held] (three bytes at most); a byte that can't be part
 * of one goes out as U+FFFD, so it never holds back what comes after it.
 */
inline std::string take_whole(std::string &held) {
    std::string out;
    size_t at = 0;
    while (at < held.size()) {
        const character c = read_character(held.data(), held.size(), at);
        if (c.length == 0) { break; }
        put_utf8(out, c.code == 0 ? REPLACEMENT : c.code);
        at += c.length;
    }
    held.erase(0, at);
    return out;
}

} // namespace text_codec
