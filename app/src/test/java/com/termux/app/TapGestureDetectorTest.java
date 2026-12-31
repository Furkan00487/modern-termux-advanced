package com.termux.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.termux.x11.input.TapGestureDetector;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class TapGestureDetectorTest {

    private static final class RecordingTapListener implements TapGestureDetector.OnTapListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onTap(int pointerCount, float x, float y) {
            events.add("tap:" + pointerCount);
        }

        @Override
        public void onLongPress(int pointerCount, float x, float y) {
            events.add("longPress:" + pointerCount);
        }

        @Override
        public void onLongPressMove(int pointerCount, MotionEvent e) {
            events.add("longPressMove:" + pointerCount + ":" + e.getX() + ":" + e.getY());
        }
    }

    private static MotionEvent singlePointerEvent(long downTime, long eventTime, int action, float x, float y) {
        return MotionEvent.obtain(downTime, eventTime, action, x, y, 0);
    }

    private static MotionEvent multiPointerEvent(
            long downTime,
            long eventTime,
            int action,
            int[] ids,
            float[] xs,
            float[] ys) {
        int count = ids.length;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = ids[i];
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = xs[i];
            coords[i].y = ys[i];
        }
        return MotionEvent.obtain(downTime, eventTime, action, count, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0);
    }

    private static void dispatchAndRecycle(TapGestureDetector detector, MotionEvent event) {
        try {
            detector.onTouchEvent(event);
        } finally {
            event.recycle();
        }
    }

    @Test
    public void testMoveBeforeLongPressDoesNotEmitLongPressMove() {
        Context context = RuntimeEnvironment.getApplication();
        RecordingTapListener listener = new RecordingTapListener();
        TapGestureDetector detector = new TapGestureDetector(context, listener);

        long downTime = SystemClock.uptimeMillis();
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f));
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime + 16, MotionEvent.ACTION_MOVE, 102f, 101f));

        assertFalse(detector.isLongPressActive());
        assertTrue(listener.events.isEmpty());

        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime + 32, MotionEvent.ACTION_UP, 102f, 101f));
        assertFalse(detector.isLongPressActive());
        assertEquals(List.of("tap:1"), listener.events);
    }

    @Test
    public void testLongPressMoveFiresImmediatelyAfterTimeout() {
        Context context = RuntimeEnvironment.getApplication();
        RecordingTapListener listener = new RecordingTapListener();
        TapGestureDetector detector = new TapGestureDetector(context, listener);

        long downTime = SystemClock.uptimeMillis();
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout()));

        assertTrue(detector.isLongPressActive());
        dispatchAndRecycle(detector, singlePointerEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, 101f, 100f));

        assertEquals(List.of("longPress:1", "longPressMove:1:101.0:100.0"), listener.events);

        dispatchAndRecycle(detector, singlePointerEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, 101f, 100f));
        assertFalse(detector.isLongPressActive());
    }

    @Test
    public void testCancelledTapUpDoesNotMarkLongPressActive() {
        Context context = RuntimeEnvironment.getApplication();
        RecordingTapListener listener = new RecordingTapListener();
        TapGestureDetector detector = new TapGestureDetector(context, listener);
        int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        long downTime = SystemClock.uptimeMillis();
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f));
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime + 16, MotionEvent.ACTION_MOVE, 100f + touchSlop + 5f, 100f));
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime + 32, MotionEvent.ACTION_UP, 100f + touchSlop + 5f, 100f));

        assertFalse(detector.isLongPressActive());
        assertTrue(listener.events.isEmpty());
    }

    @Test
    public void testCancelResetsLongPressActive() {
        Context context = RuntimeEnvironment.getApplication();
        RecordingTapListener listener = new RecordingTapListener();
        TapGestureDetector detector = new TapGestureDetector(context, listener);

        long downTime = SystemClock.uptimeMillis();
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout()));
        assertTrue(detector.isLongPressActive());

        dispatchAndRecycle(detector, singlePointerEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 100f, 100f));
        assertFalse(detector.isLongPressActive());
    }

    @Test
    public void testLongPressMoveReportsCurrentPointerCountAfterSecondFingerLifts() {
        Context context = RuntimeEnvironment.getApplication();
        RecordingTapListener listener = new RecordingTapListener();
        TapGestureDetector detector = new TapGestureDetector(context, listener);

        long downTime = SystemClock.uptimeMillis();
        dispatchAndRecycle(detector, singlePointerEvent(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout()));

        long t = SystemClock.uptimeMillis();
        dispatchAndRecycle(
                detector,
                multiPointerEvent(
                        downTime,
                        t,
                        MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[]{0, 1},
                        new float[]{100f, 200f},
                        new float[]{100f, 200f}));
        dispatchAndRecycle(
                detector,
                multiPointerEvent(
                        downTime,
                        t + 16,
                        MotionEvent.ACTION_MOVE,
                        new int[]{0, 1},
                        new float[]{105f, 200f},
                        new float[]{100f, 200f}));
        dispatchAndRecycle(
                detector,
                multiPointerEvent(
                        downTime,
                        t + 32,
                        MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[]{0, 1},
                        new float[]{105f, 200f},
                        new float[]{100f, 200f}));
        dispatchAndRecycle(detector, singlePointerEvent(downTime, t + 48, MotionEvent.ACTION_MOVE, 110f, 100f));

        assertEquals(
                List.of("longPress:1", "longPressMove:2:105.0:100.0", "longPressMove:1:110.0:100.0"),
                listener.events);
    }
}
