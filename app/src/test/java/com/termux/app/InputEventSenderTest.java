package com.termux.app;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import com.termux.x11.input.InputEventSender;
import com.termux.x11.input.InputStub;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class InputEventSenderTest {

    private static final class RecordingInputStub implements InputStub {
        final List<String> events = new ArrayList<>();

        @Override public void sendMouseEvent(float x, float y, int whichButton, boolean buttonDown, boolean relative) {}
        @Override public void sendMouseWheelEvent(float deltaX, float deltaY) {}

        @Override
        public boolean sendKeyEvent(int scanCode, int keyCode, boolean keyDown) {
            events.add("key:" + scanCode + ":" + keyCode + ":" + keyDown);
            return true;
        }

        @Override
        public void sendTextEvent(byte[] utf8Bytes) {
            events.add("text:" + new String(utf8Bytes, UTF_8));
        }

        @Override public void sendTouchEvent(int action, int pointerId, int x, int y) {}
        @Override public void sendStylusEvent(float x, float y, int pressure, int tiltX, int tiltY, int orientation, int buttons, boolean eraser, boolean mouseMode) {}
        @Override public void sendLockKeysState(int state) {}
    }

    private static KeyEvent keyEvent(int action, int keyCode, int scanCode, int flags, int unicode) {
        return new KeyEvent(0, 0, action, keyCode, 0, 0, -1, scanCode, flags) {
            @Override
            public int getUnicodeChar() {
                return unicode;
            }
        };
    }

    @Test
    public void testCanceledReleaseReleasesPressedKeyOnce() {
        RecordingInputStub stub = new RecordingInputStub();
        InputEventSender sender = new InputEventSender(null, stub);

        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 30, 0, 0)));
        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A, 30, KeyEvent.FLAG_CANCELED, 0)));
        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A, 30, KeyEvent.FLAG_CANCELED, 0)));

        assertEquals(List.of("key:0:29:true", "key:30:29:false"), stub.events);
    }

    @Test
    public void testTextPressReleasesPreviouslyPressedKey() {
        RecordingInputStub stub = new RecordingInputStub();
        InputEventSender sender = new InputEventSender(null, stub);

        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 30, 0, 0)));
        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 30, 0, 'a')));
        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A, 30, 0, 'a')));

        assertEquals(List.of("key:0:29:true", "key:30:29:false", "text:a"), stub.events);
    }

    @Test
    public void testDeadKeyIsHeldBackAndFlushedOnNextKey() {
        RecordingInputStub stub = new RecordingInputStub();
        InputEventSender sender = new InputEventSender(null, stub);

        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_GRAVE, 0, 0,
                KeyCharacterMap.COMBINING_ACCENT | '\u0302')));
        assertTrue(stub.events.isEmpty());

        // Robolectric returns 0 from KeyCharacterMap.getDeadChar, so the held dead key is flushed
        // before the next character (while real Android emits composed "ê").
        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_E, 0, 0, 'e')));
        assertEquals(1, stub.events.size());
        assertTrue(stub.events.get(0).equals("text:ê") || stub.events.get(0).equals("text:\u0302e"));
    }

    @Test
    public void testConsecutiveDeadKeyFlushesPreviousAndHoldsNew() {
        RecordingInputStub stub = new RecordingInputStub();
        InputEventSender sender = new InputEventSender(null, stub);

        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_GRAVE, 0, 0,
                KeyCharacterMap.COMBINING_ACCENT | '^')));
        assertTrue(stub.events.isEmpty());

        assertTrue(sender.sendKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_GRAVE, 0, 0,
                KeyCharacterMap.COMBINING_ACCENT | '`')));
        assertEquals(List.of("text:^"), stub.events);
    }
}
