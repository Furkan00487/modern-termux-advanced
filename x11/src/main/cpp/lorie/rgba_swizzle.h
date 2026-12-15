#pragma once

#include <stdint.h>

typedef uint8_t lorieVec16 __attribute__((vector_size(16), aligned(4)));

/**
 * Swaps R and B channels of 32-bit pixels across a w x h rectangle.
 * Safe for in-place operation (dst == src) and 4-byte-aligned strides.
 */
static inline void lorieSwapRedBlue(uint32_t *dst, int dstStride, const uint32_t *src, int srcStride, int w, int h) {
#define LORIE_SWAP_RB(v) __builtin_shufflevector(v, v, 2, 1, 0, 3, 6, 5, 4, 7, 10, 9, 8, 11, 14, 13, 12, 15)
    for (; h > 0; h--, dst += dstStride, src += srcStride) {
        int x = 0;
        for (; x + 16 <= w; x += 16) {
            lorieVec16 v[4];
            for (int i = 0; i < 4; i++)
                v[i] = *(const lorieVec16 *) (src + x + i * 4);
            for (int i = 0; i < 4; i++)
                *(lorieVec16 *) (dst + x + i * 4) = LORIE_SWAP_RB(v[i]);
        }
        for (; x + 4 <= w; x += 4) {
            lorieVec16 v = *(const lorieVec16 *) (src + x);
            *(lorieVec16 *) (dst + x) = LORIE_SWAP_RB(v);
        }
        for (; x < w; x++)
            dst[x] = (src[x] & 0xff00ff00u) | ((src[x] >> 16) & 0xffu) | ((src[x] & 0xffu) << 16);
    }
#undef LORIE_SWAP_RB
}
