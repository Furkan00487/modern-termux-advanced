package com.termux.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import android.system.Os;
import android.util.Pair;

import androidx.compose.ui.platform.ComposeView;

import com.termux.BuildConfig;
import com.termux.R;
import com.termux.app.settings.data.AppLanguageManager;
import com.termux.app.ui.TermuxTerminalDialogHost;
import com.termux.shared.file.FileUtils;
import com.termux.shared.settings.preferences.SharedPreferenceUtils;
import com.termux.shared.shell.command.ExecutionCommand;
import com.termux.shared.shell.command.runner.app.AppShell;
import com.termux.shared.termux.TermuxBootstrap;
import com.termux.shared.termux.crash.TermuxCrashUtils;
import com.termux.shared.termux.file.TermuxFileUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.markdown.MarkdownUtils;
import com.termux.shared.errors.Error;
import com.termux.shared.android.PackageUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxUtils;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP;
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import kotlin.Unit;

import static com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR;
import static com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR_PATH;
import static com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR;
import static com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR_PATH;

/**
 * Install the Termux bootstrap packages if necessary by following the below steps:
 * <p/>
 * (1) If $PREFIX already exist, assume that it is correct and be done. Note that this relies on that we do not create a
 * broken $PREFIX directory below.
 * <p/>
 * (2) A progress dialog is shown with "Installing..." message and a spinner.
 * <p/>
 * (3) A staging directory, $STAGING_PREFIX, is cleared if left over from broken installation below.
 * <p/>
 * (4) The zip file is loaded from a shared library.
 * <p/>
 * (5) The zip, containing entries relative to the $PREFIX, is is downloaded and extracted by a zip input stream
 * continuously encountering zip file entries:
 * <p/>
 * (5.1) If the zip entry encountered is SYMLINKS.txt, go through it and remember all symlinks to setup.
 * <p/>
 * (5.2) For every other zip entry, extract it into $STAGING_PREFIX and set execute permissions if necessary.
 */
public final class TermuxInstaller {

    private static final String LOG_TAG = "TermuxInstaller";
    private static final Object PREFIX_SYNC_LOCK = new Object();

    /** Performs bootstrap setup if necessary. */
    /**
     * Ensure that the termux-setup-microphone script exists in $PREFIX/bin.
     * This automatically handles upgrades where bootstrap.zip is not re-extracted.
     */
    static String getSetupMicrophoneScriptContent(boolean isTurkish) {
        if (isTurkish) {
            return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
                "if [ \"$#\" != \"0\" ]; then\n" +
                "\techo 'kullanım: termux-setup-microphone'\n" +
                "\techo 'Mikrofon izninin verildiğinden emin olmak için argümansız çalıştırın'\n" +
                "\texit\n" +
                "fi\n\n" +
                "case \"${TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
                "am broadcast --user \"$TERMUX__USER_ID\" \\\n" +
                "\t-a \"com.termux.app.request_microphone_permission\" \\\n" +
                "\t \"com.termux\" > /dev/null\n";
        }
        return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
            "if [ \"$#\" != \"0\" ]; then\n" +
            "\techo 'usage: termux-setup-microphone'\n" +
            "\techo 'Run without arguments to ensure microphone permission is granted'\n" +
            "\texit\n" +
            "fi\n\n" +
            "case \"${TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
            "am broadcast --user \"$TERMUX__USER_ID\" \\\n" +
            "\t-a \"com.termux.app.request_microphone_permission\" \\\n" +
            "\t \"com.termux\" > /dev/null\n";
    }

    static void ensureSetupMicrophoneScriptExists(boolean isTurkish) {
        try {
            File binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR;
            if (!binDir.exists() || !binDir.isDirectory()) return;

            writeScriptIfChanged(new File(binDir, "termux-setup-microphone"), getSetupMicrophoneScriptContent(isTurkish), 0700);
        } catch (Exception ignored) {
        }
    }

    static String getSetupStorageScriptContent(boolean isTurkish) {
        if (isTurkish) {
            return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
                "if [ \"$#\" != \"0\" ]; then\n" +
                "\techo 'kullanım: termux-setup-storage'\n" +
                "\techo 'Depolama izninin verildiğinden ve $HOME/storage altında sembolik'\n" +
                "\techo 'bağlantıların hazır olduğundan emin olmak için argümansız çalıştırın'\n" +
                "\texit\n" +
                "fi\n\n" +
                "if [ -d \"/data/data/com.termux/files/home/storage\" ]; then\n" +
                "\tcat <<- EOF\n\n" +
                "\t'~/storage' dizini zaten mevcut görünüyor.\n" +
                "\tBu betik, yapısını sıfırdan yeniden oluşturacak ve\n" +
                "\tbağlantısı kopmuş tüm geçersiz dosyaları temizleyecektir.\n" +
                "\tGerçek depolama içeriğiniz KESİNLİKLE SİLİNMEYECEKTİR.\n\n" +
                "\tEOF\n" +
                "\tread -re -p \"Devam etmek istiyor musunuz? (e/h) \" CHOICE\n\n" +
                "\tif ! [[ \"${CHOICE}\" =~ ^[eEyY] ]]; then\n" +
                "\t\techo \"Yapılandırma iptal edildi ve '~/storage' dizinine dokunulmadı.\"\n" +
                "\t\texit 1\n" +
                "\tfi\n" +
                "fi\n\n" +
                "case \"${TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
                "am broadcast --user \"$TERMUX__USER_ID\" \\\n" +
                "\t-a \"com.termux.app.reload_style\" \\\n" +
                "\t--es \"com.termux.app.reload_style\" \"storage\" \\\n" +
                "\t \"com.termux\" > /dev/null\n";
        }
        return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
            "if [ \"$#\" != \"0\" ]; then\n" +
            "\techo 'usage: termux-setup-storage'\n" +
            "\techo 'Run without arguments to ensure storage permission is granted and'\n" +
            "\techo 'symlinks under $HOME/storage are set up'\n" +
            "\texit\n" +
            "fi\n\n" +
            "if [ -d \"/data/data/com.termux/files/home/storage\" ]; then\n" +
            "\tcat <<- EOF\n\n" +
            "\tIt appears that directory '~/storage' already exists.\n" +
            "\tThis script is going to rebuild its structure from scratch,\n" +
            "\twiping all dangling files. The actual storage content WILL NOT\n" +
            "\tbe deleted.\n\n" +
            "\tEOF\n" +
            "\tread -re -p \"Do you want to continue? (y/n) \" CHOICE\n\n" +
            "\tif ! [[ \"${CHOICE}\" =~ ^[yY] ]]; then\n" +
            "\t\techo \"Configuration aborted and '~/storage' was not touched.\"\n" +
            "\t\texit 1\n" +
            "\tfi\n" +
            "fi\n\n" +
            "case \"${TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
            "am broadcast --user \"$TERMUX__USER_ID\" \\\n" +
            "\t-a \"com.termux.app.reload_style\" \\\n" +
            "\t--es \"com.termux.app.reload_style\" \"storage\" \\\n" +
            "\t \"com.termux\" > /dev/null\n";
    }

    static void ensureSetupStorageScriptExists(boolean isTurkish) {
        try {
            File binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR;
            if (!binDir.exists() || !binDir.isDirectory()) return;

            writeScriptIfChanged(new File(binDir, "termux-setup-storage"), getSetupStorageScriptContent(isTurkish), 0700);
        } catch (Exception ignored) {
        }
    }

    static String getModernTermuxMotdContent(boolean isTurkish) {
        if (isTurkish) {
            return "\033[1;34m╔════════════════════════════════════════════════════════╗\n" +
                "║              MODERN TERMUX'A HOŞ GELDİN!               ║\n" +
                "╚════════════════════════════════════════════════════════╝\033[0m\n\n" +
                " Paket aramak için:          \033[1;32mpkg search <sorgu>\033[0m\n" +
                " Paket kurmak için:          \033[1;32mpkg install <paket>\033[0m\n" +
                " Paketleri güncellemek için: \033[1;32mpkg upgrade\033[0m\n" +
                " Sistem bilgisi:             \033[1;32mtermux-info\033[0m\n\n" +
                " Topluluk & Destek: https://github.com/Furkan00487/modern-termux-advanced\n\n";
        }
        return "\033[1;34m╔════════════════════════════════════════════════════════╗\n" +
            "║               WELCOME TO MODERN TERMUX!                ║\n" +
            "╚════════════════════════════════════════════════════════╝\033[0m\n\n" +
            " Search packages:   \033[1;32mpkg search <query>\033[0m\n" +
            " Install packages:  \033[1;32mpkg install <package>\033[0m\n" +
            " Upgrade packages:  \033[1;32mpkg upgrade\033[0m\n" +
            " System info:       \033[1;32mtermux-info\033[0m\n\n" +
            " Community & Support: https://github.com/Furkan00487/modern-termux-advanced\n\n";
    }

    static void ensureModernTermuxMotdFile(File motdFile, boolean isTurkish) {
        if (motdFile == null) return;
        try {
            String targetContent = getModernTermuxMotdContent(isTurkish);
            boolean shouldWrite = false;
            if (!motdFile.exists()) {
                File parent = motdFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                shouldWrite = true;
            } else {
                byte[] bytes = new byte[(int) Math.min(motdFile.length(), 4096)];
                try (FileInputStream fis = new FileInputStream(motdFile)) {
                    int read = fis.read(bytes);
                    if (read > 0) {
                        String current = new String(bytes, 0, read, StandardCharsets.UTF_8);
                        boolean isUpstreamMotd = current.contains("Welcome to Termux!") || current.contains("termux.dev");
                        boolean isManagedMotd = current.equals(getModernTermuxMotdContent(true)) ||
                            current.equals(getModernTermuxMotdContent(false));
                        if (isUpstreamMotd || (isManagedMotd && !current.equals(targetContent))) {
                            shouldWrite = true;
                        }
                    } else {
                        shouldWrite = true;
                    }
                }
            }

            if (shouldWrite) {
                try (FileOutputStream fos = new FileOutputStream(motdFile)) {
                    fos.write(targetContent.getBytes(StandardCharsets.UTF_8));
                }
                //noinspection OctalInteger
                Os.chmod(motdFile.getAbsolutePath(), 0644);
            }
        } catch (Exception ignored) {
        }
    }

    static void ensureModernTermuxMotdExists(boolean isTurkish) {
        try {
            File etcDir = new File(TERMUX_PREFIX_DIR, "etc");
            if (!etcDir.exists() || !etcDir.isDirectory()) return;

            File motdFile = new File(etcDir, "motd");
            ensureModernTermuxMotdFile(motdFile, isTurkish);
        } catch (Exception ignored) {
        }
    }

    static String getTermuxMotdRefreshScriptContent(boolean isTurkish) {
        if (isTurkish) {
            return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
                "# Modern Termux:MOTD eklentisinin varlık kontrolü (pm path ve sharedUserId veri dizini)\n" +
                "if ! /system/bin/pm path com.termux.motd >/dev/null 2>&1 && [ ! -d \"/data/data/com.termux.motd\" ]; then\n" +
                "    echo -e \"\\033[1;31m[HATA] Modern Termux:MOTD eklentisi (com.termux.motd) kurulu değil!\\033[0m\"\n" +
                "    echo -e \"\\033[0;33mDinamik MOTD ekranını kullanmak için lütfen Modern Termux:MOTD eklentisini yükleyin.\\033[0m\"\n" +
                "    exit 1\n" +
                "fi\n\n" +
                "DYN_MOTD_SCRIPT=\"/data/data/com.termux/files/usr/etc/motd.d/dyn-motd.sh\"\n" +
                "if [ -f \"$DYN_MOTD_SCRIPT\" ]; then\n" +
                "    bash \"$DYN_MOTD_SCRIPT\"\n" +
                "else\n" +
                "    echo -e \"\\033[1;36m[Modern Termux:MOTD]\\033[0m Eklenti kurulu ancak henüz kaydedilmiş bir dinamik şablon bulunamadı.\"\n" +
                "    echo -e \"\\033[0;32mLütfen Modern Termux:MOTD uygulamasını açarak dilediğiniz temayı uygulayın.\\033[0m\"\n" +
                "fi\n";
        }
        return "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
            "# Check Modern Termux:MOTD plugin availability (pm path and sharedUserId data directory)\n" +
            "if ! /system/bin/pm path com.termux.motd >/dev/null 2>&1 && [ ! -d \"/data/data/com.termux.motd\" ]; then\n" +
            "    echo -e \"\\033[1;31m[ERROR] Modern Termux:MOTD plugin (com.termux.motd) is not installed!\\033[0m\"\n" +
            "    echo -e \"\\033[0;33mPlease install Modern Termux:MOTD to use the dynamic MOTD screen.\\033[0m\"\n" +
            "    exit 1\n" +
            "fi\n\n" +
            "DYN_MOTD_SCRIPT=\"/data/data/com.termux/files/usr/etc/motd.d/dyn-motd.sh\"\n" +
            "if [ -f \"$DYN_MOTD_SCRIPT\" ]; then\n" +
            "    bash \"$DYN_MOTD_SCRIPT\"\n" +
            "else\n" +
            "    echo -e \"\\033[1;36m[Modern Termux:MOTD]\\033[0m Plugin is installed, but no dynamic template has been saved yet.\"\n" +
            "    echo -e \"\\033[0;32mPlease open Modern Termux:MOTD and apply a theme.\\033[0m\"\n" +
            "fi\n";
    }

