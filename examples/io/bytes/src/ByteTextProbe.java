// Theory: knowledge/05-io/bytes.md
import java.io.*;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

public final class ByteTextProbe {
    private static final byte[] DATA = {(byte) 0xFF, 67, 68};
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @FunctionalInterface
    private interface Action { void run() throws Exception; }

    private static String expect(Class<? extends Exception> type, Action action) throws Exception {
        try {
            action.run();
        } catch (Exception ex) {
            if (ex.getClass() != type) throw ex;
            return ex.getClass().getSimpleName();
        }
        throw new IllegalStateException("missing " + type.getSimpleName());
    }

    private static final class CappedInput extends InputStream {
        private final byte[] bytes;
        private final int cap;
        private int pos;
        private int maxBulk;
        private int bulkBytes;
        private boolean closed;

        CappedInput(byte[] bytes, int cap) {
            check(cap > 0, "positive cap");
            this.bytes = bytes.clone();
            this.cap = cap;
        }

        @Override public int read() {
            return pos == bytes.length ? -1 : Byte.toUnsignedInt(bytes[pos++]);
        }

        @Override public int read(byte[] b, int off, int len) {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            if (pos == bytes.length) return -1;
            int n = Math.min(cap, Math.min(len, bytes.length - pos));
            System.arraycopy(bytes, pos, b, off, n);
            pos += n;
            maxBulk = Math.max(maxBulk, n);
            bulkBytes += n;
            return n;
        }

        @Override public int available() { return 0; }
        @Override public long skip(long n) {
            if (n <= 0) return 0;
            int count = (int) Math.min(n, bytes.length - pos);
            pos += count;
            return count;
        }
        @Override public void close() { closed = true; }
    }

    private static final class Sink extends OutputStream {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean closed;
        @Override public void write(int b) throws IOException {
            if (closed) throw new IOException("closed sink");
            bytes.write(b);
        }
        @Override public void close() { closed = true; }
    }

    private static String c01() throws Exception {
        try (CappedInput single = new CappedInput(new byte[]{(byte) 0xFF}, 2);
             CappedInput in = new CappedInput(DATA, 2);
             ByteArrayInputStream empty = new ByteArrayInputStream(new byte[0]);
             ByteArrayOutputStream copy = new ByteArrayOutputStream();
             StringReader reader = new StringReader("\uFFFF");
             ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             StringWriter chars = new StringWriter()) {
            int ff = single.read(), end = single.read();
            check(ff == 255 && end == -1, "byte sentinel");
            byte[] buf = new byte[4];
            Arrays.fill(buf, (byte) 0x7E);
            check(in.available() == 0, "available with unread data");
            expect(NullPointerException.class, () -> in.read(null, 0, 0));
            expect(IndexOutOfBoundsException.class, () -> in.read(buf, -1, 1));
            expect(IndexOutOfBoundsException.class, () -> in.read(buf, 0, -1));
            expect(IndexOutOfBoundsException.class, () -> in.read(buf, 3, 2));
            int first = in.read(buf);
            check(first == 2 && buf[2] == 0x7E && buf[3] == 0x7E, "first prefix");
            copy.write(buf, 0, first);
            int second = in.read(buf);
            check(second == 1 && buf[1] == 67, "stale tail");
            copy.write(buf, 0, second);
            int third = in.read(buf);
            check(third == -1 && Arrays.equals(copy.toByteArray(), DATA), "copied prefix/EOF");
            int zero = in.read(buf, 0, 0), baisZero = empty.read(buf, 0, 0);
            check(zero == 0 && baisZero == -1, "zero-length EOF distinction");
            int unit = reader.read(), charEnd = reader.read();
            check(unit == 65535 && charEnd == -1, "reader sentinel");
            bytes.write(0x143);
            chars.write(0x143);
            check(Arrays.equals(bytes.toByteArray(), new byte[]{67}) && chars.toString().equals("\u0143"), "low bits");
            return "R01-C01=" + ff + "," + end + ";" + first + "," + second + "," + third
                    + ";" + HEX.formatHex(copy.toByteArray()) + ";" + zero + "," + baisZero
                    + ";" + unit + "," + charEnd + ";" + HEX.formatHex(bytes.toByteArray())
                    + "," + HEX.toHexDigits(chars.toString().charAt(0));
        }
    }

