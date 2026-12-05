// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/01-java-core/resources.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ThreadLifecycleProbe {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    interface Action { void run() throws InterruptedException; }

    static void expect(Class<? extends Throwable> type, Action action) throws InterruptedException {
        Throwable actual = null;
        try { action.run(); } catch (Throwable failure) { actual = failure; }
        if (actual instanceof InterruptedException e && type != InterruptedException.class) throw e;
        if (actual == null || actual.getClass() != type) {
            throw new AssertionError("Expected " + type.getSimpleName(), actual);
        }
    }

    // One operation deadline and one cleanup deadline, shared by all children of a scenario.
    static final class Scope implements AutoCloseable {
        final long workEnd = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        final long cleanupEnd = workEnd + TimeUnit.SECONDS.toNanos(3);
        final List<Thread> children = new ArrayList<>();
        final List<CountDownLatch> gates = new ArrayList<>();
        // Keep first-failure detection, but track distinct actual failures by identity.
        // Only the exact failure delivered by join is marked, never clear the ledger.
        final List<Throwable> unexpected = new ArrayList<>();
        final IdentityHashMap<Throwable, Boolean> delivered = new IdentityHashMap<>();
        synchronized void recordFailure(Throwable failure) {
            if (!delivered.containsKey(failure)) {
                unexpected.add(failure);
                delivered.put(failure, false);
            }
        }
        synchronized AssertionError joinFailure() {
            if (unexpected.isEmpty()) return null;
            Throwable actual = unexpected.getFirst();
            delivered.put(actual, true);
            return new AssertionError("unexpected child failure", actual);
        }
        synchronized List<Throwable> remainingFailures() {
            var remaining = new ArrayList<Throwable>();
            for (Throwable actual : unexpected) if (!delivered.get(actual)) {
                remaining.add(actual);
                delivered.put(actual, true);
            }
            return remaining;
        }

        long left() { return Math.max(0, workEnd - System.nanoTime()); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1);
            gates.add(gate);
            return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            check(gate.await(left(), TimeUnit.NANOSECONDS), "gate timeout");
        }
        void checkpoint(CountDownLatch gate) {
            // Bounded noninterruptible handshake: no clearing of the interrupt flag.
            while (gate.getCount() != 0 && left() > 0) Thread.onSpinWait();
            check(gate.getCount() == 0, "checkpoint timeout");
        }
        Thread thread(String name, Action action) {
            return new Thread(() -> {
                try { action.run(); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("unexpected interruption", e);
                }
            }, name);
        }
        void start(Thread thread) {
            thread.setUncaughtExceptionHandler((t, e) -> recordFailure(e));
            children.add(thread);
            thread.start();
        }
        void join(Thread thread) throws InterruptedException {
            check(thread.join(Duration.ofNanos(left())), "join timeout: " + thread.getName());
            check(!thread.isAlive() && thread.getState() == Thread.State.TERMINATED, "not terminated");
            AssertionError failure = joinFailure();
            if (failure != null) throw failure;
        }
        @Override public void close() {
            for (var gate : gates) gate.countDown();
            for (var child : children) if (child.isAlive()) child.interrupt();
            boolean interrupted = Thread.interrupted();
            AssertionError failure = null;
            try {
                for (var child : children) {
                    while (child.isAlive()) {
                        long remaining = cleanupEnd - System.nanoTime();
                        if (remaining <= 0) break;
                        try { child.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (child.isAlive()) {
                        var timeout = new AssertionError("cleanup timeout: " + child.getName());
                        if (failure == null) failure = timeout; else failure.addSuppressed(timeout);
                    }
                }
                for (Throwable childFailure : remainingFailures()) {
                    var error = new AssertionError("child failed", childFailure);
                    if (failure == null) failure = error; else failure.addSuppressed(error);
                }
                interrupted |= Thread.interrupted();
                if (interrupted) {
                    var error = new AssertionError("controller interrupted during cleanup");
                    if (failure == null) failure = error; else failure.addSuppressed(error);
                }
                if (failure != null) throw failure;
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }

    static final class Data { int input, output; Thread executor; }

    static void r01() throws InterruptedException {
        try (var scope = new Scope()) {
            var data = new Data();
            Thread controller = Thread.currentThread();
            Runnable task = () -> { data.executor = Thread.currentThread(); data.output = data.input; };
            Thread worker = new Thread(task, "same-name");
            check(worker.getState() == Thread.State.NEW && !worker.isAlive(), "new");
            data.input = 1;
            worker.run();
            check(data.executor == controller && data.output == 1, "direct run");
            check(worker.getState() == Thread.State.NEW && !worker.isAlive(), "still new");
            data.input = 67; data.output = 0; data.executor = null;
            scope.start(worker);
            scope.join(worker);
            check(data.executor == worker && data.output == 67, "plain data after join");
            expect(IllegalThreadStateException.class, worker::start);
            var built = new Data(); built.input = 67;
            Thread builder = Thread.ofPlatform().name("same-name").unstarted(() -> {
                built.executor = Thread.currentThread(); built.output = built.input;
            });
            check(builder.getState() == Thread.State.NEW && builder != worker, "builder new");
            scope.start(builder); scope.join(builder);
            check(built.executor == builder && built.output == 67, "builder result");
        }
        System.out.println("R01 direct=caller, start=worker, plain=67, restart=ISE, builder=67");
    }

    static Thread held(Scope scope, CountDownLatch ready, CountDownLatch release) {
        return scope.thread("target", () -> { ready.countDown(); scope.await(release); });
    }

    static void r02() throws InterruptedException {
        try (var scope = new Scope()) {
            var ready = scope.gate(); var release = scope.gate();
            Thread target = held(scope, ready, release);
            target.join(); target.join(1); target.join(0, 1);
            check(target.getState() == Thread.State.NEW, "old NEW join");
            expect(IllegalThreadStateException.class, () -> target.join(Duration.ZERO));
            expect(IllegalArgumentException.class, () -> target.join(-1));
            expect(IllegalArgumentException.class, () -> target.join(1, -1));
            expect(IllegalArgumentException.class, () -> target.join(1, 1_000_000));
            scope.start(target); scope.await(ready);
            check(!target.join(Duration.ZERO), "zero join");
            check(!target.join(Duration.ofMillis(1)), "timed join");
            target.join(1);
            check(target.isAlive() && release.getCount() == 1 && !target.isInterrupted(), "still held");
            release.countDown(); scope.join(target);
            check(target.join(Duration.ZERO), "terminated zero join");
        }
        System.out.println("R02 NEW old=return, duration=ISE, invalid=IAE, timed=false, released=true");
    }

    static void r03() throws InterruptedException {
        try (var scope = new Scope()) {
            var ready = scope.gate(); var release = scope.gate(); var intent = scope.gate();
            Thread target = held(scope, ready, release);
            scope.start(target); scope.await(ready);
            Thread joiner = scope.thread("joiner", () -> {
                intent.countDown();
                expect(InterruptedException.class, () -> target.join(Duration.ofNanos(scope.left())));
                check(!Thread.currentThread().isInterrupted(), "joiner flag cleared");
            });
            scope.start(joiner); scope.await(intent); joiner.interrupt(); scope.join(joiner);
            check(target.isAlive() && !target.isInterrupted(), "target unaffected");
            Thread pre = scope.thread("pre-interrupted joiner", () -> {
                Thread.currentThread().interrupt();
                expect(InterruptedException.class, () -> target.join(Duration.ofNanos(scope.left())));
                check(!Thread.currentThread().isInterrupted(), "prejoin flag cleared");
            });
            scope.start(pre); scope.join(pre);
            check(target.isAlive(), "target still held");
            release.countDown(); scope.join(target);
        }
        System.out.println("R03 joiner=IE/clear, prejoin=IE/clear, target=unaffected");
    }

    static void checkControllerInterrupt(String phase) throws InterruptedException {
        // Unlike a boolean assertion, clearing a real request must transfer control.
        if (Thread.interrupted()) throw new InterruptedException(phase + " controller interrupted");
    }

    static void r04(Scope scope, boolean injectControllerInterrupt) throws InterruptedException {
        var ready = scope.gate(); var release = scope.gate(); var never = scope.gate();
        Thread self = scope.thread("self", () -> {
            Thread current = Thread.currentThread(); current.interrupt();
            check(current.isInterrupted() && current.isInterrupted(), "nonclearing");
            check(Thread.interrupted() && !Thread.interrupted(), "static clearing");
            current.interrupt(); expect(InterruptedException.class, () -> Thread.sleep(67));
            check(!current.isInterrupted(), "sleep clear");
            current.interrupt(); expect(InterruptedException.class, () -> scope.await(never));
            check(!current.isInterrupted(), "await clear");
            current.interrupt(); check(current.isInterrupted(), "restore at boundary");
        });
        scope.start(self); scope.join(self);
        Thread worker = scope.thread("requested", () -> {
            ready.countDown(); scope.checkpoint(release);
            check(Thread.currentThread().isInterrupted(), "request detected");
        });
        scope.start(worker); scope.await(ready); worker.interrupt();
        // Regression injection at the former destructive assertion.
        if (injectControllerInterrupt) Thread.currentThread().interrupt();
        boolean targetInterrupted = worker.isInterrupted();
        checkControllerInterrupt("R04"); // static read/clear is on the caller, not worker
        check(targetInterrupted, "caller static vs target instance");
        release.countDown(); scope.join(worker);
    }

    static void r04() throws InterruptedException {
        try (var scope = new Scope()) { r04(scope, false); }
        System.out.println("R04 flags=true/true/true/false, sleep/await=IE/clear, restore=true, request=true");
    }

    static void r05(Scope scope, boolean injectControllerInterrupt) throws InterruptedException {
        Object monitor = new Object(); var intent = scope.gate(); var entered = new CountDownLatch(1);
        Thread worker = scope.thread("monitor entrant", () -> {
            intent.countDown();
            synchronized (monitor) {
                check(Thread.currentThread().isInterrupted(), "flag on entry"); entered.countDown();
            }
        });
        synchronized (monitor) {
            scope.start(worker); scope.await(intent); worker.interrupt();
            check(entered.getCount() == 1 && worker.isAlive(), "no entry while held");
        }
        scope.join(worker); check(entered.getCount() == 0, "entered after release");
        // Regression injection immediately before the former controller self-probe.
        if (injectControllerInterrupt) Thread.currentThread().interrupt();
        checkControllerInterrupt("R05");
        Thread controller = Thread.currentThread();
        Thread sleeper = scope.thread("sleep self-probe", () -> {
            check(Thread.currentThread() != controller, "sleep must not consume controller flag");
            synchronized (monitor) {
                Thread.currentThread().interrupt();
                try {
                    Thread.sleep(67);
                    throw new AssertionError("missing sleep IE");
                } catch (InterruptedException e) {
                    check(Thread.holdsLock(monitor) && !Thread.currentThread().isInterrupted(), "sleep catch retains monitor");
                }
            }
        });
        scope.start(sleeper); scope.join(sleeper);
    }

    static void r05() throws InterruptedException {
        try (var scope = new Scope()) { r05(scope, false); }
        System.out.println("R05 monitor=held/entered/flag, sleep=IE/clear/holdsLock");
    }

    // Deliberate interrupt injections belong to a test controller, not the main controller.
    static void isolatedControl(String name, Action action) throws InterruptedException {
        try (var scope = new Scope()) {
            Thread testController = scope.thread(name, action);
            scope.start(testController); scope.join(testController);
        }
    }

    static void controllerRegression(boolean flagScenario) throws InterruptedException {
        String phase = flagScenario ? "R04" : "R05";
        var scope = new Scope();
        try {
            try (scope) {
                if (flagScenario) r04(scope, true); else r05(scope, true);
                throw new AssertionError(phase + " masked controller interrupt");
            }
        } catch (InterruptedException e) {
            check((phase + " controller interrupted").equals(e.getMessage()), phase + " wrong interruption path");
            check(!Thread.currentThread().isInterrupted() && e.getSuppressed().length == 0,
                    phase + " IE propagation and successful cleanup");
            check(scope.children.size() == (flagScenario ? 2 : 1), phase + " injection point");
            for (Thread child : scope.children) {
                check(!child.isAlive() && child.getState() == Thread.State.TERMINATED,
                        phase + " leaked child");
            }
        }
    }

    enum Mode { NORMAL, CPU_CANCEL, WAIT_CANCEL, FAILURE, ACQUIRE_FAILURE }
    static final class Outcome { int batches, releases, sum; String status; Throwable failure; boolean restored; }
    static final class Permit implements AutoCloseable {
        final Semaphore semaphore; final Outcome outcome; final boolean fail;
        Permit(Semaphore semaphore, Outcome outcome, boolean fail) {
            this.semaphore = semaphore; this.outcome = outcome; this.fail = fail;
        }
        void batch() {
            for (int i = 1; i <= 67; i++) outcome.sum += i;
            outcome.batches++;
        }
        @Override public void close() {
            semaphore.release(); outcome.releases++;
            if (fail) throw new IllegalStateException("cleanup");
        }
    }
    static void cancellation(Mode mode) throws InterruptedException {
        try (var scope = new Scope()) {
            var permit = new Semaphore(1); var outcome = new Outcome();
            var cpuReady = scope.gate(); var cpuGo = scope.gate();
            var waitReady = scope.gate(); var waitGo = scope.gate();
            var primary = new IllegalArgumentException("work");
            Thread worker = scope.thread("work", () -> {
                try {
                    if (mode == Mode.ACQUIRE_FAILURE) Thread.currentThread().interrupt();
                    check(permit.tryAcquire(scope.left(), TimeUnit.NANOSECONDS), "acquire timeout");
                    try (var resource = new Permit(permit, outcome, mode == Mode.FAILURE)) {
                        for (int batch = 0; batch < 3; batch++) {
                            if (batch == 1 && mode == Mode.CPU_CANCEL) {
                                cpuReady.countDown(); scope.checkpoint(cpuGo);
                            }
                            if (Thread.currentThread().isInterrupted()) {
                                outcome.status = "cpu-cancel"; return;
                            }
                            resource.batch();
                        }
                        waitReady.countDown(); scope.await(waitGo);
                        if (mode == Mode.FAILURE) throw primary;
                        outcome.status = "normal";
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); outcome.restored = Thread.currentThread().isInterrupted();
                    outcome.status = mode == Mode.ACQUIRE_FAILURE ? "acquire-cancel" : "wait-cancel";
                } catch (IllegalArgumentException e) { outcome.failure = e; outcome.status = "failure"; }
            });
            scope.start(worker);
            if (mode == Mode.CPU_CANCEL) {
                scope.await(cpuReady); worker.interrupt(); cpuGo.countDown();
            } else if (mode != Mode.ACQUIRE_FAILURE) {
                scope.await(waitReady);
                if (mode == Mode.WAIT_CANCEL) worker.interrupt(); else waitGo.countDown();
            }
            scope.join(worker);
            check(permit.availablePermits() == 1, "permit invariant");
            check(outcome.sum == 2278 * outcome.batches, "completed batches invariant");
            check(outcome.releases == (mode == Mode.ACQUIRE_FAILURE ? 0 : 1), "cleanup count");
            switch (mode) {
                case NORMAL -> check("normal".equals(outcome.status) && outcome.batches == 3, "normal");
                case CPU_CANCEL -> check("cpu-cancel".equals(outcome.status) && outcome.batches == 1, "cpu stop");
                case WAIT_CANCEL -> check("wait-cancel".equals(outcome.status) && outcome.batches == 3 && outcome.restored, "wait stop");
                case ACQUIRE_FAILURE -> check("acquire-cancel".equals(outcome.status) && outcome.batches == 0 && outcome.restored, "acquire stop");
                case FAILURE -> check("failure".equals(outcome.status) && outcome.failure == primary
                        && outcome.batches == 3 && primary.getSuppressed().length == 1
                        && primary.getSuppressed()[0] instanceof IllegalStateException
                        && "cleanup".equals(primary.getSuppressed()[0].getMessage()), "primary/suppressed");
            }
        }
    }

    static void controllerCleanupControls() throws InterruptedException {
        // Inject a controller failure + interrupt; TWR must retain the primary.
        var primary = new IllegalStateException("controller");
        var scope = new Scope(); var ready = scope.gate(); var release = scope.gate();
        Thread child = scope.thread("cleanup child", () -> {
            ready.countDown(); scope.checkpoint(release);
        });
        try {
            try (scope) {
                scope.start(child); scope.await(ready);
                Thread.currentThread().interrupt(); throw primary;
            }
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1 && Thread.currentThread().isInterrupted(), "controller primary/restore");
            check(!child.isAlive(), "cleanup joined child");
        } finally { Thread.interrupted(); }
        var interruptedScope = new Scope();
        var gate = interruptedScope.gate();
        var started = interruptedScope.gate();
        var exit = interruptedScope.gate();
        Thread interruptedChild = interruptedScope.thread("controller IE child", () -> {
            started.countDown(); interruptedScope.checkpoint(exit);
        });
        try {
            try (interruptedScope) {
                interruptedScope.start(interruptedChild); interruptedScope.await(started);
                Thread.currentThread().interrupt();
                interruptedScope.await(gate);
                throw new AssertionError("missing controller IE");
            }
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted() && !interruptedChild.isAlive()
                    && e.getSuppressed().length == 0, "propagated IE and cleanup");
        }
    }

    static void distinctChildFailures() throws InterruptedException {
        var scope = new Scope();
        var primary = new IllegalStateException("first actual child");
        var secondary = new IllegalArgumentException("distinct actual child");
        var permit = new Semaphore(1); var outcome = new Outcome();
        var ready = scope.gate();
        var hold = new CountDownLatch(1); // not a release gate
        Thread peer = scope.thread("independent child", () -> {
            check(permit.tryAcquire(scope.left(), TimeUnit.NANOSECONDS), "actual permit");
            try (var resource = new Permit(permit, outcome, false)) {
                check(resource.semaphore == permit, "owned permit");
                ready.countDown();
                try {
                    check(!hold.await(scope.left(), TimeUnit.NANOSECONDS), "hold opened");
                    throw new AssertionError("hold timeout");
                } catch (InterruptedException expected) { throw secondary; }
            }
        });
        Thread first = scope.thread("first failure", () -> { throw primary; });
        AssertionError deliveredPrimary = null;
        try {
            try (scope) {
                scope.start(peer); scope.await(ready);
                scope.start(first);
                try { scope.join(first); }
                catch (AssertionError error) { deliveredPrimary = error; throw error; }
                throw new AssertionError("missing first child failure");
            }
        } catch (AssertionError error) {
            check(error == deliveredPrimary && error.getCause() == primary
                    && error.getSuppressed().length == 1
                    && error.getSuppressed()[0].getCause() == secondary
                    && error.getSuppressed()[0].getSuppressed().length == 0,
                    "delivered primary plus distinct actual secondary exactly once");
            check(first.getState() == Thread.State.TERMINATED && peer.getState() == Thread.State.TERMINATED
                    && hold.getCount() == 1 && permit.availablePermits() == 1
                    && outcome.releases == 1 && !Thread.currentThread().isInterrupted(),
                    "independent actual child exit and permit release");
        }
    }

    static void r06() throws InterruptedException {
        for (Mode mode : Mode.values()) cancellation(mode);
        isolatedControl("cleanup test controller", ThreadLifecycleProbe::controllerCleanupControls);
        // Negative control: unexpected child failure must not become a successful join.
        var unexpected = new IllegalStateException("unexpected control");
        var failing = new Scope();
        Thread worker = failing.thread("failing control", () -> { throw unexpected; });
        try {
            try (failing) {
                failing.start(worker); failing.join(worker);
                throw new AssertionError("missing child failure");
            }
        } catch (AssertionError e) {
            check(e.getCause() == unexpected && e.getSuppressed().length == 0,
                    "delivered child failure must not be duplicated");
            check(worker.getState() == Thread.State.TERMINATED, "actual failing child terminated");
        }
        isolatedControl("distinct failure controller", ThreadLifecycleProbe::distinctChildFailures);
        System.out.println("R06 normal=3, cpu-cancel=1, wait-cancel=3, acquire=0, cleanup/primary/restore=OK");
    }

    static void r07() throws InterruptedException {
        try (var scope = new Scope()) {
            var expected = new IllegalStateException("worker failure");
            var captured = new AtomicReference<Throwable>(); var handlerThread = new AtomicReference<Thread>();
            Thread worker = new Thread(() -> { throw expected; }, "failure");
            // The expected failure is routed to a dedicated handler, not the unexpected-error slot.
            worker.setUncaughtExceptionHandler((t, e) -> { captured.set(e); handlerThread.set(Thread.currentThread()); });
            scope.children.add(worker); worker.start(); scope.join(worker);
            check(captured.get() == expected && handlerThread.get() == worker, "failure outcome");
        }
        System.out.println("R07 join=terminated, handler=worker/exact failure");
    }

    static void r08() throws InterruptedException {
        try (var scope = new Scope()) {
            var ready = scope.gate(); var release = scope.gate(); var inherited = new AtomicReference<Thread>();
            Thread creator = scope.thread("daemon creator", () -> {
                Thread child = new Thread(() -> {}, "unstarted child");
                inherited.set(child); ready.countDown(); scope.await(release);
            });
            creator.setDaemon(true); check(creator.isDaemon(), "before start");
            scope.start(creator); scope.await(ready);
            Thread child = inherited.get();
            check(child.isDaemon() && creator.isAlive(), "daemon inheritance");
            scope.start(child); scope.join(child);
            expect(IllegalThreadStateException.class, () -> creator.setDaemon(false));
            release.countDown(); scope.join(creator);
        }
        System.out.println("R08 daemon=before-start/inherited, live change=ISE, terminated=true");
    }

    public static void main(String[] args) throws InterruptedException {
        r01(); r02(); r03(); r04(); r05();
        isolatedControl("R04 interruption regression", () -> controllerRegression(true));
        isolatedControl("R05 interruption regression", () -> controllerRegression(false));
        r06(); r07(); r08();
    }
}
