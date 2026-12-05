// Theory: knowledge/03-concurrency/thread-local.md
// Theory: knowledge/03-concurrency/executors.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class ThreadLocalProbe {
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
        Throwable expectedCancellation;
        InterruptedException independentInterrupt;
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
        boolean inherit;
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
        void callback() {
            if (aborted) throw new CancellationException("abort policy, not business result");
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
        synchronized boolean requested(Body<?> body) { return stopActors.containsKey(body.actor); }
        synchronized Thread newPoolThread(Runnable task) {
            Thread t = newThread(task);
            poolActors.add(t);
            return t;
        }
        synchronized void requestPoolStop() {
            for (Thread t : poolActors) requestStop(t);
        }
        // Only these closed fixture operations can associate an observed IE
        // with the sole owned interrupt request to this actual context owner.
        void observedCancellation(Body<?> body, InterruptedException error) {
            check(body.actor == Thread.currentThread(), "context owner");
            if (requested(body)) body.expectedCancellation = error;
        }
        boolean controlledWait(Body<?> body, CountDownLatch gate) throws InterruptedException {
            try { return gate.await(left(), NS); }
            catch (InterruptedException error) { observedCancellation(body, error); throw error; }
        }
        void controlledActive(Body<?> body) throws InterruptedException {
            if (Thread.interrupted()) {
                var error = new InterruptedException("context owner pending at checkpoint");
                observedCancellation(body, error);
                throw error;
            }
            if (aborted) throw new Abort();
            left();
        }
        void controlledCheckpoint(Body<?> body, CountDownLatch gate) throws InterruptedException {
            controlledActive(body);
            check(controlledWait(body, gate), "checkpoint deadline");
            controlledActive(body);
        }
        void independentInterrupt(Body<?> body, InterruptedException error) {
            check(body.actor == Thread.currentThread() && !requested(body),
                    "independent origin before owned request");
            body.independentInterrupt = error;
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
        <T> T completedJoin(CompletableFuture<T> handle) throws InterruptedException {
            active();
            check(handle.isDone(), "join requires known completion");
            T result;
            try { result = handle.join(); }
            catch (CompletionException | CancellationException e) {
                if (e instanceof CompletionException) delivered(handle, e);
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
        Thread newThread(Runnable task) {
            Thread t = Thread.ofPlatform().name("owned-tlocal-worker").daemon(false)
                    .inheritInheritableThreadLocals(inherit).unstarted(task);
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
                    commands.add(command); // actual adapter command, NOT the CF handle
                    pool.execute(command);
                }
            };
        }
        <T> T body(Body<T> body, Callable<T> work) throws Exception {
            body.actor = Thread.currentThread();
            body.entries++;
            synchronized (enteredBodies) { enteredBodies.add(body); }
            try {
                if (aborted) throw new Abort();
                T value = work.call();
                body.value = value;
                body.normal = true;
                return value;
            } catch (Exception | Error e) {
                body.failure = e;
                if (!(aborted && e instanceof Abort) && e != body.expectedCancellation) {
                    String label = e instanceof InterruptedException
                            ? (e == body.independentInterrupt ? "independent interruption" : "interruption attribution unknown")
                            : "unexpected actual body failure";
                    record(e, label);
                }
                throw e;
            } finally { body.exited = true; }
        }
        <T> Supplier<T> supplier(Body<T> body, Callable<T> work) {
            return () -> {
                try { return body(body, work); }
                catch (RuntimeException | Error e) { throw e; }
                catch (Exception e) { throw new CompletionException(e); }
            };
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
            for (Future<?> f : handles) check(f.isDone(), "normal fixture left pending handle");
            active();
        }
        void terminated() {
            check(pool == null || pool.isTerminated(), "pool terminated");
            for (Thread t : workers()) check(!t.isAlive() &&
                    (t.getState() == Thread.State.TERMINATED || t.getState() == Thread.State.NEW),
                    "no live worker; NEW distinct");
            for (Future<?> f : handles) check(f.isDone(), "settled owned handle");
            synchronized (enteredBodies) {
                for (Body<?> b : enteredBodies) check(b.entries == 1 && b.exited, "actual body exited");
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
                        requestPoolStop();
                        drained.addAll(pool.shutdownNow());
                        synchronized (commands) {
                            for (Runnable command : drained)
                                check(commands.stream().anyMatch(x -> x == command), "unknown drained command");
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
    private static final class Holder { int value = 67; }
    private static void r01() throws Exception {
        try (var s = new Scope()) {
            var counts = new ConcurrentHashMap<Thread, AtomicInteger>();
            var k1 = ThreadLocal.withInitial(() -> counts.computeIfAbsent(Thread.currentThread(),
                    t -> new AtomicInteger()).incrementAndGet());
            var k2 = new ThreadLocal<String>();
            var alias = new ThreadLocal<Holder>(); var shared = new Holder();
            var ready = new CountDownLatch(2); var permission = s.gate();
            var a = new Body<Integer>("A"); var b = new Body<Integer>("B");
            Callable<Integer> first = () -> independent(s, k1, k2, alias, shared, counts, ready, permission, a, "A", 67);
            Callable<Integer> second = () -> independent(s, k1, k2, alias, shared, counts, ready, permission, b, "B", 7);
            var ta = s.task(a, first); var tb = s.task(b, second);
            k1.set(99); k2.set("controller");
            try {
                Thread wa = s.start(ta); Thread wb = s.start(tb);
                s.await(ready); check(wa != wb && k1.get() == 99 && "controller".equals(k2.get()), "controller independent");
                s.release(permission); check(s.get(ta) == 67 && s.get(tb) == 7, "actual results");
                s.finish(); on(a, wa); on(b, wb); clean(a); clean(b);
                check(counts.get(wa).get() == 2 && counts.get(wb).get() == 2
                        && !counts.containsKey(Thread.currentThread()), "actual init counters");
                normal(a, 67); normal(b, 7);
            } finally { k1.remove(); k2.remove(); alias.remove(); }
        }
        expect(NullPointerException.class, () -> ThreadLocal.withInitial(null));
        System.out.println("R01 independent=true init=true alias=true");
    }
    private static int independent(Scope s, ThreadLocal<Integer> k1, ThreadLocal<String> k2,
            ThreadLocal<Holder> alias, Holder shared, ConcurrentHashMap<Thread, AtomicInteger> counts,
            CountDownLatch ready, CountDownLatch permission, Body<?> b, String id, int value) throws Exception {
        Thread me = Thread.currentThread();
        try {
            check(k1.get() == 1 && k1.get() == 1 && counts.get(me).get() == 1 && k2.get() == null, "lazy first get");
            k1.remove(); k1.set(value); k2.set(id); alias.set(shared); b.installs++;
            check(counts.get(me).get() == 1, "set before get skips init");
            ready.countDown(); s.controlledCheckpoint(b, permission);
            check(k1.get() == value && id.equals(k2.get()) && alias.get() == shared && alias.get().value == 67,
                    "independent bindings, shared read-only identity");
            k1.set(null); check(k1.get() == null && counts.get(me).get() == 1, "explicit null");
            k1.remove(); check(k1.get() == 2 && counts.get(me).get() == 2, "remove reinitializes");
            k1.remove(); k1.set(value); check(k1.get() == value && counts.get(me).get() == 2, "set after remove");
            return value;
        } finally { k1.remove(); k2.remove(); alias.remove(); b.cleanups++; }
    }
    private static void r02() throws Exception {
        try (var s = new Scope()) {
            Executor executor = s.executor(); Thread worker = s.workers().getFirst();
            var key = new ThreadLocal<Integer>();
            var a = new Body<Integer>("intentional stale A");
            check(s.get(submit(s, executor, a, () -> { key.set(67); a.installs++; return key.get(); })) == 67, "A leaves stale");
            key.set(99);
            try { check(key.get() == 99, "controller binding"); }
            finally { key.remove(); }
            var b = new Body<Integer>("B stale then remove");
            check(s.get(submit(s, executor, b, () -> {
                try { return key.get(); } finally { key.remove(); b.cleanups++; }
            })) == 67, "wrong-thread remove did not clear worker");
            var good = new Body<Integer>("normal request");
            var g = submit(s, executor, good, () -> {
                key.set(68); good.installs++;
                try { return key.get(); } finally { key.remove(); good.cleanups++; }
            });
            check(s.get(g) == 68, "normal request");
            probeAbsent(s, executor, worker, key, "after normal");
            var bad = new Body<Integer>("failed request"); var sentinel = new IllegalStateException("R02 actual");
            var f = submit(s, executor, bad, () -> {
                key.set(69); bad.installs++;
                try { check(key.get() == 69, "failure installed"); throw sentinel; }
                finally { key.remove(); bad.cleanups++; }
            });
            check(expect(ExecutionException.class, () -> s.get(f)).getCause() == sentinel, "actual failure delivered");
            probeAbsent(s, executor, worker, key, "after failure");
            s.finish(); on(a, worker); on(b, worker); on(good, worker); on(bad, worker);
            clean(good); clean(bad); failed(bad, sentinel);
            check(a.installs == 1 && a.cleanups == 0 && b.cleanups == 1, "intentional contamination then owner cleanup");
        }
        System.out.println("R02 stale=67 clean=true failure-clean=true");
    }
    private static void probeAbsent(Scope s, Executor executor, Thread worker, ThreadLocal<Integer> key, String id) throws Exception {
        var b = new Body<Boolean>(id);
        check(s.get(submit(s, executor, b, () -> {
            try { return key.get() == null; } finally { key.remove(); b.cleanups++; }
        })), "same-worker absent " + id);
        on(b, worker); check(b.cleanups == 1, "probe removes its own mapping");
    }
    private record Binding(String value) {}
    private static final class Context {
        private final ThreadLocal<Binding> slot = new ThreadLocal<>();
        Binding capture() {
            Binding value = slot.get();
            if (value == null) slot.remove(); // owned logical absence policy
            return value;
        }
        void install(Binding b) { if (b == null) slot.remove(); else slot.set(b); }
        <T> T with(Binding value, Callable<T> work, Body<?> ledger) throws Exception {
            Binding previous = capture(); install(value);
            if (ledger != null) ledger.installs++;
            try { return work.call(); }
            finally { install(previous); if (ledger != null) ledger.cleanups++; }
        }
    }
    private static void r03() throws Exception {
        var context = new Context(); var a = new Binding("A"); var b = new Binding("B"); var w = new Binding("W");
        var presentNull = new Binding(null); var sentinel = new IllegalArgumentException("nested actual");
        try {
            check(context.capture() == null, "logical absence");
            context.with(a, () -> {
                context.with(b, () -> { check(context.capture() == b, "nested B"); return null; }, null);
                check(context.capture() == a, "restore outer A");
                context.with(presentNull, () -> {
                    check(context.capture() == presentNull && context.capture().value() == null, "present-null");
                    check(expect(IllegalArgumentException.class, () -> context.with(b, () -> { throw sentinel; }, null)) == sentinel,
                            "nested actual exception");
                    check(context.capture() == presentNull, "restore present-null"); return null;
                }, null);
                check(context.capture() == a, "restore A after nested failure"); return null;
            }, null);
            check(context.capture() == null, "restore logical absence");
            try (var s = new Scope()) {
                Executor executor = s.executor(); Thread worker = s.workers().getFirst();
                var setup = new Body<Binding>("W baseline");
                check(s.get(submit(s, executor, setup, () -> { context.install(w); setup.installs++; return context.capture(); })) == w, "baseline W");
                var entered = new CountDownLatch(1); var permission = s.gate();
                var hold = new Body<Void>("unrelated held worker");
                var held = submit(s, executor, hold, () -> { entered.countDown(); s.controlledCheckpoint(hold, permission); return null; });
                s.await(entered);
                context.install(a); Binding snapshot = context.capture();
                var directTask = new Body<Binding>("captured submit");
                var submitted = submit(s, executor, directTask, () -> context.with(snapshot, context::capture, directTask));
                var root = s.<Integer>root(); Binding cfSnapshot = context.capture();
                var cfBody = new Body<Binding>("captured continuation");
                var stage = s.associate(s.own(root.thenApplyAsync(v -> {
                    s.callback(); check(v == 67, "root value");
                    return s.supplier(cfBody, () -> context.with(cfSnapshot, context::capture, cfBody)).get();
                }, executor)), cfBody);
                context.install(b); check(root.complete(67), "complete under B");
                check(!directTask.exited && !cfBody.exited && permission.getCount() == 1, "actual held worker");
                s.release(permission); s.get(held);
                check(s.get(submitted) == a && s.get(stage) == a && context.capture() == b, "capture before submit/registration");
                on(directTask, worker); on(cfBody, worker); clean(directTask); clean(cfBody);
                probeW(s, executor, worker, context, w, false);
                context.install(null); Binding absent = context.capture(); context.install(b);
                var noContext = new Body<Binding>("absent snapshot");
                check(s.get(submit(s, executor, noContext, () -> context.with(absent, context::capture, noContext))) == null, "absent clears W");
                on(noContext, worker); clean(noContext); probeW(s, executor, worker, context, w, false);
                var failBody = new Body<Binding>("failure restores W");
                var failure = new IllegalStateException("R03 actual");
                var failedTask = submit(s, executor, failBody, () -> context.with(a, () -> {
                    check(context.capture() == a, "failure installed A"); throw failure;
                }, failBody));
                check(expect(ExecutionException.class, () -> s.get(failedTask)).getCause() == failure, "actual failure");
                on(failBody, worker); clean(failBody); failed(failBody, failure);
                probeW(s, executor, worker, context, w, true);
                var directBody = new Body<Binding>("direct executor");
                Executor inline = Runnable::run;
                var direct = s.task(directBody, () -> context.with(a, context::capture, directBody));
                inline.execute(direct); check(s.get(direct) == a && context.capture() == b, "direct restore B");
                on(directBody, Thread.currentThread()); clean(directBody);
                s.pool.shutdown();
                var rejectedBody = new Body<Binding>("rejected");
                var rejected = s.task(rejectedBody, () -> context.with(a, context::capture, rejectedBody));
                expect(RejectedExecutionException.class, () -> executor.execute(rejected));
                check(rejected.cancel(false) && context.capture() == b, "actual rejection preserves caller");
                s.finish(); noRun(rejectedBody); check(rejectedBody.installs == 0 && rejectedBody.cleanups == 0, "no rejected callback");
                on(setup, worker); check(setup.installs == 1, "actual baseline");
            }
        } finally { context.install(null); }
        System.out.println("R03 nested=true captured=A restored=true");
    }
    private static void probeW(Scope s, Executor executor, Thread worker, Context context, Binding w, boolean clear) throws Exception {
        var probe = new Body<Binding>("worker baseline probe");
        check(s.get(submit(s, executor, probe, () -> {
            try { return context.capture(); }
            finally { if (clear) { context.install(null); probe.cleanups++; } }
        })) == w, "actual W restored");
        on(probe, worker);
        if (clear) {
            check(probe.cleanups == 1, "actual final owner removal");
            var absent = new Body<Binding>("after final remove");
            check(s.get(submit(s, executor, absent, context::capture)) == null, "worker logical absence");
            on(absent, worker);
        }
    }
    private static void r04() throws Exception {
        var ordinary = new ThreadLocal<String>(); var inherited = new InheritableThreadLocal<String>();
        var alias = new InheritableThreadLocal<Holder>(); var shared = new Holder();
        var calls = new AtomicInteger(); var parent = Thread.currentThread(); Thread[] creator = new Thread[1];
        var custom = new InheritableThreadLocal<String>() {
            @Override protected String childValue(String value) {
                creator[0] = Thread.currentThread(); calls.incrementAndGet(); return value + "-child";
            }
        };
        try {
            ordinary.set("ordinary"); inherited.set("A"); alias.set(shared); custom.set("A");
            try (var s = new Scope()) {
                s.inherit = true;
                var childBody = new Body<String>("inherited child");
                var child = s.task(childBody, () -> {
                    try {
                        check(ordinary.get() == null && alias.get() == shared && alias.get().value == 67
                                && "A-child".equals(custom.get()), "ordinary not inherited, alias and childValue");
                        return inherited.get();
                    } finally { ordinary.remove(); inherited.remove(); alias.remove(); custom.remove(); childBody.cleanups++; }
                });
                Thread t = s.create(child);
                check(calls.get() == 1 && creator[0] == parent && t.getState() == Thread.State.NEW, "childValue on creator before start");
                inherited.set("B"); custom.set("B");
                s.startCreated(t); check("A".equals(s.get(child)), "creation snapshot A");
                s.joinWorker(t); on(childBody, t); check(childBody.cleanups == 1 && "B".equals(inherited.get()), "parent B intact");
                s.inherit = false;
                var opt = new Body<Boolean>("opt-out child");
                var optTask = s.task(opt, () -> {
                    try { return inherited.get() == null && custom.get() == null && alias.get() == null && ordinary.get() == null; }
                    finally { inherited.remove(); custom.remove(); alias.remove(); ordinary.remove(); opt.cleanups++; }
                });
                Thread u = s.start(optTask); check(s.get(optTask), "actual opt-out");
                s.finish(); on(opt, u); check(opt.cleanups == 1 && calls.get() == 1 && "B".equals(custom.get()), "no opt-out childValue");
            }
            inherited.set("A"); custom.set("A");
            try (var s = new Scope()) {
                s.inherit = true; Executor executor = s.executor(); Thread worker = s.workers().getFirst();
                check(calls.get() == 2 && creator[0] == parent, "actual prestart construction");
                inherited.set("B"); custom.set("B");
                var one = new Body<String>("prestarted one");
                var two = new Body<String>("prestarted two");
                check("A".equals(s.get(submit(s, executor, one, inherited::get))), "prestarted inherited A");
                check("A".equals(s.get(submit(s, executor, two, () -> {
                    try {
                        check("A-child".equals(custom.get()) && alias.get() == shared && ordinary.get() == null, "actual inherited worker slots");
                        return inherited.get();
                    } finally { inherited.remove(); custom.remove(); alias.remove(); ordinary.remove(); two.cleanups++; }
                }))), "reuse not submission inheritance");
                var probe = new Body<Boolean>("worker cleared");
                check(s.get(submit(s, executor, probe, () -> {
                    try { return inherited.get() == null && custom.get() == null && alias.get() == null; }
                    finally { inherited.remove(); custom.remove(); alias.remove(); probe.cleanups++; }
                })), "actual worker removal");
                s.finish(); on(one, worker); on(two, worker); on(probe, worker);
                check(two.cleanups == 1 && probe.cleanups == 1 && calls.get() == 2
                        && "B".equals(inherited.get()) && "B".equals(custom.get()), "parent B and no new worker");
            }
        } finally { ordinary.remove(); inherited.remove(); alias.remove(); custom.remove(); }
        System.out.println("R04 inherited=A parent=B opt-out=true reused=true");
    }
    private static void h01() throws Exception {
        try (var s = new Scope()) {
            var f = s.own(CompletableFuture.completedFuture(67));
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.await(new CountDownLatch(0)));
            check(!Thread.currentThread().isInterrupted(), "pending checkpoint policy");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(f));
            check(!Thread.currentThread().isInterrupted() && s.get(f) == 67, "pending completed get");
            s.finish();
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
    private static int heldContext(Scope s, Body<?> body, ThreadLocal<Integer> key,
            CountDownLatch entered, CountDownLatch hold, InterruptedException[] actual) throws InterruptedException {
        key.set(67); body.installs++;
        try {
            entered.countDown();
            try {
                check(!s.controlledWait(body, hold), "nonbusiness hold opened");
                throw new AssertionError("hold deadline");
            } catch (InterruptedException e) { actual[0] = e; throw e; }
        } finally { key.remove(); body.cleanups++; }
    }
    private static void h03() throws Exception {
        var s = new Scope(); var key = new ThreadLocal<Integer>();
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var actual = new InterruptedException[1]; var b = new Body<Integer>("live context");
        try {
            try (s) {
                var t = s.task(b, () -> heldContext(s, b, key, entered, hold, actual));
                Thread worker = s.start(t); s.await(entered);
                check(worker.isAlive() && !b.exited && b.installs == 1, "actual installed live");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "cleanup restored flag and failed");
            s.terminated(); check(actual[0] != null && hold.getCount() == 1, "actual IE");
            failed(b, actual[0]); clean(b);
        } finally { Thread.interrupted(); }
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
        visibleFailure(false, false); visibleFailure(true, false); visibleFailure(true, true);
        hiddenFailure(false); hiddenFailure(true);
    }
    private static void hiddenFailure(boolean cf) throws Exception {
        var s = new Scope(); var key = new ThreadLocal<Integer>();
        var primary = new IllegalStateException("independent controller");
        var sentinel = new IllegalArgumentException("actual hidden");
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var b = new Body<Integer>("hidden actual failure");
        try (s) {
            Executor executor = s.executor();
            Callable<Integer> work = () -> {
                key.set(67); b.installs++;
                try {
                    entered.countDown();
                    try {
                        check(!hold.await(s.left(), NS), "hold opened");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException e) {
                        check(s.aborted, "real interrupt after abort"); throw sentinel;
                    }
                } finally { key.remove(); b.cleanups++; }
            };
            Future<Integer> t;
            if (cf) {
                var root = s.<Integer>root();
                var stage = s.associate(s.own(root.thenApplyAsync(v -> s.supplier(b, work).get(), executor)), b);
                check(root.complete(67), "start hidden stage"); t = stage;
            } else {
                var task = s.task(b, work); executor.execute(task); t = task;
            }
            s.await(entered);
            check(t.cancel(false) && !b.exited, "hidden body still live");
            expect(CancellationException.class, () -> s.get(t)); throw primary;
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == sentinel
                    && e.getSuppressed()[0].getSuppressed().length == 0, "independent failure exactly once");
            s.terminated(); failed(b, sentinel); clean(b);
            check(hold.getCount() == 1 && s.handles.getLast().isCancelled(), "hidden from handle");
            on(b, s.workers().getFirst());
        }
    }
    private static void visibleFailure(boolean cf, boolean join) throws Exception {
        var s = new Scope(); var key = new ThreadLocal<Integer>();
        var sentinel = new IllegalArgumentException("visible actual");
        var b = new Body<Integer>("visible actual failure");
        Callable<Integer> work = () -> {
            key.set(67); b.installs++;
            try { throw sentinel; } finally { key.remove(); b.cleanups++; }
        };
        Throwable[] delivered = new Throwable[1];
        try (s) {
            Executor executor = s.executor();
            Future<Integer> handle;
            if (cf) {
                var root = s.<Integer>root();
                var stage = s.associate(s.own(root.thenApplyAsync(v -> s.supplier(b, work).get(), executor)), b);
                check(root.complete(67), "start registered stage"); handle = stage;
            } else {
                var task = s.task(b, work); executor.execute(task); handle = task;
            }
            if (join) s.finish(); // actual worker terminated, stage known completed
            try {
                if (join && handle instanceof CompletableFuture<Integer> stage) s.completedJoin(stage);
                else s.get(handle);
            }
            catch (ExecutionException | CompletionException e) { delivered[0] = e; throw e; }
            throw new AssertionError("failure not delivered");
        } catch (ExecutionException | CompletionException e) {
            check(e == delivered[0] && (join ? e instanceof CompletionException : e instanceof ExecutionException)
                    && e.getCause() == sentinel && e.getSuppressed().length == 0, "visible not duplicated");
            s.terminated(); failed(b, sentinel); clean(b); on(b, s.workers().getFirst());
        }
    }
    private static void h06() throws Exception {
        var s = new Scope(); var key = new ThreadLocal<Integer>();
        var entered = new CountDownLatch(1); var permission = s.gate();
        boolean[] sawAbort = {false}, business = {false};
        var live = new Body<Void>("live context participant"); var unused = new Body<Integer>("never-started unused");
        FutureTask<Integer> never;
        try (s) {
            Executor executor = s.executor();
            var task = s.task(live, () -> {
                key.set(67); live.installs++;
                try {
                    entered.countDown();
                    try { check(s.controlledWait(live, permission), "permission deadline"); }
                    catch (InterruptedException e) {
                        check(s.aborted, "abort before actual IE"); sawAbort[0] = true; throw e;
                    }
                    if (s.aborted) { sawAbort[0] = true; throw new Abort(); }
                    business[0] = true; throw new AssertionError("unexpected normal permission");
                } finally { key.remove(); live.cleanups++; }
            });
            never = s.task(unused, () -> {
                key.set(7); unused.installs++;
                try { return 7; } finally { key.remove(); unused.cleanups++; }
            });
            executor.execute(task); s.await(entered);
            check(!task.isDone() && !never.isDone() && !live.exited && permission.getCount() == 1, "live and pending");
        }
        s.terminated(); clean(live); noRun(unused);
        check(sawAbort[0] && !business[0] && unused.installs == 0 && unused.cleanups == 0
                && never.isCancelled()
                && permission.getCount() == 0, "actual abort, never-started settlement and no fabricated cleanup");
    }
    private static void causalCancellation(boolean cf, int mode) throws Exception {
        var s = new Scope(); var key = new ThreadLocal<Integer>();
        var primary = new IllegalStateException("causal control primary");
        var b = new Body<Integer>("causal context owner");
        var entered = new CountDownLatch(1); var closed = new CountDownLatch(1);
        var actual = new InterruptedException[1]; var cleanup = new InterruptedException[1];
        boolean[] absent = {false};
        Future<?>[] handle = new Future<?>[1];
        try (s) {
            Callable<Integer> work = () -> {
                key.set(67); b.installs++;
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
                        boolean opened = mode == 2 ? closed.await(s.left(), NS) : s.controlledWait(b, closed);
                        check(!opened, "unexpected hold release");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException error) {
                        cleanup[0] = error;
                        if (mode != 1) actual[0] = error;
                        Thread.interrupted();
                        throw actual[0];
                    }
                } finally {
                    try { check(b.actor == Thread.currentThread() && key.get() == 67, "actual owner context"); }
                    finally {
                        key.remove(); b.cleanups++;
                        try { absent[0] = key.get() == null; }
                        finally { key.remove(); }
                    }
                }
            };
            if (cf) {
                Executor executor = s.executor();
                var root = s.<Integer>root();
                var stage = s.associate(s.own(root.thenApplyAsync(v -> s.supplier(b, work).get(), executor)), b);
                check(root.complete(67), "start registered continuation");
                handle[0] = stage;
            } else {
                var task = s.task(b, work);
                handle[0] = task; s.start(task);
            }
            s.await(entered);
            check(handle[0].cancel(false) && !b.exited, "hidden context owner");
            throw primary;
        } catch (IllegalStateException error) {
            check(error == primary, "same primary");
            s.terminated(); failed(b, actual[0]); clean(b);
            check(absent[0] && actual[0] != null && cleanup[0] != null && s.requested(b)
                    && b.actor.getState() == Thread.State.TERMINATED && handle[0].isCancelled()
                    && closed.getCount() == 1, "same owner cleanup and actual settlement");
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
    }
    private static void isolated(Action action) throws Exception {
        var task = new FutureTask<Void>(() -> { action.run(); return null; });
        var thread = new Thread(task, "isolated-tlocal-controller");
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
        isolated(ThreadLocalProbe::h01); isolated(ThreadLocalProbe::h02);
        isolated(ThreadLocalProbe::h03); isolated(ThreadLocalProbe::h04);
        h05(); h06();
        for (boolean cf : new boolean[]{false, true})
            for (int mode = 0; mode < 3; mode++) causalCancellation(cf, mode);
        pending();
    }
}
