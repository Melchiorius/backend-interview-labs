// Theory: knowledge/03-concurrency/executors.md
// Theory: knowledge/03-concurrency/futures.md
// Theory: knowledge/03-concurrency/countdown-latch.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/03-concurrency/blocking-queues.md
// Theory: knowledge/01-java-core/exceptions.md

package edu.labs.tasks;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.*;

final class BoundedTaskBatchTest {
    @BeforeAll static void codeSource() {
        System.out.println("TASK_BATCH_CODESOURCE=" +
                BoundedTaskBatch.class.getProtectionDomain().getCodeSource().getLocation());
    }

    private static long remaining(long start, int seconds) {
        long left = TimeUnit.SECONDS.toNanos(seconds) - (System.nanoTime() - start);
        assertTrue(left > 0, "scenario/teardown budget exhausted");
        return left;
    }

    private static void waitGate(CountDownLatch gate, long start, String detail)
            throws InterruptedException {
        assertTrue(gate.await(remaining(start, 8), TimeUnit.NANOSECONDS), detail);
        remaining(start, 8);
    }

    private static void join(Thread thread, long start, int seconds) throws InterruptedException {
        if (thread.getState() == Thread.State.NEW) return;
        assertTrue(thread.join(Duration.ofNanos(remaining(start, seconds))), "actor did not join");
        assertFalse(thread.isAlive(), "actor still alive");
        remaining(start, seconds);
    }

    private static void propagate(Throwable failure) throws Exception {
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError(failure);
    }

    private static Throwable combine(Throwable primary, Throwable problem) {
        if (primary == null) return problem;
        if (primary != problem) primary.addSuppressed(problem);
        return primary;
    }

