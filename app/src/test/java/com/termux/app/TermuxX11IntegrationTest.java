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
        assertTrue(lorieViewSrc.contains("surfaceConsumer.accept("));
        assertTrue(lorieViewSrc.contains("void sendSurface()"));
        assertFalse(lorieViewSrc.contains("private native void surfaceChanged(long ptr, Surface surface)"));

        File mainActivityFile = new File("../x11/src/main/java/com/termux/x11/MainActivity.java");
        if (!mainActivityFile.exists()) mainActivityFile = new File("x11/src/main/java/com/termux/x11/MainActivity.java");
        assertTrue("MainActivity.java exists", mainActivityFile.exists());
        String mainActivitySrc = new String(java.nio.file.Files.readAllBytes(mainActivityFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(mainActivitySrc.contains("lorieView.setSurfaceConsumers("));
        assertTrue(mainActivitySrc.contains("service.windowChanged(surface)"));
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
        assertTrue(lorieViewSrc.contains("cursorSurfaceConsumer.accept("));

        File mainActivityFile = new File("../x11/src/main/java/com/termux/x11/MainActivity.java");
        if (!mainActivityFile.exists()) mainActivityFile = new File("x11/src/main/java/com/termux/x11/MainActivity.java");
        String mainActivitySrc = new String(java.nio.file.Files.readAllBytes(mainActivityFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(mainActivitySrc.contains("lorieView.setSurfaceConsumers("));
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
}
