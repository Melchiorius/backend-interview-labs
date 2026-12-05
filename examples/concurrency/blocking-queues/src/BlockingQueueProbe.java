// Theory: knowledge/03-concurrency/blocking-queues.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.LinkedTransferQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.atomic.AtomicIntegerArray;

public class BlockingQueueProbe {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    interface Action { void run() throws InterruptedException; }
    static void expect(Class<? extends Throwable> type, Action action) throws InterruptedException {
        Throwable actual = null;
        try { action.run(); } catch (Throwable failure) { actual = failure; }
        if (actual instanceof InterruptedException e && type != InterruptedException.class) throw e;
        check(actual != null && actual.getClass() == type, "expected " + type.getSimpleName());
    }

    static void checkControllerInterrupt() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }

    // Each child owns its failure slot; the controller reads it only after termination.
    static final class Child {
        final Thread thread;
        Throwable failure;
        final boolean cleanupOnly;
        volatile boolean cleanupRequested;
        InterruptedException expectedCleanup, independentInterrupt; // actor-owned identities
        boolean reported; // controller only
        boolean cancelledByCleanup() { return failure != null && failure == expectedCleanup; }
        String diagnostic(String prefix) {
            if (cancelledByCleanup()) return prefix + ": controlled cleanup cancellation (" + thread.getName() + ")";
            if (failure instanceof InterruptedException) {
                String kind = failure == independentInterrupt ? "independent interruption" : "interruption attribution unknown";
                return prefix + ": " + kind + " (" + thread.getName() + ")";
            }
            return prefix;
        }
        void atInterruptibleOperation(InterruptedException error) {
            // Only explicitly enrolled actors with no other interrupt source in this fixture.
            // A request alone, outside the operation catch, does not classify an error.
            if (cleanupOnly && cleanupRequested) expectedCleanup = error;
        }
        void requestCleanup() {
            cleanupRequested = true;
            thread.interrupt();
        }
        Child(Scope owner, String name, Action action, boolean cleanupOnly) {
            this.cleanupOnly = cleanupOnly;
            thread = new Thread(() -> {
                owner.current.set(this);
                try { action.run(); } catch (Throwable e) { failure = e; }
                finally { owner.current.remove(); }
            }, name);
        }
    }
    static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted; // written before abort release, never to publish normal payload
        final List<Child> children = new ArrayList<>();
        private final ThreadLocal<Child> current = new ThreadLocal<>();
        final List<CountDownLatch> gates = new ArrayList<>();
        private final boolean injectLateInterrupt;
        Scope() { this(false); }
        // Test-only injection; true is used only by an isolated test controller.
        Scope(boolean injectLateInterrupt) { this.injectLateInterrupt = injectLateInterrupt; }
        long left() { return Math.max(0, TimeUnit.SECONDS.toNanos(8) - (System.nanoTime() - started)); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1); gates.add(gate); return gate;
        }
        interface Wait<T> { T run() throws InterruptedException; }
        <T> T interruptible(Wait<T> operation) throws InterruptedException {
            try { return operation.run(); }
            catch (InterruptedException error) {
                Child child = current.get();
                if (child != null) child.atInterruptibleOperation(error);
                throw error;
            }
        }
        void pending() throws InterruptedException {
            Child child = current.get();
            if (child == null) { checkControllerInterrupt(); return; }
            if (Thread.interrupted()) {
                var error = new InterruptedException("worker pending interrupt: " + child.thread.getName());
                // Explicit pending-status boundary, not a claim that a wait threw IE.
                child.atInterruptibleOperation(error);
                throw error;
            }
        }
        void independent(InterruptedException actual) {
            Child child = current.get();
            check(child != null && !child.cleanupRequested, "independent origin before cleanup request");
            child.independentInterrupt = actual;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            Child child = current.get();
            if (child == null || !child.cleanupOnly) pending();
            check(interruptible(() -> gate.await(remaining(this), TimeUnit.NANOSECONDS)), "checkpoint timeout");
            pending();
            remaining(this);
        }
        Child start(String name, Action action) { return start(name, action, false); }
        // Only use for closed fixture roles whose sole interrupt source is this Scope's cleanup.
        Child startControlled(String name, Action action) { return start(name, action, true); }
        private Child start(String name, Action action, boolean cleanupOnly) {
            var child = new Child(this, name, action, cleanupOnly); children.add(child);
            try { child.thread.start(); }
            catch (RuntimeException | Error failure) { children.remove(child); throw failure; }
            return child;
        }
        void join(Child child) throws InterruptedException {
            checkControllerInterrupt();
            boolean terminated = child.thread.join(Duration.ofNanos(remaining(this)));
            checkControllerInterrupt();
            check(terminated, "join timeout");
            check(child.thread.getState() == Thread.State.TERMINATED && !child.thread.isAlive(), "not terminated");
            if (child.failure != null && !child.reported) {
                child.reported = true;
                throw new AssertionError(child.diagnostic("child failed"), child.failure);
            }
            remaining(this);
        }
        static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            first.addSuppressed(next); return first;
        }
        void abortAndWake() {
            aborted = true;
            for (var gate : gates) gate.countDown();
            for (var child : children) {
                if (child.thread.isAlive()) {
                    child.requestCleanup();
                }
            }
        }
        @Override public void close() {
            long cleanupStarted = System.nanoTime();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            try {
                abortAndWake();
                for (var child : children) {
                    while (child.thread.isAlive()) {
                        long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - cleanupStarted);
                        if (remaining <= 0) break;
                        try { child.thread.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (child.thread.getState() != Thread.State.TERMINATED) {
                        error = append(error, new AssertionError("cleanup did not confirm termination"));
                    } else if (child.failure != null && !child.reported && !child.cancelledByCleanup()) {
                        child.reported = true;
                        error = append(error, new AssertionError(child.diagnostic("child failed during scope"), child.failure));
                    }
                }
                // All joins are over; a request can arrive without any blocking call throwing IE.
                if (injectLateInterrupt) Thread.currentThread().interrupt();
                interrupted |= Thread.interrupted();
                if (interrupted) error = append(error, new AssertionError("controller interrupted during cleanup"));
                if (error != null) throw error;
            } finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
    }

    static final TimeUnit NS = TimeUnit.NANOSECONDS;

    static long remaining(Scope s) {
        long left = s.left();
        check(left > 0, "work budget exhausted");
        return left;
    }
    // Only permission gates are released by cleanup, never intent/ack checkpoints.
    static boolean permitted(Scope s, CountDownLatch gate) throws InterruptedException {
        try {
            s.await(gate);
        } catch (InterruptedException e) {
            Child actor = s.current.get();
            if (actor == null || actor.expectedCleanup != e) throw e;
            Thread.currentThread().interrupt();
            return false;
        }
        return !s.aborted;
    }
    static void active(Scope s) throws InterruptedException {
        s.pending();
        check(!s.aborted, "aborted before operation");
        remaining(s);
    }

    static void r01() throws InterruptedException {
        try (var s = new Scope()) {
            active(s);
            expect(IllegalArgumentException.class, () -> new LinkedBlockingQueue<Integer>(0));
            expect(IllegalArgumentException.class, () -> new ArrayBlockingQueue<Integer>(0));
            var bounded = new LinkedBlockingQueue<Integer>(2);
            check(bounded.remainingCapacity() == 2 && bounded.offer(67) && bounded.offer(7)
                    && !bounded.offer(8) && bounded.remainingCapacity() == 0, "bounded LBQ");
            check(bounded.remove() == 67 && bounded.remove() == 7, "LBQ FIFO");
            var unbounded = new LinkedBlockingQueue<Integer>();
            check(unbounded.remainingCapacity() == Integer.MAX_VALUE && unbounded.offer(67)
                    && unbounded.remainingCapacity() == Integer.MAX_VALUE - 1, "default LBQ");
            check(unbounded.remove() == 67, "LBQ removal");

            var array = new ArrayBlockingQueue<Integer>(3);
            expect(NullPointerException.class, () -> array.offer(null));
            check(array.add(67) && array.add(7) && array.add(8), "ABQ contents");
            check(array.peek() == 67 && array.element() == 67 && array.size() == 3, "inspect only");
            expect(IllegalArgumentException.class, () -> array.drainTo(array));
            expect(NullPointerException.class, () -> array.drainTo(null));
            var drained = new ArrayList<Integer>();
            check(array.drainTo(drained, 2) == 2 && drained.equals(List.of(67, 7))
                    && array.size() == 1 && array.remove() == 8, "bounded drain/removal");

            var priority = new PriorityBlockingQueue<Integer>(1);
            check(priority.offer(67) && priority.offer(7) && priority.offer(8)
                    && priority.size() == 3 && priority.remainingCapacity() == Integer.MAX_VALUE,
                    "initial capacity is not admission limit");
            check(priority.poll() == 7 && priority.poll() == 8 && priority.poll() == 67, "distinct priorities");
            var transfer = new LinkedTransferQueue<Integer>();
            check(!transfer.tryTransfer(67) && transfer.isEmpty(), "no peer immediate transfer");
            check(!transfer.tryTransfer(67, 0, NS) && transfer.isEmpty(), "no peer timed0 transfer");
            check(transfer.offer(67) && transfer.poll() == 67 && transfer.isEmpty(), "enqueue differs");
            active(s);
        }
        System.out.println("R01 api-contrasts=true");
    }

    static long shortBudget(Scope s) {
        return Math.min(remaining(s), TimeUnit.MILLISECONDS.toNanos(20));
    }
    static void r02() throws InterruptedException {
        try (var s = new Scope()) {
            var queue = new ArrayBlockingQueue<Integer>(1);
            active(s);
            check(queue.offer(67), "initial full queue");
            check(!queue.offer(7, shortBudget(s), NS) && queue.size() == 1
                    && queue.peek() == 67, "full timed refusal leaves head");
            active(s);
            check(queue.poll() == 67 && queue.poll(shortBudget(s), NS) == null
                    && queue.isEmpty(), "empty timed result");
            active(s);
            for (long time : new long[]{0, -67}) {
                check(queue.offer(67, time, NS) && queue.poll(time, NS) == 67, "available immediate outcome");
            }
            active(s);
        }
        System.out.println("R02 timed-boundaries=true");
    }

    static void r03() throws InterruptedException {
        try (var s = new Scope()) {
            var queue = new SynchronousQueue<Integer>(true); // explicit fairness policy, no fairness test
            active(s);
            check(!queue.offer(67) && queue.poll() == null && queue.size() == 0
                    && queue.remainingCapacity() == 0 && queue.isEmpty() && queue.peek() == null,
                    "no partner and zero collection view");
            var ready = new CountDownLatch(2);
            var go = s.gate();
            boolean[] sent = {false};
            int[] received = {0};
            Child producer = s.startControlled("SQ producer", () -> {
                ready.countDown();
                if (!permitted(s, go)) return;
                active(s);
                check(s.interruptible(() -> queue.offer(67, remaining(s), NS)), "rendezvous offer timeout");
                sent[0] = true;
            });
            Child consumer = s.startControlled("SQ consumer", () -> {
                ready.countDown();
                if (!permitted(s, go)) return;
                active(s);
                Integer value = s.interruptible(() -> queue.poll(remaining(s), NS));
                check(value != null && value == 67, "rendezvous value");
                received[0] = value;
            });
            s.await(ready);
            go.countDown();
            s.join(producer); s.join(consumer);
            check(sent[0] && received[0] == 67 && queue.isEmpty(), "actual matching outcomes");
            allTerminated(s, 2);
        }
        System.out.println("R03 rendezvous=67");
    }

    sealed interface Message permits Data, Stop {}
    static final class Data implements Message {
        int id;      // ordinary fields, set by the actual producer after all starts
        int payload;
    }
    enum Stop implements Message { INSTANCE }
    static final class ProducerLedger {
        final List<Integer> accepted = new ArrayList<>();
        boolean complete;
        boolean abandoned;
    }
    static final class ConsumerLedger {
        final List<Integer> received = new ArrayList<>();
        final List<Integer> processed = new ArrayList<>();
        int stops;
    }
    static void send(Scope s, ArrayBlockingQueue<Message> queue, Message message) throws InterruptedException {
        active(s);
        check(s.interruptible(() -> queue.offer(message, remaining(s), NS)), "offer timeout");
    }
    static Message receive(Scope s, ArrayBlockingQueue<Message> queue) throws InterruptedException {
        active(s);
        Message message = s.interruptible(() -> queue.poll(remaining(s), NS));
        check(message != null, "poll timeout");
        return message;
    }
    static void produce(Scope s, ArrayBlockingQueue<Message> queue, int producer,
                        ProducerLedger ledger, CountDownLatch ready, CountDownLatch go) throws InterruptedException {
        ready.countDown();
        if (!permitted(s, go)) return;
        for (int i = 0; i < 3; i++) {
            active(s);
            var data = new Data();
            data.id = 3 * producer + i;
            data.payload = 67 + data.id;
            send(s, queue, data);
            ledger.accepted.add(3 * producer + i); // actual successful offer, not intended work
        }
        ledger.complete = true;
    }
    static void consume(Scope s, ArrayBlockingQueue<Message> queue, ConsumerLedger ledger,
                        CountDownLatch ready, CountDownLatch go, CountDownLatch processed,
                        AtomicIntegerArray processedIds) throws InterruptedException {
        ready.countDown();
        if (!permitted(s, go)) return;
        for (;;) {
            Message message = receive(s, queue);
            if (message == Stop.INSTANCE) { ledger.stops++; return; }
            check(message instanceof Data, "typed data");
            Data data = (Data) message;
            // Read the ordinary fields before any report, shared ledger or next operation.
            int id = data.id;
            int payload = data.payload;
            check(id >= 0 && id < 6 && payload == 67 + id, "actual data fields");
            ledger.received.add(id);
            active(s);
            // Separate cell per ID, touched only AFTER the read. No duplicate processing ack.
            check(processedIds.compareAndSet(id, 0, 1), "duplicate processed ID");
            ledger.processed.add(id);
            processed.countDown();
        }
    }
    static void exactIds(List<Integer> first, List<Integer> second) {
        var combined = new ArrayList<Integer>(first);
        combined.addAll(second);
        combined.sort(Integer::compareTo);
        check(combined.equals(List.of(0, 1, 2, 3, 4, 5)), "actual unique ID ledger");
    }
    static void normalBatch() throws InterruptedException {
        try (var s = new Scope()) {
            var queue = new ArrayBlockingQueue<Message>(2);
            var ready = new CountDownLatch(4);
            var go = s.gate();
            var processed = new CountDownLatch(6);
            var ids = new AtomicIntegerArray(6);
            var pa = new ProducerLedger(); var pb = new ProducerLedger();
            var ca = new ConsumerLedger(); var cb = new ConsumerLedger();
            Child a = s.startControlled("consumer A", () -> consume(s, queue, ca, ready, go, processed, ids));
            Child b = s.startControlled("consumer B", () -> consume(s, queue, cb, ready, go, processed, ids));
            Child x = s.startControlled("producer A", () -> produce(s, queue, 0, pa, ready, go));
            Child y = s.startControlled("producer B", () -> produce(s, queue, 1, pb, ready, go));
            s.await(ready);
            go.countDown(); // before every data write
            s.join(x); s.join(y);
            check(pa.complete && pb.complete && pa.accepted.equals(List.of(0, 1, 2))
                    && pb.accepted.equals(List.of(3, 4, 5)), "both producers completed normally");
            s.await(processed);
            for (int id = 0; id < 6; id++) check(ids.get(id) == 1, "each processed before STOP");
            check(a.thread.isAlive() && b.thread.isAlive(), "consumers live before STOP");
            send(s, queue, Stop.INSTANCE);
            send(s, queue, Stop.INSTANCE);
            s.join(a); s.join(b);
            exactIds(pa.accepted, pb.accepted);
            exactIds(ca.received, cb.received);
            exactIds(ca.processed, cb.processed);
            check(ca.stops == 1 && cb.stops == 1 && queue.isEmpty(), "one STOP each and empty");
            allTerminated(s, 4);
        }
    }
    static void failedBatch() throws InterruptedException {
        var s = new Scope();
        var queue = new ArrayBlockingQueue<Message>(2);
        var ready = new CountDownLatch(2);
        var go = s.gate();
        var continueProducer = s.gate(); // NEVER opened on normal path in this fixture
        var processed = new CountDownLatch(1);
        var producer = new ProducerLedger();
        var consumer = new ConsumerLedger();
        var sentinel = new IllegalStateException("processing sentinel");
        AssertionError primary = null;
        try {
            try (s) {
                Child reader = s.startControlled("failed consumer", () -> {
                    ready.countDown();
                    if (!permitted(s, go)) return;
                    Message message = receive(s, queue);
                    check(message instanceof Data, "actual received data");
                    Data data = (Data) message;
                    int id = data.id, payload = data.payload;
                    check(id == 0 && payload == 67, "read before failure");
                    consumer.received.add(id);
                    throw sentinel; // no successful processing or ack
                });
                s.startControlled("abandoned producer", () -> {
                    ready.countDown();
                    if (!permitted(s, go)) return;
                    active(s);
                    var data = new Data(); data.id = 0; data.payload = 67;
                    send(s, queue, data);
                    producer.accepted.add(0);
                    if (!permitted(s, continueProducer)) {
                        producer.abandoned = true;
                        return;
                    }
                    throw new AssertionError("unexpected remaining-work permission");
                });
                s.await(ready);
                go.countDown();
                try { s.join(reader); }
                catch (AssertionError e) { primary = e; throw e; }
                throw new AssertionError("masked sentinel");
            }
        } catch (AssertionError e) {
            check(e == primary && e.getCause() == sentinel && e.getSuppressed().length == 0,
                    "actual failure preserved exactly once");
            allTerminated(s, 2);
            check(s.aborted && producer.accepted.equals(List.of(0)) && producer.abandoned
                    && !producer.complete && consumer.received.equals(List.of(0))
                    && consumer.processed.isEmpty() && processed.getCount() == 1
                    && consumer.stops == 0 && queue.isEmpty(), "accepted/received/failed/abandoned, no fake ack");
        }
    }
    static void r04() throws InterruptedException {
        normalBatch();
        failedBatch();
        System.out.println("R04 accepted=6 processed=6 stops=2");
    }

    // H01: pending flag before even an already-open checkpoint.
    static void checkpointControl() throws InterruptedException {
        var s = new Scope();
        try {
            try (s) {
                Thread.currentThread().interrupt();
                s.await(new CountDownLatch(0));
                throw new AssertionError("masked checkpoint interrupt");
            }
        } catch (InterruptedException e) {
            check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted()
                    && e.getSuppressed().length == 0, "checkpoint IE not duplicated");
            allTerminated(s, 0);
        }
    }


    // These are cancellation probes: the checked false guard has no enabling actor.
    // Intent is not proof of actual wait entry; interrupt can be pending at the call.
    static void cancelledTake(Scope s, ArrayBlockingQueue<Integer> queue,
                              CountDownLatch intent, boolean[] cancelled) throws InterruptedException {
        active(s);
        intent.countDown();
        try {
            s.interruptible(() -> queue.poll(remaining(s), NS));
            throw new AssertionError("false guard returned normally");
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted(), "IE clears status");
            
            cancelled[0] = true;
        }
    }

    static void interruptedCleanupControl() throws InterruptedException {
        var s = new Scope();
        var queue = new ArrayBlockingQueue<Integer>(1);
        var intent = new CountDownLatch(1);
        boolean[] cancelled = {false};
        try {
            try (s) {
                Child child = s.start("live cleanup reader", () -> cancelledTake(s, queue, intent, cancelled));
                s.await(intent);
                check(child.thread.isAlive(), "live participant at cleanup boundary");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup interrupt");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage())
                    && e.getSuppressed().length == 0 && Thread.currentThread().isInterrupted(),
                    "cleanup reports and restores pending status");
            allTerminated(s, 1);
            check(s.aborted && cancelled[0] && queue.isEmpty(), "actual cancellation without enabling actor");
        } finally {
            Thread.interrupted(); // isolated deliberate controller flag
        }
    }

    static void abortControl() throws InterruptedException {
        var s = new Scope();
        var intent = new CountDownLatch(1);
        var permission = s.gate();
        boolean[] attempted = {false}, aborted = {false};
        var queue = new ArrayBlockingQueue<Integer>(1);
        try (s) {
            s.startControlled("permission abort", () -> {
                intent.countDown();
                if (!permitted(s, permission)) {
                    aborted[0] = s.aborted;
                    return;
                }
                attempted[0] = true;
                check(s.interruptible(() -> queue.offer(67, remaining(s), NS)), "unexpected offer");
            });
            s.await(intent);
        }
        allTerminated(s, 1);
        check(s.aborted && aborted[0] && !attempted[0] && queue.isEmpty(), "abort precedes permission/business");
        try (var other = new Scope()) {
            var empty = new ArrayBlockingQueue<Integer>(1);
            var waiting = new CountDownLatch(1);
            boolean[] cancelled = {false};
            Child child = other.start("false guard cancellation", () -> cancelledTake(other, empty, waiting, cancelled));
            other.await(waiting);
            other.abortAndWake();
            other.join(child);
            check(other.aborted && cancelled[0] && empty.isEmpty(), "actual false-guard IE without enabling actor");
            allTerminated(other, 1);
        }
    }

    // H05: controller primary and independent worker failure during cleanup.
    static void primaryControl() throws InterruptedException {
        var s = new Scope();
        var primary = new IllegalStateException("controller primary");
        var secondary = new IllegalArgumentException("independent child");
        var ready = new CountDownLatch(1);
        var release = s.gate();
        try {
            try (s) {
                s.startControlled("independent failure", () -> {
                    ready.countDown();
                    try { s.await(release); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    check(s.aborted, "permission release only after abort");
                    throw secondary;
                });
                s.await(ready);
                throw primary;
            }
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == secondary
                    && e.getSuppressed()[0].getSuppressed().length == 0, "primary and distinct secondary once");
            allTerminated(s, 1);
        }
    }

    static void allTerminated(Scope scope, int expectedCount) {
        check(scope.children.size() == expectedCount, "registered child count");
        for (Child child : scope.children) {
            check(!child.thread.isAlive() && child.thread.getState() == Thread.State.TERMINATED,
                    "control cleanup termination");
        }
    }

    static void completedJoinControl() throws InterruptedException {
        var scope = new Scope();
        try {
            try (scope) {
                Child done = scope.start("completed child", () -> {});
                scope.join(done);
                Thread.currentThread().interrupt();
                scope.join(done);
                throw new AssertionError("masked completed join interruption");
            }
        } catch (InterruptedException e) {
            check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted()
                    && e.getSuppressed().length == 0, "completed join IE/cleanup");
            allTerminated(scope, 1);
        }
    }

    static void lateCleanupControl(boolean withPrimary) throws InterruptedException {
        var scope = new Scope(true);
        var primary = new IllegalStateException("controller primary sentinel");
        try {
            try (scope) {
                scope.join(scope.start("completed child", () -> {}));
                if (withPrimary) throw primary;
            }
            throw new AssertionError("masked late cleanup interruption");
        } catch (RuntimeException | AssertionError e) {
            Throwable cleanup = e;
            if (withPrimary) {
                check(e == primary && e.getSuppressed().length == 1, "late cleanup primary/suppressed");
                cleanup = e.getSuppressed()[0];
            }
            check(cleanup instanceof AssertionError && "controller interrupted during cleanup".equals(cleanup.getMessage())
                    && cleanup.getSuppressed().length == 0 && Thread.currentThread().isInterrupted(),
                    "late cleanup error/restored status");
            allTerminated(scope, 1);
            // Deliberate test-controller flag, never main's status.
            Thread.interrupted();
        }
    }

    // R1: actual controlled IE, known independent IE, and unknown IE; exact identity.
    static void causalControls() throws InterruptedException {
        for (int kind = 0; kind < 3; kind++) {
            var scope = new Scope();
            var primary = new IllegalStateException("causal controller primary");
            var ready = new CountDownLatch(1);
            var hold = new CountDownLatch(1); // never a release gate
            var origin = new CountDownLatch(1);
            var actual = new InterruptedException[1];
            boolean[] exited = {false};
            final int mode = kind;
            Child child = null;
            try {
                try (scope) {
                    if (mode == 0) {
                        child = scope.startControlled("controlled cancellation", () -> {
                            ready.countDown();
                            try {
                                var empty = new ArrayBlockingQueue<Integer>(1);
                                // Actual queue operation; no publisher in this scope.
                                scope.interruptible(() -> empty.poll(remaining(scope), NS));
                                throw new AssertionError("closed queue operation returned");
                            } catch (InterruptedException error) {
                                actual[0] = error;
                                throw error;
                            } finally { exited[0] = true; }
                        });
                    } else {
                        child = scope.start("deferred interruption", () -> {
                            try {
                                Thread.currentThread().interrupt(); // independent, before abort
                                try {
                                    origin.await(scope.left(), TimeUnit.NANOSECONDS);
                                    throw new AssertionError("missing original IE");
                                } catch (InterruptedException error) {
                                    actual[0] = error;
                                    if (mode == 1) scope.independent(error);
                                }
                                ready.countDown();
                                try {
                                    check(!hold.await(scope.left(), TimeUnit.NANOSECONDS), "hold opened");
                                    throw new AssertionError("cleanup interrupt missing");
                                } catch (InterruptedException cleanup) {
                                    check(cleanup != actual[0], "distinct actual cleanup IE");
                                    throw actual[0]; // deliver original only after teardown request
                                }
                            } finally { exited[0] = true; }
                        });
                    }
                    scope.await(ready);
                    throw primary;
                }
            } catch (IllegalStateException error) {
                check(error == primary && child != null && child.thread.getState() == Thread.State.TERMINATED
                        && actual[0] != null && child.failure == actual[0] && child.cleanupRequested
                        && exited[0] && hold.getCount() == 1 && origin.getCount() == 1
                        && !Thread.currentThread().isInterrupted(), "actual causal body and primary");
                Throwable[] suppressed = error.getSuppressed();
                if (mode == 0) {
                    check(child.cancelledByCleanup() && suppressed.length == 0, "known cancellation is not independent failure");
                } else {
                    check(!child.cancelledByCleanup() && suppressed.length == 1
                            && suppressed[0].getCause() == actual[0]
                            && suppressed[0].getMessage().contains(mode == 1
                                ? "independent interruption" : "interruption attribution unknown"),
                            "original distinct/unknown IE retained exactly once");
                }
            }
        }
    }

    public static void main(String[] args) throws InterruptedException {
        causalControls();
        r01(); r02(); r03(); r04();
        try (var s = new Scope()) {
            s.join(s.start("H01 checkpoint", BlockingQueueProbe::checkpointControl));
            s.join(s.start("H02 completed join", BlockingQueueProbe::completedJoinControl));
            s.join(s.start("H03 interrupted cleanup", BlockingQueueProbe::interruptedCleanupControl));
            s.join(s.start("H04 late cleanup", () -> lateCleanupControl(false)));
            s.join(s.start("H05 independent failure", BlockingQueueProbe::primaryControl));
            s.join(s.start("H06 abort", BlockingQueueProbe::abortControl));
            allTerminated(s, 6);
        }
        checkControllerInterrupt();
    }
}
