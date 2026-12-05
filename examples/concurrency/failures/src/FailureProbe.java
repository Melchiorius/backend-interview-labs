// Theory: knowledge/03-concurrency/failures.md
// Theory: knowledge/03-concurrency/executors.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.lang.management.ManagementFactory;
import java.lang.management.LockInfo;
import java.lang.management.ThreadInfo;
import java.util.Arrays;

public class FailureProbe {
    private static final TimeUnit NS = TimeUnit.NANOSECONDS;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void pending() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }
    @FunctionalInterface
    private interface Action { void run() throws Exception; }
    private static <E extends Throwable> E expect(Class<E> type, Action action) throws Exception {
        try { action.run(); }
        catch (Throwable error) {
            if (type.isInstance(error)) return type.cast(error);
            throw error;
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }
    private static final class Abort extends CancellationException {
        private static final long serialVersionUID = 1L;
        Abort() { super("cooperative abort, not IE"); }
    }
    private static final class Body<T> {
        final String id;
        int entries;
        Thread actor;
        T value;
        Throwable failure;
        volatile boolean exited, normalRequested;
        Throwable expectedCancellation;
        InterruptedException normalInterrupt, independentInterrupt;
        boolean normal;
        int installs, cleanups;
        Body(String id) { this.id = id; }
    }
    private static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted;
        final List<Future<?>> handles = new ArrayList<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        final List<Thread> threads = new ArrayList<>();
        final List<Runnable> commands = new ArrayList<>();
        final List<Runnable> drained = new ArrayList<>();
        final IdentityHashMap<Throwable, Boolean> failures = new IdentityHashMap<>();
        final IdentityHashMap<Future<?>, Body<?>> bodies = new IdentityHashMap<>();
        final List<Body<?>> enteredBodies = new ArrayList<>();
        final IdentityHashMap<Thread, Boolean> stopActors = new IdentityHashMap<>();
        final IdentityHashMap<Throwable, String> labels = new IdentityHashMap<>();
        final List<Thread> poolActors = new ArrayList<>();
        ThreadPoolExecutor pool;
        final boolean late;
        Scope() { this(false); }
        Scope(boolean late) { this.late = late; }
        long left() {
            long n = TimeUnit.SECONDS.toNanos(8) - (System.nanoTime() - started);
            check(n > 0, "work deadline");
            return n;
        }
        void active() throws InterruptedException {
            pending();
            check(!aborted, "normal work after abort");
            left();
        }
        synchronized void record(Throwable e) { record(e, "unexpected actual body failure"); }
        synchronized void record(Throwable e, String label) {
            failures.putIfAbsent(e, false);
            labels.putIfAbsent(e, label);
        }
        // Cleanup can report a failed join while a late actor still records an error.
        synchronized String failureLabel(Throwable error) {
            return labels.getOrDefault(error, "unexpected actual body failure");
        }
        synchronized void requestStop(Thread actor) { stopActors.put(actor, true); }
        synchronized boolean requested(Body<?> b) { return stopActors.containsKey(b.actor); }
        synchronized Thread newPoolThread(Runnable task) {
            Thread t = newThread(task);
            poolActors.add(t);
            return t;
        }
        synchronized void requestPoolStop() {
            for (Thread t : poolActors) requestStop(t);
        }
        void requestNormalInterrupt(Body<?> b, Thread actor) {
            check(!aborted && b.actor == actor && !b.exited
                    && workers().stream().anyMatch(t -> t == actor), "explicit request to actual cycle actor");
            b.normalRequested = true;
        }
        // Only at specified operations of closed fixtures with owned interrupt sources.
        void observedInterrupt(Body<?> b, InterruptedException error) {
            check(b.actor == Thread.currentThread(), "controlled operation actor");
            if (requested(b)) b.expectedCancellation = error;
            else if (b.normalRequested) b.normalInterrupt = error;
        }
        boolean controlledWait(Body<?> b, CountDownLatch gate, long nanos) throws InterruptedException {
            try { return gate.await(nanos, NS); }
            catch (InterruptedException error) { observedInterrupt(b, error); throw error; }
        }
        boolean controlledLock(Body<?> b, ReentrantLock lock) throws InterruptedException {
            try { return lock.tryLock(left(), NS); }
            catch (InterruptedException error) { observedInterrupt(b, error); throw error; }
        }
        void controlledActive(Body<?> b) throws InterruptedException {
            if (Thread.interrupted()) {
                var error = new InterruptedException("worker pending at controlled checkpoint");
                observedInterrupt(b, error);
                throw error;
            }
            if (aborted) throw new Abort();
            left();
        }
        void activeFor(Body<?> b) throws InterruptedException {
            if (b == null) active(); else controlledActive(b);
        }
        void independentInterrupt(Body<?> b, InterruptedException error) {
            check(b.actor == Thread.currentThread() && !requested(b) && !b.normalRequested,
                    "independent origin before request");
            b.independentInterrupt = error;
        }
        // Match only the actual body associated with this known handle, not
        // arbitrary cause chains or unrelated registry entries.
        synchronized void delivered(Future<?> handle, Throwable wrapper) {
            Body<?> b = bodies.get(handle);
            if (b == null || b.failure == null) return;
            Throwable actual = b.failure;
            if ((wrapper == actual || wrapper.getCause() == actual) && failures.containsKey(actual))
                failures.put(actual, true);
        }
        <F extends Future<?>> F associate(F handle, Body<?> body) {
            bodies.put(handle, body); return handle;
        }
        synchronized List<Throwable> unreported() {
            var result = new ArrayList<Throwable>();
            for (var entry : failures.entrySet()) {
                if (!entry.getValue()) { result.add(entry.getKey()); entry.setValue(true); }
            }
            return result;
        }
        <F extends Future<?>> F own(F f) {
            check(handles.stream().noneMatch(x -> x == f), "duplicate handle registration");
            handles.add(f);
            return f;
        }
        CountDownLatch gate() { return gate(1); }
        CountDownLatch gate(int count) {
            var gate = new CountDownLatch(count);
            permissions.add(gate);
            return gate;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            active();
            check(gate.await(left(), NS), "checkpoint deadline");
            active();
        }
        void release(CountDownLatch gate) throws InterruptedException {
            active();
            gate.countDown();
        }
        <T> T get(Future<T> handle) throws Exception { return get(handle, null); }
        <T> T get(Future<T> handle, Body<?> owner) throws Exception {
            activeFor(owner);
            T result;
            try { result = handle.get(left(), NS); }
            catch (InterruptedException error) {
                if (owner != null) observedInterrupt(owner, error);
                throw error;
            }
            catch (ExecutionException | TimeoutException | CancellationException e) {
                if (owner == null && e instanceof ExecutionException failure) delivered(handle, failure);
                try { activeFor(owner); }
                catch (InterruptedException | RuntimeException | Error pendingError) {
                    // A worker's expected cancellation may itself be omitted from
                    // the final diagnostic. Do not mark the child's actual failure
                    // delivered in that case: the original registry entry is needed.
                    if (owner != null && e instanceof ExecutionException failure
                            && !(pendingError instanceof Abort || pendingError == owner.expectedCancellation))
                        delivered(handle, failure);
                    pendingError.addSuppressed(e);
                    throw pendingError;
                }
                if (owner != null && e instanceof ExecutionException failure) delivered(handle, failure);
                throw e;
            }
            activeFor(owner);
            return result;
        }
        Thread newThread(Runnable task) {
            Thread t = Thread.ofPlatform().name("owned-failure-actor").daemon(false)
                    .inheritInheritableThreadLocals(false).unstarted(task);
            t.setUncaughtExceptionHandler((worker, error) -> record(error));
            synchronized (threads) { threads.add(t); }
            return t;
        }
        List<Thread> workers() {
            synchronized (threads) { return List.copyOf(threads); }
        }
        Thread create(FutureTask<?> task) throws InterruptedException {
            active(); return newThread(task);
        }
        void startCreated(Thread t) throws InterruptedException {
            active(); check(workers().stream().anyMatch(x -> x == t), "registered actor");
            t.start();
        }
        Thread start(FutureTask<?> task) throws InterruptedException {
            active();
            Thread t = create(task);
            try { t.start(); }
            catch (RuntimeException | Error e) {
                // A failed start must not be reported as a terminated participant.
                throw e;
            }
            return t;
        }
        Executor executor() throws InterruptedException {
            active();
            check(pool == null, "one owned pool per fixture");
            pool = new ThreadPoolExecutor(1, 1, 1, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(8), this::newPoolThread, new ThreadPoolExecutor.AbortPolicy());
            check(pool.prestartCoreThread(), "actual prestart");
            return command -> {
                synchronized (commands) {
                    if (aborted) throw new RejectedExecutionException("aborted");
                    commands.add(command); // exact command passed to execute
                    pool.execute(command);
                }
            };
        }
        <T> T body(Body<T> body, Callable<T> work) throws Exception {
            body.actor = Thread.currentThread();
            body.entries++;
            synchronized (enteredBodies) { enteredBodies.add(body); }
            try {
                check(body.entries == 1, "actual body entered once");
                if (aborted) throw new Abort();
                left();
                T value = work.call();
                body.value = value;
                body.normal = true;
                return value;
            } catch (Exception | Error e) {
                body.failure = e;
                if (!(aborted && e instanceof Abort) && e != body.expectedCancellation) {
                    String label = e instanceof InterruptedException
                            ? (e == body.independentInterrupt ? "independent interruption"
                                : e == body.normalInterrupt ? "explicitly requested interruption"
                                : "interruption attribution unknown")
                            : "unexpected actual body failure";
                    record(e, label);
                }
                throw e;
            } finally { body.exited = true; }
        }
        <T> FutureTask<T> task(Body<T> body, Callable<T> work) {
            return associate(own(new FutureTask<>(() -> body(body, work))), body);
        }
        void joinWorker(Thread worker) throws InterruptedException {
            active();
            check(worker.getState() != Thread.State.NEW, "cannot join NEW");
            check(worker.join(Duration.ofNanos(left())), "join deadline");
            active();
            check(worker.getState() == Thread.State.TERMINATED && !worker.isAlive(), "worker terminal");
        }
        void finish() throws InterruptedException {
            active();
            if (pool != null) {
                pool.shutdown();
                check(pool.awaitTermination(left(), NS), "pool deadline");
                active();
            }
            for (Thread t : workers()) if (t.getState() != Thread.State.NEW) joinWorker(t);
            terminated(); active();
        }
        void terminated() {
            check(pool == null || pool.isTerminated(), "pool terminated");
            for (Thread t : workers()) check(!t.isAlive() &&
                    (t.getState() == Thread.State.TERMINATED || t.getState() == Thread.State.NEW),
                    "no live worker; NEW distinct");
            for (Future<?> f : handles) check(f.isDone(), "settled owned handle");
            synchronized (enteredBodies) {
                for (Body<?> b : enteredBodies) check(b.entries == 1 && b.exited
                        && b.actor.getState() == Thread.State.TERMINATED, "actual body and actor exited");
            }
        }
        private static long cleanupLeft(long start) {
            return TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
        }
        private static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            if (first != next) first.addSuppressed(next);
            return first;
        }
        @Override public void close() {
            long start = System.nanoTime();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            aborted = true;
            try {
                if (pool != null) {
                    try {
                        synchronized (commands) {
                            requestPoolStop();
                            drained.addAll(pool.shutdownNow());
                            for (Runnable command : drained)
                                check(commands.stream().anyMatch(x -> x == command)
                                        && handles.stream().anyMatch(x -> x == command), "unknown drained command");
                        }
                    } catch (RuntimeException | Error e) {
                        error = append(error, new AssertionError("shutdown/drain", e));
                    }
                }
                for (Thread t : workers()) {
                    try { if (t.isAlive()) { requestStop(t); t.interrupt(); } }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("interrupt", e)); }
                }
                // Cancel descendants first; never synthesize normal graph completion.
                for (int i = handles.size() - 1; i >= 0; i--) {
                    Future<?> f = handles.get(i);
                    try { if (!f.isDone()) f.cancel(true); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("settlement", e)); }
                }
                for (CountDownLatch gate : permissions) gate.countDown();
                if (pool != null) {
                    while (!pool.isTerminated()) {
                        long left = cleanupLeft(start);
                        if (left <= 0) break;
                        try { pool.awaitTermination(left, NS); }
                        catch (InterruptedException e) { interrupted = true; }
                        catch (RuntimeException | Error e) {
                            error = append(error, new AssertionError("cleanup pool wait", e)); break;
                        }
                    }
                    if (!pool.isTerminated()) error = append(error, new AssertionError("pool not terminated"));
                }
                for (Thread t : workers()) {
                    if (t.getState() == Thread.State.NEW) continue;
                    boolean joined = false;
                    while (!joined) {
                        long left = cleanupLeft(start);
                        if (left <= 0) break;
                        try { joined = t.join(Duration.ofNanos(left)); }
                        catch (InterruptedException e) { interrupted = true; }
                        catch (RuntimeException | Error e) {
                            error = append(error, new AssertionError("cleanup join", e)); break;
                        }
                    }
                    if (!joined || t.isAlive() || t.getState() != Thread.State.TERMINATED)
                        error = append(error, new AssertionError("worker not terminated"));
                }
                for (Future<?> f : handles) if (!f.isDone())
                    error = append(error, new AssertionError("unsettled handle"));
                try { terminated(); }
                catch (RuntimeException | Error e) { error = append(error, new AssertionError("actual settlement", e)); }
                for (Throwable failure : unreported())
                    error = append(error, new AssertionError(failureLabel(failure), failure));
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

    private static void normal(Body<?> body, Object value) {
        check(body.entries == 1 && body.exited && body.normal && body.failure == null
                && java.util.Objects.equals(body.value, value), "actual body " + body.id);
    }
    private static void noRun(Body<?> body) {
        check(body.entries == 0 && !body.exited && !body.normal && body.failure == null, "never run " + body.id);
    }
    private static void failed(Body<?> body, Throwable cause) {
        check(body.entries == 1 && body.exited && !body.normal && body.failure == cause, "actual failure " + body.id);
    }
    private static void clean(Body<?> b) {
        check(b.installs == 1 && b.cleanups == 1 && b.exited, "actual owner finally " + b.id);
    }
    private static void on(Body<?> b, Thread worker) {
        check(b.entries == 1 && b.actor == worker && b.exited, "same actual worker " + b.id);
    }
    private static <T> FutureTask<T> submit(Scope s, Executor executor, Body<T> b, Callable<T> work) throws Exception {
        s.active(); var task = s.task(b, work); executor.execute(task); return task;
    }
    private static void waitGate(Scope s, Body<?> b, CountDownLatch gate) throws InterruptedException {
        check(s.controlledWait(b, gate, s.left()), "worker gate deadline");
        if (s.aborted) throw new Abort();
    }
    private static void acquire(Scope s, ReentrantLock lock) throws InterruptedException {
        check(lock.tryLock(s.left(), NS), "lock acquisition deadline");
    }
    private static void acquire(Scope s, Body<?> b, ReentrantLock lock) throws InterruptedException {
        check(s.controlledLock(b, lock), "lock acquisition deadline");
    }
    private static void releaseOwned(ReentrantLock lock) {
        check(lock.isHeldByCurrentThread() && lock.getHoldCount() == 1, "actual sole owner");
        lock.unlock();
    }
    private static void fresh(Scope s, ReentrantLock x, ReentrantLock y) throws InterruptedException {
        acquire(s, x);
        try { acquire(s, y); try { check(x.isHeldByCurrentThread() && y.isHeldByCurrentThread(), "fresh both"); }
              finally { releaseOwned(y); } }
        finally { releaseOwned(x); }
        check(!x.isLocked() && !y.isLocked(), "both free");
    }
    private record CycleOutcome(boolean secondAcquired, InterruptedException interruption) {}
    private static CycleOutcome cycle(Scope s, Body<?> b, ReentrantLock first, ReentrantLock second,
            CountDownLatch held, CountDownLatch permission, CountDownLatch intent,
            AtomicBoolean stop) throws InterruptedException {
        acquire(s, b, first);
        b.installs++;
        try {
            held.countDown(); waitGate(s, b, permission);
            if (stop.get()) throw new Abort();
            intent.countDown();
            try {
                second.lockInterruptibly(); // sole non-timed acquisition: controlled breakable cycle
            } catch (InterruptedException e) {
                s.observedInterrupt(b, e);
                if (e != b.normalInterrupt && e != b.expectedCancellation) throw e;
                return new CycleOutcome(false, e);
            }
            try {
                check(stop.get() || s.aborted, "second acquired before diagnostic stop");
                return new CycleOutcome(true, null);
            } finally { releaseOwned(second); }
        } finally { releaseOwned(first); b.cleanups++; }
    }
    private static boolean contains(long[] ids, long id) {
        return ids != null && Arrays.stream(ids).anyMatch(x -> x == id);
    }
    private static boolean ownsDescription(ThreadInfo owner, LockInfo requested) {
        return requested != null && Arrays.stream(owner.getLockedSynchronizers())
                .anyMatch(x -> x.getClassName().equals(requested.getClassName())
                        && x.getIdentityHashCode() == requested.getIdentityHashCode());
    }
    private record Diagnosis(long a, long b, int scans) {}
    private static Diagnosis diagnose(Scope s, Body<?> observer, Thread a, Thread b, CountDownLatch stop)
            throws InterruptedException {
        var bean = ManagementFactory.getThreadMXBean();
        check(bean.isSynchronizerUsageSupported(), "ownable synchronizer monitoring unsupported");
        long x = a.threadId(), y = b.threadId();
        for (int scans = 1; scans <= 80; scans++) {
            s.controlledActive(observer); check(stop.getCount() == 1, "diagnostic stopped");
            long[] found = bean.findDeadlockedThreads();
            if (contains(found, x) && contains(found, y)) {
                ThreadInfo[] info = bean.getThreadInfo(new long[]{x, y}, false, true);
                check(info.length == 2 && info[0] != null && info[1] != null, "actual thread info");
                check(info[0].getThreadId() == x && info[1].getThreadId() == y
                        && info[0].getLockOwnerId() == y && info[1].getLockOwnerId() == x,
                        "reciprocal owners");
                check(ownsDescription(info[0], info[1].getLockInfo())
                        && ownsDescription(info[1], info[0].getLockInfo()), "owned synchronizer descriptions");
                long[] monitors = bean.findMonitorDeadlockedThreads();
                check(!contains(monitors, x) && !contains(monitors, y), "monitor-only excludes actual pair");
                s.controlledActive(observer);
                return new Diagnosis(x, y, scans);
            }
            if (scans < 80) check(!s.controlledWait(observer, stop, Math.min(s.left(), TimeUnit.MILLISECONDS.toNanos(100))),
                    "diagnostic stopped");
        }
        throw new AssertionError("positive cycle not observed within scan budget");
    }
    private static void r01() throws Exception {
        try (var s = new Scope()) {
            var x = new ReentrantLock(); var y = new ReentrantLock();
            var held = new CountDownLatch(2); var intent = new CountDownLatch(2);
            var permission = s.gate(); var observerStop = new CountDownLatch(1);
            var stop = new AtomicBoolean();
            var a = new Body<CycleOutcome>("owner X"); var b = new Body<CycleOutcome>("owner Y");
            var f = s.task(a, () -> cycle(s, a, x, y, held, permission, intent, stop));
            var g = s.task(b, () -> cycle(s, b, y, x, held, permission, intent, stop));
            Thread ta = s.start(f), tb = s.start(g);
            check(!ta.isVirtual() && !tb.isVirtual() && !ta.isDaemon() && !tb.isDaemon() && ta != tb, "actual platform owners");
            try {
                s.await(held); s.release(permission); s.await(intent);
                var diagnostic = new Body<Diagnosis>("owned observer");
                var d = s.task(diagnostic, () -> diagnose(s, diagnostic, ta, tb, observerStop));
                Thread td = s.start(d);
                check(td != ta && td != tb && !td.isDaemon() && !td.isVirtual(), "separate actual observer");
                Diagnosis found = s.get(d);
                check(found.a() == ta.threadId() && found.b() == tb.threadId()
                        && found.scans() >= 1 && found.scans() <= 80, "actual supported positive");
                s.joinWorker(td); on(diagnostic, td);
                stop.set(true); observerStop.countDown();
                s.requestNormalInterrupt(a, ta);
                ta.interrupt();
                CycleOutcome av = s.get(f), bv = s.get(g);
                s.finish();
                check(av.interruption() != null && av.interruption() == a.normalInterrupt
                        && !av.secondAcquired(), "actual A acquisition IE");
                check(bv.secondAcquired() != (bv.interruption() != null), "actual B acquisition or IE");
                on(a, ta); on(b, tb); clean(a); clean(b);
                check(!x.isLocked() && !y.isLocked(), "actual owners released");
                fresh(s, x, y);
            } finally { stop.set(true); observerStop.countDown(); }
        }
        System.out.println("R01 cycle=true owners=true released=true");
    }
    private static final class Account {
        final int rank;
        final ReentrantLock lock = new ReentrantLock();
        int balance;
        Account(int rank, int balance) { this.rank = rank; this.balance = balance; }
    }
    private static boolean transfer(Scope s, Account from, Account to, int amount,
                                    Body<?> b, RuntimeException sentinel) throws InterruptedException {
        check(amount > 0, "positive amount");
        if (from == to) return false;
        if (from.rank == to.rank) throw new IllegalArgumentException("duplicate rank");
        Account first = from.rank < to.rank ? from : to;
        Account second = first == from ? to : from;
        acquire(s, b, first.lock);
        try {
            acquire(s, b, second.lock);
            try {
                check(first.lock.isHeldByCurrentThread() && second.lock.isHeldByCurrentThread(), "both acquired");
                b.installs++;
                if (s.aborted) throw new Abort();
                check(from.balance >= amount, "sufficient balance");
                int debit = Math.subtractExact(from.balance, amount);
                int credit = Math.addExact(to.balance, amount);
                if (sentinel != null) throw sentinel;
                from.balance = debit; to.balance = credit;
                return true;
            } finally { releaseOwned(second.lock); }
        } finally { releaseOwned(first.lock); b.cleanups++; }
    }
    private static void r02() throws Exception {
        try (var s = new Scope()) {
            var x = new Account(1, 67); var y = new Account(2, 7);
            var ready = new CountDownLatch(2); var go = s.gate();
            var a = new Body<Boolean>("transfer X to Y"); var b = new Body<Boolean>("transfer Y to X");
            var f = s.task(a, () -> {
                ready.countDown(); waitGate(s, a, go); return transfer(s, x, y, 3, a, null);
            });
            var g = s.task(b, () -> {
                ready.countDown(); waitGate(s, b, go); return transfer(s, y, x, 2, b, null);
            });
            Thread ta = s.start(f), tb = s.start(g);
            s.await(ready); s.release(go);
            check(s.get(f) && s.get(g), "two actual commits");
            s.joinWorker(ta); s.joinWorker(tb); on(a, ta); on(b, tb); clean(a); clean(b);
            normal(a, true); normal(b, true);
            check(ta != tb && x.balance == 66 && y.balance == 8 && x.balance + y.balance == 74, "balances");
            check(!x.lock.isLocked() && !y.lock.isLocked(), "both released");
            var same = new Body<Boolean>("same resource");
            var alias = s.task(same, () -> transfer(s, x, x, 3, same, null));
            s.start(alias); check(!s.get(alias), "same object no-op");
            var equal = new Account(1, 7); var duplicate = new Body<Boolean>("duplicate rank");
            var dup = s.task(duplicate, () -> transfer(s, x, equal, 3, duplicate, null));
            s.start(dup);
            var error = expect(ExecutionException.class, () -> s.get(dup));
            check(error.getCause() instanceof IllegalArgumentException, "distinct equal rank rejected");
            var fail = new Body<Boolean>("before commit");
            var sentinel = new IllegalStateException("before commit actual");
            var bad = s.task(fail, () -> transfer(s, x, y, 3, fail, sentinel));
            Thread tf = s.start(bad);
            check(expect(ExecutionException.class, () -> s.get(bad)).getCause() == sentinel, "actual sentinel");
            s.finish();
            normal(same, false); failed(duplicate, error.getCause());
            check(same.installs == 0 && same.cleanups == 0 && duplicate.installs == 0 && duplicate.cleanups == 0,
                    "no acquisition for same/equal rank");
            failed(fail, sentinel); clean(fail); on(fail, tf);
            check(x.balance == 66 && y.balance == 8 && equal.balance == 7 && !equal.lock.isLocked(), "no mutation");
            fresh(s, x.lock, y.lock);
        }
        System.out.println("R02 ordered=true balances=66,8 clean=true");
    }
    private static void r03() throws Exception {
        try (var s = new Scope()) {
            Executor executor = s.executor();
            Thread worker = s.workers().getFirst();
            var child = new Body<Integer>("queued child");
            var c = s.task(child, () -> 67);
            var parent = new Body<Boolean>("one slot parent");
            var enqueued = new CountDownLatch(1); var confirmed = s.gate();
            var p = submit(s, executor, parent, () -> {
                check(Thread.currentThread() == worker, "actual one slot owner");
                executor.execute(c); enqueued.countDown();
                waitGate(s, parent, confirmed);
                s.controlledActive(parent);
                try { expect(TimeoutException.class, () -> c.get(Math.min(s.left(), TimeUnit.MILLISECONDS.toNanos(100)), NS)); }
                catch (InterruptedException error) { s.observedInterrupt(parent, error); throw error; }
                s.controlledActive(parent);
                check(!c.isDone() && !c.isCancelled() && child.entries == 0, "timeout did not cancel");
                check(c.cancel(false) && c.isCancelled(), "explicit cancel before parent releases slot");
                return true;
            });
            s.await(enqueued);
            check(parent.actor == worker && !parent.exited && s.pool.getQueue().stream().anyMatch(q -> q == c)
                    && !c.isDone() && child.entries == 0, "actual queued exact FutureTask");
            s.release(confirmed); check(s.get(p), "actual bounded timeout control");
            s.finish(); normal(parent, true); on(parent, worker); noRun(child);
            check(c.isCancelled() && s.pool.isTerminated() && !worker.isAlive(), "actual child settled");
        }
        try (var s = new Scope()) {
            // Different owned actor for prerequisite, one worker for dependent.
            Executor executor = s.executor();
            var child = new Body<Integer>("independent prerequisite");
            var c = s.task(child, () -> 67);
            Thread prerequisite = s.start(c);
            var parent = new Body<Integer>("corrected dependent");
            var p = submit(s, executor, parent, () -> {
                int value = s.get(c, parent); s.controlledActive(parent); return value + 1;
            });
            check(s.get(p) == 68, "actual corrected result"); s.finish();
            normal(child, 67); normal(parent, 68); on(child, prerequisite);
            check(parent.actor != prerequisite && parent.actor == s.workers().getFirst(), "independent topology");
        }
        System.out.println("R03 queued=true timeout=true corrected=68");
    }
    private static int collisions(Scope s, Body<?> b, ReentrantLock first, ReentrantLock second,
            CountDownLatch[] held, CountDownLatch[] attempted, AtomicInteger commits) throws InterruptedException {
        int conflicts = 0;
        for (int i = 0; i < held.length; i++) {
            acquire(s, b, first); b.installs++;
            try {
                held[i].countDown(); waitGate(s, b, held[i]);
                boolean got = second.tryLock();
                if (got) {
                    try { if (s.aborted) throw new Abort(); commits.incrementAndGet(); throw new AssertionError("unexpected second acquisition"); }
                    finally { releaseOwned(second); }
                }
                conflicts++;
                attempted[i].countDown(); waitGate(s, b, attempted[i]);
            } finally { releaseOwned(first); b.cleanups++; }
        }
        // Finite budget exhausted, not a proof of infinite livelock.
        return conflicts;
    }
    private static void r04() throws Exception {
        var x = new ReentrantLock(); var y = new ReentrantLock();
        try (var s = new Scope()) {
            var held = new CountDownLatch[3]; var attempted = new CountDownLatch[3];
            var commits = new AtomicInteger();
            for (int i = 0; i < 3; i++) { held[i] = s.gate(2); attempted[i] = s.gate(2); }
            var a = new Body<Integer>("retry A"); var b = new Body<Integer>("retry B");
            var f = s.task(a, () -> collisions(s, a, x, y, held, attempted, commits));
            var g = s.task(b, () -> collisions(s, b, y, x, held, attempted, commits));
            Thread ta = s.start(f), tb = s.start(g);
            check(s.get(f) == 3 && s.get(g) == 3, "actual retry exhaustion both");
            s.finish(); on(a, ta); on(b, tb); normal(a, 3); normal(b, 3);
            check(a.installs == 3 && a.cleanups == 3 && b.installs == 3 && b.cleanups == 3
                    && commits.get() == 0 && !x.isLocked() && !y.isLocked(), "actual six failed attempts and first releases");
        }
        try (var s = new Scope()) {
            var turn = s.gate(); var commits = new AtomicInteger();
            var a = new Body<Integer>("corrected A"); var b = new Body<Integer>("corrected B");
            var f = s.task(a, () -> {
                int v = orderedCommit(s, a, x, y, commits); turn.countDown(); return v;
            });
            var g = s.task(b, () -> {
                waitGate(s, b, turn); return orderedCommit(s, b, y, x, commits);
            });
            Thread ta = s.start(f), tb = s.start(g);
            check(s.get(f) == 1 && s.get(g) == 1, "actual corrected commits");
            s.finish(); on(a, ta); on(b, tb); clean(a); clean(b);
            check(commits.get() == 2 && !x.isLocked() && !y.isLocked(), "actual corrected progress");
        }
        System.out.println("R04 conflicts=6 exhausted=true corrected=2");
    }
    private static int orderedCommit(Scope s, Body<?> b, ReentrantLock first, ReentrantLock second,
                                     AtomicInteger commits) throws InterruptedException {
        acquire(s, b, first);
        try {
            acquire(s, b, second);
            try {
                b.installs++;
                if (s.aborted) throw new Abort();
                commits.incrementAndGet(); return 1;
            } finally { releaseOwned(second); }
        } finally { releaseOwned(first); b.cleanups++; }
    }
    private static void h01() throws Exception {
        try (var s = new Scope()) {
            var b = new Body<Integer>("actual completed task");
            var f = s.task(b, () -> 67);
            s.start(f); check(s.get(f) == 67, "actual result");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.await(new CountDownLatch(0)));
            check(!Thread.currentThread().isInterrupted(), "pending checkpoint policy");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(f));
            check(!Thread.currentThread().isInterrupted() && s.get(f) == 67, "pending completed get");
            s.finish(); normal(b, 67);
        }
    }
    private static void h02() throws Exception {
        try (var s = new Scope()) {
            var b = new Body<Integer>("completed raw body");
            var t = s.task(b, () -> 67);
            Thread worker = s.start(t); check(s.get(t) == 67, "actual result"); s.joinWorker(worker);
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(t));
            check(!Thread.currentThread().isInterrupted(), "pending get");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.joinWorker(worker));
            check(!Thread.currentThread().isInterrupted(), "pending terminated join");
            s.finish(); normal(b, 67);
        }
    }
    private static void h03() throws Exception {
        var s = new Scope(); var x = new ReentrantLock(); var y = new ReentrantLock();
        var intent = new CountDownLatch(1);
        var actual = new InterruptedException[1]; var b = new Body<Integer>("live owner X");
        acquire(s, y); // real second owner, held through actual IE and worker join
        try {
            try {
                try (s) {
                    var t = s.task(b, () -> {
                        acquire(s, b, x); b.installs++;
                        try {
                            intent.countDown();
                            try { y.lockInterruptibly(); }
                            catch (InterruptedException e) { s.observedInterrupt(b, e); actual[0] = e; throw e; }
                            try { throw new AssertionError("unexpected second acquisition"); }
                            finally { releaseOwned(y); }
                        } finally { releaseOwned(x); b.cleanups++; }
                    });
                    Thread worker = s.start(t); s.await(intent);
                    check(x.isLocked() && y.isHeldByCurrentThread() && worker.isAlive() && !b.exited,
                            "actual first owner and second owner held");
                    Thread.currentThread().interrupt();
                }
                throw new AssertionError("masked cleanup flag");
            } catch (AssertionError e) {
                check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                        && Thread.currentThread().isInterrupted(), "cleanup restored flag and failed");
                s.terminated(); check(actual[0] != null && !x.isLocked() && y.isHeldByCurrentThread(), "actual acquisition IE");
                failed(b, actual[0]); clean(b);
            } finally { Thread.interrupted(); }
        } finally { releaseOwned(y); }
        check(!x.isLocked() && !y.isLocked(), "actual owners released");
    }
    private static void h04() throws Exception {
        var s = new Scope(true);
        try {
            try (s) {
                var b = new Body<Integer>("late flag worker");
                var t = s.task(b, () -> 67); s.start(t);
                check(s.get(t) == 67, "actual result"); s.finish(); normal(b, 67);
            }
            throw new AssertionError("masked late flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "late restored flag");
            s.terminated();
        } finally { Thread.interrupted(); }
    }
    private static void h05() throws Exception {
        var visible = new Scope(); var lock = new ReentrantLock();
        var b = new Body<Integer>("visible actual failure");
        var sentinel = new IllegalArgumentException("visible actual");
        ExecutionException[] delivered = new ExecutionException[1];
        try (visible) {
            var executor = visible.executor();
            var task = submit(visible, executor, b, () -> {
                acquire(visible, b, lock); b.installs++;
                try { throw sentinel; } finally { releaseOwned(lock); b.cleanups++; }
            });
            try { visible.get(task); }
            catch (ExecutionException e) { delivered[0] = e; throw e; }
            throw new AssertionError("failure not delivered");
        } catch (ExecutionException e) {
            check(e == delivered[0] && e.getCause() == sentinel && e.getSuppressed().length == 0, "visible not duplicated");
            visible.terminated(); failed(b, sentinel); clean(b);
            check(!lock.isLocked(), "actual visible owner released");
        }
        var hidden = new Scope(); var h = new Body<Integer>("hidden actual failure");
        var primary = new IllegalStateException("independent controller");
        var secondary = new IllegalArgumentException("actual hidden");
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var actual = new InterruptedException[1];
        try (hidden) {
            var executor = hidden.executor();
            var task = submit(hidden, executor, h, () -> {
                acquire(hidden, h, lock); h.installs++;
                try {
                    entered.countDown();
                    try {
                        check(!hold.await(hidden.left(), NS), "diagnostic hold opened");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException e) {
                        actual[0] = e;
                        check(hidden.aborted, "real IE after abort"); throw secondary;
                    }
                } finally { releaseOwned(lock); h.cleanups++; }
            });
            hidden.await(entered);
            check(task.cancel(false) && !h.exited && h.actor.isAlive() && lock.isLocked(), "cancelled handle, actual owner live");
            expect(CancellationException.class, () -> hidden.get(task)); throw primary;
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == secondary
                    && e.getSuppressed()[0].getSuppressed().length == 0, "independent actual failure exactly once");
            hidden.terminated(); failed(h, secondary); clean(h);
            check(actual[0] != null && hold.getCount() == 1 && hidden.handles.getFirst().isCancelled()
                    && !lock.isLocked(), "hidden from handle, actual owner released");
        }
    }
    private static void h06() throws Exception {
        var s = new Scope(); var entered = new CountDownLatch(1); var permission = s.gate();
        boolean[] sawAbort = {false}, business = {false};
        var lock = new ReentrantLock();
        var live = new Body<Void>("live permission owner"); var unused = new Body<Integer>("never-run queued child");
        FutureTask<Integer> never;
        try (s) {
            var executor = s.executor();
            never = s.task(unused, () -> 67);
            var task = s.task(live, () -> {
                acquire(s, live, lock); live.installs++;
                try {
                    entered.countDown();
                    try { check(s.controlledWait(live, permission, s.left()), "permission deadline"); }
                    catch (InterruptedException e) {
                        check(s.aborted, "abort before actual IE"); sawAbort[0] = true; throw e;
                    }
                    if (s.aborted) { sawAbort[0] = true; throw new Abort(); }
                    business[0] = true; throw new AssertionError("unexpected normal permission");
                } finally { releaseOwned(lock); live.cleanups++; }
            });
            executor.execute(task); s.await(entered); executor.execute(never);
            check(!task.isDone() && !never.isDone() && !live.exited
                    && permission.getCount() == 1 && lock.isLocked()
                    && s.pool.getQueue().stream().anyMatch(x -> x == never), "live actual owner and exact pending child");
        }
        s.terminated(); clean(live); noRun(unused);
        check(sawAbort[0] && !business[0] && !live.normal && unused.cleanups == 0
                && never.isCancelled() && !lock.isLocked()
                && s.drained.stream().anyMatch(x -> x == never)
                && permission.getCount() == 0, "actual abort, exact drained child and settlement");
    }
    private static void causalCancellation(boolean pooled, int mode) throws Exception {
        var s = new Scope();
        var primary = new IllegalStateException("causal control primary");
        var b = new Body<Integer>("causal lock owner");
        var x = new ReentrantLock(); var y = new ReentrantLock();
        var entered = new CountDownLatch(1); var closed = new CountDownLatch(1);
        var actual = new InterruptedException[1]; var cleanup = new InterruptedException[1];
        FutureTask<?>[] handle = new FutureTask<?>[1];
        acquire(s, y); // real opposing owner; stays closed through actual cleanup
        try {
            try (s) {
                Callable<Integer> work = () -> {
                    acquire(s, b, x); b.installs++;
                    try {
                        if (mode == 1) {
                            Thread.currentThread().interrupt();
                            try {
                                closed.await(s.left(), NS);
                                throw new AssertionError("earlier interruption missing");
                            } catch (InterruptedException error) {
                                actual[0] = error;
                                s.independentInterrupt(b, error);
                            }
                        }
                        entered.countDown();
                        try {
                            boolean got = mode == 2 ? y.tryLock(s.left(), NS) : s.controlledLock(b, y);
                            if (got) {
                                try { throw new AssertionError("unexpected second acquisition"); }
                                finally { releaseOwned(y); }
                            }
                            throw new AssertionError("second lock deadline");
                        } catch (InterruptedException error) {
                            cleanup[0] = error;
                            if (mode != 1) actual[0] = error;
                            Thread.interrupted();
                            throw actual[0];
                        }
                    } finally { releaseOwned(x); b.cleanups++; }
                };
                if (pooled) handle[0] = submit(s, s.executor(), b, work);
                else { var task = s.task(b, work); handle[0] = task; s.start(task); }
                s.await(entered);
                check(handle[0].cancel(false) && !b.exited && x.isLocked() && y.isHeldByCurrentThread(),
                        "cancelled handle, actual opposing owners");
                throw primary;
            } catch (IllegalStateException error) {
                check(error == primary, "same primary");
                s.terminated(); failed(b, actual[0]); clean(b);
                check(actual[0] != null && cleanup[0] != null && s.requested(b)
                        && b.actor.getState() == Thread.State.TERMINATED && handle[0].isCancelled()
                        && !x.isLocked() && y.isHeldByCurrentThread() && closed.getCount() == 1,
                        "actual lock release, second owner retained and settlement");
                Throwable[] suppressed = error.getSuppressed();
                if (mode == 0) {
                    check(b.expectedCancellation == actual[0] && suppressed.length == 0,
                            "known cancellation is not an independent failure");
                } else {
                    check(b.expectedCancellation != actual[0] && suppressed.length == 1
                            && suppressed[0].getCause() == actual[0] && suppressed[0].getSuppressed().length == 0
                            && suppressed[0].getMessage().equals(mode == 1
                                    ? "independent interruption" : "interruption attribution unknown"),
                            "earlier independent or unknown interruption once");
                    if (mode == 1) check(actual[0] != cleanup[0] && b.expectedCancellation == cleanup[0],
                            "distinct earlier and teardown exceptions");
                }
                check(!Thread.currentThread().isInterrupted(), "controller flag clear");
            }
        } finally { releaseOwned(y); }
        check(x.tryLock(1, TimeUnit.SECONDS), "later acquisition of first lock");
        try {
            check(y.tryLock(1, TimeUnit.SECONDS), "later acquisition of second lock");
            try { check(x.isHeldByCurrentThread() && y.isHeldByCurrentThread(), "actual later owners"); }
            finally { releaseOwned(y); }
        } finally { releaseOwned(x); }
        check(!x.isLocked() && !y.isLocked(), "both free");
    }
    private static void isolated(Action action) throws Exception {
        var task = new FutureTask<Void>(() -> { action.run(); return null; });
        var thread = new Thread(task, "isolated-failure-controller");
        thread.start();
        Throwable primary = null;
        try {
            pending(); task.get(12, TimeUnit.SECONDS); pending();
        } catch (Exception | Error e) { primary = e; throw e; }
        finally {
            boolean interrupted = Thread.interrupted();
            long start = System.nanoTime();
            AssertionError cleanup = null;
            if (!task.isDone()) { task.cancel(true); thread.interrupt(); }
            while (thread.isAlive()) {
                long left = Scope.cleanupLeft(start); if (left <= 0) break;
                try { thread.join(Duration.ofNanos(left)); }
                catch (InterruptedException e) { interrupted = true; }
            }
            if (thread.getState() != Thread.State.TERMINATED)
                cleanup = new AssertionError("isolated controller not terminated");
            interrupted |= Thread.interrupted();
            if (interrupted) {
                cleanup = Scope.append(cleanup, new AssertionError("outer controller interrupted"));
                Thread.currentThread().interrupt();
            }
            if (cleanup != null) { if (primary != null) primary.addSuppressed(cleanup); else throw cleanup; }
        }
    }
    public static void main(String[] args) throws Exception {
        r01(); r02(); r03(); r04();
        isolated(FailureProbe::h01); isolated(FailureProbe::h02);
        isolated(FailureProbe::h03); isolated(FailureProbe::h04);
        h05(); h06();
        for (boolean pooled : new boolean[]{false, true})
            for (int mode = 0; mode < 3; mode++) causalCancellation(pooled, mode);
        pending();
    }
}
