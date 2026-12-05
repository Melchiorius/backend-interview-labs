package labs.concurrency;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

class BoundedBlockingQueueTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private interface Action { void run() throws InterruptedException; }
    private static void expect(Class<? extends Throwable> type, Action action) throws InterruptedException {
        Throwable actual = null;
        try { action.run(); } catch (Throwable failure) { actual = failure; }
        if (actual instanceof InterruptedException e && type != InterruptedException.class) throw e;
        check(actual != null && actual.getClass() == type, "expected " + type.getSimpleName());
    }

    private static void checkControllerInterrupt() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }

    // Each child owns its failure slot; the controller reads it only after termination.
    private static final class Child {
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
            thread.setDaemon(true); // containment ONLY; unconfirmed termination still fails
        }
    }
    private static final class Scope implements AutoCloseable {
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

    private static final TimeUnit NS = TimeUnit.NANOSECONDS;

    private static long remaining(Scope s) {
        long left = s.left();
        check(left > 0, "work budget exhausted");
        return left;
    }
    // Only permission gates are released by cleanup, never intent/ack checkpoints.
    private static boolean permitted(Scope s, CountDownLatch gate) throws InterruptedException {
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
    private static void active(Scope s) throws InterruptedException {
        s.pending();
        check(!s.aborted, "aborted before operation");
        remaining(s);
    }

    private static final class Payload { int value; }

    @Test
    void t01FifoCapacityAndValidation() throws InterruptedException {
        try (var s = new Scope()) {
            s.join(s.startControlled("T01 FIFO", () -> {
                active(s);
                var queue = new BoundedBlockingQueue<Integer>(2);
                s.interruptible(() -> { queue.put(67); return null; });
                active(s);
                s.interruptible(() -> { queue.put(7); return null; });
                active(s);
                check(queue.size() == 2 && queue.capacity() == 2, "capacity");
                active(s);
                check(s.interruptible(queue::take) == 67, "FIFO first");
                active(s);
                check(s.interruptible(queue::take) == 7, "FIFO second");
                active(s);
                check(queue.size() == 0, "empty after FIFO");
                expect(IllegalArgumentException.class, () -> new BoundedBlockingQueue<Integer>(0));
                var valid = new BoundedBlockingQueue<Integer>(1);
                active(s);
                expect(NullPointerException.class, () -> valid.put(null));
                check(valid.size() == 0, "validation leaves queue empty");
            }));
            allTerminated(s, 1);
        }
    }

    @Test
    void t02EmptyConsumerIntentAndPayloadPublication() throws InterruptedException {
        try (var s = new Scope()) {
            var queue = new BoundedBlockingQueue<Payload>(1);
            var intent = new CountDownLatch(1);
            var permit = s.gate();
            boolean[] sent = {false}, read = {false};
            int[] result = {0};
            Child consumer = s.startControlled("T02 consumer", () -> {
                active(s);
                intent.countDown();
                Payload value = s.interruptible(queue::take);
                int actual = value.value; // read inside consumer before report/join
                check(actual == 67, "ordinary payload via monitor");
                result[0] = actual;
                read[0] = true;
                check(queue.size() == 0, "quiescent size in worker");
            });
            Child producer = s.startControlled("T02 producer", () -> {
                if (!permitted(s, permit)) return;
                active(s);
                var value = new Payload();
                value.value = 67;
                s.interruptible(() -> { queue.put(value); return null; });
                sent[0] = true;
            });
            s.await(intent);
            permit.countDown(); // before payload write, not an inbound helper for consumer
            s.join(producer); s.join(consumer);
            check(sent[0] && read[0] && result[0] == 67, "actual transfer");
            allTerminated(s, 2);
        }
    }

    @Test
    void t03FullProducerIntentAndComplementaryRemovals() throws InterruptedException {
        try (var s = new Scope()) {
            var queue = new BoundedBlockingQueue<Integer>(1);
            s.join(s.startControlled("T03 initial fill", () -> {
                active(s);
                s.interruptible(() -> { queue.put(7); return null; });
                check(queue.size() == 1, "initial full");
            }));
            var intent = new CountDownLatch(1);
            var permit = s.gate();
            boolean[] sent = {false}, received = {false};
            Child producer = s.startControlled("T03 producer", () -> {
                active(s);
                intent.countDown();
                s.interruptible(() -> { queue.put(67); return null; });
                sent[0] = true;
            });
            Child remover = s.startControlled("T03 remover", () -> {
                if (!permitted(s, permit)) return;
                active(s);
                check(s.interruptible(queue::take) == 7, "initial element");
                active(s);
                check(s.interruptible(queue::take) == 67 && queue.size() == 0, "later element");
                received[0] = true;
            });
            s.await(intent);
            permit.countDown();
            s.join(producer); s.join(remover);
            check(sent[0] && received[0], "actual put/two takes");
            allTerminated(s, 3);
        }
    }

    private static void preinterrupt(Scope s, boolean put, boolean available) throws InterruptedException {
        active(s);
        var queue = new BoundedBlockingQueue<Integer>(1);
        if (put != available) queue.put(7); // full for false put or available take
        checkControllerInterrupt();
        Thread.currentThread().interrupt();
        if (available) {
            if (put) queue.put(67);
            else check(queue.take() == 7, "fast take");
            check(Thread.currentThread().isInterrupted(), "fast path preserves flag");
            check(Thread.interrupted() && !Thread.interrupted(), "clear only deliberate flag");
            check(queue.size() == (put ? 1 : 0), "fast path mutation");
            if (put) check(queue.take() == 67, "fast put value");
        } else {
            if (put) expect(InterruptedException.class, () -> queue.put(67));
            else expect(InterruptedException.class, queue::take);
            check(!Thread.currentThread().isInterrupted(), "wait IE clears flag");
            check(queue.size() == (put ? 1 : 0), "false guard no mutation");
            if (put) check(queue.take() == 7, "original head retained");
        }
    }

    @Test
    void t04PreinterruptFalseGuardsAndAvailableFastPaths() throws InterruptedException {
        try (var s = new Scope()) {
            for (boolean put : new boolean[]{false, true}) {
                for (boolean available : new boolean[]{false, true}) {
                    s.join(s.start("T04 isolated flag", () -> preinterrupt(s, put, available)));
                }
            }
            allTerminated(s, 4);
        }
    }

    private static void isolated(Action action) throws InterruptedException {
        try (var s = new Scope()) {
            s.join(s.start("isolated test controller", action));
            allTerminated(s, 1);
        }
    }

    @Test void h01PreinterruptedCheckpoint() throws InterruptedException { isolated(BoundedBlockingQueueTest::checkpointControl); }
    @Test void h02CompletedJoinPendingFlag() throws InterruptedException { isolated(BoundedBlockingQueueTest::completedJoinControl); }
    @Test void h03InterruptedCleanupLiveParticipant() throws InterruptedException { isolated(BoundedBlockingQueueTest::interruptedCleanupControl); }
    @Test void h04LateCleanupInterrupt() throws InterruptedException { isolated(() -> lateCleanupControl(false)); }
    @Test void h05IndependentFailureSuppression() throws InterruptedException { isolated(BoundedBlockingQueueTest::primaryControl); }
    @Test void h06AbortPermissionAndFalseGuard() throws InterruptedException { isolated(BoundedBlockingQueueTest::abortControl); }

    // H01: pending flag before even an already-open checkpoint.
    private static void checkpointControl() throws InterruptedException {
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
    private static void cancelledTake(Scope s, BoundedBlockingQueue<Integer> queue,
                              CountDownLatch intent, boolean[] cancelled) throws InterruptedException {
        active(s);
        intent.countDown();
        try {
            queue.take();
            throw new AssertionError("false guard returned normally");
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted(), "IE clears status");
            check(queue.size() == 0, "no queue mutation");
            cancelled[0] = true;
        }
    }

    private static void interruptedCleanupControl() throws InterruptedException {
        var s = new Scope();
        var queue = new BoundedBlockingQueue<Integer>(1);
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
            check(s.aborted && cancelled[0], "actual cancellation without enabling actor");
        } finally {
            Thread.interrupted(); // isolated deliberate controller flag
        }
    }

    private static void abortControl() throws InterruptedException {
        var s = new Scope();
        var intent = new CountDownLatch(1);
        var permission = s.gate();
        boolean[] attempted = {false}, aborted = {false};
        var queue = new BoundedBlockingQueue<Integer>(1);
        try (s) {
            s.startControlled("permission abort", () -> {
                intent.countDown();
                if (!permitted(s, permission)) {
                    aborted[0] = s.aborted;
                    return;
                }
                active(s);
                attempted[0] = true;
                queue.put(67);
            });
            s.await(intent);
        }
        allTerminated(s, 1);
        check(s.aborted && aborted[0] && !attempted[0], "abort precedes permission/business");
        try (var other = new Scope()) {
            var empty = new BoundedBlockingQueue<Integer>(1);
            var waiting = new CountDownLatch(1);
            boolean[] cancelled = {false};
            Child child = other.start("false guard cancellation", () -> cancelledTake(other, empty, waiting, cancelled));
            other.await(waiting);
            other.abortAndWake();
            other.join(child);
            check(other.aborted && cancelled[0], "actual false-guard IE without enabling actor");
            allTerminated(other, 1);
        }
    }

    // H05: controller primary and independent worker failure during cleanup.
    private static void primaryControl() throws InterruptedException {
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

    private static void allTerminated(Scope scope, int expectedCount) {
        check(scope.children.size() == expectedCount, "registered child count");
        for (Child child : scope.children) {
            check(!child.thread.isAlive() && child.thread.getState() == Thread.State.TERMINATED,
                    "control cleanup termination");
        }
    }

    private static void completedJoinControl() throws InterruptedException {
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

    private static void lateCleanupControl(boolean withPrimary) throws InterruptedException {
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

    @Test void h07CausalInterruption() throws InterruptedException { isolated(BoundedBlockingQueueTest::causalControls); }

    // R1: actual controlled IE, known independent IE, and unknown IE; exact identity.
    private static void causalControls() throws InterruptedException {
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
                                var empty = new BoundedBlockingQueue<Integer>(1);
                                // Actual queue operation; no producer in this scope.
                                // Like cancelledTake, this controlled take has a bounded owner cleanup.
                                scope.interruptible(empty::take);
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


}
