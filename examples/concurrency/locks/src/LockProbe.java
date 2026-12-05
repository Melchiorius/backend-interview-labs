// Theory: knowledge/03-concurrency/locks.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class LockProbe {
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
            long cleanupEnd = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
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

    static final TimeUnit NS = TimeUnit.NANOSECONDS;

    static long remaining(Scope scope) {
        long left = scope.left();
        check(left > 0, "work deadline expired");
        return left;
    }
    static void take(Scope scope, ReentrantLock lock) throws InterruptedException {
        check(lock.tryLock(remaining(scope), NS), "bounded acquisition failed");
    }
    static void depth(ReentrantLock lock, int n) {
        check(lock.getHoldCount() == n && lock.isHeldByCurrentThread() == (n > 0), "owner depth " + n);
    }

    // Only the isolated, uncontended R01 worker uses ordinary lock().
    static void preinterrupt(ReentrantLock lock, int prior) throws InterruptedException {
        Thread.currentThread().interrupt();
        lock.lock();
        try {
            depth(lock, prior + 1);
            check(Thread.currentThread().isInterrupted(), "lock preserves pending flag");
        } finally { lock.unlock(); }
        depth(lock, prior);
        check(Thread.interrupted(), "capture/clear lock flag");

        Thread.currentThread().interrupt();
        check(lock.tryLock(), "uncontended tryLock");
        try {
            depth(lock, prior + 1);
            check(Thread.currentThread().isInterrupted(), "tryLock preserves pending flag");
        } finally { lock.unlock(); }
        depth(lock, prior);
        check(Thread.interrupted(), "capture/clear tryLock flag");

        Thread.currentThread().interrupt();
        expect(InterruptedException.class, () -> {
            lock.lockInterruptibly();
            try { throw new AssertionError("unexpected acquisition"); }
            finally { lock.unlock(); }
        });
        depth(lock, prior);
        check(!Thread.currentThread().isInterrupted(), "interruptible clears flag");
        for (long timeout : new long[] {1_000_000L, 0, -1}) {
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> {
                if (lock.tryLock(timeout, NS)) {
                    try { throw new AssertionError("unexpected timed acquisition"); }
                    finally { lock.unlock(); }
                }
            });
            depth(lock, prior);
            check(!Thread.currentThread().isInterrupted(), "timed clears flag");
        }
    }

    static void r01() throws InterruptedException {
        try (var scope = new Scope()) {
            Child worker = scope.start("isolated acquisition matrix", () -> {
                var ordinary = new ReentrantLock();
                var fair = new ReentrantLock(true);
                check(!ordinary.isFair() && fair.isFair(), "fairness configuration");
                for (ReentrantLock lock : List.of(ordinary, fair)) {
                    depth(lock, 0);
                    synchronized (lock) {
                        check(Thread.holdsLock(lock) && !lock.isLocked(), "intrinsic != explicit");
                        lock.lock();
                        try {
                            depth(lock, 1);
                            check(Thread.holdsLock(lock), "intrinsic retained");
                        } finally { lock.unlock(); }
                    }
                    lock.lock();
                    try {
                        depth(lock, 1);
                        check(!Thread.holdsLock(lock), "explicit != intrinsic");
                        var sentinel = new IllegalStateException("sentinel");
                        boolean caught = false;
                        try {
                            lock.lock();
                            try { depth(lock, 2); throw sentinel; }
                            finally { lock.unlock(); }
                        } catch (IllegalStateException e) {
                            check(e == sentinel, "same failure");
                            depth(lock, 1);
                            caught = true;
                        }
                        check(caught, "guarded sentinel must escape inner scope");
                        preinterrupt(lock, 1);
                        lock.lock();
                        try {
                            depth(lock, 2);
                            Thread.currentThread().interrupt();
                            expect(InterruptedException.class, () -> lock.newCondition().awaitNanos(1_000_000));
                            depth(lock, 2);
                            check(!Thread.currentThread().isInterrupted(), "awaitNanos clears flag");
                        } finally { lock.unlock(); }
                        depth(lock, 1);
                    } finally { lock.unlock(); }
                    depth(lock, 0);
                    check(!lock.isLocked(), "full release");
                    preinterrupt(lock, 0);
                    for (long timeout : new long[] {0, -1}) {
                        check(lock.tryLock(timeout, NS), "free nonpositive acquisition");
                        try { depth(lock, 1); } finally { lock.unlock(); }
                    }
                    lock.lockInterruptibly();
                    try { depth(lock, 1); } finally { lock.unlock(); }
                    depth(lock, 0);
                    Condition condition = lock.newCondition();
                    expect(IllegalMonitorStateException.class, condition::signal);
                    expect(IllegalMonitorStateException.class, condition::signalAll);
                    expect(IllegalMonitorStateException.class, () -> condition.awaitNanos(1_000_000));
                    var other = new ReentrantLock();
                    take(scope, other);
                    try {
                        expect(IllegalMonitorStateException.class, condition::signal);
                        expect(IllegalMonitorStateException.class, condition::signalAll);
                        expect(IllegalMonitorStateException.class, () -> condition.awaitNanos(1_000_000));
                    } finally { other.unlock(); }
                    expect(NullPointerException.class, () -> {
                        if (lock.tryLock(1, null)) lock.unlock();
                    });
                    depth(lock, 0);
                    check(!lock.isLocked() && !Thread.currentThread().isInterrupted(), "matrix clean exit");
                }
            });
            scope.join(worker);
        }
        System.out.println("R01 ownership/depth/exceptions/preinterrupt matrix=OK");
    }

    static void refused(ReentrantLock b, boolean acquired) {
        if (acquired) {
            b.unlock(); // only an unexpectedly acquired own hold
            throw new AssertionError("B unexpectedly acquired");
        }
        depth(b, 0);
        check(b.isLocked(), "controller retains B");
    }
    static void r02() throws InterruptedException {
        try (var scope = new Scope()) {
            var a = new ReentrantLock(); var b = new ReentrantLock();
            var done = scope.gate(); var released = scope.gate();
            int[] committed = {0};
            take(scope, b);
            Child worker;
            try {
                worker = scope.start("busy and partial acquisition", () -> {
                    refused(b, b.tryLock());
                    for (long timeout : new long[] {0, -1, TimeUnit.MILLISECONDS.toNanos(20)}) {
                        refused(b, b.tryLock(Math.min(timeout, remaining(scope)), NS));
                    }
                    expect(IllegalMonitorStateException.class, b::unlock);
                    take(scope, a);
                    try {
                        // Same scenario deadline includes A and the attempted B.
                        boolean acquired = b.tryLock(Math.min(TimeUnit.MILLISECONDS.toNanos(20), remaining(scope)), NS);
                        if (acquired) {
                            try { committed[0]++; throw new AssertionError("partial attempt acquired B"); }
                            finally { b.unlock(); }
                        }
                        depth(a, 1); depth(b, 0);
                    } finally { a.unlock(); }
                    depth(a, 0); depth(b, 0);
                    done.countDown();
                    scope.await(released);
                    take(scope, b);
                    try { depth(b, 1); } finally { b.unlock(); }
                    depth(b, 0);
                });
                scope.await(done); // worker can reach done without B
                depth(b, 1);
                check(!a.isLocked(), "partial A released");
            } finally { b.unlock(); }
            released.countDown();
            scope.join(worker);
            check(committed[0] == 0 && !a.isLocked() && !b.isLocked(), "no partial commit, balanced locks");
        }
        System.out.println("R02 busy/partial release/wrong owner/later acquire=OK");
    }

    static void r03() throws InterruptedException {
        try (var scope = new Scope()) {
            var b = new ReentrantLock();
            var intent = scope.gate(); var cancelled = scope.gate(); var released = scope.gate();
            boolean[] result = {false};
            take(scope, b);
            Child worker;
            try {
                worker = scope.start("interruptible acquisition", () -> {
                    intent.countDown();
                    try {
                        b.lockInterruptibly();
                        try { throw new AssertionError("cancelled acquisition succeeded"); }
                        finally { b.unlock(); }
                    } catch (InterruptedException e) {
                        depth(b, 0);
                        check(!Thread.currentThread().isInterrupted(), "acquire cancellation clears flag");
                        result[0] = true;
                        cancelled.countDown();
                    }
                    scope.await(released);
                    take(scope, b);
                    try { depth(b, 1); } finally { b.unlock(); }
                    depth(b, 0);
                });
                scope.await(intent);
                worker.thread.interrupt();
                scope.await(cancelled); // no acquisition of B needed for this checkpoint
                depth(b, 1);
            } finally { b.unlock(); }
            released.countDown();
            scope.join(worker);
            check(result[0] && !b.isLocked(), "explicit cancellation and later release");
        }
        System.out.println("R03 acquisition interrupted/no ownership/later acquire=OK");
    }

    static final class State {
        boolean readyA, readyB, consumedA, consumedB;
        int epoch, payloadA, payloadB;
    }

    static void r04() throws InterruptedException {
        try (var scope = new Scope()) {
            var l = new ReentrantLock(); var aux = new ReentrantLock();
            Condition ca = l.newCondition(), cb = l.newCondition();
            check(ca != cb, "separate conditions");
            var s = new State();
            var firstA = scope.gate(); var firstB = scope.gate(); var recheck = scope.gate();
            int[] resultA = {0}, resultB = {0};
            Child a = scope.start("predicate A", () -> {
                take(scope, aux);
                try {
                    take(scope, l);
                    try {
                        take(scope, l);
                        try {
                            check(!s.readyA, "initial A false");
                            firstA.countDown();
                            boolean observed = false; int calls = 0;
                            while (!s.readyA) {
                                if (s.epoch == 1 && !observed) {
                                    check(calls > 0 && !s.consumedA, "false epoch after await");
                                    observed = true;
                                    recheck.countDown();
                                }
                                calls++;
                                ca.awaitNanos(remaining(scope));
                                depth(l, 2); depth(aux, 1);
                            }
                            remaining(scope);
                            check(observed && calls > 0 && s.payloadA == 67, "A guard and payload");
                            depth(l, 2); depth(aux, 1);
                            s.consumedA = true; resultA[0] = s.payloadA;
                        } finally { l.unlock(); }
                        depth(l, 1); depth(aux, 1);
                    } finally { l.unlock(); }
                    depth(l, 0); depth(aux, 1);
                } finally { aux.unlock(); }
                depth(aux, 0);
            });
            Child b = scope.start("predicate B", () -> {
                take(scope, l);
                try {
                    check(!s.readyB, "initial B false");
                    firstB.countDown();
                    while (!s.readyB) {
                        cb.awaitNanos(remaining(scope));
                        depth(l, 1);
                    }
                    remaining(scope);
                    check(s.payloadB == 68, "B guard and payload");
                    s.consumedB = true; resultB[0] = s.payloadB;
                } finally { l.unlock(); }
                depth(l, 0);
            });
            scope.await(firstA); scope.await(firstB);
            take(scope, l);
            try {
                check(!s.readyA && !s.readyB && !s.consumedA && !s.consumedB, "both false");
                s.epoch = 1; ca.signal();
            } finally { l.unlock(); }
            scope.await(recheck);
            take(scope, l);
            try {
                check(!s.readyA && !s.readyB && !s.consumedA && !s.consumedB, "false recheck before publish");
                s.payloadA = 67; s.readyA = true; ca.signal();
            } finally { l.unlock(); }
            scope.join(a);
            take(scope, l);
            try {
                check(s.consumedA && !s.readyB && !s.consumedB, "separate predicate B");
                s.payloadB = 68; s.readyB = true; cb.signalAll();
            } finally { l.unlock(); }
            scope.join(b);
            check(resultA[0] == 67 && resultB[0] == 68 && !l.isLocked() && !aux.isLocked(), "balanced results");
        }
        System.out.println("R04 false epoch/A=67/B=68/depth and aux restored=OK");
    }

    record TimedResult(boolean ready, int value, int calls, long elapsed) {}
    // This helper starts its budget after acquisition; acquisition has its own scenario deadline.
    // Ready and expired branches do not call await or consume pending interrupt.
    // False with a positive remainder calls interruptible awaitNanos; outer acquisition is separate.
    static TimedResult ownedWait(ReentrantLock l, Condition c, boolean ready, long budget)
            throws InterruptedException {
        depth(l, 1);
        long start = System.nanoTime();
        int calls = 0;
        // The helper has no publisher: the predicate is fixed for this isolated invocation.
        while (!ready) {
            long elapsed = System.nanoTime() - start;
            long left = budget - elapsed;
            if (left <= 0) return new TimedResult(false, 0, calls, elapsed);
            calls++;
            c.awaitNanos(left);
            depth(l, 1);
        }
        return new TimedResult(true, 67, calls, System.nanoTime() - start);
    }

    static void r05() throws InterruptedException {
        try (var scope = new Scope()) {
            var l = new ReentrantLock(); Condition c = l.newCondition();
            var entered = scope.gate(); boolean[] cancelled = {false};
            Child worker = scope.start("condition cancellation", () -> {
                take(scope, l);
                try {
                    take(scope, l);
                    try {
                        entered.countDown();
                        // Predicate is permanently false; no publisher and no signal.
                        try {
                            for (;;) {
                                c.awaitNanos(remaining(scope));
                                depth(l, 2);
                            }
                        } catch (InterruptedException e) {
                            depth(l, 2);
                            check(!Thread.currentThread().isInterrupted(), "await IE clears flag");
                            cancelled[0] = true;
                        }
                    } finally { l.unlock(); }
                    depth(l, 1);
                } finally { l.unlock(); }
                depth(l, 0);
            });
            scope.await(entered);
            take(scope, l);
            try { worker.thread.interrupt(); }
            finally { l.unlock(); }
            scope.join(worker);
            check(cancelled[0] && !l.isLocked(), "condition cancelled, no timeout success");
            take(scope, l);
            try {
                TimedResult yes = ownedWait(l, c, true, 0);
                check(yes.ready() && yes.value() == 67 && yes.calls() == 0, "condition-first ready");
                TimedResult zero = ownedWait(l, c, false, 0);
                check(!zero.ready() && zero.calls() == 0, "zero timeout without await");
                long budget = TimeUnit.MILLISECONDS.toNanos(1);
                check(remaining(scope) > budget, "helper work budget");
                TimedResult timed = ownedWait(l, c, false, budget);
                check(!timed.ready() && timed.elapsed() >= budget, "single elapsed budget");
            } finally { l.unlock(); }
            depth(l, 0);
        }
        System.out.println("R05 await interrupted/depth restored/condition-first budget=OK");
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
        var guard = new ReentrantLock();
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
                Child broken = scope.start("guarded failure", () -> {
                    take(scope, guard);
                    try {
                        depth(guard, 1);
                        throw sentinel;
                    } finally {
                        guard.unlock();
                        depth(guard, 0);
                    }
                });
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
            check(!guard.isLocked(), "actual child finally released guard");
            try (var reacquire = new Scope()) {
                take(reacquire, guard);
                try { depth(guard, 1); }
                finally { guard.unlock(); }
                depth(guard, 0);
            }
        }
    }

    static void ownedWaitPreinterruptControl() throws InterruptedException {
        try (var scope = new Scope()) {
            var lock = new ReentrantLock();
            Condition condition = lock.newCondition();
            take(scope, lock); // outer acquisition precedes injection
            try {
                Thread.currentThread().interrupt();
                TimedResult yes = ownedWait(lock, condition, true, 0);
                check(yes.ready() && yes.value() == 67 && yes.calls() == 0
                        && Thread.currentThread().isInterrupted(), "ready branch preserves pending flag");
                check(Thread.interrupted(), "clear deliberately injected ready flag");
                Thread.currentThread().interrupt();
                TimedResult expired = ownedWait(lock, condition, false, 0);
                check(!expired.ready() && expired.calls() == 0
                        && Thread.currentThread().isInterrupted(), "expired branch preserves pending flag");
                check(Thread.interrupted(), "clear deliberately injected expired flag");
                long budget = Math.min(TimeUnit.SECONDS.toNanos(1), remaining(scope));
                Thread.currentThread().interrupt();
                expect(InterruptedException.class, () -> ownedWait(lock, condition, false, budget));
                check(!Thread.currentThread().isInterrupted(), "actual awaitNanos clears pending flag");
                depth(lock, 1);
            } finally { lock.unlock(); }
            depth(lock, 0);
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
        r01(); r02(); r03(); r04(); r05();
        failureControl(false); failureControl(true);
        try (var scope = new Scope()) {
            scope.join(scope.start("owned wait preinterrupt control", LockProbe::ownedWaitPreinterruptControl));
            scope.join(scope.start("await interrupt control", LockProbe::interruptionControl));
            scope.join(scope.start("completed join control", LockProbe::completedJoinControl));
            scope.join(scope.start("late cleanup control", () -> lateCleanupControl(false)));
            scope.join(scope.start("late cleanup primary control", () -> lateCleanupControl(true)));
        }
        checkControllerInterrupt();
    }
}
