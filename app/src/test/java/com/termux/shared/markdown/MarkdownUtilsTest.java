package com.termux.shared.markdown;

import android.app.Application;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.P, application = Application.class)
public class MarkdownUtilsTest {

    @Test
    public void getSpannedMarkdownText_handlesNullInputs() {
        Context context = RuntimeEnvironment.getApplication();
        assertNull(MarkdownUtils.getSpannedMarkdownText(null, "text"));
        assertNull(MarkdownUtils.getSpannedMarkdownText(context, null));
    }

    @Test
    public void getSpannedMarkdownText_appliesInlineSpansAndStripsMarkers() {
        Context context = RuntimeEnvironment.getApplication();
        Spanned result = MarkdownUtils.getSpannedMarkdownText(
            context,
            "Run `ls` with **bold**, *italic*, and ~~old~~ text."
        );

        assertEquals("Run ls with bold, italic, and old text.", result.toString());

        TypefaceSpan[] codeSpans = result.getSpans(4, 6, TypefaceSpan.class);
        assertEquals(1, codeSpans.length);
        assertEquals("monospace", codeSpans[0].getFamily());
        assertEquals(1, result.getSpans(4, 6, BackgroundColorSpan.class).length);

        StyleSpan[] boldSpans = result.getSpans(12, 16, StyleSpan.class);
        assertEquals(1, boldSpans.length);
        assertEquals(Typeface.BOLD, boldSpans[0].getStyle());

        StyleSpan[] italicSpans = result.getSpans(18, 24, StyleSpan.class);
        assertEquals(1, italicSpans.length);
        assertEquals(Typeface.ITALIC, italicSpans[0].getStyle());

        assertEquals(1, result.getSpans(30, 33, StrikethroughSpan.class).length);
    }

    @Test
    public void getSpannedMarkdownText_preservesGlobsMathAndUnmatchedDelimiters() {
        Context context = RuntimeEnvironment.getApplication();

        Spanned glob = MarkdownUtils.getSpannedMarkdownText(context, "ls *.txt and *.sh");
        assertEquals("ls *.txt and *.sh", glob.toString());
        assertEquals(0, glob.getSpans(0, glob.length(), Object.class).length);

        Spanned math = MarkdownUtils.getSpannedMarkdownText(context, "5 * 3 * 2");
        assertEquals("5 * 3 * 2", math.toString());
        assertEquals(0, math.getSpans(0, math.length(), Object.class).length);

        Spanned unmatched = MarkdownUtils.getSpannedMarkdownText(context, "a * b ` c ~~ d");
        assertEquals("a * b ` c ~~ d", unmatched.toString());
        assertEquals(0, unmatched.getSpans(0, unmatched.length(), Object.class).length);

        Spanned tripleStars = MarkdownUtils.getSpannedMarkdownText(context, "***bold***");
        assertEquals("***bold***", tripleStars.toString());
        assertEquals(0, tripleStars.getSpans(0, tripleStars.length(), Object.class).length);

        Spanned asymmetricStars = MarkdownUtils.getSpannedMarkdownText(context, "*a**");
        assertEquals("*a**", asymmetricStars.toString());
        assertEquals(0, asymmetricStars.getSpans(0, asymmetricStars.length(), Object.class).length);
    }

    @Test
    public void getSpannedMarkdownText_handlesNestedCodeInBoldAndFencedCodeBlock() {
        Context context = RuntimeEnvironment.getApplication();

        Spanned nested = MarkdownUtils.getSpannedMarkdownText(context, "**run `ls`**");
        assertEquals("run ls", nested.toString());
        assertEquals(1, nested.getSpans(0, 6, StyleSpan.class).length);
        assertEquals(Typeface.BOLD, nested.getSpans(0, 6, StyleSpan.class)[0].getStyle());
        assertEquals(1, nested.getSpans(4, 6, TypefaceSpan.class).length);

        Spanned fenced = MarkdownUtils.getSpannedMarkdownText(context, "```sh\necho **hi**\n```");
        assertEquals("echo **hi**\n", fenced.toString());
        assertEquals(1, fenced.getSpans(0, fenced.length(), TypefaceSpan.class).length);
        assertEquals(0, fenced.getSpans(0, fenced.length(), StyleSpan.class).length);

        Spanned singleLineCmd = MarkdownUtils.getSpannedMarkdownText(context, "```ls```");
        assertEquals("ls", singleLineCmd.toString());
        assertEquals(1, singleLineCmd.getSpans(0, singleLineCmd.length(), TypefaceSpan.class).length);

        Spanned singleLineMultiWord = MarkdownUtils.getSpannedMarkdownText(context, "```pkg install x```");
        assertEquals("pkg install x", singleLineMultiWord.toString());
        assertEquals(1, singleLineMultiWord.getSpans(0, singleLineMultiWord.length(), TypefaceSpan.class).length);

        Spanned fencedNoLang = MarkdownUtils.getSpannedMarkdownText(context, "```\necho hi\n```");
        assertEquals("echo hi\n", fencedNoLang.toString());
        assertEquals(1, fencedNoLang.getSpans(0, fencedNoLang.length(), TypefaceSpan.class).length);

        Spanned inlineLiteral = MarkdownUtils.getSpannedMarkdownText(context, "`ls **foo**`");
        assertEquals("ls **foo**", inlineLiteral.toString());
        assertEquals(1, inlineLiteral.getSpans(0, inlineLiteral.length(), TypefaceSpan.class).length);
        assertEquals(0, inlineLiteral.getSpans(0, inlineLiteral.length(), StyleSpan.class).length);
    }
}
