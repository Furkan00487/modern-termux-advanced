package com.termux.x11;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.system.Os;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Minimal zero-dependency D-Bus client bridging org.freedesktop.ScreenSaver idle-inhibit calls to Termux:X11.
 */
public final class DbusScreenSaverBridge {
    private static final String TAG = "DbusScreenSaverBridge";

    static final String BUS_SERVICE = "org.freedesktop.DBus";
    static final String BUS_PATH = "/org/freedesktop/DBus";
    static final String BUS_INTERFACE = "org.freedesktop.DBus";

    static final String SCREENSAVER_INTERFACE = "org.freedesktop.ScreenSaver";
    static final String SCREENSAVER_PATH = "/org/freedesktop/ScreenSaver";
    static final String SCREENSAVER_LEGACY_PATH = "/ScreenSaver";

    static final String GNOME_SERVICE = "org.gnome.SessionManager";
    static final String GNOME_PATH = "/org/gnome/SessionManager";
    static final String GNOME_INTERFACE = "org.gnome.SessionManager";
    static final int GNOME_INHIBIT_SUSPEND = 4;
    static final int GNOME_INHIBIT_IDLE = 8;
    static final int GNOME_SLEEP_INHIBIT_MASK = GNOME_INHIBIT_SUSPEND | GNOME_INHIBIT_IDLE;

    static final String PEER_INTERFACE = "org.freedesktop.DBus.Peer";
    static final String INTROSPECT_INTERFACE = "org.freedesktop.DBus.Introspectable";
    static final String ERROR_UNKNOWN_METHOD = "org.freedesktop.DBus.Error.UnknownMethod";
    static final String ERROR_INVALID_ARGS = "org.freedesktop.DBus.Error.InvalidArgs";

    static final int DBUS_NAME_FLAG_ALLOW_REPLACEMENT = 0x1;
    static final int DBUS_NAME_FLAG_REPLACE_EXISTING = 0x2;
    static final int DBUS_NAME_FLAG_DO_NOT_QUEUE = 0x4;
    static final int DBUS_REQUEST_NAME_REPLY_PRIMARY_OWNER = 1;
    static final int DBUS_REQUEST_NAME_REPLY_IN_QUEUE = 2;
    static final int DBUS_REQUEST_NAME_REPLY_ALREADY_OWNER = 4;

    private static final byte MSG_METHOD_CALL = 1;
    private static final byte MSG_METHOD_RETURN = 2;
    private static final byte MSG_ERROR = 3;
    private static final byte MSG_SIGNAL = 4;

    private static final byte FLAG_NO_REPLY_EXPECTED = 0x01;

    private static final byte HEADER_PATH = 1;
    private static final byte HEADER_INTERFACE = 2;
    private static final byte HEADER_MEMBER = 3;
    private static final byte HEADER_ERROR_NAME = 4;
    private static final byte HEADER_REPLY_SERIAL = 5;
    private static final byte HEADER_DESTINATION = 6;
    private static final byte HEADER_SENDER = 7;
    private static final byte HEADER_SIGNATURE = 8;

    private static final int MAX_HEADER_FIELDS_BYTES = 65_536;
    private static final int MAX_BODY_BYTES = 1_048_576;
    private static final int MAX_PENDING_MESSAGES = 256;

    private static final String NAME_OWNER_CHANGED_MATCH =
            "type='signal',sender='org.freedesktop.DBus',interface='org.freedesktop.DBus',member='NameOwnerChanged'";

    private static final String SCREENSAVER_INTROSPECT_XML =
            "<!DOCTYPE node PUBLIC \"-//freedesktop//DTD D-BUS Object Introspection 1.0//EN\"\n"
                    + " \"http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd\">\n"
                    + "<node>\n"
                    + "  <interface name=\"org.freedesktop.ScreenSaver\">\n"
                    + "    <method name=\"Inhibit\">\n"
                    + "      <arg name=\"application_name\" type=\"s\" direction=\"in\"/>\n"
                    + "      <arg name=\"reason_for_inhibit\" type=\"s\" direction=\"in\"/>\n"
                    + "      <arg name=\"cookie\" type=\"u\" direction=\"out\"/>\n"
                    + "    </method>\n"
                    + "    <method name=\"UnInhibit\">\n"
                    + "      <arg name=\"cookie\" type=\"u\" direction=\"in\"/>\n"
                    + "    </method>\n"
                    + "    <method name=\"SimulateUserActivity\"/>\n"
                    + "  </interface>\n"
                    + "  <interface name=\"org.freedesktop.DBus.Peer\">\n"
                    + "    <method name=\"Ping\"/>\n"
                    + "  </interface>\n"
                    + "  <interface name=\"org.freedesktop.DBus.Introspectable\">\n"
                    + "    <method name=\"Introspect\">\n"
                    + "      <arg name=\"xml_data\" type=\"s\" direction=\"out\"/>\n"
                    + "    </method>\n"
                    + "  </interface>\n"
                    + "</node>\n";

