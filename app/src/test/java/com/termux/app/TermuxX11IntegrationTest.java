package com.termux.app;

import com.termux.x11.CmdEntryPoint;
import com.termux.x11.LorieApp;
import org.junit.Test;
import java.io.File;
import static org.junit.Assert.*;

public class TermuxX11IntegrationTest {
    @Test
    public void testLorieAppUsesIsolatedPreferencesName() {
        assertEquals("com.termux.x11_preferences", LorieApp.X11_PREFS_NAME);
    }

    @Test
    public void testResolveNativeLibraryPathPrefersExistingSymlinkOrNativeDir() throws Exception {
        File tempLib = File.createTempFile("libXlorie", ".so");
        tempLib.deleteOnExit();
        String resolved = CmdEntryPoint.resolveNativeLibraryPathFromCandidates(
            tempLib.getAbsolutePath(), "/nonexistent/libXlorie.so", null
        );
        assertEquals(tempLib.getAbsolutePath(), resolved);
    }

    @Test
    public void testTermuxX11ScriptDoesNotRequireLoaderApkAndUsesCmdEntryPoint() {
        String script = TermuxInstaller.getTermuxX11ScriptContent(true);
        assertFalse(script.contains("loader.apk"));
        assertTrue(script.contains("com.termux.x11.CmdEntryPoint"));
        assertTrue(script.contains("/data/data/com.termux/files/usr/libexec/termux-x11/base.apk"));
        assertTrue(script.contains("env -u LD_LIBRARY_PATH -u LD_PRELOAD /system/bin/pm path com.termux"));
        assertTrue(script.contains("unset LD_LIBRARY_PATH LD_PRELOAD"));
    }

    @Test
    public void testTermuxX11PreferenceScriptUsesDirectReceiverMain() {
        String script = TermuxInstaller.getTermuxX11PreferenceScriptContent(true);
        assertFalse(script.contains("loader.apk"));
        assertTrue(script.contains("com.termux.x11.LoriePreferences\\$Receiver"));
        assertTrue(script.contains("-p\" \"com.termux\""));
        assertTrue(script.contains("unset LD_LIBRARY_PATH LD_PRELOAD"));
        assertTrue(script.contains("\"env\" \"-u\" \"LD_LIBRARY_PATH\" \"-u\" \"LD_PRELOAD\" \"am\""));
    }

    @Test
    public void testTermuxApplicationExtendsLorieApp() {
        assertTrue(LorieApp.class.isAssignableFrom(TermuxApplication.class));
    }

    @Test
    public void testModernTermuxMotdContentContainsBrandAndCommands() {
        String motd = TermuxInstaller.getModernTermuxMotdContent(true);
        assertTrue(motd.contains("MODERN TERMUX'A HOŞ GELDİN!"));
        assertTrue(motd.contains("pkg search <sorgu>"));
        assertTrue(motd.contains("pkg install <paket>"));
        assertTrue(motd.contains("https://github.com/Furkan00487/modern-termux-advanced"));
        assertFalse(motd.contains("Welcome to Termux!"));
        assertFalse(motd.contains("pkg install x11-repo"));
    }

