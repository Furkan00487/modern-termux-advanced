#pragma once

#include <android/hardware_buffer.h>
#include <android/native_window_jni.h>
#include <android/choreographer.h>
#include <android/log.h>

#include <stdbool.h>
#include <X11/Xdefs.h>
#include <X11/keysymdef.h>
#include <jni.h>
#include <screenint.h>
#include <errno.h>
#include <sys/socket.h>
#include "linux/input-event-codes.h"
#include "buffer.h"

#define PORT 7892
#define DOCUMENT_PORT_BASE 7900
#define MAGIC "0xDEADBEEF"
#define LORIE_MAX_CLIPBOARD_BYTES (16 * 1024 * 1024)

#ifdef __cplusplus
extern "C" {
#endif

struct lorie_shared_server_state;
struct lorie_renderer_state;

void lorieConfigureNotify(int width, int height, int framerate, size_t name_size, char* name);
void lorieEnableClipboardSync(Bool enable);
void lorieSendClipboardData(const char* data);
void lorieInitClipboard(void);
void lorieRequestClipboard(void);
void lorieHandleClipboardAnnounce(void);
void lorieHandleClipboardData(const char* data);
void lorieSetStylusEnabled(Bool enabled);
void lorieSyncLockKeysState(uint8_t state);
void lorieReleaseAllKeys(void);
void lorieWakeServer(void);
void lorieRecheckGpuCopies(void);
void lorieChoreographerFrameCallback(__unused long t, AChoreographer* d);
Bool lorieGlamorInit(ScreenPtr screen);
void lorieGlamorSetExtra(Bool enabled);
void lorieGlamorPublishRootSync(void);
void lorieGlamorWaitRootSync(void);
int lorieGlamorExportFence(void);
void lorieGlamorSwapRedBlue(unsigned int texture);
void lorieGlamorResolve(unsigned int sourceTexture, unsigned int destinationTexture, int width, int height, const void *boxes, int count, int flags);
void lorieGlamorAttachShadow(void *pixmap);
void lorieGlamorMarkRgba(void *pixmap);
void *lorieGlamorCreateTextureFbo(void *pixmap, unsigned int tex, int width, int height);
void lorieGlamorSwapPixmapFbo(void *pixmap, void *newFbo);
void *lorieGlamorDetachPixmapFbo(void *pixmap);
void lorieGlamorDestroyDetachedFbo(void *fbo);
void lorieGlamorDumpStats(void);
void lorieActivityConnected(void);
void lorieSendSharedServerState(int memfd);
void lorieRegisterBuffer(LorieBuffer* buffer);
void lorieUnregisterBuffer(LorieBuffer* buffer);
bool lorieConnectionAlive(int fd);
bool lorieReadAll(int fd, void* buf, size_t count);
bool lorieWriteAll(int fd, const void* buf, size_t count);
extern bool lorieDebugEnabled; // Set in activity.cpp's startLogcat, only called when TERMUX_X11_DEBUG=1.
bool lorieStartRenderer(struct lorie_shared_server_state* shared, struct lorie_renderer_state** state, int* gpu_present_disabled);
void lorieWakeRenderer(void);
void lorieSyncRootForGpu(uint64_t id);
void lorieSendShownChanged(void);
void lorieNotifyGpuCopyDone(void);
void lorieSetCursorVisible(Bool visible);
void lorieSendSyncReply(uint32_t serial);
void lorieSendHeartbeat(void);
void lorieSendScreenSaverState(Bool suspended);
void lorieSendScreenSaverReset(void);
void lorieSetDbusSleepInhibited(Bool inhibited);
void lorieFlushScreenSaverState(void);
void lorieTriggerScreenSaverReset(void);

typedef struct {
    uint16_t code; // Linux key code that does not fit into X keycode range.
    uint32_t keysym;
} lorieExtendedKey;
extern const lorieExtendedKey lorieExtendedKeys[];
extern const size_t lorieExtendedKeysCount;
void registerCmdEntryPointNatives(JNIEnv *env);
void lorieListenForKnocks(int port, const char *tag);

/* Sends the activity the broadcast offering it the X server, carrying the document tag set through setDocumentTag; implemented by CmdEntryPoint under app_process */
typedef struct {
    void (*sendBroadcast)(void);
    void (*sendBroadcastDelayed)(void);
    void (*setDocumentTag)(const char *tag);
} lorieServerHost;

/* Starts the X server thread with the given command line; vm is NULL without a JVM */
bool lorieStartServer(int argc, char **argv, JavaVM *vm, const lorieServerHost *host);
int lorieCreateXConnection(void);
int lorieCreateLogcatOutput(void);
void lorieReportFatalError(const char *message);
/* Both take over the reference to the window */
void lorieWindowChanged(ANativeWindow *window);
void lorieCursorWindowChanged(ANativeWindow *window);
bool lorieActivityIsConnected(void);

typedef enum {
    EVENT_UNKNOWN __unused = 0,
    EVENT_SHARED_SERVER_STATE,
    EVENT_VIEW_CHANGED,
    EVENT_SHOWN_CHANGED,
    EVENT_SCREEN_SIZE,
    EVENT_TOUCH,
    EVENT_MOUSE,
    EVENT_KEY,
    EVENT_STYLUS,
    EVENT_STYLUS_ENABLE,
    EVENT_UNICODE,
    EVENT_CLIPBOARD_ENABLE,
    EVENT_CLIPBOARD_ANNOUNCE,
    EVENT_CLIPBOARD_REQUEST,
    EVENT_CLIPBOARD_SEND,
    EVENT_WINDOW_FOCUS_CHANGED,
    EVENT_LOCK_KEYS_STATE,
    EVENT_SYNC,
    EVENT_SYNC_REPLY,
    EVENT_HEARTBEAT,
    EVENT_SCREENSAVER_STATE,
    EVENT_SCREENSAVER_RESET,
    EVENT_RING_BELL,
    EVENT_BELL_ENABLE,
} eventType;

typedef union {
    uint8_t type;
    struct {
        uint8_t t;
        uint16_t width, height, framerate;
        size_t name_size;
        char *name;
    } screenSize;
    struct {
        uint8_t t;
        uint16_t type, id, x, y;
    } touch;
    struct {
        uint8_t t;
        float x, y;
        uint8_t detail, down, relative;
    } mouse;
    struct {
        uint8_t t;
        uint16_t key;
        uint8_t state;
    } key;
    struct {
        uint8_t t;
        float x, y;
        uint16_t pressure;
        int8_t tilt_x, tilt_y;
        int16_t orientation;
        uint8_t buttons, eraser, mouse;
    } stylus;
    struct {
        uint8_t t, enable;
    } stylusEnable;
    struct {
        uint8_t t;
        uint32_t code;
    } unicode;
    struct {
        uint8_t t;
        uint8_t enable;
    } clipboardEnable;
    struct {
        uint8_t t;
        uint32_t count;
    } clipboardSend;
    struct {
        uint8_t t;
        uint8_t state; // bit0 = Caps Lock, bit1 = Num Lock, bit2 = Scroll Lock
    } lockKeysState;
    struct {
        uint8_t t;
        uint32_t serial;
    } sync;
    struct {
        uint8_t t;
        uint8_t suspended;
    } screenSaverState;
    struct {
        uint8_t t;
        uint8_t enable;
    } bellEnable;
} lorieEvent;

typedef struct { int16_t x1, y1, x2, y2; } LorieGpuCopyRect;

#define LORIE_GPU_COPY_MAX_RECTS 64
#define LORIE_GPU_COPY_QUEUE_CAPACITY 8

typedef struct {
    uint64_t serial;
    uint64_t srcBufferId;
    uint64_t dstBufferId;
    int16_t xOff, yOff;
    uint16_t numRects;
    LorieGpuCopyRect rects[LORIE_GPU_COPY_MAX_RECTS];
} LorieGpuCopyEntry;

struct lorie_renderer_state {
    /*
     * Reading/drawing root window in renderer the same time X server writes it can cause
     * tearing, texture garbling and other visual artifacts so we should block X server while we are drawing.
     */
    pthread_mutex_t lock;

    /*
     * Single-producer (X server, present_execute_copy)/single-consumer (renderer) ring buffer
     * of deferred GPU copies to be applied to the root window texture before it is drawn to screen.
     * X server only ever advances writeIndex, renderer only ever advances readIndex and completedSerial.
     */
    struct {
        volatile uint32_t writeIndex;
        volatile uint32_t readIndex;
        volatile uint64_t completedSerial;
        LorieGpuCopyEntry entries[LORIE_GPU_COPY_QUEUE_CAPACITY];
    } gpuCopyQueue;

    /* ID of root window texture to be drawn. */
    uint64_t rootWindowTextureID;

    /* ID of the glamor root ring buffer currently being sampled by Renderer (0 when idle). */
    volatile uint64_t glamorReadingBufferId;

    /* A signal to renderer to update root window texture content from shared fragment if needed */
    volatile uint8_t drawRequested;

    /* Rows of the fd-backed root window changed since the renderer uploaded them, one bit per row */
    uint64_t damagedRows[32768 / 64] __attribute__((aligned(8)));

    /* Renderer is waiting for `lock`, the X server hands it over when the current request is done */
    volatile uint32_t rendererWaiting;

    /* We should avoid triggering renderer if there is no output surface */
    volatile uint8_t surfaceAvailable;

    /*
     * We do not want to block the X server for an extended period; ideally, we would avoid blocking it at all.
     * However, if we don’t block the X server, it will overwrite root window memory fragment, causing tearing or frame distortion.
     * On some devices, there is no way to make EGL/GLES2 render a frame without calling eglSwapBuffers;
     * calls like glFinish, eglWaitGL, and eglWaitClient have no effect.
     * The only way to force EGL to render a frame and flush the command queue is by invoking eglSwapBuffers.
     * But eglSwapBuffers will not return until Android actually displays the frame.
     * Since we want to proceed as quickly as possible, waiting for the frame to be shown is not acceptable.
     *
     * Therefore, we set eglSwapInterval(dpy, 1), so that eglSwapBuffers does not block until the frame is displayed.
     * Even then, we do not want to waste GPU resources rendering more than one full-screen quad per vsync,
     * because that would spend GPU time on a frame that will never be shown.
     * To handle this, we use a waitForNextFrame flag, which we set after a successful render and clear from the AChoreographer’s frame callback.
     */
    volatile uint8_t waitForNextFrame;

    /* Needed to show FPS counter in logcat */
    volatile int renderedFrames;

    struct {
        // We should not allow updating cursor content the same time renderer draws it.
        // locking the mutex protecting the root window can cause waiting for the frame to be drawn which is unacceptable
        pthread_mutex_t lock;
        uint32_t bits[512*512]; // 1 megabyte should be enough for any cursor up to 512x512
        // Signals to renderer to update cursor's texture or its coordinates
        volatile uint8_t updated, moved, visible;
    } cursor;
};

/* Shared with the activity, so it must have the same layout in 32- and 64-bit processes */
struct lorie_shared_server_state {
    struct {
        uint32_t x, y, xhot, yhot, width, height;
    } cursor;

    /* Written by the activity, the renderer applies it on EVENT_VIEW_CHANGED */
    struct lorie_view {
        int32_t x, y, width, height, expectedWidth, expectedHeight, hiddenBottom;
        int32_t zoomPercent, filtering;
        // Source point a pinch wants kept at a given viewport fraction. Negative sourceX = no pinch.
        float pinchAnchorSourceX, pinchAnchorSourceY, pinchAnchorFracX, pinchAnchorFracY;
        uint8_t followCursorPan;
        uint8_t pad[3];
    } view;

    /* The part of the picture the renderer shows and where, the activity maps input with it */
    struct {
        int32_t x, y, width, height;
        float sourceLeft, sourceTop, sourceWidth, sourceHeight;
        volatile uint8_t reported; // EVENT_SHOWN_CHANGED is on its way
        uint8_t pad[3];
    } shown;
};

#ifdef __cplusplus
}
#endif

