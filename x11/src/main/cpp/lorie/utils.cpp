#include <elf.h>
#include <stdio.h>
#include <string.h>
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
    int (*disconnect)(void *self, int api, int mode);
} gui;

/* Resolves the android::Surface methods in the libgui the process already has; returns whether disconnectWindow can work */
static bool loadGui() {
    static int loaded = -1;
    if (loaded != -1)
        return loaded != 0;

    static char missing[256];
    missing[0] = '\0';
    bool present = forEachLibrary("libgui.so", [](const dl_phdr_info *library) {
#define F(field, type, ...) \
        do { \
            const char *candidates[] = { __VA_ARGS__ }; \
            for (const char *name : candidates) \
                if (!*(void**) &gui.field) \
                    *(void**) &gui.field = findSymbol(library, name, type); \
            if (!gui.field) { \
                strlcat(missing, " ", sizeof(missing)); \
                strlcat(missing, candidates[0], sizeof(missing)); \
            } \
        } while (0);
        F(vtable, STT_OBJECT, "_ZTVN7android7SurfaceE")
        F(disconnect, STT_FUNC, "_ZN7android7Surface10disconnectEiNS_22IGraphicBufferProducer14DisconnectModeE", "_ZN7android7Surface10disconnectEi")
#undef F
        return true;
    });
    if (!present)
        fprintf(stderr, "libgui.so is not loaded in this process\n");
    else if (*missing)
        fprintf(stderr, "libgui.so has no%s\n", missing);
    if (!present || *missing)
        gui = {};
    return (loaded = (present && !*missing) ? 1 : 0) != 0;
}

/* Returns the android::Surface the window is a part of if it comes from the loaded libgui */
static void* guiSurface(ANativeWindow* window) {
    if (!loadGui())
        return nullptr;
    for (int i = 1; i <= 8; i++)
        if (((void**) window)[-i] == gui.vtable + 2)
            return (void**) window - i;
    fprintf(stderr, "window %p is not an android::Surface of the loaded libgui.so\n", window);
    return nullptr;
}

void disconnectWindow(ANativeWindow* window, int api) {
    if (void* surface = guiSurface(window))
        gui.disconnect(surface, api, 0 /* DisconnectMode::Api */);
}
