// Theory: knowledge/03-concurrency/countdown-latch.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class LatchProbe {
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
        boolean reported; // controller only
        Child(String name, Action action) {
            thread = new Thread(() -> {
                try { action.run(); } catch (Throwable e) { failure = e; }
            }, name);
        }
    }
    static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted; // written only in cleanup; no normal payload publication
        final List<Child> children = new ArrayList<>();
        final List<CountDownLatch> gates = new ArrayList<>();
        private final boolean injectLateInterrupt;
        Scope() { this(false); }
        // Test-only injection; true is used only by an isolated test controller.
        Scope(boolean injectLateInterrupt) { this.injectLateInterrupt = injectLateInterrupt; }
        long left() { return Math.max(0, TimeUnit.SECONDS.toNanos(5) - (System.nanoTime() - started)); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1); gates.add(gate); return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            checkControllerInterrupt();
            check(gate.await(left(), TimeUnit.NANOSECONDS), "checkpoint timeout");
            checkControllerInterrupt();
        }
        Child start(String name, Action action) {
            var child = new Child(name, action); children.add(child);
            try { child.thread.start(); }
            catch (RuntimeException | Error failure) { children.remove(child); throw failure; }
            return child;
        }
        void join(Child child) throws InterruptedException {
            checkControllerInterrupt();
            boolean terminated = child.thread.join(Duration.ofNanos(left()));
            checkControllerInterrupt();
            check(terminated, "join timeout");
            check(child.thread.getState() == Thread.State.TERMINATED && !child.thread.isAlive(), "not terminated");
            if (child.failure != null && !child.reported) {
                child.reported = true;
                throw new AssertionError("child failed", child.failure);
            }
        }
        static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            first.addSuppressed(next); return first;
        }
        @Override public void close() {
            long cleanupStarted = System.nanoTime();
            aborted = true;
            for (var gate : gates) gate.countDown();
            for (var child : children) if (child.thread.isAlive()) child.thread.interrupt();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            try {
                for (var child : children) {
                    while (child.thread.isAlive()) {
                        long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - cleanupStarted);
                        if (remaining <= 0) break;
                        try { child.thread.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (child.thread.getState() != Thread.State.TERMINATED) {
                        error = append(error, new AssertionError("cleanup did not confirm termination"));
                    } else if (child.failure != null && !child.reported) {
                        child.reported = true;
                        error = append(error, new AssertionError("child failed during scope", child.failure));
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

    static void preinterrupt(boolean open, boolean timed) throws InterruptedException {
        var latch = new CountDownLatch(open ? 0 : 1);
        checkControllerInterrupt();
        Thread.currentThread().interrupt(); // isolated participant; no controller flag injection
        try {
            if (timed) latch.await(-67, NS);
            else latch.await();
            throw new AssertionError("preinterrupted await returned normally");
        } catch (InterruptedException expected) {
            check(!Thread.currentThread().isInterrupted(), "await must clear status before cleanup");
            check(latch.getCount() == (open ? 0 : 1), "interrupt preserves count");
        }
    }

    static void r01() throws InterruptedException {
        expect(IllegalArgumentException.class, () -> new CountDownLatch(-1));
        var zero = new CountDownLatch(0);
        zero.await();
        check(zero.getCount() == 0 && zero.await(0, NS) && zero.await(-67, NS)
                && zero.await(10, TimeUnit.MILLISECONDS), "initial open");
        zero.countDown(); zero.countDown();
        check(zero.getCount() == 0, "open no-op");
        var two = new CountDownLatch(2);
        check(two.getCount() == 2 && !two.await(0, NS) && !two.await(-67, NS)
                && !two.await(10, TimeUnit.MILLISECONDS) && two.getCount() == 2, "closed outcomes");
        two.countDown();
        check(two.getCount() == 1 && !two.await(0, NS), "first event");
        two.countDown();
        two.await();
        check(two.getCount() == 0 && two.await(0, NS), "second event opens");
        two.countDown();
        var fresh = new CountDownLatch(2);
        check(two.getCount() == 0 && fresh.getCount() == 2 && !fresh.await(0, NS), "fresh independent latch");
        try (var scope = new Scope()) {
            for (boolean open : new boolean[]{false, true}) {
                for (boolean timed : new boolean[]{false, true}) {
                    scope.join(scope.start("isolated preinterrupt", () -> preinterrupt(open, timed)));
                }
            }
        }
        checkControllerInterrupt();
        System.out.println("R01 count/await/independence/preinterrupt matrix=OK");
    }

    enum Outcome { SUCCESS, FAILED, CANCELLED_IE }
    static final class Slot {
        Outcome outcome; // ordinary; one writer, read after successful done await
        int value;
        Throwable error;
    }
    static final class Batch {
        int config; // ordinary; controller writes after participants started, before start signal
        final Slot a = new Slot(), b = new Slot();
    }

    static void producer(Scope scope, Batch batch, Slot slot, int offset,
                         CountDownLatch ready, CountDownLatch start,
                         CountDownLatch done, CountDownLatch tail) throws InterruptedException {
        try {
            ready.countDown();
            scope.await(start);
            check(!scope.aborted, "aborted start is not permission to report success");
            slot.value = batch.config + offset;
            slot.outcome = Outcome.SUCCESS;
        } catch (InterruptedException | RuntimeException | Error unexpected) {
            slot.error = unexpected;
            slot.outcome = Outcome.FAILED;
            throw unexpected;
        } finally {
            done.countDown(); // once per actual started attempt; no cleanup signal
        }
        scope.await(tail); // permission only, no further result writes
        check(!scope.aborted, "aborted tail");
    }

    static void checkPair(Batch batch) {
        check(batch.a.outcome == Outcome.SUCCESS && batch.b.outcome == Outcome.SUCCESS
                && batch.a.value == 67 && batch.b.value == 68
                && batch.a.error == null && batch.b.error == null, "published distinct outcomes");
    }

    static void r02() throws InterruptedException {
        try (var scope = new Scope()) {
            var batch = new Batch();
            var ready = new CountDownLatch(2);
            var observerReady = new CountDownLatch(1);
            var start = scope.gate();
            var done = new CountDownLatch(2);
            var tail = scope.gate();
            var observed = new CountDownLatch(1);
            Child a = scope.start("producer A", () -> producer(scope, batch, batch.a, 0, ready, start, done, tail));
            Child b = scope.start("producer B", () -> producer(scope, batch, batch.b, 1, ready, start, done, tail));
            Child o = scope.start("observer O", () -> {
                observerReady.countDown(); // intent, not queue membership
                scope.await(done);
                checkPair(batch); // O reads after target await, no producer join
                observed.countDown();
            });
            scope.await(ready);
            scope.await(observerReady);
            batch.config = 67;
            start.countDown();
            scope.await(done);
            checkPair(batch); // controller reads before O confirmation or any join
            scope.await(observed);
            scope.join(o); // O has read, no producer join yet
            check(done.getCount() == 0 && done.await(0, NS) && tail.getCount() == 1,
                    "both observers and late await, tail still closed");
            tail.countDown();
            scope.join(a);
            scope.join(b);
            allTerminated(scope, 3);
        }
        System.out.println("R02 start/config/done/observers before producer joins: A=67 B=68; OK");
    }

    static void cancelledObserver(Scope scope, CountDownLatch latch, CountDownLatch intent,
                                  Slot outcome) throws InterruptedException {
        intent.countDown();
        try {
            boolean opened = latch.await(scope.left(), NS);
            throw new AssertionError("cancelled observer returned normally: " + opened);
        } catch (InterruptedException expected) {
            check(!Thread.currentThread().isInterrupted(), "cancelled await clears flag at catch");
            outcome.error = expected;
            outcome.outcome = Outcome.CANCELLED_IE;
        }
    }

    static void attempt(Slot slot, CountDownLatch done, RuntimeException sentinel) {
        try {
            if (sentinel != null) throw sentinel;
            slot.value = 67;
            slot.outcome = Outcome.SUCCESS;
        } catch (RuntimeException | Error failure) {
            slot.error = failure;
            slot.outcome = Outcome.FAILED;
            if (failure != sentinel) throw failure;
        } finally {
            done.countDown();
        }
    }

    static void r03() throws InterruptedException {
        try (var scope = new Scope()) {
            var latch = new CountDownLatch(1);
            var intent = new CountDownLatch(1);
            var result = new Slot();
            Child o = scope.start("cancelled observer", () -> cancelledObserver(scope, latch, intent, result));
            scope.await(intent);
            o.thread.interrupt(); // no opening and no second interrupt on normal path
            scope.join(o);
            check(result.outcome == Outcome.CANCELLED_IE && result.error instanceof InterruptedException
                    && latch.getCount() == 1 && !latch.await(0, NS), "cancelled while still closed");
            latch.countDown();
            check(latch.getCount() == 0 && latch.await(0, NS), "distinct controller observer passes");
            allTerminated(scope, 1);
        }
        try (var scope = new Scope()) {
            var done = new CountDownLatch(2);
            var good = new Slot();
            var bad = new Slot();
            var sentinel = new IllegalStateException("expected business failure");
            Child a = scope.start("successful attempt", () -> attempt(good, done, null));
            Child b = scope.start("failed attempt", () -> attempt(bad, done, sentinel));
            scope.await(done);
            check(done.getCount() == 0 && good.outcome == Outcome.SUCCESS && good.value == 67
                    && good.error == null && bad.outcome == Outcome.FAILED && bad.error == sentinel,
                    "terminal attempts include explicit failure");
            boolean batchSuccess = good.outcome == Outcome.SUCCESS && bad.outcome == Outcome.SUCCESS;
            check(!batchSuccess, "done does not imply overall success");
            scope.join(a);
            scope.join(b);
            allTerminated(scope, 2);
        }
        System.out.println("R03 cancelled observer leaves count1; done0 includes failed attempt; OK");
    }

    static void allTerminated(Scope scope, int expectedCount) {
        check(scope.children.size() == expectedCount, "registered child count");
        for (Child child : scope.children) {
            check(!child.thread.isAlive() && child.thread.getState() == Thread.State.TERMINATED,
                    "control cleanup termination");
        }
    }

    // A lone reported failure is not a second cleanup failure. A distinct one is.
    static void failureControl(boolean secondaryFailure) throws InterruptedException {
        var scope = new Scope();
        var sentinel = new IllegalStateException("worker sentinel");
        var secondary = new IllegalArgumentException("cleanup peer sentinel");
        AssertionError primary = null;
        try {
            try (scope) {
                if (secondaryFailure) {
                    var ready = new CountDownLatch(1); var release = scope.gate();
                    scope.start("cleanup peer", () -> {
                        ready.countDown();
                        try { scope.await(release); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        throw secondary;
                    });
                    scope.await(ready);
                }
                Child broken = scope.start("failure", () -> { throw sentinel; });
                try { scope.join(broken); }
                catch (AssertionError e) { primary = e; throw e; }
                throw new AssertionError("masked child failure");
            }
        } catch (AssertionError e) {
            check(e == primary && e.getCause() == sentinel, "primary identity/cause");
            Throwable[] suppressed = e.getSuppressed();
            if (secondaryFailure) {
                check(suppressed.length == 1 && suppressed[0].getCause() == secondary
                        && suppressed[0].getSuppressed().length == 0, "distinct secondary failure");
            } else {
                check(suppressed.length == 0, "duplicate reported failure");
            }
            allTerminated(scope, secondaryFailure ? 2 : 1);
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

    static void interruptionControl() throws InterruptedException {
        var scope = new Scope(); var ready = new CountDownLatch(1); var release = scope.gate(); var never = new CountDownLatch(1);
        try {
            try (scope) {
                scope.start("peer", () -> {
                    ready.countDown();
                    try { scope.await(release); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                });
                scope.await(ready); Thread.currentThread().interrupt(); scope.await(never);
                throw new AssertionError("masked controller interruption");
            }
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted() && e.getSuppressed().length == 0, "IE propagation/cleanup");
            for (Child child : scope.children) check(child.thread.getState() == Thread.State.TERMINATED, "interrupt cleanup");
        }
    }
    public static void main(String[] args) throws InterruptedException {
        r01(); r02(); r03();
        failureControl(false); failureControl(true);
        try (var scope = new Scope()) {
            scope.join(scope.start("await interrupt control", LatchProbe::interruptionControl));
            scope.join(scope.start("completed join control", LatchProbe::completedJoinControl));
            scope.join(scope.start("late cleanup control", () -> lateCleanupControl(false)));
            scope.join(scope.start("late cleanup primary control", () -> lateCleanupControl(true)));
        }
        checkControllerInterrupt();
    }
}