#ifdef __cplusplus
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <android/surface_control.h>
#include "list.h"
#include "utils.h"

static inline __always_inline bool lorieClearJniException(JNIEnv* env) {
    if (!env->ExceptionCheck())
        return false;

    env->ExceptionDescribe();
    env->ExceptionClear();
    return true;
}

class ImageWriter {
public:
    static void load(JNIEnv* env);

    bool create(JNIEnv* env, jobject surface);
    void close(JNIEnv* env);
    explicit operator bool() const { return writer != nullptr; }

    jobject dequeueImage(JNIEnv* env) const { return env->CallObjectMethod(writer, dequeueInputImage); }
    void queueImage(JNIEnv* env, jobject image) const { env->CallVoidMethod(writer, queueInputImage, image); }
    static void discardImage(JNIEnv* env, jobject image) { env->CallVoidMethod(image, closeImage); }

    static void* graphicBuffer(JNIEnv* env, jobject image);

private:
    static jclass writerClass;
    static jmethodID newInstance, closeWriter, dequeueInputImage, queueInputImage, closeImage;
    static jmethodID getHardwareBuffer, closeHardwareBuffer;
    static jfieldID nativeBufferField;

    jobject writer = nullptr;
};

struct Renderer : lorie_renderer_state {
    EGLDisplay egl_display = EGL_NO_DISPLAY;
    EGLContext ctx = EGL_NO_CONTEXT;
    EGLSurface defaultSfc = EGL_NO_SURFACE, sfc = EGL_NO_SURFACE;
    EGLConfig cfg = nullptr;
    ANativeWindow *defaultWin = nullptr, *win = nullptr;
    jobject surface = nullptr; // global ref, kept along with win so the Surface is released right when win is
    struct xorg_list addedBuffers{}, buffers{}, removedBuffers{};
    volatile jint filtering = GL_NEAREST;

