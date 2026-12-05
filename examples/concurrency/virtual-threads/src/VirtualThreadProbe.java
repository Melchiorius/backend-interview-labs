// Theory: knowledge/03-concurrency/virtual-threads.md
// Theory: knowledge/03-concurrency/executors.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class VirtualThreadProbe {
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
        volatile boolean exited;
        boolean normal;
        int cleanups;
        boolean mustReconcile;
        Body(String id) { this.id = id; }
    }
    private static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted;
        final List<Future<?>> handles = new ArrayList<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        final List<Thread> threads = new ArrayList<>();
        final List<Runnable> drained = new ArrayList<>();
        final IdentityHashMap<Thread, Runnable> factoryCommands = new IdentityHashMap<>();
        final IdentityHashMap<Throwable, Boolean> failures = new IdentityHashMap<>();
        final IdentityHashMap<Future<?>, Body<?>> bodies = new IdentityHashMap<>();
        final List<Body<?>> enteredBodies = new ArrayList<>();
        final List<Body<?>> ownedBodies = new ArrayList<>();
        boolean inherit;
        ExecutorService pool;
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
        void callback() {
            if (aborted) throw new CancellationException("abort policy, not business result");
            left();
        }
        synchronized void record(Throwable e) { failures.putIfAbsent(e, false); }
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
        synchronized void acknowledgeInterrupt(Body<?> b, InterruptedException actual) {
            check(actual != null && b.failure == actual && b.exited && failures.containsKey(actual), "actual expected IE");
            failures.put(actual, true);
        }
        synchronized List<Throwable> unreported() {
            var result = new ArrayList<Throwable>();
            for (var entry : failures.entrySet()) {
                if (!entry.getValue()) { result.add(entry.getKey()); entry.setValue(true); }
            }
            return result;
        }
        void deliveredGet(Future<?> handle, ExecutionException error) {
            // CF.get may unwrap a CompletionException thrown by the actual body.
            // Our owned completed CFs have no obtrude/external writers; inspect
            // the stored wrapper by a known-completed join, not a cause-chain walk.
            if (handle instanceof CompletableFuture<?> cf && cf.isDone()
                    && handles.stream().anyMatch(f -> f == cf)) {
                try { cf.join(); }
                catch (CompletionException wrapper) {
                    if (wrapper == error.getCause() || wrapper.getCause() == error.getCause()) {
                        delivered(handle, wrapper);
                        return;
                    }
                } catch (CancellationException ignored) {
                    // Cancellation is not evidence that an actual body failure was delivered.
                }
            }
            delivered(handle, error);
        }
        <F extends Future<?>> F own(F f) {
            check(handles.stream().noneMatch(x -> x == f), "duplicate handle registration");
            handles.add(f);
            return f;
        }
        <T> CompletableFuture<T> root() { return own(new CompletableFuture<T>()); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1);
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
        <T> T get(Future<T> handle) throws Exception {
            active();
            T result;
            try { result = handle.get(left(), NS); }
            catch (ExecutionException | TimeoutException | CancellationException e) {
                if (e instanceof ExecutionException failure) deliveredGet(handle, failure);
                try { active(); }
                catch (InterruptedException | RuntimeException | Error pendingError) {
                    pendingError.addSuppressed(e);
                    throw pendingError;
                }
                throw e;
            }
            active();
            return result;
        }
        void register(Thread t) {
            synchronized (threads) {
                if (threads.stream().noneMatch(x -> x == t)) threads.add(t);
            }
        }
        Thread newThread(Runnable task) {
            Thread t = Thread.ofVirtual().inheritInheritableThreadLocals(inherit).unstarted(task);
            t.setUncaughtExceptionHandler((worker, error) -> record(error));
            synchronized (threads) { factoryCommands.put(t, task); }
            register(t);
            return t;
        }
        Thread platform(FutureTask<?> task) throws InterruptedException {
            active();
            Thread t = Thread.ofPlatform().daemon(false).inheritInheritableThreadLocals(false).unstarted(task);
            register(t); return t;
        }
        void preown(Body<?> b) {
            check(ownedBodies.stream().noneMatch(x -> x == b), "duplicate body ownership");
            ownedBodies.add(b);
        }
        Thread immediate(Body<?> b, FutureTask<?> task) throws InterruptedException {
            active(); b.mustReconcile = true;
            Thread t = Thread.startVirtualThread(task);
            register(t); return t;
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
        ExecutorService executor(boolean convenience) throws InterruptedException {
            active();
            check(pool == null, "one owned executor per fixture");
            pool = convenience ? Executors.newVirtualThreadPerTaskExecutor()
                    : Executors.newThreadPerTaskExecutor(this::newThread);
            return pool;
        }
        <T> Future<T> submit(Body<T> b, Callable<T> work, boolean interruptExpected,
                             boolean convenience) throws InterruptedException {
            active(); preown(b);
            b.mustReconcile = convenience;
            // Public submit returns its actual Future only after admission.
            // Body owned first; instrumented factory independently owns Thread.
            Future<T> f = pool.submit(() -> body(b, work, interruptExpected));
            return associate(own(f), b);
        }
        <T> T body(Body<T> body, Callable<T> work, boolean interruptExpected) throws Exception {
            body.actor = Thread.currentThread();
            register(body.actor); // immediate/convenience entry before business work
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
                if (!(aborted && e instanceof Abort) && !(interruptExpected && aborted && e instanceof InterruptedException)) record(e);
                throw e;
            } finally { body.exited = true; }
        }
        <T> Supplier<T> supplier(Body<T> body, Callable<T> work, boolean interruptExpected) {
            return () -> {
                try { return body(body, work, interruptExpected); }
                catch (RuntimeException | Error e) { throw e; }
                catch (Exception e) { throw new CompletionException(e); }
            };
        }
        <T> FutureTask<T> task(Body<T> body, Callable<T> work, boolean interruptExpected) {
            preown(body);
            return associate(own(new FutureTask<>(() -> body(body, work, interruptExpected))), body);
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
                        && b.actor.getState() == Thread.State.TERMINATED, "actual body/actor exited");
                for (Body<?> b : ownedBodies) if (b.mustReconcile)
                    check(b.entries == 1 && b.exited && b.actor != null
                            && workers().stream().anyMatch(x -> x == b.actor)
                            && b.actor.getState() == Thread.State.TERMINATED,
                            "unconfirmed convenience/immediate admission " + b.id);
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
                // Cancel known handles, independently interrupt real owned actors
                // even if executor accounting already says terminated (I-E).
                if (pool != null) {
                    try { pool.shutdown(); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("shutdown", e)); }
                }
                // Cancel descendants first; never synthesize normal graph completion.
                for (int i = handles.size() - 1; i >= 0; i--) {
                    Future<?> f = handles.get(i);
                    try { if (!f.isDone()) f.cancel(true); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("settlement", e)); }
                }
                if (pool != null) {
                    try { drained.addAll(pool.shutdownNow()); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("shutdownNow", e)); }
                }
                // No drained-list identity or empty-list inference.
                for (Thread t : workers()) {
                    try { if (t.isAlive()) t.interrupt(); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("interrupt", e)); }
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
                    while (t.isAlive()) {
                        long left = cleanupLeft(start);
                        if (left <= 0) break;
                        try { t.join(Duration.ofNanos(left)); }
                        catch (InterruptedException e) { interrupted = true; }
                        catch (RuntimeException | Error e) {
                            error = append(error, new AssertionError("cleanup join", e)); break;
                        }
                    }
                    if (t.isAlive() || t.getState() != Thread.State.TERMINATED)
                        error = append(error, new AssertionError("worker not terminated"));
                }
                for (Future<?> f : handles) if (!f.isDone())
                    error = append(error, new AssertionError("unsettled handle"));
                try { terminated(); }
                catch (RuntimeException | Error e) { error = append(error, new AssertionError("actual settlement", e)); }
                for (Throwable failure : unreported())
                    error = append(error, new AssertionError("unexpected actual body failure", failure));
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
        check(b.cleanups == 1 && b.exited, "actual owner finally " + b.id);
    }
    private static void on(Body<?> b, Thread worker) {
        check(b.entries == 1 && b.actor == worker && b.exited, "same actual worker " + b.id);
    }
    private static void waitGate(Scope s, CountDownLatch gate) throws InterruptedException {
        check(gate.await(s.left(), NS), "worker gate deadline");
        if (s.aborted) throw new Abort();
    }
    private static int held(Scope s, Body<?> b, CountDownLatch entered, CountDownLatch hold,
                            InterruptedException[] actual) throws InterruptedException {
        entered.countDown();
        try {
            try {
                check(!hold.await(s.left(), NS), "diagnostic hold opened");
                throw new AssertionError("diagnostic hold deadline");
            } catch (InterruptedException e) { actual[0] = e; throw e; }
        } finally { b.cleanups++; }
    }
    private static void virtual(Body<?> b) {
        check(b.actor != null && b.actor.isVirtual() && b.entries == 1, "actual virtual actor " + b.id);
    }
    private static void r01() throws Exception {
        try (var s = new Scope()) {
            var v = new Body<Thread>("raw virtual");
            var p = new Body<Thread>("raw platform");
            var vt = s.task(v, Thread::currentThread, false);
            var pt = s.task(p, Thread::currentThread, false);
            Thread a = s.create(vt), b = s.platform(pt);
            check(a.getState() == Thread.State.NEW && b.getState() == Thread.State.NEW
                    && a.isVirtual() && !b.isVirtual(), "unstarted identities");
            check(a.isDaemon() && a.getPriority() == Thread.NORM_PRIORITY && a.getName().isEmpty(), "virtual defaults");
            a.setPriority(Thread.MAX_PRIORITY);
            check(a.getPriority() == Thread.NORM_PRIORITY, "valid priority ignored");
            expect(IllegalArgumentException.class, () -> a.setDaemon(false));
            a.run();
            check(v.entries == 0 && !vt.isDone() && a.getState() == Thread.State.NEW, "direct virtual run no body");
            s.startCreated(a); s.startCreated(b);
            check(s.get(vt) == a && s.get(pt) == b && a != b, "actual currentThread");
            s.joinWorker(a); s.joinWorker(b);
            normal(v, a); normal(p, b); on(v, a); on(p, b);
            expect(IllegalThreadStateException.class, a::start);
            s.finish();
        }
        try (var s = new Scope()) {
            var body = new Body<Integer>("immediate start");
            var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
            var actual = new InterruptedException[1];
            var task = s.task(body, () -> held(s, body, entered, hold, actual), false);
            Thread t = s.immediate(body, task); s.await(entered);
            check(t == body.actor && t.isVirtual() && !body.exited, "actual immediate actor reconciled");
            t.interrupt();
            var e = expect(ExecutionException.class, () -> s.get(task));
            s.joinWorker(t);
            check(e.getCause() == actual[0] && actual[0] != null && hold.getCount() == 1, "actual IE");
            failed(body, actual[0]); clean(body); s.finish();
        }
        System.out.println("R01 virtual=true platform=true lifecycle=true");
    }
    private static void r02() throws Exception {
        try (var s = new Scope()) {
            ExecutorService executor = s.executor(true);
            var one = new Body<Thread>("convenience one"); var two = new Body<Thread>("convenience two");
            Thread a = s.get(s.submit(one, Thread::currentThread, false, true));
            Thread b = s.get(s.submit(two, Thread::currentThread, false, true));
            var root = s.<Integer>root(); var cf = new Body<Thread>("explicit CF actor");
            s.preown(cf); cf.mustReconcile = true;
            var stage = s.associate(s.own(root.thenApplyAsync(v -> {
                return s.supplier(cf, () -> {
                    check(v == 67, "actual root input"); return Thread.currentThread();
                }, false).get();
            }, executor)), cf);
            check(root.complete(67), "start registered continuation");
            Thread c = s.get(stage);
            s.finish(); virtual(one); virtual(two); virtual(cf);
            check(a != b && a != c && b != c, "distinct actual per-task actors");
            normal(one, a); normal(two, b); normal(cf, c);
            on(one, a); on(two, b); on(cf, c);
        }
        try (var s = new Scope()) {
            ExecutorService executor = s.executor(false);
            var normal = new Body<Integer>("normal");
            check(s.get(s.submit(normal, () -> 67, false, false)) == 67, "actual normal result");
            var bad = new Body<Integer>("failure");
            var sentinel = new IllegalStateException("R02 actual");
            var failure = s.submit(bad, () -> {
                try { throw sentinel; } finally { bad.cleanups++; }
            }, false, false);
            check(expect(ExecutionException.class, () -> s.get(failure)).getCause() == sentinel, "actual sentinel");
            var continued = new Body<Integer>("cancel false");
            var entered = new CountDownLatch(1); var permission = s.gate();
            AtomicInteger effect = new AtomicInteger();
            var live = s.submit(continued, () -> {
                entered.countDown();
                try {
                    waitGate(s, permission);
                    check(!Thread.currentThread().isInterrupted(), "cancel false did not interrupt");
                    effect.incrementAndGet(); return 67;
                } finally { continued.cleanups++; }
            }, false, false);
            s.await(entered); Thread t = continued.actor;
            check(live.cancel(false) && live.isCancelled(), "actual cancel false");
            expect(CancellationException.class, () -> s.get(live));
            check(!continued.exited && permission.getCount() == 1 && effect.get() == 0, "body remains held");
            s.release(permission); s.joinWorker(t);
            normal(continued, 67); clean(continued);
            check(effect.get() == 1 && live.isCancelled(), "actual continued body separate from handle");
            var interrupted = new Body<Integer>("cancel true");
            var started = new CountDownLatch(1); var hold = new CountDownLatch(1);
            var actual = new InterruptedException[1];
            var cancelled = s.submit(interrupted, () -> held(s, interrupted, started, hold, actual), false, false);
            s.await(started); Thread u = interrupted.actor;
            check(cancelled.cancel(true), "actual cancel true");
            expect(CancellationException.class, () -> s.get(cancelled));
            s.joinWorker(u);
            failed(interrupted, actual[0]); clean(interrupted);
            check(hold.getCount() == 1 && actual[0] != null, "real IE not synthetic");
            s.acknowledgeInterrupt(interrupted, actual[0]);
            executor.shutdown();
            var rejected = new Body<Integer>("rejected");
            var rejectedTask = s.task(rejected, () -> 7, false);
            expect(RejectedExecutionException.class, () -> executor.execute(rejectedTask));
            check(rejectedTask.cancel(false), "settle rejected handle");
            s.finish(); normal(normal, 67); failed(bad, sentinel); clean(bad); noRun(rejected);
            for (Body<?> body : List.of(normal, bad, continued, interrupted)) {
                virtual(body);
                check(s.factoryCommands.containsKey(body.actor), "registered factory actor");
            }
        }
        System.out.println("R02 distinct=true value=67 cancel=true");
    }
    private static void r03() throws Exception {
        try (var s = new Scope()) {
            s.executor(false);
            var semaphore = new Semaphore(2);
            var entered = new CountDownLatch(4); var admitted = new CountDownLatch(2); var permission = s.gate();
            var active = new AtomicInteger(); var peak = new AtomicInteger();
            var bodies = new ArrayList<Body<Integer>>(); var handles = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 4; i++) {
                int id = i; var b = new Body<Integer>("resource " + id); bodies.add(b);
                handles.add(s.submit(b, () -> {
                    entered.countDown();
                    check(semaphore.tryAcquire(s.left(), NS), "acquire deadline");
                    try {
                        if (s.aborted) throw new Abort();
                        int n = active.incrementAndGet();
                        try {
                            peak.accumulateAndGet(n, Math::max);
                            check(n <= 2, "capacity"); admitted.countDown();
                            waitGate(s, permission);
                            return id;
                        } finally { active.decrementAndGet(); }
                    } finally { semaphore.release(); b.cleanups++; }
                }, false, false));
            }
            s.await(entered); s.await(admitted);
            check(active.get() == 2 && peak.get() == 2 && semaphore.availablePermits() == 0, "actual admitted held tasks");
            s.release(permission);
            for (int i = 0; i < handles.size(); i++) check(s.get(handles.get(i)) == i, "actual task result");
            s.finish();
            for (int i = 0; i < bodies.size(); i++) { normal(bodies.get(i), i); virtual(bodies.get(i)); clean(bodies.get(i)); }
            check(bodies.stream().map(b -> b.actor).distinct().count() == 4, "four actual actors");
            check(active.get() == 0 && peak.get() == 2 && semaphore.availablePermits() == 2, "restored capacity");
        }
        try (var s = new Scope()) {
            s.executor(false); var semaphore = new Semaphore(1);
            var acquired = new CountDownLatch(1); var permission = s.gate();
            var owner = new Body<Integer>("permit owner");
            var h = s.submit(owner, () -> {
                check(semaphore.tryAcquire(s.left(), NS), "owner acquire");
                try { if (s.aborted) throw new Abort(); acquired.countDown(); waitGate(s, permission); return 67; }
                finally { semaphore.release(); owner.cleanups++; }
            }, false, false);
            s.await(acquired);
            var entry = new CountDownLatch(1); var contender = new Body<Integer>("contender");
            var actual = new InterruptedException[1]; var obtained = new AtomicInteger();
            var c = s.submit(contender, () -> {
                entry.countDown();
                try { check(semaphore.tryAcquire(s.left(), NS), "contender deadline"); }
                catch (InterruptedException e) { actual[0] = e; throw e; }
                try { obtained.incrementAndGet(); throw new AssertionError("unexpected permit"); }
                finally { semaphore.release(); contender.cleanups++; }
            }, false, false);
            s.await(entry); contender.actor.interrupt();
            var e = expect(ExecutionException.class, () -> s.get(c));
            s.joinWorker(contender.actor);
            check(actual[0] != null && e.getCause() == actual[0] && obtained.get() == 0
                    && contender.cleanups == 0 && permission.getCount() == 1
                    && semaphore.availablePermits() == 0, "actual IE before acquisition, no release");
            failed(contender, actual[0]);
            s.release(permission); check(s.get(h) == 67, "actual owner releases");
            s.finish(); normal(owner, 67); clean(owner); virtual(owner); virtual(contender);
            check(semaphore.availablePermits() == 1, "only acquired permit released");
        }
        System.out.println("R03 peak=2 permits=2 interrupted=true");
    }
    private static int local(ThreadLocal<Integer> key, int value, Body<?> b) {
        key.set(value);
        int result;
        try { result = key.get(); }
        finally { key.remove(); b.cleanups++; }
        try { check(key.get() == null, "same actor post-remove default"); }
        finally { key.remove(); }
        return result;
    }
    private static void r04() throws Exception {
        var key = new ThreadLocal<Integer>(); var inherited = new InheritableThreadLocal<String>();
        key.set(7); inherited.set("A");
        try {
            try (var s = new Scope()) {
                s.inherit = false;
                var a = new Body<Integer>("virtual local A"); var b = new Body<Integer>("virtual local B");
                var ready = new CountDownLatch(2); var permission = s.gate();
                Callable<Integer> first = () -> localHeld(s, key, 67, a, ready, permission);
                Callable<Integer> second = () -> localHeld(s, key, 68, b, ready, permission);
                var ta = s.task(a, first, false); var tb = s.task(b, second, false);
                Thread x = s.create(ta), y = s.create(tb);
                s.startCreated(x); s.startCreated(y); s.await(ready);
                check(x != y && key.get() == 7, "caller unaffected"); s.release(permission);
                check(s.get(ta) == 67 && s.get(tb) == 68, "independent actual bindings");
                s.finish(); on(a, x); on(b, y); virtual(a); virtual(b); clean(a); clean(b);
            }
            try (var s = new Scope()) {
                s.inherit = true;
                var b = new Body<String>("creation snapshot");
                var task = s.task(b, () -> {
                    try { check(key.get() == null, "ordinary not inherited"); return inherited.get(); }
                    finally { key.remove(); inherited.remove(); b.cleanups++; }
                }, false);
                Thread t = s.create(task); check(t.getState() == Thread.State.NEW, "created under A");
                inherited.set("B"); s.startCreated(t);
                check("A".equals(s.get(task)), "created A started B");
                s.joinWorker(t); on(b, t); virtual(b); clean(b);
                s.inherit = false;
                var opt = new Body<Boolean>("opt out");
                var optTask = s.task(opt, () -> {
                    try { return inherited.get() == null && key.get() == null; }
                    finally { inherited.remove(); key.remove(); opt.cleanups++; }
                }, false);
                Thread u = s.start(optTask); check(s.get(optTask), "actual opt-out");
                s.finish(); on(opt, u); virtual(opt); clean(opt);
                check("B".equals(inherited.get()) && key.get() == 7, "parent unchanged");
            }
            try (var s = new Scope()) {
                s.executor(false);
                var a = new Body<Integer>("first per-task local"); var b = new Body<Integer>("fresh per-task local");
                check(s.get(s.submit(a, () -> local(key, 67, a), false, false)) == 67, "actual first");
                check(s.get(s.submit(b, () -> {
                    try { check(key.get() == null, "fresh thread default"); return 68; }
                    finally { key.remove(); b.cleanups++; }
                }, false, false)) == 68, "actual second");
                s.finish(); virtual(a); virtual(b); clean(a); clean(b);
                check(a.actor != b.actor && key.get() == 7, "fresh per-task identity");
            }
        } finally { key.remove(); inherited.remove(); }
        System.out.println("R04 local=true inherited=A opt-out=true");
    }
    private static int localHeld(Scope s, ThreadLocal<Integer> key, int value, Body<?> b,
                                 CountDownLatch ready, CountDownLatch permission) throws InterruptedException {
        check(key.get() == null, "ordinary default");
        key.set(value); int result;
        try { ready.countDown(); waitGate(s, permission); result = key.get(); }
        finally { key.remove(); b.cleanups++; }
        try { check(key.get() == null, "same actor remove probe"); }
        finally { key.remove(); }
        return result;
    }
    private static void h01() throws Exception {
        try (var s = new Scope()) {
            var b = new Body<Integer>("actual completed task");
            var f = s.task(b, () -> 67, false);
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
            var t = s.task(b, () -> 67, false);
            Thread worker = s.start(t); check(s.get(t) == 67, "actual result"); s.joinWorker(worker);
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(t));
            check(!Thread.currentThread().isInterrupted(), "pending get");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.joinWorker(worker));
            check(!Thread.currentThread().isInterrupted(), "pending terminated join");
            s.finish(); normal(b, 67); virtual(b);
        }
    }
    private static void h03() throws Exception {
        var s = new Scope(); var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var actual = new InterruptedException[1]; var b = new Body<Integer>("live actual VT");
        try {
            try (s) {
                var t = s.task(b, () -> held(s, b, entered, hold, actual), true);
                Thread worker = s.start(t); s.await(entered);
                check(worker.isVirtual() && worker.isAlive() && !b.exited, "actual live virtual actor");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "cleanup restored flag and failed");
            s.terminated(); check(actual[0] != null && hold.getCount() == 1, "actual IE");
            failed(b, actual[0]); clean(b); virtual(b);
        } finally { Thread.interrupted(); }
    }
    private static void h04() throws Exception {
        var s = new Scope(true);
        try {
            try (s) {
                var b = new Body<Integer>("late flag worker");
                var t = s.task(b, () -> 67, false); s.start(t);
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
        var visible = new Scope(); var b = new Body<Integer>("visible actual failure");
        var sentinel = new IllegalArgumentException("visible actual");
        ExecutionException[] delivered = new ExecutionException[1];
        try (visible) {
            visible.executor(false);
            var task = visible.submit(b, () -> {
                try { throw sentinel; } finally { b.cleanups++; }
            }, false, false);
            try { visible.get(task); }
            catch (ExecutionException e) { delivered[0] = e; throw e; }
            throw new AssertionError("failure not delivered");
        } catch (ExecutionException e) {
            check(e == delivered[0] && e.getCause() == sentinel && e.getSuppressed().length == 0, "visible not duplicated");
            visible.terminated(); failed(b, sentinel); clean(b); virtual(b);
        }
        var hidden = new Scope(); var h = new Body<Integer>("hidden actual failure");
        var primary = new IllegalStateException("independent controller");
        var secondary = new IllegalArgumentException("actual hidden");
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        try (hidden) {
            hidden.executor(false);
            var task = hidden.submit(h, () -> {
                entered.countDown();
                try {
                    try {
                        check(!hold.await(hidden.left(), NS), "hold opened");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException e) {
                        check(hidden.aborted, "real IE after abort"); throw secondary;
                    }
                } finally { h.cleanups++; }
            }, false, false);
            hidden.await(entered);
            check(task.cancel(false) && !h.exited && h.actor.isAlive(), "cancelled handle, actual body live");
            expect(CancellationException.class, () -> hidden.get(task)); throw primary;
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == secondary
                    && e.getSuppressed()[0].getSuppressed().length == 0, "independent actual failure exactly once");
            hidden.terminated(); failed(h, secondary); clean(h); virtual(h);
            check(hold.getCount() == 1 && hidden.handles.getFirst().isCancelled()
                    && hidden.factoryCommands.containsKey(h.actor), "hidden from handle, independently owned actor");
        }
    }
    private static void h06() throws Exception {
        var s = new Scope(); var entered = new CountDownLatch(1); var permission = s.gate();
        boolean[] sawAbort = {false}, business = {false};
        var live = new Body<Void>("live permission actor"); var unused = new Body<Integer>("never-started raw VT");
        FutureTask<Integer> never; Thread neverActor;
        try (s) {
            s.executor(false);
            var task = s.submit(live, () -> {
                entered.countDown();
                try {
                    try { check(permission.await(s.left(), NS), "permission deadline"); }
                    catch (InterruptedException e) {
                        check(s.aborted, "abort before actual IE"); sawAbort[0] = true; throw e;
                    }
                    if (s.aborted) { sawAbort[0] = true; throw new Abort(); }
                    business[0] = true; throw new AssertionError("unexpected normal permission");
                } finally { live.cleanups++; }
            }, true, false);
            never = s.task(unused, () -> 67, false); neverActor = s.create(never);
            s.await(entered);
            check(!task.isDone() && !never.isDone() && !live.exited
                    && permission.getCount() == 1 && neverActor.getState() == Thread.State.NEW, "live and pending");
        }
        s.terminated(); clean(live); virtual(live); noRun(unused);
        check(sawAbort[0] && !business[0] && !live.normal && unused.cleanups == 0
                && never.isCancelled() && neverActor.getState() == Thread.State.NEW && !neverActor.isAlive()
                && permission.getCount() == 0, "actual abort, never-started distinct and settled");
    }
    private static void isolated(Action action) throws Exception {
        var task = new FutureTask<Void>(() -> { action.run(); return null; });
        var thread = new Thread(task, "isolated-virtual-controller");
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
        isolated(VirtualThreadProbe::h01); isolated(VirtualThreadProbe::h02);
        isolated(VirtualThreadProbe::h03); isolated(VirtualThreadProbe::h04);
        h05(); h06(); pending();
    }
}
