package com.termux.app;

import android.app.Application;
import android.content.Context;

import com.termux.shared.errors.Error;
import com.termux.shared.file.FileUtils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class TermuxInstallerBootstrapGuardTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void ensureTermuxApiFilesExist_doesNotCreateLibexecBeforeBinExists() throws Exception {
        File fakeNativeDir = tempFolder.newFolder("native_lib");
        File fakeBinary = new File(fakeNativeDir, "libmodern-termux-api.so");
        Files.write(fakeBinary.toPath(), new byte[]{0x7f, 'E', 'L', 'F'});

        File fakePrefixDir = tempFolder.newFolder("usr");
        Context context = RuntimeEnvironment.getApplication();
        context.getApplicationInfo().nativeLibraryDir = fakeNativeDir.getAbsolutePath();

        // Simulate startup before bootstrap extraction: $PREFIX/bin does not exist yet
        TermuxInstaller.ensureTermuxApiFilesExist(context, fakePrefixDir);

        File libexecDir = new File(fakePrefixDir, "libexec");
        assertFalse("libexec must not be created before bootstrap installs $PREFIX/bin", libexecDir.exists());
    }

    @Test
    public void ensureTermuxApiFilesExist_createsModernApiSymlinkAndScriptsWhenBinExists() throws Exception {
        File fakeNativeDir = tempFolder.newFolder("native_lib_ready");
        File fakeBinary = new File(fakeNativeDir, "libmodern-termux-api.so");
        Files.write(fakeBinary.toPath(), new byte[]{0x7f, 'E', 'L', 'F'});

        File fakePrefixDir = tempFolder.newFolder("usr_ready");
        File binDir = new File(fakePrefixDir, "bin");
        assertTrue(binDir.mkdirs());
        File libexecDir = new File(fakePrefixDir, "libexec");
        assertTrue(libexecDir.mkdirs());
        File legacySymlink = new File(libexecDir, "termux-clipboard-api");
        Files.write(legacySymlink.toPath(), new byte[]{1});

        Context context = RuntimeEnvironment.getApplication();
        context.getApplicationInfo().nativeLibraryDir = fakeNativeDir.getAbsolutePath();

        TermuxInstaller.ensureTermuxApiFilesExist(context, fakePrefixDir);

        assertFalse("legacy termux-clipboard-api helper should be cleaned up", legacySymlink.exists());
        assertTrue(new File(binDir, "termux-clipboard-get").exists());
        assertTrue(new File(binDir, "termux-clipboard-set").exists());
        assertTrue(new File(binDir, "termux-toast").exists());
        assertTrue(new File(binDir, "termux-battery-status").exists());
        assertTrue(new File(binDir, "termux-notification").exists());
        assertTrue(new File(binDir, "termux-notification-remove").exists());
        assertTrue(new File(binDir, "termux-notification-channel").exists());
    }

    @Test
    public void shouldInstallBootstrap_recoversPrefixMissingBinEvenWhenNonEmpty() throws Exception {
        File fakePrefixDir = tempFolder.newFolder("usr_broken");
        File etcDir = new File(fakePrefixDir, "etc/termux");
        assertTrue(etcDir.mkdirs());
        File envFile = new File(etcDir, "termux.env");
        Files.write(envFile.toPath(), "PREFIX=/data/data/com.termux/files/usr\n".getBytes(StandardCharsets.UTF_8));

        // Broken state observed in issue #11: libexec/modern-termux-api and etc/motd exist, but bin/ is missing
        File libexecDir = new File(fakePrefixDir, "libexec");
        assertTrue(libexecDir.mkdirs());
        Files.write(new File(libexecDir, "modern-termux-api").toPath(), new byte[]{1});
        Files.write(new File(fakePrefixDir, "etc/motd").toPath(), "MOTD\n".getBytes(StandardCharsets.UTF_8));

        List<String> ignoredPaths = Arrays.asList(
            new File(fakePrefixDir, "tmp").getAbsolutePath(),
            new File(etcDir, "termux.env.tmp").getAbsolutePath(),
            envFile.getAbsolutePath()
        );
        Error emptyError = FileUtils.validateDirectoryFileEmptyOrOnlyContainsSpecificFiles(
            "termux prefix", fakePrefixDir.getAbsolutePath(), ignoredPaths, true);
        assertNotNull("Directory with libexec/motd is treated as non-empty by FileUtils", emptyError);

        assertTrue("Broken prefix without bin/ must still trigger bootstrap installation",
            TermuxInstaller.shouldInstallBootstrap(fakePrefixDir, false));
        assertTrue("Empty prefix must trigger bootstrap installation",
            TermuxInstaller.shouldInstallBootstrap(fakePrefixDir, true));

        // Once bootstrap has created $PREFIX/bin, normal launches must not reinstall
        File binDir = new File(fakePrefixDir, "bin");
        assertTrue(binDir.mkdirs());
        assertFalse("Installed prefix with bin/ must not trigger bootstrap reinstallation",
            TermuxInstaller.shouldInstallBootstrap(fakePrefixDir, false));

        // Verify clean prefix containing only ignored env file passes FileUtils emptiness check
        File cleanPrefixDir = tempFolder.newFolder("usr_clean");
        File cleanEtcDir = new File(cleanPrefixDir, "etc/termux");
        assertTrue(cleanEtcDir.mkdirs());
        File cleanEnvFile = new File(cleanEtcDir, "termux.env");
        Files.write(cleanEnvFile.toPath(), "PREFIX=/data/data/com.termux/files/usr\n".getBytes(StandardCharsets.UTF_8));
        Error cleanError = FileUtils.validateDirectoryFileEmptyOrOnlyContainsSpecificFiles(
            "termux prefix",
            cleanPrefixDir.getAbsolutePath(),
            Arrays.asList(
                new File(cleanPrefixDir, "tmp").getAbsolutePath(),
                new File(cleanEtcDir, "termux.env.tmp").getAbsolutePath(),
                cleanEnvFile.getAbsolutePath()
            ),
            true
        );
        assertNull("Clean prefix with only termux.env must still be considered empty", cleanError);
    }
}
