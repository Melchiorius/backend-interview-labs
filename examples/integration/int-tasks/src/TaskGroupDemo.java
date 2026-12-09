// Theory: knowledge/01-java-core/records.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/02-collections/contracts.md
// Theory: knowledge/03-concurrency/executors.md
// Theory: knowledge/03-concurrency/futures.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/03-concurrency/countdown-latch.md

import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.stream.Collectors;

/** Fixed small group: submit once per input, get in input order. */
public final class TaskGroupDemo {
    record Job(String id, Callable<Integer> action) {
        Job {
            Objects.requireNonNull(id);
            Objects.requireNonNull(action);
            if (id.isBlank()) throw new IllegalArgumentException("blank id");
        }
    }
    record TaskOutcome(String id, Integer value, Exception failure) {
        TaskOutcome {
            Objects.requireNonNull(id);
            if (id.isBlank() || (failure != null && value != null))
                throw new IllegalArgumentException("invalid outcome");
        }
    }

    static List<TaskOutcome> runGroup(List<Job> jobs, int limit, ExecutorService owned)
            throws InterruptedException {
        List<Job> input = validate(jobs, limit, owned, limit);
        List<Future<TaskOutcome>> handles = new ArrayList<>();
        try {
            interruptPoint();
            for (Job job : input) {
                interruptPoint();
                Future<TaskOutcome> handle = owned.submit(() -> evaluate(job));
                handles.add(handle);
                interruptPoint();
            }
            List<TaskOutcome> outcomes = new ArrayList<>();
            for (Future<TaskOutcome> handle : handles) {
                interruptPoint();
                outcomes.add(get(handle));
                interruptPoint();
            }
            List<TaskOutcome> result = List.copyOf(outcomes);
            finish(owned);
            interruptPoint();
            return result;
        } catch (InterruptedException | RuntimeException | Error primary) {
            abort(owned, handles, primary);
            throw primary;
        }
    }

