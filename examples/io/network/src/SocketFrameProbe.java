// Theory: knowledge/05-io/network.md; knowledge/05-io/bytes.md
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;

public final class SocketFrameProbe {
    private static final int MAX = 64, GUARD = 5000, SHORT = 100;
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static String stage = "startup";

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    private static final class InvalidLengthException extends IOException {
        private static final long serialVersionUID = 1L;
        final int length;
        final String reason;
        InvalidLengthException(int length) {
            super("invalid frame length: " + length);
            this.length = length;
            this.reason = length < 0 ? "negative" : "oversize";
        }
    }

    @FunctionalInterface
    private interface Action { void run() throws IOException; }

    private static <T extends IOException> T expect(Class<T> type, Action action) throws IOException {
        try { action.run(); }
        catch (IOException ex) {
            if (ex.getClass() != type || ex.getSuppressed().length != 0) throw ex;
            return type.cast(ex);
        }
        throw new IllegalStateException("missing " + type.getSimpleName());
    }

    // I06: finite exact-read loop, first-byte EOF separate from truncated frame.
    private static void readExact(InputStream in, byte[] target, int offset, int length) throws IOException {
        while (length > 0) {
            int n = in.read(target, offset, length);
            if (n == -1) throw new EOFException("truncated frame");
            if (n <= 0 || n > length) throw new IOException("invalid read progress");
            offset += n;
            length -= n;
        }
    }

    private static Optional<byte[]> readFrame(InputStream in) throws IOException {
        int first = in.read();
        if (first == -1) return Optional.empty();
        check(first >= 0 && first <= 255, "single-byte contract");
        byte[] header = new byte[4];
        header[0] = (byte) first;
        readExact(in, header, 1, 3);
        int length = ByteBuffer.wrap(header).getInt();
        if (length < 0 || length > MAX) throw new InvalidLengthException(length);
        byte[] body = new byte[length];
        readExact(in, body, 0, length);
        return Optional.of(body);
    }