    pthread_t thread = 0;
    bool initDone = false, legacyDrawingRequired = false;
    int* gpuPresentDisabled = nullptr;
    volatile bool windowChanged = false, cursorSurfaceChanged = false, viewportChanged = false;
    ANativeWindow* pendingWin = nullptr, *pendingCursorWindow = nullptr, *cursorWindow = nullptr;
    jobject pendingSurface = nullptr, pendingCursorSurface = nullptr, cursorSurface = nullptr;
    ImageWriter cursorWriter;
    SurfaceQueue cursorQueue;
    ASurfaceControl* cursorControl = nullptr;
    struct {
        void* buffer;
        EGLImageKHR image;
        GLuint texture;
    } cursorTargets[4]{};
    int nextCursorTarget = 0, drawnCursorW = -1, drawnCursorH = -1;
    GLuint cursorFbo = 0;
    volatile int viewportX = 0, viewportY = 0, viewportW = 0, viewportH = 0, expectedW = 0, expectedH = 0;
    volatile int hiddenBottom = 0;
    volatile int zoomPercent = 100;
    // Source point a pinch wants kept at a given viewport fraction. Negative sourceX = no pinch.
    volatile float pinchAnchorSourceX = -1.f, pinchAnchorSourceY = -1.f;
    volatile float pinchAnchorFracX = 0.5f, pinchAnchorFracY = 0.5f;
    volatile bool followCursorPan = true;
    float panSourceLeft = 0.f, panSourceTop = 0.f;
    float drawnSourceWidth = 0.f, drawnSourceHeight = 0.f, drawnScaleX = 0.f, drawnScaleY = 0.f;
    int drawnSurfaceW = 0, drawnSurfaceH = 0;
    float hiddenPanSourceTop = -1.f; // the vertical pan of the other keyboard state, negative until there was one
    bool bottomWasHidden = false;
    JNIEnv* rendererEnv = nullptr;
    JavaVM* jvm = nullptr; // Stashed by init() so initThread() can be reached via `this` from a plain (non-capturing) pthread_create callback.
    jmethodID surfaceRelease = nullptr, surfaceDestroy = nullptr;
    int reportedViewportX = -1, reportedViewportY = -1, reportedViewportW = -1, reportedViewportH = -1;
    float reportedSourceLeft = -1.f, reportedSourceTop = -1.f, reportedSourceWidth = -1.f, reportedSourceHeight = -1.f;

