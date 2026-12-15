#include <cassert>
#include <cstdint>
#include <cstdio>
#include <vector>

#include "rgba_swizzle.h"

namespace {

constexpr uint32_t makePixel(uint8_t b0, uint8_t b1, uint8_t b2, uint8_t b3) {
    return static_cast<uint32_t>(b0) |
           (static_cast<uint32_t>(b1) << 8) |
           (static_cast<uint32_t>(b2) << 16) |
           (static_cast<uint32_t>(b3) << 24);
}

void testWidthsAndTailLoops() {
    const int widths[] = {1, 3, 4, 7, 15, 16, 17, 21};
    for (int w : widths) {
        const int h = 3;
        std::vector<uint32_t> src(w * h);
        std::vector<uint32_t> dst(w * h, 0);
        for (int i = 0; i < w * h; i++) {
            uint8_t r = static_cast<uint8_t>((i * 7 + 1) & 0xff);
            uint8_t g = static_cast<uint8_t>((i * 11 + 2) & 0xff);
            uint8_t b = static_cast<uint8_t>((i * 13 + 3) & 0xff);
            uint8_t a = static_cast<uint8_t>((i * 17 + 4) & 0xff);
            src[i] = makePixel(r, g, b, a);
        }

        lorieSwapRedBlue(dst.data(), w, src.data(), w, w, h);
        for (int i = 0; i < w * h; i++) {
            uint8_t r = static_cast<uint8_t>((i * 7 + 1) & 0xff);
            uint8_t g = static_cast<uint8_t>((i * 11 + 2) & 0xff);
            uint8_t b = static_cast<uint8_t>((i * 13 + 3) & 0xff);
            uint8_t a = static_cast<uint8_t>((i * 17 + 4) & 0xff);
            assert(dst[i] == makePixel(b, g, r, a));
        }

        // In-place round-trip restores original byte order.
        lorieSwapRedBlue(dst.data(), w, dst.data(), w, w, h);
        assert(dst == src);
    }
}

void testStrideAndSubregionPreservation() {
    const int srcStride = 10;
    const int dstStride = 12;
    const int w = 5;
    const int h = 4;
    const uint32_t kGuard = 0xDEADBEEFu;

    std::vector<uint32_t> src(srcStride * h, kGuard);
    std::vector<uint32_t> dst(dstStride * h, kGuard);

    for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) {
            src[y * srcStride + x] = makePixel(0x10 + x, 0x20 + y, 0x30 + x, 0xFF);
        }
    }

    lorieSwapRedBlue(dst.data(), dstStride, src.data(), srcStride, w, h);

    for (int y = 0; y < h; y++) {
        for (int x = 0; x < dstStride; x++) {
            uint32_t expected = (x < w)
                ? makePixel(0x30 + x, 0x20 + y, 0x10 + x, 0xFF)
                : kGuard;
            assert(dst[y * dstStride + x] == expected);
        }
    }
}

}  // namespace

int main() {
    testWidthsAndTailLoops();
    testStrideAndSubregionPreservation();
    std::puts("rgba_swizzle_test: all assertions passed");
    return 0;
}
