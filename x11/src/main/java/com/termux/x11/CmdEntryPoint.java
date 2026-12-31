package com.termux.x11;

import static android.system.Os.getuid;

import android.annotation.SuppressLint;
import android.app.IActivityManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.IIntentReceiver;
import android.content.IIntentSender;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.util.Log;
import android.view.Surface;

import androidx.annotation.Keep;
import androidx.core.content.ContextCompat;

import dalvik.annotation.optimization.CriticalNative;

import java.io.File;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Keep @SuppressLint({"StaticFieldLeak", "UnsafeDynamicallyLoadedCode"})
public class CmdEntryPoint extends ICmdEntryInterface.Stub {
    public static final String ACTION_START = "com.termux.x11.CmdEntryPoint.ACTION_START";
    public static final String EXTRA_DOCUMENT_TAG = "document_tag";
    static final String ENABLE_GNOME_INHIBIT_ARG = "-enable-gnome-inhibit";
    static final Handler handler;
    public static Context ctx;
    private static boolean hardwareAccelerationEnabled = true;
    private final Intent intent = createIntent();
    private boolean broadcastPending;

    /**
     * Command-line entry point.
     *
     * @param args The command-line arguments
     */
    public static void main(String[] args) {
        try {
            Method setExitWithoutCleanup = Class.forName("com.android.internal.os.RuntimeInit")
                    .getDeclaredMethod("nativeSetExitWithoutCleanup", boolean.class);
            setExitWithoutCleanup.setAccessible(true);
            setExitWithoutCleanup.invoke(null, true);
        } catch (ReflectiveOperationException e) {
            Log.e("CmdEntryPoint", "Failed to disable static destructors at exit", e);
        }

        initEntryPoint();
        final String[] effectiveArgs = appendHardwareAccelArgs(args, hardwareAccelerationEnabled);
        android.util.Log.i("CmdEntryPoint", "commit " + BuildConfig.COMMIT);
        handler.post(() -> new CmdEntryPoint(effectiveArgs));
        Looper.loop();
    }

    CmdEntryPoint(String[] args) {
        boolean enableGnomeInhibit = hasEnableGnomeInhibitArg(args);
        String[] serverArgs = enableGnomeInhibit ? stripEnableGnomeInhibitArg(args) : args;
        if (!start(serverArgs))
            System.exit(1);
        DbusScreenSaverBridge.startFromEnv(new DbusScreenSaverBridge.BridgeListener() {
            @Override
            public void onSleepInhibitedChanged(boolean inhibited) {
                setDbusSleepInhibited(inhibited);
            }

            @Override
            public void onUserActivitySimulated() {
                triggerScreenSaverReset();
            }
        }, enableGnomeInhibit);
    }

    // Called from native once OsVendorInit() resolves the "-tag" argument, if any.
    void setDocumentTag(String tag) {
        if (tag != null)
            intent.putExtra(EXTRA_DOCUMENT_TAG, tag);
    }

    @SuppressLint({"WrongConstant", "PrivateApi"})
    private Intent createIntent() {
        // We should not care about multiple instances, it should be called only by `Termux:X11` app
        // which is single instance...
        Bundle bundle = new Bundle();
        bundle.putBinder(null, this);

        Intent intent = new Intent(ACTION_START);
        intent.putExtra(null, bundle);
        intent.setPackage(BuildConfig.APPLICATION_ID);

        if (getuid() == 0 || getuid() == 2000)
            intent.setFlags(0x00400000 /* FLAG_RECEIVER_FROM_SHELL */);

        return intent;
    }