    pthread_mutex_t stateLock{};
    pthread_cond_t stateCond{};
    pthread_cond_t stateChangeFinishCond{};
    pthread_spinlock_t bufferLock{};
    struct lorie_shared_server_state* shared = nullptr;
    GLuint cursorTexture = 0;

    // FBO used to blit deferred Present "copy" entries (see lorieTryScheduleGpuCopy) into the root texture.
    GLuint gpuCopyFbo = 0;

    GLuint g_texture_program = 0, gv_pos = 0, gv_coords = 0;
    GLuint g_texture_program_bgra = 0, gv_pos_bgra = 0, gv_coords_bgra = 0;

    EGLint configAttribs[13] = {
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 0,
        EGL_NONE
    };

    // Formerly function-local statics; moved here for the same reason as everything else above -
    // they are per-instance state, not per-process.
    uint64_t dstSizeLogCount = 0, srcSizeLogCount = 0;
    uint64_t lastRequestedBufferId = 0;
    uint64_t uploadedBufferId = ~0ULL;

    bool init(JavaVM* vm, struct lorie_shared_server_state* sharedState, int* gpu_present_disabled);
    bool initGl();
    void* initThread();
    bool needsLegacyDrawing();
    void addBuffer(LorieBuffer* buf);
    void removeBuffer(uint64_t id);
    void setWindow(ANativeWindow* newWin, jobject jsfc);
    void applyView();
    void releaseWinAndSurface(ANativeWindow** anw, jobject* jsfc, EGLSurface* esfc);
    void refreshContext();
    void setCursorWindow(ANativeWindow* window, jobject surface);
    void closeCursorOutput();
    void refreshCursorOutput();
    void releaseCursorTargets();
    void* nextCursorBuffer(int w, int h);
    GLuint cursorTargetTexture(void* buffer);
    bool drawCursorImage(int w, int h);
    void updateCursor();
    void computePan(float cursorX, float cursorY, float sourceWidth, float sourceHeight, float* left, float* top) const;
    bool cursorNeedsRedraw() const;
    LorieBuffer* findBufferWithRetry(uint64_t id);
    uint64_t applyPendingGpuCopiesLocked();
    void applyPendingGpuCopies();
    void redrawLocked(bool* waitingForBuffers);
    void uploadDamagedRows(LorieBuffer* buffer);
    bool shouldWait(bool* waitingForBuffers);
    void threadLoop();
    void bindTexture(GLuint id) const;
    void notifyGpuCopyDone() const;
    void reportViewport(int dstX, int dstY, int dstW, int dstH, float left, float top, float width, float height);
    void drawRegion(GLuint id, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, uint8_t flip);
};
#endif

