#pragma once

#include <stdbool.h>
#include <stdint.h>

#define LORIE_GLAMOR_ROOT_RING_SIZE 3

/**
 * Picks the next writable slot in a triple-buffered glamor root ring.
 * Never selects lastPresented or the slot currently being sampled by Renderer (readingBufferId).
 * Starts scanning at (currentWrite + 1) % LORIE_GLAMOR_ROOT_RING_SIZE for round-robin rotation.
 *
 * Returns a slot index in [0, LORIE_GLAMOR_ROOT_RING_SIZE - 1], or -1 if slotBufferIds is NULL
 * or no valid free slot exists.
 */
static inline int lorieGlamorRingPickNextSlot(int currentWrite,
                                              int lastPresented,
                                              uint64_t readingBufferId,
                                              const uint64_t slotBufferIds[LORIE_GLAMOR_ROOT_RING_SIZE]) {
    if (!slotBufferIds)
        return -1;
    int start = (currentWrite >= 0 && currentWrite < LORIE_GLAMOR_ROOT_RING_SIZE)
                    ? (currentWrite + 1) % LORIE_GLAMOR_ROOT_RING_SIZE
                    : 0;
    for (int offset = 0; offset < LORIE_GLAMOR_ROOT_RING_SIZE; offset++) {
        int idx = (start + offset) % LORIE_GLAMOR_ROOT_RING_SIZE;
        uint64_t id = slotBufferIds[idx];
        if (id == 0)
            continue;
        if (idx == lastPresented)
            continue;
        if (readingBufferId != 0 && id == readingBufferId)
            continue;
        return idx;
    }
    return -1;
}

/**
 * Returns true when glamor must resolve or rotate the root buffer on damage.
 * Skipped when a fullscreen DRI3 window is currently flipped onto root.
 */
static inline bool lorieGlamorRingShouldResolveRoot(bool isGlamor,
                                                    bool isRootFlipped,
                                                    bool hasDamage) {
    return isGlamor && !isRootFlipped && hasDamage;
}

/**
 * Parses an opt-in environment variable value: NULL, empty, or "0" means disabled.
 */
static inline bool lorieGlamorEnvFlagEnabled(const char *val) {
    if (!val || val[0] == '\0')
        return false;
    if (val[0] == '0' && val[1] == '\0')
        return false;
    return true;
}

/**
 * Returns true when the shadow texture must be refreshed from the imported texture
 * before a readback or write. In -glamor-extra mode, any clean shadow (!shadowDirty) is refreshed
 * so frames drawn directly by the client into the imported AHardwareBuffer are never stale.
 */
static inline bool lorieGlamorShouldRefreshShadow(bool extraEnabled,
                                                  bool shadowValid,
                                                  bool shadowDirty) {
    return extraEnabled ? !shadowDirty : !shadowValid;
}
