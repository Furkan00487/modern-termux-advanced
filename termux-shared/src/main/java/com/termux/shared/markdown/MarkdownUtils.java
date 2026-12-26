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


    private static final Pattern markdownTokenPattern = Pattern.compile(
        "```(?:[A-Za-z0-9_+-]+\\r?\\n|\\r?\\n)?([\\s\\S]*?)```"
            + "|`([^`\\n]+)`"
            + "|(?<![\\w*])\\*\\*(?!\\s)((?:`[^`\\n]+`|[^*\\n])+?)(?<!\\s)\\*\\*(?![\\w*])"
            + "|(?<!~)~~(?!\\s)((?:`[^`\\n]+`|[^~\\n])+?)(?<!\\s)~~(?!~)"
            + "|(?<![\\w*])\\*(?!\\s)((?:`[^`\\n]+`|[^*\\n])+?)(?<!\\s)\\*(?![\\w*])"
    );
    private static final Pattern inlineCodePattern = Pattern.compile("`([^`\\n]+)`");

    /**
     * Converts basic markdown (fenced code blocks, {@code `code`}, {@code **bold**},
     * {@code ~~strike~~}, {@code *italic*}) into a {@link Spanned} suitable for Android
     * notifications without pulling in a full markdown engine dependency.
     * Matches code spans before emphasis so markup inside code stays literal, supports inline
     * code nested inside emphasis spans, and avoids eating glob/math {@code *}.
     */
    public static Spanned getSpannedMarkdownText(Context context, String string) {
        if (context == null || string == null) return null;

        int codeBgColor = ContextCompat.getColor(context, R.color.background_markdown_code_inline);
        SpannableStringBuilder out = new SpannableStringBuilder();
        Matcher matcher = markdownTokenPattern.matcher(string);
        int cursor = 0;

        while (matcher.find()) {
            out.append(string, cursor, matcher.start());
            int spanStart = out.length();

            String fenced = matcher.group(1);
            String inline = matcher.group(2);
            String bold = matcher.group(3);
            String strike = matcher.group(4);
            String italic = matcher.group(5);

            if (fenced != null || inline != null) {
                out.append(fenced != null ? fenced : inline);
                applyCodeSpans(out, spanStart, out.length(), codeBgColor);
            } else if (bold != null) {
                appendWithInlineCode(out, bold, codeBgColor);
                out.setSpan(new StyleSpan(Typeface.BOLD), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (strike != null) {
                appendWithInlineCode(out, strike, codeBgColor);
                out.setSpan(new StrikethroughSpan(), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (italic != null) {
                appendWithInlineCode(out, italic, codeBgColor);
                out.setSpan(new StyleSpan(Typeface.ITALIC), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }

            cursor = matcher.end();
        }

        out.append(string, cursor, string.length());
        return out;
    }

    private static void appendWithInlineCode(SpannableStringBuilder out, String text, int codeBgColor) {
        Matcher matcher = inlineCodePattern.matcher(text);
        int cursor = 0;
        while (matcher.find()) {
            out.append(text, cursor, matcher.start());
            int spanStart = out.length();
            out.append(matcher.group(1));
            applyCodeSpans(out, spanStart, out.length(), codeBgColor);
            cursor = matcher.end();
        }
        out.append(text, cursor, text.length());
    }

    private static void applyCodeSpans(SpannableStringBuilder out, int start, int end, int codeBgColor) {
        out.setSpan(new BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

}