#ifdef __cplusplus
extern "C" {
#endif

static int android_to_linux_keycode[338] = {
        0, /* 0 */
        0, /* 1 */
        0, /* 2 */
        KEY_HOMEPAGE, /* 3 | ANDROID_KEYCODE_HOME */
        KEY_ESC, /* 4 | ANDROID_KEYCODE_BACK */
        KEY_PHONE, /* 5 | ANDROID_KEYCODE_CALL */
        0, /* 6 */
        KEY_0, /* 7 | ANDROID_KEYCODE_0 */
        KEY_1, /* 8 | ANDROID_KEYCODE_1 */
        KEY_2, /* 9 | ANDROID_KEYCODE_2 */
        KEY_3, /* 10 | ANDROID_KEYCODE_3 */
        KEY_4, /* 11 | ANDROID_KEYCODE_4 */
        KEY_5, /* 12 | ANDROID_KEYCODE_5 */
        KEY_6, /* 13 | ANDROID_KEYCODE_6 */
        KEY_7, /* 14 | ANDROID_KEYCODE_7 */
        KEY_8, /* 15 | ANDROID_KEYCODE_8 */
        KEY_9, /* 16 | ANDROID_KEYCODE_9 */
        KEY_KPASTERISK, /* 17 | ANDROID_KEYCODE_STAR */
        0, /* 18 */
        KEY_UP, /* 19 | ANDROID_KEYCODE_DPAD_UP */
        KEY_DOWN, /* 20 | ANDROID_KEYCODE_DPAD_DOWN */
        KEY_LEFT, /* 21 | ANDROID_KEYCODE_DPAD_LEFT */
        KEY_RIGHT, /* 22 | ANDROID_KEYCODE_DPAD_RIGHT */
        KEY_ENTER, /* 23 | ANDROID_KEYCODE_DPAD_CENTER */
        KEY_VOLUMEUP, /* 24 | ANDROID_KEYCODE_VOLUME_UP | XF86XK_AudioRaiseVolume */
        KEY_VOLUMEDOWN, /* 25 | ANDROID_KEYCODE_VOLUME_DOWN | XF86XK_AudioLowerVolume */
        KEY_POWER, /* 26 | ANDROID_KEYCODE_POWER */
        KEY_CAMERA, /* 27 | ANDROID_KEYCODE_CAMERA */
        KEY_CLEAR, /* 28 | ANDROID_KEYCODE_CLEAR */
        KEY_A, /* 29 | ANDROID_KEYCODE_A */
        KEY_B, /* 30 | ANDROID_KEYCODE_B */
        KEY_C, /* 31 | ANDROID_KEYCODE_C */
        KEY_D, /* 32 | ANDROID_KEYCODE_D */
        KEY_E, /* 33 | ANDROID_KEYCODE_E */
        KEY_F, /* 34 | ANDROID_KEYCODE_F */
        KEY_G, /* 35 | ANDROID_KEYCODE_G */
        KEY_H, /* 36 | ANDROID_KEYCODE_H */
        KEY_I, /* 37 | ANDROID_KEYCODE_I */
        KEY_J, /* 38 | ANDROID_KEYCODE_J */
        KEY_K, /* 39 | ANDROID_KEYCODE_K */
        KEY_L, /* 40 | ANDROID_KEYCODE_L */
        KEY_M, /* 41 | ANDROID_KEYCODE_M */
        KEY_N, /* 42 | ANDROID_KEYCODE_N */
        KEY_O, /* 43 | ANDROID_KEYCODE_O */
        KEY_P, /* 44 | ANDROID_KEYCODE_P */
        KEY_Q, /* 45 | ANDROID_KEYCODE_Q */
        KEY_R, /* 46 | ANDROID_KEYCODE_R */
        KEY_S, /* 47 | ANDROID_KEYCODE_S */
        KEY_T, /* 48 | ANDROID_KEYCODE_T */
        KEY_U, /* 49 | ANDROID_KEYCODE_U */
        KEY_V, /* 50 | ANDROID_KEYCODE_V */
        KEY_W, /* 51 | ANDROID_KEYCODE_W */
        KEY_X, /* 52 | ANDROID_KEYCODE_X */
        KEY_Y, /* 53 | ANDROID_KEYCODE_Y */
        KEY_Z, /* 54 | ANDROID_KEYCODE_Z */
        KEY_COMMA, /* 55 | ANDROID_KEYCODE_COMMA */
        KEY_DOT, /* 56 | ANDROID_KEYCODE_PERIOD */
        KEY_LEFTALT, /* 57 | ANDROID_KEYCODE_ALT_LEFT */
        KEY_RIGHTALT, /* 58 | ANDROID_KEYCODE_ALT_RIGHT */
        KEY_LEFTSHIFT, /* 59 | ANDROID_KEYCODE_SHIFT_LEFT */
        KEY_RIGHTSHIFT, /* 60 | ANDROID_KEYCODE_SHIFT_RIGHT */
        KEY_TAB, /* 61 | ANDROID_KEYCODE_TAB */
        KEY_SPACE, /* 62 | ANDROID_KEYCODE_SPACE */
        0, /* 63 */
        KEY_WWW, /* 64 | ANDROID_KEYCODE_EXPLORER */
        KEY_MAIL, /* 65 | ANDROID_KEYCODE_ENVELOPE */
        KEY_ENTER, /* 66 | ANDROID_KEYCODE_ENTER */
        KEY_BACKSPACE, /* 67 | ANDROID_KEYCODE_DEL */
        KEY_GRAVE, /* 68 | ANDROID_KEYCODE_GRAVE */
        KEY_MINUS, /* 69 | ANDROID_KEYCODE_MINUS */
        KEY_EQUAL, /* 70 | ANDROID_KEYCODE_EQUALS */
        KEY_LEFTBRACE, /* 71 | ANDROID_KEYCODE_LEFT_BRACKET */
        KEY_RIGHTBRACE, /* 72 | ANDROID_KEYCODE_RIGHT_BRACKET */
        KEY_BACKSLASH, /* 73 | ANDROID_KEYCODE_BACKSLASH */
        KEY_SEMICOLON, /* 74 | ANDROID_KEYCODE_SEMICOLON */
        KEY_APOSTROPHE, /* 75 | ANDROID_KEYCODE_APOSTROPHE */
        KEY_SLASH, /* 76 | ANDROID_KEYCODE_SLASH */
        0, /* 77 */
        0, /* 78 */
        KEY_MEDIA, /* 79 | ANDROID_KEYCODE_HEADSETHOOK */
        KEY_CAMERA_FOCUS, /* 80 | ANDROID_KEYCODE_FOCUS */
        KEY_KPPLUS, /* 81 | ANDROID_KEYCODE_PLUS */
        KEY_COMPOSE, /* 82 | ANDROID_KEYCODE_MENU */
        KEY_DASHBOARD, /* 83 | ANDROID_KEYCODE_NOTIFICATION */
        KEY_SEARCH, /* 84 | ANDROID_KEYCODE_SEARCH */
        KEY_PLAYPAUSE, /* 85 | ANDROID_KEYCODE_MEDIA_PLAY_PAUSE */
        KEY_STOPCD, /* 86 | ANDROID_KEYCODE_MEDIA_STOP */
        KEY_NEXTSONG, /* 87 | ANDROID_KEYCODE_MEDIA_NEXT */
        KEY_PREVIOUSSONG, /* 88 | ANDROID_KEYCODE_MEDIA_PREVIOUS */
        KEY_REWIND, /* 89 | ANDROID_KEYCODE_MEDIA_REWIND */
        KEY_FASTFORWARD, /* 90 | ANDROID_KEYCODE_MEDIA_FAST_FORWARD */
        KEY_MUTE, /* 91 | ANDROID_KEYCODE_MUTE */
        KEY_PAGEUP, /* 92 | ANDROID_KEYCODE_PAGE_UP */
        KEY_PAGEDOWN, /* 93 | ANDROID_KEYCODE_PAGE_DOWN */
        0, /* 94 */
        0, /* 95 */
        0, /* 96 */
        0, /* 97 */
        0, /* 98 */
        0, /* 99 */
        0, /* 100 */
        0, /* 101 */
        0, /* 102 */
        0, /* 103 */
        0, /* 104 */
        0, /* 105 */
        0, /* 106 */
        0, /* 107 */
        0, /* 108 */
        0, /* 109 */
        0, /* 110 */
        KEY_ESC, /* 111 | ANDROID_KEYCODE_ESCAPE */
        KEY_DELETE, /* 112 | ANDROID_KEYCODE_FORWARD_DEL */
        KEY_LEFTCTRL, /* 113 | ANDROID_KEYCODE_CTRL_LEFT */
        KEY_RIGHTCTRL, /* 114 | ANDROID_KEYCODE_CTRL_RIGHT */
        KEY_CAPSLOCK, /* 115 | ANDROID_KEYCODE_CAPS_LOCK */
        KEY_SCROLLLOCK, /* 116 | ANDROID_KEYCODE_SCROLL_LOCK */
        KEY_LEFTMETA, /* 117 | ANDROID_KEYCODE_META_LEFT */
        KEY_RIGHTMETA, /* 118 | ANDROID_KEYCODE_META_RIGHT */
        KEY_FN, /* 119 | ANDROID_KEYCODE_FUNCTION */
        KEY_PRINT, /* 120 | ANDROID_KEYCODE_SYSRQ */
        KEY_PAUSE, /* 121 | ANDROID_KEYCODE_BREAK */
        KEY_HOME, /* 122 | ANDROID_KEYCODE_MOVE_HOME */
        KEY_END, /* 123 | ANDROID_KEYCODE_MOVE_END */
        KEY_INSERT, /* 124 | ANDROID_KEYCODE_INSERT */
        KEY_FORWARD, /* 125 | ANDROID_KEYCODE_FORWARD */
        KEY_PLAYCD, /* 126 | ANDROID_KEYCODE_MEDIA_PLAY */
        KEY_PAUSECD, /* 127 | ANDROID_KEYCODE_MEDIA_PAUSE */
        KEY_CLOSECD, /* 128 | ANDROID_KEYCODE_MEDIA_CLOSE */
        KEY_EJECTCD, /* 129 | ANDROID_KEYCODE_MEDIA_EJECT */
        KEY_RECORD, /* 130 | ANDROID_KEYCODE_MEDIA_RECORD */
        KEY_F1, /* 131 | ANDROID_KEYCODE_F1 */
        KEY_F2, /* 132 | ANDROID_KEYCODE_F2 */
        KEY_F3, /* 133 | ANDROID_KEYCODE_F3 */
        KEY_F4, /* 134 | ANDROID_KEYCODE_F4 */
        KEY_F5, /* 135 | ANDROID_KEYCODE_F5 */
        KEY_F6, /* 136 | ANDROID_KEYCODE_F6 */
        KEY_F7, /* 137 | ANDROID_KEYCODE_F7 */
        KEY_F8, /* 138 | ANDROID_KEYCODE_F8 */
        KEY_F9, /* 139 | ANDROID_KEYCODE_F9 */
        KEY_F10, /* 140 | ANDROID_KEYCODE_F10 */
        KEY_F11, /* 141 | ANDROID_KEYCODE_F11 */
        KEY_F12, /* 142 | ANDROID_KEYCODE_F12 */
        KEY_NUMLOCK, /* 143 | ANDROID_KEYCODE_NUM_LOCK */
        KEY_KP0, /* 144 | ANDROID_KEYCODE_NUMPAD_0 */
        KEY_KP1, /* 145 | ANDROID_KEYCODE_NUMPAD_1 */
        KEY_KP2, /* 146 | ANDROID_KEYCODE_NUMPAD_2 */
        KEY_KP3, /* 147 | ANDROID_KEYCODE_NUMPAD_3 */
        KEY_KP4, /* 148 | ANDROID_KEYCODE_NUMPAD_4 */
        KEY_KP5, /* 149 | ANDROID_KEYCODE_NUMPAD_5 */
        KEY_KP6, /* 150 | ANDROID_KEYCODE_NUMPAD_6 */
        KEY_KP7, /* 151 | ANDROID_KEYCODE_NUMPAD_7 */
        KEY_KP8, /* 152 | ANDROID_KEYCODE_NUMPAD_8 */
        KEY_KP9, /* 153 | ANDROID_KEYCODE_NUMPAD_9 */
        KEY_KPSLASH, /* 154 | ANDROID_KEYCODE_NUMPAD_DIVIDE */
        KEY_KPASTERISK, /* 155 | ANDROID_KEYCODE_NUMPAD_MULTIPLY */
        KEY_KPMINUS, /* 156 | ANDROID_KEYCODE_NUMPAD_SUBTRACT */
        KEY_KPPLUS, /* 157 | ANDROID_KEYCODE_NUMPAD_ADD */
        KEY_KPDOT, /* 158 | ANDROID_KEYCODE_NUMPAD_DOT */
        KEY_KPCOMMA, /* 159 | ANDROID_KEYCODE_NUMPAD_COMMA */
        KEY_KPENTER, /* 160 | ANDROID_KEYCODE_NUMPAD_ENTER */
        KEY_KPEQUAL, /* 161 | ANDROID_KEYCODE_NUMPAD_EQUALS */
        KEY_KPLEFTPAREN, /* 162 | ANDROID_KEYCODE_NUMPAD_LEFT_PAREN */
        KEY_KPRIGHTPAREN, /* 163 | ANDROID_KEYCODE_NUMPAD_RIGHT_PAREN */
        KEY_MUTE, /* 164 | ANDROID_KEYCODE_VOLUME_MUTE */
        KEY_INFO, /* 165 | ANDROID_KEYCODE_INFO */
        KEY_CHANNELUP, /* 166 | ANDROID_KEYCODE_CHANNEL_UP */
        KEY_CHANNELDOWN, /* 167 | ANDROID_KEYCODE_CHANNEL_DOWN */
        KEY_ZOOMIN, /* 168 | ANDROID_KEYCODE_ZOOM_IN */
        KEY_ZOOMOUT, /* 169 | ANDROID_KEYCODE_ZOOM_OUT */
        KEY_TV, /* 170 | ANDROID_KEYCODE_TV */
        0, /* 171 */
        KEY_PROGRAM, /* 172 | ANDROID_KEYCODE_GUIDE */
        KEY_PVR, /* 173 | ANDROID_KEYCODE_DVR */
        KEY_BOOKMARKS, /* 174 | ANDROID_KEYCODE_BOOKMARK */
        KEY_SUBTITLE, /* 175 | ANDROID_KEYCODE_CAPTIONS */
        0, /* 176 */
        0, /* 177 */
        0, /* 178 */
        0, /* 179 */
        0, /* 180 */
        0, /* 181 */
        0, /* 182 */
        KEY_RED, /* 183 | ANDROID_KEYCODE_PROG_RED */
        KEY_GREEN, /* 184 | ANDROID_KEYCODE_PROG_GREEN */
        KEY_YELLOW, /* 185 | ANDROID_KEYCODE_PROG_YELLOW */
        KEY_BLUE, /* 186 | ANDROID_KEYCODE_PROG_BLUE */
        KEY_APPSELECT, /* 187 | ANDROID_KEYCODE_APP_SWITCH */
        0, /* 188 */
        0, /* 189 */
        0, /* 190 */
        0, /* 191 */
        0, /* 192 */
        0, /* 193 */
        0, /* 194 */
        0, /* 195 */
        0, /* 196 */
        0, /* 197 */
        0, /* 198 */
        0, /* 199 */
        0, /* 200 */
        0, /* 201 */
        0, /* 202 */
        0, /* 203 */
        KEY_LANGUAGE, /* 204 | ANDROID_KEYCODE_LANGUAGE_SWITCH */
        0, /* 205 */
        0, /* 206 */
        KEY_ADDRESSBOOK, /* 207 | ANDROID_KEYCODE_CONTACTS */
        KEY_CALENDAR, /* 208 | ANDROID_KEYCODE_CALENDAR */
        KEY_SOUND, /* 209 | ANDROID_KEYCODE_MUSIC */
        KEY_CALC, /* 210 | ANDROID_KEYCODE_CALCULATOR */
        KEY_ZENKAKUHANKAKU, /* 211 | ANDROID_KEYCODE_ZENKAKU_HANKAKU */
        KEY_HANJA, /* 212 | ANDROID_KEYCODE_EISU */
        KEY_MUHENKAN, /* 213 | ANDROID_KEYCODE_MUHENKAN */
        KEY_HENKAN, /* 214 | ANDROID_KEYCODE_HENKAN */
        KEY_KATAKANAHIRAGANA, /* 215 | ANDROID_KEYCODE_KATAKANA_HIRAGANA */
        KEY_YEN, /* 216 | ANDROID_KEYCODE_YEN */
        KEY_RO, /* 217 | ANDROID_KEYCODE_RO */
        KEY_HANGEUL, /* 218 | ANDROID_KEYCODE_KANA */
        KEY_ASSISTANT, /* 219 | ANDROID_KEYCODE_ASSIST */
        KEY_BRIGHTNESSDOWN, /* 220 | ANDROID_KEYCODE_BRIGHTNESS_DOWN */
        KEY_BRIGHTNESSUP, /* 221 | ANDROID_KEYCODE_BRIGHTNESS_UP */
        0, /* 222 */
        KEY_SLEEP, /* 223 | ANDROID_KEYCODE_SLEEP */
        KEY_WAKEUP, /* 224 | ANDROID_KEYCODE_WAKEUP */
        0, /* 225 */
        0, /* 226 */
        0, /* 227 */
        0, /* 228 */
        KEY_LAST, /* 229 | ANDROID_KEYCODE_LAST_CHANNEL */
        0, /* 230 */
        KEY_VOICECOMMAND, /* 231 | ANDROID_KEYCODE_VOICE_ASSIST */
        0, /* 232 */
        0, /* 233 */
        0, /* 234 */
        0, /* 235 */
        0, /* 236 */
        0, /* 237 */
        0, /* 238 */
        0, /* 239 */
        0, /* 240 */
        0, /* 241 */
        0, /* 242 */
        0, /* 243 */
        0, /* 244 */
        0, /* 245 */
        0, /* 246 */
        0, /* 247 */
        0, /* 248 */
        0, /* 249 */
        0, /* 250 */
        0, /* 251 */
        0, /* 252 */
        0, /* 253 */
        0, /* 254 */
        0, /* 255 */
        0, /* 256 */
        0, /* 257 */
        0, /* 258 */
        0, /* 259 */
        0, /* 260 */
        0, /* 261 */
        0, /* 262 */
        0, /* 263 */
        0, /* 264 */
        0, /* 265 */
        0, /* 266 */
        0, /* 267 */
        0, /* 268 */
        0, /* 269 */
        0, /* 270 */
        0, /* 271 */
        0, /* 272 */
        0, /* 273 */
        0, /* 274 */
        0, /* 275 */
        0, /* 276 */
        KEY_CUT, /* 277 | ANDROID_KEYCODE_CUT */
        KEY_COPY, /* 278 | ANDROID_KEYCODE_COPY */
        KEY_PASTE, /* 279 | ANDROID_KEYCODE_PASTE */
        0, /* 280 */
        0, /* 281 */
        0, /* 282 */
        0, /* 283 */
        0, /* 284 */
        KEY_REFRESH, /* 285 | ANDROID_KEYCODE_REFRESH */
        0, /* 286 */
        0, /* 287 */
        0, /* 288 */
        0, /* 289 */
        0, /* 290 */
        0, /* 291 */
        0, /* 292 */
        0, /* 293 */
        0, /* 294 */
        0, /* 295 */
        0, /* 296 */
        0, /* 297 */
        0, /* 298 */
        0, /* 299 */
        0, /* 300 */
        0, /* 301 */
        0, /* 302 */
        0, /* 303 */
        0, /* 304 */
        KEY_KBDILLUMDOWN, /* 305 | ANDROID_KEYCODE_KEYBOARD_BACKLIGHT_DOWN */
        KEY_KBDILLUMUP, /* 306 | ANDROID_KEYCODE_KEYBOARD_BACKLIGHT_UP */
        KEY_KBDILLUMTOGGLE, /* 307 | ANDROID_KEYCODE_KEYBOARD_BACKLIGHT_TOGGLE */
        0, /* 308 */
        0, /* 309 */
        0, /* 310 */
        0, /* 311 */
        KEY_SCALE, /* 312 | ANDROID_KEYCODE_RECENT_APPS */
        KEY_MACRO1, /* 313 | ANDROID_KEYCODE_MACRO_1 */
        KEY_MACRO2, /* 314 | ANDROID_KEYCODE_MACRO_2 */
        KEY_MACRO3, /* 315 | ANDROID_KEYCODE_MACRO_3 */
        KEY_MACRO4, /* 316 | ANDROID_KEYCODE_MACRO_4 */
        KEY_EMOJI_PICKER, /* 317 | ANDROID_KEYCODE_EMOJI_PICKER */
        0, /* 318 */
        0, /* 319 */
        0, /* 320 */
        0, /* 321 */
        0, /* 322 */
        0, /* 323 */
        0, /* 324 */
        0, /* 325 */
        KEY_F13, /* 326 | ANDROID_KEYCODE_F13 */
        KEY_F14, /* 327 | ANDROID_KEYCODE_F14 */
        KEY_F15, /* 328 | ANDROID_KEYCODE_F15 */
        KEY_F16, /* 329 | ANDROID_KEYCODE_F16 */
        KEY_F17, /* 330 | ANDROID_KEYCODE_F17 */
        KEY_F18, /* 331 | ANDROID_KEYCODE_F18 */
        KEY_F19, /* 332 | ANDROID_KEYCODE_F19 */
        KEY_F20, /* 333 | ANDROID_KEYCODE_F20 */
        KEY_F21, /* 334 | ANDROID_KEYCODE_F21 */
        KEY_F22, /* 335 | ANDROID_KEYCODE_F22 */
        KEY_F23, /* 336 | ANDROID_KEYCODE_F23 */
        KEY_F24, /* 337 | ANDROID_KEYCODE_F24 */
};

#ifdef __cplusplus
}
#endif