    private static String c02() throws Exception {
        try (CappedInput bounded = new CappedInput(DATA, 2);
             CappedInput ordinary = new CappedInput(DATA, 2);
             CappedInput exact = new CappedInput(DATA, 2)) {
            byte[] part = bounded.readNBytes(4);
            int end = bounded.read();
            check(Arrays.equals(part, DATA) && end == -1, "bounded read");
            long skipped = ordinary.skip(4);
            check(skipped == 3 && ordinary.read() == -1, "ordinary skip");
            String failure = expect(EOFException.class, () -> exact.skipNBytes(4));
            check(exact.pos == DATA.length && exact.read() == -1, "exact skip consumed input");
            CappedInput source = new CappedInput(DATA, 2);
            Sink sink = new Sink();
            long transferred;
            boolean sourceBefore, sinkBefore;
            try (source; sink) {
                transferred = source.transferTo(sink);
                sourceBefore = source.closed;
                sinkBefore = sink.closed;
                check(transferred == 3 && Arrays.equals(sink.bytes.toByteArray(), DATA)
                        && !sourceBefore && !sinkBefore, "transfer/ownership");
            }
            check(source.closed && sink.closed, "explicit scope close");
            byte[] alias = {67};
            ByteArrayInputStream memoryIn = new ByteArrayInputStream(alias);
            alias[0] = 68;
            memoryIn.close();
            int aliased = memoryIn.read();
            check(aliased == 68 && memoryIn.read() == -1, "BAIS alias/no-op close");
            ByteArrayOutputStream memoryOut = new ByteArrayOutputStream();
            memoryOut.write(67);
            byte[] snapshot = memoryOut.toByteArray();
            snapshot[0] = 68;
            memoryOut.close();
            int original = Byte.toUnsignedInt(memoryOut.toByteArray()[0]);
            memoryOut.write(68);
            check(original == 67 && Arrays.equals(memoryOut.toByteArray(), new byte[]{67, 68}), "BAOS snapshot/no-op close");
            return "R01-C02=" + part.length + "," + end + ";" + skipped + "," + failure
                    + ";" + transferred + ";" + sourceBefore + "," + sinkBefore + ";"
                    + source.closed + "," + sink.closed + ";" + aliased + "," + original;
        }
    }

    private static CharsetDecoder decoder() {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
    }

    private static CharsetEncoder encoder(Charset charset) {
        return charset.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
    }

    private static String c03() throws Exception {
        String text = "A\u00E9\uD83D\uDE00";
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        check(HEX.formatHex(encoded).equals("41C3A9F09F9880"), "UTF8 bytes");
        CappedInput source = new CappedInput(encoded, 1);
        StringBuilder decoded = new StringBuilder();
        try (Reader reader = new InputStreamReader(source, decoder())) {
            char[] buf = new char[2];
            for (int n; (n = reader.read(buf)) != -1; ) {
                check(n > 0 && decoded.length() + n <= text.length(), "finite char read");
                decoded.append(buf, 0, n);
            }
        }
        String result = decoded.toString();
        int units = result.length(), points = result.codePointCount(0, units);
        check(result.equals(text) && units == 4 && points == 3, "continuous decode");
        check(source.maxBulk == 1 && source.bulkBytes == encoded.length, "actual split bulk reads");
        String left = new String(new byte[]{(byte) 0xC3}, StandardCharsets.UTF_8);
        String right = new String(new byte[]{(byte) 0xA9}, StandardCharsets.UTF_8);
        check(!left.equals("\u00E9") && !right.equals("\u00E9") && !(left + right).equals("\u00E9"), "isolated chunks");
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        try (Writer writer = new OutputStreamWriter(sink, encoder(StandardCharsets.UTF_8))) {
            writer.write('\uD83D');
            writer.write('\uDE00');
        }
        String surrogateHex = HEX.formatHex(sink.toByteArray());
        check(surrogateHex.equals("F09F9880"), "continuous encode after close");
        return "R01-C03=" + HEX.formatHex(encoded) + ";" + units + "," + points
                + ";" + source.maxBulk + ";" + surrogateHex;
    }

