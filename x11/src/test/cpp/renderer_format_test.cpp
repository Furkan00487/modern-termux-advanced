#include <cassert>
#include <cstdio>

#include "../../main/cpp/lorie/renderer_format.h"

namespace {
constexpr uint8_t kLorieBufferFd = 2;
constexpr uint8_t kLorieBufferAhb = 3;

constexpr uint8_t kAhbFormatRgba8888 = 1;
constexpr uint8_t kAhbFormatRgbx8888 = 2;
constexpr uint8_t kAhbFormatBgra8888 = 5;
}  // namespace

int main() {
    // 1. Mali/Exynos root (R8G8B8X8 -> dstIsRgba=true) + external Chromium Vulkan AHB (R8G8B8A8=1).
    //    Chromium stores true [R,G,B,A]; root expects X11 [B,G,R] before redrawLocked .bgra display swizzle.
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgba8888, true, true) == 1);

    // 2. Adreno root (B8G8R8A8 -> dstIsRgba=false) + external Chromium Vulkan AHB (R8G8B8A8=1).
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgba8888, true, false) == 0);

    // 3. Internal Lorie AHB pixmap (R8G8B8X8=2, X11 CPU byte order) + Mali root (dstIsRgba=true).
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgbx8888, true, true) == 0);

    // 4. FD/SHM pixmap (B8G8R8A8=5 -> srcIsRgba=false) + Mali root (dstIsRgba=true).
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferFd, kAhbFormatBgra8888, false, true) == 1);

    // 5. FD/SHM pixmap (B8G8R8A8=5 -> srcIsRgba=false) + Adreno root (dstIsRgba=false).
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferFd, kAhbFormatBgra8888, false, false) == 0);

    // 6. Screen draw swizzle: external Vulkan AHB (R8G8B8A8=1) is already true RGBA -> no .bgra swap.
    assert(lorieShouldSwizzleScreenDraw(kLorieBufferAhb, kAhbFormatRgba8888, true) == 0);

    // 7. Screen draw swizzle: Lorie X11 root (R8G8B8X8=2) holds X11 BGRX -> needs .bgra swap.
    assert(lorieShouldSwizzleScreenDraw(kLorieBufferAhb, kAhbFormatRgbx8888, true) == 1);

    // 8. Screen draw swizzle: BGRA8888 (format 5, isRgba=false) -> no .bgra swap.
    assert(lorieShouldSwizzleScreenDraw(kLorieBufferAhb, kAhbFormatBgra8888, false) == 0);

    // 9. DRI3 modifier 1257 (rgbaContent=true) with R8G8B8X8=2 -> LorieBuffer_isRgba returns false:
    //    screen draw skips .bgra swizzle, and GPU copy to BGRX root swizzles into X11 order.
    assert(lorieShouldSwizzleScreenDraw(kLorieBufferAhb, kAhbFormatRgbx8888, false) == 0);
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgbx8888, false, true) == 1);
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgbx8888, false, false) == 0);

    // 10. DRI3 modifier 1257 (rgbaContent=true) with R8G8B8A8=1 -> LorieBuffer_isRgba returns false:
    //     both screen draw and GPU copy behave identically to format 1 without rgbaContent.
    assert(lorieShouldSwizzleScreenDraw(kLorieBufferAhb, kAhbFormatRgba8888, false) == 0);
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgba8888, false, true) == 1);
    assert(lorieShouldSwizzleGpuCopy(kLorieBufferAhb, kAhbFormatRgba8888, false, false) == 0);

    // 11. Glamor DRI3 import decisions:
    //     - modifier 1255 + R8G8B8A8 (format 1, isRgba=true): true RGBA -> do not swap, mark RGBA.
    assert(!lorieShouldSwapGlamorImport(kLorieBufferAhb, kAhbFormatRgba8888, true));
    assert(lorieShouldMarkGlamorImportRgba(kLorieBufferAhb, kAhbFormatRgba8888, false));
    //     - modifier 1255 + R8G8B8X8 (format 2, isRgba=true): X11 BGRX -> keep swap + shadow.
    assert(lorieShouldSwapGlamorImport(kLorieBufferAhb, kAhbFormatRgbx8888, true));
    assert(!lorieShouldMarkGlamorImportRgba(kLorieBufferAhb, kAhbFormatRgbx8888, false));
    //     - modifier 1257 + R8G8B8X8 (format 2, isRgba=false): explicit RGBA -> no swap, mark RGBA.
    assert(!lorieShouldSwapGlamorImport(kLorieBufferAhb, kAhbFormatRgbx8888, false));
    assert(lorieShouldMarkGlamorImportRgba(kLorieBufferAhb, kAhbFormatRgbx8888, true));
    //     - modifier 1255 + B8G8R8A8 (format 5, isRgba=false): no swap, do not mark RGBA.
    assert(!lorieShouldSwapGlamorImport(kLorieBufferAhb, kAhbFormatBgra8888, false));
    assert(!lorieShouldMarkGlamorImportRgba(kLorieBufferAhb, kAhbFormatBgra8888, false));

    std::puts("renderer_format_test: all 11 test groups passed");
    return 0;
}