    private static String decode(byte[] body) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString();
    }

    private static byte[] header(int length) { return ByteBuffer.allocate(4).putInt(length).array(); }
    private static byte[] wire(byte[] body) {
        check(body.length <= MAX, "outgoing length");
        return ByteBuffer.allocate(4 + body.length).putInt(body.length).put(body).array();
    }
    private static byte[] utf8(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static byte[] payload(Optional<byte[]> frame, byte[] expected) {
        check(frame.isPresent(), "expected present frame");
        byte[] actual = frame.orElseThrow();
        check(Arrays.equals(actual, expected), "payload bytes");
        return actual;
    }
    private static String hex(byte[] b) { return b.length == 0 ? "-" : HEX.formatHex(b); }
    private static String flags(boolean... values) {
        List<String> result = new ArrayList<>();
        for (boolean value : values) result.add(Boolean.toString(value));
        return String.join(",", result);
    }
    private static void send(OutputStream out, byte[] body) throws IOException {
        out.write(wire(body)); out.flush();
    }
    private static int bind(ServerSocket listener, InetAddress loopback) throws IOException {
        listener.bind(new InetSocketAddress(loopback, 0));
        int port = listener.getLocalPort();
        check(listener.isBound() && !listener.isClosed() && port > 0 && listener.getInetAddress().equals(loopback), "loopback bind");
        return port;
    }
    private static boolean endpoints(ServerSocket listener, Socket client, Socket server, InetAddress loopback) {
        return client.isConnected() && server.isConnected() && !client.isClosed() && !server.isClosed()
                && server.getLocalPort() == listener.getLocalPort() && client.getPort() == listener.getLocalPort()
                && client.getLocalAddress().equals(loopback) && server.getLocalAddress().equals(loopback)
                && client.getLocalSocketAddress().equals(server.getRemoteSocketAddress())
                && server.getLocalSocketAddress().equals(client.getRemoteSocketAddress());
    }
    private static String c01(InetAddress loopback) throws IOException {
        ServerSocket listener = new ServerSocket(); Socket client; Socket accepted;
        String result;
        try (listener; Socket peer = new Socket()) {
            client = peer;
            stage = "C01 bind"; int port = bind(listener, loopback);
            listener.setSoTimeout(GUARD); client.setSoTimeout(GUARD);
            stage = "C01 connect"; client.connect(new InetSocketAddress(loopback, port), GUARD);
            stage = "C01 accept";
            try (Socket server = listener.accept()) {
                accepted = server; server.setSoTimeout(GUARD);
                boolean ep = endpoints(listener, client, server, loopback); check(ep, "C01 endpoints");
                stage = "C01 frames";
                OutputStream out = client.getOutputStream(); InputStream in = server.getInputStream();
                send(out, utf8("\u00E9")); send(out, new byte[0]);
                byte[] first = payload(readFrame(in), new byte[]{(byte) 0xC3, (byte) 0xA9});
                Optional<byte[]> empty = readFrame(in); byte[] second = payload(empty, new byte[0]);
                boolean text = decode(first).equals("\u00E9") && decode(second).isEmpty();
                check(text && !client.isOutputShutdown(), "C01 text before FIN");
                stage = "C01 half-close"; client.shutdownOutput(); check(client.isOutputShutdown(), "client half-close");
                boolean serverEof = readFrame(in).isEmpty(); check(serverEof, "server EOF");
                try { out.write(67); throw new IllegalStateException("write after shutdown succeeded"); }
                catch (IOException ex) { if (ex.getSuppressed().length != 0) throw ex; }
                send(server.getOutputStream(), utf8("67"));
                byte[] response = payload(readFrame(client.getInputStream()), new byte[]{54, 55});
                check(decode(response).equals("67"), "response text");
                server.shutdownOutput(); check(server.isOutputShutdown(), "server half-close");
                boolean clientEof = readFrame(client.getInputStream()).isEmpty(); check(clientEof, "client EOF");
                stage = "C01 stream close"; in.close();
                boolean streamClosed = server.isClosed(), listenerOpen = !listener.isClosed();
                check(streamClosed && listenerOpen && !client.isClosed(), "stream ownership");
                result = "C01 endpoints=" + ep + " frames=" + hex(first) + "," + hex(second) + " emptyPresent=" + empty.isPresent()
                        + " text=" + text + " serverEof=" + serverEof + " response=" + hex(response) + " clientEof=" + clientEof
                        + " afterShutdown=IOException streamClosed=" + streamClosed + " listenerOpen=" + listenerOpen;
            }
        }
        check(listener.isClosed() && client.isClosed() && accepted.isClosed() && client.isConnected(), "C01 closed flags");
        return result + " closed=" + flags(listener.isClosed(), client.isClosed(), accepted.isClosed()) + " clientConnected=" + client.isConnected();
    }

    private record ReadCall(boolean single, int requested, int returned) { }
    private static final class CappedInput extends InputStream {
        final byte[] data; final int cap; final List<ReadCall> calls = new ArrayList<>(); int pos;
        CappedInput(byte[] data, int cap) { check(cap > 0, "cap"); this.data = data.clone(); this.cap = cap; }
        private int record(boolean single, int requested, int n) {
            calls.add(new ReadCall(single, requested, n));
            check(calls.size() <= data.length + 1, "finite input call budget");
            return n;
        }
        @Override public int read() {
            if (pos == data.length) { record(true, 1, -1); return -1; }
            int value = Byte.toUnsignedInt(data[pos++]); record(true, 1, 1); return value;
        }
        @Override public int read(byte[] b, int off, int len) {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return record(false, len, 0);
            if (pos == data.length) return record(false, len, -1);
            int n = Math.min(len, Math.min(cap, data.length - pos));
            System.arraycopy(data, pos, b, off, n); pos += n;
            return record(false, len, n);
        }
        void verifyCounts() {
            int sum = 0;
            for (ReadCall call : calls) {
                int n = call.returned(), req = call.requested();
                check(req >= 0 && n >= -1 && n <= req && (call.single() ? req == 1 : n <= cap), "actual count bounds");
                if (n > 0) sum += n;
            }
            check(sum == pos && calls.size() <= data.length + 1, "actual consumption ledger");
        }
    }
    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }
    private static String c03() throws IOException {
        stage = "C03 controlled framing";
        byte[][] expected = {new byte[]{(byte) 0xC3, (byte) 0xA9}, new byte[0], new byte[]{(byte) 0xF0, (byte) 0x9F, (byte) 0x98, (byte) 0x80}};
        String[] texts = {"\u00E9", "", "\uD83D\uDE00"}; int[] boundaries = {6, 10, 18}, points = {1, 0, 1};
        byte[] data = concat(wire(expected[0]), wire(expected[1]), wire(expected[2])); check(data.length == 18, "wire size");
        List<String> consumed = new ArrayList<>(), eof = new ArrayList<>();
        for (int cap : new int[]{1, 2, data.length}) {
            try (CappedInput in = new CappedInput(data, cap)) {
                for (int i = 0; i < expected.length; i++) {
                    byte[] actual = payload(readFrame(in), expected[i]); String text = decode(actual);
                    check(text.equals(texts[i]) && text.codePointCount(0, text.length()) == points[i] && in.pos == boundaries[i], "frame boundary/text");
                    in.verifyCounts();
                }
                boolean clean = readFrame(in).isEmpty(); check(clean && in.pos == 18, "controlled EOF"); in.verifyCounts();
                consumed.add(Integer.toString(in.pos)); eof.add(Boolean.toString(clean));
                check(in.calls.stream().anyMatch(ReadCall::single) && in.calls.stream().anyMatch(c -> !c.single() && c.returned() > 0), "both read modes");
            }
        }
        byte[] bad = {(byte) 0xC3};
        try (CappedInput in = new CappedInput(wire(bad), 1)) {
            byte[] actual = payload(readFrame(in), bad); check(in.pos == 5, "malformed payload framing"); in.verifyCounts();
            expect(MalformedInputException.class, () -> decode(actual));
        }
        return "C03 caps=1,2,all frames=C3A9,-,F09F9880 lengths=2,0,4 points=1,0,1 text=true consumed="
                + String.join(",", consumed) + " eof=" + String.join(",", eof) + " malformed=MalformedInputException";
    }
    private static String controlledNegatives() throws IOException {
        stage = "C04 controlled negatives";
        boolean clean;
        try (CappedInput in = new CappedInput(new byte[0], 2)) {
            clean = readFrame(in).isEmpty(); check(clean && in.pos == 0, "clean EOF"); in.verifyCounts();
        }
        List<String> errors = new ArrayList<>(), consumed = new ArrayList<>(), lengths = new ArrayList<>(), invalidCounts = new ArrayList<>();
        byte[][] truncated = {{0}, {0, 0}, {0, 0, 0}, {0, 0, 0, 3, 67, 68}};
        for (byte[] data : truncated) {
            try (CappedInput in = new CappedInput(data, 2)) {
                EOFException ex = expect(EOFException.class, () -> readFrame(in));
                check(in.pos == data.length, "truncated consumption"); in.verifyCounts();
                errors.add(ex.getClass().getSimpleName()); consumed.add(Integer.toString(in.pos));
            }
        }
        for (int length : new int[]{-1, 65, Integer.MAX_VALUE}) {
            try (CappedInput in = new CappedInput(concat(header(length), new byte[]{67}), 2)) {
                InvalidLengthException ex = expect(InvalidLengthException.class, () -> readFrame(in));
                check(ex.length == length && ex.reason.equals(length < 0 ? "negative" : "oversize") && in.pos == 4, "invalid header before body");
                in.verifyCounts(); lengths.add(Integer.toString(ex.length)); invalidCounts.add(Integer.toString(in.pos));
                check(in.read() == 67 && in.pos == 5, "untouched sentinel"); in.verifyCounts();
            }
        }
        return "C04 cleanEof=" + clean + " truncated=" + String.join(",", errors) + " consumed=" + String.join(",", consumed)
                + " invalid=" + String.join(",", lengths) + " invalidConsumed=" + String.join(",", invalidCounts) + " sentinel=true";
    }
    private record Recovery(String c02, String c04) { }
    private static Recovery c02AndC04(InetAddress loopback, String negatives) throws IOException {
        stage = "C02 listener"; ServerSocket listener = new ServerSocket(); Socket client = null, accepted = null;
        String result = null;
        boolean deliberatelySent = false;
        try (listener) {
            stage = "C02 bind"; int port = bind(listener, loopback); listener.setSoTimeout(SHORT);
            stage = "C02 accept timeout";
            SocketTimeoutException acceptTimeout = expect(SocketTimeoutException.class, () -> {
                try (Socket unexpected = listener.accept()) { throw new IllegalStateException("unexpected accept: " + unexpected.isConnected()); }
            });
            boolean acceptOpen = !listener.isClosed(); check(acceptOpen, "listener after timeout"); listener.setSoTimeout(GUARD);
            try (Socket peer = new Socket()) {
                client = peer; peer.setSoTimeout(GUARD);
                stage = "C02 connect"; peer.connect(new InetSocketAddress(loopback, port), GUARD);
                stage = "C02 accept recovery";
                try (Socket server = listener.accept()) {
                    accepted = server; server.setSoTimeout(SHORT);
                    check(endpoints(listener, peer, server, loopback), "C02 endpoints");
                    InputStream in = server.getInputStream();
                    stage = "C02 first byte timeout";
                    // No send or FIN has occurred in this owner thread; no partial parser state exists.
                    check(!peer.isClosed() && !peer.isOutputShutdown(), "peer before first byte");
                    SocketTimeoutException readTimeout = expect(SocketTimeoutException.class, in::read);
                    boolean readOpen = !server.isClosed(); check(readOpen && !peer.isClosed() && !peer.isOutputShutdown(), "read timeout state");
                    stage = "C02 frame recovery"; server.setSoTimeout(GUARD);
                    send(peer.getOutputStream(), utf8("67")); byte[] recovered = payload(readFrame(in), new byte[]{54, 55});
                    boolean text = decode(recovered).equals("67");
                    boolean listenerOpen = !listener.isClosed(), clientOpen = !peer.isClosed(), serverOpen = !server.isClosed();
                    check(text && listenerOpen && clientOpen && serverOpen && !peer.isOutputShutdown() && !peer.isInputShutdown()
                            && !server.isOutputShutdown() && !server.isInputShutdown(), "recovered open directions");
                    result = "C02 accept=" + acceptTimeout.getClass().getSimpleName() + " acceptOpen=" + acceptOpen
                            + " read=" + readTimeout.getClass().getSimpleName() + " readOpen=" + readOpen + " beforeFrame=true recovered=" + hex(recovered)
                            + " text=" + text + " open=" + flags(listenerOpen, clientOpen, serverOpen);
                    stage = "C04 actual invalid header";
                    peer.getOutputStream().write(header(65)); peer.getOutputStream().flush(); deliberatelySent = true;
                    readFrame(in); throw new IllegalStateException("invalid actual header accepted");
                }
            }
        } catch (InvalidLengthException ex) {
            if (!deliberatelySent || ex.length != 65 || !ex.reason.equals("oversize") || ex.getSuppressed().length != 0) throw ex;
            check(result != null && client != null && accepted != null && listener.isClosed() && client.isClosed() && accepted.isClosed(), "C04 actual cleanup");
            return new Recovery(result, negatives + " actualInvalid=" + ex.length + " suppressed=" + ex.getSuppressed().length
                    + " closed=" + flags(listener.isClosed(), client.isClosed(), accepted.isClosed()));
        }
    }
    public static void main(String[] args) throws Exception {
        try {
            check(args.length == 0, "no external arguments");
            InetAddress loopback = InetAddress.getLoopbackAddress(); check(loopback.isLoopbackAddress(), "loopback address");
            String first = c01(loopback), third = c03(), negatives = controlledNegatives();
            Recovery rest = c02AndC04(loopback, negatives);
            String output = String.join("\n", first, rest.c02(), third, rest.c04()) + "\n";
            check(StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
            System.out.writeBytes(output.getBytes(StandardCharsets.US_ASCII)); check(!System.out.checkError(), "stdout error");
        } catch (Exception ex) { throw new IOException("IO-NET failed at " + stage, ex); }
    }
}
