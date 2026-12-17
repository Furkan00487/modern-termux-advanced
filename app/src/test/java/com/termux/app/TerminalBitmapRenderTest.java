package com.termux.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import com.termux.terminal.TerminalBitmap;
import com.termux.terminal.TerminalBuffer;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalRenderer;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class TerminalBitmapRenderTest {

    private static final int CELL_W = 10;
    private static final int CELL_H = 20;

    private static class NoOpTerminalOutput extends TerminalOutput {
        final List<String> clipboardPuts = new ArrayList<>();
        @Override public void write(byte[] data, int offset, int count) {}
        @Override public void titleChanged(String oldTitle, String newTitle) {}
        @Override public void onCopyTextToClipboard(String text) { clipboardPuts.add(text); }
        @Override public void onPasteTextFromClipboard() {}
        @Override public void onBell() {}
        @Override public void onColorsChanged() {}
    }

    private static class RecordingCanvas extends Canvas {
        final List<String> drawnTexts = new ArrayList<>();
        final List<Rect> drawnBitmapSrcs = new ArrayList<>();
        final List<RectF> drawnBitmapDsts = new ArrayList<>();
        final List<RectF> drawnRects = new ArrayList<>();
        final List<Integer> drawnRectColors = new ArrayList<>();
        int drawnBitmaps = 0;

        @Override
        public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
                                float x, float y, boolean isRtl, Paint paint) {
            assertTrue("run count must be positive", count > 0);
            drawnTexts.add(new String(text, index, count));
        }

        @Override
        public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
            assertTrue("drawText count must be positive", count > 0);
            drawnTexts.add(new String(text, index, count));
        }

        @Override
        public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
            if (bitmap != null) {
                drawnBitmaps++;
                drawnBitmapSrcs.add(src != null ? new Rect(src) : null);
                drawnBitmapDsts.add(dst != null ? new RectF(dst) : null);
            }
        }

        @Override
        public void drawRect(float left, float top, float right, float bottom, Paint paint) {
            drawnRects.add(new RectF(left, top, right, bottom));
            drawnRectColors.add(paint != null ? paint.getColor() : 0);
        }
    }

    private static byte[] createSamplePng(int width, int height) {
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, out));
        return out.toByteArray();
    }

    @Test
    public void sixelDcsCreatesTerminalBitmapInBuffer() {
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 20, 10, CELL_W, CELL_H, 50, null);
        byte[] sixel = "\033Pq#0;2;100;0;0#0!10~-\033\\".getBytes(StandardCharsets.US_ASCII);
        emulator.append(sixel, sixel.length);

        long style = emulator.getScreen().getStyleAt(0, 0);
        assertTrue(TextStyle.isTerminalBitmap(style));
        assertNotNull(emulator.getScreen().getSixelBitmap(style));
        assertNotNull(emulator.getScreen().getSixelRect(style));
    }

    @Test
    public void osc1337SingleAndMultipartCreateTerminalBitmaps() {
        String b64 = Base64.getEncoder().encodeToString(createSamplePng(CELL_W, CELL_H));
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 20, 10, CELL_W, CELL_H, 50, null);

        byte[] single = ("\033]1337;File=inline=1;width=" + CELL_W + "px;height=" + CELL_H + "px:" + b64 + "\007")
            .getBytes(StandardCharsets.US_ASCII);
        emulator.append(single, single.length);
        long singleStyle = emulator.getScreen().getStyleAt(0, 0);
        assertTrue(TextStyle.isTerminalBitmap(singleStyle));
        assertNotNull(emulator.getScreen().getSixelBitmap(singleStyle));

        String part1 = b64.substring(0, b64.length() / 2);
        String part2 = b64.substring(b64.length() / 2);
        byte[] multi = ("\r\n" +
            "\033]1337;MultipartFile=inline=1;width=" + CELL_W + "px;height=" + CELL_H + "px\007" +
            "\033]1337;FilePart=" + part1 + "\007" +
            "\033]1337;FilePart=" + part2 + "\007" +
            "\033]1337;FileEnd\007").getBytes(StandardCharsets.US_ASCII);
        emulator.append(multi, multi.length);
        long multiStyle = emulator.getScreen().getStyleAt(1, 0);
        assertTrue(TextStyle.isTerminalBitmap(multiStyle));
        assertNotNull(emulator.getScreen().getSixelBitmap(multiStyle));
    }

    @Test
    public void rendererFlushesTextBeforeBitmapPreservesFlagClusterAndHandlesRowEndingWithBitmap() {
        byte[] png = createSamplePng(CELL_W, CELL_H);
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 12, 4, CELL_W, CELL_H, 20, null);
        TerminalBuffer screen = emulator.getScreen();

        // Row 0: "Hi " (cols 0..2), bitmap (col 3), " " (col 4), flag emoji "🇹🇷" (cols 5..6), "!" (col 7)
        byte[] line0 = "Hi ".getBytes(StandardCharsets.UTF_8);
        emulator.append(line0, line0.length);
        screen.addTerminalBitmapForImage(png, 3, 0, CELL_W, CELL_H, CELL_W, CELL_H, false);
        byte[] rest0 = "\033[1;5H \uD83C\uDDF9\uD83C\uDDF7!".getBytes(StandardCharsets.UTF_8);
        emulator.append(rest0, rest0.length);

        // Row 1: "End" (cols 0..2) and bitmap in the very last column (col 11)
        byte[] line1 = "\033[2;1HEnd".getBytes(StandardCharsets.UTF_8);
        emulator.append(line1, line1.length);
        screen.addTerminalBitmapForImage(png, 11, 1, CELL_W, CELL_H, CELL_W, CELL_H, false);

        TerminalRenderer renderer = new TerminalRenderer(20, Typeface.MONOSPACE);
        RecordingCanvas canvas = new RecordingCanvas();
        renderer.render(emulator, canvas, 0, -1, -1, -1, -1);

        assertEquals(2, canvas.drawnBitmaps);
        String allDrawn = String.join("|", canvas.drawnTexts);
        assertTrue("Pending text before bitmap must be drawn: " + allDrawn, allDrawn.contains("Hi "));
        assertTrue("Flag emoji cluster must stay intact: " + allDrawn, allDrawn.contains("\uD83C\uDDF9\uD83C\uDDF7"));
        assertTrue("Text on row ending with bitmap must be drawn: " + allDrawn, allDrawn.contains("End"));
    }

    @Test
    public void bufferSetSixelRectReusesRectAcrossCells() {
        byte[] png = createSamplePng(4 * CELL_W, CELL_H);
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 10, 4, CELL_W, CELL_H, 20, null);
        TerminalBuffer screen = emulator.getScreen();
        screen.addTerminalBitmapForImage(png, 0, 0, CELL_W, CELL_H, 4 * CELL_W, CELL_H, false);

        long col2Style = screen.getStyleAt(0, 2);
        TerminalBitmap terminalBitmap = screen.getTerminalBitmap(col2Style);
        assertNotNull(terminalBitmap);

        Rect direct = screen.getSixelRect(col2Style, terminalBitmap);
        Rect reused = new Rect();
        screen.setSixelRect(col2Style, terminalBitmap, reused);

        assertEquals(new Rect(2 * CELL_W, 0, 3 * CELL_W, CELL_H), direct);
        assertEquals(direct, reused);
    }

    @Test
    public void rendererBatchesContiguousBitmapRowCellsAndSplitsGaps() {
        byte[] pngWide = createSamplePng(4 * CELL_W, CELL_H);
        byte[] pngSingle = createSamplePng(CELL_W, CELL_H);
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 12, 4, CELL_W, CELL_H, 20, null);
        TerminalBuffer screen = emulator.getScreen();

        // Row 0: 4 contiguous cells (cols 0..3) then gap 'X' (col 4) then 1 cell bitmap (col 5)
        screen.addTerminalBitmapForImage(pngWide, 0, 0, CELL_W, CELL_H, 4 * CELL_W, CELL_H, false);
        byte[] gapChar = "\033[1;5HX".getBytes(StandardCharsets.US_ASCII);
        emulator.append(gapChar, gapChar.length);
        screen.addTerminalBitmapForImage(pngSingle, 5, 0, CELL_W, CELL_H, CELL_W, CELL_H, false);

        TerminalRenderer renderer = new TerminalRenderer(20, Typeface.MONOSPACE);
        RecordingCanvas canvas = new RecordingCanvas();
        renderer.render(emulator, canvas, 0, -1, -1, -1, -1);

        assertEquals(2, canvas.drawnBitmaps);
        assertEquals(new Rect(0, 0, 4 * CELL_W, CELL_H), canvas.drawnBitmapSrcs.get(0));
        assertEquals(4 * renderer.getFontWidth(), canvas.drawnBitmapDsts.get(0).width(), 0.01f);
        assertEquals(new Rect(0, 0, CELL_W, CELL_H), canvas.drawnBitmapSrcs.get(1));
        assertEquals(renderer.getFontWidth(), canvas.drawnBitmapDsts.get(1).width(), 0.01f);
    }

    @Test
    public void rendererDrawsSelectionAndCursorOverlaysOverBitmapCells() {
        byte[] pngWide = createSamplePng(4 * CELL_W, CELL_H);
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 10, 4, CELL_W, CELL_H, 20, null);
        TerminalBuffer screen = emulator.getScreen();
        screen.addTerminalBitmapForImage(pngWide, 0, 0, CELL_W, CELL_H, 4 * CELL_W, CELL_H, false);

        // Move cursor to col 1, row 0 and switch cursor to underline (\033[4 q)
        byte[] underlineSeq = "\033[1;2H\033[4 q".getBytes(StandardCharsets.US_ASCII);
        emulator.append(underlineSeq, underlineSeq.length);

        TerminalRenderer renderer = new TerminalRenderer(20, Typeface.MONOSPACE);
        float fontWidth = renderer.getFontWidth();
        float lineSpacing = renderer.getFontLineSpacing();
        int expectedSelColor = (emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND] & 0x00FFFFFF) | 0x60000000;
        int expectedCursorColor = (emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] & 0x00FFFFFF) | 0x60000000;

        // 1) Underline cursor only (no selection)
        RecordingCanvas underlineCanvas = new RecordingCanvas();
        renderer.render(emulator, underlineCanvas, 0, -1, -1, -1, -1);
        int underlineIdx = underlineCanvas.drawnRectColors.indexOf(expectedCursorColor);
        assertTrue("Underline cursor overlay expected", underlineIdx >= 0);
        RectF underlineRect = underlineCanvas.drawnRects.get(underlineIdx);
        assertEquals(fontWidth, underlineRect.left, 0.01f);
        assertEquals(Math.max(2.f, lineSpacing / 12.f), underlineRect.height(), 0.01f);

        // 2) Bar cursor (\033[6 q) only
        byte[] barSeq = "\033[6 q".getBytes(StandardCharsets.US_ASCII);
        emulator.append(barSeq, barSeq.length);
        RecordingCanvas barCanvas = new RecordingCanvas();
        renderer.render(emulator, barCanvas, 0, -1, -1, -1, -1);
        int barIdx = barCanvas.drawnRectColors.indexOf(expectedCursorColor);
        assertTrue("Bar cursor overlay expected", barIdx >= 0);
        RectF barRect = barCanvas.drawnRects.get(barIdx);
        assertEquals(fontWidth, barRect.left, 0.01f);
        assertEquals(Math.max(2.f, fontWidth / 12.f), barRect.width(), 0.01f);

        // 3) Selection across cols 1..2 while cursor at col 1 -> batched selection + full-cell cursor overlay
        RecordingCanvas selCanvas = new RecordingCanvas();
        renderer.render(emulator, selCanvas, 0, 0, 0, 1, 2);
        int selIdx = selCanvas.drawnRectColors.indexOf(expectedSelColor);
        assertTrue("Selection overlay expected", selIdx >= 0);
        RectF selRect = selCanvas.drawnRects.get(selIdx);
        assertEquals(fontWidth, selRect.left, 0.01f);
        assertEquals(3 * fontWidth, selRect.right, 0.01f);

        int overlapCursorIdx = selCanvas.drawnRectColors.indexOf(expectedCursorColor);
        assertTrue("Overlapping cursor overlay expected", overlapCursorIdx >= 0);
        RectF overlapRect = selCanvas.drawnRects.get(overlapCursorIdx);
        assertEquals(fontWidth, overlapRect.width(), 0.01f);
        assertEquals(lineSpacing, overlapRect.height(), 0.01f);
    }

    @Test
    public void rendererHandlesCombiningCharsBeforeBitmapWithoutColumnShift() {
        byte[] png = createSamplePng(CELL_W, CELL_H);
        TerminalEmulator emulator = new TerminalEmulator(new NoOpTerminalOutput(), 10, 4, CELL_W, CELL_H, 20, null);
        TerminalBuffer screen = emulator.getScreen();

        byte[] left = "e\u0301".getBytes(StandardCharsets.UTF_8);
        emulator.append(left, left.length);
        screen.addTerminalBitmapForImage(png, 1, 0, CELL_W, CELL_H, CELL_W, CELL_H, false);
        byte[] right = "\033[1;3HZ".getBytes(StandardCharsets.UTF_8);
        emulator.append(right, right.length);

        TerminalRenderer renderer = new TerminalRenderer(20, Typeface.MONOSPACE);
        RecordingCanvas canvas = new RecordingCanvas();
        renderer.render(emulator, canvas, 0, -1, -1, -1, -1);

        assertEquals(1, canvas.drawnBitmaps);
        String allDrawn = String.join("|", canvas.drawnTexts);
        assertTrue("Combining text before bitmap must be drawn: " + allDrawn, allDrawn.contains("e\u0301"));
        assertTrue("Text right after bitmap must be drawn: " + allDrawn, allDrawn.contains("Z"));
    }

    @Test
    public void osc52SupportsPayloadsUpTo100Kb() {
        NoOpTerminalOutput output = new NoOpTerminalOutput();
        TerminalEmulator emulator = new TerminalEmulator(output, 80, 24, CELL_W, CELL_H, 100, null);
        byte[] raw = new byte[16 * 1024];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) ('A' + (i % 26));
        }
        String expected = new String(raw, StandardCharsets.US_ASCII);
        String b64 = Base64.getEncoder().encodeToString(raw);
        byte[] seq = ("\033]52;c;" + b64 + "\007").getBytes(StandardCharsets.US_ASCII);
        emulator.append(seq, seq.length);
        assertEquals(1, output.clipboardPuts.size());
        assertEquals(expected, output.clipboardPuts.get(0));
    }
}