    private static final String GNOME_INTROSPECT_XML =
            "<!DOCTYPE node PUBLIC \"-//freedesktop//DTD D-BUS Object Introspection 1.0//EN\"\n"
                    + " \"http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd\">\n"
                    + "<node>\n"
                    + "  <interface name=\"org.gnome.SessionManager\">\n"
                    + "    <method name=\"Inhibit\">\n"
                    + "      <arg name=\"app_id\" type=\"s\" direction=\"in\"/>\n"
                    + "      <arg name=\"toplevel_xid\" type=\"u\" direction=\"in\"/>\n"
                    + "      <arg name=\"reason\" type=\"s\" direction=\"in\"/>\n"
                    + "      <arg name=\"flags\" type=\"u\" direction=\"in\"/>\n"
                    + "      <arg name=\"inhibit_cookie\" type=\"u\" direction=\"out\"/>\n"
                    + "    </method>\n"
                    + "    <method name=\"Uninhibit\">\n"
                    + "      <arg name=\"inhibit_cookie\" type=\"u\" direction=\"in\"/>\n"
                    + "    </method>\n"
                    + "    <method name=\"IsInhibited\">\n"
                    + "      <arg name=\"flags\" type=\"u\" direction=\"in\"/>\n"
                    + "      <arg name=\"is_inhibited\" type=\"b\" direction=\"out\"/>\n"
                    + "    </method>\n"
                    + "  </interface>\n"
                    + "  <interface name=\"org.freedesktop.DBus.Peer\">\n"
                    + "    <method name=\"Ping\"/>\n"
                    + "  </interface>\n"
                    + "  <interface name=\"org.freedesktop.DBus.Introspectable\">\n"
                    + "    <method name=\"Introspect\">\n"
                    + "      <arg name=\"xml_data\" type=\"s\" direction=\"out\"/>\n"
                    + "    </method>\n"
                    + "  </interface>\n"
                    + "</node>\n";

    public interface BridgeListener {
        void onSleepInhibitedChanged(boolean inhibited);

        void onUserActivitySimulated();
    }

    public static final class UnixAddress {
        public final String value;
        public final boolean isAbstract;

        public UnixAddress(String value, boolean isAbstract) {
            this.value = value;
            this.isAbstract = isAbstract;
        }
    }

    private DbusScreenSaverBridge() {}

    /**
     * Starts the D-Bus bridge on a daemon thread if DBUS_SESSION_BUS_ADDRESS contains a supported unix address.
     * Returns null without starting a thread when no session bus address is configured.
     */
    public static Thread startFromEnv(BridgeListener listener) {
        return startFromEnv(listener, false);
    }

