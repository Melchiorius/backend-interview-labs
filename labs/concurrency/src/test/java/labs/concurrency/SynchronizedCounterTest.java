package labs.concurrency;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

class SynchronizedCounterTest {
    private static final TimeUnit NS = TimeUnit.NANOSECONDS;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void pending() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }
    // Identity-based failure capture is independent of Future cancellation.
    private static final class Failures {
        private final IdentityHashMap<Throwable, Boolean> seen = new IdentityHashMap<>();
        synchronized void record(Throwable error) { seen.putIfAbsent(error, false); }
        synchronized void reported(Throwable error) { seen.put(error, true); }
        synchronized List<Throwable> unreported() {
            List<Throwable> result = new ArrayList<>();
            for (var entry : seen.entrySet()) {
                if (!entry.getValue()) { result.add(entry.getKey()); entry.setValue(true); }
            }
            return result;
        }
    }
    private record Uncaught(Thread worker, Throwable error) {}
    private static final class Task<T> {
        final String id;
        Future<T> handle; // controller-owned reference
        int entries;     // body writes; read only after appropriate HB or termination
        boolean complete;
        Throwable failure;
        T result;
        String admission = "attempted"; // controller-owned classification
        Task(String id) { this.id = id; }
    }

    private static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted;
        final ThreadPoolExecutor pool;
        final List<CountDownLatch> permissions = new ArrayList<>();
        final List<Task<?>> tasks = new ArrayList<>();
        final List<Runnable> plain = new ArrayList<>();
        final List<Runnable> returned = new ArrayList<>();
        private final List<Thread> workers = new ArrayList<>();
        private final List<Uncaught> uncaught = new ArrayList<>();
        final Failures failures = new Failures();
        private final boolean late;
        Scope(int core, int max, int capacity, RejectedExecutionHandler handler) {
            this(core, max, capacity, handler, false);
        }
        Scope(int core, int max, int capacity, RejectedExecutionHandler handler, boolean late) {
            this.late = late;
            pool = new ThreadPoolExecutor(core, max, 1, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(capacity), worker -> {
                        Thread thread = new Thread(() -> {
                            try { worker.run(); }
                            catch (RuntimeException | Error failure) {
                                failures.record(failure);
                                throw failure; // do not swallow plain execute failure
                            }
                        }, "owned-executor-worker");
                        thread.setDaemon(true);
                        thread.setUncaughtExceptionHandler((actual, error) -> {
                            failures.record(error);
                            synchronized (uncaught) { uncaught.add(new Uncaught(actual, error)); }
                        });
                        synchronized (workers) { workers.add(thread); }
                        return thread; // factory never starts a thread
                    }, handler);
        }
        List<Thread> workers() { synchronized (workers) { return List.copyOf(workers); } }
        List<Uncaught> events() { synchronized (uncaught) { return List.copyOf(uncaught); } }
        long left() {
            long left = TimeUnit.SECONDS.toNanos(8) - (System.nanoTime() - started);
            check(left > 0, "work budget exhausted");
            return left;
        }
        void active() throws InterruptedException {
            pending();
            if (aborted) throw new InterruptedException("scope aborted");
            left();
        }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1);
            permissions.add(gate);
            return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            active();
            check(gate.await(left(), NS), "checkpoint timeout");
            active();
        }
        <T> Task<T> submit(String id, Callable<T> body) throws InterruptedException {
            active();
            Task<T> task = new Task<>(id);
            tasks.add(task);
            try {
                task.handle = pool.submit(() -> {
                    try {
                        active();
                        task.entries++;
                        T result = body.call();
                        task.result = result;
                        task.complete = true;
                        return result;
                    } catch (Exception | Error error) {
                        task.failure = error;
                        if (!(error instanceof InterruptedException && aborted)) failures.record(error);
                        throw error;
                    }
                });
                task.admission = "returned-handle"; // not proof of actual admission under silent policies
            } catch (RejectedExecutionException e) {
                task.admission = "rejected";
                throw e;
            }
            return task;
        }
        void execute(Runnable command) throws InterruptedException {
            active();
            plain.add(command);
            pool.execute(command);
        }
        <T> T get(Task<T> task) throws InterruptedException, ExecutionException, TimeoutException {
            active();
            T result;
            try { result = task.handle.get(left(), NS); }
            catch (ExecutionException e) { failures.reported(e.getCause()); throw e; }
            active();
            return result;
        }
        void held(CountDownLatch permission) throws InterruptedException {
            await(permission); // rechecks abort/interrupt after actual permission
        }
        void queued(Task<?> task) {
            left();
            check(pool.getQueue().size() == 1 && pool.getQueue().peek() == task.handle,
                    "exact queued wrapper " + task.id);
            task.admission = "observed-queued";
        }
        void normal(Task<?> task, Object value) {
            check(task.entries == 1 && task.complete && task.failure == null
                    && java.util.Objects.equals(value, task.result), "actual result " + task.id);
            task.admission = "accepted-normal-result";
        }
        void settledLost(Task<?> task, String disposition) throws Exception {
            active();
            check(!task.handle.isDone() && !pool.getQueue().contains(task.handle), "lost handle topology");
            try {
                task.handle.get(Math.min(left(), TimeUnit.MILLISECONDS.toNanos(20)), NS);
                throw new AssertionError("lost handle resolved normally");
            } catch (TimeoutException expected) { active(); }
            check(task.handle.cancel(false) && task.handle.isCancelled() && task.handle.isDone(), "settle lost handle");
            task.admission = disposition;
        }
        void shutdownNow() {
            List<Runnable> drained = pool.shutdownNow();
            returned.addAll(drained);
            AssertionError error = null;
            for (Runnable command : drained) {
                boolean known = plain.stream().anyMatch(x -> x == command);
                for (Task<?> task : tasks) {
                    if (task.handle == command) {
                        task.admission = "returned-never-started";
                        known = true;
                    }
                }
                if (!known) error = append(error, new AssertionError("unknown returned command"));
            }
            if (error != null) throw error;
        }
        void finish() throws InterruptedException {
            active();
            pool.shutdown();
            awaitFinished();
        }
        void awaitFinished() throws InterruptedException {
            active();
            check(pool.awaitTermination(left(), NS), "pool termination timeout");
            active();
            for (Thread worker : workers()) {
                active();
                if (worker.getState() == Thread.State.NEW) {
                    check(!worker.isAlive(), "unstarted worker live");
                    continue;
                }
                joinWorker(worker);
            }
            active();
            for (Task<?> task : tasks) if (task.handle != null) check(task.handle.isDone(), "unsettled " + task.id);
        }
        void joinWorker(Thread worker) throws InterruptedException {
            active();
            check(worker.join(Duration.ofNanos(left())), "worker join timeout");
            active();
            check(worker.getState() == Thread.State.TERMINATED && !worker.isAlive(), "worker not terminated");
        }
        private static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            if (first != next) first.addSuppressed(next);
            return first;
        }
        private static long cleanupLeft(long start) {
            return TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
        }
        @Override public void close() {
            long start = System.nanoTime();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            aborted = true;
            try {
                // Disable admission and collect actual never-started identities before cancelling.
                try { shutdownNow(); }
                catch (RuntimeException | Error e) { error = append(error, new AssertionError("shutdownNow failed", e)); }
                for (Task<?> task : tasks) {
                    try {
                        if (task.handle != null && !task.handle.isDone()) {
                            task.handle.cancel(true);
                        }
                    } catch (RuntimeException | Error e) { error = append(error, new AssertionError("cancel " + task.id, e)); }
                }
                for (Runnable command : returned) {
                    try {
                        if (command instanceof Future<?> future && !future.isDone()) future.cancel(false);
                    } catch (RuntimeException | Error e) { error = append(error, new AssertionError("returned settlement", e)); }
                }
                // Only permission gates, never a business completion signal.
                for (CountDownLatch gate : permissions) gate.countDown();
                boolean terminated = pool.isTerminated();
                while (!terminated) {
                    long left = cleanupLeft(start);
                    if (left <= 0) break;
                    try { terminated = pool.awaitTermination(left, NS); }
                    catch (InterruptedException e) { interrupted = true; }
                    catch (RuntimeException | Error e) {
                        error = append(error, new AssertionError("termination wait failed", e));
                        break;
                    }
                }
                if (!terminated) error = append(error, new AssertionError("cleanup pool not terminated"));
                // Registry read after the bounded termination attempt, includes late-created workers.
                for (Thread worker : workers()) {
                    if (worker.getState() == Thread.State.NEW) {
                        if (worker.isAlive()) error = append(error, new AssertionError("NEW worker live"));
                        continue;
                    }
                    while (worker.isAlive()) {
                        long left = cleanupLeft(start);
                        if (left <= 0) break;
                        try { worker.join(Duration.ofNanos(left)); }
                        catch (InterruptedException e) { interrupted = true; }
                        catch (RuntimeException | Error e) {
                            error = append(error, new AssertionError("cleanup join failed", e));
                            break;
                        }
                    }
                    if (worker.getState() != Thread.State.TERMINATED || worker.isAlive()) {
                        error = append(error, new AssertionError("cleanup worker not terminated"));
                    }
                }
                for (Task<?> task : tasks) {
                    if (task.handle != null && !task.handle.isDone()) {
                        error = append(error, new AssertionError("cleanup unsettled " + task.id));
                    }
                }
                for (Throwable failure : failures.unreported()) {
                    error = append(error, new AssertionError("unexpected task/worker failure", failure));
                }
                if (late) Thread.currentThread().interrupt();
            } finally {
                interrupted |= Thread.interrupted();
                if (interrupted) {
                    error = append(error, new AssertionError("controller interrupted during cleanup"));
                    Thread.currentThread().interrupt();
                }
            }
            if (error != null) throw error;
        }
    }

    private static Scope single(RejectedExecutionHandler handler) { return new Scope(1, 1, 1, handler); }
    private static Scope single() { return single(new ThreadPoolExecutor.AbortPolicy()); }
    private static Task<Integer> heldTask(Scope s, String id, CountDownLatch entered, CountDownLatch permission, int value)
            throws InterruptedException {
        return s.submit(id, () -> { entered.countDown(); s.held(permission); return value; });
    }
    private static void actualTermination(Scope s) {
        check(s.pool.isTerminated(), "pool actually terminated");
        check(!s.workers().isEmpty(), "actual factory registry");
        for (Thread t : s.workers()) {
            check(!t.isAlive() && (t.getState() == Thread.State.TERMINATED || t.getState() == Thread.State.NEW),
                    "no live registered worker; NEW not claimed terminated");
        }
        check(s.workers().stream().anyMatch(t -> t.getState() == Thread.State.TERMINATED), "actual started worker");
    }
    private static void rejected(Scope s, String id) throws InterruptedException {
        try {
            s.submit(id, () -> { throw new AssertionError("rejected body entered"); });
            throw new AssertionError("missing rejection");
        } catch (RejectedExecutionException expected) {
            Task<?> task = s.tasks.getLast();
            check(task.id.equals(id) && task.handle == null && "rejected".equals(task.admission), "actual rejection");
        }
    }
    private static void noRun(Task<?> task) {
        check(task.entries == 0 && !task.complete && task.failure == null, "body never entered " + task.id);
    }

    private static void h01() throws Exception {
        try (var s = single()) {
            Thread.currentThread().interrupt();
            try { s.await(new CountDownLatch(0)); throw new AssertionError("masked checkpoint"); }
            catch (InterruptedException e) {
                check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted(), "pending checkpoint");
            }
            var task = s.submit("H01", () -> 67);
            check(s.get(task) == 67, "actual completed result");
            Thread.currentThread().interrupt();
            try { s.get(task); throw new AssertionError("masked completed get"); }
            catch (InterruptedException e) {
                check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted(), "pending get");
            }
            s.finish(); s.normal(task, 67); actualTermination(s);
        }
    }
    private static void h02() throws Exception {
        try (var s = single()) {
            var task = s.submit("H02", () -> 67);
            check(s.get(task) == 67, "actual result");
            s.finish(); actualTermination(s);
            Thread.currentThread().interrupt();
            try { s.awaitFinished(); throw new AssertionError("masked completed termination"); }
            catch (InterruptedException e) {
                check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted(),
                        "pending completed pool/worker");
            }
            actualTermination(s);
            Thread worker = s.workers().stream().filter(t -> t.getState() == Thread.State.TERMINATED)
                    .findFirst().orElseThrow();
            Thread.currentThread().interrupt();
            try { s.joinWorker(worker); throw new AssertionError("masked completed worker join"); }
            catch (InterruptedException e) {
                check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted(),
                        "pending completed worker join");
            }
            actualTermination(s);
        }
    }
    private static Task<Integer> interruptible(Scope s, CountDownLatch entered, CountDownLatch permission, boolean[] observed)
            throws InterruptedException {
        return s.submit("interruptible", () -> {
            entered.countDown();
            try {
                s.held(permission);
                throw new AssertionError("no normal permission in this fixture");
            } catch (InterruptedException e) {
                observed[0] = true;
                throw e;
            }
        });
    }
    private static void h03() throws Exception {
        var s = single();
        var entered = new CountDownLatch(1);
        var permission = s.gate();
        boolean[] observed = {false};
        try {
            try (s) {
                interruptible(s, entered, permission, observed);
                s.await(entered);
                check(s.workers().stream().anyMatch(Thread::isAlive), "live participant");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup interrupt");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "cleanup error and restored flag");
            actualTermination(s);
            Task<?> actual = s.tasks.getFirst();
            check(observed[0] && actual.entries == 1 && !actual.complete && actual.handle.isDone(), "real cancellation");
        } finally { Thread.interrupted(); } // isolated deliberate flag
    }
    private static void h04() throws Exception {
        var s = new Scope(1, 1, 1, new ThreadPoolExecutor.AbortPolicy(), true);
        try {
            try (s) {
                var task = s.submit("H04", () -> 67);
                check(s.get(task) == 67, "actual result");
                s.finish(); actualTermination(s);
            }
            throw new AssertionError("masked late flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "late error and restored flag");
            actualTermination(s);
        } finally { Thread.interrupted(); }
    }
    private static void h05() throws Exception {
        var s = single();
        var primary = new IllegalStateException("independent controller primary");
        var sentinel = new IllegalArgumentException("real task sentinel");
        var entered = new CountDownLatch(1);
        var permission = s.gate();
        try {
            try (s) {
                var task = s.submit("H05", () -> {
                    entered.countDown();
                    try { s.held(permission); }
                    catch (InterruptedException e) { /* deliberate controlled abort below */ }
                    check(s.aborted, "abort before release");
                    throw sentinel;
                });
                s.await(entered);
                check(task.handle.cancel(false) && task.handle.isCancelled(), "hide future result, not task failure");
                throw primary;
            }
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1 && e.getSuppressed()[0].getCause() == sentinel
                    && e.getSuppressed()[0].getSuppressed().length == 0, "independent failure exactly once");
            actualTermination(s);
            var task = s.tasks.getFirst();
            check(task.failure == sentinel && task.entries == 1 && !task.complete && task.handle.isCancelled(), "actual hidden task error");
        }
    }
    private static void h06() throws Exception {
        var s = single();
        var entered = new CountDownLatch(1);
        // H06 needs the queued wrapper still present when shutdownNow enters STOP.
        // This is a non-business hold, deliberately NOT a registered permission.
        // It is never opened, including by close(). Only actual interruption (or
        // a failing deadline) ends it; abort alone cannot let A vacate the worker.
        var hold = new CountDownLatch(1);
        InterruptedException[] observed = {null};
        Task<Integer> a, b;
        try (s) {
            a = s.submit("H06 running", () -> {
                entered.countDown();
                try {
                    // No active()/held() here: even if abort was set before this
                    // call, await must observe a real interrupt, not a synthetic IE.
                    check(!hold.await(s.left(), NS), "unexpected hold release");
                    throw new AssertionError("H06 hold deadline exhausted");
                } catch (InterruptedException e) {
                    // shutdownNow and cancel(true) may both interrupt A; the later
                    // request can reassert its flag after await threw this real IE.
                    check(s.aborted, "actual cleanup interrupt after abort");
                    observed[0] = e;
                    throw e;
                }
            });
            s.await(entered);
            b = s.submit("H06 queued", () -> 67);
            s.queued(b);
            check(hold.getCount() == 1 && !a.handle.isDone(), "non-business hold intact");
        }
        actualTermination(s);
        check(s.aborted && hold.getCount() == 1 && observed[0] != null && a.entries == 1
                && a.failure == observed[0] && !a.complete && a.handle.isDone(), "actual running interruption");
        check(a.handle.isCancelled() || (a.handle.state() == Future.State.FAILED
                && a.handle.exceptionNow() == observed[0]), "running handle settled according to actual outcome");
        check(s.returned.size() == 1 && s.returned.getFirst() == b.handle
                && "returned-never-started".equals(b.admission) && b.handle.isCancelled()
                && b.handle.isDone(), "returned identity settled");
        noRun(b);
    }
    // Outer owned executor makes deliberate controller flags independent of main/JUnit.
    private static void isolated(Callable<Void> control) throws Exception {
        try (var s = single()) {
            var task = s.submit("isolated controller", control);
            s.get(task);
            s.finish(); s.normal(task, null); actualTermination(s);
        }
    }

    @Test
    void t01PreservesAllIncrementsFromConcurrentTasks() throws Exception {
        var counter = new SynchronizedCounter();
        try (var s = new Scope(8, 8, 8, new ThreadPoolExecutor.AbortPolicy())) {
            List<Task<Integer>> tasks = new ArrayList<>();
            for (int id = 0; id < 8; id++) {
                tasks.add(s.submit("counter-" + id, () -> {
                    for (int i = 0; i < 10_000; i++) {
                        s.active();
                        counter.increment();
                    }
                    return 10_000;
                }));
            }
            for (Task<Integer> task : tasks) check(s.get(task) == 10_000, "actual normal task result");
            s.finish();
            for (Task<Integer> task : tasks) s.normal(task, 10_000);
            check(tasks.size() == 8, "eight completed tasks");
            actualTermination(s);
            // No other actor can hold this monitor after actual worker termination.
            check(counter.get() == 80_000L, "all 8 x 10000 increments");
        }
    }
    @Test void h01PendingCheckpointAndGet() throws Exception { isolated(() -> { h01(); return null; }); }
    @Test void h02CompletedPoolWorkerPending() throws Exception { isolated(() -> { h02(); return null; }); }
    @Test void h03InterruptedCleanupLiveTask() throws Exception { isolated(() -> { h03(); return null; }); }
    @Test void h04LateCleanupFlag() throws Exception { isolated(() -> { h04(); return null; }); }
    @Test void h05HiddenTaskFailureSuppression() throws Exception { isolated(() -> { h05(); return null; }); }
    @Test void h06ReturnedHandleAndRunningTermination() throws Exception { isolated(() -> { h06(); return null; }); }
}
