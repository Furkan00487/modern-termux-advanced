package com.termux.terminal;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import junit.framework.TestCase;

public class LoggerTest extends TestCase {

    private static TerminalSessionClient createClient(final boolean debug, final boolean verbose) {
        return new TerminalSessionClient() {
            @Override public void onTextChanged(@NonNull TerminalSession changedSession) {}
            @Override public void onTitleChanged(@NonNull TerminalSession changedSession) {}
            @Override public void onSessionFinished(@NonNull TerminalSession finishedSession) {}
            @Override public void onCopyTextToClipboard(@NonNull TerminalSession session, String text) {}
            @Override public void onPasteTextFromClipboard(@Nullable TerminalSession session) {}
            @Override public void onBell(@NonNull TerminalSession session) {}
            @Override public void onColorsChanged(@NonNull TerminalSession session) {}
            @Override public void onTerminalCursorStateChange(boolean state) {}
            @Override public void setTerminalShellPid(@NonNull TerminalSession session, int pid) {}
            @Override public Integer getTerminalCursorStyle() { return null; }
            @Override public void logError(String tag, String message) {}
            @Override public void logWarn(String tag, String message) {}
            @Override public void logInfo(String tag, String message) {}
            @Override public void logDebug(String tag, String message) {}
            @Override public void logVerbose(String tag, String message) {}
            @Override public void logStackTraceWithMessage(String tag, String message, Exception e) {}
            @Override public void logStackTrace(String tag, Exception e) {}
            @Override public boolean hasLogLevelDebug() { return debug; }
            @Override public boolean hasLogLevelVerbose() { return verbose; }
        };
    }

    public void testGetThrowableStringForLogLevels() {
        IllegalStateException error = new IllegalStateException("boom");

        assertNull(Logger.getThrowableStringForLogLevelDebug(createClient(true, true), null));
        assertNull(Logger.getThrowableStringForLogLevelVerbose(createClient(true, true), null));

        assertEquals("boom", Logger.getThrowableStringForLogLevelDebug(null, error));
        assertEquals("boom", Logger.getThrowableStringForLogLevelVerbose(null, error));

        assertEquals("boom", Logger.getThrowableStringForLogLevelDebug(createClient(false, false), error));
        assertEquals("boom", Logger.getThrowableStringForLogLevelVerbose(createClient(true, false), error));

        String debugTrace = Logger.getThrowableStringForLogLevelDebug(createClient(true, false), error);
        assertNotNull(debugTrace);
        assertTrue(debugTrace.contains("IllegalStateException: boom"));
        assertTrue(debugTrace.contains("testGetThrowableStringForLogLevels"));

        String verboseTrace = Logger.getThrowableStringForLogLevelVerbose(createClient(true, true), error);
        assertNotNull(verboseTrace);
        assertTrue(verboseTrace.contains("IllegalStateException: boom"));
        assertTrue(verboseTrace.contains("testGetThrowableStringForLogLevels"));
    }
}
