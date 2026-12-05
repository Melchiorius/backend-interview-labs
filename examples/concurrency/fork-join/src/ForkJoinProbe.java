// Theory: knowledge/03-concurrency/fork-join.md
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;

public class ForkJoinProbe {
    private static final TimeUnit NS = TimeUnit.NANOSECONDS;
    private static final int[] INPUT = {67, 7, 9, 3, 1};
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void pending() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }
    @FunctionalInterface interface Action { void run() throws Exception; }
    private static <E extends Throwable> E expect(Class<E> type, Action action) throws Exception {
        try { action.run(); }
        catch (Throwable e) { if (type.isInstance(e)) return type.cast(e); throw e; }
        throw new AssertionError("expected " + type.getSimpleName());
    }
    public static final class Sentinel extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public Sentinel(String token) { super(token); }
        public Sentinel(Throwable cause) { super(cause); }
    }
    private static final class Abort extends CancellationException {
        private static final long serialVersionUID = 1L;
    }
    private static final class Body<T> {
        final Scope scope;
        final Callable<T> work;
        Throwable expectedCancellation;
        InterruptedException independentInterrupt;
        final CountDownLatch exited = new CountDownLatch(1);
        final AtomicInteger entries = new AtomicInteger();
        volatile Thread actor;
        volatile Throwable failure;
        volatile boolean normal;
        volatile boolean admitted;
        T value;
        Body(Scope scope, Callable<T> work) {
            this.scope = scope; this.work = work;
        }
        T run() {
            actor = Thread.currentThread();
            Body<?> previous = scope.current.get();
            scope.current.set(this);
            try {
                check(entries.incrementAndGet() == 1, "duplicate actual body");
                scope.actor();
                scope.work();
                value = work.call();
                normal = true;
                return value;
            } catch (Exception | Error e) {
                failure = e;
                if (!(e instanceof Abort) && e != expectedCancellation)
                    scope.record(this, e);
                if (e instanceof RuntimeException runtime) throw runtime;
                if (e instanceof Error error) throw error;
                throw new CompletionException(e);
            } finally {
                if (previous == null) scope.current.remove(); else scope.current.set(previous);
                exited.countDown();
            }
        }
    }
    private static final class Job<T> extends RecursiveTask<T> {
        private static final long serialVersionUID = 1L;
        // In-process fixture state is not a serialized task payload.
        final transient Body<T> body;
        Job(Body<T> body) { this.body = body; }
        @Override protected T compute() { return body.run(); }
    }
    private static final class Act extends RecursiveAction {
        private static final long serialVersionUID = 1L;
        final transient Body<Void> body;
        Act(Body<Void> body) { this.body = body; }
        @Override protected void compute() { body.run(); }
    }
    private static final class Scope implements AutoCloseable {
        final long start = System.nanoTime();
        final ForkJoinPool pool;
        final List<ForkJoinWorkerThread> workers = new ArrayList<>();
        final IdentityHashMap<ForkJoinTask<?>, Body<?>> handles = new IdentityHashMap<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        final IdentityHashMap<Body<?>, Throwable> actual = new IdentityHashMap<>();
        final IdentityHashMap<Throwable, String> labels = new IdentityHashMap<>();
        final ThreadLocal<Body<?>> current = new ThreadLocal<>();
        final Set<Thread> stopActors = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<ForkJoinTask<?>> cancelledByClose = Collections.newSetFromMap(new IdentityHashMap<>());
        final IdentityHashMap<Throwable, Throwable> joinOrigins = new IdentityHashMap<>();
        final Set<Throwable> observed = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Throwable> uncaught = Collections.newSetFromMap(new IdentityHashMap<>());
        final boolean late;
        volatile boolean aborted;
        boolean shutdownEmpty;
        Scope() { this(2, false, false); }
        Scope(int parallelism, boolean async, boolean late) {
            this.late = late;
            pool = new ForkJoinPool(parallelism, p -> {
                ForkJoinWorkerThread t = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
                synchronized (workers) { workers.add(t); }
                return t;
            }, (thread, error) -> { synchronized (this) { uncaught.add(error); } }, async);
        }
        long left() {
            long n = TimeUnit.SECONDS.toNanos(8) - (System.nanoTime() - start);
            check(n > 0, "work deadline");
            return n;
        }
        void active() throws InterruptedException { pending(); work(); }
        void work() { if (aborted) throw new Abort(); left(); }
        List<ForkJoinWorkerThread> workers() {
            synchronized (workers) { return List.copyOf(workers); }
        }
        void actor() {
            check(Thread.currentThread() instanceof ForkJoinWorkerThread t
                    && t.getPool() == pool && ForkJoinTask.getPool() == pool
                    && workers().stream().anyMatch(w -> w == t), "actual owned actor");
        }
        synchronized void record(Body<?> body, Throwable e) {
            actual.putIfAbsent(body, e);
            labels.putIfAbsent(e, e instanceof InterruptedException
                    ? (e == body.independentInterrupt ? "independent interruption" : "interruption attribution unknown")
                    : "unexpected actual body failure");
        }
        // Cleanup can report a failed join while a late actor still records an error.
        synchronized String failureLabel(Throwable error) {
            return labels.getOrDefault(error, "unexpected actual body failure");
        }
        synchronized void requestStop(Thread actor) { stopActors.add(actor); }
        synchronized boolean requested(Body<?> body) { return stopActors.contains(body.actor); }
        Body<?> currentBody() {
            Body<?> body = current.get();
            check(body != null && body.actor == Thread.currentThread(), "actual nested body context");
            return body;
        }
        // Only explicit operations in closed fixtures, with actual owned actor
        // request provenance; never tag arbitrary exceptions in Body.run.
        void observedCancellation(InterruptedException error) {
            Body<?> body = currentBody();
            if (requested(body)) body.expectedCancellation = error;
        }
        boolean controlledAwait(CountDownLatch gate) throws InterruptedException {
            try { return gate.await(left(), NS); }
            catch (InterruptedException error) { observedCancellation(error); throw error; }
        }
        void independentInterrupt(InterruptedException error) {
            Body<?> body = currentBody();
            check(!requested(body), "independent origin before owned request");
            body.independentInterrupt = error;
        }
        synchronized void cancelForClose(ForkJoinTask<?> task) {
            // cancel(true) is not a request to interrupt a ForkJoin worker.
            if (!task.isDone() && task.cancel(true)) cancelledByClose.add(task);
        }
        // Only a known task's recorded body error is eligible. FJT may reconstruct
        // its exception for an observer; checked adapter adds at most one wrapper.
        private static boolean matches(Throwable cause, Throwable original) {
            if (cause == null || original == null) return false;
            if (cause == original || cause.getCause() == original) return true;
            return cause.getCause() != null && cause.getCause().getCause() == original;
        }
        private Throwable canonical(Throwable failure) {
            return joinOrigins.getOrDefault(failure, failure);
        }
        synchronized void delivered(ForkJoinTask<?> task, Throwable cause) {
            Throwable original = actual.get(handles.get(task));
            if (matches(cause, original)) observed.add(canonical(original));
        }
        // A worker's failed child join is not controller delivery. Remember the
        // association so propagating the same failure through a parent does not
        // turn it into a second independent actual error.
        Object workerJoin(ForkJoinTask<?> child) {
            actor();
            try { return child.join(); }
            catch (RuntimeException | Error e) {
                synchronized (this) {
                    Throwable original = actual.get(handles.get(child));
                    if (e instanceof CancellationException && child.isCancelled()
                            && cancelledByClose.contains(child)) {
                        // Only the actual owned child's cancellation as received
                        // at this join, not arbitrary CE from user work.
                        currentBody().expectedCancellation = e;
                    } else if (!child.isCancelled() && matches(e, original))
                        joinOrigins.put(e, canonical(original));
                }
                throw e;
            }
        }
        synchronized List<Throwable> unreported() {
            Set<Throwable> all = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Throwable e : actual.values()) all.add(canonical(e));
            for (Throwable e : uncaught) all.add(canonical(e));
            all.removeAll(observed);
            return List.copyOf(all);
        }
        <T> Job<T> task(Callable<T> work) {
            var body = new Body<T>(this, work);
            var task = new Job<>(body); handles.put(task, body); return task;
        }
        Act action(Callable<Void> work) {
            var body = new Body<Void>(this, work);
            var task = new Act(body); handles.put(task, body); return task;
        }
        void submit(ForkJoinTask<?> task) throws InterruptedException {
            active(); check(handles.containsKey(task), "registered submission");
            pool.execute(task); handles.get(task).admitted = true;
        }
        void fork(ForkJoinTask<?> task) {
            work(); actor(); check(handles.containsKey(task), "registered fork");
            task.fork(); handles.get(task).admitted = true;
        }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1); permissions.add(gate); return gate;
        }
        void await(CountDownLatch latch) throws InterruptedException {
            active(); check(latch.await(left(), NS), "checkpoint deadline"); active();
        }
        void release(CountDownLatch gate) throws InterruptedException { active(); gate.countDown(); }
        <T> T get(ForkJoinTask<T> task) throws Exception {
            active();
            T result;
            try { result = task.get(left(), NS); }
            catch (ExecutionException | CancellationException | TimeoutException e) {
                if (e instanceof ExecutionException) delivered(task, e.getCause());
                try { active(); }
                catch (InterruptedException | RuntimeException | Error priority) {
                    priority.addSuppressed(e); throw priority;
                }
                throw e;
            }
            active(); return result;
        }
        <T> T result(ForkJoinTask<T> task) throws Exception {
            await(handles.get(task).exited); return get(task);
        }
        <T> T completedJoin(ForkJoinTask<T> task) throws InterruptedException {
            active(); check(task.isDone(), "known-completed join only");
            T result;
            try { result = task.join(); }
            catch (RuntimeException | Error e) {
                if (!task.isCancelled()) delivered(task, e);
                try { active(); }
                catch (InterruptedException | RuntimeException | Error priority) {
                    priority.addSuppressed(e); throw priority;
                }
                throw e;
            }
            active(); return result;
        }
        void joinWorker(Thread t) throws InterruptedException {
            active(); check(t.getState() != Thread.State.NEW, "NEW not terminated");
            check(t.join(Duration.ofNanos(left())), "actual join deadline");
            active(); check(t.getState() == Thread.State.TERMINATED, "worker terminal");
        }
        void finish() throws InterruptedException {
            active(); pool.shutdown();
            check(pool.awaitTermination(left(), NS), "pool deadline"); active();
            for (Thread t : workers()) if (t.getState() != Thread.State.NEW) joinWorker(t);
            terminated(); active();
        }
        void terminated() {
            check(pool.isTerminated(), "pool terminated");
            for (Thread t : workers()) check(!t.isAlive() &&
                    (t.getState() == Thread.State.NEW || t.getState() == Thread.State.TERMINATED),
                    "started worker terminated, NEW distinct");
            for (var entry : handles.entrySet()) {
                check(entry.getKey().isDone(), "settled registered handle");
                Body<?> b = entry.getValue();
                if (b.entries.get() != 0)
                    check(b.entries.get() == 1 && b.exited.getCount() == 0
                            && b.actor.getState() == Thread.State.TERMINATED, "actual body/actor exited");
            }
        }
        static long cleanupLeft(long start) {
            return TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
        }
        static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            if (first != next) first.addSuppressed(next);
            return first;
        }
        @Override public void close() {
            long cleanup = System.nanoTime();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            aborted = true;
            try {
                for (ForkJoinTask<?> task : handles.keySet()) {
                    try { cancelForClose(task); }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("settlement", e)); }
                }
                try {
                    for (Thread t : workers()) requestStop(t);
                    shutdownEmpty = pool.shutdownNow().isEmpty();
                    check(shutdownEmpty, "FJP shutdownNow always empty");
                } catch (RuntimeException | Error e) { error = append(error, new AssertionError("shutdown", e)); }
                for (Thread t : workers()) {
                    try { if (t.isAlive()) { requestStop(t); t.interrupt(); } }
                    catch (RuntimeException | Error e) { error = append(error, new AssertionError("interrupt", e)); }
                }
                for (CountDownLatch gate : permissions) gate.countDown();
                while (!pool.isTerminated()) {
                    long n = cleanupLeft(cleanup); if (n <= 0) break;
                    try { pool.awaitTermination(n, NS); }
                    catch (InterruptedException e) { interrupted = true; }
                    catch (RuntimeException | Error e) {
                        error = append(error, new AssertionError("pool wait", e)); break;
                    }
                }
                if (!pool.isTerminated()) error = append(error, new AssertionError("pool not terminated"));
                for (Thread t : workers()) {
                    if (t.getState() == Thread.State.NEW) continue;
                    while (t.isAlive()) {
                        long n = cleanupLeft(cleanup); if (n <= 0) break;
                        try { t.join(Duration.ofNanos(n)); }
                        catch (InterruptedException e) { interrupted = true; }
                        catch (RuntimeException | Error e) {
                            error = append(error, new AssertionError("worker wait", e)); break;
                        }
                    }
                    if (t.getState() != Thread.State.TERMINATED)
                        error = append(error, new AssertionError("worker not terminated"));
                }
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
    private static void normal(Body<?> b, Object value) {
        check(b.entries.get() == 1 && b.exited.getCount() == 0 && b.normal
                && b.failure == null && Objects.equals(b.value, value), "actual normal body");
    }
    private static void failed(Body<?> b, Throwable cause) {
        check(b.entries.get() == 1 && b.exited.getCount() == 0 && !b.normal && b.failure == cause,
                "actual failing body");
    }
    private static void never(Body<?> b) {
        check(b.entries.get() == 0 && b.actor == null && b.exited.getCount() == 1 && !b.normal
                && b.failure == null && !b.admitted, "never admitted/run");
    }
    private static void cancelled(Scope s, ForkJoinTask<?> t) throws Exception {
        check(t.isDone() && t.isCancelled() && t.isCompletedAbnormally()
                && !t.isCompletedNormally(), "cancel state");
        expect(CancellationException.class, () -> s.get(t));
    }
    private static boolean origin(Throwable observer, Throwable sentinel) {
        return observer == sentinel || (observer != null && observer.getCause() == sentinel);
    }
    // Nodes on the direct right path are computations, not invented Future handles.
    private static final class Node {
        final Graph graph;
        final int lo, hi;
        final Node left, right;
        final ForkJoinTask<?> handle;
        final AtomicInteger entries = new AtomicInteger();
        Thread actor;
        Node(Graph graph, int lo, int hi, boolean ownedHandle) {
            this.graph = graph; this.lo = lo; this.hi = hi;
            if (hi - lo > 2) {
                int mid = lo + (hi - lo) / 2;
                left = new Node(graph, lo, mid, true);
                right = new Node(graph, mid, hi, false);
            } else { left = null; right = null; }
            if (!ownedHandle) handle = null;
            else if (graph.action) handle = graph.s.action(() -> { calculate(); return null; });
            else handle = graph.s.task(this::calculate);
        }
        long calculate() {
            graph.s.work(); graph.s.actor();
            actor = Thread.currentThread(); check(entries.incrementAndGet() == 1, "node entered once");
            if (left == null) {
                long sum = 0;
                for (int i = lo; i < hi; i++) {
                    graph.s.work();
                    check(graph.visits.incrementAndGet(i) == 1, "leaf visit once");
                    sum += graph.input[i];
                    if (graph.action) graph.output[i] = graph.input[i] + 1;
                }
                return sum;
            }
            graph.s.fork(left.handle);
            long r = right.calculate();
            Object l = graph.s.workerJoin(left.handle); // finite acyclic worker dependency only
            graph.s.work();
            return graph.action ? 0 : (Long) l + r;
        }
        void verify(int expectedLo, int expectedHi) {
            check(lo == expectedLo && hi == expectedHi && entries.get() == 1
                    && actor instanceof ForkJoinWorkerThread t && t.getPool() == graph.s.pool, "actual node range/actor");
            if (handle != null) {
                Body<?> b = graph.s.handles.get(handle);
                check(b.admitted && b.actor == actor && handle.isCompletedNormally(), "actual handle identity/outcome");
                if (graph.action) normal(b, null);
                else normal(b, Arrays.stream(graph.input, lo, hi).asLongStream().sum());
            }
            if (left != null) {
                int mid = lo + (hi - lo) / 2;
                check(left.handle != null && right.handle == null && right.actor == actor, "direct right not handle");
                left.verify(lo, mid); right.verify(mid, hi);
            } else check(hi - lo <= 2, "leaf threshold");
        }
    }
    private static final class Graph {
        final Scope s;
        final int[] input, output;
        final AtomicIntegerArray visits;
        final boolean action;
        final Node root;
        Graph(Scope s, int[] input, boolean action) {
            this.s = s; this.input = input; this.action = action;
            output = new int[input.length]; visits = new AtomicIntegerArray(input.length);
            root = new Node(this, 0, input.length, true);
        }
        void verify() throws Exception {
            s.submit(root.handle);
            Object result = s.result(root.handle);
            long oracle = Arrays.stream(input).asLongStream().sum();
            check(action ? result == null : Objects.equals(result, oracle), "sequential oracle");
            root.verify(0, input.length);
            for (int i = 0; i < input.length; i++) {
                check(visits.get(i) == 1, "complete disjoint leaf coverage");
                if (action) check(output[i] == input[i] + 1, "action result");
            }
        }
    }
    private static void r01() throws Exception {
        try (var s = new Scope()) {
            check(s.pool.getParallelism() == 2 && !s.pool.getAsyncMode(), "configuration not schedule");
            check(Arrays.stream(INPUT).sum() == 87, "oracle87");
            // Prebuild all graphs/handles before any submission.
            var graphs = new ArrayList<Graph>();
            for (int[] input : List.of(INPUT, new int[0], new int[]{67}))
                for (boolean action : new boolean[]{false, true}) graphs.add(new Graph(s, input, action));
            for (Graph g : graphs) g.verify();
            s.finish();
        }
        try (var s = new Scope(1, true, false)) {
            check(s.pool.getAsyncMode() && s.pool.getParallelism() == 1, "async configuration");
            s.finish();
        }
        expect(IllegalArgumentException.class, () -> new ForkJoinPool(0));
        System.out.println("R01 sum=87 action=true coverage=true");
    }
    private static void r02() throws Exception {
        try (var s = new Scope()) {
            var sentinel = new Sentinel("R02 original");
            var task = s.<Integer>task(() -> { throw sentinel; });
            s.submit(task); s.await(task.body.exited);
            var ee = expect(ExecutionException.class, () -> s.get(task));
            var je = expect(Sentinel.class, () -> s.completedJoin(task));
            check(origin(ee.getCause(), sentinel) && origin(je, sentinel)
                    && origin(task.getException(), sentinel), "actual associated failure");
            check(task.isDone() && task.isCompletedAbnormally() && !task.isCancelled()
                    && !task.isCompletedNormally(), "failed state");
            s.finish(); failed(task.body, sentinel);
        }
        try (var s = new Scope()) {
            var entered = new CountDownLatch(1); var permission = s.gate();
            var effect = new int[1];
            var live = s.task(() -> {
                entered.countDown();
                check(s.controlledAwait(permission), "permission deadline");
                s.work(); check(!Thread.currentThread().isInterrupted(), "cancel did not interrupt body");
                effect[0] = 67; return 67;
            });
            var unused = s.task(() -> 7);
            check(unused.cancel(true), "before start cancel"); cancelled(s, unused);
            s.submit(live); s.await(entered);
            check(live.cancel(true), "cancel running"); cancelled(s, live);
            check(live.body.exited.getCount() == 1 && permission.getCount() == 1, "actual body still held");
            s.release(permission); s.await(live.body.exited);
            s.finish(); normal(live.body, 67); never(unused.body);
            check(effect[0] == 67 && live.isCancelled(), "continued body not handle result");
        }
        var s = new Scope();
        try (s) {
            var t = s.task(() -> 67);
            var rejected = s.task(() -> 7);
            s.submit(t); check(s.result(t) == 67, "normal result");
            s.pool.shutdown();
            expect(RejectedExecutionException.class, () -> s.submit(rejected));
            check(rejected.cancel(false), "settle rejected handle");
            s.finish(); normal(t.body, 67); never(rejected.body);
        }
        check(s.shutdownEmpty, "empty shutdownNow result"); s.terminated();
        System.out.println("R02 failure=true cancel=true shutdown-empty=true");
    }
    private static final class ItemBlocker implements ForkJoinPool.ManagedBlocker {
        final Scope scope;
        final BlockingQueue<Integer> queue;
        final CountDownLatch firstFalse = new CountDownLatch(1);
        Integer item;
        int falseChecks, blockCalls, acquisitions;
        ItemBlocker(Scope scope, BlockingQueue<Integer> queue) { this.scope = scope; this.queue = queue; }
        private boolean cache(Integer v) {
            if (v == null) return false;
            item = v; acquisitions++; return true;
        }
        @Override public boolean isReleasable() {
            scope.work();
            if (item != null || cache(queue.poll())) return true;
            falseChecks++; firstFalse.countDown(); return false;
        }
        @Override public boolean block() throws InterruptedException {
            scope.work(); blockCalls++;
            if (item != null) return true;
            try { check(cache(queue.poll(scope.left(), NS)), "managed poll deadline"); }
            catch (InterruptedException error) { scope.observedCancellation(error); throw error; }
            return true;
        }
        int obtain() throws InterruptedException {
            ForkJoinPool.managedBlock(this);
            check(isReleasable() && isReleasable() && acquisitions == 1, "cached item");
            return item;
        }
    }
    private static void r03() throws Exception {
        try (var s = new Scope()) {
            var q = new ArrayBlockingQueue<Integer>(2);
            var b = new ItemBlocker(s, q);
            var task = s.task(b::obtain);
            check(q.isEmpty(), "empty before actual check");
            s.submit(task); s.await(b.firstFalse);
            check(q.offer(67), "actual item offered");
            check(s.result(task) == 67, "managed result"); s.finish();
            normal(task.body, 67);
            check(b.falseChecks > 0 && b.acquisitions == 1 && q.isEmpty(), "false before ready and one acquisition");
        }
        try (var s = new Scope()) {
            var q = new ArrayBlockingQueue<Integer>(2);
            check(q.offer(67) && q.offer(7), "ready items");
            var b = new ItemBlocker(s, q);
            var task = s.task(b::obtain);
            s.submit(task); check(s.result(task) == 67, "already ready"); s.finish();
            normal(task.body, 67);
            check(b.blockCalls == 0 && b.falseChecks == 0 && b.acquisitions == 1
                    && Objects.equals(q.poll(), 7) && q.isEmpty(), "ready cached once");
        }
        System.out.println("R03 managed=67 ready=67");
    }
    private static void r04() throws Exception {
        var suffix = Arrays.spliterator(INPUT);
        check(suffix.hasCharacteristics(Spliterator.ORDERED | Spliterator.SIZED | Spliterator.SUBSIZED), "known source");
        long size = suffix.estimateSize();
        var prefix = suffix.trySplit();
        check(prefix != null && prefix.hasCharacteristics(Spliterator.SUBSIZED)
                && prefix.estimateSize() + suffix.estimateSize() == size, "split conservation");
        var parts = new ArrayList<Integer>();
        prefix.forEachRemaining((int v) -> parts.add(v));
        suffix.forEachRemaining((int v) -> parts.add(v));
        check(parts.equals(Arrays.stream(INPUT).boxed().toList()), "ordered prefix/suffix");
        long oracle = Arrays.stream(INPUT).asLongStream().sum();
        var mapped = Arrays.stream(INPUT).map(x -> x + 1).boxed().toList();
        check(oracle == 87 && mapped.equals(List.of(68, 8, 10, 4, 2)), "sequential oracle");
        try (var s = new Scope()) {
            var driver = s.task(() -> {
                check(Arrays.stream(INPUT).parallel().asLongStream().reduce(0L, Long::sum) == oracle, "parallel reduce");
                var list = Arrays.stream(INPUT).parallel().map(x -> x + 1).boxed().collect(
                        ArrayList<Integer>::new, ArrayList::add, ArrayList::addAll);
                check(list.equals(mapped), "private containers and combiner");
                var ordered = new ArrayList<Integer>();
                Arrays.stream(INPUT).parallel().map(x -> x + 1).forEachOrdered(ordered::add);
                check(ordered.equals(mapped), "ordered actions");
                return ordered;
            });
            s.submit(driver); var result = s.result(driver); s.finish();
            normal(driver.body, mapped); check(result.equals(mapped), "actual driver result");
        }
        System.out.println("R04 split=true sum=87 ordered=true");
    }
    private static void h01() throws Exception {
        try (var s = new Scope()) {
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.await(new CountDownLatch(0)));
            check(!Thread.currentThread().isInterrupted(), "pending checkpoint");
            var task = s.task(() -> 67);
            s.submit(task); check(s.result(task) == 67, "actual result");
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(task));
            check(!Thread.currentThread().isInterrupted(), "pending get"); s.finish();
        }
    }
    private static void h02() throws Exception {
        try (var s = new Scope()) {
            var task = s.task(() -> 67);
            s.submit(task); check(s.result(task) == 67, "actual result"); s.finish();
            Thread worker = task.body.actor;
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.get(task));
            Thread.currentThread().interrupt();
            expect(InterruptedException.class, () -> s.joinWorker(worker));
            check(!Thread.currentThread().isInterrupted() && s.get(task) == 67, "fast paths and cleared flag");
            s.joinWorker(worker); normal(task.body, 67);
        }
    }
    private static int hold(Scope s, CountDownLatch entered, CountDownLatch closed,
                            InterruptedException[] actual) throws InterruptedException {
        entered.countDown();
        try {
            check(!s.controlledAwait(closed), "nonbusiness hold opened");
            throw new AssertionError("hold deadline");
        } catch (InterruptedException e) { actual[0] = e; throw e; }
    }
    private static void h03() throws Exception {
        var s = new Scope();
        var entered = new CountDownLatch(1); var closed = new CountDownLatch(1);
        var actual = new InterruptedException[1];
        var t = s.task(() -> hold(s, entered, closed, actual));
        try {
            try (s) {
                s.submit(t); s.await(entered);
                check(t.body.exited.getCount() == 1, "actual live body");
                Thread.currentThread().interrupt();
            }
            throw new AssertionError("masked cleanup interrupt");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "cleanup restored flag and failed");
            s.terminated(); check(actual[0] != null && closed.getCount() == 1, "real IE");
            failed(t.body, actual[0]); check(t.isCancelled(), "live handle settled");
        } finally { Thread.interrupted(); }
    }
    private static void h04() throws Exception {
        var s = new Scope(2, false, true);
        try {
            try (s) {
                var t = s.task(() -> 67);
                s.submit(t); check(s.result(t) == 67, "actual result"); s.finish(); normal(t.body, 67);
            }
            throw new AssertionError("masked late flag");
        } catch (AssertionError e) {
            check("controller interrupted during cleanup".equals(e.getMessage()) && e.getSuppressed().length == 0
                    && Thread.currentThread().isInterrupted(), "late restored flag");
            s.terminated();
        } finally { Thread.interrupted(); }
    }
    private static void h05() throws Exception {
        var visible = new Scope();
        var sentinel = new Sentinel("visible");
        var t = visible.<Integer>task(() -> { throw sentinel; });
        ExecutionException[] delivered = new ExecutionException[1];
        try (visible) {
            visible.submit(t); visible.await(t.body.exited);
            try { visible.get(t); }
            catch (ExecutionException e) { delivered[0] = e; throw e; }
            throw new AssertionError("failure not delivered");
        } catch (ExecutionException e) {
            check(e == delivered[0] && origin(e.getCause(), sentinel) && e.getSuppressed().length == 0,
                    "visible actual failure not duplicated");
            visible.terminated(); failed(t.body, sentinel);
        }
        var nested = new Scope();
        var nestedSentinel = new Sentinel("visible child");
        var child = nested.<Integer>task(() -> { throw nestedSentinel; });
        var parent = nested.task(() -> {
            nested.fork(child);
            return (Integer) nested.workerJoin(child);
        });
        try (nested) {
            nested.submit(parent); nested.await(parent.body.exited);
            nested.get(parent);
            throw new AssertionError("child failure not propagated");
        } catch (ExecutionException e) {
            check(e.getCause() instanceof Sentinel && e.getSuppressed().length == 0,
                    "propagated child failure not duplicated");
            nested.terminated(); failed(child.body, nestedSentinel);
            check(parent.body.failure instanceof Sentinel
                    && origin(parent.body.failure, nestedSentinel)
                    && parent.body.exited.getCount() == 0, "actual parent propagation");
        }
        var hidden = new Scope();
        var primary = new IllegalStateException("independent controller");
        var secondary = new Sentinel("hidden");
        var entered = new CountDownLatch(1); var closed = new CountDownLatch(1);
        var h = hidden.<Integer>task(() -> {
            entered.countDown();
            try {
                check(!closed.await(hidden.left(), NS), "hold opened");
                throw new AssertionError("hold deadline");
            } catch (InterruptedException e) {
                check(hidden.aborted, "interrupt after abort"); throw secondary;
            }
        });
        try (hidden) {
            hidden.submit(h); hidden.await(entered);
            check(h.cancel(false) && h.body.exited.getCount() == 1, "hidden body still live");
            cancelled(hidden, h); throw primary;
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 1
                    && e.getSuppressed()[0].getCause() == secondary
                    && e.getSuppressed()[0].getSuppressed().length == 0, "independent actual failure once");
            hidden.terminated(); failed(h.body, secondary);
            check(h.isCancelled() && closed.getCount() == 1, "hidden from handle");
        }
    }
    private static void h06() throws Exception {
        var s = new Scope(1, false, false);
        var entered = new CountDownLatch(1); var permission = s.gate();
        boolean[] abortObserved = {false}, business = {false};
        var live = s.task(() -> {
            entered.countDown();
            try { check(s.controlledAwait(permission), "permission deadline"); }
            catch (InterruptedException e) {
                check(s.aborted, "abort before IE"); abortObserved[0] = true; throw e;
            }
            if (s.aborted) { abortObserved[0] = true; return null; } // abort policy, not business result
            business[0] = true; throw new AssertionError("unexpected normal release");
        });
        var unused = s.task(() -> 67);
        try (s) {
            s.submit(live); s.await(entered);
            check(live.body.exited.getCount() == 1 && !live.isDone() && !unused.isDone()
                    && permission.getCount() == 1, "live and registered pending");
        }
        s.terminated(); never(unused.body);
        check(s.shutdownEmpty && s.aborted && permission.getCount() == 0
                && abortObserved[0] && !business[0] && live.isCancelled() && unused.isCancelled(),
                "abort and explicit settlement independent of empty shutdownNow");
    }
    private static void causalCancellation(int mode) throws Exception {
        var s = new Scope();
        var primary = new IllegalStateException("causal control primary");
        var unrelated = new CancellationException("unassociated body cancellation");
        var entered = new CountDownLatch(1);
        var closed = new CountDownLatch(1);
        var actual = new InterruptedException[1];
        var cleanup = new InterruptedException[1];
        boolean[] finallyRan = {false};
        var task = s.<Integer>task(() -> {
            try {
                if (mode == 1) {
                    Thread.currentThread().interrupt();
                    try {
                        closed.await(s.left(), NS);
                        throw new AssertionError("earlier interruption missing");
                    } catch (InterruptedException error) {
                        actual[0] = error;
                        s.independentInterrupt(error);
                    }
                }
                entered.countDown();
                try {
                    boolean opened = mode == 2 ? closed.await(s.left(), NS)
                            : s.controlledAwait(closed);
                    check(!opened, "unexpected hold release");
                    throw new AssertionError("hold deadline");
                } catch (InterruptedException error) {
                    cleanup[0] = error;
                    if (mode != 1) actual[0] = error;
                    Thread.interrupted();
                    if (mode == 3) throw unrelated;
                    throw actual[0];
                }
            } finally { finallyRan[0] = true; }
        });
        try (s) {
            s.submit(task); s.await(entered);
            check(task.cancel(false) && task.body.exited.getCount() == 1, "hidden body");
            throw primary;
        } catch (IllegalStateException error) {
            check(error == primary, "same primary");
            s.terminated(); failed(task.body, mode == 3 ? unrelated : actual[0]);
            check(finallyRan[0] && actual[0] != null && cleanup[0] != null
                    && s.requested(task.body) && task.isCancelled() && closed.getCount() == 1,
                    "actual body and worker settlement");
            Throwable[] suppressed = error.getSuppressed();
            if (mode == 0) {
                check(task.body.expectedCancellation == actual[0] && suppressed.length == 0,
                        "known cancellation is not an independent failure");
            } else {
                Throwable distinct = mode == 3 ? unrelated : actual[0];
                String label = mode == 1 ? "independent interruption"
                        : mode == 2 ? "interruption attribution unknown" : "unexpected actual body failure";
                check(task.body.expectedCancellation != distinct && suppressed.length == 1
                        && suppressed[0].getCause() == distinct && suppressed[0].getSuppressed().length == 0
                        && suppressed[0].getMessage().equals(label), "distinct or unknown actual failure once");
                if (mode == 1) check(actual[0] != cleanup[0] && task.body.expectedCancellation == cleanup[0],
                        "distinct earlier and teardown exceptions");
            }
            check(!Thread.currentThread().isInterrupted(), "controller flag clear");
        }
    }
    private static void cancelledChildJoin() throws Exception {
        var s = new Scope();
        var primary = new IllegalStateException("join controller primary");
        var entered = new CountDownLatch(1); var joining = new CountDownLatch(1);
        var closed = new CountDownLatch(1);
        var actual = new InterruptedException[1];
        var child = s.task(() -> hold(s, entered, closed, actual));
        var parent = s.task(() -> {
            s.fork(child);
            joining.countDown();
            return (Integer) s.workerJoin(child);
        });
        try (s) {
            s.submit(parent); s.await(joining); s.await(entered);
            check(child.body.exited.getCount() == 1 && parent.body.exited.getCount() == 1,
                    "actual child and parent pending");
            throw primary;
        } catch (IllegalStateException error) {
            check(error == primary && error.getSuppressed().length == 0, "associated child cancellation not duplicate");
            s.terminated(); failed(child.body, actual[0]);
            check(actual[0] != null && child.body.expectedCancellation == actual[0]
                    && child.isCancelled() && parent.isCancelled() && closed.getCount() == 1
                    && parent.body.failure instanceof CancellationException
                    && parent.body.expectedCancellation == parent.body.failure,
                    "actual cancelled child and parent's associated join failure");
        }
    }
    // Isolate deliberate controller interrupts on ordinary (non-FJP) threads.
    private static void isolated(Action action) throws Exception {
        var task = new FutureTask<Void>(() -> { action.run(); return null; });
        var thread = new Thread(task, "isolated-fj-controller");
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
        isolated(ForkJoinProbe::h01); isolated(ForkJoinProbe::h02);
        isolated(ForkJoinProbe::h03); isolated(ForkJoinProbe::h04);
        h05(); h06();
        for (int mode = 0; mode < 4; mode++) causalCancellation(mode);
        cancelledChildJoin(); pending();
    }
}
