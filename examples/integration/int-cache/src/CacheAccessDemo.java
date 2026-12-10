// Theory (repository-root paths):
// knowledge/02-collections/hash-collections.md
// knowledge/01-java-core/equality.md
// knowledge/01-java-core/immutability.md
// knowledge/03-concurrency/monitors.md
// knowledge/03-concurrency/java-memory-model.md
// knowledge/03-concurrency/countdown-latch.md
// knowledge/03-concurrency/failures.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class CacheAccessDemo {
    private static void key(String key) {
        if (Objects.requireNonNull(key, "key").isBlank()) {
            throw new IllegalArgumentException("blank key");
        }
    }

    record CacheEntry(String key, String value) {
        CacheEntry {
            CacheAccessDemo.key(key);
            Objects.requireNonNull(value, "value");
        }
    }

    static final class Cache {
        private final int capacity;
        private final Object guard = new Object();
        private final LinkedHashMap<String, String> entries =
                new LinkedHashMap<>(16, 0.75f, true);

        Cache(int capacity) {
            if (capacity <= 0) throw new IllegalArgumentException("capacity");
            this.capacity = capacity;
        }

        String get(String key) {
            CacheAccessDemo.key(key);
            synchronized (guard) {
                return entries.get(key); // A hit changes recency.
            }
        }

        void put(String key, String value) {
            CacheAccessDemo.key(key);
            Objects.requireNonNull(value, "value");
            synchronized (guard) {
                entries.put(key, value);
                if (entries.size() > capacity) entries.pollFirstEntry();
            }
        }

        List<CacheEntry> snapshot() {
            synchronized (guard) {
                var copy = new ArrayList<CacheEntry>();
                entries.forEach((key, value) -> copy.add(new CacheEntry(key, value)));
                return List.copyOf(copy);
            }
        }
    }

    @FunctionalInterface
    private interface Checked { void run() throws Throwable; }
    @FunctionalInterface
    private interface Body { void run(Scenario scenario) throws Throwable; }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void expect(Class<? extends Throwable> type, Checked action) throws Throwable {
        try { action.run(); }
        catch (Throwable actual) {
            if (actual.getClass() == type) return;
            throw actual;
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }

    private static long remaining(long deadline) {
        long nanos = deadline - System.nanoTime();
        require(nanos > 0, "scenario budget exhausted");
        return nanos;
    }

    private static final class Actor {
        final Thread thread;
        Throwable failure; // Read only after confirmed join.
        boolean started;
        Actor(String name, Checked action) {
            thread = Thread.ofPlatform().daemon(false).name(name).unstarted(() -> {
                try { action.run(); }
                catch (Throwable error) { failure = error; }
            });
        }
    }

    private static final class Scenario {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        final List<Actor> actors = new ArrayList<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        volatile boolean aborted;

        CountDownLatch gate() {
            var gate = new CountDownLatch(1);
            permissions.add(gate);
            return gate;
        }

        void start(String name, Checked action) {
            var actor = new Actor(name, action);
            actors.add(actor);
            actor.thread.start();
            actor.started = true;
        }

        void await(CountDownLatch latch, String event) throws InterruptedException {
            require(latch.await(remaining(deadline), TimeUnit.NANOSECONDS), "missing " + event);
            remaining(deadline);
            require(!aborted, "scenario aborted");
        }

        void joinAll() throws Throwable {
            for (Actor actor : actors) {
                join(actor, deadline);
                if (actor.failure != null) throw actor.failure;
            }
        }

        static void join(Actor actor, long deadline) throws InterruptedException {
            require(actor.thread.join(Duration.ofNanos(remaining(deadline))),
                    "actor not joined: " + actor.thread.getName());
            require(!actor.thread.isAlive(), "actor still alive");
            remaining(deadline);
        }

        static void suppress(Throwable primary, Throwable other) {
            if (primary != other) primary.addSuppressed(other);
        }

        void teardown(Throwable primary) {
            aborted = true;
            long cleanup = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            boolean interrupted = Thread.interrupted() || primary instanceof InterruptedException;
            // Release only permission gates, never a business-success checkpoint.
            for (CountDownLatch gate : permissions) gate.countDown();
            for (Actor actor : actors) {
                if (actor.started && actor.thread.isAlive()) {
                    try { actor.thread.interrupt(); }
                    catch (Throwable error) { suppress(primary, error); }
                }
            }
            for (Actor actor : actors) {
                if (!actor.started) continue;
                try {
                    join(actor, cleanup);
                    if (actor.failure != null) suppress(primary, actor.failure);
                } catch (Throwable error) {
                    suppress(primary, error);
                    if (error instanceof InterruptedException) interrupted = true;
                }
                if (Thread.interrupted()) interrupted = true;
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private static void scenario(Body body) throws Throwable {
        var scenario = new Scenario();
        try { body.run(scenario); }
        catch (Throwable primary) {
            scenario.teardown(primary);
            throw primary;
        }
    }

    private static String describe(List<CacheEntry> entries) {
        return String.join(",", entries.stream().map(e -> e.key() + "=" + e.value()).toList());
    }

    private static String c01() throws Throwable {
        var cache = new Cache(2);
        cache.put("a", "67");
        cache.put("b", "7");
        var initial = cache.snapshot();
        expect(IllegalArgumentException.class, () -> new Cache(0));
        expect(NullPointerException.class, () -> cache.get(null));
        expect(IllegalArgumentException.class, () -> cache.put(" ", "x"));
        expect(NullPointerException.class, () -> cache.put("a", null));
        require(cache.snapshot().equals(initial), "validation mutated metadata");
        var emptyValue = new Cache(1);
        emptyValue.put("x", "");
        require("".equals(emptyValue.get("x")), "empty is a value");

        var saved = new AtomicReference<List<CacheEntry>>();
        scenario(s -> {
            var aObserved = new CountDownLatch(1);
            s.start("access", () -> {
                require("67".equals(cache.get(new String("a"))), "equal key hit");
                require(describe(cache.snapshot()).equals("b=7,a=67"), "hit order");
                cache.put("a", "68");
                var observed = cache.snapshot();
                require(describe(observed).equals("b=7,a=68"), "replacement order/value");
                require(cache.get("missing") == null, "miss");
                require(cache.snapshot().equals(observed), "miss/snapshot changed order");
                saved.set(observed);
                aObserved.countDown();
            });
            s.start("insert", () -> {
                s.await(aObserved, "A snapshot");
                cache.put("c", "9");
                require(cache.get("b") == null, "wrong eviction");
                require(describe(cache.snapshot()).equals("a=68,c=9"), "insertion order");
            });
            s.joinAll();
        });
        var old = saved.get();
        var current = cache.snapshot();
        require(describe(old).equals("b=7,a=68"), "snapshot changed");
        require(describe(current).equals("a=68,c=9"), "final order");
        expect(UnsupportedOperationException.class, () -> old.set(0, new CacheEntry("z", "0")));
        return "C01 PASS old=" + describe(old) + " final=" + describe(current)
                + " equalKey=true miss=true evicted=b immutable=true validation=true joined=true";
    }

    private static boolean allowed(List<CacheEntry> entries) {
        return entries.isEmpty() || entries.equals(List.of(new CacheEntry("a", "67")))
                || entries.equals(List.of(new CacheEntry("b", "7")));
    }

    private static String c02() throws Throwable {
        var cache = new Cache(1);
        var observations = new ArrayList<List<CacheEntry>>();
        var copies = new ArrayList<List<CacheEntry>>();
        scenario(s -> {
            var ready = new CountDownLatch(3);
            var release = s.gate();
            s.start("writer-a", () -> {
                ready.countDown(); s.await(release, "start"); cache.put("a", "67");
            });
            s.start("writer-b", () -> {
                ready.countDown(); s.await(release, "start"); cache.put("b", "7");
            });
            s.start("observer", () -> {
                ready.countDown(); s.await(release, "start");
                for (int i = 0; i < 32; i++) {
                    var observed = cache.snapshot();
                    require(allowed(observed), "invalid capacity-one snapshot");
                    observations.add(observed);
                    copies.add(new ArrayList<>(observed));
                }
            });
            s.await(ready, "all actors ready");
            release.countDown();
            s.joinAll();
        });
        var current = cache.snapshot();
        require(current.size() == 1 && allowed(current), "invalid final entry");
        require(observations.size() == 32 && observations.equals(copies), "snapshot changed");
        return "C02 PASS observations=" + observations.size() + " finalSize=" + current.size()
                + " allowed=true detached=true joined=true";
    }

    public static void main(String[] args) throws Throwable {
        String first = c01();
        String second = c02();
        System.out.println(first);
        System.out.println(second);
    }
}