    static void ensureTermuxMotdRefreshScriptExists(boolean isTurkish) {
        try {
            File binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR;
            if (!binDir.exists() || !binDir.isDirectory()) return;

            writeScriptIfChanged(new File(binDir, "termux-motd-refresh"), getTermuxMotdRefreshScriptContent(isTurkish), 0700);
        } catch (Exception ignored) {
        }
    }

    private static void writeScriptIfChanged(File scriptFile, String content, int mode) throws IOException {
        if (scriptFile.exists()) {
            byte[] buf = new byte[(int) Math.min(scriptFile.length(), 16384)];
            try (FileInputStream fis = new FileInputStream(scriptFile)) {
                int total = 0;
                int read;
                while (total < buf.length && (read = fis.read(buf, total, buf.length - total)) != -1) {
                    total += read;
                }
                String existing = new String(buf, 0, total, StandardCharsets.UTF_8);
                if (existing.equals(content) && scriptFile.length() == content.getBytes(StandardCharsets.UTF_8).length) {
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        try (FileOutputStream outStream = new FileOutputStream(scriptFile)) {
            outStream.write(content.getBytes(StandardCharsets.UTF_8));
        }
        try {
            Os.chmod(scriptFile.getAbsolutePath(), mode);
        } catch (Throwable ignored) {
        }
    }

    static String getTermuxClipboardGetScriptContent() {
        return "#!/bin/sh\n" +
            "# Managed by Modern Termux built-in clipboard API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-clipboard-get\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME\"\n" +
            "    echo \"Get the system clipboard text.\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "while getopts :h option\n" +
            "do\n" +
            "    case \"$option\" in\n" +
            "        h) show_usage ;;\n" +
            "        ?) echo \"$SCRIPTNAME: illegal option -$OPTARG\" >&2; exit 1 ;;\n" +
            "    esac\n" +
            "done\n" +
            "shift $((OPTIND-1))\n\n" +
            "if [ $# != 0 ]; then echo \"$SCRIPTNAME: too many arguments\" >&2; exit 1; fi\n\n" +
            "\"/data/data/com.termux/files/usr/libexec/modern-termux-api\" Clipboard\n";
    }

    static String getTermuxClipboardSetScriptContent() {
        return "#!/bin/sh\n" +
            "# Managed by Modern Termux built-in clipboard API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-clipboard-set\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME [text]\"\n" +
            "    echo \"Set the system clipboard text. The text to set is read either from the arguments or from stdin.\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "while getopts :h option\n" +
            "do\n" +
            "    case \"$option\" in\n" +
            "        h) show_usage ;;\n" +
            "        ?) echo \"$SCRIPTNAME: illegal option -$OPTARG\" >&2; exit 1 ;;\n" +
            "    esac\n" +
            "done\n" +
            "shift $((OPTIND-1))\n\n" +
            "CMD=\"/data/data/com.termux/files/usr/libexec/modern-termux-api Clipboard -e api_version 2 --ez set true\"\n" +
            "if [ $# = 0 ]; then\n" +
            "    $CMD\n" +
            "else\n" +
            "    printf '%s' \"$*\" | $CMD\n" +
            "fi\n";
    }

    static String getTermuxToastScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "# Managed by Modern Termux built-in toast API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-toast\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME [-b bgcolor] [-c color] [-g gravity] [-s] [text]\"\n" +
            "    echo \"Show text in a Toast (a transient popup).\"\n" +
            "    echo \"The toast text is either supplied as arguments or read from stdin\"\n" +
            "    echo \"if no arguments are given. Arguments will take precedence over stdin.\"\n" +
            "    echo \"If toast text is not passed as arguments or with stdin, then there will\"\n" +
            "    echo \"be a 3s delay.\"\n" +
            "    echo \" -h  show this help\"\n" +
            "    echo \" -b  set background color (default: gray)\"\n" +
            "    echo \" -c  set text color (default: white)\"\n" +
            "    echo \" -g  set position of toast: [top, middle, or bottom] (default: middle)\"\n" +
            "    echo \" -s  only show the toast for a short while\"\n" +
            "    echo \"NOTE: color can be a standard name (i.e. red) or 6 / 8 digit hex value (i.e. \\\"#FF0000\\\" or \\\"#FFFF0000\\\") where order is (AA)RRGGBB. Invalid color will revert to default value\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "PARAMS=()\n" +
            "while getopts :hsc:b:g: option\n" +
            "do\n" +
            "    case \"$option\" in\n" +
            "        h) show_usage ;;\n" +
            "        s) PARAMS+=(--ez short true) ;;\n" +
            "        c) PARAMS+=(--es text_color \"$OPTARG\") ;;\n" +
            "        b) PARAMS+=(--es background \"$OPTARG\") ;;\n" +
            "        g) PARAMS+=(--es gravity \"$OPTARG\") ;;\n" +
            "        ?) echo \"$SCRIPTNAME: illegal option -$OPTARG\" >&2; exit 1 ;;\n" +
            "    esac\n" +
            "done\n" +
            "shift $((OPTIND-1))\n\n" +
            "if [ $# = 0 ]; then\n" +
            "    set +e; IFS= read -t 3 -r -d '' TOAST_TEXT; set -e\n" +
            "else\n" +
            "    TOAST_TEXT=\"$*\"\n" +
            "fi\n\n" +
            "if [ -z \"$TOAST_TEXT\" ]; then\n" +
            "    exit 0\n" +
            "fi\n\n" +
            "printf '%s' \"$TOAST_TEXT\" | \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" Toast ${PARAMS[@]+\"${PARAMS[@]}\"}\n";
    }

    static String getTermuxBatteryStatusScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/sh\n" +
            "# Managed by Modern Termux built-in battery-status API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-battery-status\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME\"\n" +
            "    echo \"Get the status of the device battery.\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "while getopts :h option\n" +
            "do\n" +
            "    case \"$option\" in\n" +
            "        h) show_usage ;;\n" +
            "        ?) echo \"$SCRIPTNAME: illegal option -$OPTARG\" >&2; exit 1 ;;\n" +
            "    esac\n" +
            "done\n" +
            "shift $((OPTIND-1))\n\n" +
            "if [ $# != 0 ]; then echo \"$SCRIPTNAME: too many arguments\" >&2; exit 1; fi\n\n" +
            "exec \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" BatteryStatus\n";
    }

    static String getTermuxNotificationScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "# Managed by Modern Termux built-in notification API\n" +
            "set -e -u -f\n\n" +
            "SCRIPTNAME=termux-notification\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME [options]\"\n" +
            "    echo \"Display a system notification. Content text is specified using -c/--content or read from stdin.\"\n" +
            "    echo \"Please read --help-actions for help with action arguments.\"\n" +
            "    echo \"  --action action          action to execute when pressing the notification\"\n" +
            "    echo \"  --alert-once             do not alert when the notification is edited\"\n" +
            "    echo \"  --button1 text           text to show on the first notification button\"\n" +
            "    echo \"  --button1-action action  action to execute on the first notification button\"\n" +
            "    echo \"  --button2 text           text to show on the second notification button\"\n" +
            "    echo \"  --button2-action action  action to execute on the second notification button\"\n" +
            "    echo \"  --button3 text           text to show on the third notification button\"\n" +
            "    echo \"  --button3-action action  action to execute on the third notification button\"\n" +
            "    echo \"  -c/--content content     content to show in the notification. Will take\"\n" +
            "    echo \"                           precedence over stdin. If content is not passed as\"\n" +
            "    echo \"                           an argument or with stdin, then there will be a 3s delay.\"\n" +
            "    echo \"  --channel channel-id     Specifies the notification channel id this notification should be send on.\"\n" +
            "    echo \"                           On Android versions lower than 8.0 this is a no-op.\"\n" +
            "    echo \"                           Create custom channels with termux-notification-channel.\"\n" +
            "    echo \"                           If the channel id is invalid, the notification will not be sent.\"\n" +
            "    echo \"  --group group            notification group (notifications with the same\"\n" +
            "    echo \"                           group are shown together)\"\n" +
            "    echo \"  -h/--help                show this help\"\n" +
            "    echo \"  --help-actions           show the help for actions\"\n" +
            "    echo \"  -i/--id id               notification id (will overwrite any previous notification\"\n" +
            "    echo \"                           with the same id)\"\n" +
            "    echo \"  --icon icon-name         set built-in icon (event_note, info, warning, error,\"\n" +
            "    echo \"                           check_circle, done, file_download, notifications, alarm, build)\"\n" +
            "    echo \"  --image-path path        absolute path to an image which will be shown in the\"\n" +
            "    echo \"                           notification\"\n" +
            "    echo \"  --led-color rrggbb       color of the blinking led as RRGGBB (default: none)\"\n" +
            "    echo \"  --led-off milliseconds   number of milliseconds for the LED to be off while\"\n" +
            "    echo \"                           it's flashing (default: 800)\"\n" +
            "    echo \"  --led-on milliseconds    number of milliseconds for the LED to be on while\"\n" +
            "    echo \"                           it's flashing (default: 800)\"\n" +
            "    echo \"  --on-delete action       action to execute when the notification is cleared\"\n" +
            "    echo \"  --ongoing                pin the notification\"\n" +
            "    echo \"  --priority prio          notification priority (high/low/max/min/default)\"\n" +
            "    echo \"  --sound                  play a sound with the notification\"\n" +
            "    echo \"  -t/--title title         notification title to show\"\n" +
            "    echo \"  --vibrate pattern        vibrate pattern, comma separated as in 500,1000,200\"\n" +
            "    echo \"  --type type              notification style to use (default/media)\"\n" +
            "    echo \"Media actions (available with --type \\\"media\\\"):\"\n" +
            "    echo \"  --media-next             action to execute on the media-next button\"\n" +
            "    echo \"  --media-pause            action to execute on the media-pause button\"\n" +
            "    echo \"  --media-play             action to execute on the media-play button\"\n" +
            "    echo \"  --media-previous         action to execute on the media-previous button\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "show_help_actions () {\n" +
            "    echo \"This help refers to the arguments to options like --action, --on-delete, --button1-action and --media-next.\"\n" +
            "    echo\n" +
            "    echo \"All these commands take an action string as their argument, which is fed to \\`sh -c\\`.\"\n" +
            "    echo \"A few important things must be kept in mind when using actions:\"\n" +
            "    echo\n" +
            "    echo \"You should use actions that do things outside of the terminal, like --action \\\"termux-toast hello\\\".\"\n" +
            "    echo \"Anything that outputs to the terminal is useless, so the output should either be redirected (--action \\\"ls > ~/ls.txt\\\") or shown to the user in a different way (--action \\\"ls|termux-toast\\\").\"\n" +
            "    echo\n" +
            "    echo \"Running more than one command in a single action is as easy as\"\n" +
            "    echo \"--action \\\"command1; command2; command3\\\"\"\n" +
            "    echo \"or\"\n" +
            "    echo \"--action \\\"if [ -e file ]; then termux-toast yes; else termux-toast no; fi\\\".\"\n" +
            "    echo\n" +
            "    echo \"For anything more complex, you should put your script in a file, make it executable, and use that as the action:\"\n" +
            "    echo \"--action ~/bin/script\"\n" +
            "    echo\n" +
            "    echo \"The action is run in a different environment (not a subshell). Thus your environment is lost (most notably \\$PATH), and ~/.profile is not sourced either. So if you need your \\$PATH you should either:\"\n" +
            "    echo \" - if the action is a script, set it explicitly in the script (e.g. export PATH=\\\"\\$HOME/bin:\\$PATH\\\")\"\n" +
            "    echo \" - or use something like --action \\\"bash -l -c 'command1; command2'\\\").\"\n" +
            "    echo\n" +
            "    echo \"On Android N or above, you can use the special variable \\$REPLY in your actions to use Android's Direct Reply feature.\"\n" +
            "    echo \"This prompts the user to enter some text directly in the notification, which is then substituted into your action.\"\n" +
            "    echo \" - termux-notification --button1 \\\"Answer\\\" --button1-action \\\"termux-toast \\\\\\$REPLY\\\"\"\n" +
            "    echo \"will call the action:\"\n" +
            "    echo \" - termux-toast \\\"Some text entered by the user\\\"\"\n" +
            "    echo \"Be careful to escape shell commands correctly for single or double quotes, e.g.\"\n" +
            "    echo \"  --button1-action 'something \\$REPLY' or --button1-action \\\"something \\\\\\$REPLY\\\"\"\n" +
            "}\n\n" +
            "OPT_ACTION=\"\"\n" +
            "OPT_ALERT_ONCE=\"\"\n" +
            "OPT_BUTTON1_ACTION=\"\"\n" +
            "OPT_BUTTON1_TEXT=\"\"\n" +
            "OPT_BUTTON2_ACTION=\"\"\n" +
            "OPT_BUTTON2_TEXT=\"\"\n" +
            "OPT_BUTTON3_ACTION=\"\"\n" +
            "OPT_BUTTON3_TEXT=\"\"\n" +
            "OPT_CONTENT=\"\"\n" +
            "OPT_CONTENT_PASSED=\"\"\n" +
            "OPT_CHANNEL=\"\"\n" +
            "OPT_GROUP=\"\"\n" +
            "OPT_ID=\"\"\n" +
            "OPT_ICON=\"\"\n" +
            "OPT_IMAGE_PATH=\"\"\n" +
            "OPT_LED_COLOR=\"\"\n" +
            "OPT_LED_OFF=\"\"\n" +
            "OPT_LED_ON=\"\"\n" +
            "OPT_MEDIA_NEXT=\"\"\n" +
            "OPT_MEDIA_PAUSE=\"\"\n" +
            "OPT_MEDIA_PLAY=\"\"\n" +
            "OPT_MEDIA_PREVIOUS=\"\"\n" +
            "OPT_ONGOING=\"\"\n" +
            "OPT_ON_DELETE_ACTION=\"\"\n" +
            "OPT_PRIORITY=\"\"\n" +
            "OPT_SOUND=\"\"\n" +
            "OPT_TITLE=\"\"\n" +
            "OPT_TYPE=\"\"\n" +
            "OPT_VIBRATE=\"\"\n\n" +
            "TEMP=$(getopt \\\n" +
            "    -n \"$SCRIPTNAME\" \\\n" +
            "    -o hc:i:t: \\\n" +
            "    --long action:,alert-once,\\\n" +
            "button1:,button1-action:,\\\n" +
            "button2:,button2-action:,\\\n" +
            "button3:,button3-action:,\\\n" +
            "content:,channel:,group:,help,help-actions,\\\n" +
            "id:,icon:,image-path:,\\\n" +
            "led-color:,led-on:,led-off:,\\\n" +
            "media-previous:,media-next:,media-play:,media-pause:,\\\n" +
            "on-delete:,ongoing,\\\n" +
            "priority:,\\\n" +
            "sound,title:,type:,vibrate: \\\n" +
            "    -s bash \\\n" +
            "    -- \"$@\")\n" +
            "eval set -- \"$TEMP\"\n\n" +
            "while true; do\n" +
            "    case \"$1\" in\n" +
            "        --action) OPT_ACTION=\"$2\"; shift 2;;\n" +
            "        --alert-once) OPT_ALERT_ONCE=\"true\"; shift 1;;\n" +
            "        --button1) OPT_BUTTON1_TEXT=\"$2\"; shift 2;;\n" +
            "        --button1-action) OPT_BUTTON1_ACTION=\"$2\"; shift 2;;\n" +
            "        --button2) OPT_BUTTON2_TEXT=\"$2\"; shift 2;;\n" +
            "        --button2-action) OPT_BUTTON2_ACTION=\"$2\"; shift 2;;\n" +
            "        --button3) OPT_BUTTON3_TEXT=\"$2\"; shift 2;;\n" +
            "        --button3-action) OPT_BUTTON3_ACTION=\"$2\"; shift 2;;\n" +
            "        -c | --content) OPT_CONTENT_PASSED=1; OPT_CONTENT=\"$2\"; shift 2;;\n" +
            "        --channel) OPT_CHANNEL=\"$2\"; shift 2;;\n" +
            "        --group) OPT_GROUP=\"$2\"; shift 2;;\n" +
            "        -h | --help) show_usage;;\n" +
            "        --help-actions) show_help_actions; exit 0;;\n" +
            "        -i | --id) OPT_ID=\"$2\"; shift 2;;\n" +
            "        --icon) OPT_ICON=\"$2\"; shift 2;;\n" +
            "        --image-path) OPT_IMAGE_PATH=\"$2\"; shift 2;;\n" +
            "        --led-color) OPT_LED_COLOR=\"$2\"; shift 2;;\n" +
            "        --led-off) OPT_LED_OFF=\"$2\"; shift 2;;\n" +
            "        --led-on) OPT_LED_ON=\"$2\"; shift 2;;\n" +
            "        --media-next) OPT_MEDIA_NEXT=\"$2\"; shift 2;;\n" +
            "        --media-pause) OPT_MEDIA_PAUSE=\"$2\"; shift 2;;\n" +
            "        --media-play) OPT_MEDIA_PLAY=\"$2\"; shift 2;;\n" +
            "        --media-previous) OPT_MEDIA_PREVIOUS=\"$2\"; shift 2;;\n" +
            "        --on-delete) OPT_ON_DELETE_ACTION=\"$2\"; shift 2;;\n" +
            "        --ongoing) OPT_ONGOING=\"true\"; shift 1;;\n" +
            "        --priority) OPT_PRIORITY=\"$2\"; shift 2;;\n" +
            "        --sound) OPT_SOUND=\"true\"; shift 1;;\n" +
            "        -t | --title) OPT_TITLE=\"$2\"; shift 2;;\n" +
            "        --type) OPT_TYPE=\"$2\"; shift 2;;\n" +
            "        --vibrate) OPT_VIBRATE=\"$2\"; shift 2;;\n" +
            "        --) shift; break ;;\n" +
            "    esac\n" +
            "done\n\n" +
            "if [ $# != 0 ]; then echo \"$SCRIPTNAME: too many arguments\" >&2; exit 1; fi\n\n" +
            "if [ \"$OPT_ONGOING\" = true ] && [ -z \"$OPT_ID\" ]; then\n" +
            "    echo \"Ongoing notifications without an ID are not removable.\" >&2\n" +
            "    echo \"Please set an id with --id \\\"string\\\".\" >&2\n" +
            "    exit 1\n" +
            "fi\n\n" +
            "set --\n" +
            "if [ -n \"$OPT_ACTION\" ]; then set -- \"$@\" --es action \"$OPT_ACTION\"; fi\n" +
            "if [ -n \"$OPT_ALERT_ONCE\" ]; then set -- \"$@\" --ez alert-once \"$OPT_ALERT_ONCE\"; fi\n" +
            "if [ -n \"$OPT_BUTTON1_ACTION\" ]; then set -- \"$@\" --es button_action_1 \"$OPT_BUTTON1_ACTION\"; fi\n" +
            "if [ -n \"$OPT_BUTTON1_TEXT\" ]; then set -- \"$@\" --es button_text_1 \"$OPT_BUTTON1_TEXT\"; fi\n" +
            "if [ -n \"$OPT_BUTTON2_ACTION\" ]; then set -- \"$@\" --es button_action_2 \"$OPT_BUTTON2_ACTION\"; fi\n" +
            "if [ -n \"$OPT_BUTTON2_TEXT\" ]; then set -- \"$@\" --es button_text_2 \"$OPT_BUTTON2_TEXT\"; fi\n" +
            "if [ -n \"$OPT_BUTTON3_ACTION\" ]; then set -- \"$@\" --es button_action_3 \"$OPT_BUTTON3_ACTION\"; fi\n" +
            "if [ -n \"$OPT_BUTTON3_TEXT\" ]; then set -- \"$@\" --es button_text_3 \"$OPT_BUTTON3_TEXT\"; fi\n" +
            "if [ -n \"$OPT_CHANNEL\" ]; then set -- \"$@\" --es channel \"$OPT_CHANNEL\"; fi\n" +
            "if [ -n \"$OPT_GROUP\" ]; then set -- \"$@\" --es group \"$OPT_GROUP\"; fi\n" +
            "if [ -n \"$OPT_ID\" ]; then set -- \"$@\" --es id \"$OPT_ID\"; fi\n" +
            "if [ -n \"$OPT_ICON\" ]; then set -- \"$@\" --es icon \"$OPT_ICON\"; fi\n" +
            "if [ -n \"$OPT_IMAGE_PATH\" ]; then set -- \"$@\" --es image-path \"$OPT_IMAGE_PATH\"; fi\n" +
            "if [ -n \"$OPT_LED_COLOR\" ]; then set -- \"$@\" --es led-color \"$OPT_LED_COLOR\"; fi\n" +
            "if [ -n \"$OPT_LED_OFF\" ]; then set -- \"$@\" --ei led-off \"$OPT_LED_OFF\"; fi\n" +
            "if [ -n \"$OPT_LED_ON\" ]; then set -- \"$@\" --ei led-on \"$OPT_LED_ON\"; fi\n" +
            "if [ -n \"$OPT_MEDIA_NEXT\" ]; then set -- \"$@\" --es media-next \"$OPT_MEDIA_NEXT\"; fi\n" +
            "if [ -n \"$OPT_MEDIA_PAUSE\" ]; then set -- \"$@\" --es media-pause \"$OPT_MEDIA_PAUSE\"; fi\n" +
            "if [ -n \"$OPT_MEDIA_PLAY\" ]; then set -- \"$@\" --es media-play \"$OPT_MEDIA_PLAY\"; fi\n" +
            "if [ -n \"$OPT_MEDIA_PREVIOUS\" ]; then set -- \"$@\" --es media-previous \"$OPT_MEDIA_PREVIOUS\"; fi\n" +
            "if [ -n \"$OPT_ONGOING\" ]; then set -- \"$@\" --ez ongoing \"$OPT_ONGOING\"; fi\n" +
            "if [ -n \"$OPT_ON_DELETE_ACTION\" ]; then set -- \"$@\" --es on_delete_action \"$OPT_ON_DELETE_ACTION\"; fi\n" +
            "if [ -n \"$OPT_PRIORITY\" ]; then set -- \"$@\" --es priority \"$OPT_PRIORITY\"; fi\n" +
            "if [ -n \"$OPT_SOUND\" ]; then set -- \"$@\" --ez sound \"$OPT_SOUND\"; fi\n" +
            "if [ -n \"$OPT_TITLE\" ]; then set -- \"$@\" --es title \"$OPT_TITLE\"; fi\n" +
            "if [ -n \"$OPT_TYPE\" ]; then set -- \"$@\" --es type \"$OPT_TYPE\"; fi\n" +
            "if [ -n \"$OPT_VIBRATE\" ]; then set -- \"$@\" --ela vibrate \"$OPT_VIBRATE\"; fi\n\n" +
            "if [[ \"$OPT_CONTENT_PASSED\" != \"1\" ]]; then\n" +
            "    set +e; IFS= read -t 3 -r -d '' OPT_CONTENT; set -e\n" +
            "fi\n\n" +
            "printf '%s' \"$OPT_CONTENT\" | \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" Notification \"$@\"\n";
    }

    static String getTermuxNotificationRemoveScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/sh\n" +
            "# Managed by Modern Termux built-in notification API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-notification-remove\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME notification-id\"\n" +
            "    echo \"Remove a notification previously shown with termux-notification --id.\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "while getopts :h option\n" +
            "do\n" +
            "    case \"$option\" in\n" +
            "        h) show_usage ;;\n" +
            "        ?) echo \"$SCRIPTNAME: illegal option -$OPTARG\" >&2; exit 1 ;;\n" +
            "    esac\n" +
            "done\n" +
            "shift $((OPTIND-1))\n\n" +
            "if [ $# != 1 ]; then echo \"$SCRIPTNAME: no notification id specified\" >&2; exit 1; fi\n\n" +
            "exec \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" NotificationRemove --es id \"$1\"\n";
    }

    static String getTermuxNotificationChannelScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "# Managed by Modern Termux built-in notification API\n" +
            "set -e -u\n\n" +
            "SCRIPTNAME=termux-notification-channel\n" +
            "show_usage () {\n" +
            "    echo \"Usage: $SCRIPTNAME -d channel-id\"\n" +
            "    echo \"       $SCRIPTNAME channel-id channel-name\"\n" +
            "    echo \"Create or delete a notification channel.\"\n" +
            "    echo \"Only usable on Android 8.0 and higher.\"\n" +
            "    echo \"Use -d to delete a channel.\"\n" +
            "    echo \"Use termux-notification --channel channel-id to send a notification on a custom channel.\"\n" +
            "    exit 0\n" +
            "}\n\n" +
            "if [ $# -eq 0 ] || [ \"${1:-}\" = \"-h\" ] || [ \"${1:-}\" = \"--help\" ]; then\n" +
            "    show_usage\n" +
            "fi\n\n" +
            "if [ \"$1\" = \"-d\" ]; then\n" +
            "    shift\n" +
            "    if [ $# -eq 1 ]; then\n" +
            "        exec \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" NotificationChannel --ez delete true --es id \"$1\"\n" +
            "    else\n" +
            "        show_usage\n" +
            "    fi\n" +
            "else\n" +
            "    if [ $# -eq 2 ]; then\n" +
            "        exec \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" NotificationChannel --es id \"$1\" --es name \"$2\"\n" +
            "    else\n" +
            "        show_usage\n" +
            "    fi\n" +
            "fi\n";
    }

