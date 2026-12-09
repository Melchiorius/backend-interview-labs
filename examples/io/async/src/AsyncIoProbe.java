// Theory: knowledge/05-io/async.md
import java.io.IOException;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static java.nio.channels.SelectionKey.*;

public final class AsyncIoProbe {
    private static final byte[] SENT = {67, 68, 69}, REPLY = {70, 71};
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final long EIGHT = TimeUnit.SECONDS.toNanos(8);
    private static String stage = "startup";
    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what);
    }
    private static final class Budget {
        final long start = System.nanoTime(); int selections, operations;
        long remaining() {
            long left = EIGHT - (System.nanoTime() - start);
            check(left > 0, "phase budget exhausted"); return left;
        }
        void io() { remaining(); check(++operations <= 1024, "I/O budget exhausted"); }
        void selection() { remaining(); check(++selections <= 1024, "selection budget exhausted"); }
        long millis() { return (remaining() + 999_999) / 1_000_000; }
        <T> T get(Future<T> future) throws Exception {
            T result = future.get(remaining(), TimeUnit.NANOSECONDS); remaining(); return result;
        }
    }
    @FunctionalInterface private interface Action { void run() throws Throwable; }
    private static <T extends Throwable> String expect(Class<T> type, Action action) throws Throwable {
        try { action.run(); } catch (Throwable ex) {
            if (ex.getClass() != type || ex.getSuppressed().length != 0) throw ex;
            return ex.getClass().getSimpleName();
        }
        throw new IllegalStateException("missing " + type.getSimpleName());
    }
    private static final class Failures {
        Throwable primary; boolean interrupted;
        void add(Throwable ex) {
            if (ex instanceof InterruptedException) interrupted = true;
            if (primary == null) primary = ex; else if (primary != ex) primary.addSuppressed(ex);
        }
        void attempt(Action action) { try { action.run(); } catch (Throwable ex) { add(ex); } }
        void clearInterrupt() { if (Thread.interrupted()) add(new InterruptedException("interrupted during cleanup")); }
        void finish() throws Throwable { clearInterrupt(); if (interrupted) Thread.currentThread().interrupt(); if (primary != null) throw primary; }
    }
    private static String flags(boolean... values) {
        StringJoiner s = new StringJoiner(","); for (boolean v : values) s.add(Boolean.toString(v)); return s.toString();
    }
    private static InetSocketAddress endpoint(SocketAddress actual, InetAddress loopback) {
        check(actual instanceof InetSocketAddress, "endpoint type"); InetSocketAddress a = (InetSocketAddress) actual;
        check(!a.isUnresolved() && a.getAddress().equals(loopback) && a.getAddress().isLoopbackAddress() && a.getPort() > 0, "owned loopback endpoint"); return a;
    }
    private static boolean endpoints(InetSocketAddress listener, SocketAddress cl, SocketAddress cr, SocketAddress sl, SocketAddress sr, InetAddress loopback) {
        return endpoint(cl, loopback).equals(endpoint(sr, loopback)) && endpoint(cr, loopback).equals(listener) && endpoint(sl, loopback).equals(listener);
    }
    private static int delta(ByteBuffer b, int before, int limit, int n, boolean read) {
        check(b.limit() == limit && n >= (read ? -1 : 0) && n <= limit - before && b.position() == before + Math.max(n, 0), "count/position delta"); return Math.max(n, 0);
    }
    private static byte[] received(ByteBuffer b, byte[] expected) {
        check(b.position() == expected.length, "exact receive length"); byte[] actual = new byte[b.position()]; b.duplicate().flip().get(actual);
        check(Arrays.equals(actual, expected), "exact receive bytes"); return actual;
    }
    private static final class Peer {
        final SocketChannel channel; final ByteBuffer input, output; final byte[] expected;
        SelectionKey key; int written, read; boolean eof, writeEnabled, drained, readRemoved; byte[] actual;
        Peer(SocketChannel channel, boolean client) {
            this.channel = channel; expected = client ? REPLY : SENT; input = ByteBuffer.allocate(expected.length + 1);
            output = ByteBuffer.wrap((client ? SENT : REPLY).clone());
        }
        void interest(int ops) { key.interestOps(ops); check(key.interestOps() == ops && key.attachment() == this && key.isValid(), "interest transition"); }
        void enableWrite() { check(output.hasRemaining() && !writeEnabled, "pending write"); interest(OP_WRITE); writeEnabled = true; }
        void write(Budget b, boolean client) throws IOException {
            check(channel.isConnected() && writeEnabled && !drained && output.hasRemaining() && key.interestOps() == OP_WRITE, "write state");
            b.io(); int p = output.position(), lim = output.limit(), n = channel.write(output); b.remaining(); written += delta(output, p, lim, n, false);
            if (n == 0) return;
            if (!output.hasRemaining()) {
                interest(0); drained = true; b.io(); channel.shutdownOutput(); b.remaining(); check(channel.socket().isOutputShutdown(), "output shutdown");
                if (client) interest(OP_READ);
            } else check(key.interestOps() == OP_WRITE, "partial write interest");
        }
        void read(Budget b, boolean client) throws IOException {
            check(channel.isConnected() && !eof && input.hasRemaining() && key.interestOps() == OP_READ, "read state");
            b.io(); int p = input.position(), lim = input.limit(), n = channel.read(input); b.remaining(); read += delta(input, p, lim, n, true);
            check(read <= expected.length, "extra byte");
            if (n == -1) { actual = received(input, expected); eof = true; interest(0); readRemoved = true; if (!client) enableWrite(); }
        }
        boolean complete() { return eof && drained && writeEnabled && readRemoved && key.isValid() && key.interestOps() == 0 && key.attachment() == this; }
    }
    private static boolean ready(SelectionKey k, int bit) { return k.isValid() && (k.readyOps() & bit) != 0 && (k.interestOps() & bit) != 0; }
    private static String selectorExchange(InetAddress loopback) throws Throwable {
        Selector selector = null; ServerSocketChannel listener = null; SocketChannel client = null, accepted = null;
        Failures f = new Failures(); String result = null;
        try {
            stage = "C01 registration"; Budget b = new Budget(); selector = Selector.open(); listener = ServerSocketChannel.open(); client = SocketChannel.open();
            listener.bind(new InetSocketAddress(loopback, 0)); InetSocketAddress address = endpoint(listener.getLocalAddress(), loopback);
            Selector sel = selector; ServerSocketChannel ls = listener;
            check(ls.isBlocking(), "blocking listener"); String blocking = expect(IllegalBlockingModeException.class, () -> ls.register(sel, OP_ACCEPT));
            check(!ls.isRegistered() && ls.keyFor(sel) == null && sel.keys().isEmpty(), "blocking registration corruption");
            ls.configureBlocking(false); String invalid = expect(IllegalArgumentException.class, () -> ls.register(sel, OP_WRITE));
            check(!ls.isRegistered() && ls.keyFor(sel) == null && sel.keys().isEmpty(), "invalid registration corruption");
            Object first = new Object(), token = new Object(); SelectionKey lk = ls.register(sel, OP_ACCEPT, first);
            check(lk.isValid() && lk.attachment() == first && lk.interestOps() == OP_ACCEPT, "first registration");
            SelectionKey same = ls.register(sel, OP_ACCEPT, token); boolean sameKey = same == lk;
            boolean attachment = lk.attachment() == token; check(sameKey && attachment && lk.isValid() && lk.interestOps() == OP_ACCEPT && sel.keys().equals(Set.of(lk)), "re-registration");
            b.io(); accepted = ls.accept(); b.remaining(); check(accepted == null, "unexpected accept before connect"); boolean acceptNull = accepted == null;
            stage = "C01 readiness exchange"; client.configureBlocking(false); Peer cp = new Peer(client, true), sp = null;
            b.io(); boolean connected = client.connect(address); b.remaining();
            cp.key = client.register(sel, connected ? 0 : OP_CONNECT, cp); check(cp.key.attachment() == cp && cp.key.interestOps() == (connected ? 0 : OP_CONNECT), "client registration");
            if (connected) { check(client.isConnected(), "immediate connect"); cp.enableWrite(); } else check(client.isConnectionPending(), "pending connect");
            boolean childBlocking = false, removed = true; int dispatched = 0;
            while (sp == null || !cp.complete() || !sp.complete()) {
                b.selection(); sel.select(b.millis()); b.remaining();
                Iterator<SelectionKey> it = sel.selectedKeys().iterator();
                while (it.hasNext()) {
                    SelectionKey k = it.next(); it.remove(); dispatched++; removed &= !sel.selectedKeys().contains(k); check(removed, "selected key not removed");
                    if (!k.isValid()) continue;
                    if (k == lk) {
                        check(k.attachment() == token, "listener attachment");
                        if (ready(k, OP_ACCEPT)) {
                            check(sp == null, "duplicate accept"); b.io(); accepted = ls.accept(); b.remaining();
                            if (accepted != null) {
                                childBlocking = accepted.isBlocking(); check(childBlocking, "initial child blocking"); accepted.configureBlocking(false);
                                sp = new Peer(accepted, false); sp.key = accepted.register(sel, OP_READ, sp);
                                check(sp.key.attachment() == sp && sp.key.interestOps() == OP_READ && sp.key.isValid(), "accepted registration");
                                lk.interestOps(0); check(lk.interestOps() == 0 && lk.isValid(), "accept interest removed");
                            }
                        }
                    } else {
                        boolean isClient = k == cp.key; Peer peer = isClient ? cp : sp;
                        check(peer != null && k == peer.key && k.attachment() == peer && k.channel() == peer.channel, "peer dispatch identity");
                        if (ready(k, OP_CONNECT)) {
                            check(isClient && !connected && client.isConnectionPending(), "connect state"); b.io(); connected = client.finishConnect(); b.remaining();
                            if (connected) { check(client.isConnected(), "finish connect"); cp.enableWrite(); }
                            else check(client.isConnectionPending() && k.interestOps() == OP_CONNECT, "still pending");
                        } else if (ready(k, OP_WRITE)) peer.write(b, isClient);
                        else if (ready(k, OP_READ)) peer.read(b, isClient);
                        // Each state watches at most one bit. New interests require a fresh selection.
                    }
                    b.remaining();
                }
            }
            check(sp != null && accepted != null && connected && client.isConnected() && accepted.isConnected(), "connected peers");
            boolean ep = endpoints(address, client.getLocalAddress(), client.getRemoteAddress(), accepted.getLocalAddress(), accepted.getRemoteAddress(), loopback);
            boolean interests = cp.complete() && sp.complete() && lk.isValid() && lk.interestOps() == 0 && lk.attachment() == token;
            check(ep && interests && removed && dispatched > 0 && cp.written == 3 && sp.read == 3 && sp.written == 2 && cp.read == 2 && sel.keys().equals(Set.of(lk, cp.key, sp.key)), "readiness final predicates");
            check(ls.isOpen() && client.isOpen() && accepted.isOpen(), "C01 owners open"); b.remaining();
            String c01 = "C01 blocking=" + blocking + " invalid=" + invalid + " acceptNull=" + acceptNull + " sameKey=" + sameKey + " attachment=" + attachment
                    + " connected=" + client.isConnected() + " childBlocking=" + childBlocking + " endpoints=" + ep + " sent=" + HEX.formatHex(sp.actual) + " reply=" + HEX.formatHex(cp.actual)
                    + " totals=" + cp.written + "/" + sp.read + "," + sp.written + "/" + cp.read + " eof=" + flags(sp.eof, cp.eof) + " delta=true interests=" + interests + " removed=" + removed;
            stage = "C02 selector lifecycle"; b = new Budget(); SelectionKey old = sp.key;
            check(old.isValid() && sel.keys().contains(old), "existing key"); String remove = expect(UnsupportedOperationException.class, () -> sel.keys().remove(old));
            check(old.isValid() && sel.keys().contains(old), "key removal corrupted registration"); old.cancel(); boolean cancelled = !old.isValid() && accepted.isOpen(); check(cancelled, "cancel state");
            b.selection(); sel.selectNow(); b.remaining(); boolean dereg = !sel.keys().contains(old) && !sel.selectedKeys().contains(old) && accepted.keyFor(sel) == null && !accepted.isRegistered(); check(dereg, "deregistration");
            Object freshToken = new Object(); SelectionKey fresh = accepted.register(sel, 0, freshToken);
            boolean freshKey = fresh != old && fresh.isValid() && fresh.interestOps() == 0 && fresh.attachment() == freshToken && accepted.keyFor(sel) == fresh;
            check(freshKey && lk.isValid() && cp.key.isValid() && ls.isRegistered() && client.isRegistered() && accepted.isRegistered() && sel.keys().equals(Set.of(lk, cp.key, fresh)), "fresh/live registrations");
            sel.close(); boolean selectorClosed = !sel.isOpen(), invalidated = !lk.isValid() && !cp.key.isValid() && !fresh.isValid();
            boolean deregAll = !ls.isRegistered() && !client.isRegistered() && !accepted.isRegistered(); String open = flags(ls.isOpen(), client.isOpen(), accepted.isOpen());
            check(selectorClosed && invalidated && deregAll && ls.isOpen() && client.isOpen() && accepted.isOpen(), "selector close not channel close");
            ls.close(); client.close(); accepted.close(); check(!ls.isOpen() && !client.isOpen() && !accepted.isOpen(), "selector owners closed"); b.remaining();
            result = c01 + "\nC02 keysRemove=" + remove + " cancelled=" + cancelled + " deregistered=" + dereg + " freshKey=" + freshKey + " invalidated=" + invalidated
                    + " deregisteredAll=" + deregAll + " selectorClosed=" + selectorClosed + " open=" + open + " closed=" + flags(!ls.isOpen(), !client.isOpen(), !accepted.isOpen());
        } catch (Throwable ex) { f.add(ex); }
        finally {
            f.clearInterrupt(); if (accepted != null) f.attempt(accepted::close); if (client != null) f.attempt(client::close); if (listener != null) f.attempt(listener::close); if (selector != null) f.attempt(selector::close); f.finish();
        }
        return Objects.requireNonNull(result);
    }
    private record Observation<T>(T result, Throwable failure, Object token, Thread thread) { }
    private static final class Bridge<T> implements CompletionHandler<T, Object> {
        final Object token = new Object(); final CompletableFuture<Observation<T>> future = new CompletableFuture<>();
        final Set<Thread> threads; final AtomicReference<Throwable> callbackFailure;
        Bridge(Set<Thread> threads, AtomicReference<Throwable> callbackFailure) { this.threads = threads; this.callbackFailure = callbackFailure; }
        private void publish(T value, Throwable error, Object actual) {
            try {
                Thread t = Thread.currentThread(); check(actual == token && threads.contains(t), "callback identity/thread");
                check((value != null) != (error != null), "callback outcome");
                check(future.complete(new Observation<>(value, error, actual, t)), "duplicate callback");
            } catch (Throwable ex) { callbackFailure.compareAndSet(null, ex); future.completeExceptionally(ex); }
        }
        public void completed(T value, Object actual) { publish(value, null, actual); }
        public void failed(Throwable error, Object actual) { publish(null, error, actual); }
        Observation<T> get(Budget b) throws Exception {
            Observation<T> o = b.get(future); check(o.token() == token && threads.contains(o.thread()), "observed callback identity/thread"); return o;
        }
    }
    private static int writeAsync(AsynchronousSocketChannel channel, byte[] payload, Budget b) throws Exception {
        ByteBuffer out = ByteBuffer.wrap(payload.clone()); int total = 0;
        while (out.hasRemaining()) {
            b.io(); int p = out.position(), lim = out.limit(); int n = b.get(channel.write(out));
            check(n > 0, "async write progress"); total += delta(out, p, lim, n, false);
        }
        check(total == payload.length && !out.hasRemaining(), "async drain"); b.io(); channel.shutdownOutput(); b.remaining(); return total;
    }
    private static void terminateGroup(AsynchronousChannelGroup group, Failures f, Budget b) {
        boolean ordinary = f.primary == null, orderly = false;
        if (ordinary) {
            f.attempt(group::shutdown);
            if (f.primary == null) {
                try { orderly = group.awaitTermination(Math.min(b.remaining(), TimeUnit.SECONDS.toNanos(4)), TimeUnit.NANOSECONDS); b.remaining(); check(orderly && group.isShutdown() && group.isTerminated(), "orderly group termination"); }
                catch (Throwable ex) { f.add(ex); }
            }
        }
        if (!ordinary || !orderly || f.primary != null) {
            f.clearInterrupt(); f.attempt(group::shutdownNow);
            f.attempt(() -> { check(group.awaitTermination(b.remaining(), TimeUnit.NANOSECONDS), "fallback group termination"); b.remaining(); });
        }
        f.attempt(() -> check(group.isShutdown() && group.isTerminated(), "group termination flags"));
    }
    private static String asyncExchange(InetAddress loopback) throws Throwable {
        AsynchronousChannelGroup group = null; AsynchronousServerSocketChannel listener = null; AsynchronousSocketChannel client = null, accepted = null;
        Set<Thread> threads = ConcurrentHashMap.newKeySet(); AtomicInteger sequence = new AtomicInteger(); AtomicReference<Throwable> callbackFailure = new AtomicReference<>(); Failures f = new Failures(); String result = null; boolean creating = false;
        try {
            stage = "C03 group acquisition"; Budget b = new Budget(); creating = true;
            group = AsynchronousChannelGroup.withFixedThreadPool(2, task -> { Thread t = new Thread(task, "probe-group-" + sequence.incrementAndGet()); threads.add(t); return t; }); creating = false;
            listener = AsynchronousServerSocketChannel.open(group); listener.bind(new InetSocketAddress(loopback, 0)); InetSocketAddress address = endpoint(listener.getLocalAddress(), loopback);
            client = AsynchronousSocketChannel.open(group); AsynchronousServerSocketChannel ls = listener;
            stage = "C03 pending accept"; b.io(); Future<AsynchronousSocketChannel> first = ls.accept(); b.remaining(); check(!first.isDone(), "accept not pending");
            b.io(); String acceptPending = expect(AcceptPendingException.class, () -> { ls.accept(); }); b.remaining();
            b.io(); b.get(client.connect(address)); accepted = first.get(b.remaining(), TimeUnit.NANOSECONDS); b.remaining();
            boolean ep = endpoints(address, client.getLocalAddress(), client.getRemoteAddress(), accepted.getLocalAddress(), accepted.getRemoteAddress(), loopback);
            check(ep && ls.isOpen() && client.isOpen() && accepted.isOpen(), "async endpoints/open");
            stage = "C03 pending read and Future exchange"; AsynchronousSocketChannel ac = accepted; ByteBuffer in = ByteBuffer.allocate(4);
            int p = in.position(), lim = in.limit(); b.io(); Future<Integer> read = ac.read(in); b.remaining(); check(!read.isDone(), "read not pending");
            b.io(); String readPending = expect(ReadPendingException.class, () -> { ac.read(ByteBuffer.allocate(1)); }); b.remaining();
            int cw = writeAsync(client, SENT, b), ar = 0; boolean aeof = false;
            while (true) {
                int n = b.get(read); ar += delta(in, p, lim, n, true); check(ar <= SENT.length, "extra async request byte");
                if (n == -1) { aeof = true; break; } check(n > 0 && in.hasRemaining(), "async read progress");
                b.io(); p = in.position(); lim = in.limit(); read = ac.read(in);
            }
            byte[] actualSent = received(in, SENT); int aw = writeAsync(ac, REPLY, b);
            stage = "C03 callback response"; ByteBuffer answer = ByteBuffer.allocate(3); int cr = 0, positive = 0; boolean ceof = false;
            while (true) {
                b.io(); p = answer.position(); lim = answer.limit(); Bridge<Integer> bridge = new Bridge<>(threads, callbackFailure);
                client.read(answer, bridge.token, bridge); Observation<Integer> o = bridge.get(b);
                if (o.failure() != null) throw o.failure(); int n = o.result(); cr += delta(answer, p, lim, n, true); check(cr <= REPLY.length, "extra async reply byte");
                if (n == -1) { ceof = true; break; } check(n > 0 && answer.hasRemaining(), "callback progress"); positive++;
            }
            byte[] actualReply = received(answer, REPLY); check(cw == 3 && ar == 3 && aw == 2 && cr == 2 && aeof && ceof && positive > 0 && ls.isOpen() && client.isOpen() && ac.isOpen(), "async final predicates");
            check(endpoints(address, client.getLocalAddress(), client.getRemoteAddress(), ac.getLocalAddress(), ac.getRemoteAddress(), loopback), "final async endpoints"); b.remaining();
            String c03 = "C03 acceptPending=" + acceptPending + " readPending=" + readPending + " endpoints=" + ep + " sent=" + HEX.formatHex(actualSent) + " reply=" + HEX.formatHex(actualReply)
                    + " totals=" + cw + "/" + ar + "," + aw + "/" + cr + " eof=" + flags(aeof, ceof) + " delta=true callbacks=true attachment=true groupThread=true";
            stage = "C04 pending accept close"; b = new Budget(); client.close(); ac.close(); check(!client.isOpen() && !ac.isOpen() && ls.isOpen(), "close peers first");
            Bridge<AsynchronousSocketChannel> bridge = new Bridge<>(threads, callbackFailure); b.io(); ls.accept(bridge.token, bridge); b.remaining(); boolean pending = !bridge.future.isDone(); check(pending, "close control not pending");
            ls.close(); check(!ls.isOpen(), "listener close"); Observation<AsynchronousSocketChannel> o = bridge.get(b);
            if (o.result() != null) { try (AsynchronousSocketChannel unexpected = o.result()) { throw new IllegalStateException("unexpected accept success: " + unexpected.isOpen()); } }
            check(o.failure() instanceof AsynchronousCloseException && o.failure().getSuppressed().length == 0, "pending close cause");
            check(!ls.isOpen() && !client.isOpen() && !ac.isOpen(), "async known closed"); b.remaining();
            result = c03 + "\nC04 pending=" + pending + " cause=" + o.failure().getClass().getSimpleName() + " attachment=" + (o.token() == bridge.token)
                    + " groupThread=" + threads.contains(o.thread()) + " closed=" + flags(!ls.isOpen(), !client.isOpen(), !ac.isOpen());
        } catch (Throwable ex) { f.add(ex); if (creating) f.add(new IllegalStateException("group creation failed without handle; created threads=" + threads.stream().map(t -> t.getName() + "/" + t.threadId()).toList() + "; termination unconfirmed")); }
        finally {
            Budget cleanup = new Budget(); f.clearInterrupt();
            if (accepted != null) f.attempt(accepted::close); if (client != null) f.attempt(client::close); if (listener != null) f.attempt(listener::close);
            if (group != null) { AsynchronousChannelGroup owned = group; f.clearInterrupt(); f.attempt(() -> terminateGroup(owned, f, cleanup)); }
            Throwable callbackError = callbackFailure.get(); if (callbackError != null) f.add(callbackError);
            f.finish();
            check(group != null && group.isShutdown() && group.isTerminated(), "final group flags"); cleanup.remaining();
            AsynchronousChannelGroup terminated = group;
            String rejected = expect(ShutdownChannelGroupException.class, () -> { try (AsynchronousSocketChannel unexpected = AsynchronousSocketChannel.open(terminated)) { throw new IllegalStateException("open after termination: " + unexpected.isOpen()); } }); cleanup.remaining();
            result = Objects.requireNonNull(result) + " groupShutdown=" + group.isShutdown() + " groupTerminated=" + group.isTerminated() + " rejected=" + rejected;
        }
        return result;
    }
    public static void main(String[] args) throws Throwable {
        try {
            check(args.length == 0, "no external arguments"); InetAddress loopback = InetAddress.getLoopbackAddress(); check(loopback.isLoopbackAddress(), "loopback");
            String output = selectorExchange(loopback) + "\n" + asyncExchange(loopback) + "\n";
            check(java.nio.charset.StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
            System.out.writeBytes(output.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); check(!System.out.checkError(), "stdout error");
        } catch (Throwable ex) { System.err.println("IO-ASYNC failed at " + stage); throw ex; }
    }
}
