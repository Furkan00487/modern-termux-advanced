#include <cassert>
#include <cstdio>

#include "../../main/cpp/lorie/glamor_root_ring.h"

int main() {
    const uint64_t ids[LORIE_GLAMOR_ROOT_RING_SIZE] = {101, 102, 103};

    // 1. First frame: write=0 just became lastPresented=0, renderer idle -> picks slot 1.
    assert(lorieGlamorRingPickNextSlot(0, 0, 0, ids) == 1);

    // 2. Renderer is reading slot 1 while slot 0 was just presented -> picks slot 2.
    assert(lorieGlamorRingPickNextSlot(0, 0, ids[1], ids) == 2);

    // 3. Renderer is reading slot 0 while slot 2 was just presented -> picks slot 1.
    assert(lorieGlamorRingPickNextSlot(2, 2, ids[0], ids) == 1);

    // 4. Renderer is reading the newly presented slot 1 -> skips 1, picks slot 2.
    assert(lorieGlamorRingPickNextSlot(1, 1, ids[1], ids) == 2);

    // 5. Invalid/uninitialized write index falls back to scanning from 0.
    assert(lorieGlamorRingPickNextSlot(-1, 0, ids[1], ids) == 2);

    // 6. Null buffer id array returns -1.
    assert(lorieGlamorRingPickNextSlot(0, 0, 0, nullptr) == -1);

    // 7. Skips empty (0) slots.
    const uint64_t partialIds[LORIE_GLAMOR_ROOT_RING_SIZE] = {101, 0, 103};
    assert(lorieGlamorRingPickNextSlot(0, 0, 0, partialIds) == 2);
    assert(lorieGlamorRingPickNextSlot(0, 0, partialIds[2], partialIds) == -1);

    // 8. 100-frame stress simulation: wait-free invariant holds on every transition.
    int writeSlot = 0;
    int lastPresented = -1;
    uint64_t readingId = 0;
    for (int frame = 0; frame < 100; frame++) {
        lastPresented = writeSlot;
        int nextSlot = lorieGlamorRingPickNextSlot(writeSlot, lastPresented, readingId, ids);
        assert(nextSlot >= 0 && nextSlot < LORIE_GLAMOR_ROOT_RING_SIZE);
        assert(nextSlot != lastPresented);
        assert(readingId == 0 || ids[nextSlot] != readingId);
        // Simulate renderer latching the latest frame on alternating ticks.
        if (frame % 2 == 0)
            readingId = ids[lastPresented];
        else if (frame % 3 == 0)
            readingId = 0;
        writeSlot = nextSlot;
    }

    // 9. Flip guard: skip root resolve/swap when root is flipped or has no damage.
    assert(lorieGlamorRingShouldResolveRoot(true, false, true));
    assert(!lorieGlamorRingShouldResolveRoot(true, true, true));
    assert(!lorieGlamorRingShouldResolveRoot(true, false, false));
    assert(!lorieGlamorRingShouldResolveRoot(false, false, true));

    // 10. Env flag parsing: NULL, "", and "0" are disabled; other values enabled.
    assert(!lorieGlamorEnvFlagEnabled(nullptr));
    assert(!lorieGlamorEnvFlagEnabled(""));
    assert(!lorieGlamorEnvFlagEnabled("0"));
    assert(lorieGlamorEnvFlagEnabled("1"));
    assert(lorieGlamorEnvFlagEnabled("true"));
    assert(lorieGlamorEnvFlagEnabled("01"));

    // 11. Shadow refresh policy: stable (-glamor) uses !shadowValid; extra (-glamor-extra) uses !shadowDirty.
    assert(lorieGlamorShouldRefreshShadow(false, false, false));
    assert(!lorieGlamorShouldRefreshShadow(false, true, false));
    assert(!lorieGlamorShouldRefreshShadow(false, true, true));
    assert(lorieGlamorShouldRefreshShadow(false, false, true));

    assert(lorieGlamorShouldRefreshShadow(true, false, false));
    assert(lorieGlamorShouldRefreshShadow(true, true, false));   // client drew new frame without ForRead
    assert(!lorieGlamorShouldRefreshShadow(true, true, true));   // uncommitted server writes in shadow
    assert(!lorieGlamorShouldRefreshShadow(true, false, true));

    // Scenario simulation in -glamor-extra mode:
    // ForReadback -> client writes frame 2 (no ForRead) -> ForReadback refreshes -> ForWrite refreshes ->
    // second ForWrite keeps pending shadow -> ForReadback reads dirty shadow -> ForRead flushes -> next ForReadback refreshes.
    bool shadowValid = false, shadowDirty = false;
    assert(lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty));  // Readback 1
    shadowValid = true;
    // Client draws frame 2 directly into imported AHB (no ForRead called)
    assert(lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty));  // Readback 2 sees fresh frame 2
    assert(lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty));  // Write 1 copies fresh frame 2
    shadowDirty = true;
    assert(!lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty)); // Write 2 preserves Write 1
    assert(!lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty)); // Readback 3 preserves Write 1+2
    shadowDirty = false;
    shadowValid = false;                                                     // ForRead flushed shadow -> fbo->tex
    assert(lorieGlamorShouldRefreshShadow(true, shadowValid, shadowDirty));  // Next Readback refreshes

    std::puts("glamor_root_ring_test: all 11 test groups passed");
    return 0;
}
