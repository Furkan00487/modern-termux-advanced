#include <elf.h>
#include <errno.h>
#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <android/hardware_buffer.h>
#include "utils.h"

const ElfW(Dyn) *dynamicSection(const dl_phdr_info *info) {
    for (int i = 0; i < info->dlpi_phnum; i++)
        if (info->dlpi_phdr[i].p_type == PT_DYNAMIC)
            return (const ElfW(Dyn)*) (info->dlpi_addr + info->dlpi_phdr[i].p_vaddr);
    return nullptr;
}

/* Wine's find_symbol (loader/preloader.c) */
void *findSymbol(const dl_phdr_info *info, const char *var, int type) {
    auto elfHash = [](const char *name) {
        unsigned int hi, hash = 0;
        while (*name) {
            hash = (hash << 4) + (unsigned char) *name++;
            hi = hash & 0xf0000000;
            hash ^= hi;
            hash ^= hi >> 24;
        }
        return hash;
    };
    auto gnuHash = [](const char *name) {
        unsigned int h = 5381;
        while (*name)
            h = h * 33 + (unsigned char) *name++;
        return h;
    };
    const ElfW(Dyn) *dyn = dynamicSection(info);
    const ElfW(Sym) *symtab = nullptr;
    const Elf32_Word *hashtab = nullptr;
    const Elf32_Word *gnuHashtab = nullptr;
    const char *strings = nullptr;
    Elf32_Word idx;

    if (!dyn)
        return nullptr;

    while (dyn->d_tag) {
        if (dyn->d_tag == DT_STRTAB)
            strings = (const char*) (dyn->d_un.d_ptr + info->dlpi_addr);
        if (dyn->d_tag == DT_SYMTAB)
            symtab = (const ElfW(Sym)*) (dyn->d_un.d_ptr + info->dlpi_addr);
        if (dyn->d_tag == DT_HASH)
            hashtab = (const Elf32_Word*) (dyn->d_un.d_ptr + info->dlpi_addr);
        if (dyn->d_tag == DT_GNU_HASH)
            gnuHashtab = (const Elf32_Word*) (dyn->d_un.d_ptr + info->dlpi_addr);
        dyn++;
    }

    if (!symtab || !strings)
        return nullptr;

    if (gnuHashtab) {
        const unsigned int hash = gnuHash(var);
        const Elf32_Word nbuckets = gnuHashtab[0];
        const Elf32_Word symbias = gnuHashtab[1];
        const Elf32_Word nwords = gnuHashtab[2];
        const ElfW(Addr) *bitmask = (const ElfW(Addr)*) (gnuHashtab + 4);
        const Elf32_Word *buckets = (const Elf32_Word*) (bitmask + nwords);
        const Elf32_Word *chains = buckets + nbuckets - symbias;

        if (!(idx = buckets[hash % nbuckets]))
            return nullptr;
        do {
            if ((chains[idx] & ~1u) == (hash & ~1u) &&
                ELF32_ST_BIND(symtab[idx].st_info) == STB_GLOBAL &&
                ELF32_ST_TYPE(symtab[idx].st_info) == type &&
                !strcmp(strings + symtab[idx].st_name, var))
                goto found;
        } while (!(chains[idx++] & 1u));
    } else if (hashtab) {
        const unsigned int hash = elfHash(var);
        const Elf32_Word nbuckets = hashtab[0];
        const Elf32_Word *buckets = hashtab + 2;
        const Elf32_Word *chains = buckets + nbuckets;

        for (idx = buckets[hash % nbuckets]; idx; idx = chains[idx]) {
            if (ELF32_ST_BIND(symtab[idx].st_info) == STB_GLOBAL &&
                ELF32_ST_TYPE(symtab[idx].st_info) == type &&
                !strcmp(strings + symtab[idx].st_name, var))
                goto found;
        }
    }
    return nullptr;

found:
    return (void*) (symtab[idx].st_value + info->dlpi_addr);
}

static struct {
    void **vtable;
    int (*connect)(void *self, int api);
    int (*disconnect)(void *self, int api, int mode);
    int (*setBuffersFormat)(void *self, int format);
    int (*setUsage32)(void *self, uint32_t usage);
    int (*setUsage64)(void *self, uint64_t usage);
    int (*setSwapInterval)(void *self, int interval);
    int (*dequeueBuffer)(void *self, void **buffer, int *fence);
    int (*queueBuffer)(void *self, void *buffer, int fence);
    int (*cancelBuffer)(void *self, void *buffer, int fence);
} gui;