    private void sendBroadcast() {
        // Called from native (the X server thread) on every knock on the port; coalesce
        // bursts into a single broadcast fired 250ms later.
        synchronized (this) {
            if (broadcastPending)
                return;
            broadcastPending = true;
        }
        handler.postDelayed(() -> {
            synchronized (this) { broadcastPending = false; }
            // The app which knocks is running, even if the system still counts it as stopped.
            sendBroadcast(new Intent(intent).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
        }, 250);
    }

    static void sendBroadcast(Intent intent) {
        try {
            ctx.sendBroadcast(intent);
        } catch (Exception e) {
            if (e instanceof NullPointerException && ctx == null)
                Log.i("Broadcast", "Context is null, falling back to manual broadcasting");
            else
                Log.e("Broadcast", "Falling back to manual broadcasting, failed to broadcast intent through Context:", e);
            sendBroadcastManually(intent);
        }
    }

    private static void sendBroadcastManually(Intent intent) {
        String packageName;
        try {
            packageName = android.app.ActivityThread.getPackageManager().getPackagesForUid(getuid())[0];
        } catch (RemoteException ex) {
            throw new RuntimeException(ex);
        }
        IActivityManager am;
        try {
            //noinspection JavaReflectionMemberAccess
            am = (IActivityManager) android.app.ActivityManager.class
                    .getMethod("getService")
                    .invoke(null);
        } catch (Exception e2) {
            try {
                am = (IActivityManager) Class.forName("android.app.ActivityManagerNative")
                        .getMethod("getDefault")
                        .invoke(null);
            } catch (Exception e3) {
                throw new RuntimeException(e3);
            }
        }

        assert am != null;
        IIntentSender sender = am.getIntentSender(1, packageName, null, null, 0, new Intent[] { intent },
                null, PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_ONE_SHOT, null, 0);
        IIntentReceiver receiver = new IIntentReceiver.Stub() {
            @Override public void performReceive(Intent i, int r, String d, Bundle e, boolean o, boolean s, int a) {}
        };
        // The signature differs between Android versions (7.x has no whitelist token), so arguments go by parameter type.
        try {
            for (Method send : IIntentSender.class.getMethods()) {
                if (!"send".equals(send.getName()))
                    continue;
                Class<?>[] types = send.getParameterTypes();
                Object[] args = new Object[types.length];
                for (int i = 0; i < types.length; i++)
                    args[i] = types[i].isPrimitive() ? java.lang.reflect.Array.get(java.lang.reflect.Array.newInstance(types[i], 1), 0)
                            : types[i] == Intent.class ? intent : types[i] == IIntentReceiver.class ? receiver : null;
                send.invoke(sender, args);
                return;
            }
            throw new NoSuchMethodException("IIntentSender.send");
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    // In some cases Android Activity part can not connect opened port.
    // In this case opened port works like a lock file.
    private void sendBroadcastDelayed() {
        if (!connected())
            sendBroadcast(intent);

        handler.postDelayed(this::sendBroadcastDelayed, 1000);
    }

    /** @noinspection DataFlowIssue*/
    @SuppressLint("DiscouragedPrivateApi")
    public static Context createContext() {
        Context context;
        PrintStream err = System.err;
        try {
            java.lang.reflect.Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            f.setAccessible(true);
            Object unsafe = f.get(null);
            // Hiding harmless framework errors, like this:
            // java.io.FileNotFoundException: /data/system/theme_config/theme_compatibility.xml: open failed: ENOENT (No such file or directory)
            System.setErr(new PrintStream(new OutputStream() { public void write(int arg0) {} }));
            if (System.getenv("OLD_CONTEXT") != null) {
                context = android.app.ActivityThread.systemMain().getSystemContext();
            } else {
                context = ((android.app.ActivityThread) Class.
                        forName("sun.misc.Unsafe").
                        getMethod("allocateInstance", Class.class).
                        invoke(unsafe, android.app.ActivityThread.class))
                        .getSystemContext();
            }
        } catch (Exception e) {
            Log.e("Context", "Failed to instantiate context:", e);
            context = null;
        } finally {
            System.setErr(err);
        }
        return context;
    }

    public native boolean start(String[] args);
    public native void windowChanged(Surface surface);
    public native void cursorWindowChanged(Surface surface);
    public native ParcelFileDescriptor getXConnection();
    public native ParcelFileDescriptor getLogcatOutput();
    public native void reportFatalError(String message);
    public static native void setDbusSleepInhibited(boolean inhibited);
    public static native void triggerScreenSaverReset();
    @CriticalNative private static native boolean connected();

    static {
        Handler h = null;
        try {
            initMainLooperIfNeeded();
            h = new Handler(Looper.getMainLooper());
        } catch (Throwable e) {
            // Ignored in host JVM unit test environment
        }
        handler = h;
    }

    @SuppressWarnings("deprecation")
    private static void initMainLooperIfNeeded() {
        if (Looper.getMainLooper() == null)
            Looper.prepareMainLooper();
    }

    public static String resolveNativeLibraryPathFromCandidates(String symlinkPath, String nativeDirLibPath, String resourceLibPath) {
        if (symlinkPath != null && new java.io.File(symlinkPath).exists())
            return symlinkPath;
        if (nativeDirLibPath != null && new java.io.File(nativeDirLibPath).exists())
            return nativeDirLibPath;
        return resourceLibPath;
    }

    public static String[] appendHardwareAccelArgs(String[] args, boolean hwAccelEnabled) {
        String[] baseArgs = args != null ? args : new String[0];
        if (hwAccelEnabled) {
            return baseArgs;
        }
        for (String arg : baseArgs) {
            if ("-disable-gpu-present".equals(arg)) {
                return baseArgs;
            }
        }
        String[] updated = Arrays.copyOf(baseArgs, baseArgs.length + 1);
        updated[baseArgs.length] = "-disable-gpu-present";
        return updated;
    }

    public static boolean hasEnableGnomeInhibitArg(String[] args) {
        if (args == null) {
            return false;
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--".equals(arg)) {
                return false;
            }
            if ("-xstartup".equals(arg) || "-tag".equals(arg)) {
                i++;
                continue;
            }
            if (ENABLE_GNOME_INHIBIT_ARG.equals(arg)) {
                return true;
            }
        }
        return false;
    }

    public static String[] stripEnableGnomeInhibitArg(String[] args) {
        if (args == null || args.length == 0) {
            return new String[0];
        }
        List<String> filtered = new ArrayList<>(args.length);
        boolean passthrough = false;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!passthrough && "--".equals(arg)) {
                passthrough = true;
                filtered.add(arg);
                continue;
            }
            if (!passthrough && ("-xstartup".equals(arg) || "-tag".equals(arg))) {
                filtered.add(arg);
                if (i + 1 < args.length) {
                    filtered.add(args[++i]);
                }
                continue;
            }
            if (!passthrough && ENABLE_GNOME_INHIBIT_ARG.equals(arg)) {
                continue;
            }
            filtered.add(arg);
        }
        return filtered.toArray(new String[0]);
    }

