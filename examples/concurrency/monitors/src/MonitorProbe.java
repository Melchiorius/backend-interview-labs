// Theory: knowledge/03-concurrency/monitors.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MonitorProbe {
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
        final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        final long cleanupEnd = end + TimeUnit.SECONDS.toNanos(3);
        final List<Child> children = new ArrayList<>();
        final List<CountDownLatch> gates = new ArrayList<>();
        private final boolean injectLateInterrupt;
        Scope() { this(false); }
        // Test-only injection; true is used only by an isolated test controller.
        Scope(boolean injectLateInterrupt) { this.injectLateInterrupt = injectLateInterrupt; }
        long left() { return Math.max(0, end - System.nanoTime()); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1); gates.add(gate); return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            check(gate.await(left(), TimeUnit.NANOSECONDS), "checkpoint timeout");
        }
        Child start(String name, Action action) {
            var child = new Child(name, action); children.add(child); child.thread.start(); return child;
        }
        void join(Child child) throws InterruptedException {
            checkControllerInterrupt();
            boolean terminated = child.thread.join(Duration.ofNanos(left()));
            checkControllerInterrupt();
            check(terminated, "join timeout");
            check(child.thread.getState() == Thread.State.TERMINATED && !child.thread.isAlive(), "not terminated");
            if (child.failure != null) {
                child.reported = true;
                throw new AssertionError("child failed", child.failure);
            }
        }
        static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            first.addSuppressed(next); return first;
        }
        @Override public void close() {
            for (var gate : gates) gate.countDown();
            for (var child : children) if (child.thread.isAlive()) child.thread.interrupt();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            try {
                for (var child : children) {
                    while (child.thread.isAlive()) {
                        long remaining = cleanupEnd - System.nanoTime();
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

    record Key(int value) {}
    static class Base {
        synchronized boolean instance() { return Thread.holdsLock(this); }
        static synchronized boolean declaring() {
            return Thread.holdsLock(Base.class) && !Thread.holdsLock(Derived.class);
        }
        synchronized void fail(RuntimeException sentinel) { throw sentinel; }
    }
    static final class Derived extends Base {
        @Override boolean instance() { return Thread.holdsLock(this); }
    }
    static Object evaluate(Object lock, int[] calls) { calls[0]++; return lock; }
    static Object failExpression(RuntimeException sentinel) { throw sentinel; }

    static void r01() throws InterruptedException {
        Key first = new Key(67), equal = new Key(67), alias = first;
        check(first.equals(equal) && first != equal && !Thread.holdsLock(first), "identity setup");
        synchronized (first) {
            check(Thread.holdsLock(alias) && !Thread.holdsLock(equal), "identity, not equals");
        }
        check(!Thread.holdsLock(first), "identity release");
        Base base = new Base(), other = new Base(); Derived derived = new Derived();
        check(base.instance() && !Thread.holdsLock(base) && !derived.instance(), "instance/override");
        synchronized (base) { check(base.instance() && !Thread.holdsLock(other), "distinct receivers"); }
        check(Derived.declaring() && !Thread.holdsLock(Base.class), "declaring class");
        synchronized (Base.class) { check(Derived.declaring() && Thread.holdsLock(Base.class), "explicit class guard"); }
        Object m = new Object(), replacement = new Object(), current = m;
        int[] calls = {0};
        synchronized (evaluate(m, calls)) { check(calls[0] == 1 && Thread.holdsLock(m), "evaluation once"); }
        check(calls[0] == 1 && !Thread.holdsLock(m), "expression exit");
        synchronized (current) {
            current = replacement;
            check(Thread.holdsLock(m) && !Thread.holdsLock(current), "original expression identity");
        }
        check(!Thread.holdsLock(m) && !Thread.holdsLock(replacement), "original identity released");
        var sentinel = new IllegalStateException("sentinel");
        try { synchronized (failExpression(sentinel)) { throw new AssertionError("expression body executed"); } }
        catch (IllegalStateException e) { check(e == sentinel, "abrupt expression"); }
        try { base.fail(sentinel); throw new AssertionError("missing method exception"); }
        catch (IllegalStateException e) { check(e == sentinel && !Thread.holdsLock(base), "method release"); }
        try { synchronized (m) { throw sentinel; } }
        catch (IllegalStateException e) { check(e == sentinel && !Thread.holdsLock(m), "block release"); }
        synchronized (m) {
            synchronized (m) { check(Thread.holdsLock(m), "nested ownership"); }
            check(Thread.holdsLock(m), "normal outer ownership");
        }
        check(!Thread.holdsLock(m), "normal outer release");
        synchronized (m) {
            try { synchronized (m) { throw sentinel; } }
            catch (IllegalStateException e) { check(e == sentinel && Thread.holdsLock(m), "outer ownership"); }
        }
        check(!Thread.holdsLock(m), "outer release");
        Object missing = null;
        expect(NullPointerException.class, () -> { synchronized (missing) { throw new AssertionError("null body"); } });
        check(!Thread.currentThread().isInterrupted(), "controller must not enter exception probes interrupted");
        expect(IllegalMonitorStateException.class, () -> m.wait(1));
        expect(IllegalMonitorStateException.class, m::notify);
        expect(IllegalMonitorStateException.class, m::notifyAll);
        synchronized (replacement) {
            expect(IllegalMonitorStateException.class, () -> m.wait(1));
            expect(IllegalMonitorStateException.class, m::notify);
            expect(IllegalMonitorStateException.class, m::notifyAll);
        }
        synchronized (m) {
            expect(IllegalArgumentException.class, () -> m.wait(-1));
            expect(IllegalArgumentException.class, () -> m.wait(1, -1));
            expect(IllegalArgumentException.class, () -> m.wait(1, 1_000_000));
        }
        try (var scope = new Scope()) {
            Child pre = scope.start("preinterrupt", () -> {
                synchronized (m) {
                    synchronized (m) {
                        Thread.currentThread().interrupt();
                        expect(InterruptedException.class, () -> m.wait(1));
                        check(Thread.holdsLock(m) && !Thread.currentThread().isInterrupted(), "preinterrupt inner");
                    }
                    check(Thread.holdsLock(m), "preinterrupt outer");
                }
                check(!Thread.holdsLock(m), "preinterrupt exit");
            });
            scope.join(pre);
        }
        System.out.println("R01 identity/dispatch/expression/release/exceptions/preinterrupt=OK");
    }

    record WaitArgs(long millis, int nanos) {}
    static WaitArgs convert(long remaining) {
        check(remaining > 0, "positive wait duration");
        return new WaitArgs(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
    }
    static void waitFor(Object m, long remaining) throws InterruptedException {
        var args = convert(remaining); m.wait(args.millis(), args.nanos());
    }
    static final class State { boolean ready, consumed; int generation, payload; }
    static final class Result { int value; boolean cancelled; }

    static void r02() throws InterruptedException {
        try (var scope = new Scope()) {
            Object m = new Object(), aux = new Object();
            var state = new State(); var result = new Result();
            var first = scope.gate(); var second = scope.gate();
            Child worker = scope.start("guarded waiter", () -> {
                synchronized (aux) {
                    synchronized (m) {
                        synchronized (m) {
                            check(!state.ready, "initial false"); first.countDown();
                            boolean observed = false; int calls = 0;
                            while (!state.ready) {
                                if (state.generation == 1 && !observed) {
                                    check(calls > 0 && !state.consumed, "false epoch after wait");
                                    observed = true; second.countDown();
                                }
                                calls++; waitFor(m, scope.left());
                                check(Thread.holdsLock(m) && Thread.holdsLock(aux), "normal reacquisition");
                            }
                            check(state.ready && observed && calls > 0 && state.payload == 67, "true after false recheck");
                            state.consumed = true; result.value = state.payload;
                        }
                        check(Thread.holdsLock(m) && Thread.holdsLock(aux), "normal outer ownership");
                    }
                    check(!Thread.holdsLock(m) && Thread.holdsLock(aux), "normal target exit");
                }
                check(!Thread.holdsLock(aux), "aux exit");
            });
            scope.await(first);
            synchronized (m) {
                check(scope.left() > 0 && !state.ready && !state.consumed && state.generation == 0, "first acquisition");
                state.generation = 1; m.notifyAll();
            }
            scope.await(second);
            synchronized (m) {
                check(scope.left() > 0 && state.generation == 1 && !state.ready && !state.consumed, "second acquisition");
                state.payload = 67; state.ready = true; m.notifyAll();
            }
            scope.join(worker); check(result.value == 67, "guarded result");
        }
        System.out.println("R02 false-epoch=rechecked, payload=67, nested/aux=restored");
    }

    static void r03() throws InterruptedException {
        try (var scope = new Scope()) {
            Object m = new Object(); var state = new State(); var result = new Result(); var ready = scope.gate();
            Child worker = scope.start("interrupted waiter", () -> {
                synchronized (m) {
                    synchronized (m) {
                        check(!state.ready, "initial false"); ready.countDown();
                        try {
                            while (!state.ready) waitFor(m, scope.left());
                            throw new AssertionError("unexpected ready");
                        } catch (InterruptedException e) {
                            check(scope.left() > 0 && !state.ready && Thread.holdsLock(m)
                                    && !Thread.currentThread().isInterrupted(), "exceptional reacquisition");
                            result.cancelled = true;
                        }
                    }
                    check(Thread.holdsLock(m), "exceptional outer ownership");
                }
                check(!Thread.holdsLock(m), "exceptional target exit");
            });
            scope.await(ready);
            synchronized (m) {
                check(scope.left() > 0 && !state.ready, "interrupt acquisition");
                worker.thread.interrupt();
            }
            scope.join(worker); check(result.cancelled, "explicit cancellation");
        }
        System.out.println("R03 interrupt=IE/clear, nested=restored, cancelled=true");
    }

    static final class TimedMessage {
        private final Object m = new Object();
        private boolean ready;
        private int payload, calls;
        private long timeoutElapsed;
        void publish() { synchronized (m) { payload = 67; ready = true; m.notifyAll(); } }
        int calls() { synchronized (m) { return calls; } }
        long timeoutElapsed() { synchronized (m) { return timeoutElapsed; } }
        OptionalInt await(long budget) throws InterruptedException {
            if (budget < 0 || budget > 3_600_000_000_000L) throw new IllegalArgumentException("budget");
            long start = System.nanoTime();
            synchronized (m) {
                while (!ready) {
                    long elapsed = System.nanoTime() - start;
                    long remaining = budget - elapsed;
                    if (remaining <= 0) { timeoutElapsed = elapsed; return OptionalInt.empty(); }
                    calls++; waitFor(m, remaining);
                }
                return OptionalInt.of(payload);
            }
        }
    }
    static void r04() throws InterruptedException {
        check(convert(1).equals(new WaitArgs(0, 1)), "one ns");
        check(convert(999_999).equals(new WaitArgs(0, 999_999)), "sub ms");
        check(convert(1_000_000).equals(new WaitArgs(1, 0)), "one ms");
        var empty = new TimedMessage();
        check(empty.await(0).isEmpty() && empty.calls() == 0, "zero fast path");
        long budget = 1_000_000;
        check(empty.await(budget).isEmpty() && empty.timeoutElapsed() >= budget, "positive timeout");
        expect(IllegalArgumentException.class, () -> empty.await(-1));
        try (var scope = new Scope()) {
            Child worker = scope.start("ready fast path", () -> {
                var message = new TimedMessage(); message.publish(); Thread.currentThread().interrupt();
                check(message.await(0).orElseThrow() == 67 && message.calls() == 0
                        && Thread.currentThread().isInterrupted(), "condition-first preserves flag");
            });
            scope.join(worker);
        }
        System.out.println("R04 ready=67/flag-retained/no-wait, zero=empty/no-wait, positive=timeout, conversion=OK");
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
                    var ready = scope.gate(); var release = scope.gate();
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
        var scope = new Scope(); var ready = scope.gate(); var release = scope.gate(); var never = scope.gate();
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
        r01(); r02(); r03(); r04();
        failureControl(false); failureControl(true);
        try (var scope = new Scope()) {
            scope.join(scope.start("await interrupt control", MonitorProbe::interruptionControl));
            scope.join(scope.start("completed join control", MonitorProbe::completedJoinControl));
            scope.join(scope.start("late cleanup control", () -> lateCleanupControl(false)));
            scope.join(scope.start("late cleanup primary control", () -> lateCleanupControl(true)));
        }
        checkControllerInterrupt();
    }
}
