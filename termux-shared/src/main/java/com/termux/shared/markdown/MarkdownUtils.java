package com.termux.shared.markdown;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import androidx.core.content.ContextCompat;

import com.google.common.base.Strings;
import com.termux.shared.R;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MarkdownUtils {

    public static final String backtick = "`";
    public static final Pattern backticksPattern = Pattern.compile("(" + backtick + "+)");

    /**
     * Get the markdown code {@link String} for a {@link String}. This ensures all backticks "`" are
     * properly escaped so that markdown does not break.
     *
     * @param string The {@link String} to convert.
     * @param codeBlock If the {@link String} is to be converted to a code block or inline code.
     * @return Returns the markdown code {@link String}.
     */
    public static String getMarkdownCodeForString(String string, boolean codeBlock) {
        if (string == null) return null;
        if (string.isEmpty()) return "";

        int maxConsecutiveBackTicksCount = getMaxConsecutiveBackTicksCount(string);

        // markdown requires surrounding backticks count to be at least one more than the count
        // of consecutive ticks in the string itself
        int backticksCountToUse;
        if (codeBlock)
            backticksCountToUse = maxConsecutiveBackTicksCount + 3;
        else
            backticksCountToUse = maxConsecutiveBackTicksCount + 1;

        // create a string with n backticks where n==backticksCountToUse
        String backticksToUse = Strings.repeat(backtick, backticksCountToUse);

        if (codeBlock)
            return backticksToUse + "\n" + string + "\n" + backticksToUse;
        else {
            // add a space to any prefixed or suffixed backtick characters
            if (string.startsWith(backtick))
                string = " " + string;
            if (string.endsWith(backtick))
                string = string + " ";

            return backticksToUse + string + backticksToUse;
        }
    }

    /**
     * Get the max consecutive backticks "`" in a {@link String}.
     *
     * @param string The {@link String} to check.
     * @return Returns the max consecutive backticks count.
     */
    public static int getMaxConsecutiveBackTicksCount(String string) {
        if (string == null || string.isEmpty()) return 0;

        int maxCount = 0;
        int matchCount;
        String match;

        Matcher matcher = backticksPattern.matcher(string);
        while(matcher.find()) {
            match = matcher.group(1);
            matchCount = match != null ? match.length() : 0;
            if (matchCount > maxCount)
                maxCount = matchCount;
        }

        return maxCount;
    }



    public static String getLiteralSingleLineMarkdownStringEntry(String label, Object object, String def) {
        return "**" + label + "**: " + (object != null ? object.toString() : def) +  "  ";
    }

    public static String getSingleLineMarkdownStringEntry(String label, Object object, String def) {
        if (object != null)
            return "**" + label + "**: " + getMarkdownCodeForString(object.toString(), false) +  "  ";
        else
            return "**" + label + "**: " + def +  "  ";
    }

    public static String getMultiLineMarkdownStringEntry(String label, Object object, String def) {
        if (object != null)
            return "**" + label + "**:\n" + getMarkdownCodeForString(object.toString(), true) + "\n";
        else
            return "**" + label + "**: " + def + "\n";
    }

    public static String getLinkMarkdownString(String label, String url) {
        if (url != null)
            return "[" + label.replaceAll("]", "\\\\]") + "](" + url.replaceAll("\\)", "\\\\)") +  ")";
        else
            return label;
    }


    /**
     * Converts basic markdown (fenced code blocks, {@code `code`}, {@code **bold**},
     * {@code ~~strike~~}, {@code *italic*}) into a {@link Spanned} suitable for Android
     * notifications without pulling in a full markdown engine dependency.
     * Uses a single-pass character scanner (no regex backtracking) that keeps code contents
     * literal, supports inline code nested inside emphasis spans, keeps single-line
     * triple-backtick commands intact, and avoids eating glob/math {@code *}.
     */
    public static Spanned getSpannedMarkdownText(Context context, String string) {
        if (context == null || string == null) return null;

        int codeBgColor = ContextCompat.getColor(context, R.color.background_markdown_code_inline);
        SpannableStringBuilder out = new SpannableStringBuilder();
        int len = string.length();
        int i = 0;

        while (i < len) {
            if (string.startsWith("```", i)) {
                int close = string.indexOf("```", i + 3);
                if (close != -1) {
                    int contentStart = stripOptionalFenceLanguage(string, i + 3, close);
                    int spanStart = out.length();
                    out.append(string, contentStart, close);
                    applyCodeSpans(out, spanStart, out.length(), codeBgColor);
                    i = close + 3;
                    continue;
                }
            }

            if (string.charAt(i) == '`') {
                int close = findClosingInlineCode(string, i + 1, len);
                if (close != -1) {
                    int spanStart = out.length();
                    out.append(string, i + 1, close);
                    applyCodeSpans(out, spanStart, out.length(), codeBgColor);
                    i = close + 1;
                    continue;
                }
            }

            int delimLen = matchEmphasisOpen(string, i, len);
            if (delimLen > 0) {
                String delim = string.substring(i, i + delimLen);
                int close = findClosingEmphasis(string, i + delimLen, len, delim);
                if (close != -1) {
                    int spanStart = out.length();
                    appendWithInlineCode(out, string.substring(i + delimLen, close), codeBgColor);
                    if ("**".equals(delim)) {
                        out.setSpan(new StyleSpan(Typeface.BOLD), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if ("~~".equals(delim)) {
                        out.setSpan(new StrikethroughSpan(), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else {
                        out.setSpan(new StyleSpan(Typeface.ITALIC), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = close + delimLen;
                    continue;
                }
            }

            out.append(string.charAt(i));
            i++;
        }

        return out;
    }

    private static int stripOptionalFenceLanguage(String s, int start, int close) {
        if (start >= close) return start;
        char first = s.charAt(start);
        if (first == '\n') return start + 1;
        if (first == '\r' && start + 1 < close && s.charAt(start + 1) == '\n') return start + 2;

        int j = start;
        while (j < close && isFenceLangChar(s.charAt(j))) {
            j++;
        }
        if (j > start && j < close) {
            if (s.charAt(j) == '\n') return j + 1;
            if (s.charAt(j) == '\r' && j + 1 < close && s.charAt(j + 1) == '\n') return j + 2;
        }
        return start;
    }

    private static boolean isFenceLangChar(char c) {
        return (c >= 'a' && c <= 'z')
            || (c >= 'A' && c <= 'Z')
            || (c >= '0' && c <= '9')
            || c == '_' || c == '+' || c == '-';
    }

    private static int findClosingInlineCode(String s, int start, int len) {
        for (int j = start; j < len; j++) {
            char c = s.charAt(j);
            if (c == '\n') return -1;
            if (c == '`') return j > start ? j : -1;
        }
        return -1;
    }

    private static int matchEmphasisOpen(String s, int i, int len) {
        char prev = i > 0 ? s.charAt(i - 1) : 0;
        if (s.startsWith("**", i)) {
            if (i + 2 < len && !isWordOrChar(prev, '*') && !Character.isWhitespace(s.charAt(i + 2)) && s.charAt(i + 2) != '*') {
                return 2;
            }
            return 0;
        }
        if (s.startsWith("~~", i)) {
            if (i + 2 < len && prev != '~' && !Character.isWhitespace(s.charAt(i + 2)) && s.charAt(i + 2) != '~') {
                return 2;
            }
            return 0;
        }
        if (s.charAt(i) == '*') {
            if (i + 1 < len && !isWordOrChar(prev, '*') && !Character.isWhitespace(s.charAt(i + 1)) && s.charAt(i + 1) != '*') {
                return 1;
            }
        }
        return 0;
    }

    private static int findClosingEmphasis(String s, int start, int len, String delim) {
        int delimLen = delim.length();
        char marker = delim.charAt(0);
        int j = start;
        while (j < len) {
            char c = s.charAt(j);
            if (c == '\n') return -1;
            if (c == '`') {
                int codeClose = findClosingInlineCode(s, j + 1, len);
                if (codeClose != -1) {
                    j = codeClose + 1;
                    continue;
                }
            }
            if (j > start && s.startsWith(delim, j)) {
                char before = s.charAt(j - 1);
                char after = j + delimLen < len ? s.charAt(j + delimLen) : 0;
                boolean validAfter = marker == '~' ? after != '~' : !isWordOrChar(after, '*');
                if (!Character.isWhitespace(before) && before != marker && validAfter) {
                    return j;
                }
            }
            j++;
        }
        return -1;
    }

    private static boolean isWordOrChar(char c, char extra) {
        return c == extra
            || (c >= 'a' && c <= 'z')
            || (c >= 'A' && c <= 'Z')
            || (c >= '0' && c <= '9')
            || c == '_';
    }

    private static void appendWithInlineCode(SpannableStringBuilder out, String text, int codeBgColor) {
        int len = text.length();
        int i = 0;
        while (i < len) {
            if (text.charAt(i) == '`') {
                int close = findClosingInlineCode(text, i + 1, len);
                if (close != -1) {
                    int spanStart = out.length();
                    out.append(text, i + 1, close);
                    applyCodeSpans(out, spanStart, out.length(), codeBgColor);
                    i = close + 1;
                    continue;
                }
            }
            out.append(text.charAt(i));
            i++;
        }
    }

    private static void applyCodeSpans(SpannableStringBuilder out, int start, int end, int codeBgColor) {
        out.setSpan(new BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

}