    /**
     * Starts the D-Bus bridge on a daemon thread if DBUS_SESSION_BUS_ADDRESS contains a supported unix address.
     * When enableGnomeInhibit is true, also attempts to claim org.gnome.SessionManager for Inhibit/Uninhibit/IsInhibited
     * without replacing an existing session manager.
     * Returns null without starting a thread when no session bus address is configured.
     */
    public static Thread startFromEnv(BridgeListener listener, boolean enableGnomeInhibit) {
        String envAddress = System.getenv("DBUS_SESSION_BUS_ADDRESS");
        List<UnixAddress> addresses = parseUnixAddresses(envAddress);
        if (addresses.isEmpty() || listener == null) {
            return null;
        }
        int uid = Os.getuid();
        Thread thread = new Thread(() -> runWithAddresses(addresses, uid, listener, enableGnomeInhibit), "DbusScreenSaverBridge");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void runWithAddresses(List<UnixAddress> addresses, int uid, BridgeListener listener, boolean enableGnomeInhibit) {
        LocalSocket socket = connectFirst(addresses);
        if (socket == null) {
            return;
        }
        try (LocalSocket s = socket) {
            Session session = new Session(s.getInputStream(), s.getOutputStream(), uid, listener, enableGnomeInhibit);
            session.run();
        } catch (IOException e) {
            Log.d(TAG, "D-Bus ScreenSaver bridge stopped: " + e.getMessage());
        }
    }

    private static LocalSocket connectFirst(List<UnixAddress> addresses) {
        for (UnixAddress address : addresses) {
            LocalSocket socket = new LocalSocket();
            try {
                LocalSocketAddress.Namespace ns = address.isAbstract
                        ? LocalSocketAddress.Namespace.ABSTRACT
                        : LocalSocketAddress.Namespace.FILESYSTEM;
                socket.connect(new LocalSocketAddress(address.value, ns));
                return socket;
            } catch (IOException e) {
                try {
                    socket.close();
                } catch (IOException ignored) {}
                Log.d(TAG, "Failed to connect to D-Bus address (" + (address.isAbstract ? "abstract" : "path") + "): " + e.getMessage());
            }
        }
        return null;
    }

    public static List<UnixAddress> parseUnixAddresses(String envAddress) {
        List<UnixAddress> result = new ArrayList<>();
        if (envAddress == null || envAddress.isEmpty()) {
            return result;
        }
        for (String entry : envAddress.split(";")) {
            if (!entry.startsWith("unix:")) {
                continue;
            }
            String params = entry.substring("unix:".length());
            String path = null;
            String abstractName = null;
            for (String param : params.split(",")) {
                int eq = param.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = param.substring(0, eq);
                String rawValue = param.substring(eq + 1);
                String decoded = percentDecode(rawValue);
                if (decoded == null || decoded.isEmpty()) {
                    continue;
                }
                if ("path".equals(key)) {
                    path = decoded;
                } else if ("abstract".equals(key)) {
                    abstractName = decoded;
                }
            }
            if (path != null) {
                result.add(new UnixAddress(path, false));
            } else if (abstractName != null) {
                result.add(new UnixAddress(abstractName, true));
            }
        }
        return result;
    }

    private static String percentDecode(String input) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '%') {
                if (i + 2 >= input.length()) {
                    return null;
                }
                int hi = Character.digit(input.charAt(i + 1), 16);
                int lo = Character.digit(input.charAt(i + 2), 16);
                if (hi < 0 || lo < 0) {
                    return null;
                }
                out.write((hi << 4) | lo);
                i += 2;
            } else {
                byte[] utf8 = Character.toString(c).getBytes(StandardCharsets.UTF_8);
                out.write(utf8, 0, utf8.length);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static String encodeUidHex(int uid) {
        byte[] ascii = Integer.toString(uid).getBytes(StandardCharsets.US_ASCII);
        char[] hex = new char[ascii.length * 2];
        final char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < ascii.length; i++) {
            int b = ascii[i] & 0xFF;
            hex[i * 2] = digits[b >>> 4];
            hex[i * 2 + 1] = digits[b & 0x0F];
        }
        return new String(hex);
    }