/* Resolves the android::Surface methods in the libgui the process already has; returns whether the requested capability set is ready */
static bool loadGui(bool requireQueue) {
    static int disconnectReady = -1, queueReady = -1;
    if (disconnectReady == 0)
        return false;

    static char missingDisconnect[256], missingQueue[512];
#define F(field, type, req, ...) \
        do { \
            const char *candidates[] = { __VA_ARGS__ }; \
            for (const char *name : candidates) \
                if (!*(void**) &gui.field) \
                    *(void**) &gui.field = findSymbol(library, name, type); \
            if (!gui.field && (req) == 1) { \
                strlcat(missingDisconnect, " ", sizeof(missingDisconnect)); \
                strlcat(missingDisconnect, candidates[0], sizeof(missingDisconnect)); \
            } else if (!gui.field && (req) == 2) { \
                strlcat(missingQueue, " ", sizeof(missingQueue)); \
                strlcat(missingQueue, candidates[0], sizeof(missingQueue)); \
            } \
        } while (0);

    if (disconnectReady == -1) {
        missingDisconnect[0] = '\0';
        bool present = forEachLibrary("libgui.so", [](const dl_phdr_info *library) {
            F(vtable, STT_OBJECT, 1, "_ZTVN7android7SurfaceE")
            F(disconnect, STT_FUNC, 1, "_ZN7android7Surface10disconnectEiNS_22IGraphicBufferProducer14DisconnectModeE", "_ZN7android7Surface10disconnectEi")
            return true;
        });
        if (!present) {
            fprintf(stderr, "libgui.so is not loaded in this process\n");
            gui = {};
            disconnectReady = queueReady = 0;
            return false;
        }
        if (*missingDisconnect) {
            fprintf(stderr, "libgui.so has no%s\n", missingDisconnect);
            gui = {};
            disconnectReady = queueReady = 0;
            return false;
        }
        disconnectReady = 1;
    }

    if (!requireQueue)
        return true;

    if (queueReady == -1) {
        missingQueue[0] = '\0';
        forEachLibrary("libgui.so", [](const dl_phdr_info *library) {
            F(connect, STT_FUNC, 2, "_ZN7android7Surface7connectEi")
            F(setBuffersFormat, STT_FUNC, 2, "_ZN7android7Surface16setBuffersFormatEi")
            F(setUsage32, STT_FUNC, 0, "_ZN7android7Surface8setUsageEj")
            F(setUsage64, STT_FUNC, 0, sizeof(long) == 8 ? "_ZN7android7Surface8setUsageEm" : "_ZN7android7Surface8setUsageEy")
            F(setSwapInterval, STT_FUNC, 0, "_ZN7android7Surface15setSwapIntervalEi")
            F(dequeueBuffer, STT_FUNC, 2, "_ZN7android7Surface13dequeueBufferEPP19ANativeWindowBufferPi")
            F(queueBuffer, STT_FUNC, 2, "_ZN7android7Surface11queueBufferEP19ANativeWindowBufferi")
            F(cancelBuffer, STT_FUNC, 2, "_ZN7android7Surface12cancelBufferEP19ANativeWindowBufferi")
            return true;
        });
        if (!gui.setUsage32 && !gui.setUsage64)
            strlcat(missingQueue, " android::Surface::setUsage", sizeof(missingQueue));
        if (*missingQueue) {
            fprintf(stderr, "SurfaceQueue: libgui.so has no%s\n", missingQueue);
            queueReady = 0;
        } else {
            if (!gui.setSwapInterval)
                fprintf(stderr, "SurfaceQueue: libgui.so has no android::Surface::setSwapInterval, dequeueBuffer may wait for the compositor\n");
            queueReady = 1;
        }
    }
#undef F
    return queueReady != 0;
}

