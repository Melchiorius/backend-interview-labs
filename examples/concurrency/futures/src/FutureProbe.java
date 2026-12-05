// Theory: knowledge/03-concurrency/futures.md
// Theory: knowledge/03-concurrency/executors.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class FutureProbe {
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
    // Only generated at an explicit controlled worker checkpoint.
    private static final class Abort extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
    private static final class Body<T> {
        final String id;
        int entries;
        Thread actor;
        T value;
        Throwable failure;
        volatile boolean exited, stopRequested;
        Throwable expectedCancellation;
        InterruptedException independentInterrupt;
        boolean normal;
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
        final List<Body<?>> bodies = new ArrayList<>();
        final IdentityHashMap<Thread, Boolean> stopActors = new IdentityHashMap<>();
        final List<Thread> poolActors = new ArrayList<>();
        final IdentityHashMap<Throwable, String> failureLabels = new IdentityHashMap<>();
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
            failureLabels.putIfAbsent(e, label);
        }
        synchronized void begin(Body<?> body) {
            body.actor = Thread.currentThread();
            body.entries++;
            if (aborted && stopActors.containsKey(body.actor)) body.stopRequested = true;
            bodies.add(body);
        }
        // Cleanup can report a failed join while a late actor still records an error.
        synchronized String failureLabel(Throwable error) {
            return failureLabels.getOrDefault(error, "unexpected actual body failure");
        }
        synchronized void requestStop(Thread actor) {
            stopActors.put(actor, true);
            for (Body<?> body : bodies)
                if (body.actor == actor && !body.exited) body.stopRequested = true;
        }
        synchronized Thread newPoolThread(Runnable task) {
            Thread t = newThread(task);
            poolActors.add(t);
            return t;
        }
        synchronized void requestPoolStop() {
            for (Thread t : poolActors) requestStop(t);
        }
        // Only call for fixture operations with a closed set of interrupt sources.
        // Match the exact observed IE, not any IE propagated later by this body.
        void observedCancellation(Body<?> body, InterruptedException error) {
            check(body.actor == Thread.currentThread(), "controlled operation actor");
            if (body.stopRequested) body.expectedCancellation = error;
        }
        boolean controlledAwait(Body<?> body, CountDownLatch gate) throws InterruptedException {
            try { return gate.await(left(), NS); }
            catch (InterruptedException error) {
                observedCancellation(body, error);
                throw error;
            }
        }
        void controlledActive(Body<?> body) throws InterruptedException {
            if (Thread.interrupted()) {
                var error = new InterruptedException("worker pending at controlled checkpoint");
                observedCancellation(body, error);
                throw error;
            }
            if (aborted) {
                var abort = new Abort();
                check(body.actor == Thread.currentThread(), "abort actor");
                body.expectedCancellation = abort;
                throw abort;
            }
            left();
        }
        void independentInterrupt(Body<?> body, InterruptedException error) {
            check(body.actor == Thread.currentThread() && !body.stopRequested,
                    "independent origin before owned request");
            body.independentInterrupt = error;
        }
        // Only the delivered wrapper or its immediate cause is evidence here.
        // Never walk arbitrary cause chains or mark unrelated registry entries.
        synchronized void delivered(Throwable wrapper) {
            if (failures.containsKey(wrapper)) {
                failures.put(wrapper, true);
            } else if (failures.containsKey(wrapper.getCause())) {
                failures.put(wrapper.getCause(), true);
            }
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
                        delivered(wrapper);
                        return;
                    }
                } catch (CancellationException ignored) {
                    // Cancellation is not evidence that an actual body failure was delivered.
                }
            }
            delivered(error);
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
                if (e instanceof CompletionException) delivered(e);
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
            Thread t = new Thread(task, "owned-future-worker");
            t.setDaemon(false);
            t.setUncaughtExceptionHandler((worker, error) -> record(error));
            synchronized (threads) { threads.add(t); }
            return t;
        }
        List<Thread> workers() {
            synchronized (threads) { return List.copyOf(threads); }
        }
        Thread start(FutureTask<?> task) throws InterruptedException {
            active();
            Thread t = newThread(task);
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
            begin(body);
            try {
                T value = work.call();
                body.value = value;
                body.normal = true;
                return value;
            } catch (Exception | Error e) {
                body.failure = e;
                if (e != body.expectedCancellation) {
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
            return own(new FutureTask<>(() -> body(body, work)));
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
    private static void ee(Scope s, Future<?> f, Throwable cause) throws Exception {
        check(expect(ExecutionException.class, () -> s.get(f)).getCause() == cause, "exact EE cause");
    }
    private static void ce(Scope s, CompletableFuture<?> f, Throwable cause) throws Exception {
        check(expect(CompletionException.class, () -> s.completedJoin(f)).getCause() == cause, "exact CE cause");
    }
    private static void cancelled(Scope s, Future<?> f) throws Exception {
        check(f.isDone() && f.isCancelled() && f.state() == Future.State.CANCELLED, "cancelled state");
        expect(CancellationException.class, () -> s.get(f));
        expect(IllegalStateException.class, f::resultNow);
        expect(IllegalStateException.class, f::exceptionNow);
    }
    private static void running(Future<?> f) throws Exception {
        check(!f.isDone() && !f.isCancelled() && f.state() == Future.State.RUNNING, "running handle");
        expect(IllegalStateException.class, f::resultNow);
        expect(IllegalStateException.class, f::exceptionNow);
    }
    private static void success(Future<?> f, Object value) throws Exception {
        check(f.isDone() && !f.isCancelled() && f.state() == Future.State.SUCCESS
                && java.util.Objects.equals(f.resultNow(), value), "success state");
        expect(IllegalStateException.class, f::exceptionNow);
    }
    private static void failure(Future<?> f, Throwable cause) throws Exception {
        check(f.isDone() && !f.isCancelled() && f.state() == Future.State.FAILED
                && f.exceptionNow() == cause, "failed state");
        expect(IllegalStateException.class, f::resultNow);
    }
    private static void r01() throws Exception {
        try (var s = new Scope()) {
            var body = new Body<Integer>("direct FutureTask");
            var task = s.task(body, () -> 67);
            running(task);
            task.run(); task.run();
            check(s.get(task) == 67, "direct run value"); success(task, 67); normal(body, 67);
            var unused = new Body<Integer>("prestart cancellation");
            var before = s.task(unused, () -> 67);
            check(before.cancel(true), "before run cancel"); before.run(); cancelled(s, before); noRun(unused);
            var sentinel = new IllegalArgumentException("sentinel");
            var errorBody = new Body<Integer>("direct failure");
            var errorTask = s.task(errorBody, () -> { throw sentinel; });
            errorTask.run(); ee(s, errorTask, sentinel); failure(errorTask, sentinel);
            failed(errorBody, sentinel);

            var root = s.<Integer>root(); running(root);
            check(root.getNow(67) == 67 && !root.isDone(), "incomplete getNow");
            check(root.complete(null) && !root.complete(67) && !root.completeExceptionally(sentinel), "null winner");
            success(root, null); check(s.get(root) == null && s.completedJoin(root) == null && root.getNow(67) == null, "normal null");
            var value = s.<Integer>root();
            check(value.complete(67) && !value.cancel(false), "value winner");
            success(value, 67); check(s.get(value) == 67 && value.getNow(0) == 67, "normal value");
            var bad = s.<Integer>root();
            check(bad.completeExceptionally(sentinel) && !bad.complete(67), "failure winner");
            failure(bad, sentinel); ee(s, bad, sentinel); ce(s, bad, sentinel);
            check(expect(CompletionException.class, () -> bad.getNow(67)).getCause() == sentinel, "getNow failure");
            var cancel = s.<Integer>root();
            check(cancel.cancel(false) && !cancel.complete(67), "cancellation winner");
            cancelled(s, cancel); expect(CancellationException.class, () -> s.completedJoin(cancel));
            expect(CancellationException.class, () -> cancel.getNow(67));
            var factory = s.own(CompletableFuture.completedFuture(67));
            var failedFactory = s.own(CompletableFuture.<Integer>failedFuture(sentinel));
            success(factory, 67); failure(failedFactory, sentinel);
            check(s.get(factory) == 67, "factory result"); ee(s, failedFactory, sentinel);
            s.finish();
        }
        System.out.println("R01 states=true value=67");
    }
    private static void r02() throws Exception {
        try (var s = new Scope()) {
            var source = s.<Integer>root(); var inner = s.<Integer>root();
            int[] calls = {0, 0, 0, 0};
            var nested = s.own(source.thenApply(x -> { s.callback(); check(x == 67, "map input"); calls[0]++; return inner; }));
            var flat = s.own(source.thenCompose(x -> { s.callback(); check(x == 67, "compose input"); calls[1]++; return inner; }));
            var other = s.<Integer>root();
            var combined = s.own(source.thenCombine(other, (x, y) -> { s.callback(); return x + y; }));
            var accept = s.own(source.thenAccept(x -> { s.callback(); check(x == 67, "accept input"); calls[2]++; }));
            var run = s.own(source.thenRun(() -> { s.callback(); calls[3]++; }));
            check(source.complete(67) && s.get(nested) == inner && !flat.isDone() && !combined.isDone(), "nested vs flat topology");
            check(inner.complete(68) && other.complete(7), "manual inputs");
            check(s.get(inner) == 68 && s.get(flat) == 68 && s.get(combined) == 74
                    && s.get(accept) == null && s.get(run) == null, "manual graph results");
            for (int n : calls) check(n == 1, "actual callback count");
            Thread caller = Thread.currentThread();
            var direct = s.own(source.thenApplyAsync(x -> {
                s.callback(); check(Thread.currentThread() == caller, "direct executor caller"); return x + 1;
            }, Runnable::run));
            check(s.get(direct) == 68, "direct executor result");
            s.finish();
        }
        try (var s = new Scope()) {
            Executor executor = s.executor();
            var supply = new Body<Integer>("supplyAsync");
            var apply = new Body<Integer>("thenApplyAsync");
            var run = new Body<Void>("runAsync");
            var first = s.own(CompletableFuture.supplyAsync(s.supplier(supply, () -> { s.controlledActive(supply); return 67; }), executor));
            var next = s.own(first.thenApplyAsync(x -> s.supplier(apply, () -> {
                s.controlledActive(apply); check(x == 67, "async input"); return x + 1;
            }).get(), executor));
            var last = s.own(CompletableFuture.runAsync(() -> s.supplier(run, () -> { s.controlledActive(run); return null; }).get(), executor));
            check(s.get(first) == 67 && s.get(next) == 68 && s.get(last) == null, "real async values");
            s.finish(); s.terminated();
            normal(supply, 67); normal(apply, 68); normal(run, null);
            for (Body<?> body : List.of(supply, apply, run))
                check(s.workers().stream().anyMatch(t -> t == body.actor) && body.actor != Thread.currentThread(), "actual owned actor");
        }
        System.out.println("R02 nested=68 flat=68 combined=74");
    }

    private static void r03() throws Exception {
        try (var s = new Scope()) {
            var x = new IllegalStateException("A"); var y = new IllegalArgumentException("B");
            var a = s.<Integer>root(); var b = s.<Integer>root();
            var both = s.own(a.thenCombine(b, (u, v) -> { s.callback(); return u + v; }));
            a.completeExceptionally(x); b.completeExceptionally(y);
            Throwable bothCause = expect(ExecutionException.class, () -> s.get(both)).getCause();
            check(bothCause == x || bothCause == y, "allowed both cause set");

            var e1 = s.<Integer>root(); var e2 = s.<Integer>root();
            var either = s.own(e1.applyToEither(e2, u -> { s.callback(); return u + 1; }));
            e1.complete(67); check(s.get(either) == 68 && !e2.isDone(), "controlled normal either"); e2.complete(7);

            var f1 = s.<Integer>root(); var f2 = s.<Integer>root();
            var all = s.own(CompletableFuture.allOf(f1, f2));
            f1.completeExceptionally(x);
            check(!all.isDone() && !f2.isDone(), "all waits for other input");
            check(f2.complete(7), "settle pending B normally");
            ee(s, all, x); failure(f1, x); success(f2, 7);
            var cancelledInput = s.<Integer>root(); var normalInput = s.<Integer>root();
            var cancelAggregate = s.own(CompletableFuture.allOf(cancelledInput, normalInput));
            check(cancelledInput.cancel(false) && !cancelAggregate.isDone(), "aggregate waits after cancellation");
            check(normalInput.complete(67), "settle other input");
            check(expect(ExecutionException.class, () -> s.get(cancelAggregate)).getCause() instanceof CancellationException
                    && !cancelAggregate.isCancelled(), "aggregate exceptional rather than direct cancellation");
            cancelled(s, cancelledInput); success(normalInput, 67);
            var n1 = s.<Integer>root(); var n2 = s.<Integer>root();
            var allNormal = s.own(CompletableFuture.allOf(n1, n2));
            n1.complete(67); n2.complete(7);
            check(s.get(allNormal) == null && s.get(n1) == 67 && s.get(n2) == 7, "collect original results");
            var q1 = s.<Integer>root(); var q2 = s.<Integer>root();
            var any = s.own(CompletableFuture.anyOf(q1, q2));
            q1.completeExceptionally(x); ee(s, any, x);
            check(!q2.isDone(), "no sibling cancellation"); q2.complete(67); check(s.get(q2) == 67, "sibling result");
            var emptyAll = s.own(CompletableFuture.allOf());
            var emptyAny = s.own(CompletableFuture.anyOf());
            check(s.get(emptyAll) == null, "empty all");
            expect(TimeoutException.class, () -> emptyAny.get(Math.min(s.left(), TimeUnit.MILLISECONDS.toNanos(20)), NS));
            s.active(); running(emptyAny); check(emptyAny.cancel(false), "empty any settlement"); cancelled(s, emptyAny);
            expect(NullPointerException.class, () -> CompletableFuture.allOf((CompletableFuture<?>[]) null));
            expect(NullPointerException.class, () -> CompletableFuture.anyOf((CompletableFuture<?>) null));

            var original = s.<Integer>root();
            var fallback = s.<Integer>root();
            int[] calls = new int[7];
            var recovered = s.own(original.exceptionally(error -> { s.callback(); check(error == x, "recovery cause"); calls[0]++; return 67; }));
            var handled = s.own(original.handle((v, error) -> { s.callback(); check(v == null && error == x, "handle cause"); calls[1]++; return 68; }));
            var observed = s.own(original.whenComplete((v, error) -> { s.callback(); check(error == x, "observe cause"); calls[2]++; throw y; }));
            var compose = s.own(original.exceptionallyCompose(error -> { s.callback(); check(error == x, "compose cause"); calls[3]++; return fallback; }));
            original.completeExceptionally(x);
            check(s.get(recovered) == 67 && s.get(handled) == 68 && !compose.isDone(), "recovery distinct");
            ee(s, observed, x); fallback.complete(69); check(s.get(compose) == 69, "compose recovery");
            var nullSource = s.<Integer>root();
            var nullHandle = s.own(nullSource.handle((v, error) -> { s.callback(); check(v == null && error == null, "normal null"); calls[4]++; return 67; }));
            var nullObserve = s.own(nullSource.whenComplete((v, error) -> { s.callback(); check(v == null && error == null, "observe normal null"); calls[5]++; throw y; }));
            var normalObserve = s.own(nullSource.whenComplete((v, error) -> {
                s.callback(); check(v == null && error == null, "normal null preserved"); calls[6]++;
            }));
            var skipped = s.own(nullSource.exceptionally(error -> { throw new AssertionError("normal recovery ran"); }));
            nullSource.complete(null);
            check(s.get(nullHandle) == 67 && s.get(skipped) == null && s.get(normalObserve) == null, "normal path");
            ee(s, nullObserve, y);
            for (int n : calls) check(n == 1, "actual recovery/observe count");
            s.finish();
        }
        System.out.println("R03 aggregation=true recovery=true");
    }

    // Normal pedagogical release is distinct from abort release.
    private static int continued(Scope s, Body<?> body, CountDownLatch entered, CountDownLatch permission, int[] effect) throws InterruptedException {
        s.controlledActive(body);
        entered.countDown();
        check(s.controlledAwait(body, permission), "permission deadline");
        s.controlledActive(body);
        effect[0] = 67;
        return 67;
    }
    private static int interruptedHold(Scope s, Body<?> body, CountDownLatch entered, CountDownLatch hold,
                                       InterruptedException[] observed) throws InterruptedException {
        entered.countDown();
        // Non-business hold is never opened, including by cleanup. Only a real IE is accepted.
        try {
            check(!hold.await(s.left(), NS), "unexpected hold release");
            throw new AssertionError("hold deadline");
        } catch (InterruptedException e) { s.observedCancellation(body, e); observed[0] = e; throw e; }
    }
    private static void r04() throws Exception {
        try (var s = new Scope()) {
            var entered = new CountDownLatch(1); var permission = s.gate();
            var effect = new int[1]; var body = new Body<Integer>("cancel(false)");
            var task = s.task(body, () -> continued(s, body, entered, permission, effect));
            Thread worker = s.start(task); s.await(entered);
            check(task.cancel(false), "cancel running false"); cancelled(s, task);
            check(!body.exited && permission.getCount() == 1 && worker.isAlive(), "handle not worker");
            s.release(permission); s.joinWorker(worker);
            normal(body, 67); check(effect[0] == 67 && body.actor == worker && task.isCancelled(), "real continued body");
            s.finish();
        }
        try (var s = new Scope()) {
            var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
            var observed = new InterruptedException[1]; var body = new Body<Integer>("cancel(true)");
            var task = s.task(body, () -> interruptedHold(s, body, entered, hold, observed));
            Thread worker = s.start(task); s.await(entered);
            // This running FutureTask belongs to this actual raw actor (not a CF handle).
            s.requestStop(worker);
            check(task.cancel(true), "cancel running true"); cancelled(s, task);
            s.joinWorker(worker); check(observed[0] != null && hold.getCount() == 1 && body.actor == worker, "actual IE");
            failed(body, observed[0]); s.finish();
        }
        try (var s = new Scope()) {
            Executor executor = s.executor();
            var entered = new CountDownLatch(1); var permission = s.gate();
            var effect = new int[1]; var body = new Body<Integer>("CF cancellation");
            var cf = s.own(CompletableFuture.supplyAsync(s.supplier(body, () -> continued(s, body, entered, permission, effect)), executor));
            s.await(entered);
            var dep = s.own(cf.thenApply(v -> { s.callback(); return v + 1; }));
            int[] recovery = {0};
            var recovered = s.own(cf.exceptionally(e -> { s.callback(); check(e instanceof CancellationException, "cancel recovery"); recovery[0]++; return 68; }));
            check(cf.cancel(true), "CF cancelled"); cancelled(s, cf);
            expect(CancellationException.class, () -> s.completedJoin(cf));
            var depError = expect(CompletionException.class, () -> s.completedJoin(dep));
            check(depError.getCause() instanceof CancellationException && !dep.isCancelled(), "dependent exceptional not direct cancel");
            check(s.get(recovered) == 68 && recovery[0] == 1 && !body.exited && permission.getCount() == 1, "fallback not work");
            s.release(permission); s.finish(); s.terminated();
            normal(body, 67); check(effect[0] == 67 && cf.isCancelled(), "CF body actually continued");
        }
        try (var s = new Scope()) {
            var root = s.<Integer>root();
            var dep = s.own(root.thenApply(x -> { s.callback(); return x + 1; }));
            check(dep.cancel(false) && !root.isDone(), "dependent cancellation not upstream");
            check(root.complete(67) && s.get(root) == 67, "owner settles root"); cancelled(s, dep);
            s.finish();
        }
        System.out.println("R04 task-cancel=true cf-body-continued=true");
    }

    private static void r05() throws Exception {
        try (var s = new Scope()) {
            var waiting = s.<Integer>root();
            expect(TimeoutException.class, () -> waiting.get(Math.min(s.left(), TimeUnit.MILLISECONDS.toNanos(20)), NS));
            s.active(); running(waiting); check(waiting.complete(67) && s.get(waiting) == 67, "get timeout did not settle");
            var timed = s.<Integer>root();
            check(timed.orTimeout(20, TimeUnit.MILLISECONDS) == timed, "same orTimeout object");
            Throwable cause = expect(ExecutionException.class, () -> s.get(timed)).getCause();
            check(cause instanceof TimeoutException && !timed.complete(67), "timer wins not outer get");
            failure(timed, cause);
            var fallback = s.<Integer>root();
            check(fallback.completeOnTimeout(67, 20, TimeUnit.MILLISECONDS) == fallback && s.get(fallback) == 67, "same fallback object");
            var early = s.own(CompletableFuture.completedFuture(68));
            check(early.orTimeout(20, TimeUnit.MILLISECONDS) == early && s.get(early) == 68, "early orTimeout");
            var earlyFallback = s.own(CompletableFuture.completedFuture(69));
            check(earlyFallback.completeOnTimeout(67, 20, TimeUnit.MILLISECONDS) == earlyFallback && s.get(earlyFallback) == 69, "early fallback");
            s.finish();
        }
        try (var s = new Scope()) {
            Executor executor = s.executor();
            var entered = new CountDownLatch(1); var permission = s.gate();
            var effect = new int[1]; var body = new Body<Integer>("timed CF body");
            var cf = s.own(CompletableFuture.supplyAsync(s.supplier(body, () -> continued(s, body, entered, permission, effect)), executor));
            s.await(entered);
            var dep = s.own(cf.thenApply(v -> { s.callback(); return v + 1; }));
            check(cf.orTimeout(20, TimeUnit.MILLISECONDS) == cf, "actual supplier same handle");
            Throwable cause = expect(ExecutionException.class, () -> s.get(cf)).getCause();
            check(cause instanceof TimeoutException, "timer exception cause");
            ee(s, dep, cause);
            check(!body.exited && permission.getCount() == 1, "timer not body completion");
            s.release(permission); s.finish(); s.terminated();
            normal(body, 67); check(effect[0] == 67 && cf.exceptionNow() == cause, "actual late body, failed handle");
        }
        System.out.println("R05 timeout=true fallback=67 body-continued=true");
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
            var body = new Body<Integer>("completed worker");
            var task = s.task(body, () -> 67);
            Thread worker = s.start(task);
            check(s.get(task) == 67, "actual result"); s.joinWorker(worker); normal(body, 67);
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(task));
            check(!Thread.currentThread().isInterrupted(), "pending completed task");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.joinWorker(worker));
            check(!Thread.currentThread().isInterrupted(), "pending terminated join");
            s.finish(); s.terminated();
        }
    }
    private static void h03() throws Exception {
        var s = new Scope();
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var observed = new InterruptedException[1]; var body = new Body<Integer>("live cleanup");
        try {
            try (s) {
                var task = s.task(body, () -> interruptedHold(s, body, entered, hold, observed));
                Thread worker = s.start(task); s.await(entered);
                check(worker.isAlive() && !body.exited, "live participant");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "cleanup restored flag and failed");
            s.terminated(); check(observed[0] != null && hold.getCount() == 1, "actual IE");
            failed(body, observed[0]);
        } finally { Thread.interrupted(); }
    }
    private static void h04() throws Exception {
        var s = new Scope(true);
        try {
            try (s) {
                var body = new Body<Integer>("late flag worker");
                var task = s.task(body, () -> 67);
                s.start(task); check(s.get(task) == 67, "actual result");
                s.finish(); normal(body, 67);
            }
            throw new AssertionError("masked late flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "late restored flag");
            s.terminated();
        } finally { Thread.interrupted(); }
    }
    private static void h05() throws Exception {
        visibleRawFailure();
        visibleSupplierFailure(false, false);
        visibleSupplierFailure(true, false);
        visibleSupplierFailure(false, true);
        visibleSupplierFailure(true, true);
        visibleCompletionException(false);
        visibleCompletionException(true);
        hiddenSupplierFailure();
    }
    private static void visibleRawFailure() throws Exception {
        var s = new Scope();
        var sentinel = new IllegalArgumentException("actual raw failure");
        var body = new Body<Integer>("visible raw failure");
        ExecutionException[] delivered = new ExecutionException[1];
        Thread[] worker = new Thread[1];
        try (s) {
            var task = s.task(body, () -> { throw sentinel; });
            worker[0] = s.start(task);
            try { s.get(task); }
            catch (ExecutionException e) { delivered[0] = e; throw e; }
            throw new AssertionError("raw failure not delivered");
        } catch (ExecutionException e) {
            check(e == delivered[0] && e.getCause() == sentinel && e.getSuppressed().length == 0,
                    "raw primary delivered exactly once");
            s.terminated(); failed(body, sentinel);
            check(body.actor == worker[0] && worker[0].getState() == Thread.State.TERMINATED,
                    "actual raw worker terminated");
        }
    }
    private static void visibleSupplierFailure(boolean join, boolean checked) throws Exception {
        var s = new Scope();
        Exception sentinel = checked ? new Exception("actual checked supplier failure")
                : new IllegalArgumentException("actual runtime supplier failure");
        var body = new Body<Integer>("visible supplier failure");
        Throwable[] delivered = new Throwable[1];
        try (s) {
            Executor executor = s.executor();
            var cf = s.own(CompletableFuture.supplyAsync(s.supplier(body, () -> { throw sentinel; }), executor));
            if (join) s.finish(); // actual worker terminated; join is known-completed
            try {
                if (join) s.completedJoin(cf); else s.get(cf);
            } catch (ExecutionException | CompletionException e) {
                delivered[0] = e;
                throw e;
            }
            throw new AssertionError("supplier failure not delivered");
        } catch (ExecutionException | CompletionException e) {
            check(e == delivered[0] && (join ? e instanceof CompletionException : e instanceof ExecutionException)
                    && e.getCause() == sentinel && e.getSuppressed().length == 0,
                    "supplier primary delivered exactly once");
            s.terminated(); failed(body, sentinel);
            check(s.workers().size() == 1 && body.actor == s.workers().getFirst()
                    && body.actor.getState() == Thread.State.TERMINATED, "actual supplier worker terminated");
        }
    }
    private static void visibleCompletionException(boolean join) throws Exception {
        var s = new Scope();
        var nested = new IllegalArgumentException("nested cause");
        var sentinel = new CompletionException(nested);
        var body = new Body<Integer>("body throws CompletionException");
        Throwable[] delivered = new Throwable[1];
        try (s) {
            var cf = s.own(CompletableFuture.supplyAsync(
                    s.supplier(body, () -> { throw sentinel; }), s.executor()));
            if (join) s.finish();
            try {
                if (join) s.completedJoin(cf); else s.get(cf);
            } catch (ExecutionException | CompletionException e) {
                delivered[0] = e;
                throw e;
            }
            throw new AssertionError("body CompletionException not delivered");
        } catch (ExecutionException | CompletionException e) {
            check(e == delivered[0] && (join ? e == sentinel : e instanceof ExecutionException)
                    && e.getCause() == nested && e.getSuppressed().length == 0,
                    "actual CompletionException delivered without duplicate");
            s.terminated(); failed(body, sentinel);
            check(s.workers().size() == 1 && body.actor == s.workers().getFirst()
                    && body.actor.getState() == Thread.State.TERMINATED, "actual wrapper worker terminated");
        }
    }
    private static void hiddenSupplierFailure() throws Exception {
        var s = new Scope();
        var primary = new IllegalStateException("controller primary");
        var sentinel = new IllegalArgumentException("actual hidden supplier failure");
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var body = new Body<Integer>("hidden error");
        try {
            try (s) {
                Executor executor = s.executor();
                var cf = s.own(CompletableFuture.supplyAsync(s.supplier(body, () -> {
                    entered.countDown();
                    try {
                        check(!hold.await(s.left(), NS), "unexpected hold release");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException e) {
                        check(s.aborted, "actual interrupt after abort");
                        throw sentinel;
                    }
                }), executor));
                s.await(entered); check(cf.cancel(false) && !body.exited, "hidden handle before actual failure");
                throw primary;
            }
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == sentinel && e.getSuppressed()[0].getSuppressed().length == 0,
                    "primary and independent failure exactly once");
            s.terminated(); failed(body, sentinel); check(hold.getCount() == 1, "non-business hold");
            check(s.handles.getFirst().isCancelled(), "hidden failure not handle result");
        }
    }
    private static void h06() throws Exception {
        var s = new Scope();
        var entered = new CountDownLatch(1); var hold = new CountDownLatch(1);
        var permission = s.gate();
        var permissionIntent = new CountDownLatch(1);
        boolean[] abortObserved = {false}, businessAttempt = {false};
        var staged = new Body<Void>("permission participant");
        var observed = new InterruptedException[1]; var body = new Body<Integer>("live task");
        var unused = new Body<Integer>("never-started raw FutureTask");
        var root = s.<Integer>root();
        var dep = s.own(root.thenApply(v -> { s.callback(); throw new AssertionError("business callback on abort"); }));
        var never = s.task(unused, () -> 67);
        try (s) {
            var waiting = s.task(staged, () -> {
                permissionIntent.countDown();
                try {
                    check(s.controlledAwait(staged, permission), "permission deadline");
                } catch (InterruptedException e) {
                    check(s.aborted, "permission interrupted before abort");
                    abortObserved[0] = true;
                    throw e;
                }
                if (!s.aborted) {
                    businessAttempt[0] = true;
                    throw new AssertionError("unexpected normal permission");
                }
                abortObserved[0] = true;
                // Cancellation policy exit, not a successful business task.
                return null;
            });
            s.start(waiting); s.await(permissionIntent);
            var live = s.task(body, () -> interruptedHold(s, body, entered, hold, observed));
            Thread worker = s.start(live); s.await(entered);
            check(worker.isAlive() && !body.exited && !root.isDone() && !dep.isDone() && !never.isDone(), "actual pending topology");
            check(permission.getCount() == 1, "no normal permission");
        }
        s.terminated();
        check(s.aborted && permission.getCount() == 0 && hold.getCount() == 1 && observed[0] != null, "abort before release, actual IE");
        failed(body, observed[0]); noRun(unused);
        check(staged.entries == 1 && staged.exited && abortObserved[0] && !businessAttempt[0],
                "actual permission participant observed abort, no business action");
        check(root.isCancelled() && dep.isCancelled() && never.isCancelled(), "manual/derived/raw settlement");
    }

    // Actual raw FutureTask and CF supplier. A cancelled handle cannot reveal
    // a later failure of its body. The deliberately closed hold has one owned
    // teardown request source; the earlier self-interrupt uses a separate wait.
    private static void causalCancellation(boolean supplier, int mode) throws Exception {
        var s = new Scope();
        var primary = new IllegalStateException("causal control primary");
        var body = new Body<Integer>("causal control");
        var entered = new CountDownLatch(1);
        var hold = new CountDownLatch(1);
        var actual = new InterruptedException[1];
        var cleanup = new InterruptedException[1];
        boolean[] finallyRan = {false};
        Future<?>[] handle = new Future<?>[1];
        try (s) {
            Callable<Integer> work = () -> {
                try {
                    if (mode == 1) {
                        Thread.currentThread().interrupt();
                        try {
                            hold.await(s.left(), NS);
                            throw new AssertionError("earlier interruption missing");
                        } catch (InterruptedException e) {
                            actual[0] = e;
                            s.independentInterrupt(body, e);
                        }
                    }
                    entered.countDown();
                    try {
                        boolean opened = mode == 2 ? hold.await(s.left(), NS)
                                : s.controlledAwait(body, hold);
                        check(!opened, "unexpected hold release");
                        throw new AssertionError("hold deadline");
                    } catch (InterruptedException e) {
                        cleanup[0] = e;
                        if (mode != 1) actual[0] = e;
                        // Multiple owned interrupts can reassert the flag after
                        // this actual wait threw. No subsequent business work.
                        Thread.interrupted();
                        throw actual[0];
                    }
                } finally { finallyRan[0] = true; }
            };
            if (supplier) {
                handle[0] = s.own(CompletableFuture.supplyAsync(s.supplier(body, work), s.executor()));
            } else {
                var task = s.task(body, work);
                handle[0] = task;
                s.start(task);
            }
            s.await(entered);
            check(handle[0].cancel(false) && !body.exited, "hidden body before teardown");
            throw primary;
        } catch (IllegalStateException e) {
            check(e == primary, "same primary");
            s.terminated(); failed(body, actual[0]);
            check(actual[0] != null && cleanup[0] != null && finallyRan[0]
                    && body.stopRequested && body.actor.getState() == Thread.State.TERMINATED
                    && handle[0].isCancelled() && hold.getCount() == 1, "actual causal control termination");
            Throwable[] suppressed = e.getSuppressed();
            if (mode == 0) {
                check(body.expectedCancellation == actual[0] && suppressed.length == 0,
                        "known cancellation is not an independent failure");
            } else {
                check(body.expectedCancellation != actual[0] && suppressed.length == 1
                        && suppressed[0].getCause() == actual[0]
                        && suppressed[0].getSuppressed().length == 0
                        && suppressed[0].getMessage().equals(mode == 1
                                ? "independent interruption" : "interruption attribution unknown"),
                        "earlier independent or unknown interruption retained exactly once");
                if (mode == 1) check(actual[0] != cleanup[0] && body.expectedCancellation == cleanup[0],
                        "distinct earlier and teardown exceptions");
            }
            check(!Thread.currentThread().isInterrupted(), "controller flag clear");
        }
    }

    private static void isolated(Action action) throws Exception {
        try (var s = new Scope()) {
            var body = new Body<Void>("isolated controller");
            var task = s.task(body, () -> { action.run(); return null; });
            s.start(task); check(s.get(task) == null, "isolated control result");
            s.finish(); normal(body, null);
        }
    }
    public static void main(String[] args) throws Exception {
        r01(); r02(); r03(); r04(); r05();
        isolated(FutureProbe::h01); isolated(FutureProbe::h02); isolated(FutureProbe::h03);
        isolated(FutureProbe::h04); isolated(FutureProbe::h05); isolated(FutureProbe::h06);
        for (boolean supplier : new boolean[]{false, true})
            for (int mode = 0; mode < 3; mode++) causalCancellation(supplier, mode);
        pending();
    }
}
