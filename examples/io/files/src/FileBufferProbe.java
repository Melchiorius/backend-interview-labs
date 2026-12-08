// Theory: knowledge/05-io/files.md
import java.io.IOException;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

public final class FileBufferProbe {
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final int LIMIT = 32;
    private static final String[] NAMES = {"data.bin", "copy.bin", "moved.bin", "text.txt", "bad.bin", "channel.bin", "failure.bin"};

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @FunctionalInterface
    private interface Action { void run() throws Exception; }

    private static void expect(Class<? extends Exception> type, Action action) throws Exception {
        try { action.run(); }
        catch (Exception ex) {
            if (ex.getClass() != type) throw ex;
            return;
        }
        throw new IllegalStateException("missing " + type.getSimpleName());
    }

    private static void expectIo(Action action) throws Exception {
        try { action.run(); }
        catch (IOException expected) { return; }
        throw new IllegalStateException("missing IOException");
    }

    private static List<String> names(Path dir) throws IOException {
        try (var entries = Files.list(dir)) {
            return entries.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private static String bytes(Path path, byte... expected) throws IOException {
        check(Files.size(path) == expected.length, "file size");
        byte[] actual = Files.readAllBytes(path); // only our known tiny files
        check(Arrays.equals(actual, expected), "file bytes");
        return HEX.formatHex(actual);
    }

    private static final class OwnedChild implements AutoCloseable {
        final Path path;
        OwnedChild(Path work) throws IOException { path = Files.createTempDirectory(work, "probe-"); }
        @Override public void close() throws IOException {
            IOException error = null;
            for (int i = NAMES.length - 1; i >= 0; i--) {
                try { Files.deleteIfExists(path.resolve(NAMES[i])); }
                catch (IOException ex) {
                    if (error == null) error = ex; else error.addSuppressed(ex);
                }
            }
            try {
                Files.delete(path); // unexpected entries fail; never recursive
                check(Files.notExists(path, LinkOption.NOFOLLOW_LINKS), "child still exists");
            } catch (IOException ex) {
                if (error == null) error = ex; else error.addSuppressed(ex);
            }
            if (error != null) throw error;
        }
    }

    private static final class IntentionalFailure extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private static String c01(Path dir) throws Exception {
        Path data = dir.resolve("data.bin");
        Files.write(data, new byte[]{67, 68}, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        expectIo(() -> Files.write(data, new byte[]{99}, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE));
        bytes(data, (byte) 67, (byte) 68);
        boolean path = dir.resolve("unused/../data.bin").normalize().equals(data)
                && dir.relativize(data).equals(Path.of("data.bin"));
        boolean same = Files.isSameFile(data, data.toRealPath());
        BasicFileAttributes attrs = Files.readAttributes(data, BasicFileAttributes.class);
        List<String> listed = names(dir);
        check(path && same && attrs.isRegularFile() && attrs.size() == 2 && listed.equals(List.of("data.bin")), "path/attributes/list");
        Path copy = Files.copy(data, dir.resolve("copy.bin"));
        String copied = bytes(copy, (byte) 67, (byte) 68);
        Path moved = Files.move(copy, dir.resolve("moved.bin"));
        String movedHex = bytes(moved, (byte) 67, (byte) 68);
        boolean absent = Files.notExists(copy), first = Files.deleteIfExists(moved), second = Files.deleteIfExists(moved);
        check(absent && first && !second && Files.notExists(moved), "move/delete");
        return "C01 path=" + path + " same=" + same + " regular=" + attrs.isRegularFile() + " size=" + attrs.size()
                + " names=" + String.join(",", listed) + " duplicate=refused copy=" + copied + " move=" + movedHex
                + " oldAbsent=" + absent + " delete=" + first + "," + second;
    }

    private static String c02(Path dir) throws Exception {
        Path text = dir.resolve("text.txt");
        Files.writeString(text, "\u00E9", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        String first = bytes(text, (byte) 0xC3, (byte) 0xA9);
        boolean defaultRead = Files.readString(text).equals("\u00E9");
        Files.writeString(text, "A", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        String second = bytes(text, (byte) 0xC3, (byte) 0xA9, (byte) 65);
        defaultRead &= Files.readString(text).equals("\u00E9A");
        Files.writeString(text, "67");
        String third = bytes(text, (byte) 54, (byte) 55);
        defaultRead &= Files.readString(text).equals("67");
        check(defaultRead, "default UTF8 reads");
        Path bad = dir.resolve("bad.bin");
        Files.write(bad, new byte[]{(byte) 0xC3}, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        bytes(bad, (byte) 0xC3);
        expectIo(() -> Files.readString(bad, StandardCharsets.UTF_8));
        return "C02 bytes=" + first + "," + second + "," + third + " defaultRead=" + defaultRead + " malformed=IOException";
    }

    private static String state(Buffer b, int p, int l) {
        check(b.position() == p && b.limit() == l, "buffer position/limit");
        return b.position() + "/" + b.limit();
    }

    private static String c03() throws Exception {
        ByteBuffer b = ByteBuffer.allocate(6);
        List<String> ledger = new ArrayList<>();
        b.put(new byte[]{67, 68, 69}); ledger.add(state(b, 3, 6));
        b.flip(); ledger.add(state(b, 0, 3));
        check(b.get() == 67, "first byte"); ledger.add(state(b, 1, 3));
        b.compact(); ledger.add(state(b, 2, 6));
        b.put((byte) 70); ledger.add(state(b, 3, 6));
        b.flip(); ledger.add(state(b, 0, 3));
        byte[] remaining = new byte[3]; b.duplicate().get(remaining);
        check(Arrays.equals(remaining, new byte[]{68, 69, 70}), "compact bytes");
        b.mark(); check(b.get() == 68, "marked get"); b.reset(); state(b, 0, 3);
        boolean absolute = b.get(1) == 69 && b.position() == 0;
        check(absolute, "absolute get");
        expect(IndexOutOfBoundsException.class, () -> b.get(3));
        ByteBuffer tiny = ByteBuffer.allocate(1); tiny.put((byte) 67);
        expect(BufferOverflowException.class, () -> tiny.put((byte) 68));
        tiny.flip(); check(tiny.get() == 67, "tiny positive control");
        expect(BufferUnderflowException.class, tiny::get);
        b.position(2).mark(); b.rewind(); state(b, 0, 3);
        expect(InvalidMarkException.class, b::reset);
        boolean rewind = b.get(0) == 68 && b.get(1) == 69 && b.get(2) == 70;
        b.mark(); b.clear(); state(b, 0, 6); expect(InvalidMarkException.class, b::reset);
        boolean retains = b.get(0) == 68 && b.get(1) == 69 && b.get(2) == 70;
        check(rewind && retains, "rewind/clear retain data");
        return "C03 ledger=" + String.join(",", ledger) + " remaining=" + HEX.formatHex(remaining)
                + " mark=true absolute=" + absolute + " errors=underflow,overflow,index,mark clearRetains=" + retains + " rewind=" + rewind;
    }

    private static String tuple(ByteBuffer b, int cap, int pos, int lim, int offset) {
        check(b.capacity() == cap && b.hasArray() && b.arrayOffset() == offset, "array view");
        return b.capacity() + "/" + state(b, pos, lim) + "/" + b.arrayOffset();
    }

    private static String c04() throws Exception {
        byte[] a = {10, 67, 68, 30, 40};
        ByteBuffer wrapped = ByteBuffer.wrap(a, 1, 2);
        ByteBuffer slice = wrapped.slice(), duplicate = wrapped.duplicate(), ro = wrapped.asReadOnlyBuffer();
        String w = tuple(wrapped, 5, 1, 3, 0), s = tuple(slice, 2, 0, 2, 1);
        slice.put(0, (byte) 69);
        check(a[1] == 69 && wrapped.get(1) == 69 && ro.get(1) == 69 && duplicate.get(1) == 69, "shared alias");
        check(ro.isReadOnly() && !ro.hasArray(), "read-only array access");
        expect(ReadOnlyBufferException.class, () -> ro.put(1, (byte) 1));
        check(duplicate.get() == 69 && ro.position() == 1 && wrapped.position() == 1, "duplicate cursor");
        check(ro.get() == 69 && ro.get() == 68, "read-only reads");
        boolean independent = duplicate.position() == 2 && ro.position() == 3 && wrapped.position() == 1 && slice.position() == 0;
        check(independent && a[1] == 69, "independent positions");
        ByteBuffer order = ByteBuffer.wrap(new byte[]{1, 2, 3, 4});
        int big = order.getInt(0); order.order(ByteOrder.LITTLE_ENDIAN); int little = order.getInt(0);
        IntBuffer typed = order.asIntBuffer();
        ByteBuffer d = order.duplicate(), sl = order.slice(), rd = order.asReadOnlyBuffer();
        check(big == 0x01020304 && little == 0x04030201 && order.position() == 0, "byte order");
        check(d.order() == ByteOrder.BIG_ENDIAN && sl.order() == ByteOrder.BIG_ENDIAN && rd.order() == ByteOrder.BIG_ENDIAN, "view orders");
        order.order(ByteOrder.BIG_ENDIAN);
        check(typed.order() == ByteOrder.LITTLE_ENDIAN && typed.get(0) == little && d.getInt(0) == big, "captured typed order");
        return "C04 wrap=" + w + " slice=" + s + " alias=" + a[1] + " readOnly=refused independent=" + independent
                + " order=" + HEX.toHexDigits(big) + "," + HEX.toHexDigits(little) + " views=" + d.order() + " typed=" + typed.order();
    }

    private static String channelState(FileChannel c, long p, long size) throws IOException {
        check(c.position() == p && c.size() == size, "file position/size");
        return c.position() + "/" + c.size();
    }

    private static String c05(Path dir) throws Exception {
        Path path = dir.resolve("channel.bin");
        FileChannel c = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.READ, StandardOpenOption.WRITE);
        int written = 0, read = 0, eof, patch; long cursor; String seek, t1, t2;
        try (c) {
            channelState(c, 0, 0);
            ByteBuffer src = ByteBuffer.wrap(new byte[]{11, 22, 33, 44});
            for (int i = 0; src.hasRemaining(); i++) {
                check(i < LIMIT, "write iteration limit");
                int p = src.position(), n = c.write(src);
                check(n > 0 && n <= 4 - written && src.position() == p + n, "file write progress");
                written += n; channelState(c, written, written);
            }
            check(written == 4 && src.position() == 4, "write total");
            c.position(0); channelState(c, 0, 4);
            byte[] result = new byte[4]; ByteBuffer buf = ByteBuffer.allocate(2);
            for (int i = 0; read < 4; i++) {
                check(i < LIMIT, "read iteration limit");
                buf.clear().limit(Math.min(buf.capacity(), 4 - read));
                int n = c.read(buf);
                check(n > 0 && n <= 4 - read && buf.position() == n, "file read progress");
                buf.flip(); buf.get(result, read, n); read += n; channelState(c, read, 4);
            }
            check(Arrays.equals(result, new byte[]{11, 22, 33, 44}), "file read bytes");
            buf.clear(); eof = c.read(buf); check(eof == -1 && buf.position() == 0, "file EOF"); channelState(c, 4, 4);
            ByteBuffer one = ByteBuffer.wrap(new byte[]{67});
            check(c.write(one, 1) == 1 && one.position() == 1, "positional write"); channelState(c, 4, 4);
            one.clear(); check(c.read(one, 1) == 1 && one.position() == 1, "positional read");
            patch = one.get(0); check(patch == 67, "patch byte"); channelState(c, 4, 4); cursor = c.position();
            c.position(6); seek = channelState(c, 6, 4);
            c.truncate(3); t1 = channelState(c, 3, 3);
            c.truncate(8); t2 = channelState(c, 3, 3);
        }
        check(!c.isOpen(), "file channel closed"); expect(ClosedChannelException.class, () -> c.read(ByteBuffer.allocate(1)));
        String finalHex = bytes(path, (byte) 11, (byte) 67, (byte) 33);
        return "C05 write=" + written + " read=" + read + " eof=" + eof + " patch=" + patch + " cursor=" + cursor
                + " seek=" + seek + " truncate=" + t1 + "," + t2 + " final=" + finalHex + " closed=ClosedChannelException";
    }

    private static final class Source implements ReadableByteChannel {
        final byte[] data = {67, 68, 69, 70, 71}; final List<Integer> reads = new ArrayList<>();
        int pos, eof; boolean open = true;
        public int read(ByteBuffer b) throws IOException {
            if (!open) throw new ClosedChannelException();
            if (!b.hasRemaining()) return 0;
            if (pos == data.length) { eof = -1; return eof; }
            int n = Math.min(2, Math.min(b.remaining(), data.length - pos));
            b.put(data, pos, n); pos += n; reads.add(n); return n;
        }
        public boolean isOpen() { return open; }
        public void close() { open = false; }
    }

    private static final class Sink implements WritableByteChannel {
        final ByteBuffer data = ByteBuffer.allocate(8); final List<Integer> writes = new ArrayList<>();
        final boolean zero; int calls; boolean open = true;
        Sink(boolean zero) { this.zero = zero; }
        public int write(ByteBuffer b) throws IOException {
            if (!open) throw new ClosedChannelException();
            if (!b.hasRemaining()) return 0;
            calls++;
            if (zero && calls == 1) return 0;
            if (!data.hasRemaining()) throw new IOException("sink capacity");
            data.put(b.get()); writes.add(1); return 1;
        }
        public boolean isOpen() { return open; }
        public void close() { open = false; }
        byte[] snapshot() { byte[] result = new byte[data.position()]; data.duplicate().flip().get(result); return result; }
    }

    private static final class ZeroWrite extends IOException {
        private static final long serialVersionUID = 1L;
    }

    // I10: same budget/clear/flip/drain algorithm, with observed count/position checks and iteration guards.
    private static long copyBounded(ReadableByteChannel src, WritableByteChannel dst, ByteBuffer b, long maxBytes) throws IOException {
        if (maxBytes < 0 || b.capacity() == 0 || b.isReadOnly()) throw new IllegalArgumentException("invalid budget or buffer");
        long total = 0; int reads = 0, writes = 0;
        while (true) {
            check(++reads <= LIMIT, "copy read limit");
            b.clear(); long left = maxBytes - total;
            b.limit(left == 0 ? 1 : (int) Math.min(b.capacity(), left));
            int lim = b.limit(), n = src.read(b);
            check(b.limit() == lim && b.position() == Math.max(0, n) && n >= -1 && n <= lim, "read count/cursor");
            if (n == -1) return total;
            if (n == 0 || n > left) throw new IOException("read progress or budget");
            b.flip();
            while (b.hasRemaining()) {
                check(++writes <= LIMIT, "copy write limit");
                int p = b.position(), remaining = b.remaining();
                int count = dst.write(b);
                check(count >= 0 && count <= remaining && b.position() == p + count && b.limit() == n, "write count/cursor");
                if (count == 0) throw new ZeroWrite();
                total += count;
            }
        }
    }

    private static String counts(List<Integer> values) { return String.join(",", values.stream().map(String::valueOf).toList()); }

    private static String c06() throws Exception {
        Source src = new Source(), failedSrc = new Source(); Sink dst = new Sink(false), failedDst = new Sink(true);
        ByteBuffer b = ByteBuffer.allocate(3); boolean successOpen, failureOpen; byte[] actual, pending; String pendingState;
        try (src; dst) {
            check(copyBounded(src, dst, b, 8) == 5, "copy total");
            state(b, 0, 3); actual = dst.snapshot();
            check(src.reads.equals(List.of(2, 2, 1)) && dst.writes.equals(List.of(1, 1, 1, 1, 1))
                    && src.pos == 5 && src.eof == -1 && Arrays.equals(actual, src.data), "copy observations");
            successOpen = src.isOpen() && dst.isOpen(); check(successOpen, "borrowed success channels open");
        }
        try (failedSrc; failedDst) {
            expect(ZeroWrite.class, () -> copyBounded(failedSrc, failedDst, b, 8));
            pendingState = state(b, 0, 2); pending = new byte[2]; b.duplicate().get(pending);
            check(failedSrc.reads.equals(List.of(2)) && failedSrc.pos == 2 && failedSrc.eof == 0 && failedDst.calls == 1
                    && failedDst.writes.isEmpty() && failedDst.snapshot().length == 0 && Arrays.equals(pending, new byte[]{67, 68}), "pending after zero write");
            failureOpen = failedSrc.isOpen() && failedDst.isOpen(); check(failureOpen, "borrowed failure channels open");
        }
        boolean closed = !src.isOpen() && !dst.isOpen() && !failedSrc.isOpen() && !failedDst.isOpen(); check(closed, "owner close");
        return "C06 reads=" + counts(src.reads) + " writes=" + counts(dst.writes) + " eof=" + src.eof + " bytes=" + HEX.formatHex(actual)
                + " zeroWrite=refused pending=" + HEX.formatHex(pending) + " state=" + pendingState + " borrowedOpen=" + (successOpen && failureOpen) + " ownerClosed=" + closed;
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 1 || (args.length == 2 && args[1].equals("--intentional-failure")), "arguments");
        Path work = Path.of(args[0]);
        check(work.isAbsolute() && work.getFileSystem() == FileSystems.getDefault() && work.getFileSystem().provider().getScheme().equals("file")
                && Files.isDirectory(work, LinkOption.NOFOLLOW_LINKS) && names(work).isEmpty(), "owned empty default-file work directory required");
        String output;
        try (OwnedChild child = new OwnedChild(work)) {
            if (args.length == 2) {
                Path file = child.path.resolve("failure.bin");
                Files.write(file, new byte[]{67}, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                bytes(file, (byte) 67);
                throw new IntentionalFailure();
            }
            output = String.join("\n", c01(child.path), c02(child.path), c03(), c04(), c05(child.path), c06()) + "\n";
        } catch (IntentionalFailure ex) {
            if (ex.getSuppressed().length != 0) throw ex;
            check(args.length == 2 && names(work).isEmpty(), "intentional failure cleanup");
            System.err.writeBytes("INTENTIONAL_OPERATION_FAILURE_CLEANUP_OK\n".getBytes(StandardCharsets.US_ASCII));
            System.exit(67);
            return;
        }
        check(names(work).isEmpty(), "normal cleanup");
        check(StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
        System.out.writeBytes(output.getBytes(StandardCharsets.US_ASCII));
        check(!System.out.checkError(), "stdout error");
    }
}