/* Returns the android::Surface the window is a part of if it comes from the loaded libgui */
static void* guiSurface(ANativeWindow* window, bool requireQueue) {
    if (!window || !loadGui(requireQueue))
        return nullptr;
    for (int i = 1; i <= 8; i++)
        if (((void**) window)[-i] == gui.vtable + 2)
            return (void**) window - i;
    fprintf(stderr, "window %p is not an android::Surface of the loaded libgui.so\n", window);
    return nullptr;
}

void disconnectWindow(ANativeWindow* window, int api) {
    if (void* surface = guiSurface(window, false))
        gui.disconnect(surface, api, 0 /* DisconnectMode::Api */);
}

bool SurfaceQueue::create(ANativeWindow *nativeWindow) {
    surface = guiSurface(nativeWindow, true);
    if (!surface)
        return false;

    const uint64_t usage = AHARDWAREBUFFER_USAGE_GPU_FRAMEBUFFER | AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE;
    int status;
    if ((status = gui.connect(surface, 1 /* NATIVE_WINDOW_API_EGL */))) {
        fprintf(stderr, "SurfaceQueue: android::Surface::connect failed: %s\n", strerror(-status));
        surface = nullptr;
        return false;
    }
    if ((status = gui.setBuffersFormat(surface, WINDOW_FORMAT_RGBA_8888)))
        fprintf(stderr, "SurfaceQueue: android::Surface::setBuffersFormat failed: %s\n", strerror(-status));
    if ((status = gui.setUsage64 ? gui.setUsage64(surface, usage) : gui.setUsage32(surface, (uint32_t) usage)))
        fprintf(stderr, "SurfaceQueue: android::Surface::setUsage failed: %s\n", strerror(-status));
    if (gui.setSwapInterval && (status = gui.setSwapInterval(surface, 0)))
        fprintf(stderr, "SurfaceQueue: android::Surface::setSwapInterval failed: %s\n", strerror(-status));
    window = nativeWindow;
    ANativeWindow_acquire(window);
    return true;
}

void SurfaceQueue::close() {
    if (!surface)
        return;

    int status = gui.disconnect(surface, 1 /* NATIVE_WINDOW_API_EGL */, 0 /* DisconnectMode::Api */);
    if (status)
        fprintf(stderr, "SurfaceQueue: android::Surface::disconnect failed: %s\n", strerror(-status));
    ANativeWindow_release(window);
    window = nullptr;
    surface = nullptr;
}

void *SurfaceQueue::dequeue() {
    void *buffer = nullptr;
    int fence = -1;
    int status = gui.dequeueBuffer(surface, &buffer, &fence);
    if (status)
        return fprintf(stderr, "SurfaceQueue: android::Surface::dequeueBuffer failed: %s\n", strerror(-status)), nullptr;
    if (fence != -1) {
        struct pollfd p = { .fd = fence, .events = POLLIN, .revents = 0 };
        if (poll(&p, 1, 1000) != 1)
            fprintf(stderr, "SurfaceQueue: the fence of the dequeued buffer did not signal within a second\n");
        ::close(fence);
    }
    return buffer;
}

bool SurfaceQueue::queue(void *buffer) {
    int status = gui.queueBuffer(surface, buffer, -1);
    if (status)
        fprintf(stderr, "SurfaceQueue: android::Surface::queueBuffer failed: %s\n", strerror(-status));
    return !status;
}

bool SurfaceQueue::cancel(void *buffer) {
    int status = gui.cancelBuffer(surface, buffer, -1);
    if (status)
        fprintf(stderr, "SurfaceQueue: android::Surface::cancelBuffer failed: %s\n", strerror(-status));
    return !status;
}

extern "C" bool lorieReadAll(int fd, void* buf, size_t count) {
    char* p = (char*) buf;
    while (count > 0) {
        ssize_t n = read(fd, p, count);
        if (n < 0) {
            if (errno == EINTR)
                continue;
            return false;
        }
        if (n == 0)
            return false;
        p += n;
        count -= (size_t) n;
    }
    return true;
}

extern "C" bool lorieWriteAll(int fd, const void* buf, size_t count) {
    const char* p = (const char*) buf;
    while (count > 0) {
        ssize_t n = write(fd, p, count);
        if (n < 0) {
            if (errno == EINTR)
                continue;
            return false;
        }
        if (n == 0)
            return false;
        p += n;
        count -= (size_t) n;
    }
    return true;
}