    private static final class Workers implements ThreadFactory {
        final List<Thread> threads = new CopyOnWriteArrayList<>();
        @Override public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "task-batch-worker-" + threads.size());
            thread.setDaemon(false);
            threads.add(thread);
            return thread;
        }
    }

    // Only the test owns this short recorder monitor. Acceptance is counted after
    // super.execute succeeds; body exits are recorded before returning to the Future.
    private static final class Pool extends ThreadPoolExecutor {
        private final Object trace = new Object();
        final CompletableFuture<Void> firstEntry;
        final RejectedExecutionException rejection;
        final long start;
        int attempts;
        private int accepted;
        private int exits;
        private int high;
        private final List<String> events = new ArrayList<>();

        Pool(int n, Workers workers, CompletableFuture<Void> firstEntry,
             RejectedExecutionException rejection, long start) {
            super(n, n, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16), workers, new AbortPolicy());
            this.firstEntry = firstEntry;
            this.rejection = rejection;
            this.start = start;
        }

        @Override public void execute(Runnable command) {
            // The one owner calls execute; rejection waits outside the recorder lock.
            int attempt;
            synchronized (trace) { attempt = ++attempts; }
            if (rejection != null && attempt == 2) {
                try {
                    firstEntry.get(remaining(start, 8), TimeUnit.NANOSECONDS);
                    remaining(start, 8);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("fixture rejection wait interrupted", failure);
                } catch (ExecutionException | TimeoutException failure) {
                    throw new AssertionError("first entry before rejection", failure);
                }
                throw rejection;
            }
            synchronized (trace) {
                super.execute(command);
                accepted++;
                high = Math.max(high, accepted - exits);
                events.add("accept" + accepted);
            }
        }

        void bodyExit(int slot) {
            synchronized (trace) {
                exits++;
                events.add("exit" + slot);
            }
        }

        int accepted() { synchronized (trace) { return accepted; } }
        int high() { synchronized (trace) { return high; } }
        List<String> events() { synchronized (trace) { return List.copyOf(events); } }
    }

    private static final class Scenario implements AutoCloseable {
        final long start = System.nanoTime();
        final Workers workers = new Workers();
        final AtomicIntegerArray calls = new AtomicIntegerArray(16);
        final AtomicIntegerArray exits = new AtomicIntegerArray(16);
        final List<CompletableFuture<Void>> entries = new ArrayList<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        final CountDownLatch closedWait = new CountDownLatch(1);
        final CompletableFuture<Void> done = new CompletableFuture<>();
        final Pool pool;
        volatile boolean aborting;
        volatile boolean interruptedAtClosedWait;
        final Queue<Error> workerErrors = new ConcurrentLinkedQueue<>();
        volatile Throwable failure;
        volatile List<TaskOutcome> result;
        Thread controller;

        Scenario(int workersCount) { this(workersCount, null); }

        Scenario(int workersCount, RejectedExecutionException rejection) {
            for (int i = 0; i < 16; i++) {
                entries.add(new CompletableFuture<>());
                permissions.add(new CountDownLatch(1));
            }
            pool = new Pool(workersCount, workers, entries.getFirst(), rejection, start);
        }

        Job job(int index, String id, Callable<Integer> action) {
            return new Job(id, () -> {
                calls.incrementAndGet(index);
                try {
                    assertFalse(aborting, "work after emergency abort");
                    entries.get(index).complete(null);
                    return action.call();
                } catch (Error unexpected) {
                    workerErrors.add(unexpected);
                    throw unexpected;
                } finally {
                    exits.incrementAndGet(index);
                    pool.bodyExit(index);
                }
            });
        }

        void gated(int index) throws InterruptedException {
            waitGate(permissions.get(index), start, "permission for " + index);
            assertFalse(aborting, "permission granted by teardown");
        }

        Integer interruptedBody() throws InterruptedException {
            try {
                waitGate(closedWait, start, "closed interruption gate");
                throw new AssertionError("closed interruption gate opened");
            } catch (InterruptedException expected) {
                assertFalse(aborting, "emergency interrupt is not owner evidence");
                assertEquals(1L, closedWait.getCount());
                interruptedAtClosedWait = true;
                throw expected;
            }
        }

        void start(List<Job> jobs, int limit, boolean pendingInterrupt) {
            controller = new Thread(() -> {
                try {
                    if (pendingInterrupt) Thread.currentThread().interrupt();
                    result = new BoundedTaskBatch().run(jobs, limit, pool);
                } catch (Throwable problem) {
                    failure = problem;
                } finally {
                    done.complete(null);
                }
            }, "task-batch-controller");
            controller.setDaemon(false);
            controller.start();
        }

        void entry(int index) throws Exception {
            CompletableFuture<Void> entry = entries.get(index);
            try {
                CompletableFuture.anyOf(entry, done).get(remaining(start, 8), TimeUnit.NANOSECONDS);
            } catch (TimeoutException failure) {
                throw new AssertionError("T03/T04 unmet causal entry slot " + index, failure);
            }
            remaining(start, 8);
            if (!entry.isDone()) {
                propagate(failure);
                fail("controller returned before required entry " + index);
            }
        }

        void joined() throws InterruptedException {
            join(controller, start, 8);
            assertTrue(pool.isShutdown(), "owned executor not shutdown");
            assertTrue(pool.isTerminated(), "owned executor not terminated");
            for (Thread worker : workers.threads) join(worker, start, 8);
        }

        List<TaskOutcome> success() throws Exception {
            join(controller, start, 8);
            propagate(failure);
            joined();
            assertNotNull(result);
            assertTrue(workerErrors.isEmpty(), "unexpected worker errors: " + workerErrors);
            return result;
        }

        void failed(Class<? extends Throwable> type) throws Exception {
            join(controller, start, 8);
            if (failure instanceof UnsupportedOperationException todo) throw todo;
            assertInstanceOf(type, failure);
            assertNull(result);
            joined();
            if (type != IllegalStateException.class) {
                assertTrue(workerErrors.isEmpty(), "unexpected worker errors: " + workerErrors);
            }
        }

        void counts(int n) {
            for (int i = 0; i < 16; i++) {
                assertEquals(i < n ? 1 : 0, calls.get(i), "calls at slot " + i);
                assertEquals(i < n ? 1 : 0, exits.get(i), "body exits at slot " + i);
            }
            assertEquals(n, pool.accepted());
        }

        @Override public void close() {
            long cleanup = System.nanoTime();
            boolean signal = Thread.interrupted();
            Throwable primary = null;
            aborting = true;
            if (controller != null && controller.isAlive()) controller.interrupt();
            permissions.forEach(CountDownLatch::countDown);
            try { if (!pool.isTerminated()) pool.shutdownNow(); }
            catch (RuntimeException | Error problem) { primary = problem; }
            if (controller != null) {
                try { join(controller, cleanup, 3); }
                catch (Throwable problem) {
                    if (problem instanceof InterruptedException) signal = true;
                    primary = combine(primary, problem);
                }
            }
            try {
                if (!pool.isTerminated()) {
                    assertTrue(pool.awaitTermination(remaining(cleanup, 3), TimeUnit.NANOSECONDS),
                            "test cleanup pool did not terminate");
                }
                assertTrue(pool.isTerminated());
            } catch (Throwable problem) {
                if (problem instanceof InterruptedException) signal = true;
                primary = combine(primary, problem);
            }
            for (Thread worker : workers.threads) {
                try { join(worker, cleanup, 3); }
                catch (Throwable problem) {
                    if (problem instanceof InterruptedException) signal = true;
                    primary = combine(primary, problem);
                }
            }
            if (signal) Thread.currentThread().interrupt();
            if (primary != null) throw new AssertionError("test teardown failed", primary);
        }
    }

    private static List<Job> simpleJobs(Scenario s, int count) {
        List<Job> jobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int slot = i;
            jobs.add(s.job(i, "J" + i, () -> slot));
        }
        return jobs;
    }

    private static void outcome(List<TaskOutcome> result, int i, String id, Integer value,
                                Exception failure) {
        TaskOutcome actual = result.get(i);
        assertEquals(id, actual.id(), "input association");
        assertEquals(value, actual.value(), "value at " + id);
        assertSame(failure, actual.failure(), "cause at " + id);
        assertEquals(failure == null, actual.succeeded());
    }

    @Test void t01ValidationAndBoundaries() throws Exception {
        BoundedTaskBatch batch = new BoundedTaskBatch();
        // Exercise the valid empty path first: starter fails at the functional TODO.
        try (Scenario s = new Scenario(1)) {
            s.start(List.of(), 4, false);
            List<TaskOutcome> empty = s.success();
            assertEquals(List.of(), empty);
            assertThrows(UnsupportedOperationException.class,
                    () -> empty.add(new TaskOutcome("X", 1, null)));
            s.counts(0);
        }
        assertThrows(NullPointerException.class, () -> new Job(null, () -> 1));
        assertThrows(NullPointerException.class, () -> new Job("x", null));
        assertThrows(IllegalArgumentException.class, () -> new Job("  ", () -> 1));
        assertThrows(NullPointerException.class, () -> new TaskOutcome(null, 1, null));
        assertThrows(IllegalArgumentException.class, () -> new TaskOutcome(" ", 1, null));
        assertThrows(IllegalArgumentException.class, () -> new TaskOutcome("x", 1, new IOException()));
        try (Scenario s = new Scenario(3)) {
            Job first = s.job(0, new String("equal"), () -> 1);
            Job duplicate = s.job(1, new String("equal"), () -> 2);
            List<Job> invalid = new ArrayList<>(List.of(first));
            invalid.add(null);
            assertThrows(NullPointerException.class, () -> batch.run(null, 1, s.pool));
            assertThrows(NullPointerException.class, () -> batch.run(invalid, 1, s.pool));
            assertThrows(NullPointerException.class, () -> batch.run(List.of(first), 1, null));
            assertThrows(IllegalArgumentException.class, () -> batch.run(List.of(first, duplicate), 2, s.pool));
            assertThrows(IllegalArgumentException.class, () -> batch.run(List.of(first), 0, s.pool));
            assertThrows(IllegalArgumentException.class, () -> batch.run(List.of(first), 5, s.pool));
            List<Job> oversized = new ArrayList<>();
            for (int i = 0; i < 17; i++) oversized.add(new Job("N" + i, () -> 0));
            assertThrows(IllegalArgumentException.class, () -> batch.run(oversized, 4, s.pool));
            assertEquals(0, s.pool.attempts);
            assertFalse(s.pool.isShutdown());
            s.counts(0);
        }
        for (int n : new int[]{1, 16}) {
            try (Scenario s = new Scenario(4)) {
                s.start(simpleJobs(s, n), n == 1 ? 1 : 4, false);
                List<TaskOutcome> result = s.success();
                assertEquals(n, result.size());
                for (int i = 0; i < n; i++) outcome(result, i, "J" + i, i, null);
                s.counts(n);
            }
        }
        try (Scenario s = new Scenario(2)) {
            AtomicInteger invoked = new AtomicInteger();
            Callable<Integer> shared = () -> { invoked.incrementAndGet(); return 67; };
            s.start(List.of(new Job("same", shared), new Job("SAME", shared)), 4, false);
            List<TaskOutcome> result = s.success();
            outcome(result, 0, "same", 67, null);
            outcome(result, 1, "SAME", 67, null);
            assertEquals(2, invoked.get());
            assertEquals(2, s.pool.accepted());
        }
    }

    @Test void t02OutcomesAndOwnership() throws Exception {
        Exception[] errors = {new IOException("checked"), new IllegalArgumentException("unchecked"),
                new InterruptedException("task IE"), new CancellationException("task cancellation")};
        try (Scenario s = new Scenario(3)) {
            List<Job> jobs = new ArrayList<>();
            jobs.add(s.job(0, "A", () -> 67));
            jobs.add(s.job(1, "B", () -> null));
            for (int i = 0; i < errors.length; i++) {
                Exception failure = errors[i];
                jobs.add(s.job(i + 2, "E" + i, () -> { throw failure; }));
            }
            jobs.add(s.job(6, "Z", () -> 7));
            s.start(jobs, 2, false);
            List<TaskOutcome> result = s.success();
            assertEquals(7, result.size());
            outcome(result, 0, "A", 67, null);
            outcome(result, 1, "B", null, null);
            for (int i = 0; i < errors.length; i++) outcome(result, i + 2, "E" + i, null, errors[i]);
            outcome(result, 6, "Z", 7, null);
            assertThrows(UnsupportedOperationException.class,
                    () -> result.set(0, new TaskOutcome("A", 99, null)));
            outcome(result, 0, "A", 67, null);
            s.counts(7);
        }
        try (Scenario s = new Scenario(2)) {
            List<Job> input = new ArrayList<>(List.of(s.job(0, "A", () -> { s.gated(0); return 67; }),
                    s.job(1, "B", () -> 7), s.job(2, "C", () -> null)));
            s.start(input, 1, false);
            s.entry(0);
            input.set(1, new Job("wrong", () -> 99));
            input.remove(2);
            s.permissions.getFirst().countDown();
            List<TaskOutcome> result = s.success();
            assertEquals(3, result.size());
            outcome(result, 0, "A", 67, null);
            outcome(result, 1, "B", 7, null);
            outcome(result, 2, "C", null, null);
            s.counts(3);
        }
    }

    @Test void t03CompletionDrivenRefill() throws Exception {
        IOException sentinel = new IOException("ordinary B");
        try (Scenario s = new Scenario(3)) {
            s.start(List.of(s.job(0, "A", () -> { s.gated(0); return 67; }),
                    s.job(1, "B", () -> { s.gated(1); throw sentinel; }),
                    s.job(2, "C", () -> 7)), 2, false);
            s.entry(0);
            s.entry(1);
            s.permissions.get(1).countDown();
            s.entry(2); // Positive progress while A is still held.
            assertEquals(1L, s.permissions.get(0).getCount());
            List<String> events = s.pool.events();
            assertTrue(events.indexOf("exit1") >= 0
                    && events.indexOf("exit1") < events.indexOf("accept3"),
                    "T03 early admission before B body exit: " + events);
            assertTrue(s.pool.high() <= 2, "T03 admission window: " + events);
            s.permissions.get(0).countDown();
            List<TaskOutcome> result = s.success();
            assertEquals(3, result.size());
            outcome(result, 0, "A", 67, null);
            outcome(result, 1, "B", null, sentinel);
            outcome(result, 2, "C", 7, null);
            s.counts(3);
            System.out.println("T03 C-before-release-A=true trace=" + s.pool.events());
        }
    }

    @Test void t04WindowBoundaries() throws Exception {
        for (int limit : new int[]{1, 2}) {
            try (Scenario s = new Scenario(limit + 1)) {
                List<Job> jobs = new ArrayList<>();
                for (int i = 0; i < 5; i++) {
                    int slot = i;
                    jobs.add(s.job(slot, "J" + slot, () -> { s.gated(slot); return slot; }));
                }
                s.start(jobs, limit, false);
                for (int i = 0; i < limit; i++) s.entry(i);
                for (int i = 0; i < 5; i++) {
                    s.entry(i);
                    s.permissions.get(i).countDown();
                    if (i + limit < 5) s.entry(i + limit);
                }
                List<TaskOutcome> result = s.success();
                assertEquals(5, result.size());
                for (int i = 0; i < 5; i++) outcome(result, i, "J" + i, i, null);
                s.counts(5);
                assertTrue(s.pool.high() <= limit, "T04 admission window limit=" + limit
                        + " observed=" + s.pool.high() + " trace=" + s.pool.events());
                System.out.println("T04 limit=" + limit + " high=" + s.pool.high() + " trace=" + s.pool.events());
            }
        }
    }

    @Test void t05PartialRejection() throws Exception {
        RejectedExecutionException sentinel = new RejectedExecutionException("controlled second");
        try (Scenario s = new Scenario(3, sentinel)) {
            s.start(List.of(s.job(0, "A", s::interruptedBody), s.job(1, "B", () -> 67),
                    s.job(2, "C", () -> 7)), 2, false);
            s.entry(0);
            s.failed(RejectedExecutionException.class);
            assertSame(sentinel, s.failure);
            assertEquals(0, sentinel.getSuppressed().length);
            assertTrue(s.interruptedAtClosedWait);
            assertEquals(2, s.pool.attempts);
            s.counts(1);
        }
    }

    @Test void t06CallerInterruption() throws Exception {
        try (Scenario s = new Scenario(2)) {
            s.start(List.of(s.job(0, "A", s::interruptedBody), s.job(1, "B", () -> 7)), 1, false);
            s.entry(0);
            s.controller.interrupt();
            s.failed(InterruptedException.class);
            assertTrue(s.interruptedAtClosedWait);
            assertEquals(1, s.pool.attempts);
            s.counts(1);
        }
    }

    @Test void t07PendingInterruptAndFastPath() throws Exception {
        for (int count : new int[]{1, 0}) {
            try (Scenario s = new Scenario(2)) {
                s.start(simpleJobs(s, count), 2, true);
                s.failed(InterruptedException.class);
                assertEquals(0, s.pool.attempts);
                s.counts(0);
            }
        }
        try (Scenario s = new Scenario(2)) {
            s.start(simpleJobs(s, 1), 2, false);
            outcome(s.success(), 0, "J0", 0, null);
            s.counts(1);
        }
        try (Scenario s = new Scenario(2)) {
            AssertionError sentinel = new AssertionError("unexpected body Error");
            s.start(List.of(s.job(0, "A", () -> { throw sentinel; })), 1, false);
            s.failed(IllegalStateException.class);
            assertSame(sentinel, s.failure.getCause());
            assertEquals(List.of(sentinel), List.copyOf(s.workerErrors));
            s.counts(1);
        }
    }
}