    private static void interruptPoint() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("batch owner interrupted");
    }

    private static TaskOutcome evaluate(Job job) {
        Integer value;
        try {
            value = job.action().call();
        } catch (Exception failure) {
            return new TaskOutcome(job.id(), null, failure);
        }
        return new TaskOutcome(job.id(), value, null);
    }

    private static <T> T get(Future<T> handle) throws InterruptedException {
        try {
            return handle.get();
        } catch (ExecutionException failure) {
            throw new IllegalStateException("unexpected task failure", failure.getCause());
        } catch (CancellationException failure) {
            throw new IllegalStateException("unexpected handle cancellation", failure);
        }
    }

    private static List<Job> validate(List<Job> jobs, int limit, ExecutorService owned, int max) {
        Objects.requireNonNull(owned, "owned");
        List<Job> copy = List.copyOf(jobs);
        if (limit < 1 || limit > 4 || copy.size() > max) {
            throw new IllegalArgumentException("invalid batch size or limit");
        }
        Set<String> ids = new HashSet<>();
        for (Job job : copy) {
            if (!ids.add(job.id())) throw new IllegalArgumentException("duplicate id");
        }
        return copy;
    }

    private static void finish(ExecutorService owned) throws InterruptedException {
        interruptPoint();
        long start = System.nanoTime();
        owned.shutdown();
        long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
        if (remaining <= 0 || !owned.awaitTermination(remaining, TimeUnit.NANOSECONDS)
                || !owned.isTerminated()) {
            throw new IllegalStateException("normal termination not confirmed");
        }
        interruptPoint();
    }

    private static void suppress(Throwable primary, Throwable failure) {
        if (primary != failure) primary.addSuppressed(failure);
    }

    // One cleanup budget. Never await a completion for an unaccepted task or wrapper.
    private static void abort(ExecutorService owned, List<? extends Future<?>> handles,
                              Throwable primary) {
        long start = System.nanoTime();
        boolean interrupted = Thread.interrupted();
        if (interrupted) suppress(primary, new InterruptedException("pending interrupt during cleanup"));
        try {
            for (Future<?> handle : handles) {
                try {
                    if (!handle.isDone()) handle.cancel(true);
                } catch (RuntimeException | Error failure) {
                    suppress(primary, failure);
                }
            }
            try {
                owned.shutdownNow();
            } catch (RuntimeException | Error failure) {
                suppress(primary, failure);
            }
            boolean terminated = false;
            try {
                while (!(terminated = owned.isTerminated())) {
                    long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
                    if (remaining <= 0) break;
                    try {
                        terminated = owned.awaitTermination(remaining, TimeUnit.NANOSECONDS)
                                && owned.isTerminated();
                        if (terminated) break;
                    } catch (InterruptedException failure) {
                        interrupted = true;
                        suppress(primary, failure);
                    }
                }
                if (!terminated) suppress(primary, new IllegalStateException("cleanup termination not confirmed"));
            } catch (RuntimeException | Error failure) {
                suppress(primary, failure);
            }
        } finally {
            // An interrupt from cleanup, not the already-propagated primary IE.
            if (Thread.interrupted()) {
                interrupted = true;
                suppress(primary, new InterruptedException("late cleanup interrupt"));
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private static long remaining(long start, int seconds) {
        long left = TimeUnit.SECONDS.toNanos(seconds) - (System.nanoTime() - start);
        check(left > 0, "scenario/teardown budget exhausted");
        return left;
    }

    private static void await(CountDownLatch gate, long start, String detail)
            throws InterruptedException {
        check(gate.await(remaining(start, 8), TimeUnit.NANOSECONDS), detail);
        remaining(start, 8);
    }

    private static void join(Thread thread, long start, int seconds) throws InterruptedException {
        if (thread.getState() == Thread.State.NEW) return;
        check(thread.join(java.time.Duration.ofNanos(remaining(start, seconds))), "actor did not join");
        check(!thread.isAlive(), "actor still alive");
        remaining(start, seconds);
    }

    private static final class Workers implements ThreadFactory {
        final List<Thread> threads = new CopyOnWriteArrayList<>();
        @Override public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "group-worker-" + threads.size());
            thread.setDaemon(false);
            threads.add(thread);
            return thread;
        }
    }

    // Only the fixture observes actual submitted handles. runGroup never reads this ledger.
    private static final class Pool extends ThreadPoolExecutor {
        final List<Future<?>> handles = new CopyOnWriteArrayList<>();
        final CompletableFuture<Future<?>> secondHandle = new CompletableFuture<>();
        final CountDownLatch firstEntry;
        final RejectedExecutionException rejection;
        final long start;
        int attempts;

        Pool(int n, Workers workers, CountDownLatch firstEntry, RejectedExecutionException rejection,
             long start) {
            super(n, n, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(n), workers, new AbortPolicy());
            this.firstEntry = firstEntry;
            this.rejection = rejection;
            this.start = start;
        }

        @Override public void execute(Runnable command) {
            attempts++;
            if (rejection != null && attempts == 2) {
                try {
                    await(firstEntry, start, "A did not enter before second submission");
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("fixture rejection wait interrupted", failure);
                }
                throw rejection;
            }
            super.execute(command);
        }

        @Override public <T> Future<T> submit(Callable<T> action) {
            Future<T> handle = super.submit(action);
            handles.add(handle);
            if (handles.size() == 2) secondHandle.complete(handle);
            return handle;
        }
    }

    private static final class Scenario implements AutoCloseable {
        final long start = System.nanoTime();
        final Workers workers = new Workers();
        final CountDownLatch entry = new CountDownLatch(1);
        final CountDownLatch permission = new CountDownLatch(1);
        final CountDownLatch bExit = new CountDownLatch(1);
        final CountDownLatch closedWait = new CountDownLatch(1);
        final AtomicIntegerArray calls = new AtomicIntegerArray(3);
        final AtomicIntegerArray exits = new AtomicIntegerArray(3);
        final Pool pool;
        volatile boolean aborting;
        volatile boolean interrupted;
        final Queue<Error> unexpectedWorkerErrors = new ConcurrentLinkedQueue<>();
        volatile Throwable failure;
        volatile List<TaskOutcome> result;
        Thread controller;

        Scenario(int workersCount, RejectedExecutionException rejection) {
            pool = new Pool(workersCount, workers, entry, rejection, start);
        }

        Job job(int index, String id, Callable<Integer> body) {
            return new Job(id, () -> {
                calls.incrementAndGet(index);
                try {
                    check(!aborting, "unexpected work after abort");
                    return body.call();
                } catch (Error unexpected) {
                    unexpectedWorkerErrors.add(unexpected);
                    throw unexpected;
                } finally {
                    exits.incrementAndGet(index);
                    if (index == 1) bExit.countDown();
                }
            });
        }

        void run(List<Job> jobs) {
            controller = new Thread(() -> {
                try { result = runGroup(jobs, 3, pool); }
                catch (Throwable problem) { failure = problem; }
            }, "group-controller");
            controller.setDaemon(false);
            controller.start();
        }

        boolean joined() throws InterruptedException {
            join(controller, start, 8);
            check(pool.isShutdown() && pool.isTerminated(), "pool not terminated");
            check(!workers.threads.isEmpty(), "no actual worker");
            check(unexpectedWorkerErrors.isEmpty(), "unexpected worker errors: " + unexpectedWorkerErrors);
            for (Thread worker : workers.threads) join(worker, start, 8);
            return !controller.isAlive() && workers.threads.stream().noneMatch(Thread::isAlive);
        }

        String counts() { return calls.get(0) + "," + calls.get(1) + "," + calls.get(2); }

        @Override public void close() {
            long cleanup = System.nanoTime();
            boolean signal = Thread.interrupted();
            Throwable primary = null;
            aborting = true;
            if (controller != null && controller.isAlive()) controller.interrupt();
            permission.countDown(); // never open closedWait
            try { if (!pool.isTerminated()) pool.shutdownNow(); }
            catch (RuntimeException | Error problem) { primary = problem; }
            List<Thread> actors = new ArrayList<>();
            if (controller != null) actors.add(controller);
            actors.addAll(workers.threads);
            for (Thread actor : actors) {
                try { join(actor, cleanup, 3); }
                catch (Throwable problem) {
                    if (problem instanceof InterruptedException) signal = true;
                    if (primary == null) primary = problem; else suppress(primary, problem);
                }
            }
            try {
                if (!pool.isTerminated())
                    check(pool.awaitTermination(remaining(cleanup, 3), TimeUnit.NANOSECONDS)
                            && pool.isTerminated(), "fixture pool not terminated");
                check(workers.threads.stream().noneMatch(Thread::isAlive), "worker still alive");
            } catch (Throwable problem) {
                if (problem instanceof InterruptedException) signal = true;
                if (primary == null) primary = problem; else suppress(primary, problem);
            } finally {
                if (signal) Thread.currentThread().interrupt();
            }
            if (primary != null) throw new AssertionError("fixture teardown failed", primary);
        }
    }

    private static String c01() throws Exception {
        IOException sentinel = new IOException("C");
        try (Scenario s = new Scenario(3, null)) {
            s.run(List.of(s.job(0, "A", () -> {
                s.entry.countDown();
                await(s.permission, s.start, "A permission");
                check(!s.aborting, "A released by teardown");
                return null;
            }), s.job(1, "B", () -> 67), s.job(2, "C", () -> { throw sentinel; })));
            await(s.entry, s.start, "A entry");
            Future<?> b = s.pool.secondHandle.get(remaining(s.start, 8), TimeUnit.NANOSECONDS);
            Object observed = b.get(remaining(s.start, 8), TimeUnit.NANOSECONDS);
            remaining(s.start, 8);
            await(s.bExit, s.start, "B exit");
            boolean beforeA = observed instanceof TaskOutcome outcome && outcome.id().equals("B")
                    && Objects.equals(outcome.value(), 67) && outcome.failure() == null
                    && s.permission.getCount() == 1 && s.exits.get(1) == 1;
            check(beforeA, "B actual handle before A");
            s.permission.countDown();
            boolean joined = s.joined();
            check(s.failure == null, "controller failure: " + s.failure);
            List<TaskOutcome> result = s.result;
            check(result != null && result.size() == 3, "missing outcomes");
            String order = result.stream().map(TaskOutcome::id).collect(Collectors.joining(","));
            check(order.equals("A,B,C"), "wrong order");
            TaskOutcome a = result.get(0), c = result.get(2);
            check(a.value() == null && a.failure() == null && result.get(1).equals(observed)
                    && c.value() == null && c.failure() == sentinel, "wrong values/causes");
            String immutable;
            try { result.set(0, new TaskOutcome("A", 99, null)); throw new AssertionError("mutable list"); }
            catch (UnsupportedOperationException expected) { immutable = expected.getClass().getSimpleName(); }
            check(result.get(0).equals(a), "changed outcome");
            boolean exited = s.exits.get(0) == 1 && s.exits.get(1) == 1 && s.exits.get(2) == 1;
            check(exited && joined && s.counts().equals("1,1,1") && s.pool.handles.size() == 3
                    && s.pool.attempts == 3, "counts/lifecycle");
            return "C01 PASS order=" + order + " values=" + a.value() + "," + result.get(1).value()
                    + ",FAILED failure=" + c.failure().getClass().getSimpleName()
                    + " cause=" + (c.failure() == sentinel) + " calls=" + s.counts()
                    + " accepted=" + s.pool.handles.size() + " beforeA=" + beforeA
                    + " immutable=" + immutable + " exited=" + exited + " closed=" + s.pool.isShutdown()
                    + " terminated=" + s.pool.isTerminated() + " joined=" + joined;
        }
    }

    private static String c02() throws Exception {
        RejectedExecutionException rejection = new RejectedExecutionException("controlled second");
        try (Scenario s = new Scenario(2, rejection)) {
            s.run(List.of(s.job(0, "A", () -> {
                s.entry.countDown();
                try {
                    await(s.closedWait, s.start, "unexpected closed-wait release");
                    throw new AssertionError("closed wait opened");
                } catch (InterruptedException expected) {
                    check(!s.aborting && s.closedWait.getCount() == 1, "not owner interruption");
                    s.interrupted = true;
                    throw expected;
                }
            }), s.job(1, "B", () -> 67), s.job(2, "C", () -> 7)));
            boolean joined = s.joined();
            boolean entered = s.entry.getCount() == 0;
            boolean exited = s.exits.get(0) == 1 && s.exits.get(1) == 0 && s.exits.get(2) == 0;
            check(s.failure == rejection && s.result == null && rejection.getSuppressed().length == 0
                    && s.pool.attempts == 2 && s.pool.handles.size() == 1 && s.counts().equals("1,0,0")
                    && entered && s.interrupted && exited && joined, "partial rejection contract");
            return "C02 PASS rejected=" + s.failure.getClass().getSimpleName()
                    + " identity=" + (s.failure == rejection) + " attempts=" + s.pool.attempts
                    + " accepted=" + s.pool.handles.size() + " calls=" + s.counts()
                    + " entered=" + entered + " interrupted=" + s.interrupted + " exited=" + exited
                    + " noReturn=" + (s.result == null) + " suppressed=" + rejection.getSuppressed().length
                    + " closed=" + s.pool.isShutdown() + " terminated=" + s.pool.isTerminated() + " joined=" + joined;
        }
    }

    public static void main(String[] args) throws Exception {
        String first = c01();
        String second = c02();
        System.out.println(first);
        System.out.println(second);
    }
}
