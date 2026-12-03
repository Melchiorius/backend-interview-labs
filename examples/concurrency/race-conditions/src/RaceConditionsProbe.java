// Theory: knowledge/03-concurrency/race-conditions.md
// Theory: knowledge/03-concurrency/threads.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class RaceConditionsProbe {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    interface Task<T> { T run() throws InterruptedException; }

    // Only the worker writes result/failure; the controller reads after termination.
    static final class Slot<T> {
        Thread thread;
        T result;
        Throwable failure;
        boolean reported; // controller only
    }

    static final class Scope implements AutoCloseable {
        final long workEnd = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        final List<Slot<?>> workers = new ArrayList<>();
        final List<CountDownLatch> gates = new ArrayList<>();

        long left() { return Math.max(0, workEnd - System.nanoTime()); }
        CountDownLatch gate(int count) {
            var gate = new CountDownLatch(count);
            gates.add(gate);
            return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            check(gate.await(left(), TimeUnit.NANOSECONDS), "gate timeout");
        }
        <T> Slot<T> start(String name, Task<T> task) {
            var slot = new Slot<T>();
            slot.thread = new Thread(() -> {
                try { slot.result = task.run(); }
                catch (Throwable failure) { slot.failure = failure; }
            }, name);
            workers.add(slot);
            slot.thread.start();
            return slot;
        }
        static void checkInterrupt() throws InterruptedException {
            if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
        }
        void join(Slot<?> slot) throws InterruptedException {
            checkInterrupt();
            check(slot.thread.join(Duration.ofNanos(left())), "join timeout: " + slot.thread.getName());
            check(slot.thread.getState() == Thread.State.TERMINATED, "not terminated");
            checkInterrupt();
            var failure = childFailure(slot);
            if (failure != null) throw failure;
        }
        static AssertionError childFailure(Slot<?> slot) {
            if (slot.failure == null || slot.reported) return null;
            slot.reported = true;
            return new AssertionError("worker failed: " + slot.thread.getName(), slot.failure);
        }
        static AssertionError combine(AssertionError first, AssertionError next) {
            if (first == null) return next;
            if (next != null) first.addSuppressed(next);
            return first;
        }
        @Override public void close() {
            long cleanupEnd = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            // Every registered gate is finite; release even if a worker failed before signalling.
            for (var gate : gates) while (gate.getCount() > 0) gate.countDown();
            for (var slot : workers) if (slot.thread.isAlive()) slot.thread.interrupt();
            boolean interrupted = Thread.interrupted();
            AssertionError failure = null;
            try {
                for (var slot : workers) {
                    while (slot.thread.isAlive()) {
                        long remaining = cleanupEnd - System.nanoTime();
                        if (remaining <= 0) break;
                        try { slot.thread.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (slot.thread.isAlive()) {
                        failure = combine(failure, new AssertionError("cleanup timeout: " + slot.thread.getName()));
                    } else if (slot.thread.getState() == Thread.State.TERMINATED) {
                        failure = combine(failure, childFailure(slot));
                    } else {
                        failure = combine(failure, new AssertionError("worker never started: " + slot.thread.getName()));
                    }
                }
                interrupted |= Thread.interrupted();
                if (interrupted) failure = combine(failure, new AssertionError("controller interrupted during cleanup"));
                if (failure != null) throw failure;
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }

    static final class Inventory {
        private int remaining = 1;
        synchronized boolean canReserve() { return remaining > 0; }
        synchronized void commitUnchecked() { remaining--; }
        synchronized boolean tryReserve() {
            if (remaining <= 0) return false;
            remaining--;
            return true;
        }
        synchronized int remaining() { return remaining; }
    }

    record Reservation(boolean decision, boolean success) {}

    static Reservation splitReserve(Inventory inventory, Scope scope,
                                    CountDownLatch readDone, CountDownLatch commitGate) throws InterruptedException {
        boolean decision = inventory.canReserve();
        readDone.countDown(); // outside the inventory monitor
        scope.await(commitGate);
        if (decision) inventory.commitUnchecked();
        return new Reservation(decision, decision);
    }

    static void r01() throws InterruptedException {
        try (var scope = new Scope()) {
            var inventory = new Inventory();
            var readDone = scope.gate(2); var commitGate = scope.gate(1);
            var a = scope.start("reserve-a", () -> splitReserve(inventory, scope, readDone, commitGate));
            var b = scope.start("reserve-b", () -> splitReserve(inventory, scope, readDone, commitGate));
            scope.await(readDone); commitGate.countDown();
            scope.join(a); scope.join(b);
            check(a.result.decision() && b.result.decision(), "R01 both decisions");
            int accepted = (a.result.success() ? 1 : 0) + (b.result.success() ? 1 : 0);
            check(accepted == 2 && inventory.remaining() == -1, "R01 capacity violated");
        }
        System.out.println("R01 decisions=true,true; accepted=2; remaining=-1");
    }

    static final class Counter {
        private int value = 67;
        synchronized int read() { return value; }
        synchronized void write(int next) { value = next; }
    }
    record Update(int snapshot, int written) {}

    static Update splitIncrement(Counter counter, Scope scope,
                                 CountDownLatch readDone, CountDownLatch commitGate) throws InterruptedException {
        int snapshot = counter.read();
        readDone.countDown(); // outside the counter monitor
        scope.await(commitGate);
        int next = snapshot + 1;
        counter.write(next);
        return new Update(snapshot, next);
    }

    static void r02() throws InterruptedException {
        try (var scope = new Scope()) {
            var counter = new Counter();
            var readDone = scope.gate(2); var commitGate = scope.gate(1);
            var a = scope.start("increment-a", () -> splitIncrement(counter, scope, readDone, commitGate));
            var b = scope.start("increment-b", () -> splitIncrement(counter, scope, readDone, commitGate));
            scope.await(readDone); commitGate.countDown();
            scope.join(a); scope.join(b);
            var expected = new Update(67, 68);
            check(expected.equals(a.result) && expected.equals(b.result) && counter.read() == 68, "R02 lost update");
        }
        System.out.println("R02 snapshots=67,67; writes=68,68; final=68; expected=69");
    }

    static void r03() throws InterruptedException {
        try (var scope = new Scope()) {
            var inventory = new Inventory(); var startGate = scope.gate(1);
            Task<Boolean> task = () -> { scope.await(startGate); return inventory.tryReserve(); };
            var a = scope.start("whole-a", task); var b = scope.start("whole-b", task);
            startGate.countDown(); scope.join(a); scope.join(b);
            int accepted = (a.result ? 1 : 0) + (b.result ? 1 : 0);
            int remaining = inventory.remaining();
            check(accepted == 1 && remaining == 0 && accepted + remaining == 1 && remaining >= 0, "R03 invariant");
            check(!inventory.tryReserve() && inventory.remaining() == remaining, "R03 rejection preserves state");
        }
        System.out.println("R03 decisions=false,true; accepted=1; remaining=0; invariant=true");
    }

    static void r04() throws InterruptedException {
        try (var scope = new Scope()) {
            var counter = new AtomicInteger(67); var startGate = scope.gate(1);
            Task<Integer> task = () -> { scope.await(startGate); return counter.incrementAndGet(); };
            var a = scope.start("atomic-a", task); var b = scope.start("atomic-b", task);
            startGate.countDown(); scope.join(a); scope.join(b);
            check(Math.min(a.result, b.result) == 68 && Math.max(a.result, b.result) == 69
                    && counter.get() == 69, "R04 atomic results");
        }
        System.out.println("R04 results=68,69; final=69");
    }

    // These controls deliberately request cancellation. Either release or interrupt may win.
    static boolean heldControl(Scope scope, CountDownLatch ready, CountDownLatch release) throws InterruptedException {
        ready.countDown();
        try { scope.await(release); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return true;
    }

    static void allTerminated(Scope scope, int expected) {
        check(scope.workers.size() == expected, "control worker count");
        for (var slot : scope.workers) {
            check(!slot.thread.isAlive() && slot.thread.getState() == Thread.State.TERMINATED, "control leaked worker");
        }
    }

    static void workerFailureControl() throws InterruptedException {
        var scope = new Scope();
        var marker = new IllegalStateException("injected worker failure");
        var second = new IllegalArgumentException("injected cleanup child failure");
        try {
            try (scope) {
                var ready = scope.gate(1); var release = scope.gate(1);
                scope.start("held sibling", () -> { heldControl(scope, ready, release); throw second; });
                scope.await(ready);
                var failing = scope.<Boolean>start("failing worker", () -> { throw marker; });
                scope.join(failing);
                throw new AssertionError("worker failure passed as business result");
            }
        } catch (AssertionError e) {
            check(e.getCause() == marker, "primary worker failure lost");
            check(e.getSuppressed().length == 1 && e.getSuppressed()[0].getCause() == second,
                    "secondary worker failure lost");
            allTerminated(scope, 2);
        }
    }

    static void controllerInterruptControl() throws InterruptedException {
        var scope = new Scope();
        try {
            try (scope) {
                var ready = scope.gate(2); var release = scope.gate(1);
                scope.start("held-a", () -> heldControl(scope, ready, release));
                scope.start("held-b", () -> heldControl(scope, ready, release));
                scope.await(ready);
                Thread.currentThread().interrupt(); // deterministic injection in test controller only
                scope.await(release);
                throw new AssertionError("controller interrupt swallowed");
            }
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted() && e.getSuppressed().length == 0,
                    "controller IE propagation / cleanup");
            allTerminated(scope, 2);
        }
    }

    static void controls() throws InterruptedException {
        workerFailureControl();
        // Never intentionally set/clear main's flag; use a separate bounded test controller.
        try (var scope = new Scope()) {
            var test = scope.start("interrupt test controller", () -> { controllerInterruptControl(); return true; });
            scope.join(test);
            check(Boolean.TRUE.equals(test.result), "interrupt control result");
        }
    }

    public static void main(String[] args) throws InterruptedException {
        controls();
        r01(); r02(); r03(); r04();
        Scope.checkInterrupt();
    }
}