    static void performAuth(InputStream in, OutputStream out, int uid) throws IOException {
        out.write(0);
        String command = "AUTH EXTERNAL " + encodeUidHex(uid) + "\r\n";
        out.write(command.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        String reply = readAsciiLine(in);
        if (!reply.startsWith("OK ")) {
            throw new IOException("D-Bus AUTH EXTERNAL rejected: " + reply);
        }

        out.write("BEGIN\r\n".getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static String readAsciiLine(InputStream in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(64);
        int prev = -1;
        while (line.size() < 4096) {
            int b = in.read();
            if (b < 0) {
                throw new EOFException("EOF during D-Bus SASL handshake");
            }
            if (b == '\n') {
                byte[] bytes = line.toByteArray();
                int len = (prev == '\r' && bytes.length > 0) ? bytes.length - 1 : bytes.length;
                return new String(bytes, 0, len, StandardCharsets.US_ASCII);
            }
            line.write(b);
            prev = b;
        }
        throw new IOException("D-Bus SASL line too long");
    }

    private static void readFully(InputStream in, byte[] buffer, int offset, int length) throws IOException {
        int remaining = length;
        while (remaining > 0) {
            int read = in.read(buffer, offset, remaining);
            if (read < 0) {
                throw new EOFException("Unexpected EOF reading D-Bus message");
            }
            offset += read;
            remaining -= read;
        }
    }

    static final class Message {
        final byte type;
        final byte flags;
        final int serial;
        final ByteOrder order;
        String path;
        String iface;
        String member;
        String errorName;
        int replySerial;
        String destination;
        String sender;
        String signature;
        byte[] body;

        Message(byte type, byte flags, int serial, ByteOrder order) {
            this.type = type;
            this.flags = flags;
            this.serial = serial;
            this.order = order;
        }

        boolean expectsReply() {
            return (flags & FLAG_NO_REPLY_EXPECTED) == 0;
        }
    }

    static final class WireReader {
        private final ByteBuffer buffer;

        WireReader(byte[] data, int offset, int length, ByteOrder order) {
            this.buffer = ByteBuffer.wrap(data, offset, length).order(order);
        }

        boolean hasRemaining() {
            return buffer.hasRemaining();
        }

        void align(int boundary) {
            int pos = buffer.position();
            int rem = pos % boundary;
            if (rem != 0) {
                int next = pos + (boundary - rem);
                buffer.position(Math.min(next, buffer.limit()));
            }
        }

        byte readByte() throws IOException {
            if (!buffer.hasRemaining()) {
                throw new IOException("Truncated D-Bus byte");
            }
            return buffer.get();
        }

        int readUint32() throws IOException {
            align(4);
            if (buffer.remaining() < 4) {
                throw new IOException("Truncated D-Bus uint32");
            }
            return buffer.getInt();
        }

        String readString() throws IOException {
            long len = readUint32() & 0xFFFFFFFFL;
            if (len + 1 > buffer.remaining()) {
                throw new IOException("Invalid D-Bus string length: " + len);
            }
            byte[] bytes = new byte[(int) len];
            buffer.get(bytes);
            if (buffer.get() != 0) {
                throw new IOException("Missing NUL terminator in D-Bus string");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }

        String readSignature() throws IOException {
            int len = readByte() & 0xFF;
            if (len + 1 > buffer.remaining()) {
                throw new IOException("Invalid D-Bus signature length: " + len);
            }
            byte[] bytes = new byte[len];
            buffer.get(bytes);
            if (buffer.get() != 0) {
                throw new IOException("Missing NUL terminator in D-Bus signature");
            }
            return new String(bytes, StandardCharsets.US_ASCII);
        }
    }

    static final class WireWriter {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream(64);

        void align(int boundary) {
            int rem = out.size() % boundary;
            if (rem != 0) {
                int pad = boundary - rem;
                for (int i = 0; i < pad; i++) {
                    out.write(0);
                }
            }
        }

        void writeByte(int value) {
            out.write(value & 0xFF);
        }

        void writeUint32(int value) {
            align(4);
            out.write(value & 0xFF);
            out.write((value >>> 8) & 0xFF);
            out.write((value >>> 16) & 0xFF);
            out.write((value >>> 24) & 0xFF);
        }

        void writeBoolean(boolean value) {
            writeUint32(value ? 1 : 0);
        }

        void writeString(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            writeUint32(bytes.length);
            out.write(bytes, 0, bytes.length);
            out.write(0);
        }

        void writeSignature(String sig) {
            byte[] bytes = sig.getBytes(StandardCharsets.US_ASCII);
            writeByte(bytes.length);
            out.write(bytes, 0, bytes.length);
            out.write(0);
        }

        void writeHeaderFieldString(byte code, char typeChar, String value) {
            align(8);
            writeByte(code);
            writeByte(1);
            writeByte(typeChar);
            writeByte(0);
            writeString(value);
        }

        void writeHeaderFieldUint32(byte code, int value) {
            align(8);
            writeByte(code);
            writeByte(1);
            writeByte('u');
            writeByte(0);
            writeUint32(value);
        }

        void writeHeaderFieldSignature(byte code, String sig) {
            align(8);
            writeByte(code);
            writeByte(1);
            writeByte('g');
            writeByte(0);
            writeSignature(sig);
        }

        byte[] toByteArray() {
            return out.toByteArray();
        }
    }

    static Message readMessage(InputStream in) throws IOException {
        byte[] prefix = new byte[16];
        readFully(in, prefix, 0, prefix.length);

        ByteOrder order;
        if (prefix[0] == 'l') {
            order = ByteOrder.LITTLE_ENDIAN;
        } else if (prefix[0] == 'B') {
            order = ByteOrder.BIG_ENDIAN;
        } else {
            throw new IOException("Invalid D-Bus endian byte: " + prefix[0]);
        }

        byte type = prefix[1];
        byte flags = prefix[2];
        if (prefix[3] != 1) {
            throw new IOException("Unsupported D-Bus protocol version: " + prefix[3]);
        }

        ByteBuffer meta = ByteBuffer.wrap(prefix, 4, 12).order(order);
        long bodyLenUnsigned = meta.getInt() & 0xFFFFFFFFL;
        int serial = meta.getInt();
        long fieldsLenUnsigned = meta.getInt() & 0xFFFFFFFFL;

        if (fieldsLenUnsigned > MAX_HEADER_FIELDS_BYTES) {
            throw new IOException("D-Bus header fields exceed limit: " + fieldsLenUnsigned);
        }
        if (bodyLenUnsigned > MAX_BODY_BYTES) {
            throw new IOException("D-Bus body exceeds limit: " + bodyLenUnsigned);
        }

        int fieldsLen = (int) fieldsLenUnsigned;
        int bodyLen = (int) bodyLenUnsigned;
        int headerPad = (8 - (fieldsLen % 8)) % 8;

        byte[] fieldsBuf = new byte[fieldsLen + headerPad];
        readFully(in, fieldsBuf, 0, fieldsBuf.length);

        Message msg = new Message(type, flags, serial, order);
        WireReader headerReader = new WireReader(fieldsBuf, 0, fieldsLen, order);
        while (headerReader.hasRemaining()) {
            headerReader.align(8);
            if (!headerReader.hasRemaining()) {
                break;
            }
            byte code = headerReader.readByte();
            String sig = headerReader.readSignature();
            switch (sig) {
                case "o":
                case "s": {
                    String value = headerReader.readString();
                    if (code == HEADER_PATH) {
                        msg.path = value;
                    } else if (code == HEADER_INTERFACE) {
                        msg.iface = value;
                    } else if (code == HEADER_MEMBER) {
                        msg.member = value;
                    } else if (code == HEADER_ERROR_NAME) {
                        msg.errorName = value;
                    } else if (code == HEADER_DESTINATION) {
                        msg.destination = value;
                    } else if (code == HEADER_SENDER) {
                        msg.sender = value;
                    }
                    break;
                }
                case "g": {
                    String value = headerReader.readSignature();
                    if (code == HEADER_SIGNATURE) {
                        msg.signature = value;
                    }
                    break;
                }
                case "u": {
                    int value = headerReader.readUint32();
                    if (code == HEADER_REPLY_SERIAL) {
                        msg.replySerial = value;
                    }
                    break;
                }
                case "y": {
                    headerReader.readByte();
                    break;
                }
                default:
                    throw new IOException("Unsupported D-Bus header field signature: " + sig);
            }
        }

        byte[] body = new byte[bodyLen];
        if (bodyLen > 0) {
            readFully(in, body, 0, bodyLen);
        }
        msg.body = body;
        return msg;
    }

    static void writeMessage(OutputStream out, byte type, int serial, byte[] fields, byte[] body) throws IOException {
        int bodyLen = body != null ? body.length : 0;
        int fieldsLen = fields != null ? fields.length : 0;
        int headerPad = (8 - (fieldsLen % 8)) % 8;

        ByteBuffer prefix = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        prefix.put((byte) 'l');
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
        for (int i = 0; i < headerPad; i++) {
            out.write(0);
        }
        if (bodyLen > 0) {
            out.write(body);
        }
        out.flush();
    }

    private static final class InhibitEntry {
        final String owner;
        final boolean isGnome;
        final int gnomeFlags;

        InhibitEntry(String owner, boolean isGnome, int gnomeFlags) {
            this.owner = owner;
            this.isGnome = isGnome;
            this.gnomeFlags = gnomeFlags;
        }

        boolean keepsScreenOn() {
            return !isGnome || (gnomeFlags & GNOME_SLEEP_INHIBIT_MASK) != 0;
        }
    }

    static final class Session {
        private final InputStream in;
        private final OutputStream out;
        private final int uid;
        private final BridgeListener listener;
        private final boolean enableGnomeInhibit;
        private final Map<Integer, InhibitEntry> inhibits = new HashMap<>();
        private final Deque<Message> pendingMessages = new ArrayDeque<>();
        private int nextSerial = 1;
        private int nextCookie = 1;
        private boolean lastScreenInhibited = false;
        private boolean ownsScreenSaver = false;
        private boolean ownsGnome = false;

        Session(InputStream in, OutputStream out, int uid, BridgeListener listener) {
            this(in, out, uid, listener, false);
        }

        Session(InputStream in, OutputStream out, int uid, BridgeListener listener, boolean enableGnomeInhibit) {
            this.in = in;
            this.out = out;
            this.uid = uid;
            this.listener = listener;
            this.enableGnomeInhibit = enableGnomeInhibit;
        }

        void run() throws IOException {
            try {
                performAuth(in, out, uid);

                Message helloReply = callBusMethod("Hello", "", null);
                if (helloReply == null || helloReply.type != MSG_METHOD_RETURN) {
                    return;
                }

                // Subscribe before claiming the well-known name so early client disconnects cannot be missed.
                WireWriter matchBody = new WireWriter();
                matchBody.writeString(NAME_OWNER_CHANGED_MATCH);
                callBusMethod("AddMatch", "s", matchBody.toByteArray());

                int screenSaverReply = requestName(SCREENSAVER_INTERFACE, DBUS_NAME_FLAG_REPLACE_EXISTING);
                ownsScreenSaver = isOwnedReply(screenSaverReply);
                boolean queuedScreenSaver = screenSaverReply == DBUS_REQUEST_NAME_REPLY_IN_QUEUE;

                if (enableGnomeInhibit) {
                    int gnomeReply = requestName(
                            GNOME_SERVICE,
                            DBUS_NAME_FLAG_ALLOW_REPLACEMENT | DBUS_NAME_FLAG_DO_NOT_QUEUE);
                    ownsGnome = isOwnedReply(gnomeReply);
                }

                if (!ownsScreenSaver && !queuedScreenSaver && !ownsGnome) {
                    return;
                }

                while (!pendingMessages.isEmpty()) {
                    handleMessage(pendingMessages.removeFirst());
                }

                while (true) {
                    Message msg = readMessage(in);
                    handleMessage(msg);
                }
            } finally {
                pendingMessages.clear();
                inhibits.clear();
                updateScreenInhibited();
            }
        }

        private static boolean isOwnedReply(int code) {
            return code == DBUS_REQUEST_NAME_REPLY_PRIMARY_OWNER || code == DBUS_REQUEST_NAME_REPLY_ALREADY_OWNER;
        }

        private int allocSerial() {
            int serial = nextSerial++;
            if (nextSerial == 0) {
                nextSerial = 1;
            }
            return serial;
        }

        private int allocCookie() {
            while (nextCookie == 0 || inhibits.containsKey(nextCookie)) {
                nextCookie++;
            }
            return nextCookie++;
        }

        private int requestName(String name, int flags) throws IOException {
            WireWriter body = new WireWriter();
            body.writeString(name);
            body.writeUint32(flags);
            Message reply = callBusMethod("RequestName", "su", body.toByteArray());
            if (reply == null || reply.type != MSG_METHOD_RETURN || reply.body.length < 4) {
                return 0;
            }
            return new WireReader(reply.body, 0, reply.body.length, reply.order).readUint32();
        }

        private Message callBusMethod(String member, String signature, byte[] body) throws IOException {
            int serial = allocSerial();
            WireWriter fields = new WireWriter();
            fields.writeHeaderFieldString(HEADER_PATH, 'o', BUS_PATH);
            fields.writeHeaderFieldString(HEADER_DESTINATION, 's', BUS_SERVICE);
            fields.writeHeaderFieldString(HEADER_INTERFACE, 's', BUS_INTERFACE);
            fields.writeHeaderFieldString(HEADER_MEMBER, 's', member);
            if (!signature.isEmpty()) {
                fields.writeHeaderFieldSignature(HEADER_SIGNATURE, signature);
            }
            writeMessage(out, MSG_METHOD_CALL, serial, fields.toByteArray(), body);

            while (true) {
                Message reply = readMessage(in);
                if ((reply.type == MSG_METHOD_RETURN || reply.type == MSG_ERROR) && reply.replySerial == serial) {
                    return reply;
                }
                if (pendingMessages.size() < MAX_PENDING_MESSAGES) {
                    pendingMessages.addLast(reply);
                }
            }
        }

        private void sendReturn(Message request, String signature, byte[] body) throws IOException {
            if (!request.expectsReply()) {
                return;
            }
            WireWriter fields = new WireWriter();
            fields.writeHeaderFieldUint32(HEADER_REPLY_SERIAL, request.serial);
            if (request.sender != null && !request.sender.isEmpty()) {
                fields.writeHeaderFieldString(HEADER_DESTINATION, 's', request.sender);
            }
            if (signature != null && !signature.isEmpty()) {
                fields.writeHeaderFieldSignature(HEADER_SIGNATURE, signature);
            }
            writeMessage(out, MSG_METHOD_RETURN, allocSerial(), fields.toByteArray(), body);
        }

        private void sendError(Message request, String errorName, String message) throws IOException {
            if (!request.expectsReply()) {
                return;
            }
            WireWriter fields = new WireWriter();
            fields.writeHeaderFieldUint32(HEADER_REPLY_SERIAL, request.serial);
            fields.writeHeaderFieldString(HEADER_ERROR_NAME, 's', errorName);
            if (request.sender != null && !request.sender.isEmpty()) {
                fields.writeHeaderFieldString(HEADER_DESTINATION, 's', request.sender);
            }
            fields.writeHeaderFieldSignature(HEADER_SIGNATURE, "s");
            WireWriter body = new WireWriter();
            body.writeString(message);
            writeMessage(out, MSG_ERROR, allocSerial(), fields.toByteArray(), body.toByteArray());
        }

        private void handleMessage(Message msg) throws IOException {
            if (msg.type == MSG_SIGNAL) {
                handleSignal(msg);
                return;
            }
            if (msg.type != MSG_METHOD_CALL || msg.member == null) {
                return;
            }

            boolean isScreenSaverPath = SCREENSAVER_PATH.equals(msg.path) || SCREENSAVER_LEGACY_PATH.equals(msg.path);
            boolean isGnomePath = GNOME_PATH.equals(msg.path);

            if (PEER_INTERFACE.equals(msg.iface) && "Ping".equals(msg.member)) {
                sendReturn(msg, "", null);
                return;
            }

            if (INTROSPECT_INTERFACE.equals(msg.iface) && "Introspect".equals(msg.member)) {
                if (isScreenSaverPath && ownsScreenSaver) {
                    WireWriter body = new WireWriter();
                    body.writeString(SCREENSAVER_INTROSPECT_XML);
                    sendReturn(msg, "s", body.toByteArray());
                    return;
                }
                if (isGnomePath && enableGnomeInhibit && ownsGnome) {
                    WireWriter body = new WireWriter();
                    body.writeString(GNOME_INTROSPECT_XML);
                    sendReturn(msg, "s", body.toByteArray());
                    return;
                }
            }

            if (ownsScreenSaver && isScreenSaverPath && (msg.iface == null || SCREENSAVER_INTERFACE.equals(msg.iface))) {
                handleScreenSaverCall(msg);
                return;
            }

            if (enableGnomeInhibit && ownsGnome && isGnomePath && (msg.iface == null || GNOME_INTERFACE.equals(msg.iface))) {
                handleGnomeCall(msg);
                return;
            }

            sendError(msg, ERROR_UNKNOWN_METHOD, "Unsupported interface or method: " + msg.iface + "." + msg.member);
        }

        private void handleScreenSaverCall(Message msg) throws IOException {
            switch (msg.member) {
                case "Inhibit": {
                    try {
                        WireReader reader = new WireReader(msg.body, 0, msg.body.length, msg.order);
                        reader.readString(); // application_name
                        reader.readString(); // reason_for_inhibit
                    } catch (IOException e) {
                        sendError(msg, ERROR_INVALID_ARGS, "Expected (ss) arguments");
                        return;
                    }
                    int cookie = addInhibit(msg.sender, false, 0);
                    WireWriter reply = new WireWriter();
                    reply.writeUint32(cookie);
                    sendReturn(msg, "u", reply.toByteArray());
                    break;
                }
                case "UnInhibit": {
                    int cookie;
                    try {
                        cookie = new WireReader(msg.body, 0, msg.body.length, msg.order).readUint32();
                    } catch (IOException e) {
                        sendError(msg, ERROR_INVALID_ARGS, "Expected (u) argument");
                        return;
                    }
                    removeInhibit(cookie, msg.sender, false);
                    sendReturn(msg, "", null);
                    break;
                }
                case "SimulateUserActivity": {
                    listener.onUserActivitySimulated();
                    sendReturn(msg, "", null);
                    break;
                }
                default:
                    sendError(msg, ERROR_UNKNOWN_METHOD, "Unknown ScreenSaver method: " + msg.member);
                    break;
            }
        }

        private void handleGnomeCall(Message msg) throws IOException {
            switch (msg.member) {
                case "Inhibit": {
                    int flags;
                    try {
                        WireReader reader = new WireReader(msg.body, 0, msg.body.length, msg.order);
                        reader.readString(); // app_id
                        reader.readUint32(); // toplevel_xid
                        reader.readString(); // reason
                        flags = reader.readUint32();
                    } catch (IOException e) {
                        sendError(msg, ERROR_INVALID_ARGS, "Expected (susu) arguments");
                        return;
                    }
                    int cookie = addInhibit(msg.sender, true, flags);
                    WireWriter reply = new WireWriter();
                    reply.writeUint32(cookie);
                    sendReturn(msg, "u", reply.toByteArray());
                    break;
                }
                case "Uninhibit": {
                    int cookie;
                    try {
                        cookie = new WireReader(msg.body, 0, msg.body.length, msg.order).readUint32();
                    } catch (IOException e) {
                        sendError(msg, ERROR_INVALID_ARGS, "Expected (u) argument");
                        return;
                    }
                    removeInhibit(cookie, msg.sender, true);
                    sendReturn(msg, "", null);
                    break;
                }
                case "IsInhibited": {
                    int flags;
                    try {
                        flags = new WireReader(msg.body, 0, msg.body.length, msg.order).readUint32();
                    } catch (IOException e) {
                        sendError(msg, ERROR_INVALID_ARGS, "Expected (u) argument");
                        return;
                    }
                    WireWriter reply = new WireWriter();
                    reply.writeBoolean(isGnomeInhibited(flags));
                    sendReturn(msg, "b", reply.toByteArray());
                    break;
                }
                default:
                    sendError(msg, ERROR_UNKNOWN_METHOD, "Unknown SessionManager method: " + msg.member);
                    break;
            }
        }

        private void handleSignal(Message msg) {
            if (!BUS_SERVICE.equals(msg.sender) || !BUS_INTERFACE.equals(msg.iface)) {
                return;
            }
            try {
                WireReader reader = new WireReader(msg.body, 0, msg.body.length, msg.order);
                if ("NameOwnerChanged".equals(msg.member)) {
                    String name = reader.readString();
                    reader.readString(); // old_owner
                    String newOwner = reader.readString();
                    if (newOwner.isEmpty()) {
                        removeOwner(name);
                    }
                } else if ("NameAcquired".equals(msg.member)) {
                    String name = reader.readString();
                    if (SCREENSAVER_INTERFACE.equals(name)) {
                        ownsScreenSaver = true;
                    } else if (enableGnomeInhibit && GNOME_SERVICE.equals(name)) {
                        ownsGnome = true;
                    }
                } else if ("NameLost".equals(msg.member)) {
                    String name = reader.readString();
                    if (SCREENSAVER_INTERFACE.equals(name)) {
                        ownsScreenSaver = false;
                    } else if (GNOME_SERVICE.equals(name)) {
                        ownsGnome = false;
                        removeGnomeInhibits();
                    }
                }
            } catch (IOException ignored) {}
        }

        private int addInhibit(String owner, boolean isGnome, int gnomeFlags) {
            int cookie = allocCookie();
            inhibits.put(cookie, new InhibitEntry(owner, isGnome, gnomeFlags));
            updateScreenInhibited();
            return cookie;
        }

        private void removeInhibit(int cookie, String sender, boolean isGnome) {
            InhibitEntry entry = inhibits.get(cookie);
            if (entry == null || entry.isGnome != isGnome) {
                return;
            }
            if (entry.owner != null && !entry.owner.equals(sender)) {
                return;
            }
            inhibits.remove(cookie);
            updateScreenInhibited();
        }

        private boolean isGnomeInhibited(int flags) {
            if (flags == 0) {
                return false;
            }
            for (InhibitEntry entry : inhibits.values()) {
                if (entry.isGnome && (entry.gnomeFlags & flags) != 0) {
                    return true;
                }
            }
            return false;
        }

        private void removeGnomeInhibits() {
            boolean removed = false;
            Iterator<InhibitEntry> it = inhibits.values().iterator();
            while (it.hasNext()) {
                if (it.next().isGnome) {
                    it.remove();
                    removed = true;
                }
            }
            if (removed) {
                updateScreenInhibited();
            }
        }

        private void removeOwner(String owner) {
            boolean removed = false;
            Iterator<InhibitEntry> it = inhibits.values().iterator();
            while (it.hasNext()) {
                if (owner.equals(it.next().owner)) {
                    it.remove();
                    removed = true;
                }
            }
            if (removed) {
                updateScreenInhibited();
            }
        }

        private void updateScreenInhibited() {
            boolean inhibited = false;
            for (InhibitEntry entry : inhibits.values()) {
                if (entry.keepsScreenOn()) {
                    inhibited = true;
                    break;
                }
            }
            if (inhibited != lastScreenInhibited) {
                lastScreenInhibited = inhibited;
                listener.onSleepInhibitedChanged(inhibited);
            }
        }
    }
}
