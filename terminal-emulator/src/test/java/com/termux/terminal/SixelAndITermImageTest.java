package com.termux.terminal;

public class SixelAndITermImageTest extends TerminalTestCase {

    public void testPrimaryDeviceAttributesAdvertisesSixel() {
        withTerminalSized(10, 5);
        assertEnteringStringGivesResponse("\033[c", "\033[?64;1;2;4;6;9;15;18;21;22c");
    }

    public void testTextStyleEncodesAndDecodesTerminalBitmapCoordinates() {
        long style = TextStyle.encodeTerminalBitmap(42, 7, 13);
        assertTrue(TextStyle.isTerminalBitmap(style));
        assertFalse(TextStyle.isTerminalBitmap(TextStyle.NORMAL));
        assertEquals(42, TextStyle.getTerminalBitmapNum(style));
        assertEquals(7, TextStyle.getTerminalBitmapX(style));
        assertEquals(13, TextStyle.getTerminalBitmapY(style));
    }

    public void testITermImageParsesSingleAndMultipartArguments() {
        withTerminalSized(10, 5);
        ITermImage single = new ITermImage(null, false);
        StringBuilder singleArgs = new StringBuilder("1337;File=inline=1;width=10px;height=10px:AAAA");
        int singleIdx = single.readArguments(mTerminal, singleArgs, "1337;File=".length());
        assertTrue(singleIdx > 0);
        assertTrue(single.isInline());
        assertTrue(single.readImage(singleArgs, singleIdx));
        assertTrue(single.isImageRead());
        assertEquals("AAAA", single.getEncodedImage());

        ITermImage multi = new ITermImage(null, true);
        StringBuilder initArgs = new StringBuilder("1337;MultipartFile=inline=1;preserveAspectRatio=0");
        assertTrue(multi.readArguments(mTerminal, initArgs, "1337;MultipartFile=".length()) >= 0);
        assertTrue(multi.isMultipart());
        assertTrue(multi.isInline());
        assertFalse(multi.shouldPreserveAspectRatio());
        assertTrue(multi.readImage(new StringBuilder("1337;FilePart=AA"), "1337;FilePart=".length()));
        assertTrue(multi.readImage(new StringBuilder("1337;FilePart=AA"), "1337;FilePart=".length()));
        assertTrue(multi.setMultiPartImageRead());
        assertTrue(multi.isImageRead());
        assertEquals("AAAA", multi.getEncodedImage());
    }
}
