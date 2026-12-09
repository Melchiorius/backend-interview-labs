// Theory: knowledge/05-io/pressure.md
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow.*;

public final class PressureProbe {
    private static final long EIGHT = TimeUnit.SECONDS.toNanos(8);
    private static String stage = "startup";
    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what);
    }
    private static final class Budget {
        final long start = System.nanoTime();
        long remaining() {
            long left = EIGHT - (System.nanoTime() - start);
            check(left > 0, "phase budget exhausted"); return left;
        }
    }
    @FunctionalInterface private interface Action { void run() throws Throwable; }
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
    private static String csv(Collection<?> values) {
        StringJoiner j = new StringJoiner(","); for (Object value : values) j.add(value.toString()); return j.toString();
    }
    private record Work(String id, int weight) { }
    private static final class ProcessingException extends Exception {
        private static final long serialVersionUID = 1L;
        final String id;
        ProcessingException(String id) { this.id = id; }
    }
    private enum Admission { ACCEPTED, BYTE_LIMIT, QUEUE_FULL, INVALID_WEIGHT }
    private static final class AdmissionProbe {
        final ArrayBlockingQueue<Work> queue = new ArrayBlockingQueue<>(2);
        final Semaphore bytes = new Semaphore(5);
        final Set<Work> owned = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<String> admits = new ArrayList<>(), processed = new ArrayList<>();
        final List<Integer> ok = new ArrayList<>();
        Work active; int attempts, acquisitions, releases, queueAttempts, reserved, released, rollback, byteDenied, queueDenied, invalid;
        void release(Work work) {
            check(owned.remove(work), "release without ownership"); int before = bytes.availablePermits();
            bytes.release(work.weight()); releases++; released += work.weight(); check(bytes.availablePermits() == before + work.weight(), "release delta");
        }
        Admission admit(Work work, Budget b) {
            b.remaining(); check(!owned.contains(work), "duplicate owner");
            if (work.weight() <= 0 || work.weight() > 5) { invalid++; return Admission.INVALID_WEIGHT; }
            int before = bytes.availablePermits(); attempts++;
            if (!bytes.tryAcquire(work.weight())) { byteDenied++; check(bytes.availablePermits() == before, "failed reserve delta"); return Admission.BYTE_LIMIT; }
            check(owned.add(work), "reservation identity"); acquisitions++; reserved += work.weight();
            check(bytes.availablePermits() == before - work.weight(), "reserve delta");
            queueAttempts++;
            if (!queue.offer(work)) {
                queueDenied++; check(work.id().equals("E") && bytes.availablePermits() == 0, "E actual reserve before rollback");
                release(work); rollback += work.weight(); check(bytes.availablePermits() == before, "rollback delta"); return Admission.QUEUE_FULL;
            }
            admits.add(work.id()); return Admission.ACCEPTED;
        }
        void boundary(Budget b, int free, Work current, Work... waiting) {
            b.remaining(); check(bytes.availablePermits() == free && queue.size() == waiting.length && active == current, "boundary counts/active");
            Work[] actual = queue.toArray(Work[]::new); int weight = 0;
            Set<Work> expected = Collections.newSetFromMap(new IdentityHashMap<>());
            for (int i = 0; i < waiting.length; i++) { check(actual[i] == waiting[i] && expected.add(actual[i]), "queue identities/order"); weight += actual[i].weight(); }
            if (active != null) { check(expected.add(active), "active duplicated"); weight += active.weight(); }
            check(owned.equals(expected) && bytes.availablePermits() + weight == 5 && reserved - released == weight, "ownership invariant"); b.remaining();
        }
        void poll(Work expected, Budget b) {
            b.remaining(); check(active == null, "already processing"); int before = bytes.availablePermits();
            active = queue.poll(); check(active == expected && owned.contains(active) && bytes.availablePermits() == before, "dequeue keeps reservation"); b.remaining();
        }
        int process(Budget b) throws Throwable {
            b.remaining(); Work work = active; check(work != null && owned.contains(work), "processing ownership");
            Failures f = new Failures(); int result = 0;
            try {
                check(switch (work.id()) { case "A" -> work.weight() == 2; case "B" -> work.weight() == 3; case "C", "D" -> work.weight() == 1; default -> false; }, "processor descriptor");
                processed.add(work.id());
                if (work.id().equals("B")) throw new ProcessingException(work.id());
                result = 10 * work.weight(); ok.add(result);
            } catch (Throwable ex) { f.add(ex); }
            finally { f.attempt(() -> release(work)); active = null; f.finish(); }
            return result;
        }
        void cleanup(Failures f) { for (Work work : List.copyOf(owned)) f.attempt(() -> release(work)); f.attempt(queue::clear); active = null; }
    }
    private static String c01() throws Throwable {
        stage = "C01 admission"; Budget b = new Budget(); AdmissionProbe p = new AdmissionProbe(); Failures f = new Failures(); String result = null;
        Work a = new Work("A", 2), bb = new Work("B", 3), c = new Work("C", 1), d = new Work("D", 1), e = new Work("E", 1), x = new Work("X", 6);
        try {
            p.boundary(b, 5, null);
            check(p.admit(a, b) == Admission.ACCEPTED, "A admit"); p.boundary(b, 3, null, a);
            check(p.admit(bb, b) == Admission.ACCEPTED, "B admit"); p.boundary(b, 0, null, a, bb);
            check(p.admit(c, b) == Admission.BYTE_LIMIT, "C byte refusal"); p.boundary(b, 0, null, a, bb);
            p.poll(a, b); p.boundary(b, 0, a, bb);
            check(p.admit(c, b) == Admission.BYTE_LIMIT, "C active byte refusal"); p.boundary(b, 0, a, bb);
            check(p.process(b) == 20, "A result"); p.boundary(b, 2, null, bb);
            check(p.admit(d, b) == Admission.ACCEPTED, "D admit"); p.boundary(b, 1, null, bb, d);
            check(p.admit(e, b) == Admission.QUEUE_FULL, "E queue refusal"); p.boundary(b, 1, null, bb, d);
            p.poll(bb, b); p.boundary(b, 1, bb, d); ProcessingException error;
            try { p.process(b); throw new IllegalStateException("missing processing error"); }
            catch (ProcessingException ex) { check(ex.getClass() == ProcessingException.class && ex.id.equals("B") && ex.getSuppressed().length == 0, "processing error identity"); error = ex; }
            p.boundary(b, 4, null, d);
            p.poll(d, b); p.boundary(b, 4, d); check(p.process(b) == 10, "D result"); p.boundary(b, 5, null);
            check(p.admit(c, b) == Admission.ACCEPTED, "C retry"); p.boundary(b, 4, null, c);
            p.poll(c, b); p.boundary(b, 4, c); check(p.process(b) == 10, "C result"); p.boundary(b, 5, null);
            int attempts = p.attempts; check(p.admit(x, b) == Admission.INVALID_WEIGHT && p.attempts == attempts && attempts == 7, "X before reserve"); p.boundary(b, 5, null);
            boolean empty = p.queue.isEmpty() && p.owned.isEmpty() && p.active == null;
            check(empty && p.admits.equals(List.of("A", "B", "D", "C")) && p.processed.equals(p.admits) && p.ok.equals(List.of(20, 10, 10)) && p.byteDenied == 2 && p.queueDenied == 1 && p.invalid == 1 && p.reserved == 8 && p.released == 8 && p.rollback == 1 && p.acquisitions == 5 && p.releases == 5 && p.queueAttempts == 5, "C01 totals"); b.remaining();
            result = "C01 admits=" + csv(p.admits) + " processed=" + csv(p.processed) + " ok=" + csv(p.ok) + " bytes=" + p.byteDenied + " queue=" + p.queueDenied + " invalid=" + p.invalid + " error=" + error.getClass().getSimpleName() + " suppressed=" + error.getSuppressed().length + " reserved=" + p.reserved + " released=" + p.released + " rollback=" + p.rollback + " invariant=true permits=" + p.bytes.availablePermits() + " empty=" + empty;
        } catch (Throwable ex) { f.add(ex); }
        finally { f.attempt(() -> p.cleanup(f)); f.attempt(() -> check(p.bytes.availablePermits() == 5 && p.owned.isEmpty() && p.queue.isEmpty(), "admission cleanup")); f.finish(); }
        return Objects.requireNonNull(result);
    }
    private static final class Observations {
        // Private shared state monitor; no publisher/subscription calls while held.
        final Object lock = new Object(); final Set<Thread> threads = ConcurrentHashMap.newKeySet(), started = ConcurrentHashMap.newKeySet();
        Throwable firstFailure; int failureCount;
        void failure(Throwable ex) {
            synchronized (lock) { if (firstFailure == null) firstFailure = ex; else if (firstFailure != ex && firstFailure.getSuppressed().length < 16) firstFailure.addSuppressed(ex); failureCount++; lock.notifyAll(); }
        }
        void healthy() { if (firstFailure != null) throw new IllegalStateException("unexpected asynchronous failure (count=" + failureCount + ")", firstFailure); }
        void await(java.util.function.BooleanSupplier condition, Budget b) throws InterruptedException {
            synchronized (lock) {
                while (true) { healthy(); long remaining = b.remaining(); if (condition.getAsBoolean()) { b.remaining(); return; } TimeUnit.NANOSECONDS.timedWait(lock, remaining); }
            }
        }
    }
    private record Snapshot(List<Integer> values, List<Long> requests, long authorized, int normal, int errors, Throwable cause, int subscriptions) { }
    private static final class Recorder implements Subscriber<Integer> {
        final Observations obs; final Thread owner; final List<Integer> values = new ArrayList<>(); final List<Long> requests = new ArrayList<>();
        Subscription subscription; long authorized; int normal, errors, subscriptions; Throwable cause; boolean cancelled;
        Recorder(Observations obs) { this.obs = obs; owner = Thread.currentThread(); }
        private void callback(Action action) {
            synchronized (obs.lock) {
                try { action.run(); } catch (Throwable ex) { obs.failure(ex); }
                finally { obs.lock.notifyAll(); }
            }
        }
        private void signal() { check(subscriptions == 1 && normal + errors == 0, "signal outside active subscription"); }
        @Override public void onSubscribe(Subscription s) { callback(() -> { check(subscriptions == 0 && s != null, "duplicate/null subscription"); subscription = s; subscriptions++; }); }
        @Override public void onNext(Integer value) { callback(() -> { signal(); check(value != null && values.size() < 16 && values.size() < authorized, "element/demand bound"); values.add(value); }); }
        @Override public void onError(Throwable error) { callback(() -> { signal(); cause = Objects.requireNonNull(error); errors++; }); }
        @Override public void onComplete() { callback(() -> { signal(); normal++; }); }
        void request(long n, Budget b) {
            check(Thread.currentThread() == owner, "request owner"); b.remaining(); Subscription s;
            synchronized (obs.lock) {
                obs.healthy(); signal(); check(!cancelled && requests.size() < 16 && n >= 0, "request state");
                if (n > 0) authorized = Math.addExact(authorized, n); requests.add(n); s = subscription;
            }
            s.request(n); b.remaining();
        }
        void cancelActive() {
            check(Thread.currentThread() == owner, "cancel owner"); Subscription s;
            synchronized (obs.lock) { if (subscription == null || normal + errors != 0 || cancelled) return; cancelled = true; s = subscription; }
            s.cancel();
        }
        Snapshot snapshot() { synchronized (obs.lock) { obs.healthy(); return new Snapshot(List.copyOf(values), List.copyOf(requests), authorized, normal, errors, cause, subscriptions); } }
        void ready(Budget b) throws InterruptedException { obs.await(() -> subscriptions == 1, b); }
        void received(int count, Budget b) throws InterruptedException { obs.await(() -> values.size() >= count || normal + errors != 0, b); check(snapshot().values().size() == count, "receipt count"); }
        void terminal(Budget b) throws InterruptedException { obs.await(() -> normal + errors == 1, b); }
    }
    private record Drop(Subscriber<? super Integer> subscriber, Integer item) { }
    private static final class OwnedPublisher {
        final SubmissionPublisher<Integer> publisher; final Observations obs; final List<Drop> drops = new ArrayList<>(); int capacity;
        OwnedPublisher(SubmissionPublisher<Integer> p, Observations obs) { publisher = p; this.obs = obs; }
        boolean drop(Subscriber<? super Integer> subscriber, Integer value, boolean allowDrop) {
            synchronized (obs.lock) {
                try { check(drops.size() < 16, "drop ledger overflow"); drops.add(new Drop(subscriber, value)); check(allowDrop, "unexpected drop"); }
                catch (Throwable ex) { obs.failure(ex); }
            }
            return false;
        }
        int offer(int item, Budget b, boolean allowDrop) {
            b.remaining(); int result = publisher.offer(item, (subscriber, value) -> drop(subscriber, value, allowDrop));
            synchronized (obs.lock) { obs.healthy(); } b.remaining(); return result;
        }
        List<Drop> drops() { synchronized (obs.lock) { obs.healthy(); return List.copyOf(drops); } }
        void close(Budget b) { b.remaining(); publisher.close(); b.remaining(); check(publisher.isClosed() && publisher.getClosedException() == null, "normal close"); }
    }
    private static final class Pool extends ThreadPoolExecutor {
        final Observations obs;
        Pool(Observations obs) {
            super(1, 1, 0L, TimeUnit.NANOSECONDS, new ArrayBlockingQueue<>(16), task -> {
                Thread t = new Thread(() -> { obs.started.add(Thread.currentThread()); task.run(); }); obs.threads.add(t); t.setUncaughtExceptionHandler((thread, error) -> obs.failure(error)); return t;
            }, new AbortPolicy()); this.obs = obs;
        }
        @Override protected void afterExecute(Runnable task, Throwable error) {
            super.afterExecute(task, error);
            try {
                if (error != null) obs.failure(error);
                else if (task instanceof Future<?> future && future.isDone()) future.get();
            } catch (Throwable ex) { obs.failure(ex); if (ex instanceof InterruptedException) Thread.currentThread().interrupt(); }
        }
    }
    private record Expected(Recorder recorder, Snapshot snapshot) { }
    private static final class FlowProbe {
        final Observations obs = new Observations(); final Pool pool = new Pool(obs);
        final List<OwnedPublisher> pubs = new ArrayList<>(); final List<Recorder> subs = new ArrayList<>(); final List<Expected> expected = new ArrayList<>();
        OwnedPublisher create(int cap, Budget b) {
            b.remaining(); SubmissionPublisher<Integer> p = new SubmissionPublisher<>(pool, cap, (subscriber, error) -> obs.failure(error));
            OwnedPublisher owned = new OwnedPublisher(p, obs); pubs.add(owned); owned.capacity = p.getMaxBufferCapacity();
            check(p.getExecutor() == pool && owned.capacity >= cap && owned.capacity <= 8, "effective capacity/executor"); b.remaining(); return owned;
        }
        Recorder subscribe(OwnedPublisher p, Budget b) throws InterruptedException {
            b.remaining(); Recorder s = new Recorder(obs); subs.add(s); p.publisher.subscribe(s); s.ready(b); return s;
        }
        Snapshot verify(Recorder s, List<Integer> values, List<Long> requests, long credit, int normal, int errors, Throwable cause, Budget b) {
            b.remaining(); Snapshot actual = s.snapshot(); check(actual.equals(new Snapshot(values, requests, credit, normal, errors, cause, 1)), "subscriber final ledger: " + actual);
            expected.add(new Expected(s, actual)); b.remaining(); return actual;
        }
        String c02() throws Throwable {
            stage = "C02 additive demand"; Budget b = new Budget(); OwnedPublisher p = create(4, b); Recorder s = subscribe(p, b);
            for (int value : List.of(67, 68, 69)) check(p.offer(value, b, false) >= 0 && p.drops().isEmpty(), "initial offer");
            s.request(1, b); s.received(1, b); check(s.snapshot().values().equals(List.of(67)), "first receipt");
            s.request(2, b); s.received(3, b); p.close(b); s.terminal(b);
            Snapshot a = verify(s, List.of(67, 68, 69), List.of(1L, 2L), 3, 1, 0, null, b);
            String rejected = null; b.remaining();
            try { p.publisher.offer(70, (subscriber, value) -> p.drop(subscriber, value, false)); }
            catch (IllegalStateException ex) { check(ex.getClass() == IllegalStateException.class && ex.getSuppressed().length == 0, "post-close offer exception"); rejected = ex.getClass().getSimpleName(); }
            check(rejected != null, "offer after close succeeded"); b.remaining();
            check(p.drops().isEmpty() && s.snapshot().equals(a), "post-close state"); b.remaining();
            return "C02 request=" + csv(a.requests()) + " values=" + csv(a.values()) + " credit=true complete=" + a.normal() + " error=" + a.errors() + " drops=" + p.drops().size() + " closed=" + p.publisher.isClosed() + " rejected=" + rejected;
        }
        String c03() throws InterruptedException {
            stage = "C03 per-subscriber overflow"; Budget b = new Budget(); OwnedPublisher p = create(2, b); int k = p.capacity; Recorder fast = subscribe(p, b), slow = subscribe(p, b);
            fast.request(k + 1L, b); List<Integer> offered = new ArrayList<>();
            for (int i = 1; i <= k; i++) { offered.add(i); check(p.offer(i, b, false) >= 0 && p.drops().isEmpty(), "offer before overflow"); fast.received(i, b); check(fast.snapshot().values().equals(offered), "causal fast receipt"); }
            Snapshot beforeDrop = slow.snapshot(); check(beforeDrop.requests().isEmpty() && beforeDrop.authorized() == 0 && beforeDrop.values().isEmpty(), "slow no demand before drop");
            int last = k + 1, result = p.offer(last, b, true); List<Drop> drops = p.drops();
            check(result == -1 && drops.size() == 1 && drops.getFirst().subscriber() == slow && drops.getFirst().item() == last, "drop identity/item");
            List<Integer> fastExpected = new ArrayList<>(offered); fastExpected.add(last); fast.received(last, b); check(fast.snapshot().values().equals(fastExpected), "fast extra");
            check(slow.snapshot().equals(beforeDrop), "slow unchanged before request");
            slow.request(k, b); slow.received(k, b); p.close(b); fast.terminal(b); slow.terminal(b);
            Snapshot f = verify(fast, List.copyOf(fastExpected), List.of((long) last), last, 1, 0, null, b), s = verify(slow, List.copyOf(offered), List.of((long) k), k, 1, 0, null, b);
            check(p.drops().equals(drops), "final drops"); b.remaining();
            return "C03 offer=" + result + " drops=" + drops.size() + " dropTarget=" + (drops.getFirst().subscriber() == slow ? "slow" : "wrong") + " dropItem=" + (drops.getFirst().item() == last ? "last" : "wrong") + " fastExtra=" + (f.values().size() == last) + " slowFull=" + (s.values().size() == k) + " lists=true credit=true complete=" + (f.normal() + s.normal()) + " error=" + (f.errors() + s.errors()) + " closed=" + p.publisher.isClosed();
        }
        String c04() throws InterruptedException {
            stage = "C04 error terminals"; Budget b = new Budget(); OwnedPublisher p = create(4, b); Recorder invalid = subscribe(p, b); invalid.request(0, b); invalid.terminal(b);
            Throwable cause = invalid.snapshot().cause(); check(cause != null && cause.getClass() == IllegalArgumentException.class, "invalid demand actual error");
            Snapshot i = verify(invalid, List.of(), List.of(0L), 0, 0, 1, cause, b); p.close(b);
            OwnedPublisher q = create(4, b); Recorder exceptional = subscribe(q, b); IllegalStateException unique = new IllegalStateException("owned terminal cause");
            b.remaining(); q.publisher.closeExceptionally(unique); b.remaining(); exceptional.terminal(b);
            Snapshot e = verify(exceptional, List.of(), List.of(), 0, 0, 1, unique, b); boolean identity = e.cause() == unique && q.publisher.getClosedException() == unique;
            check(identity && q.publisher.isClosed() && p.drops().isEmpty() && q.drops().isEmpty(), "exceptional close identity"); b.remaining();
            return "C04 invalid=" + i.cause().getClass().getSimpleName() + " exceptional=" + e.cause().getClass().getSimpleName() + " identity=" + identity + " noItems=" + (i.values().isEmpty() && e.values().isEmpty());
        }
        void cleanup(Failures f, Budget b) {
            f.clearInterrupt(); synchronized (obs.lock) { if (obs.firstFailure != null) f.add(obs.firstFailure); } boolean ordinary = f.primary == null;
            if (ordinary) for (OwnedPublisher p : pubs) f.attempt(p.publisher::close);
            if (f.primary != null) {
                Throwable cause = f.primary;
                for (OwnedPublisher p : pubs) f.attempt(() -> p.publisher.closeExceptionally(cause));
                for (Recorder s : subs) f.attempt(s::cancelActive);
            }
            boolean orderly = false;
            if (ordinary && f.primary == null) {
                f.attempt(pool::shutdown);
                try { orderly = pool.awaitTermination(Math.min(b.remaining(), TimeUnit.SECONDS.toNanos(4)), TimeUnit.NANOSECONDS); b.remaining(); check(orderly && pool.isTerminated(), "orderly termination"); }
                catch (Throwable ex) { f.add(ex); }
            }
            if (!orderly || f.primary != null) {
                f.clearInterrupt(); f.attempt(() -> { List<Runnable> abandoned = pool.shutdownNow(); if (!abandoned.isEmpty()) f.add(new IllegalStateException("abandoned tasks=" + abandoned.size())); });
                f.attempt(() -> { check(pool.awaitTermination(b.remaining(), TimeUnit.NANOSECONDS), "fallback termination"); b.remaining(); });
            }
            f.clearInterrupt();
            for (Thread thread : obs.threads) f.attempt(() -> { TimeUnit.NANOSECONDS.timedJoin(thread, b.remaining()); check(!thread.isAlive(), "worker join"); b.remaining(); });
            f.attempt(() -> check(pool.isShutdown() && pool.isTerminated() && pool.getQueue().isEmpty(), "pool final state"));
            synchronized (obs.lock) { if (obs.firstFailure != null) f.add(obs.firstFailure); }
        }
        String finalState(Budget b) {
            b.remaining();
            int normal = 0, errors = 0; check(pubs.size() == 4 && subs.size() == 5 && expected.size() == 5, "owner counts");
            for (Expected e : expected) { Snapshot a = e.recorder().snapshot(); check(a.equals(e.snapshot()), "post-termination ledger changed"); normal += a.normal(); errors += a.errors(); }
            boolean closed = pubs.stream().allMatch(p -> p.publisher.isClosed()); boolean joined = !obs.started.isEmpty() && obs.threads.containsAll(obs.started) && obs.threads.stream().noneMatch(Thread::isAlive) && obs.started.stream().allMatch(t -> t.getState() == Thread.State.TERMINATED);
            check(normal == 3 && errors == 2 && closed && joined && pool.isShutdown() && pool.isTerminated() && pool.getCompletedTaskCount() > 0, "final termination/terminals");
            check(pubs.get(0).drops().isEmpty() && pubs.get(1).drops().size() == 1 && pubs.get(1).drops().getFirst().subscriber() == subs.get(2) && pubs.get(1).drops().getFirst().item() == pubs.get(1).capacity + 1 && pubs.get(2).drops().isEmpty() && pubs.get(3).drops().isEmpty(), "post-termination drops");
            check(pubs.get(0).publisher.getClosedException() == null && pubs.get(1).publisher.getClosedException() == null && pubs.get(2).publisher.getClosedException() == null && pubs.get(3).publisher.getClosedException() == expected.get(4).snapshot().cause(), "post-termination publisher causes");
            synchronized (obs.lock) { obs.healthy(); b.remaining(); return " normal=" + normal + " errors=" + errors + " closed=" + closed + " shutdown=" + pool.isShutdown() + " terminated=" + pool.isTerminated() + " joined=" + joined + " failures=" + obs.failureCount; }
        }
    }
    public static void main(String[] args) throws Throwable {
        try {
            check(args.length == 0, "no arguments"); String one = c01(); FlowProbe flow = new FlowProbe(); Failures f = new Failures(); String rest = null; Budget cleanup;
            try { rest = String.join("\n", flow.c02(), flow.c03(), flow.c04()); }
            catch (Throwable ex) { f.add(ex); }
            finally { cleanup = new Budget(); Budget budget = cleanup; f.attempt(() -> flow.cleanup(f, budget)); f.finish(); }
            String output = one + "\n" + Objects.requireNonNull(rest) + flow.finalState(cleanup) + "\n";
            check(java.nio.charset.StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
            System.out.writeBytes(output.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); check(!System.out.checkError(), "stdout error");
        } catch (Throwable ex) { System.err.println("IO-PRESSURE failed at " + stage); throw ex; }
    }
}
