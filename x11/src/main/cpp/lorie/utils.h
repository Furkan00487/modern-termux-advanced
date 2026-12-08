#pragma once
#include <link.h>
#include <string.h>
#include <sys/types.h>
#include <android/native_window.h>

const ElfW(Dyn) *dynamicSection(const dl_phdr_info *info);
void *findSymbol(const dl_phdr_info *info, const char *name, int type);

/* Calls fn for every loaded library with the given file name until it returns true; returns whether it did */
template <typename Fn> bool forEachLibrary(const char *name, Fn &&fn) {
    struct Context {
        const char *name;
        Fn &fn;
    } context = { name, fn };
    return dl_iterate_phdr([](dl_phdr_info *info, size_t, void *data) {
        auto *context = (Context*) data;
        const char *slash = info->dlpi_name ? strrchr(info->dlpi_name, '/') : nullptr;
        return slash && !strcmp(slash + 1, context->name) && context->fn(info) ? 1 : 0;
    }, &context) != 0;
}

/* Disconnects the producer connected to the window with the given NATIVE_WINDOW_API_*, also one that died while connected */
void disconnectWindow(ANativeWindow* window, int api);

/* Draws into the buffers of a Surface's own queue through libgui's android::Surface methods; failures are reported to stderr */
class SurfaceQueue {
public:
    bool create(ANativeWindow* window);
    void close();
    explicit operator bool() const { return surface != nullptr; }

    /* Returns an ANativeWindowBuffer ready to be drawn into */
    void* dequeue();
    bool queue(void* buffer);
    bool cancel(void* buffer);

private:
    ANativeWindow* window = nullptr;
    void* surface = nullptr;
};
