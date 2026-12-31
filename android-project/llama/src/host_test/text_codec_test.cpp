// Checks text_codec.h on any computer:
//   c++ -std=c++17 -O1 -Wall -Wextra -Werror -fsanitize=address,undefined -I ../main/cpp text_codec_test.cpp -o t && ./t
#include "text_codec.h"

#include <cstdio>
#include <vector>

using namespace text_codec;

static int failed = 0;

static void same(const char *what, const std::string &got, const std::string &want) {
    if (got == want) { return; }
    failed++;
    printf("FAILED %s\n  got: ", what);
    for (unsigned char c : got) { printf("%02x ", c); }
    printf("\n  want:");
    for (unsigned char c : want) { printf(" %02x", c); }
    printf("\n");
}

static void check(const char *what, bool ok) {
    if (!ok) { failed++; printf("FAILED %s\n", what); }
}

static std::string from_java(const std::u16string &s) {
    return to_utf8(reinterpret_cast<const uint16_t *>(s.data()), s.size());
}

/** What the app shows when a model writes [bytes] in pieces of [step]. */
static std::string shown(const std::string &bytes, size_t step, size_t *left = nullptr) {
    std::string held, out;
    for (size_t i = 0; i < bytes.size(); i += step) {
        held += bytes.substr(i, step);
        out += take_whole(held);
        check("at most three bytes are held back", held.size() <= 3);
    }
    if (left) { *left = held.size(); }
    return out;
}

int main() {
    const std::string bad = "\xEF\xBF\xBD";   // U+FFFD

    // Every character there is, both ways, however it's cut up.
    for (char32_t c = 1; c <= 0x10FFFF; c++) {
        if (c >= 0xD800 && c <= 0xDFFF) { continue; }
        std::string utf8;
        put_utf8(utf8, c);
        const std::u16string java = to_utf16(utf8);
        if (java.size() != (c >= 0x10000 ? 2u : 1u) || from_java(java) != utf8 || shown(utf8, 1) != utf8) {
            failed++;
            printf("FAILED U+%04X\n", (unsigned) c);
        }
    }
    const std::string mixed = "Gold \xF0\x9F\xA6\xA5 \xE9\xBB\x84\xE9\x87\x91 caf\xC3\xA9 \xF0\xA0\xAE\xB7";
    for (size_t step = 1; step <= 7; step++) { same("mixed text in pieces", shown(mixed, step), mixed); }

    // Text cut through an emoji by the app, and U+0000.
    same("the first half of a pair", from_java(std::u16string(u"a") + (char16_t) 0xD83E), "a" + bad);
    same("the second half of a pair", from_java(std::u16string(1, (char16_t) 0xDDA5) + u"b"), bad + "b");
    same("halves the wrong way round", from_java(std::u16string{ (char16_t) 0xDDA5, (char16_t) 0xD83E }), bad + bad);
    same("U+0000", from_java(std::u16string{ u'a', u'\0', u'b' }), "a" + bad + "b");

    // A byte that can't be part of a character never holds back what follows it.
    size_t left = 9;
    same("a stray byte", shown("a\xFF" "b", 1, &left), "a" + bad + "b");
    check("nothing is left after a stray byte", left == 0);
    same("a stray continuation byte", shown("a\x80" "b", 1), "a" + bad + "b");
    same("a character cut off by the next", shown("\xE9\xBB" "gold", 1), bad + "gold");
    same("a character cut off by another", shown("\xF0\x9F\xA6\xE9\x87\x91", 1), bad + "\xE9\x87\x91");
    same("an overlong slash", shown("\xC0\xAF", 1), bad + bad);
    same("a surrogate written as bytes", shown("\xED\xA0\xBE", 1), bad + bad + bad);
    same("past the last character", shown("\xF4\x90\x80\x80", 1), bad + bad + bad + bad);
    same("one still being written waits", shown("ok\xF0\x9F\xA6", 1, &left), "ok");
    check("its three bytes are kept", left == 3);

    // Any bytes at all: what's shown is always whole characters, the same however they're cut up.
    uint32_t seed = 1;
    for (int round = 0; round < 200000; round++) {
        std::string bytes;
        for (int i = 0; i < 12; i++) {
            seed = seed * 1664525u + 1013904223u;
            static const unsigned char likely[] = { 0x41, 0x80, 0xBF, 0xC3, 0xE0, 0xED, 0xF0, 0xF4, 0x90, 0x9F, 0xA0, 0xFF };
            bytes += (char) ((seed >> 28) < 12 ? likely[seed >> 28] : (seed >> 20) & 0xFF);
        }
        const std::string once = shown(bytes, 12);
        if (shown(bytes, 1) != once || shown(bytes, 5) != once) { failed++; printf("FAILED cut %d\n", round); break; }
        const std::u16string java = to_utf16(once);
        if (from_java(java) != once) { failed++; printf("FAILED round trip %d\n", round); break; }
    }

    if (failed) { printf("text_codec: %d failed\n", failed); } else { printf("text_codec: all passed\n"); }
    return failed ? 1 : 0;
}