    private static String c04() throws Exception {
        byte[] incomplete = {(byte) 0xC3};
        String replaced = new String(incomplete, StandardCharsets.UTF_8);
        check(replaced.equals("\uFFFD"), "replacement");
        String malformed = expect(MalformedInputException.class, () -> {
            try (Reader reader = new InputStreamReader(new ByteArrayInputStream(incomplete), decoder())) {
                int value = reader.read();
                if (value != -1) reader.read();
            }
        });
        String unmappable = expect(UnmappableCharacterException.class,
                () -> encoder(StandardCharsets.US_ASCII).encode(CharBuffer.wrap("\u00E9")));
        var valid = encoder(StandardCharsets.US_ASCII).encode(CharBuffer.wrap("C"));
        check(valid.remaining() == 1 && valid.get() == 67, "valid ASCII");
        return "R01-C04=" + HEX.toHexDigits(replaced.charAt(0)) + ";" + malformed + ";" + unmappable;
    }

    private static String c05() throws Exception {
        Sink sink = new Sink();
        String flushed;
        try (BufferedOutputStream out = new BufferedOutputStream(sink, 4)) {
            out.write(67);
            out.write(68);
            out.flush();
            flushed = HEX.formatHex(sink.bytes.toByteArray());
            check(flushed.equals("4344") && !sink.closed, "flush");
            out.write(69);
        }
        String finalHex = HEX.formatHex(sink.bytes.toByteArray());
        check(finalHex.equals("434445") && sink.closed, "buffered close");
        int repeated;
        try (BufferedInputStream in = new BufferedInputStream(new CappedInput(new byte[]{67, 68, 69}, 2), 4)) {
            check(in.markSupported(), "mark support");
            in.mark(4);
            int first = in.read(), second = in.read();
            in.reset();
            repeated = in.read();
            check(first == 67 && second == 68 && repeated == first, "reset within limit");
        }
        String reset;
        try (CappedInput in = new CappedInput(DATA, 2)) {
            check(!in.markSupported(), "no mark support");
            reset = expect(IOException.class, in::reset);
        }
        String a, b, c, d, end;
        try (BufferedReader lines = new BufferedReader(new StringReader("A\r\n\nB\rC"))) {
            a = lines.readLine(); b = lines.readLine(); c = lines.readLine(); d = lines.readLine(); end = lines.readLine();
            check("A".equals(a) && "".equals(b) && "B".equals(c) && "C".equals(d) && end == null, "line boundaries");
        }
        Writer failing = new Writer() {
            @Override public void write(char[] buf, int off, int len) throws IOException { throw new IOException("deliberate"); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        boolean error, validError;
        StringWriter valid = new StringWriter();
        try (PrintWriter bad = new PrintWriter(failing); PrintWriter good = new PrintWriter(valid)) {
            bad.print("C"); good.print("C");
            error = bad.checkError(); validError = good.checkError();
            check(error && !validError && valid.toString().equals("C"), "print error flags");
        }
        return "R01-C05=" + flushed + "," + finalHex + ";" + sink.closed + ";" + repeated
                + ";" + reset + ";" + a + "|\"" + b + "\"|" + c + "|" + d + "|" + end
                + ";" + error + "," + validError;
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 0, "no external input");
        String output = String.join("\n", c01(), c02(), c03(), c04(), c05()) + "\n";
        check(StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
        System.out.writeBytes(output.getBytes(StandardCharsets.US_ASCII));
        check(!System.out.checkError(), "stdout error");
    }
}