    @Test
    public void testEnsureModernTermuxMotdFileUpdatesLegacyMotd() throws Exception {
        File tempMotd = File.createTempFile("test_motd", ".txt");
        tempMotd.deleteOnExit();

        String legacyMotd = "Welcome to Termux!\nDocs: https://termux.dev/docs\nSubscribing to additional repositories:\n - X11: pkg install x11-repo\n";
        java.nio.file.Files.write(tempMotd.toPath(), legacyMotd.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TermuxInstaller.ensureModernTermuxMotdFile(tempMotd, true);

        String updated = new String(java.nio.file.Files.readAllBytes(tempMotd.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(updated.contains("MODERN TERMUX'A HOŞ GELDİN!"));
        assertFalse(updated.contains("Welcome to Termux!"));
        assertFalse(updated.contains("pkg install x11-repo"));
    }

    @Test
    public void testEnsureModernTermuxMotdFileCreatesIfMissing() throws Exception {
        File tempDir = File.createTempFile("test_etc", "");
        tempDir.delete();
        tempDir.mkdirs();
        tempDir.deleteOnExit();

        File missingMotd = new File(tempDir, "motd");
        TermuxInstaller.ensureModernTermuxMotdFile(missingMotd, true);

        assertTrue(missingMotd.exists());
        String content = new String(java.nio.file.Files.readAllBytes(missingMotd.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("MODERN TERMUX'A HOŞ GELDİN!"));
    }

    @Test
    public void testNotificationDrawablesExist() {
        assertTrue(com.termux.R.drawable.ic_service_notification != 0);
        assertTrue(com.termux.x11.R.drawable.ic_x11_icon != 0);
    }

    @Test
    public void testDynamicX11NotificationIconState() {
        assertFalse(TermuxService.isX11Active());
        TermuxService.setX11Active(true, null);
        assertTrue(TermuxService.isX11Active());
        TermuxService.setX11Active(false, null);
        assertFalse(TermuxService.isX11Active());
    }

    @Test
    public void testTermuxMotdRefreshScriptContent() {
        String script = TermuxInstaller.getTermuxMotdRefreshScriptContent(true);
        assertTrue(script.contains("com.termux.motd"));
        assertTrue(script.contains("[HATA]"));
        assertTrue(script.contains("dyn-motd.sh"));
        assertTrue(script.contains("exit 1"));
    }

    @Test
    public void testHardwareAccelerationPreferenceDefinitionInXml() throws Exception {
        File prefXml = new File("../x11/src/main/res/xml/preferences.xml");
        if (!prefXml.exists()) prefXml = new File("x11/src/main/res/xml/preferences.xml");
        assertTrue("preferences.xml exists", prefXml.exists());
        String content = new String(java.nio.file.Files.readAllBytes(prefXml.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("hardwareAcceleration"));
        assertTrue(content.contains("app:defaultValue=\"true\""));
        assertTrue(content.contains("@string/lorie_pref_hardware_acceleration"));
    }

    @Test
    public void testHardwareAccelerationFlagPathConstant() {
        assertEquals("/data/data/com.termux/files/usr/tmp/.lorie_hwaccel", com.termux.x11.LoriePreferences.HW_ACCEL_FLAG_PATH);
    }

    @Test
    public void testTermuxX11EnvScriptContentContainsZinkAndFallback() {
        String script = TermuxInstaller.getTermuxX11EnvScriptContent();
        assertTrue(script.contains("GALLIUM_DRIVER=zink"));
        assertTrue(script.contains("MESA_LOADER_DRIVER_OVERRIDE=zink"));
        assertTrue(script.contains("/system/lib64/libvulkan.so"));
        assertTrue(script.contains("/dev/kgsl-3d0"));
        assertTrue(script.contains("LIBGL_DRI3_ENABLE=1"));
        assertTrue(script.contains("TERMUX_X11_AHB_DRI3=1"));
        assertTrue(script.contains(".lorie_hwaccel"));
        assertTrue(script.contains("llvmpipe"));
    }

    @Test
    public void testModernTermuxX11ProfileContentAutoInjectsWhenX11Active() {
        String profile = TermuxInstaller.getModernTermuxX11ProfileContent();
        assertTrue(profile.contains("GALLIUM_DRIVER=zink"));
        assertTrue(profile.contains("MESA_LOADER_DRIVER_OVERRIDE=zink"));
        assertTrue(profile.contains("/dev/kgsl-3d0"));
        assertTrue(profile.contains("LIBGL_DRI3_ENABLE=1"));
        assertTrue(profile.contains("TERMUX_X11_AHB_DRI3=1"));
        assertTrue(profile.contains(".lorie_hwaccel"));
    }

    @Test
    public void testEnsureHardwareAccelFlagSeededRespectsExistingPreference() throws Exception {
        File tempDir = java.nio.file.Files.createTempDirectory("hwaccel_seed_test").toFile();
        tempDir.deleteOnExit();
        File flagFile = new File(tempDir, "tmp/.lorie_hwaccel");

        // Seeds "1\n" when absent
        TermuxInstaller.ensureHardwareAccelFlagSeeded(flagFile);
        assertTrue(flagFile.exists());
        assertEquals("1\n", new String(java.nio.file.Files.readAllBytes(flagFile.toPath()), java.nio.charset.StandardCharsets.UTF_8));

        // Preserves existing "0\n" preference without overwriting
        java.nio.file.Files.write(flagFile.toPath(), "0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        TermuxInstaller.ensureHardwareAccelFlagSeeded(flagFile);
        assertEquals("0\n", new String(java.nio.file.Files.readAllBytes(flagFile.toPath()), java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    public void testAppendHardwareAccelArgsSyncsDisableGpuPresentFlag() {
        String[] base = new String[] {":0"};
        assertArrayEquals(base, CmdEntryPoint.appendHardwareAccelArgs(base, true));

        String[] disabled = CmdEntryPoint.appendHardwareAccelArgs(base, false);
        assertArrayEquals(new String[] {":0", "-disable-gpu-present"}, disabled);

        // Should not duplicate if already specified on CLI
        assertArrayEquals(disabled, CmdEntryPoint.appendHardwareAccelArgs(disabled, false));

        // Should tolerate null input
        assertArrayEquals(new String[] {"-disable-gpu-present"}, CmdEntryPoint.appendHardwareAccelArgs(null, false));
    }

    @Test
    public void testManifestDeclaresOptionalVulkanAndHardwareAcceleration() throws Exception {
        File manifest = new File("src/main/AndroidManifest.xml");
        if (!manifest.exists()) manifest = new File("app/src/main/AndroidManifest.xml");
        assertTrue("AndroidManifest.xml exists", manifest.exists());
        String content = new String(java.nio.file.Files.readAllBytes(manifest.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("android.hardware.vulkan.level"));
        assertTrue(content.contains("android.hardware.vulkan.version"));
        assertTrue(content.contains("android:hardwareAccelerated=\"true\""));
    }

    @Test
    public void testXserverCmakeDefinesAbgrFourccForAhbDri3() throws Exception {
        File cmake = new File("../x11/src/main/cpp/recipes/xserver.cmake");
        if (!cmake.exists()) cmake = new File("x11/src/main/cpp/recipes/xserver.cmake");
        assertTrue("xserver.cmake exists", cmake.exists());
        String content = new String(java.nio.file.Files.readAllBytes(cmake.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(content.contains("DRM_FORMAT_ABGR8888"));
        assertTrue(content.contains("DRM_FORMAT_XBGR8888"));
    }

    @Test
    public void testRendererUsesAhbDri3RbSwizzleHelper() throws Exception {
        File renderer = new File("../x11/src/main/cpp/lorie/renderer.cpp");
        if (!renderer.exists()) renderer = new File("x11/src/main/cpp/lorie/renderer.cpp");
        assertTrue("renderer.cpp exists", renderer.exists());
        String rendererSrc = new String(java.nio.file.Files.readAllBytes(renderer.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(rendererSrc.contains("lorieShouldSwizzleGpuCopy"));
        assertTrue(rendererSrc.contains("lorieShouldSwizzleScreenDraw"));

        File helper = new File("../x11/src/main/cpp/lorie/renderer_format.h");
        if (!helper.exists()) helper = new File("x11/src/main/cpp/lorie/renderer_format.h");
        assertTrue("renderer_format.h exists", helper.exists());
        String helperSrc = new String(java.nio.file.Files.readAllBytes(helper.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(helperSrc.contains("AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM"));
        assertTrue(helperSrc.contains("lorieShouldSwizzleScreenDraw"));
    }

    @Test
    public void testInitOutputUsesDri3FlipAndCpuFallbackSafetyHelpers() throws Exception {
        File initOutput = new File("../x11/src/main/cpp/lorie/xserver/InitOutput.c");
        if (!initOutput.exists()) initOutput = new File("x11/src/main/cpp/lorie/xserver/InitOutput.c");
        assertTrue("InitOutput.c exists", initOutput.exists());
        String initSrc = new String(java.nio.file.Files.readAllBytes(initOutput.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(initSrc.contains("lorieCanFlipBuffer"));
        assertTrue(initSrc.contains("lorieResolveCpuAccessPointer"));
        assertTrue(initSrc.contains("lorieShouldRecordExternalMem"));
        assertTrue(initSrc.contains("lorieSyncExaSysPtr"));
        assertTrue(initSrc.contains("lorieLockSucceeded"));
        assertTrue(initSrc.contains("lorieUnlockRootCpuIfNeeded"));

        File bufferC = new File("../x11/src/main/cpp/lorie/buffer.c");
        if (!bufferC.exists()) bufferC = new File("x11/src/main/cpp/lorie/buffer.c");
        assertTrue("buffer.c exists", bufferC.exists());
        String bufferSrc = new String(java.nio.file.Files.readAllBytes(bufferC.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(bufferSrc.contains("lorieNormalizeLockResult"));

        File safetyHeader = new File("../x11/src/main/cpp/lorie/dri3_safety.h");
        if (!safetyHeader.exists()) safetyHeader = new File("x11/src/main/cpp/lorie/dri3_safety.h");
        assertTrue("dri3_safety.h exists", safetyHeader.exists());
        String safetySrc = new String(java.nio.file.Files.readAllBytes(safetyHeader.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(safetySrc.contains("gpuOnly"));
        assertTrue(safetySrc.contains("lorieShouldRecordExternalMem"));
        assertTrue(safetySrc.contains("lorieNormalizeLockResult"));
    }

    @Test
    public void testXserverPatchClipsPresentGpuCopyToWindowClipList() throws Exception {
        File patchFile = new File("../x11/src/main/cpp/patches/xserver.patch");
        if (!patchFile.exists()) patchFile = new File("x11/src/main/cpp/patches/xserver.patch");
        assertTrue("xserver.patch exists", patchFile.exists());
        String patchSrc = new String(java.nio.file.Files.readAllBytes(patchFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int gpuCopyIdx = patchSrc.indexOf("lorieTryScheduleGpuCopy(");
        assertTrue("present_execute.c calls lorieTryScheduleGpuCopy", gpuCopyIdx > 0);
        String beforeCall = patchSrc.substring(Math.max(0, gpuCopyIdx - 900), gpuCopyIdx);
        assertTrue("GPU copy update must be clipped against &window->clipList before lorieTryScheduleGpuCopy",
                beforeCall.contains("&window->clipList") && beforeCall.contains("gpuCopyUpdate"));
    }

    @Test
    public void testCmdEntryInterfaceAndPointExposeWindowChanged() throws Exception {
        java.lang.reflect.Method aidlMethod = com.termux.x11.ICmdEntryInterface.class.getDeclaredMethod(
                "windowChanged", android.view.Surface.class);
        assertEquals(void.class, aidlMethod.getReturnType());

        java.lang.reflect.Method entryMethod = CmdEntryPoint.class.getDeclaredMethod(
                "windowChanged", android.view.Surface.class);
        assertEquals(void.class, entryMethod.getReturnType());
    }

    @Test
    public void testLorieViewAndMainActivityUseEventDrivenSurfaceHandoff() throws Exception {
        File lorieViewFile = new File("../x11/src/main/java/com/termux/x11/LorieView.java");
        if (!lorieViewFile.exists()) lorieViewFile = new File("x11/src/main/java/com/termux/x11/LorieView.java");
        assertTrue("LorieView.java exists", lorieViewFile.exists());
        String lorieViewSrc = new String(java.nio.file.Files.readAllBytes(lorieViewFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(lorieViewSrc.contains("activity.windowChanged("));
        assertTrue(lorieViewSrc.contains("void sendSurface()"));
        assertFalse(lorieViewSrc.contains("private native void surfaceChanged(long ptr, Surface surface)"));

        File mainActivityFile = new File("../x11/src/main/java/com/termux/x11/MainActivity.java");
        if (!mainActivityFile.exists()) mainActivityFile = new File("x11/src/main/java/com/termux/x11/MainActivity.java");
        assertTrue("MainActivity.java exists", mainActivityFile.exists());
        String mainActivitySrc = new String(java.nio.file.Files.readAllBytes(mainActivityFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(mainActivitySrc.contains("void windowChanged(Surface surface)"));
        assertTrue(mainActivitySrc.contains("void onServerHeartbeat(long timestamp)"));
        assertTrue(mainActivitySrc.contains("surfacePending"));
        assertFalse("200 ms serverWatchdog polling loop must stay removed",
                mainActivitySrc.contains("SERVER_WATCHDOG_INTERVAL_MS"));
    }

    @Test
    public void testLorieRendererInServerAndPlainMutexContract() throws Exception {
        File lorieHeader = new File("../x11/src/main/cpp/lorie/lorie.h");
        if (!lorieHeader.exists()) lorieHeader = new File("x11/src/main/cpp/lorie/lorie.h");
        assertTrue("lorie.h exists", lorieHeader.exists());
        String headerSrc = new String(java.nio.file.Files.readAllBytes(lorieHeader.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(headerSrc.contains("lorie_mutex_lock"));
        assertFalse(headerSrc.contains("lockingPid"));
        assertFalse(headerSrc.contains("EVENT_RENDERER_WAKEUP_COND"));
        assertTrue(headerSrc.contains("lorieStartRenderer"));
        assertTrue(headerSrc.contains("lorieNotifyGpuCopyDone"));
        assertTrue(headerSrc.contains("damagedRows"));

        File initOutput = new File("../x11/src/main/cpp/lorie/xserver/InitOutput.c");
        if (!initOutput.exists()) initOutput = new File("x11/src/main/cpp/lorie/xserver/InitOutput.c");
        String initSrc = new String(java.nio.file.Files.readAllBytes(initOutput.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(initSrc.contains("PTHREAD_PROCESS_SHARED"));
        assertFalse(initSrc.contains("lorie_mutex_"));
        assertTrue(initSrc.contains("gpuPresentDisabled"));
        assertTrue(initSrc.contains("lorieSyncRootForGpu"));

        File rendererFile = new File("../x11/src/main/cpp/lorie/renderer.cpp");
        if (!rendererFile.exists()) rendererFile = new File("x11/src/main/cpp/lorie/renderer.cpp");
        String rendererSrc = new String(java.nio.file.Files.readAllBytes(rendererFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(rendererSrc.contains("lorie_mutex_"));
        assertTrue(rendererSrc.contains("cpuAndGpuShareAhbMemory"));
        assertTrue(rendererSrc.contains("needsLegacyDrawing"));
        assertTrue(rendererSrc.contains("LorieBuffer_detachFromGL"));
    }

    @Test
    public void testMainActivityHandlerBoundToMainLooper() throws Exception {
        File mainActivityFile = new File("../x11/src/main/java/com/termux/x11/MainActivity.java");
        if (!mainActivityFile.exists()) mainActivityFile = new File("x11/src/main/java/com/termux/x11/MainActivity.java");
        assertTrue("MainActivity.java exists", mainActivityFile.exists());
        String src = new String(java.nio.file.Files.readAllBytes(mainActivityFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(src.contains("import android.os.Looper;"));
        assertTrue(src.contains("public static Handler handler = new Handler(Looper.getMainLooper());"));
        assertFalse(src.contains("public static Handler handler = new Handler();"));
    }

    @Test
    public void testLorieRendererStateSeparatedFromSharedMemory() throws Exception {
        File lorieHeader = new File("../x11/src/main/cpp/lorie/lorie.h");
        if (!lorieHeader.exists()) lorieHeader = new File("x11/src/main/cpp/lorie/lorie.h");
        String headerSrc = new String(java.nio.file.Files.readAllBytes(lorieHeader.toPath()), java.nio.charset.StandardCharsets.UTF_8);

        int rendererStateStart = headerSrc.indexOf("struct lorie_renderer_state {");
        int sharedStateStart = headerSrc.indexOf("struct lorie_shared_server_state {");
        int rendererStructStart = headerSrc.indexOf("struct Renderer : lorie_renderer_state {");
        assertTrue(rendererStateStart > 0);
        assertTrue(sharedStateStart > rendererStateStart);
        assertTrue(rendererStructStart > sharedStateStart);

        String rendererStateBlock = headerSrc.substring(rendererStateStart, sharedStateStart);
        String sharedStateBlock = headerSrc.substring(sharedStateStart, rendererStructStart);

        assertTrue(rendererStateBlock.contains("pthread_mutex_t lock;"));
        assertTrue(rendererStateBlock.contains("gpuCopyQueue;"));
        assertTrue(rendererStateBlock.contains("damagedRows[32768 / 64] __attribute__((aligned(8)));"));
        assertTrue(rendererStateBlock.contains("bits[512*512];"));

        assertFalse(sharedStateBlock.contains("pthread_mutex_t"));
        assertFalse(sharedStateBlock.contains("bits[512*512]"));
        assertFalse(sharedStateBlock.contains("damagedRows"));
        assertFalse(sharedStateBlock.contains("gpuCopyQueue"));
        assertTrue(sharedStateBlock.contains("uint32_t x, y, xhot, yhot, width, height;"));
        assertTrue(sharedStateBlock.contains("struct lorie_view {"));

        File initOutput = new File("../x11/src/main/cpp/lorie/xserver/InitOutput.c");
        if (!initOutput.exists()) initOutput = new File("x11/src/main/cpp/lorie/xserver/InitOutput.c");
        String initSrc = new String(java.nio.file.Files.readAllBytes(initOutput.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(initSrc.contains("struct lorie_shared_server_state* shared;"));
        assertTrue(initSrc.contains("struct lorie_renderer_state* state;"));
        assertTrue(initSrc.contains("sizeof(*lorieScreen.shared)"));
        assertTrue(initSrc.contains("pvfb->shared->cursor.x = x;"));
        assertTrue(initSrc.contains("lorieStartRenderer(lorieScreen.shared, &lorieScreen.state, &lorieScreen.gpuPresentDisabled)"));
    }

    @Test
    public void testRendererRedrawsOnSurfaceResizeMismatch() throws Exception {
        File lorieHeader = new File("../x11/src/main/cpp/lorie/lorie.h");
        if (!lorieHeader.exists()) lorieHeader = new File("x11/src/main/cpp/lorie/lorie.h");
        String headerSrc = new String(java.nio.file.Files.readAllBytes(lorieHeader.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("Renderer tracks drawn surface dimensions",
                headerSrc.contains("int drawnSurfaceW = 0, drawnSurfaceH = 0;"));

        File rendererFile = new File("../x11/src/main/cpp/lorie/renderer.cpp");
        if (!rendererFile.exists()) rendererFile = new File("x11/src/main/cpp/lorie/renderer.cpp");
        String rendererSrc = new String(java.nio.file.Files.readAllBytes(rendererFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("redrawLocked requests another frame when surface size changes or ANativeWindow resized mid-draw",
                rendererSrc.contains("surfaceW != drawnSurfaceW || surfaceH != drawnSurfaceH")
                        && rendererSrc.contains("surfaceW != ANativeWindow_getWidth(win) || surfaceH != ANativeWindow_getHeight(win)")
                        && rendererSrc.contains("drawnSurfaceW = surfaceW;")
                        && rendererSrc.contains("drawnSurfaceH = surfaceH;"));
    }

    @Test
    public void testCursorSurfaceSeparationContracts() throws Exception {
        java.lang.reflect.Method aidlMethod = com.termux.x11.ICmdEntryInterface.class.getDeclaredMethod(
                "cursorWindowChanged", android.view.Surface.class);
        assertEquals(void.class, aidlMethod.getReturnType());

        java.lang.reflect.Method entryMethod = CmdEntryPoint.class.getDeclaredMethod(
                "cursorWindowChanged", android.view.Surface.class);
        assertEquals(void.class, entryMethod.getReturnType());

        assertEquals(android.widget.FrameLayout.class, com.termux.x11.LorieView.class.getSuperclass());

        File lorieViewFile = new File("../x11/src/main/java/com/termux/x11/LorieView.java");
        if (!lorieViewFile.exists()) lorieViewFile = new File("x11/src/main/java/com/termux/x11/LorieView.java");
        String lorieViewSrc = new String(java.nio.file.Files.readAllBytes(lorieViewFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(lorieViewSrc.contains("class HoleSurfaceView extends SurfaceView"));
        assertTrue(lorieViewSrc.contains("cursorPlacer"));
        assertTrue(lorieViewSrc.contains("void placeCursor()"));
        assertTrue(lorieViewSrc.contains("void moveCursorSurface(int w, int h)"));
        assertTrue(lorieViewSrc.contains("Build.VERSION.SDK_INT == Build.VERSION_CODES.R"));
        assertTrue(lorieViewSrc.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU"));
        assertTrue(lorieViewSrc.contains("pictureView.invalidate()"));
        assertTrue(lorieViewSrc.contains("applyLegacyCursorGeometry(surface)"));
        assertTrue(lorieViewSrc.contains("getCursorState(long ptr, int[] state)"));
        assertTrue(lorieViewSrc.contains("activity.cursorWindowChanged("));

        File mainActivityFile = new File("../x11/src/main/java/com/termux/x11/MainActivity.java");
        if (!mainActivityFile.exists()) mainActivityFile = new File("x11/src/main/java/com/termux/x11/MainActivity.java");
        String mainActivitySrc = new String(java.nio.file.Files.readAllBytes(mainActivityFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(mainActivitySrc.contains("void cursorWindowChanged(Surface surface)"));
        assertTrue(mainActivitySrc.contains("service.cursorWindowChanged(surface)"));
        assertFalse(mainActivitySrc.contains("serverStalled"));

        File lorieHeader = new File("../x11/src/main/cpp/lorie/lorie.h");
        if (!lorieHeader.exists()) lorieHeader = new File("x11/src/main/cpp/lorie/lorie.h");
        String headerSrc = new String(java.nio.file.Files.readAllBytes(lorieHeader.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(headerSrc.contains("class ImageWriter"));
        assertTrue(headerSrc.contains("ASurfaceControl* cursorControl"));
        assertFalse(headerSrc.contains("void drawCursor("));

        File rendererFile = new File("../x11/src/main/cpp/lorie/renderer.cpp");
        if (!rendererFile.exists()) rendererFile = new File("x11/src/main/cpp/lorie/renderer.cpp");
        String rendererSrc = new String(java.nio.file.Files.readAllBytes(rendererFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(rendererSrc.contains("sizeof(lorie_shared_server_state) == 116"));
        assertTrue(rendererSrc.contains("ASurfaceControl_createFromWindow"));
        assertTrue(rendererSrc.contains("void Renderer::updateCursor()"));
        assertTrue(rendererSrc.contains("bool Renderer::cursorNeedsRedraw()"));
        assertTrue(rendererSrc.contains("else if (gpuCopyPending)"));
        assertFalse(rendererSrc.contains("Renderer::drawCursor("));
    }

    @Test
    public void testX11ManifestReceiversNotExportedAndNoAccessibilityLeftovers() throws Exception {
        File x11Manifest = new File("../x11/src/main/AndroidManifest.xml");
        if (!x11Manifest.exists()) x11Manifest = new File("x11/src/main/AndroidManifest.xml");
        assertTrue("x11 AndroidManifest.xml exists", x11Manifest.exists());
        String src = new String(java.nio.file.Files.readAllBytes(x11Manifest.toPath()), java.nio.charset.StandardCharsets.UTF_8);

        assertTrue(src.contains("android:name=\".LoriePreferences$Receiver\" android:exported=\"false\""));
        assertTrue(src.contains("android:name=\".LorieApp$Receiver\" android:exported=\"false\""));
        assertTrue(src.contains("android:name=\".MainActivity\""));
        assertTrue(src.contains("android:documentLaunchMode=\"intoExisting\""));
        assertFalse(src.contains("android:launchMode=\"singleInstance\""));
        assertTrue(src.contains("android:name=\".LoriePreferences\"\n            android:taskAffinity=\".LoriePreferences\"\n            android:launchMode=\"singleTask\""));
        assertFalse(src.contains("ExportedReceiver"));
        assertFalse(src.contains("WRITE_SECURE_SETTINGS"));
        assertFalse(src.contains("<queries>"));
    }

    private static String readProcessStream(java.io.InputStream stream) throws Exception {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int n;
        while ((n = stream.read(chunk)) != -1) {
            buffer.write(chunk, 0, n);
        }
        return buffer.toString(java.nio.charset.StandardCharsets.UTF_8.name());
    }

    private static String[] runBashScript(File script, String... args) throws Exception {
        java.util.List<String> cmd = new java.util.ArrayList<>();
        cmd.add("bash");
        cmd.add(script.getAbsolutePath());
        java.util.Collections.addAll(cmd, args);
        Process p = new ProcessBuilder(cmd).start();
        String stdout = readProcessStream(p.getInputStream());
        String stderr = readProcessStream(p.getErrorStream());
        int exit = p.waitFor();
        return new String[] {String.valueOf(exit), stdout, stderr};
    }

    private static File writeTempScript(String name, String content) throws Exception {
        File script = File.createTempFile(name, ".sh");
        script.deleteOnExit();
        java.nio.file.Files.write(script.toPath(), content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return script;
    }

    private static File findRepoFile(String relativePath) {
        File parent = new File("../" + relativePath);
        if (parent.exists()) return parent;
        return new File(relativePath);
    }

    @Test
    public void testTermuxX11HelpFlagsAndArgSafety() throws Exception {
        for (boolean isTurkish : new boolean[] {true, false}) {
            String content = TermuxInstaller.getTermuxX11ScriptContent(isTurkish);
            File script = writeTempScript(isTurkish ? "x11_tr" : "x11_en", content);

            Process syntaxCheck = new ProcessBuilder("bash", "-n", script.getAbsolutePath()).start();
            assertEquals(readProcessStream(syntaxCheck.getErrorStream()), 0, syntaxCheck.waitFor());

            String expectedHeader = isTurkish ? "Kullanım: termux-x11" : "Usage: termux-x11";
            String expectedEnv = isTurkish ? "Ortam değişkenleri:" : "Environment:";
            for (String[] helpArgs : new String[][] {{"-h"}, {"-help"}, {"--help"}, {":1", "-h"}, {":1", "--help"}}) {
                String[] res = runBashScript(script, helpArgs);
                assertEquals("exit 0 for " + java.util.Arrays.toString(helpArgs), "0", res[0]);
                assertTrue("stdout contains header", res[1].contains(expectedHeader));
                assertTrue("stdout contains env section", res[1].contains(expectedEnv));
                assertTrue("stdout contains TX11_RGBA_BACKING", res[1].contains("TX11_RGBA_BACKING"));
                assertTrue("stdout contains TERMUX_X11_DEBUG", res[1].contains("TERMUX_X11_DEBUG"));
                assertTrue("stdout contains TMPDIR", res[1].contains("TMPDIR"));
                assertTrue("stdout contains XKB_CONFIG_ROOT", res[1].contains("XKB_CONFIG_ROOT"));
                assertTrue("stdout contains -help-verbose", res[1].contains("-help-verbose"));
                assertTrue("stdout contains -h-verbose", res[1].contains("-h-verbose"));
                assertTrue("stdout contains --help-verbose", res[1].contains("--help-verbose"));
                assertTrue("stdout ends with newline", res[1].endsWith("\n"));
                assertEquals("stderr empty", "", res[2]);
            }

            // Ensure -h/-help/--help and verbose flags after "--" or as values for -tag/-xstartup do NOT print help.
            String harness = content.replace(
                "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then",
                "echo \"SERVER_ROUTE:$*\"; exit 43\n" +
                "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then"
            );
            File harnessScript = writeTempScript("x11_route", harness);

            for (String[] passthrough : new String[][] {
                {":1", "--", "my-app", "-h"},
                {":1", "--", "my-app", "-help"},
                {":1", "--", "my-app", "--help"},
                {":1", "-tag", "-h"},
                {":1", "-xstartup", "-help-verbose"}
            }) {
                String[] res = runBashScript(harnessScript, passthrough);
                assertEquals("server route for " + java.util.Arrays.toString(passthrough), "43", res[0]);
                assertTrue("stdout routed to server", res[1].startsWith("SERVER_ROUTE:"));
                assertFalse("must not print help", res[1].contains(expectedHeader));
                assertEquals("stderr empty", "", res[2]);
            }

            String expectedVerboseHeader = isTurkish ? "kullanım: X [:<ekran>] [seçenek]" : "use: X [:<display>] [option]";
            for (String vFlag : new String[] {"-h-verbose", "-help-verbose", "--help-verbose"}) {
                String[] res = runBashScript(script, vFlag);
                assertEquals("exit 0 for " + vFlag, "0", res[0]);
                assertTrue("verbose header present", res[1].startsWith(expectedVerboseHeader + "\n"));
                assertEquals("verbose help line count", 107, res[1].split("\n", -1).length - 1);
                assertTrue("verbose contains -enable-gnome-inhibit", res[1].contains("-enable-gnome-inhibit"));
                assertTrue("verbose contains Inhibit/Uninhibit/IsInhibited", res[1].contains("Inhibit/Uninhibit/IsInhibited"));
                assertTrue("verbose contains TX11_RGBA_BACKING", res[1].contains("TX11_RGBA_BACKING"));
                assertTrue("verbose ends with newline", res[1].endsWith("\n"));
                assertEquals("stderr empty", "", res[2]);
            }

            assertTrue("short help mentions Inhibit/Uninhibit/IsInhibited", runBashScript(script, "-h")[1].contains("Inhibit/Uninhibit/IsInhibited"));
            assertTrue("short help does not claim slower startup", !runBashScript(script, "-h")[1].contains("yavaş başlar") && !runBashScript(script, "-h")[1].contains("slower startup"));
        }
    }

    @Test
    public void testTermuxX11PreferenceHelpFlags() throws Exception {
        for (boolean isTurkish : new boolean[] {true, false}) {
            String content = TermuxInstaller.getTermuxX11PreferenceScriptContent(isTurkish);
            File script = writeTempScript(isTurkish ? "x11_pref_tr" : "x11_pref_en", content);

            Process syntaxCheck = new ProcessBuilder("bash", "-n", script.getAbsolutePath()).start();
            assertEquals(readProcessStream(syntaxCheck.getErrorStream()), 0, syntaxCheck.waitFor());

            String expectedHeader = isTurkish ? "Kullanım: termux-x11-preference" : "Usage: termux-x11-preference";
            for (String flag : new String[] {"-h", "-help", "--help"}) {
                String[] res = runBashScript(script, flag);
                assertEquals("exit 0 for " + flag, "0", res[0]);
                assertTrue("stdout contains header", res[1].contains(expectedHeader));
                assertTrue("stdout mentions list", res[1].contains("list"));
                assertTrue("stdout mentions stdin", res[1].contains("stdin"));
                assertTrue("stdout ends with newline", res[1].endsWith("\n"));
                assertEquals("stderr empty", "", res[2]);
            }

            String harness = content.replace(
                "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then",
                "echo \"PREF_ROUTE:$*\"; exit 44\n" +
                "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then"
            );
            File harnessScript = writeTempScript("x11_pref_route", harness);
            String[] res = runBashScript(harnessScript, "mykey:-h");
            assertEquals("44", res[0]);
            assertEquals("PREF_ROUTE:mykey:-h\n", res[1]);
        }
    }

    @Test
    public void testTermuxX11BootstrapScriptsMatchInstallerAndDdxUseMsg() throws Exception {
        File x11Bootstrap = findRepoFile("app/src/main/bootstrap/bin/termux-x11");
        File prefBootstrap = findRepoFile("app/src/main/bootstrap/bin/termux-x11-preference");
        assertTrue("bootstrap termux-x11 exists", x11Bootstrap.exists());
        assertTrue("bootstrap termux-x11-preference exists", prefBootstrap.exists());

        String x11BootstrapSrc = new String(java.nio.file.Files.readAllBytes(x11Bootstrap.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        String prefBootstrapSrc = new String(java.nio.file.Files.readAllBytes(prefBootstrap.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(TermuxInstaller.getTermuxX11ScriptContent(false), x11BootstrapSrc);
        assertEquals(TermuxInstaller.getTermuxX11PreferenceScriptContent(false), prefBootstrapSrc);

        File initOutputFile = findRepoFile("x11/src/main/cpp/lorie/xserver/InitOutput.c");
        assertTrue("InitOutput.c exists", initOutputFile.exists());
        String initOutputSrc = new String(java.nio.file.Files.readAllBytes(initOutputFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int start = initOutputSrc.indexOf("void ddxUseMsg(void)");
        assertTrue("ddxUseMsg found", start >= 0);
        int end = initOutputSrc.indexOf("\n}", start);
        assertTrue("ddxUseMsg end found", end > start);
        String ddxUseMsg = initOutputSrc.substring(start, end);

        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("ErrorF\\(\"(-[a-z0-9-]+)").matcher(ddxUseMsg);
        String trHelp = TermuxInstaller.getTermuxX11ScriptContent(true);
        String enHelp = TermuxInstaller.getTermuxX11ScriptContent(false);
        int flagCount = 0;
        while (matcher.find()) {
            String flag = matcher.group(1);
            flagCount++;
            assertTrue("TR help missing ddxUseMsg flag " + flag, trHelp.contains(flag));
            assertTrue("EN help missing ddxUseMsg flag " + flag, enHelp.contains(flag));
        }
        assertTrue("expected multiple ddxUseMsg flags", flagCount >= 10);

        assertHelpBlockParity("termux-x11", trHelp, enHelp, "EOF");
        assertHelpBlockParity("termux-x11 verbose", trHelp, enHelp, "VERBOSE_EOF");
        assertHelpBlockParity(
            "termux-x11-preference",
            TermuxInstaller.getTermuxX11PreferenceScriptContent(true),
            TermuxInstaller.getTermuxX11PreferenceScriptContent(false),
            "EOF"
        );
    }

    @Test
    public void testXserverSubmoduleMatchesReviewedVerboseHelp() throws Exception {
        String expectedXserverSha = "f57878217f12788daa3845ef7cd6b6676f2d755b";
        File repoRoot = findRepoFile(".gitmodules").getAbsoluteFile().getParentFile();
        Process p = new ProcessBuilder("git", "-C", repoRoot.getAbsolutePath(), "ls-tree", "HEAD", "x11/src/main/cpp/xserver").start();
        String output = readProcessStream(p.getInputStream()).trim();
        String stderr = readProcessStream(p.getErrorStream()).trim();
        assertEquals("git ls-tree failed: " + stderr, 0, p.waitFor());
        assertFalse("xserver submodule entry missing in HEAD", output.isEmpty());
        String[] parts = output.split("\\s+");
        assertTrue("unexpected git ls-tree output: " + output, parts.length >= 3);
        assertEquals(
            "x11/src/main/cpp/xserver changed; review static TR/EN VERBOSE_EOF help in TermuxInstaller.java and bootstrap/bin/termux-x11, then update expectedXserverSha",
            expectedXserverSha,
            parts[2]
        );
    }

    private static String extractHelpBlock(String script, String tag) {
        String marker = "cat <<'" + tag + "'\n";
        int start = script.indexOf(marker);
        assertTrue("help heredoc start found for " + tag, start >= 0);
        start += marker.length();
        int end = script.indexOf("\n" + tag + "\n", start);
        assertTrue("help heredoc end found for " + tag, end > start);
        return script.substring(start, end);
    }

    private static java.util.Set<String> extractMatches(String text, String regex) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    private static void assertHelpBlockParity(String name, String trScript, String enScript, String tag) {
        String trBlock = extractHelpBlock(trScript, tag);
        String enBlock = extractHelpBlock(enScript, tag);

        String[] trLines = trBlock.split("\n", -1);
        String[] enLines = enBlock.split("\n", -1);
        assertEquals(name + " TR/EN help line count mismatch", enLines.length, trLines.length);
        for (int i = 0; i < enLines.length; i++) {
            assertEquals(name + " TR/EN blank line mismatch at line " + i, enLines[i].isEmpty(), trLines[i].isEmpty());
        }

        // Compare all CLI flags and uppercase/env identifiers so new EN docs cannot drift from TR.
        assertEquals(
            name + " TR/EN flag mismatch",
            extractMatches(enBlock, "(?:^|[\\s(\\[,])(--?[a-z][a-z0-9-]*)"),
            extractMatches(trBlock, "(?:^|[\\s(\\[,])(--?[a-z][a-z0-9-]*)")
        );
        assertEquals(
            name + " TR/EN env/token mismatch",
            extractMatches(enBlock, "\\b([A-Z][A-Z0-9_]{2,})\\b"),
            extractMatches(trBlock, "\\b([A-Z][A-Z0-9_]{2,})\\b")
        );
    }
}