    static boolean shouldWriteManagedApiScript(File scriptFile) {
        if (scriptFile == null) return false;
        if (!scriptFile.exists()) return true;

        try (FileInputStream in = new FileInputStream(scriptFile)) {
            byte[] buf = new byte[4096];
            int total = 0;
            int read;
            while (total < buf.length && (read = in.read(buf, total, buf.length - total)) != -1) {
                total += read;
            }
            String existing = new String(buf, 0, total, StandardCharsets.UTF_8);
            return existing.contains("Modern Termux");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void writeManagedApiScript(File binDir, String scriptName, String content) {
        try {
            File scriptFile = new File(binDir, scriptName);
            if (!shouldWriteManagedApiScript(scriptFile)) return;
            try (FileOutputStream outStream = new FileOutputStream(scriptFile)) {
                outStream.write(content.getBytes(StandardCharsets.UTF_8));
            }
            //noinspection OctalInteger
            Os.chmod(scriptFile.getAbsolutePath(), 0700);
        } catch (Exception ignored) {
        }
    }

    public static void ensureTermuxApiFilesExist(Context context) {
        ensureTermuxApiFilesExist(context, TERMUX_PREFIX_DIR);
    }

    static void ensureTermuxApiFilesExist(Context context, File prefixDir) {
        synchronized (PREFIX_SYNC_LOCK) {
            try {
                if (prefixDir == null) return;
                File binDir = new File(prefixDir, "bin");
                if (!binDir.exists() || !binDir.isDirectory()) return;

                if (context != null && context.getApplicationInfo() != null &&
                        context.getApplicationInfo().nativeLibraryDir != null) {
                    File nativeBinary = new File(context.getApplicationInfo().nativeLibraryDir, "libmodern-termux-api.so");
                    if (nativeBinary.exists()) {
                        File libexecDir = new File(prefixDir, "libexec");
                        if (!libexecDir.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            libexecDir.mkdirs();
                        }
                        //noinspection ResultOfMethodCallIgnored
                        new File(libexecDir, "termux-clipboard-api").delete();
                        File apiSymlink = new File(libexecDir, "modern-termux-api");
                        //noinspection ResultOfMethodCallIgnored
                        apiSymlink.delete();
                        try {
                            Os.symlink(nativeBinary.getAbsolutePath(), apiSymlink.getAbsolutePath());
                        } catch (Throwable ignored) {
                        }
                    }
                }

                writeManagedApiScript(binDir, "termux-clipboard-get", getTermuxClipboardGetScriptContent());
                writeManagedApiScript(binDir, "termux-clipboard-set", getTermuxClipboardSetScriptContent());
                writeManagedApiScript(binDir, "termux-toast", getTermuxToastScriptContent());
                writeManagedApiScript(binDir, "termux-battery-status", getTermuxBatteryStatusScriptContent());
                writeManagedApiScript(binDir, "termux-notification", getTermuxNotificationScriptContent());
                writeManagedApiScript(binDir, "termux-notification-remove", getTermuxNotificationRemoveScriptContent());
                writeManagedApiScript(binDir, "termux-notification-channel", getTermuxNotificationChannelScriptContent());
            } catch (Exception ignored) {
            }
        }
    }

    static boolean shouldInstallBootstrap(File prefixDir, boolean prefixDirectoryEmpty) {
        if (prefixDirectoryEmpty || prefixDir == null) return true;
        File binDir = new File(prefixDir, "bin");
        return !binDir.exists() || !binDir.isDirectory();
    }

    static String getTermuxX11ScriptContent(boolean isTurkish) {
        String headlessMsg = isTurkish
            ? "Başsız (headless) sistem algılandı. Termux:X11 çalışmak için standart Android gerektirir."
            : "Headless system detected. Termux:X11 requires standard Android to work.";
        String minAndroidMsg = isTurkish
            ? "Termux:X11 en az Android 7 veya daha yeni bir sürüm gerektirir."
            : "Termux:X11 requires at least Android 7 or newer.";
        String helpText = isTurkish
            ? "Kullanım: termux-x11 [:<ekran>] [seçenekler] [-- komut argümanlar...]\n" +
              "\n" +
              "Seçenekler:\n" +
              "  :<ekran>                    X ekran numarası (ör. :0, :1)\n" +
              "  -xstartup \"komut\"           Sunucu açıldıktan sonra komutu başlat\n" +
              "  -- komut argümanlar...      Argümanları değiştirmeden başlat (-xstartup ile kullanılmaz)\n" +
              "  -legacy-drawing             AHardwareBuffer olmadan eski çizim yolunu kullan\n" +
              "  -force-bgra                 Renkleri ters çevir (RGBA->BGRA)\n" +
              "  -disable-dri3               DRI3 desteğini kapat (lavapipe için)\n" +
              "  -force-sysvshm              SysV shm sistem çağrılarını zorla\n" +
              "  -check-drawing              Yalnızca kök pencere test desenini çiz\n" +
              "  -disable-gpu-present        Present kopyalamalarını GPU'ya aktarmayı kapat, her zaman CPU yolunu kullan\n" +
              "  -glamor, -no-glamor         Glamor (GPU 2D hızlandırma) aç/kapat (varsayılan: kapalı)\n" +
              "  -glamor-extra               Deneysel glamor root ring, flip guard ve gölge yenileme (-glamor ile kullanılmaz)\n" +
              "  -tag etiket                 Ekranı verilen etiketle ayrı Android penceresinde aç\n" +
              "  -enable-gnome-inhibit       org.gnome.SessionManager Inhibit/Uninhibit/IsInhibited D-Bus köprüsünü aç (varsayılan: kapalı)\n" +
              "                              Örn: dbus-run-session -- termux-x11 :1 -xstartup xfce4-session\n" +
              "  -h, -help, --help           Bu yardım özetini stdout'a yaz ve çık\n" +
              "  -h-verbose, -help-verbose, --help-verbose\n" +
              "                              Tüm Xorg ve DDX seçeneklerini stdout'a yaz ve çık\n" +
              "\n" +
              "Ortam değişkenleri:\n" +
              "  TX11_RGBA_BACKING=1         Glamor RGBA backing pixmap'lerini aç (0/boş: kapalı)\n" +
              "  TERMUX_X11_DEBUG=1          Yerel logcat çıktısını terminale yönlendir\n" +
              "  TMPDIR                      X11 soket ve kilit dosyaları dizini\n" +
              "  XKB_CONFIG_ROOT             XKB klavye yapılandırma dizini\n"
            : "Usage: termux-x11 [:<display>] [options] [-- command args...]\n" +
              "\n" +
              "Options:\n" +
              "  :<display>                  X display number (e.g. :0, :1)\n" +
              "  -xstartup \"command\"         Start command after server startup\n" +
              "  -- command args...          Start command verbatim (mutually exclusive with -xstartup)\n" +
              "  -legacy-drawing             Use legacy drawing without AHardwareBuffers\n" +
              "  -force-bgra                 Force flipping colours (RGBA->BGRA)\n" +
              "  -disable-dri3               Disable DRI3 support (to let lavapipe work)\n" +
              "  -force-sysvshm              Force using SysV shm syscalls\n" +
              "  -check-drawing              Draw only a test pattern on the root window\n" +
              "  -disable-gpu-present        Disable offloading Present copies to the GPU, always use the CPU path\n" +
              "  -glamor, -no-glamor         Enable or disable glamor (GPU 2D acceleration), disabled by default\n" +
              "  -glamor-extra               Experimental glamor root ring, flip guard, and shadow refresh (cannot be used with -glamor)\n" +
              "  -tag tag                    Open this display in a separate Android window identified by tag\n" +
              "  -enable-gnome-inhibit       Enable org.gnome.SessionManager Inhibit/Uninhibit/IsInhibited D-Bus bridge (disabled by default)\n" +
              "                              Ex: dbus-run-session -- termux-x11 :1 -xstartup xfce4-session\n" +
              "  -h, -help, --help           Show this help summary on stdout and exit\n" +
              "  -h-verbose, -help-verbose, --help-verbose\n" +
              "                              Show all Xorg and DDX options on stdout and exit\n" +
              "\n" +
              "Environment:\n" +
              "  TX11_RGBA_BACKING=1         Enable glamor RGBA backing pixmaps (0/empty: disabled)\n" +
              "  TERMUX_X11_DEBUG=1          Mirror local logcat output to terminal\n" +
              "  TMPDIR                      Directory for X11 sockets and lock files\n" +
              "  XKB_CONFIG_ROOT             Path to XKB keyboard configuration files\n";
        String verboseHelpText = isTurkish
            ? "kullanım: X [:<ekran>] [seçenek]\n" +
              "-a #                   varsayılan işaretçi ivmesi (çarpan)\n" +
              "-ac                    erişim denetim kısıtlamalarını kapat\n" +
              "-audit int             denetim izi düzeyini ayarla\n" +
              "-auth file             yetkilendirme dosyasını seç\n" +
              "-br                    kök pencereyi siyah arka planla oluştur\n" +
              "+bs                    backing store desteğini etkinleştir\n" +
              "-bs                    backing store desteğini devre dışı bırak\n" +
              "+byteswappedclients    sunucudan farklı endianness'a sahip istemcilere izin ver\n" +
              "-byteswappedclients    sunucudan farklı endianness'a sahip istemcileri engelle\n" +
              "-c                     tuş tıklama sesini kapatır\n" +
              "c #                    tuş tıklama ses seviyesi (0-100)\n" +
              "-cc int                varsayılan renk görsel sınıfı\n" +
              "-nocursor              imleci devre dışı bırak\n" +
              "-core                  ölümcül hatada core dump oluştur\n" +
              "-displayfd fd          bağlanmaya hazır olunca ekran numarasının yazılacağı dosya tanımlayıcı\n" +
              "-dpi int               ekran çözünürlüğü (inç başına nokta)\n" +
              "-dpms                  VESA DPMS monitör kontrolünü devre dışı bırakır\n" +
              "-deferglyphs [none|all|16] gliflerin yüklenmesini ertele (hiçbiri|tümü|16-bit)\n" +
              "-f #                   zil temel seviyesi (0-100)\n" +
              "-fakescreenfps #       sahte ekran varsayılan fps değeri (1-600)\n" +
              "-fp string             varsayılan yazı tipi yolu\n" +
              "+fontserverconnections yazı tipi yolunda yazı tipi sunucusu bağlantılarına izin ver\n" +
              "-fontserverconnections yazı tipi yolunda yazı tipi sunucusu bağlantılarını engelle (varsayılan)\n" +
              "-help                  bu seçenekleri gösteren mesajı yazdırır\n" +
              "+iglx                  dolaylı GLX bağlamı oluşturmaya izin ver\n" +
              "-iglx                  dolaylı GLX bağlamı oluşturmayı engelle (varsayılan)\n" +
              "-I                     kalan tüm argümanları yoksay\n" +
              "-ld int                veri alanını N Kb ile sınırla\n" +
              "-lf int                açık dosya sayısını N ile sınırla\n" +
              "-ls int                yığın alanını N Kb ile sınırla\n" +
              "-nolock                kilitleme mekanizmasını devre dışı bırak\n" +
              "-maxclients n          en fazla istemci sayısını ayarla (ikinin kuvveti)\n" +
              "-nolisten string       protokol üzerinde dinleme\n" +
              "-listen string         protokol üzerinde dinle\n" +
              "-noreset               son istemci kapandıktan sonra sıfırlama\n" +
              "-background [none]     kök pencereyi arka plansız oluştur\n" +
              "-reset                 son istemci kapandıktan sonra sıfırla\n" +
              "-p #                   ekran koruyucu desen süresi (dakika)\n" +
              "-pn                    tüm portlarda dinleme başarısızlığını kabul et\n" +
              "-nopn                  tüm portlarda dinleme başarısızlığını reddet\n" +
              "-r                     otomatik tekrarı kapatır\n" +
              "r                      otomatik tekrarı açar\n" +
              "-render [default|mono|gray|color] render renk ayırma ilkesini ayarla\n" +
              "-retro                 klasik noktalı arka plan ve imleçle başlat\n" +
              "-s #                   ekran koruyucu zaman aşımı (dakika)\n" +
              "-seat string           çalışacağı oturum (seat) adı\n" +
              "-t #                   varsayılan işaretçi eşiği (piksel/t)\n" +
              "-terminate [delay]     sunucu sıfırlamasında sonlandır (isteğe bağlı gecikme sn)\n" +
              "-tst                   test uzantılarını devre dışı bırak\n" +
              "ttyxx                  init tarafından /dev/ttyxx üzerinde başlatılan sunucu\n" +
              "v                      ekran koruyucu için görüntü karartma\n" +
              "-v                     görüntü karartmadan ekran koruyucu\n" +
              "-verbose [n]           ayrıntılı başlangıç mesajları\n" +
              "-wr                    kök pencereyi beyaz arka planla oluştur\n" +
              "-maxbigreqsize         en büyük bigrequest boyutunu ayarla\n" +
              "+xinerama              XINERAMA uzantısını etkinleştir\n" +
              "-xinerama              XINERAMA uzantısını devre dışı bırak\n" +
              "-dumbSched             akıllı zamanlamayı ve iş parçacıklı girdiyi kapat, eski davranışı kullan\n" +
              "-schedInterval int     zamanlayıcı aralığını ms cinsinden ayarla\n" +
              "+extension name        uzantıyı etkinleştir\n" +
              "-extension name        uzantıyı devre dışı bırak\n" +
              " Yalnızca aşağıdaki uzantılar çalışma zamanında etkinleştirilebilir/devre dışı bırakılabilir:\n" +
              "\tGeneric Event Extension\n" +
              "\tSHAPE\n" +
              "\tMIT-SHM\n" +
              "\tXTEST\n" +
              "\tXINERAMA\n" +
              "\tXFIXES\n" +
              "\tRENDER\n" +
              "\tRANDR\n" +
              "\tCOMPOSITE\n" +
              "\tDAMAGE\n" +
              "\tMIT-SCREEN-SAVER\n" +
              "\tDOUBLE-BUFFER\n" +
              "\tRECORD\n" +
              "\tDPMS\n" +
              "\tX-Resource\n" +
              "\tXVideo\n" +
              "\tXVideo-MotionCompensation\n" +
              "\tGLX\n" +
              "-query host-name       XDMCP için belirtilen sunucuya bağlan\n" +
              "-broadcast             XDMCP için yayın (broadcast) yap\n" +
              "-multicast [addr [hops]] XDMCP için IPv6 multicast\n" +
              "-indirect host-name    dolaylı XDMCP için belirtilen sunucuya bağlan\n" +
              "-port port-num         mesaj gönderilecek UDP port numarası\n" +
              "-from local-address    bağlantının yapılacağı yerel adresi belirt\n" +
              "-once                  tek oturumdan sonra sunucuyu sonlandır\n" +
              "-class display-class   manage isteğinde gönderilecek ekran sınıfını belirt\n" +
              "-displayID display-id  istek için üretici ekran kimliği\n" +
              "[+-]accessx [ timeout [ timeout_mask [ feedback [ options_mask] ] ] ]\n" +
              "                       accessx tuş dizilerini etkinleştir/devre dışı bırak\n" +
              "-ardelay               XKB otomatik tekrar gecikmesini ayarla\n" +
              "-arinterval            XKB otomatik tekrar aralığını ayarla\n" +
              "-xstartup \"komut\"\n" +
              "-- komut argümanlar... sunucu açıldıktan sonra `komut`'u başlat\n" +
              "-legacy-drawing        AHardwareBuffer olmadan eski çizim yolunu kullan\n" +
              "-force-bgra            renkleri ters çevirmeye zorla (RGBA->BGRA)\n" +
              "-disable-dri3          DRI3 desteğini devre dışı bırak (lavapipe çalışması için)\n" +
              "-force-sysvshm         SysV shm sistem çağrılarını zorla\n" +
              "-check-drawing         yalnızca bir test görüntüsü çizebilen sunucu çalıştır (kök pencere çiziminin çalışıp çalışmadığını test etmek için),\n" +
              "-disable-gpu-present   Present kopyalamalarını GPU'ya aktarmayı kapat, her zaman CPU yolunu kullan\n" +
              "-glamor, -no-glamor    glamor'u (GPU 2D hızlandırma) etkinleştir veya devre dışı bırak, varsayılan olarak kapalı\n" +
              "-glamor-extra          deneysel glamor root ring, flip guard ve gölge yenilemeyi etkinleştir (-glamor ile kullanılamaz)\n" +
              "                       (TX11_RGBA_BACKING=1 RGBA backing pixmap'lerini açar; 0/boş kapatır)\n" +
              "-tag etiket            bu ekranı etiketle tanımlanan ayrı bir Android penceresinde aç\n" +
              "-enable-gnome-inhibit  org.gnome.SessionManager Inhibit/Uninhibit/IsInhibited D-Bus köprüsünü isteğe bağlı aç (varsayılan: kapalı)\n"
            : "use: X [:<display>] [option]\n" +
              "-a #                   default pointer acceleration (factor)\n" +
              "-ac                    disable access control restrictions\n" +
              "-audit int             set audit trail level\n" +
              "-auth file             select authorization file\n" +
              "-br                    create root window with black background\n" +
              "+bs                    enable any backing store support\n" +
              "-bs                    disable any backing store support\n" +
              "+byteswappedclients    Allow clients with endianness different to that of the server\n" +
              "-byteswappedclients    Prohibit clients with endianness different to that of the server\n" +
              "-c                     turns off key-click\n" +
              "c #                    key-click volume (0-100)\n" +
              "-cc int                default color visual class\n" +
              "-nocursor              disable the cursor\n" +
              "-core                  generate core dump on fatal error\n" +
              "-displayfd fd          file descriptor to write display number to when ready to connect\n" +
              "-dpi int               screen resolution in dots per inch\n" +
              "-dpms                  disables VESA DPMS monitor control\n" +
              "-deferglyphs [none|all|16] defer loading of [no|all|16-bit] glyphs\n" +
              "-f #                   bell base (0-100)\n" +
              "-fakescreenfps #       fake screen default fps (1-600)\n" +
              "-fp string             default font path\n" +
              "+fontserverconnections Allow font server connections in the font path\n" +
              "-fontserverconnections Prohibit font server connections in the font path (default)\n" +
              "-help                  prints message with these options\n" +
              "+iglx                  Allow creating indirect GLX contexts\n" +
              "-iglx                  Prohibit creating indirect GLX contexts (default)\n" +
              "-I                     ignore all remaining arguments\n" +
              "-ld int                limit data space to N Kb\n" +
              "-lf int                limit number of open files to N\n" +
              "-ls int                limit stack space to N Kb\n" +
              "-nolock                disable the locking mechanism\n" +
              "-maxclients n          set maximum number of clients (power of two)\n" +
              "-nolisten string       don't listen on protocol\n" +
              "-listen string         listen on protocol\n" +
              "-noreset               don't reset after last client exists\n" +
              "-background [none]     create root window with no background\n" +
              "-reset                 reset after last client exists\n" +
              "-p #                   screen-saver pattern duration (minutes)\n" +
              "-pn                    accept failure to listen on all ports\n" +
              "-nopn                  reject failure to listen on all ports\n" +
              "-r                     turns off auto-repeat\n" +
              "r                      turns on auto-repeat\n" +
              "-render [default|mono|gray|color] set render color alloc policy\n" +
              "-retro                 start with classic stipple and cursor\n" +
              "-s #                   screen-saver timeout (minutes)\n" +
              "-seat string           seat to run on\n" +
              "-t #                   default pointer threshold (pixels/t)\n" +
              "-terminate [delay]     terminate at server reset (optional delay in sec)\n" +
              "-tst                   disable testing extensions\n" +
              "ttyxx                  server started from init on /dev/ttyxx\n" +
              "v                      video blanking for screen-saver\n" +
              "-v                     screen-saver without video blanking\n" +
              "-verbose [n]           verbose startup messages\n" +
              "-wr                    create root window with white background\n" +
              "-maxbigreqsize         set maximal bigrequest size\n" +
              "+xinerama              Enable XINERAMA extension\n" +
              "-xinerama              Disable XINERAMA extension\n" +
              "-dumbSched             Disable smart scheduling and threaded input, enable old behavior\n" +
              "-schedInterval int     Set scheduler interval in msec\n" +
              "+extension name        Enable extension\n" +
              "-extension name        Disable extension\n" +
              " Only the following extensions can be run-time enabled/disabled:\n" +
              "\tGeneric Event Extension\n" +
              "\tSHAPE\n" +
              "\tMIT-SHM\n" +
              "\tXTEST\n" +
              "\tXINERAMA\n" +
              "\tXFIXES\n" +
              "\tRENDER\n" +
              "\tRANDR\n" +
              "\tCOMPOSITE\n" +
              "\tDAMAGE\n" +
              "\tMIT-SCREEN-SAVER\n" +
              "\tDOUBLE-BUFFER\n" +
              "\tRECORD\n" +
              "\tDPMS\n" +
              "\tX-Resource\n" +
              "\tXVideo\n" +
              "\tXVideo-MotionCompensation\n" +
              "\tGLX\n" +
              "-query host-name       contact named host for XDMCP\n" +
              "-broadcast             broadcast for XDMCP\n" +
              "-multicast [addr [hops]] IPv6 multicast for XDMCP\n" +
              "-indirect host-name    contact named host for indirect XDMCP\n" +
              "-port port-num         UDP port number to send messages to\n" +
              "-from local-address    specify the local address to connect from\n" +
              "-once                  Terminate server after one session\n" +
              "-class display-class   specify display class to send in manage\n" +
              "-displayID display-id  manufacturer display ID for request\n" +
              "[+-]accessx [ timeout [ timeout_mask [ feedback [ options_mask] ] ] ]\n" +
              "                       enable/disable accessx key sequences\n" +
              "-ardelay               set XKB autorepeat delay\n" +
              "-arinterval            set XKB autorepeat interval\n" +
              "-xstartup \"command\"\n" +
              "-- command args...     start `command` after server startup\n" +
              "-legacy-drawing        use legacy drawing, without using AHardwareBuffers\n" +
              "-force-bgra            force flipping colours (RGBA->BGRA)\n" +
              "-disable-dri3          disabling DRI3 support (to let lavapipe work)\n" +
              "-force-sysvshm         force using SysV shm syscalls\n" +
              "-check-drawing         run server only able to draw some test image (for testing if rendering root window works or not),\n" +
              "-disable-gpu-present   disable offloading Present copies to the GPU, always use the CPU path\n" +
              "-glamor, -no-glamor    enable or disable glamor (GPU 2D acceleration), disabled by default\n" +
              "-glamor-extra          enable experimental glamor root ring, flip guard, and shadow refresh (cannot be used with -glamor)\n" +
              "                       (TX11_RGBA_BACKING=1 enables RGBA backing pixmaps; 0/empty disables)\n" +
              "-tag tag               open this display in a separate Android window identified by tag\n" +
              "-enable-gnome-inhibit  opt-in org.gnome.SessionManager Inhibit/Uninhibit/IsInhibited D-Bus bridge (disabled by default)\n";
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "skip_next=0\n" +
            "show_help=0\n" +
            "verbose_help=0\n" +
            "for arg in \"$@\"; do\n" +
            "  if [ \"$skip_next\" -eq 1 ]; then\n" +
            "    skip_next=0\n" +
            "    continue\n" +
            "  fi\n" +
            "  case \"$arg\" in\n" +
            "    --) break ;;\n" +
            "    -xstartup|-tag) skip_next=1 ;;\n" +
            "    -h|-help|--help) show_help=1; break ;;\n" +
            "    -h-verbose|-help-verbose|--help-verbose) verbose_help=1; break ;;\n" +
            "  esac\n" +
            "done\n" +
            "if [ \"$show_help\" -eq 1 ]; then\n" +
            "  cat <<'EOF'\n" +
            helpText +
            "EOF\n" +
            "  exit 0\n" +
            "fi\n" +
            "if [ \"$verbose_help\" -eq 1 ]; then\n" +
            "  cat <<'VERBOSE_EOF'\n" +
            verboseHelpText +
            "VERBOSE_EOF\n" +
            "  exit 0\n" +
            "fi\n" +
            "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then\n" +
            "  echo \"" + headlessMsg + "\"\n" +
            "  exit 1\n" +
            "fi\n" +
            "if [ \"$(getprop ro.build.version.sdk)\" -lt \"24\" ]; then\n" +
            "  echo \"" + minAndroidMsg + "\"\n" +
            "  exit 1\n" +
            "fi\n" +
            "[ -z \"${LD_LIBRARY_PATH+x}\" ] || export XSTARTUP_LD_LIBRARY_PATH=\"$LD_LIBRARY_PATH\"\n" +
            "[ -z \"${LD_PRELOAD+x}\" ] || export XSTARTUP_LD_PRELOAD=\"$LD_PRELOAD\"\n" +
            "[ -z \"${CLASSPATH+x}\" ] || export XSTARTUP_CLASSPATH=\"$CLASSPATH\"\n" +
            "APK_PATH=\"/data/data/com.termux/files/usr/libexec/termux-x11/base.apk\"\n" +
            "if [ ! -e \"$APK_PATH\" ]; then\n" +
            "  APK_PATH=\"$(env -u LD_LIBRARY_PATH -u LD_PRELOAD /system/bin/pm path com.termux 2>/dev/null | head -n 1 | cut -d: -f2)\"\n" +
            "fi\n" +
            "export CLASSPATH=\"$APK_PATH\"\n" +
            "unset LD_LIBRARY_PATH LD_PRELOAD\n" +
            "[ -n \"$(trap -p USR1)\" ] && export TERMUX_X11_NOTIFY_PARENT=1\n" +
            "exec /system/bin/app_process -Xnoimage-dex2oat / --nice-name=\"termux-x11 com.termux $*\" com.termux.x11.CmdEntryPoint \"$@\"\n";
    }

    static String getTermuxX11PreferenceScriptContent(boolean isTurkish) {
        String headlessMsg = isTurkish
            ? "Başsız (headless) sistem algılandı. Termux:X11 çalışmak için standart Android gerektirir."
            : "Headless system detected. Termux:X11 requires standard Android to work.";
        String minAndroidMsg = isTurkish
            ? "Termux:X11 en az Android 7 veya daha yeni bir sürüm gerektirir."
            : "Termux:X11 requires at least Android 7 or newer.";
        String helpText = isTurkish
            ? "Kullanım: termux-x11-preference [list] {anahtar:değer} [{anahtar2:değer2}]...\n" +
              "\n" +
              "Komutlar ve seçenekler:\n" +
              "  list                        Tüm ayarları ve güncel değerlerini listele\n" +
              "  anahtar:değer               Belirtilen ayarı güncelle\n" +
              "  -h, -help, --help           Bu yardım özetini stdout'a yaz ve çık\n" +
              "\n" +
              "Argüman verilmezse stdin üzerinden \"anahtar\"=\"değer\" satırları okunur.\n"
            : "Usage: termux-x11-preference [list] {key:value} [{key2:value2}]...\n" +
              "\n" +
              "Commands and options:\n" +
              "  list                        List all preferences and their current values\n" +
              "  key:value                   Update the specified preference\n" +
              "  -h, -help, --help           Show this help summary on stdout and exit\n" +
              "\n" +
              "When no arguments are given, \"key\"=\"value\" lines are read from stdin.\n";
        String wrongMsg = isTurkish ? "Bir şeyler ters gitti." : "Something went wrong.";
        String listResultMsg = isTurkish ? "list: Beklenmeyen sonuç $result" : "list: Unexpected result $result";
        String unrecognizedMsg = isTurkish ? "Tanınmayan seçenek $1" : "Unrecognized option $1";
        String setResultMsg = isTurkish ? "set: Beklenmeyen sonuç $result" : "set: Unexpected result $result";
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "for arg in \"$@\"; do\n" +
            "  case \"$arg\" in\n" +
            "    -h|-help|--help)\n" +
            "      cat <<'EOF'\n" +
            helpText +
            "EOF\n" +
            "      exit 0\n" +
            "      ;;\n" +
            "  esac\n" +
            "done\n" +
            "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then\n" +
            "  echo \"" + headlessMsg + "\"\n" +
            "  exit 1\n" +
            "fi\n" +
            "if [ \"$(getprop ro.build.version.sdk)\" -lt \"24\" ]; then\n" +
            "  echo \"" + minAndroidMsg + "\"\n" +
            "  exit 1\n" +
            "fi\n" +
            "if [ \"$(getprop ro.build.version.sdk)\" -ge \"34\" ]; then\n" +
            "  unset LD_LIBRARY_PATH LD_PRELOAD\n" +
            "  APK_PATH=\"/data/data/com.termux/files/usr/libexec/termux-x11/base.apk\"\n" +
            "  if [ ! -e \"$APK_PATH\" ]; then\n" +
            "    APK_PATH=\"$(/system/bin/pm path com.termux 2>/dev/null | head -n 1 | cut -d: -f2)\"\n" +
            "  fi\n" +
            "  export CLASSPATH=\"$APK_PATH\"\n" +
            "  exec /system/bin/app_process -Xnoimage-dex2oat / com.termux.x11.LoriePreferences\\$Receiver \"$@\"\n" +
            "fi\n\n" +
            "COMMAND=(\"env\" \"-u\" \"LD_LIBRARY_PATH\" \"-u\" \"LD_PRELOAD\" \"am\" \"broadcast\" \"-a\" \"com.termux.x11.CHANGE_PREFERENCE\" \"-p\" \"com.termux\")\n" +
            "help() {\n" +
            "  echo \"$0 [list] {key:value} [{key2:value2}]...\"\n" +
            "  exit 1\n" +
            "}\n\n" +
            "list() {\n" +
            "  output=\"$(\"${COMMAND[@]}\" -e list null 2>&1)\"\n" +
            "  result=$(sed -n '/result=[0-9]*/{s/.*result=\\([0-9]*\\).*/\\1/p;q;}' <<< \"$output\")\n" +
            "  if [[ \"$result\" == \"0\" ]]; then\n" +
            "    echo \"" + wrongMsg + "\"\n" +
            "    exit 1\n" +
            "  fi\n" +
            "  if [[ \"$result\" == \"2\" ]] || [[ \"$result\" == \"4\" ]]; then\n" +
            "    echo \"$(echo \"$output\" | sed -z 's/.*data=\"\\([^\"]*\\)*/\\1/' | sed '${s/\"$//}')\"\n" +
            "    exit 0\n" +
            "  fi\n" +
            "  echo \"" + listResultMsg + "\"\n" +
            "  echo \"$output\"\n" +
            "  exit 1\n" +
            "}\n\n" +
            "if [ $# -eq 0 ]; then\n" +
            "  if [ -t 0 ]; then\n" +
            "    help\n" +
            "  else\n" +
            "    OLD_LENGTH=\"${#COMMAND[@]}\"\n" +
            "    while IFS= read -r line || [[ -n \"$line\" ]]; do\n" +
            "      [ -z \"$line\" ] && continue\n" +
            "      key=$(echo \"$line\" | sed -E 's/^\"([^\"]+)\".*/\\1/')\n" +
            "      value=$(echo \"$line\" | sed -E 's/^\"[^\"]+\"=\"(.*)\"/\\1/')\n" +
            "      COMMAND+=(\"-e\" \"$key\" \"$value\")\n" +
            "    done\n" +
            "    if [[ \"$OLD_LENGTH\" == \"${#COMMAND[@]}\" ]]; then\n" +
            "      help\n" +
            "    fi\n" +
            "  fi\n" +
            "fi\n\n" +
            "while [[ $# -gt 0 ]]; do\n" +
            "  case $1 in\n" +
            "    list) list;;\n" +
            "    *:*) COMMAND+=(\"-e\" \"${1%%:*}\" \"${1#*:}\");;\n" +
            "    *) echo \"" + unrecognizedMsg + "\"; help\n" +
            "  esac\n" +
            "  shift\n" +
            "done\n\n" +
            "output=\"$(\"${COMMAND[@]}\")\"\n" +
            "result=$(sed -n '/result=[0-9]*/{s/.*result=\\([0-9]*\\).*/\\1/p;q;}' <<< \"$output\")\n" +
            "if [[ \"$result\" == \"0\" ]]; then\n" +
            "  echo \"" + wrongMsg + "\"\n" +
            "  exit 1\n" +
            "fi\n\n" +
            "if [[ \"$result\" == \"2\" ]] || [[ \"$result\" == \"4\" ]]; then\n" +
            "  echo \"$(echo \"$output\" | sed -z 's/.*data=\"\\([^\"]*\\)*/\\1/' | sed '${s/\"$//}')\"\n" +
            "  exit 0\n" +
            "fi\n\n" +
            "echo \"" + setResultMsg + "\"\n" +
            "echo \"$output\"\n" +
            "exit 1\n";
    }

    static String getTermuxX11EnvScriptContent() {
        return "#!/data/data/com.termux/files/usr/bin/bash\n" +
            "# Modern Termux: X11 GPU Donanım Hızlandırma Ortam Sarmalayıcısı\n" +
            "HW_ACCEL_FLAG=\"/data/data/com.termux/files/usr/tmp/.lorie_hwaccel\"\n" +
            "USE_GPU=1\n" +
            "if [ -f \"$HW_ACCEL_FLAG\" ] && [ \"$(cat \"$HW_ACCEL_FLAG\" 2>/dev/null)\" = \"0\" ]; then\n" +
            "  USE_GPU=0\n" +
            "fi\n\n" +
            "if [ \"$USE_GPU\" = \"1\" ] && [ -e /system/lib64/libvulkan.so ]; then\n" +
            "  export GALLIUM_DRIVER=zink\n" +
            "  export MESA_LOADER_DRIVER_OVERRIDE=zink\n" +
            "  export LIBGL_ALWAYS_SOFTWARE=0\n" +
            "  export LIBGL_DRI3_ENABLE=1\n" +
            "  export TERMUX_X11_AHB_DRI3=1\n" +
            "  if [ -e /dev/kgsl-3d0 ] && [ -f /data/data/com.termux/files/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json ]; then\n" +
            "    export VK_ICD_FILENAMES=/data/data/com.termux/files/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json\n" +
            "  fi\n" +
            "else\n" +
            "  export MESA_LOADER_DRIVER_OVERRIDE=llvmpipe\n" +
            "  export LIBGL_ALWAYS_SOFTWARE=1\n" +
            "  unset TERMUX_X11_AHB_DRI3\n" +
            "fi\n\n" +
            "if [ $# -gt 0 ]; then\n" +
            "  exec \"$@\"\n" +
            "fi\n";
    }

    static String getModernTermuxX11ProfileContent() {
        return "# Modern Termux: Otomatik X11 GPU Donanım Hızlandırma Enjeksiyonu\n" +
            "HW_ACCEL_FLAG=\"/data/data/com.termux/files/usr/tmp/.lorie_hwaccel\"\n" +
            "if [ -n \"$DISPLAY\" ] || [ -S /data/data/com.termux/files/usr/tmp/.X11-unix/X0 ]; then\n" +
            "  USE_GPU=1\n" +
            "  if [ -f \"$HW_ACCEL_FLAG\" ] && [ \"$(cat \"$HW_ACCEL_FLAG\" 2>/dev/null)\" = \"0\" ]; then\n" +
            "    USE_GPU=0\n" +
            "  fi\n" +
            "  if [ \"$USE_GPU\" = \"1\" ] && [ -e /system/lib64/libvulkan.so ]; then\n" +
            "    export GALLIUM_DRIVER=zink\n" +
            "    export MESA_LOADER_DRIVER_OVERRIDE=zink\n" +
            "    export LIBGL_ALWAYS_SOFTWARE=0\n" +
            "    export LIBGL_DRI3_ENABLE=1\n" +
            "    export TERMUX_X11_AHB_DRI3=1\n" +
            "    if [ -e /dev/kgsl-3d0 ] && [ -f /data/data/com.termux/files/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json ]; then\n" +
            "      export VK_ICD_FILENAMES=/data/data/com.termux/files/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json\n" +
            "    fi\n" +
            "  fi\n" +
            "fi\n";
    }

    static void ensureHardwareAccelFlagSeeded(File flagFile) {
        if (flagFile == null || flagFile.exists()) return;
        try {
            File parent = flagFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(flagFile)) {
                fos.write("1\n".getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}
    }

    public static void syncLanguageManagedPrefixFiles(Context context) {
        syncLanguageManagedPrefixFiles(context, null);
    }

    public static void syncLanguageManagedPrefixFiles(Context context, String explicitLanguageTag) {
        synchronized (PREFIX_SYNC_LOCK) {
            if (!FileUtils.directoryFileExists(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, true)) {
                return;
            }
            boolean isTurkish = AppLanguageManager.isTurkishLocale(context, explicitLanguageTag);
            ensureModernTermuxMotdExists(isTurkish);
            ensureSetupMicrophoneScriptExists(isTurkish);
            ensureSetupStorageScriptExists(isTurkish);
            ensureTermuxMotdRefreshScriptExists(isTurkish);
            ensureTermuxX11FilesExist(context, isTurkish);
        }
    }

    static void ensureTermuxX11FilesExist(Context context, boolean isTurkish) {
        try {
            File binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR;
            if (!binDir.exists() || !binDir.isDirectory()) return;

            writeScriptIfChanged(new File(binDir, "termux-x11"), getTermuxX11ScriptContent(isTurkish), 0700);
            writeScriptIfChanged(new File(binDir, "termux-x11-preference"), getTermuxX11PreferenceScriptContent(isTurkish), 0700);
            writeScriptIfChanged(new File(binDir, "termux-x11-env"), getTermuxX11EnvScriptContent(), 0700);

            File profileDir = new File(TERMUX_PREFIX_DIR, "etc/profile.d");
            if (!profileDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                profileDir.mkdirs();
            }
            File x11ProfileScript = new File(profileDir, "modern-termux-x11-env.sh");
            try (FileOutputStream outStream = new FileOutputStream(x11ProfileScript)) {
                outStream.write(getModernTermuxX11ProfileContent().getBytes(StandardCharsets.UTF_8));
            }
            //noinspection OctalInteger
            Os.chmod(x11ProfileScript.getAbsolutePath(), 0644);

            ensureHardwareAccelFlagSeeded(new File(TERMUX_PREFIX_DIR, "tmp/.lorie_hwaccel"));

            if (context != null && context.getApplicationInfo() != null) {
                File libexecDir = new File(TERMUX_PREFIX_DIR, "libexec/termux-x11");
                if (!libexecDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    libexecDir.mkdirs();
                }

                File apkSymlink = new File(libexecDir, "base.apk");
                //noinspection ResultOfMethodCallIgnored
                apkSymlink.delete();
                if (context.getApplicationInfo().sourceDir != null) {
                    Os.symlink(context.getApplicationInfo().sourceDir, apkSymlink.getAbsolutePath());
                }

                File libSymlink = new File(libexecDir, "libXlorie.so");
                //noinspection ResultOfMethodCallIgnored
                libSymlink.delete();
                if (context.getApplicationInfo().nativeLibraryDir != null) {
                    Os.symlink(context.getApplicationInfo().nativeLibraryDir + "/libXlorie.so", libSymlink.getAbsolutePath());
                }

                File xkbDir = new File(TERMUX_PREFIX_DIR, "share/xkeyboard-config-2");
                File xkbLegacyDir = new File(TERMUX_PREFIX_DIR, "share/X11/xkb");
                if (!xkbDir.exists() && !xkbLegacyDir.exists() && context.getAssets() != null) {
                    try (ZipInputStream zis = new ZipInputStream(context.getAssets().open("xkb.zip"))) {
                        byte[] buf = new byte[8192];
                        ZipEntry entry;
                        String canonicalPrefix = TERMUX_PREFIX_DIR.getCanonicalPath();
                        while ((entry = zis.getNextEntry()) != null) {
                            File outFile = new File(TERMUX_PREFIX_DIR, entry.getName());
                            if (!outFile.getCanonicalPath().startsWith(canonicalPrefix + File.separator)) {
                                continue;
                            }
                            if (entry.isDirectory()) {
                                //noinspection ResultOfMethodCallIgnored
                                outFile.mkdirs();
                            } else {
                                File parent = outFile.getParentFile();
                                if (parent != null && !parent.exists()) {
                                    //noinspection ResultOfMethodCallIgnored
                                    parent.mkdirs();
                                }
                                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                                    int len;
                                    while ((len = zis.read(buf)) != -1) {
                                        fos.write(buf, 0, len);
                                    }
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    static void setupBootstrapIfNeeded(final Activity activity, final Runnable whenDone) {
        String bootstrapErrorMessage;
        Error filesDirectoryAccessibleError;

        // This will also call Context.getFilesDir(), which should ensure that termux files directory
        // is created if it does not already exist
        filesDirectoryAccessibleError = TermuxFileUtils.isTermuxFilesDirectoryAccessible(activity, true, true);
        boolean isFilesDirectoryAccessible = filesDirectoryAccessibleError == null;

        // Termux can only be run as the primary user (device owner) since only that
        // account has the expected file system paths. Verify that:
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !PackageUtils.isCurrentUserThePrimaryUser(activity)) {
            bootstrapErrorMessage = activity.getString(R.string.bootstrap_error_not_primary_user_message,
                MarkdownUtils.getMarkdownCodeForString(TERMUX_PREFIX_DIR_PATH, false));
            Logger.logError(LOG_TAG, "isFilesDirectoryAccessible: " + isFilesDirectoryAccessible);
            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            showBootstrapFatalDialog(activity,
                activity.getString(R.string.bootstrap_error_title),
                bootstrapErrorMessage,
                true);
            return;
        }

        if (!isFilesDirectoryAccessible) {
            bootstrapErrorMessage = Error.getMinimalErrorString(filesDirectoryAccessibleError);
            //noinspection SdCardPath
            if (PackageUtils.isAppInstalledOnExternalStorage(activity) &&
                !TermuxConstants.TERMUX_FILES_DIR_PATH.equals(activity.getFilesDir().getAbsolutePath().replaceAll("^/data/user/0/", "/data/data/"))) {
                bootstrapErrorMessage += "\n\n" + activity.getString(R.string.bootstrap_error_installed_on_portable_sd,
                    MarkdownUtils.getMarkdownCodeForString(TERMUX_PREFIX_DIR_PATH, false));
            }

            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            showBootstrapFatalDialog(activity,
                activity.getString(R.string.bootstrap_error_title),
                bootstrapErrorMessage,
                false);
            return;
        }

        if (!checkIfMinOrMaxSdkVersionIsIncompatible(activity,
                BuildConfig.TERMUX_APP__BOOTSTRAP_MIN_SDK, BuildConfig.TERMUX_APP__BOOTSTRAP_MIN_RELEASE,
                BuildConfig.TERMUX_APP__BOOTSTRAP_MAX_SDK, BuildConfig.TERMUX_APP__BOOTSTRAP_MAX_RELEASE)) {
            return;
        }

        // If prefix directory exists, even if its a symlink to a valid directory and symlink is not broken/dangling
        if (FileUtils.directoryFileExists(TERMUX_PREFIX_DIR_PATH, true)) {
            if (shouldInstallBootstrap(TERMUX_PREFIX_DIR, TermuxFileUtils.isTermuxPrefixDirectoryEmpty())) {
                Logger.logInfo(LOG_TAG, "The termux prefix directory \"" + TERMUX_PREFIX_DIR_PATH + "\" is empty, only contains ignored files, or is missing bin/.");
            } else {
                TermuxAppSharedPreferences preferences = TermuxAppSharedPreferences.build(activity);
                SharedPreferences sharedPreferences = preferences != null ? preferences.getSharedPreferences() : null;
                int lastVersionCode = SharedPreferenceUtils.getInt(sharedPreferences, TERMUX_APP.KEY_LAST_BOOTSTRAP_VERSION_CODE, 0);
                int currentVersionCode = BuildConfig.VERSION_CODE;

                if (lastVersionCode < currentVersionCode) {
                    showProgressDialog(activity, activity.getString(R.string.bootstrap_updater_body));
                    new Thread() {
                        @Override
                        public void run() {
                            try {
                                Logger.logInfo(LOG_TAG, "Updating " + TermuxConstants.TERMUX_APP_NAME + " bootstrap components.");
                                syncLanguageManagedPrefixFiles(activity);
                                ensureTermuxApiFilesExist(activity);
                                SharedPreferenceUtils.setInt(sharedPreferences, TERMUX_APP.KEY_LAST_BOOTSTRAP_VERSION_CODE, currentVersionCode, true);
                            } catch (Exception e) {
                                Logger.logStackTraceWithMessage(LOG_TAG, "Error updating bootstrap components", e);
                            } finally {
                                activity.runOnUiThread(() -> {
                                    hideProgressDialog(activity);
                                    whenDone.run();
                                });
                            }
                        }
                    }.start();
                    return;
                }

                syncLanguageManagedPrefixFiles(activity);
                ensureTermuxApiFilesExist(activity);
                whenDone.run();
                return;
            }
        } else if (FileUtils.fileExists(TERMUX_PREFIX_DIR_PATH, false)) {
            Logger.logInfo(LOG_TAG, "The termux prefix directory \"" + TERMUX_PREFIX_DIR_PATH + "\" does not exist but another file exists at its destination.");
        }

        final AtomicBoolean errorDialogShown = new AtomicBoolean(false);
        showProgressDialog(activity, activity.getString(R.string.bootstrap_installer_body));
        new Thread() {
            @Override
            public void run() {
                try {
                    Logger.logInfo(LOG_TAG, "Installing " + TermuxConstants.TERMUX_APP_NAME + " bootstrap packages.");

                    Error error;

                    // Delete prefix staging directory or any file at its destination
                    error = FileUtils.deleteFile("termux prefix staging directory", TERMUX_STAGING_PREFIX_DIR_PATH, true);
                    if (error != null) {
                        errorDialogShown.set(true);
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Delete prefix directory or any file at its destination
                    error = FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true);
                    if (error != null) {
                        errorDialogShown.set(true);
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Create prefix staging directory if it does not already exist and set required permissions
                    error = TermuxFileUtils.isTermuxPrefixStagingDirectoryAccessible(true, true);
                    if (error != null) {
                        errorDialogShown.set(true);
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Create prefix directory if it does not already exist and set required permissions
                    error = TermuxFileUtils.isTermuxPrefixDirectoryAccessible(true, true);
                    if (error != null) {
                        errorDialogShown.set(true);
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    Logger.logInfo(LOG_TAG, "Extracting bootstrap zip to prefix staging directory \"" + TERMUX_STAGING_PREFIX_DIR_PATH + "\".");

                    final byte[] buffer = new byte[8096];
                    final List<Pair<String, String>> symlinks = new ArrayList<>(50);

                    final byte[] zipBytes = loadZipBytes();
                    try (ZipInputStream zipInput = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
                        ZipEntry zipEntry;
                        while ((zipEntry = zipInput.getNextEntry()) != null) {
                            if (zipEntry.getName().equals("SYMLINKS.txt")) {
                                BufferedReader symlinksReader = new BufferedReader(new InputStreamReader(zipInput));
                                String line;
                                while ((line = symlinksReader.readLine()) != null) {
                                    String[] parts = line.split("←");
                                    if (parts.length != 2)
                                        throw new RuntimeException("Malformed symlink line: " + line);
                                    String oldPath = parts[0];
                                    String newPath = TERMUX_STAGING_PREFIX_DIR_PATH + "/" + parts[1];
                                    symlinks.add(Pair.create(oldPath, newPath));

                                    error = ensureDirectoryExists(new File(newPath).getParentFile());
                                    if (error != null) {
                                        errorDialogShown.set(true);
                                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                                        return;
                                    }
                                }
                            } else {
                                String zipEntryName = zipEntry.getName();
                                File targetFile = new File(TERMUX_STAGING_PREFIX_DIR, zipEntryName);

                                // Security check to prevent Zip Slip (path traversal) vulnerability
                                String canonicalDestDirPath = TERMUX_STAGING_PREFIX_DIR.getCanonicalPath();
                                String canonicalTargetFilePath = targetFile.getCanonicalPath();
                                if (!canonicalTargetFilePath.startsWith(canonicalDestDirPath + File.separator)) {
                                    throw new IOException("Zip entry is outside of target dir: " + zipEntryName);
                                }

                                boolean isDirectory = zipEntry.isDirectory();

                                error = ensureDirectoryExists(isDirectory ? targetFile : targetFile.getParentFile());
                                if (error != null) {
                                    errorDialogShown.set(true);
                                    showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                                    return;
                                }

                                if (!isDirectory) {
                                    try (FileOutputStream outStream = new FileOutputStream(targetFile)) {
                                        int readBytes;
                                        while ((readBytes = zipInput.read(buffer)) != -1)
                                            outStream.write(buffer, 0, readBytes);
                                    }
                                    if (zipEntryName.startsWith("bin/") || zipEntryName.startsWith("libexec") ||
                                        zipEntryName.startsWith("lib/apt/apt-helper") || zipEntryName.startsWith("lib/apt/methods") ||
                                        zipEntryName.equals("etc/termux/bootstrap/termux-bootstrap-second-stage.sh")) {
                                        //noinspection OctalInteger
                                        Os.chmod(targetFile.getAbsolutePath(), 0700);
                                    }
                                }
                            }
                        }
                    }

                    if (symlinks.isEmpty())
                        throw new RuntimeException("No SYMLINKS.txt encountered");
                    for (Pair<String, String> symlink : symlinks) {
                        Os.symlink(symlink.first, symlink.second);
                    }

                    Logger.logInfo(LOG_TAG, "Moving termux prefix staging to prefix directory.");

                    if (!TERMUX_STAGING_PREFIX_DIR.renameTo(TERMUX_PREFIX_DIR)) {
                        throw new RuntimeException("Moving termux prefix staging to prefix directory failed");
                    }

                    // Run Termux bootstrap second stage.
                    String termuxBootstrapSecondStageFile = TERMUX_PREFIX_DIR_PATH + "/etc/termux/bootstrap/termux-bootstrap-second-stage.sh";
                    if (!FileUtils.fileExists(termuxBootstrapSecondStageFile, false)) {
                        Logger.logInfo(LOG_TAG, "Not running Termux bootstrap second stage since script not found at \"" + termuxBootstrapSecondStageFile + "\" path.");
                    } else {
                        if (!FileUtils.fileExists(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/bash", true)) {
                            Logger.logInfo(LOG_TAG, "Not running Termux bootstrap second stage since bash not found.");
                        }
                        Logger.logInfo(LOG_TAG, "Running Termux bootstrap second stage.");

                        ExecutionCommand executionCommand = new ExecutionCommand(-1,
                                termuxBootstrapSecondStageFile, null, null,
                                null, ExecutionCommand.Runner.APP_SHELL.getName(), false);
                        executionCommand.commandLabel = "Termux Bootstrap Second Stage Command";
                        executionCommand.backgroundCustomLogLevel = Logger.LOG_LEVEL_NORMAL;
                        AppShell appShell = AppShell.execute(activity, executionCommand, null, new TermuxShellEnvironment(), null, true);
                        if (appShell == null || !executionCommand.isSuccessful() || executionCommand.resultData.exitCode != 0) {
                            // Generate debug report before deleting broken prefix directory to get `stat` info at time of failure.
                            errorDialogShown.set(true);
                            showBootstrapErrorDialog(activity, whenDone, MarkdownUtils.getMarkdownCodeForString(executionCommand.toString(), true));

                            // Delete prefix directory as otherwise when app is restarted, the broken prefix directory would be used and logged into.
                            Logger.logInfo(LOG_TAG, "Deleting broken termux prefix.");
                            error = FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true);
                            if (error != null)
                                Logger.logErrorExtended(LOG_TAG, error.toString());
                            return;
                        }
                    }

                    Logger.logInfo(LOG_TAG, "Bootstrap packages installed successfully.");

                    syncLanguageManagedPrefixFiles(activity);
                    ensureTermuxApiFilesExist(activity);

                    TermuxAppSharedPreferences preferences = TermuxAppSharedPreferences.build(activity);
                    SharedPreferences sharedPreferences = preferences != null ? preferences.getSharedPreferences() : null;
                    SharedPreferenceUtils.setInt(sharedPreferences, TERMUX_APP.KEY_LAST_BOOTSTRAP_VERSION_CODE, BuildConfig.VERSION_CODE, true);

                    // Recreate env file since termux prefix was wiped earlier
                    TermuxShellEnvironment.writeEnvironmentToFile(activity);

                    activity.runOnUiThread(whenDone);

                } catch (final Exception e) {
                    errorDialogShown.set(true);
                    showBootstrapErrorDialog(activity, whenDone, Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(e)));

                } finally {
                    if (!errorDialogShown.get()) {
                        activity.runOnUiThread(() -> hideProgressDialog(activity));
                    }
                }
            }
        }.start();
    }

    public static boolean checkIfMinOrMaxSdkVersionIsIncompatible(Activity activity,
                                                                  Integer minSdk, String minRelease,
                                                                  Integer maxSdk, String maxRelease) {
        if (minSdk != null && minSdk > 0 && Build.VERSION.SDK_INT < minSdk) {
            String bootstrapErrorMessage = activity.getString(R.string.bootstrap_error_apk_bootstrap_variant_min_sdk_incompatible,
                    MarkdownUtils.getMarkdownCodeForString(TermuxBootstrap.TERMUX_APP_PACKAGE_VARIANT.getName(), false),
                    MarkdownUtils.getMarkdownCodeForString(Build.VERSION.RELEASE, false),
                    Build.VERSION.SDK_INT,
                    MarkdownUtils.getMarkdownCodeForString(minRelease, false),
                    minSdk);
            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            showBootstrapFatalDialog(activity,
                    activity.getString(R.string.bootstrap_error_title),
                    bootstrapErrorMessage,
                    true);
            return false;
        }

        if (maxSdk != null && maxSdk > 0 && Build.VERSION.SDK_INT > maxSdk) {
            String bootstrapErrorMessage = activity.getString(R.string.bootstrap_error_apk_bootstrap_variant_max_sdk_incompatible,
                    MarkdownUtils.getMarkdownCodeForString(TermuxBootstrap.TERMUX_APP_PACKAGE_VARIANT.getName(), false),
                    MarkdownUtils.getMarkdownCodeForString(Build.VERSION.RELEASE, false),
                    Build.VERSION.SDK_INT,
                    MarkdownUtils.getMarkdownCodeForString(maxRelease, false),
                    maxSdk);
            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            showBootstrapFatalDialog(activity,
                    activity.getString(R.string.bootstrap_error_title),
                    bootstrapErrorMessage,
                    true);
            return false;
        }

        return true;
    }

    public static void showBootstrapErrorDialog(Activity activity, Runnable whenDone, String message) {
        Logger.logErrorExtended(LOG_TAG, "Bootstrap Error:\n" + message);

        // Send a notification with the exception so that the user knows why bootstrap setup failed
        sendBootstrapCrashReportNotification(activity, message);

        activity.runOnUiThread(() -> {
            try {
                final ComposeView composeView = activity.findViewById(R.id.terminal_dialog_compose_view);
                if (composeView == null) return;
                TermuxTerminalDialogHost.showBootstrapError(
                    composeView,
                    activity.getString(R.string.bootstrap_error_title),
                    activity.getString(R.string.bootstrap_error_body),
                    message,
                    activity.getString(R.string.bootstrap_error_try_again),
                    activity.getString(R.string.bootstrap_error_abort),
                    false,
                    () -> {
                        FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true);
                        TermuxInstaller.setupBootstrapIfNeeded(activity, whenDone);
                        return Unit.INSTANCE;
                    },
                    () -> {
                        activity.finish();
                        return Unit.INSTANCE;
                    });
            } catch (RuntimeException ignored) {
                // Activity already dismissed or view tree detached - ignore.
            }
        });
    }

    private static void showBootstrapFatalDialog(final Activity activity, final String title,
                                                 final String technicalDetails,
                                                 final boolean exitOnDismiss) {
        activity.runOnUiThread(() -> {
            try {
                final ComposeView composeView = activity.findViewById(R.id.terminal_dialog_compose_view);
                if (composeView == null) {
                    if (exitOnDismiss) {
                        System.exit(0);
                    }
                    return;
                }
                TermuxTerminalDialogHost.showBootstrapError(
                    composeView,
                    title,
                    activity.getString(R.string.bootstrap_error_summary_check_details),
                    technicalDetails,
                    activity.getString(android.R.string.ok),
                    null,
                    !exitOnDismiss,
                    () -> {
                        if (exitOnDismiss) {
                            System.exit(0);
                        }
                        return Unit.INSTANCE;
                    },
                    exitOnDismiss ? null : () -> Unit.INSTANCE);
            } catch (RuntimeException ignored) {
                // Activity already dismissed - ignore.
            }
        });
    }

    private static void sendBootstrapCrashReportNotification(Activity activity, String message) {
        final String title = TermuxConstants.TERMUX_APP_NAME + " Bootstrap Error";

        // Add info of all install Termux plugin apps as well since their target sdk or installation
        // on external/portable sd card can affect Termux app files directory access or exec.
        TermuxCrashUtils.sendCrashReportNotification(activity, LOG_TAG,
            title, null, "## " + title + "\n\n" + message + "\n\n" +
                TermuxUtils.getTermuxDebugMarkdownString(activity),
            true, false, TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES, true);
    }

    static void setupStorageSymlinks(final Context context) {
        final String LOG_TAG = "termux-storage";
        final String title = TermuxConstants.TERMUX_APP_NAME + " Setup Storage Error";

        Logger.logInfo(LOG_TAG, "Setting up storage symlinks.");

        new Thread() {
            public void run() {
                try {
                    Error error;
                    File storageDir = TermuxConstants.TERMUX_STORAGE_HOME_DIR;

                    error = FileUtils.clearDirectory("~/storage", storageDir.getAbsolutePath());
                    if (error != null) {
                        Logger.logErrorAndShowToast(context, LOG_TAG, error.getMessage());
                        Logger.logErrorExtended(LOG_TAG, "Setup Storage Error\n" + error.toString());
                        TermuxCrashUtils.sendCrashReportNotification(context, LOG_TAG, title, null,
                            "## " + title + "\n\n" + Error.getErrorMarkdownString(error),
                            true, false, TermuxUtils.AppInfoMode.TERMUX_PACKAGE, true);
                        return;
                    }

                    Logger.logInfo(LOG_TAG, "Setting up storage symlinks at ~/storage/shared, ~/storage/downloads, ~/storage/dcim, ~/storage/pictures, ~/storage/music and ~/storage/movies for directories in \"" + Environment.getExternalStorageDirectory().getAbsolutePath() + "\".");

                    // Get primary storage root "/storage/emulated/0" symlink
                    File sharedDir = Environment.getExternalStorageDirectory();
                    Os.symlink(sharedDir.getAbsolutePath(), new File(storageDir, "shared").getAbsolutePath());

                    File documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
                    Os.symlink(documentsDir.getAbsolutePath(), new File(storageDir, "documents").getAbsolutePath());

                    File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    Os.symlink(downloadsDir.getAbsolutePath(), new File(storageDir, "downloads").getAbsolutePath());

                    File dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
                    Os.symlink(dcimDir.getAbsolutePath(), new File(storageDir, "dcim").getAbsolutePath());

                    File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
                    Os.symlink(picturesDir.getAbsolutePath(), new File(storageDir, "pictures").getAbsolutePath());

                    File musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
                    Os.symlink(musicDir.getAbsolutePath(), new File(storageDir, "music").getAbsolutePath());

                    File moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
                    Os.symlink(moviesDir.getAbsolutePath(), new File(storageDir, "movies").getAbsolutePath());

                    File podcastsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PODCASTS);
                    Os.symlink(podcastsDir.getAbsolutePath(), new File(storageDir, "podcasts").getAbsolutePath());

                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        File audiobooksDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_AUDIOBOOKS);
                        Os.symlink(audiobooksDir.getAbsolutePath(), new File(storageDir, "audiobooks").getAbsolutePath());
                    }

                    // Dir 0 should ideally be for primary storage
                    // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/app/ContextImpl.java;l=818
                    // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/os/Environment.java;l=219
                    // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/os/Environment.java;l=181
                    // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/services/core/java/com/android/server/StorageManagerService.java;l=3796
                    // https://cs.android.com/android/platform/superproject/+/android-7.0.0_r36:frameworks/base/services/core/java/com/android/server/MountService.java;l=3053

                    // Create "Android/data/com.termux" symlinks
                    File[] dirs = context.getExternalFilesDirs(null);
                    if (dirs != null && dirs.length > 0) {
                        for (int i = 0; i < dirs.length; i++) {
                            File dir = dirs[i];
                            if (dir == null) continue;
                            String symlinkName = "external-" + i;
                            Logger.logInfo(LOG_TAG, "Setting up storage symlinks at ~/storage/" + symlinkName + " for \"" + dir.getAbsolutePath() + "\".");
                            Os.symlink(dir.getAbsolutePath(), new File(storageDir, symlinkName).getAbsolutePath());
                        }
                    }

                    // Create "Android/media/com.termux" symlinks
                    @SuppressWarnings("deprecation")
                    File[] mediaDirs = context.getExternalMediaDirs();
                    dirs = mediaDirs;
                    if (dirs != null && dirs.length > 0) {
                        for (int i = 0; i < dirs.length; i++) {
                            File dir = dirs[i];
                            if (dir == null) continue;
                            String symlinkName = "media-" + i;
                            Logger.logInfo(LOG_TAG, "Setting up storage symlinks at ~/storage/" + symlinkName + " for \"" + dir.getAbsolutePath() + "\".");
                            Os.symlink(dir.getAbsolutePath(), new File(storageDir, symlinkName).getAbsolutePath());
                        }
                    }

                    Logger.logInfo(LOG_TAG, "Storage symlinks created successfully.");
                } catch (Exception e) {
                    Logger.logErrorAndShowToast(context, LOG_TAG, e.getMessage());
                    Logger.logStackTraceWithMessage(LOG_TAG, "Setup Storage Error: Error setting up link", e);
                    TermuxCrashUtils.sendCrashReportNotification(context, LOG_TAG, title, null,
                        "## " + title + "\n\n" + Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(e)),
                        true, false, TermuxUtils.AppInfoMode.TERMUX_PACKAGE, true);
                }
            }
        }.start();
    }

    private static void showProgressDialog(final Activity activity, final CharSequence message) {
        final ComposeView composeView = activity.findViewById(R.id.terminal_dialog_compose_view);
        if (composeView == null) return;
        try {
            TermuxTerminalDialogHost.showBootstrapProgress(composeView, message.toString());
        } catch (RuntimeException ignored) {
            // Activity already dismissed - ignore.
        }
    }

    private static void hideProgressDialog(final Activity activity) {
        final ComposeView composeView = activity.findViewById(R.id.terminal_dialog_compose_view);
        try {
            TermuxTerminalDialogHost.hide(composeView);
        } catch (RuntimeException ignored) {
            // Activity already dismissed - ignore.
        }
    }

    private static Error ensureDirectoryExists(File directory) {
        return FileUtils.createDirectoryFile(directory.getAbsolutePath());
    }

    public static byte[] loadZipBytes() {
        // Only load the shared library when necessary to save memory usage.
        System.loadLibrary("termux-bootstrap");
        return getZip();
    }

    public static native byte[] getZip();

}
