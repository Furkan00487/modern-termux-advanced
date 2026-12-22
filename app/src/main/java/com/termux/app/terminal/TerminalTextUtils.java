package com.termux.app.terminal;

/**
 * Utilities for normalizing wrapped terminal selections and detecting quote-splitting line breaks.
 */
public final class TerminalTextUtils {

    private TerminalTextUtils() {
    }

    /**
     * Join multi-line text into a single space-separated line, trimming horizontal padding
     * introduced by terminal wrapping or TUI margins.
     */
    public static String joinLinesAsSingleLine(String text) {
        if (text == null) return null;
        if (text.isEmpty()) return "";

        String[] lines = text.split("\r?\n");
        StringBuilder result = new StringBuilder(text.length());
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(trimmed);
        }
        return result.toString();
    }

    /**
     * Detect whether a line break occurs inside an unclosed single or double quote
     * (excluding triple-quoted multi-line strings, backslash-escaped line continuations,
     * word-internal apostrophes, and intentional multi-line inline script blocks).
     */
    public static boolean hasLineBreakInsideQuote(String text) {
        if (text == null || text.isEmpty()) return false;

        int end = text.length();
        while (end > 0 && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) {
            end--;
        }
        if (end == 0) return false;

        final int NONE = 0;
        final int SINGLE = 1;
        final int DOUBLE = 2;
        final int TRIPLE_SINGLE = 3;
        final int TRIPLE_DOUBLE = 4;
        final int INLINE_SINGLE = 5;
        final int INLINE_DOUBLE_IN_SINGLE = 6;
        final int INLINE_TRIPLE_DOUBLE_IN_SINGLE = 7;

        int state = NONE;
        for (int i = 0; i < end; i++) {
            char c = text.charAt(i);

            if (c == '\r' || c == '\n') {
                if (state == SINGLE || state == DOUBLE || state == INLINE_DOUBLE_IN_SINGLE) {
                    return true;
                }
                if (c == '\r' && i + 1 < end && text.charAt(i + 1) == '\n') {
                    i++;
                }
                continue;
            }

            if (state == NONE) {
                if (c == '\'' && i + 2 < end && text.charAt(i + 1) == '\'' && text.charAt(i + 2) == '\'') {
                    state = TRIPLE_SINGLE;
                    i += 2;
                } else if (c == '"' && i + 2 < end && text.charAt(i + 1) == '"' && text.charAt(i + 2) == '"') {
                    state = TRIPLE_DOUBLE;
                    i += 2;
                } else if (c == '\'') {
                    if (isApostrophe(text, i, end)) {
                        continue;
                    }
                    state = isInlineCodeSingleQuote(text, i) ? INLINE_SINGLE : SINGLE;
                } else if (c == '"') {
                    state = DOUBLE;
                }
            } else if (state == SINGLE) {
                if (c == '\'') {
                    state = NONE;
                }
            } else if (state == INLINE_SINGLE) {
                if (c == '\'') {
                    state = NONE;
                } else if (c == '"' && i + 2 < end && text.charAt(i + 1) == '"' && text.charAt(i + 2) == '"') {
                    state = INLINE_TRIPLE_DOUBLE_IN_SINGLE;
                    i += 2;
                } else if (c == '"') {
                    state = INLINE_DOUBLE_IN_SINGLE;
                }
            } else if (state == DOUBLE || state == INLINE_DOUBLE_IN_SINGLE) {
                if (c == '\\') {
                    if (i + 1 < end && text.charAt(i + 1) == '\r' && i + 2 < end && text.charAt(i + 2) == '\n') {
                        i += 2;
                    } else {
                        i++;
                    }
                } else if (c == '"') {
                    state = (state == DOUBLE) ? NONE : INLINE_SINGLE;
                }
            } else if (state == TRIPLE_SINGLE) {
                if (c == '\\') {
                    i++;
                } else if (c == '\'' && i + 2 < end && text.charAt(i + 1) == '\'' && text.charAt(i + 2) == '\'') {
                    state = NONE;
                    i += 2;
                }
            } else if (state == TRIPLE_DOUBLE || state == INLINE_TRIPLE_DOUBLE_IN_SINGLE) {
                if (c == '\\') {
                    i++;
                } else if (c == '"' && i + 2 < end && text.charAt(i + 1) == '"' && text.charAt(i + 2) == '"') {
                    state = (state == TRIPLE_DOUBLE) ? NONE : INLINE_SINGLE;
                    i += 2;
                }
            }
        }
        return false;
    }

    private static boolean isApostrophe(String text, int index, int end) {
        return index > 0
            && index + 1 < end
            && Character.isLetterOrDigit(text.charAt(index - 1))
            && Character.isLetterOrDigit(text.charAt(index + 1));
    }

    private static boolean isInlineCodeSingleQuote(String text, int quoteIndex) {
        int segStart = quoteIndex;
        while (segStart > 0) {
            char ch = text.charAt(segStart - 1);
            if (ch == '\n' || ch == '\r' || ch == ';' || ch == '|' || ch == '&') {
                break;
            }
            segStart--;
        }

        String prefix = text.substring(segStart, quoteIndex).trim();
        if (prefix.isEmpty()) return false;

        String[] tokens = prefix.split("\\s+");
        String cmd = baseName(tokens[0]);
        if ("awk".equals(cmd) || "gawk".equals(cmd) || "mawk".equals(cmd)
            || "sed".equals(cmd) || "jq".equals(cmd)) {
            return true;
        }

        if (tokens.length < 2) return false;
        String lastToken = tokens[tokens.length - 1];
        boolean isInlineFlag = "-c".equals(lastToken) || "-e".equals(lastToken)
            || "-r".equals(lastToken) || "--eval".equals(lastToken);
        if (!isInlineFlag) return false;

        return cmd.startsWith("python") || "sh".equals(cmd) || "bash".equals(cmd)
            || "zsh".equals(cmd) || "dash".equals(cmd) || "ash".equals(cmd)
            || "ksh".equals(cmd) || "node".equals(cmd) || "nodejs".equals(cmd)
            || "perl".equals(cmd) || "ruby".equals(cmd) || "php".equals(cmd)
            || "lua".equals(cmd);
    }

    private static String baseName(String token) {
        int slash = token.lastIndexOf('/');
        return slash >= 0 ? token.substring(slash + 1) : token;
    }
}
