package com.termux.app;

import com.termux.x11.CmdEntryPoint;
import com.termux.x11.DbusScreenSaverBridge;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DbusScreenSaverBridgeTest {

    private static final byte MSG_METHOD_CALL = 1;
    private static final byte MSG_METHOD_RETURN = 2;
    private static final byte MSG_ERROR = 3;
    private static final byte MSG_SIGNAL = 4;

    private static final byte HEADER_PATH = 1;
    private static final byte HEADER_INTERFACE = 2;
    private static final byte HEADER_MEMBER = 3;
    private static final byte HEADER_ERROR_NAME = 4;
    private static final byte HEADER_REPLY_SERIAL = 5;
    private static final byte HEADER_SENDER = 7;
    private static final byte HEADER_SIGNATURE = 8;

    private static final class RecordingListener implements DbusScreenSaverBridge.BridgeListener {
        final List<Boolean> inhibitEvents = new ArrayList<>();
        final AtomicInteger userActivityResets = new AtomicInteger();

        @Override
        public void onSleepInhibitedChanged(boolean inhibited) {
            inhibitEvents.add(inhibited);
        }

        @Override
        public void onUserActivitySimulated() {
            userActivityResets.incrementAndGet();
        }
    }

    private static final class TestBusPair implements AutoCloseable {
        final PipedInputStream clientIn = new PipedInputStream(65_536);
        final PipedOutputStream serverOut = new PipedOutputStream();
        final PipedInputStream serverIn = new PipedInputStream(65_536);
        final PipedOutputStream clientOut = new PipedOutputStream();
        final RecordingListener listener = new RecordingListener();

        TestBusPair() throws IOException {
            clientIn.connect(serverOut);
            serverIn.connect(clientOut);
        }

        @Override
        public void close() throws IOException {
            clientIn.close();
            serverOut.close();
            serverIn.close();
            clientOut.close();
        }
    }

    private static final class WireHelper {
        static byte[] stringBody(String... values) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (String value : values) {
                writeString(out, value);
            }
            return out.toByteArray();
        }

        static byte[] gnomeInhibitBody(String appId, int xid, String reason, int flags) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeString(out, appId);
            writeUint32(out, xid);
            writeString(out, reason);
            writeUint32(out, flags);
            return out.toByteArray();
        }

        static boolean readBooleanBody(ParsedMsg msg) {
            return readUint32Body(msg) != 0;
        }

        static byte[] uint32Body(int value) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeUint32(out, value);
            return out.toByteArray();
        }

        static byte[] stringBodyBigEndian(String... values) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (String value : values) {
                writeStringBE(out, value);
            }
            return out.toByteArray();
        }

        static void align(ByteArrayOutputStream out, int boundary) {
            int rem = out.size() % boundary;
            if (rem != 0) {
                for (int i = 0; i < boundary - rem; i++) {
                    out.write(0);
                }
            }
        }

        static void writeUint32(ByteArrayOutputStream out, int value) {
            align(out, 4);
            out.write(value & 0xFF);
            out.write((value >>> 8) & 0xFF);
            out.write((value >>> 16) & 0xFF);
            out.write((value >>> 24) & 0xFF);
        }

        static void writeUint32BE(ByteArrayOutputStream out, int value) {
            align(out, 4);
            out.write((value >>> 24) & 0xFF);
            out.write((value >>> 16) & 0xFF);
            out.write((value >>> 8) & 0xFF);
            out.write(value & 0xFF);
        }

        static void writeString(ByteArrayOutputStream out, String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            writeUint32(out, bytes.length);
            out.write(bytes, 0, bytes.length);
            out.write(0);
        }

        static void writeStringBE(ByteArrayOutputStream out, String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            writeUint32BE(out, bytes.length);
            out.write(bytes, 0, bytes.length);
            out.write(0);
        }

        static void writeSig(ByteArrayOutputStream out, String sig) {
            byte[] bytes = sig.getBytes(StandardCharsets.US_ASCII);
            out.write(bytes.length & 0xFF);
            out.write(bytes, 0, bytes.length);
            out.write(0);
        }

        static void headerString(ByteArrayOutputStream fields, byte code, char type, String value) {
            align(fields, 8);
            fields.write(code);
            fields.write(1);
            fields.write(type);
            fields.write(0);
            writeString(fields, value);
        }

        static void headerStringBE(ByteArrayOutputStream fields, byte code, char type, String value) {
            align(fields, 8);
            fields.write(code);
            fields.write(1);
            fields.write(type);
            fields.write(0);
            writeStringBE(fields, value);
        }

        static void headerUint32(ByteArrayOutputStream fields, byte code, int value) {
            align(fields, 8);
            fields.write(code);
            fields.write(1);
            fields.write('u');
            fields.write(0);
            writeUint32(fields, value);
        }

        static void headerSig(ByteArrayOutputStream fields, byte code, String sig) {
            align(fields, 8);
            fields.write(code);
            fields.write(1);
            fields.write('g');
            fields.write(0);
            writeSig(fields, sig);
        }

        static void send(OutputStream out, ByteOrder order, byte type, int serial, byte[] fields, byte[] body) throws IOException {
            int bodyLen = body != null ? body.length : 0;
            int fieldsLen = fields != null ? fields.length : 0;
            int pad = (8 - (fieldsLen % 8)) % 8;
            ByteBuffer prefix = ByteBuffer.allocate(16).order(order);
            prefix.put((byte) (order == ByteOrder.LITTLE_ENDIAN ? 'l' : 'B'));
            prefix.put(type);
            prefix.put((byte) 0);
            prefix.put((byte) 1);
            prefix.putInt(bodyLen);
            prefix.putInt(serial);
            prefix.putInt(fieldsLen);
            out.write(prefix.array());
            if (fieldsLen > 0) {
                out.write(fields);
            }
            for (int i = 0; i < pad; i++) {
                out.write(0);
            }
            if (bodyLen > 0) {
                out.write(body);
            }
            out.flush();
        }

        static void sendMethodCall(OutputStream out, int serial, String sender, String path, String iface, String member, String sig, byte[] body) throws IOException {
            ByteArrayOutputStream fields = new ByteArrayOutputStream();
            headerString(fields, HEADER_PATH, 'o', path);
            if (iface != null) {
                headerString(fields, HEADER_INTERFACE, 's', iface);
            }
            headerString(fields, HEADER_MEMBER, 's', member);
            if (sender != null) {
                headerString(fields, HEADER_SENDER, 's', sender);
            }
            if (sig != null && !sig.isEmpty()) {
                headerSig(fields, HEADER_SIGNATURE, sig);
            }
            send(out, ByteOrder.LITTLE_ENDIAN, MSG_METHOD_CALL, serial, fields.toByteArray(), body);
        }

        static void sendMethodCallBE(OutputStream out, int serial, String sender, String path, String iface, String member, String sig, byte[] body) throws IOException {
            ByteArrayOutputStream fields = new ByteArrayOutputStream();
            headerStringBE(fields, HEADER_PATH, 'o', path);
            headerStringBE(fields, HEADER_INTERFACE, 's', iface);
            headerStringBE(fields, HEADER_MEMBER, 's', member);
            headerStringBE(fields, HEADER_SENDER, 's', sender);
            headerSig(fields, HEADER_SIGNATURE, sig);
            send(out, ByteOrder.BIG_ENDIAN, MSG_METHOD_CALL, serial, fields.toByteArray(), body);
        }

        static void sendSignal(OutputStream out, int serial, String sender, String path, String iface, String member, String sig, byte[] body) throws IOException {
            ByteArrayOutputStream fields = new ByteArrayOutputStream();
            headerString(fields, HEADER_PATH, 'o', path);
            headerString(fields, HEADER_INTERFACE, 's', iface);
            headerString(fields, HEADER_MEMBER, 's', member);
            if (sender != null) {
                headerString(fields, HEADER_SENDER, 's', sender);
            }
            headerSig(fields, HEADER_SIGNATURE, sig);
            send(out, ByteOrder.LITTLE_ENDIAN, MSG_SIGNAL, serial, fields.toByteArray(), body);
        }

        static void sendReturn(OutputStream out, int serial, int replySerial, String sig, byte[] body) throws IOException {
            ByteArrayOutputStream fields = new ByteArrayOutputStream();
            headerUint32(fields, HEADER_REPLY_SERIAL, replySerial);
            if (sig != null && !sig.isEmpty()) {
                headerSig(fields, HEADER_SIGNATURE, sig);
            }
            send(out, ByteOrder.LITTLE_ENDIAN, MSG_METHOD_RETURN, serial, fields.toByteArray(), body);
        }

        static String readLine(InputStream in) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            while (true) {
                int b = in.read();
                if (b < 0) {
                    throw new IOException("EOF");
                }
                if (b == '\n') {
                    byte[] bytes = line.toByteArray();
                    int len = bytes.length > 0 && bytes[bytes.length - 1] == '\r' ? bytes.length - 1 : bytes.length;
                    return new String(bytes, 0, len, StandardCharsets.US_ASCII);
                }
                line.write(b);
            }
        }

        static void readFully(InputStream in, byte[] buf) throws IOException {
            int offset = 0;
            while (offset < buf.length) {
                int n = in.read(buf, offset, buf.length - offset);
                if (n < 0) {
                    throw new IOException("EOF");
                }
                offset += n;
            }
        }

        static ParsedMsg readMsg(InputStream in) throws IOException {
            byte[] prefix = new byte[16];
            readFully(in, prefix);
            ByteOrder order = prefix[0] == 'l' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
            ByteBuffer meta = ByteBuffer.wrap(prefix, 4, 12).order(order);
            int bodyLen = meta.getInt();
            int serial = meta.getInt();
            int fieldsLen = meta.getInt();
            int pad = (8 - (fieldsLen % 8)) % 8;
            byte[] fieldsBuf = new byte[fieldsLen + pad];
            readFully(in, fieldsBuf);
            byte[] body = new byte[bodyLen];
            if (bodyLen > 0) {
                readFully(in, body);
            }

            ParsedMsg msg = new ParsedMsg();
            msg.type = prefix[1];
            msg.serial = serial;
            msg.order = order;
            msg.body = body;

            ByteBuffer f = ByteBuffer.wrap(fieldsBuf, 0, fieldsLen).order(order);
            while (f.hasRemaining()) {
                int rem = f.position() % 8;
                if (rem != 0) {
                    f.position(Math.min(f.position() + (8 - rem), f.limit()));
                }
                if (!f.hasRemaining()) {
                    break;
                }
                byte code = f.get();
                int sigLen = f.get() & 0xFF;
                byte[] sigBytes = new byte[sigLen];
                f.get(sigBytes);
                f.get(); // nul
                String sig = new String(sigBytes, StandardCharsets.US_ASCII);
                if ("s".equals(sig) || "o".equals(sig)) {
                    alignBuf(f, 4);
                    int len = f.getInt();
                    byte[] s = new byte[len];
                    f.get(s);
                    f.get(); // nul
                    String value = new String(s, StandardCharsets.UTF_8);
                    if (code == HEADER_MEMBER) {
                        msg.member = value;
                    } else if (code == HEADER_ERROR_NAME) {
                        msg.errorName = value;
                    }
                } else if ("g".equals(sig)) {
                    int len = f.get() & 0xFF;
                    f.position(f.position() + len + 1);
                } else if ("u".equals(sig)) {
                    alignBuf(f, 4);
                    int value = f.getInt();
                    if (code == HEADER_REPLY_SERIAL) {
                        msg.replySerial = value;
                    }
                }
            }
            return msg;
        }

        static void alignBuf(ByteBuffer buf, int boundary) {
            int rem = buf.position() % boundary;
            if (rem != 0) {
                buf.position(Math.min(buf.position() + (boundary - rem), buf.limit()));
            }
        }

        static int readUint32Body(ParsedMsg msg) {
            return ByteBuffer.wrap(msg.body).order(msg.order).getInt();
        }

        static String readStringBody(ParsedMsg msg) {
            ByteBuffer buf = ByteBuffer.wrap(msg.body).order(msg.order);
            int len = buf.getInt();
            byte[] bytes = new byte[len];
            buf.get(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }

        static int readRequestNameFlags(byte[] body, ByteOrder order) {
            ByteBuffer buf = ByteBuffer.wrap(body).order(order);
            int len = buf.getInt();
            buf.position(buf.position() + len + 1);
            alignBuf(buf, 4);
            return buf.getInt();
        }

        static String readFirstStringBody(byte[] body, ByteOrder order) {
            ByteBuffer buf = ByteBuffer.wrap(body).order(order);
            int len = buf.getInt();
            byte[] bytes = new byte[len];
            buf.get(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static final class ParsedMsg {
        byte type;
        int serial;
        int replySerial;
        ByteOrder order;
        String member;
        String errorName;
        byte[] body;
    }

    private static void performServerStartup(TestBusPair pair, int screenSaverReply, Integer gnomeReply) throws IOException {
        assertEquals(0, pair.serverIn.read());
        String authLine = WireHelper.readLine(pair.serverIn);
        assertEquals("AUTH EXTERNAL 3130333531", authLine);
        pair.serverOut.write("OK 0123456789abcdef\r\n".getBytes(StandardCharsets.US_ASCII));
        pair.serverOut.flush();
        assertEquals("BEGIN", WireHelper.readLine(pair.serverIn));

        ParsedMsg hello = WireHelper.readMsg(pair.serverIn);
        assertEquals("Hello", hello.member);
        WireHelper.sendReturn(pair.serverOut, 1, hello.serial, "s", WireHelper.stringBody(":1.99"));

        ParsedMsg addMatch = WireHelper.readMsg(pair.serverIn);
        assertEquals("AddMatch", addMatch.member);
        WireHelper.sendReturn(pair.serverOut, 2, addMatch.serial, "", null);

        ParsedMsg reqScreenSaver = WireHelper.readMsg(pair.serverIn);
        assertEquals("RequestName", reqScreenSaver.member);
        assertEquals("org.freedesktop.ScreenSaver", WireHelper.readFirstStringBody(reqScreenSaver.body, reqScreenSaver.order));
        assertEquals(0x2 /* DBUS_NAME_FLAG_REPLACE_EXISTING */, WireHelper.readRequestNameFlags(reqScreenSaver.body, reqScreenSaver.order));
        WireHelper.sendReturn(pair.serverOut, 3, reqScreenSaver.serial, "u", WireHelper.uint32Body(screenSaverReply));

        if (gnomeReply != null) {
            ParsedMsg reqGnome = WireHelper.readMsg(pair.serverIn);
            assertEquals("RequestName", reqGnome.member);
            assertEquals("org.gnome.SessionManager", WireHelper.readFirstStringBody(reqGnome.body, reqGnome.order));
            assertEquals(0x5 /* ALLOW_REPLACEMENT | DO_NOT_QUEUE */, WireHelper.readRequestNameFlags(reqGnome.body, reqGnome.order));
            WireHelper.sendReturn(pair.serverOut, 4, reqGnome.serial, "u", WireHelper.uint32Body(gnomeReply));
        }
    }

    private static void performServerStartup(TestBusPair pair, int screenSaverReply) throws IOException {
        performServerStartup(pair, screenSaverReply, null);
    }

    private static Thread startSession(TestBusPair pair, List<Throwable> errors) {
        return startSession(pair, errors, false);
    }

    private static Thread startSession(TestBusPair pair, List<Throwable> errors, boolean enableGnomeInhibit) {
        Thread thread = new Thread(() -> {
            try {
                // Invoke package-private Session.run() across packages via reflection.
                runBridgeSession(pair.clientIn, pair.clientOut, 10351, pair.listener, enableGnomeInhibit);
            } catch (Throwable t) {
                errors.add(t);
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void runBridgeSession(
            InputStream in,
            OutputStream out,
            int uid,
            DbusScreenSaverBridge.BridgeListener listener,
            boolean enableGnomeInhibit) throws IOException {
        try {
            java.lang.reflect.Constructor<?> ctor = Class
                    .forName("com.termux.x11.DbusScreenSaverBridge$Session")
                    .getDeclaredConstructor(
                            InputStream.class,
                            OutputStream.class,
                            int.class,
                            DbusScreenSaverBridge.BridgeListener.class,
                            boolean.class);
            ctor.setAccessible(true);
            Object session = ctor.newInstance(in, out, uid, listener, enableGnomeInhibit);
            java.lang.reflect.Method run = session.getClass().getDeclaredMethod("run");
            run.setAccessible(true);
            run.invoke(session);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof IOException) {
                throw (IOException) e.getCause();
            }
            if (e.getCause() instanceof RuntimeException) {
                throw (RuntimeException) e.getCause();
            }
            throw new RuntimeException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void parseUnixAddressesDecodesPathAbstractAndSkipsUnsupported() {
        List<DbusScreenSaverBridge.UnixAddress> addresses = DbusScreenSaverBridge.parseUnixAddresses(
                "tcp:host=127.0.0.1,port=1234;"
                        + "unix:path=/tmp/my%20bus/sock%2F0,guid=abc;"
                        + "unix:abstract=/tmp/dbus-abs,guid=def;"
                        + "unix:path=/bad%2");
        assertEquals(2, addresses.size());
        assertEquals("/tmp/my bus/sock/0", addresses.get(0).value);
        assertFalse(addresses.get(0).isAbstract);
        assertEquals("/tmp/dbus-abs", addresses.get(1).value);
        assertTrue(addresses.get(1).isAbstract);

        assertTrue(DbusScreenSaverBridge.parseUnixAddresses(null).isEmpty());
        assertTrue(DbusScreenSaverBridge.parseUnixAddresses("").isEmpty());
    }

    @Test
    public void screenSaverInhibitTracksCookiesEnforcesOwnerAndCleansUpOnDisconnect() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors);
            performServerStartup(pair, 1);

            WireHelper.sendMethodCall(
                    pair.serverOut, 10, ":1.10", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("mpv", "video"));
            ParsedMsg reply1 = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_METHOD_RETURN, reply1.type);
            int cookie1 = WireHelper.readUint32Body(reply1);
            assertTrue(cookie1 > 0);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Second client uses legacy /ScreenSaver path.
            WireHelper.sendMethodCall(
                    pair.serverOut, 11, ":1.20", "/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("vlc", "movie"));
            ParsedMsg reply2 = WireHelper.readMsg(pair.serverIn);
            int cookie2 = WireHelper.readUint32Body(reply2);
            assertTrue(cookie2 > 0 && cookie2 != cookie1);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Wrong sender cannot uninhibit cookie1.
            WireHelper.sendMethodCall(
                    pair.serverOut, 12, ":1.20", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "UnInhibit", "u",
                    WireHelper.uint32Body(cookie1));
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Owner uninhibits cookie1; cookie2 keeps screen awake.
            WireHelper.sendMethodCall(
                    pair.serverOut, 13, ":1.10", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "UnInhibit", "u",
                    WireHelper.uint32Body(cookie1));
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Spoofed NameOwnerChanged from a non-bus sender must be ignored.
            WireHelper.sendSignal(
                    pair.serverOut, 14, ":1.999", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameOwnerChanged", "sss", WireHelper.stringBody(":1.20", ":1.20", ""));
            WireHelper.sendMethodCall(
                    pair.serverOut, 15, ":1.30", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.DBus.Peer", "Ping", "", null);
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Client :1.20 crashes -> bus NameOwnerChanged removes cookie2 and releases inhibit.
            WireHelper.sendSignal(
                    pair.serverOut, 16, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameOwnerChanged", "sss", WireHelper.stringBody(":1.20", ":1.20", ""));
            WireHelper.sendMethodCall(
                    pair.serverOut, 17, ":1.30", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "SimulateUserActivity", "", null);
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);

            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);
            assertEquals(1, pair.listener.userActivityResets.get());

            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
        }
        assertEquals(1, errors.size()); // EOFException on clean test shutdown
    }

    @Test
    public void handlesBigEndianPingIntrospectUnknownMethodAndReleasesOnEof() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors);
            performServerStartup(pair, 1);

            // Big-endian ScreenSaver.Inhibit activates sleep inhibit.
            WireHelper.sendMethodCallBE(
                    pair.serverOut, 21, ":1.51", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBodyBigEndian("browser", "playing video"));
            int idleCookie = WireHelper.readUint32Body(WireHelper.readMsg(pair.serverIn));
            assertTrue(idleCookie > 0);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Peer.Ping, Introspect, and UnknownMethod.
            WireHelper.sendMethodCall(
                    pair.serverOut, 24, ":1.51", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.DBus.Peer", "Ping", "", null);
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);

            WireHelper.sendMethodCall(
                    pair.serverOut, 25, ":1.51", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.DBus.Introspectable", "Introspect", "", null);
            ParsedMsg introspect = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_METHOD_RETURN, introspect.type);
            assertTrue(WireHelper.readStringBody(introspect).contains("org.freedesktop.ScreenSaver"));

            WireHelper.sendMethodCall(
                    pair.serverOut, 26, ":1.51", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "DoesNotExist", "", null);
            ParsedMsg unknown = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_ERROR, unknown.type);
            assertEquals("org.freedesktop.DBus.Error.UnknownMethod", unknown.errorName);

            // EOF while inhibited must release inhibit state.
            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);
        }
        assertEquals(1, errors.size());
    }

    @Test
    public void exitsCleanlyWhenNameReturnsExists() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors);
            performServerStartup(pair, 3);
            t.join(5000);
            assertFalse(t.isAlive());
            assertTrue(pair.listener.inhibitEvents.isEmpty());
        }
        assertTrue(errors.isEmpty());
    }

    @Test
    public void queuesWhenNameIsTakenAndTracksNameAcquiredAndLost() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors);
            performServerStartup(pair, 2);

            // Not owned yet -> Inhibit returns UnknownMethod.
            WireHelper.sendMethodCall(
                    pair.serverOut, 30, ":1.70", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("mpv", "video"));
            ParsedMsg rejected = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_ERROR, rejected.type);
            assertEquals("org.freedesktop.DBus.Error.UnknownMethod", rejected.errorName);

            // Spoofed NameAcquired from a non-bus sender must be ignored.
            WireHelper.sendSignal(
                    pair.serverOut, 31, ":1.999", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameAcquired", "s", WireHelper.stringBody("org.freedesktop.ScreenSaver"));
            WireHelper.sendMethodCall(
                    pair.serverOut, 32, ":1.70", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("mpv", "video"));
            assertEquals(MSG_ERROR, WireHelper.readMsg(pair.serverIn).type);

            // Real NameAcquired from org.freedesktop.DBus enables ScreenSaver handling.
            WireHelper.sendSignal(
                    pair.serverOut, 33, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameAcquired", "s", WireHelper.stringBody("org.freedesktop.ScreenSaver"));
            WireHelper.sendMethodCall(
                    pair.serverOut, 34, ":1.70", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("mpv", "video"));
            ParsedMsg accepted = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_METHOD_RETURN, accepted.type);
            assertTrue(WireHelper.readUint32Body(accepted) > 0);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // NameLost disables ownership again.
            WireHelper.sendSignal(
                    pair.serverOut, 35, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameLost", "s", WireHelper.stringBody("org.freedesktop.ScreenSaver"));
            WireHelper.sendMethodCall(
                    pair.serverOut, 36, ":1.70", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("mpv", "video"));
            assertEquals(MSG_ERROR, WireHelper.readMsg(pair.serverIn).type);

            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);
        }
        assertEquals(1, errors.size());
    }

    @Test
    public void queuesMessagesReceivedDuringStartupRequestName() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors);

            assertEquals(0, pair.serverIn.read());
            assertEquals("AUTH EXTERNAL 3130333531", WireHelper.readLine(pair.serverIn));
            pair.serverOut.write("OK 0123456789abcdef\r\n".getBytes(StandardCharsets.US_ASCII));
            pair.serverOut.flush();
            assertEquals("BEGIN", WireHelper.readLine(pair.serverIn));

            ParsedMsg hello = WireHelper.readMsg(pair.serverIn);
            WireHelper.sendReturn(pair.serverOut, 1, hello.serial, "s", WireHelper.stringBody(":1.99"));

            ParsedMsg addMatch = WireHelper.readMsg(pair.serverIn);
            WireHelper.sendReturn(pair.serverOut, 2, addMatch.serial, "", null);

            ParsedMsg reqScreenSaver = WireHelper.readMsg(pair.serverIn);
            // Send an early Inhibit BEFORE replying to RequestName -> must be queued, not dropped.
            WireHelper.sendMethodCall(
                    pair.serverOut, 40, ":1.80", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "Inhibit", "ss",
                    WireHelper.stringBody("early-app", "video"));
            WireHelper.sendReturn(pair.serverOut, 3, reqScreenSaver.serial, "u", WireHelper.uint32Body(1));

            ParsedMsg reply = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_METHOD_RETURN, reply.type);
            assertTrue(WireHelper.readUint32Body(reply) > 0);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);
        }
        assertEquals(1, errors.size());
    }

    @Test
    public void parsesAndStripsEnableGnomeInhibitFlagRespectingPassthroughAndOptionValues() {
        assertFalse(CmdEntryPoint.hasEnableGnomeInhibitArg(null));
        assertFalse(CmdEntryPoint.hasEnableGnomeInhibitArg(new String[] {":1", "-xstartup", "xfce4-session"}));
        assertFalse(CmdEntryPoint.hasEnableGnomeInhibitArg(new String[] {":1", "--", "app", "-enable-gnome-inhibit"}));
        assertFalse(CmdEntryPoint.hasEnableGnomeInhibitArg(new String[] {":1", "-tag", "-enable-gnome-inhibit"}));

        String[] withFlag = new String[] {":1", "-enable-gnome-inhibit", "-xstartup", "xfce4-session", "--", "cmd", "-enable-gnome-inhibit"};
        assertTrue(CmdEntryPoint.hasEnableGnomeInhibitArg(withFlag));
        assertArrayEquals(
                new String[] {":1", "-xstartup", "xfce4-session", "--", "cmd", "-enable-gnome-inhibit"},
                CmdEntryPoint.stripEnableGnomeInhibitArg(withFlag));
    }

    @Test
    public void gnomeSessionManagerOptInHandlesFlagsIsInhibitedIsolationAndNameLost() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors, true);
            performServerStartup(pair, 1, 1);

            // Logout-only (flags = 1) must NOT keep screen awake, but IsInhibited(1) returns true.
            WireHelper.sendMethodCall(
                    pair.serverOut, 50, ":1.10", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "Inhibit", "susu",
                    WireHelper.gnomeInhibitBody("editor", 0, "unsaved", 1));
            int logoutCookie = WireHelper.readUint32Body(WireHelper.readMsg(pair.serverIn));
            assertTrue(logoutCookie > 0);
            assertTrue(pair.listener.inhibitEvents.isEmpty());

            WireHelper.sendMethodCall(
                    pair.serverOut, 51, ":1.10", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "IsInhibited", "u",
                    WireHelper.uint32Body(1));
            assertTrue(WireHelper.readBooleanBody(WireHelper.readMsg(pair.serverIn)));

            WireHelper.sendMethodCall(
                    pair.serverOut, 52, ":1.10", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "IsInhibited", "u",
                    WireHelper.uint32Body(8));
            assertFalse(WireHelper.readBooleanBody(WireHelper.readMsg(pair.serverIn)));

            // RegisterClient must return UnknownMethod rather than faking a session contract.
            WireHelper.sendMethodCall(
                    pair.serverOut, 53, ":1.10", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "RegisterClient", "ss",
                    WireHelper.stringBody("app", ""));
            ParsedMsg registerReply = WireHelper.readMsg(pair.serverIn);
            assertEquals(MSG_ERROR, registerReply.type);
            assertEquals("org.freedesktop.DBus.Error.UnknownMethod", registerReply.errorName);

            // Introspect lists Inhibit, Uninhibit (lowercase i), and IsInhibited.
            WireHelper.sendMethodCall(
                    pair.serverOut, 54, ":1.10", "/org/gnome/SessionManager",
                    "org.freedesktop.DBus.Introspectable", "Introspect", "", null);
            String xml = WireHelper.readStringBody(WireHelper.readMsg(pair.serverIn));
            assertTrue(xml.contains("org.gnome.SessionManager"));
            assertTrue(xml.contains("Uninhibit"));
            assertTrue(xml.contains("IsInhibited"));

            // Idle flag (8) keeps screen awake.
            WireHelper.sendMethodCall(
                    pair.serverOut, 55, ":1.20", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "Inhibit", "susu",
                    WireHelper.gnomeInhibitBody("player", 0, "video", 8));
            int idleCookie = WireHelper.readUint32Body(WireHelper.readMsg(pair.serverIn));
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // ScreenSaver.UnInhibit must NOT remove a GNOME cookie, and wrong owner must NOT remove it.
            WireHelper.sendMethodCall(
                    pair.serverOut, 56, ":1.20", "/org/freedesktop/ScreenSaver",
                    "org.freedesktop.ScreenSaver", "UnInhibit", "u",
                    WireHelper.uint32Body(idleCookie));
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            WireHelper.sendMethodCall(
                    pair.serverOut, 57, ":1.10", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "Uninhibit", "u",
                    WireHelper.uint32Body(idleCookie));
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // NameLost on org.gnome.SessionManager releases GNOME inhibits immediately.
            WireHelper.sendSignal(
                    pair.serverOut, 58, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                    "NameLost", "s", WireHelper.stringBody("org.gnome.SessionManager"));
            WireHelper.sendMethodCall(
                    pair.serverOut, 59, ":1.20", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "IsInhibited", "u",
                    WireHelper.uint32Body(8));
            assertEquals(MSG_ERROR, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);

            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
        }
        assertEquals(1, errors.size());
    }

    @Test
    public void gnomeSessionManagerKeepsSessionAliveWhenScreenSaverExists() throws Exception {
        List<Throwable> errors = new ArrayList<>();
        try (TestBusPair pair = new TestBusPair()) {
            Thread t = startSession(pair, errors, true);
            performServerStartup(pair, 3, 1);

            WireHelper.sendMethodCall(
                    pair.serverOut, 60, ":1.30", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "Inhibit", "susu",
                    WireHelper.gnomeInhibitBody("browser", 0, "fullscreen", 4));
            int suspendCookie = WireHelper.readUint32Body(WireHelper.readMsg(pair.serverIn));
            assertTrue(suspendCookie > 0);
            assertEquals(Collections.singletonList(true), pair.listener.inhibitEvents);

            // Uninhibit (lowercase i) by owner releases sleep inhibit.
            WireHelper.sendMethodCall(
                    pair.serverOut, 61, ":1.30", "/org/gnome/SessionManager",
                    "org.gnome.SessionManager", "Uninhibit", "u",
                    WireHelper.uint32Body(suspendCookie));
            assertEquals(MSG_METHOD_RETURN, WireHelper.readMsg(pair.serverIn).type);
            assertEquals(Arrays.asList(true, false), pair.listener.inhibitEvents);

            pair.serverOut.close();
            t.join(5000);
            assertFalse(t.isAlive());
        }
        assertEquals(1, errors.size());
    }
}