    private static void initEntryPoint() {
        ctx = createContext();
        hardwareAccelerationEnabled = true;
        if (ctx != null) {
            try {
                android.content.SharedPreferences p = ctx.getSharedPreferences(LorieApp.X11_PREFS_NAME, Context.MODE_PRIVATE);
                hardwareAccelerationEnabled = p.getBoolean("hardwareAcceleration", true);
                LoriePreferences.syncHardwareAccelerationFlag(hardwareAccelerationEnabled);
            } catch (Exception ignored) {}
        } else {
            try {
                File flag = new File(LoriePreferences.HW_ACCEL_FLAG_PATH);
                if (flag.exists()) {
                    String val = new String(Files.readAllBytes(flag.toPath()), StandardCharsets.UTF_8).trim();
                    if ("0".equals(val)) {
                        hardwareAccelerationEnabled = false;
                    }
                }
            } catch (Exception ignored) {}
        }

        String symlinkPath = "/data/data/com.termux/files/usr/libexec/termux-x11/libXlorie.so";
        String nativeDirLibPath = null;
        if (ctx != null) {
            try {
                nativeDirLibPath = ctx.getPackageManager().getApplicationInfo("com.termux", 0).nativeLibraryDir + "/libXlorie.so";
            } catch (Exception ignored) {}
        }

        String path = "lib/" + (android.os.Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS[0] : Build.SUPPORTED_32_BIT_ABIS[0]) + "/libXlorie.so";
        ClassLoader loader = CmdEntryPoint.class.getClassLoader();
        URL res = loader != null ? loader.getResource(path) : null;
        String resourceLibPath = res != null ? res.getFile().replace("file:", "") : null;
        String libPath = resolveNativeLibraryPathFromCandidates(symlinkPath, nativeDirLibPath, resourceLibPath);
        if (libPath != null) {
            try {
                System.load(libPath);
            } catch (Exception e) {
                Log.e("CmdEntryPoint", "Failed to dlopen " + libPath, e);
                String msg = null;
                if (ctx != null) {
                    try {
                        msg = ContextCompat.getContextForLanguage(ctx).getString(R.string.lorie_native_library_load_failed);
                    } catch (Throwable ignored) {}
                }
                if (msg == null) {
                    msg = "tr".equalsIgnoreCase(Locale.getDefault().getLanguage())
                        ? "Yerel kütüphane yüklenemedi. Doğru APK'yı kurdunuz mu? Evrensel (universal) sürümü deneyin."
                        : "Failed to load native library. Did you install the right APK? Try the universal build.";
                }
                System.err.println(msg);
                System.exit(134);
            }
        }
    }
}
