// Theory: knowledge/03-concurrency/lock-support.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public class ParkProbe {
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
        volatile boolean aborted; // written only in cleanup; no normal payload publication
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
                    LockSupport.unpark(child.thread);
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

    enum Result { RETURNED, READY, CANCELLED, ABORT, TIMEOUT }
    static final class Observation {
        Result result;
        int value;
        boolean preserved;
        boolean falseRecheck;
        boolean businessRead;
        boolean targetParkCalled;
    }
    static final class Stage {
        volatile int phase; // 0 initial, 1 intent, 2 permission
    }
    static final class Message {
        int payload;
        volatile boolean ready;
    }
    static long remaining(Scope s) {
        long left = s.left();
        check(left > 0, "work budget exhausted");
        return left;
    }
    // Practical mitigation only: warm the API and time source before the handshake.
    static void warm() {
        LockSupport.parkNanos(0);
        LockSupport.parkNanos(ParkProbe.class, 0);
        LockSupport.unpark(null);
        Thread.onSpinWait();
        System.nanoTime();
    }
    static void awaitIntent(Scope s, Stage stage) throws InterruptedException {
        for (;;) {
            checkControllerInterrupt();
            check(!s.aborted, "controller aborted");
            remaining(s);
            if (stage.phase == 1) return;
            Thread.onSpinWait();
        }
    }
    static void stagedPark(Scope s, Stage stage, Observation out) {
        warm();
        stage.phase = 1;
        for (;;) {
            if (s.aborted) { out.result = Result.ABORT; return; }
            if (Thread.currentThread().isInterrupted()) {
                out.result = s.aborted ? Result.ABORT : Result.CANCELLED; return;
            }
            long left = remaining(s);
            if (stage.phase == 2) {
                out.targetParkCalled = true;
                LockSupport.parkNanos(stage, left);
                if (s.aborted) { out.result = Result.ABORT; return; }
                if (Thread.currentThread().isInterrupted()) {
                    out.result = s.aborted ? Result.ABORT : Result.CANCELLED;
                    return;
                }
                remaining(s);
                out.result = Result.RETURNED;
                return;
            }
            Thread.onSpinWait();
        }
    }
    static void r01() throws InterruptedException {
        warm();
        try (var s = new Scope()) {
            var stage = new Stage();
            var out = new Observation();
            Child child = s.start("early ordering", () -> stagedPark(s, stage, out));
            awaitIntent(s, stage);
            LockSupport.unpark(child.thread);
            LockSupport.unpark(child.thread);
            stage.phase = 2;
            s.join(child);
            check(stage.phase == 2 && out.targetParkCalled && out.result == Result.RETURNED, "staged target returned");
            allTerminated(s, 1);
        }
        System.out.println("R01 early-order=true");
    }

    // Ordinary payload read is inside the reader, before its report and termination.
    // The intent and false-recheck signals travel reader -> controller only.
    static void guarded(Scope s, Message message, Observation out, CountDownLatch intent,
                        CountDownLatch falseAck, long targetBudget) {
        long started = System.nanoTime();
        boolean attemptedPark = false;
        boolean intentSent = false;
        for (;;) {
            if (s.aborted) { out.result = Result.ABORT; return; }
            if (Thread.currentThread().isInterrupted()) {
                out.preserved = Thread.currentThread().isInterrupted();
                // Observing the cleanup interrupt follows the prior abort write.
                // Recheck abort rather than misclassifying that controlled exit as cancellation.
                out.result = s.aborted ? Result.ABORT : Result.CANCELLED;
                return;
            }
            if (message.ready) {
                remaining(s); // global harness deadline is distinct from the target timeout
                out.value = message.payload;
                out.businessRead = true;
                out.result = Result.READY;
                return;
            }
            if (!intentSent) {
                intent.countDown();
                intentSent = true;
            }
            if (attemptedPark && falseAck != null && !out.falseRecheck) {
                out.falseRecheck = true;
                falseAck.countDown();
            }
            long workLeft = remaining(s);
            long targetLeft = targetBudget - (System.nanoTime() - started);
            if (targetLeft <= 0) { out.result = Result.TIMEOUT; return; }
            // A finite slice also permits rechecking if an intervening operation consumed a signal.
            long parkFor = Math.min(TimeUnit.MILLISECONDS.toNanos(50), Math.min(workLeft, targetLeft));
            check(parkFor > 0, "positive timed park only");
            LockSupport.parkNanos(message, parkFor);
            attemptedPark = true;
        }
    }
    static void r02() throws InterruptedException {
        try (var s = new Scope()) {
            var message = new Message();
            var out = new Observation();
            var intent = new CountDownLatch(1);
            var falseAck = new CountDownLatch(1);
            Child reader = s.start("one-shot reader", () ->
                    guarded(s, message, out, intent, falseAck, TimeUnit.SECONDS.toNanos(8)));
            s.await(intent);
            check(!message.ready, "irrelevant signal while false");
            LockSupport.unpark(reader.thread);
            s.await(falseAck);
            check(!message.ready, "false acknowledgement before publication");
            message.payload = 67;
            message.ready = true;
            LockSupport.unpark(reader.thread);
            s.join(reader);
            check(out.result == Result.READY && out.businessRead && out.value == 67 && out.falseRecheck,
                    "actual false recheck and business payload");
            allTerminated(s, 1);
        }
        System.out.println("R02 payload=67 false-recheck=true");
    }

    static void isolatedInterrupt(Scope s) throws InterruptedException {
        warm();
        checkControllerInterrupt();
        long left = remaining(s);
        Thread current = Thread.currentThread();
        current.interrupt();
        LockSupport.parkNanos(ParkProbe.class, left);
        check(current.isInterrupted() && current.isInterrupted(), "park preserves deliberate status");
        check(Thread.interrupted() && !Thread.interrupted(), "isolated deliberate clear");
    }
    static void r03() throws InterruptedException {
        try (var s = new Scope()) {
            s.join(s.start("isolated preinterrupt", () -> isolatedInterrupt(s)));
            allTerminated(s, 1);
        }
        System.out.println("R03 interrupt-preserved=true cleared=true");
    }

    static void r04() throws InterruptedException {
        try (var s = new Scope()) {
            var message = new Message();
            var out = new Observation();
            var intent = new CountDownLatch(1);
            Child child = s.start("cancel reader", () ->
                    guarded(s, message, out, intent, null, TimeUnit.SECONDS.toNanos(8)));
            s.await(intent);
            child.thread.interrupt();
            s.join(child);
            check(out.result == Result.CANCELLED && out.preserved && !message.ready && !out.businessRead,
                    "cancellation is not business readiness");
            allTerminated(s, 1);
        }
        try (var s = new Scope()) {
            var message = new Message();
            var out = new Observation();
            var intent = new CountDownLatch(1);
            Child child = s.start("abort reader", () ->
                    guarded(s, message, out, intent, null, TimeUnit.SECONDS.toNanos(8)));
            s.await(intent);
            s.abortAndWake();
            s.join(child);
            check(s.aborted && out.result == Result.ABORT && !message.ready && !out.businessRead,
                    "abort before wake without fabricated readiness");
            allTerminated(s, 1);
        }
        System.out.println("R04 cancelled=true business=false");
    }

    static void boundaries() throws InterruptedException {
        checkControllerInterrupt();
        LockSupport.unpark(null);
        for (long nanos : new long[]{0, -67}) {
            LockSupport.parkNanos(nanos);
            LockSupport.parkNanos(ParkProbe.class, nanos);
        }
        long past = System.currentTimeMillis() - 1000;
        LockSupport.parkUntil(past);
        LockSupport.parkUntil(ParkProbe.class, past);
        expect(NullPointerException.class, () -> LockSupport.getBlocker(null));
        checkControllerInterrupt();
    }
    static void r05() throws InterruptedException {
        try (var s = new Scope()) {
            s.join(s.start("boundary controls", ParkProbe::boundaries));
            allTerminated(s, 1);
        }
        try (var s = new Scope()) {
            var message = new Message();
            var out = new Observation();
            var intent = new CountDownLatch(1);
            Child child = s.start("target timeout", () ->
                    guarded(s, message, out, intent, null, TimeUnit.MILLISECONDS.toNanos(20)));
            s.await(intent);
            s.join(child);
            check(out.result == Result.TIMEOUT && !message.ready && !out.businessRead,
                    "observed target timeout, not readiness");
            allTerminated(s, 1);
        }
        System.out.println("R05 timeout=true boundary-controls=true");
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

    // H03: actual live participant cannot complete normally before abort.
    static void interruptedCleanupControl() throws InterruptedException {
        var s = new Scope();
        var message = new Message();
        var out = new Observation();
        var intent = new CountDownLatch(1);
        try {
            try (s) {
                Child child = s.start("live cleanup reader", () ->
                        guarded(s, message, out, intent, null, TimeUnit.SECONDS.toNanos(8)));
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
            check(out.result == Result.ABORT && !message.ready && !out.businessRead, "real cleanup abort");
        } finally {
            Thread.interrupted(); // isolated deliberate controller flag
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

    // H06: no permission granted; abort must release staging without target success.
    static void stagingAbortControl() throws InterruptedException {
        var s = new Scope();
        var stage = new Stage();
        var out = new Observation();
        try (s) {
            s.start("abort staging", () -> stagedPark(s, stage, out));
            awaitIntent(s, stage);
            check(stage.phase == 1, "no target permission");
        }
        allTerminated(s, 1);
        check(s.aborted && stage.phase == 1 && !out.targetParkCalled && out.result == Result.ABORT, "staging abort before target");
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
                                scope.await(hold);
                                throw new AssertionError("closed hold passed");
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
        r01(); r02(); r03(); r04(); r05();
        try (var s = new Scope()) {
            s.join(s.start("H01 checkpoint", ParkProbe::checkpointControl));
            s.join(s.start("H02 completed join", ParkProbe::completedJoinControl));
            s.join(s.start("H03 interrupted cleanup", ParkProbe::interruptedCleanupControl));
            s.join(s.start("H04 late cleanup", () -> lateCleanupControl(false)));
            s.join(s.start("H05 independent failure", ParkProbe::primaryControl));
            s.join(s.start("H06 staging abort", ParkProbe::stagingAbortControl));
            allTerminated(s, 6);
        }
        checkControllerInterrupt();
    }
}
