// Theory: knowledge/02-collections/hash-collections.md
// Theory: knowledge/02-collections/concurrent.md
// Theory: knowledge/02-collections/contracts.md
// Theory: knowledge/03-concurrency/countdown-latch.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/01-java-core/immutability.md

package edu.labs.cache;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

final class LoadingCacheTest {
    @BeforeAll static void codeSource() {
        System.out.println("LOADING_CACHE_CODESOURCE=" +
                LoadingCache.class.getProtectionDomain().getCodeSource().getLocation());
    }

    private static long remaining(long start, int seconds) {
        long left = TimeUnit.SECONDS.toNanos(seconds) - (System.nanoTime() - start);
        assertTrue(left > 0, "scenario/teardown budget exhausted");
        return left;
    }

    private static void propagate(Throwable failure) throws Exception {
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError(failure);
    }

    private static void join(Thread thread, long start, int seconds) throws InterruptedException {
        if (thread.getState() == Thread.State.NEW) return;
        assertTrue(thread.join(Duration.ofNanos(remaining(start, seconds))), "actor did not join");
        assertFalse(thread.isAlive());
        remaining(start, seconds);
    }

    private static final class Actor<T> {
        final Thread thread;
        final CompletableFuture<Void> done = new CompletableFuture<>();
        T value;
        Throwable failure;

        Actor(String name, Callable<T> action) {
            thread = new Thread(() -> {
                try { value = action.call(); }
                catch (Throwable problem) { failure = problem; }
                finally { done.complete(null); }
            }, name);
            thread.setDaemon(false);
        }
    }

    // Test-owned coordination only; the cache does not own threads.
    private static final class Scenario implements AutoCloseable {
        final long start = System.nanoTime();
        final List<Actor<?>> actors = new ArrayList<>();
        final List<CountDownLatch> permissions = new ArrayList<>();
        final ConcurrentLinkedQueue<Throwable> loaderProblems = new ConcurrentLinkedQueue<>();
        volatile boolean aborting;

        CountDownLatch gate() {
            CountDownLatch gate = new CountDownLatch(1);
            permissions.add(gate);
            return gate;
        }

        void permitted(CountDownLatch gate) throws InterruptedException {
            try {
                assertTrue(gate.await(remaining(start, 8), TimeUnit.NANOSECONDS), "loader permission");
                remaining(start, 8);
                assertFalse(aborting, "emergency release is not normal progress");
            } catch (InterruptedException | RuntimeException | Error problem) {
                loaderProblems.add(problem);
                throw problem;
            }
        }

        <T> Actor<T> start(String name, Callable<T> action) {
            Actor<T> actor = new Actor<>(name, action);
            actors.add(actor);
            actor.thread.start();
            return actor;
        }

        void event(CompletableFuture<Void> event, Actor<?> actor, String detail) throws Exception {
            try {
                CompletableFuture.anyOf(event, actor.done).get(remaining(start, 8), TimeUnit.NANOSECONDS);
            } catch (TimeoutException problem) {
                throw new AssertionError("unmet causal checkpoint: " + detail, problem);
            }
            remaining(start, 8);
            if (!event.isDone()) {
                join(actor.thread, start, 8);
                propagate(actor.failure);
                fail("actor returned before " + detail);
            }
        }

        <T> T success(Actor<T> actor) throws Exception {
            join(actor.thread, start, 8);
            propagate(actor.failure);
            return actor.value;
        }

        Throwable failure(Actor<?> actor, Class<? extends Throwable> type) throws Exception {
            join(actor.thread, start, 8);
            if (actor.failure instanceof UnsupportedOperationException todo) throw todo;
            assertInstanceOf(type, actor.failure);
            assertNull(actor.value);
            return actor.failure;
        }

        void clean() {
            assertTrue(loaderProblems.isEmpty(), "unexpected loader failure: " + loaderProblems);
            assertTrue(actors.stream().noneMatch(a -> a.thread.isAlive()), "unjoined actor");
        }

        @Override public void close() {
            long cleanup = System.nanoTime();
            boolean interrupted = Thread.interrupted();
            Throwable primary = null;
            aborting = true;
            for (Actor<?> actor : actors) {
                try { if (actor.thread.isAlive()) actor.thread.interrupt(); }
                catch (RuntimeException | Error problem) {
                    if (primary == null) primary = problem; else primary.addSuppressed(problem);
                }
            }
            permissions.forEach(CountDownLatch::countDown);
            for (Actor<?> actor : actors) {
                try { join(actor.thread, cleanup, 3); }
                catch (Throwable problem) {
                    if (problem instanceof InterruptedException) interrupted = true;
                    if (primary == null) primary = problem; else if (primary != problem) primary.addSuppressed(problem);
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
            if (primary != null) throw new AssertionError("actor teardown failed", primary);
        }
    }

    // Nonblocking, nonthrowing observer: one event per actual joining actor.
    private static final class Joins {
        final CompletableFuture<Void> first = new CompletableFuture<>();
        final CompletableFuture<Void> second = new CompletableFuture<>();
        final ConcurrentLinkedQueue<String> seen = new ConcurrentLinkedQueue<>();
        void observe(String key) {
            String name = Thread.currentThread().getName();
            seen.add(name + ":" + key);
            if (name.equals("join-one") && key.equals("a")) first.complete(null);
            if (name.equals("join-two") && key.equals("a")) second.complete(null);
        }
    }

    private static List<CacheEntry> entries(String... pairs) {
        List<CacheEntry> result = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) result.add(new CacheEntry(pairs[i], pairs[i + 1]));
        return List.copyOf(result);
    }

    @Test void t01ValidationAndBoundaries() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Loader loader = key -> { calls.incrementAndGet(); return ""; };
        LoadingCache cache = new LoadingCache(1, loader);
        assertEquals("", cache.get("a")); // starter functional RED, not compile failure
        assertEquals("", cache.get(new String("a")));
        assertEquals(1, calls.get());
        assertEquals(entries("a", ""), cache.snapshot());
        assertThrows(IllegalArgumentException.class, () -> new LoadingCache(0, loader));
        assertThrows(IllegalArgumentException.class, () -> new LoadingCache(-1, loader));
        assertThrows(NullPointerException.class, () -> new LoadingCache(1, null));
        assertThrows(NullPointerException.class, () -> new LoadingCache(1, loader, null));
        assertThrows(NullPointerException.class, () -> new CacheEntry(null, ""));
        assertThrows(NullPointerException.class, () -> new CacheEntry("x", null));
        assertThrows(IllegalArgumentException.class, () -> new CacheEntry("  ", ""));
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(IllegalArgumentException.class, () -> cache.get("  "));
        assertEquals(1, calls.get());
        assertEquals(entries("a", ""), cache.snapshot());
        assertEquals("", cache.get("A"));
        assertEquals(2, calls.get());
        assertEquals(entries("A", ""), cache.snapshot());
        LoadingCache huge = new LoadingCache(Integer.MAX_VALUE, key -> key);
        assertEquals("x", huge.get("x"));
        assertEquals(entries("x", "x"), huge.snapshot());
    }

    @Test void t02AccessOrderAndSnapshot() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        LoadingCache cache = new LoadingCache(2, key -> key + calls.incrementAndGet());
        assertEquals("a1", cache.get("a"));
        assertEquals("b2", cache.get("b"));
        assertEquals("a1", cache.get(new String("a")));
        List<CacheEntry> saved = cache.snapshot();
        assertEquals(entries("b", "b2", "a", "a1"), saved, "T02 access order after hit");
        assertEquals(saved, cache.snapshot());
        assertEquals("c3", cache.get("c"));
        assertEquals(entries("a", "a1", "c", "c3"), cache.snapshot(), "T02 eldest eviction");
        assertEquals("b4", cache.get("b"));
        assertEquals(entries("c", "c3", "b", "b4"), cache.snapshot());
        assertEquals(4, calls.get());
        assertEquals(entries("b", "b2", "a", "a1"), saved);
        assertThrows(UnsupportedOperationException.class, () -> saved.set(0, new CacheEntry("z", "z")));
        assertThrows(UnsupportedOperationException.class, () -> saved.add(new CacheEntry("z", "z")));
    }

    @Test void t03ActualJoinedGeneration() throws Exception {
        try (Scenario s = new Scenario()) {
            AtomicInteger aCalls = new AtomicInteger();
            AtomicInteger bCalls = new AtomicInteger();
            CompletableFuture<Void> entered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            Joins joins = new Joins();
            LoadingCache cache = new LoadingCache(2, key -> {
                if (key.equals("b")) { bCalls.incrementAndGet(); return "7"; }
                if (aCalls.incrementAndGet() != 1) return "DUPLICATE";
                entered.complete(null);
                s.permitted(release);
                return "67";
            }, joins::observe);
            assertEquals("7", cache.get("b"));
            Actor<String> owner = s.start("owner", () -> cache.get("a"));
            s.event(entered, owner, "owner entered a");
            Actor<String> waiter = s.start("join-one", () -> cache.get(new String("a")));
            s.event(joins.first, waiter, "actual a join");
            Actor<List<CacheEntry>> observer = s.start("observer", () -> {
                assertEquals("7", cache.get("b"));
                return cache.snapshot();
            });
            assertEquals(entries("b", "7"), s.success(observer));
            assertEquals(1L, release.getCount());
            release.countDown();
            assertEquals("67", s.success(owner));
            assertEquals("67", s.success(waiter), "T03 duplicate loader result");
            assertEquals(1, aCalls.get(), "T03 duplicate loader calls");
            assertEquals(1, bCalls.get());
            assertEquals(entries("b", "7", "a", "67"), cache.snapshot());
            assertEquals(List.of("join-one:a"), List.copyOf(joins.seen));
            s.clean();
            System.out.println("T03 actualJoin=true unrelatedHitSnapshotBeforeRelease=true loads=" + aCalls.get());
        }
    }

    @Test void t04PublicationAndCapacity() throws Exception {
        try (Scenario s = new Scenario()) {
            CompletableFuture<Void> aEntered = new CompletableFuture<>();
            CompletableFuture<Void> bEntered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            AtomicInteger calls = new AtomicInteger();
            LoadingCache cache = new LoadingCache(1, key -> {
                calls.incrementAndGet();
                if (key.equals("a")) { aEntered.complete(null); s.permitted(release); }
                else bEntered.complete(null);
                return key;
            });
            Actor<String> a = s.start("a-owner", () -> cache.get("a"));
            s.event(aEntered, a, "a entered");
            Actor<String> b = s.start("b-owner", () -> cache.get("b"));
            s.event(bEntered, b, "b entered while a held");
            assertEquals("b", s.success(b));
            Actor<List<CacheEntry>> observer = s.start("observer", cache::snapshot);
            List<CacheEntry> saved = s.success(observer);
            assertEquals(entries("b", "b"), saved);
            assertEquals(1L, release.getCount());
            release.countDown();
            assertEquals("a", s.success(a));
            assertEquals(entries("a", "a"), cache.snapshot());
            assertEquals(entries("b", "b"), saved);
            assertEquals(2, calls.get());
            s.clean();
            System.out.println("T04 bPublishedBeforeReleaseA=true final=a");
        }
        try (Scenario s = new Scenario()) {
            IOException sentinel = new IOException("a failed");
            CompletableFuture<Void> entered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            LoadingCache cache = new LoadingCache(2, key -> {
                if (!key.equals("a")) return key;
                entered.complete(null);
                s.permitted(release);
                throw sentinel;
            });
            assertEquals("c", cache.get("c"));
            Actor<String> a = s.start("owner", () -> cache.get("a"));
            s.event(entered, a, "failed generation entered");
            Actor<List<CacheEntry>> observer = s.start("observer", cache::snapshot);
            assertEquals(entries("c", "c"), s.success(observer));
            release.countDown();
            assertSame(sentinel, s.failure(a, ExecutionException.class).getCause());
            assertEquals(entries("c", "c"), cache.snapshot());
            s.clean();
        }
    }

    @Test void t05FailureSharingAndRetry() throws Exception {
        IOException sentinel = new IOException("checked");
        try (Scenario s = new Scenario()) {
            AtomicInteger calls = new AtomicInteger();
            CompletableFuture<Void> entered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            Joins joins = new Joins();
            LoadingCache cache = new LoadingCache(2, key -> {
                if (!key.equals("a")) return key;
                if (calls.incrementAndGet() != 1) return "67";
                entered.complete(null);
                s.permitted(release);
                throw sentinel;
            }, joins::observe);
            assertEquals("b", cache.get("b"));
            assertEquals("c", cache.get("c"));
            Actor<String> owner = s.start("owner", () -> cache.get("a"));
            s.event(entered, owner, "failing owner");
            Actor<String> waiter = s.start("join-one", () -> cache.get(new String("a")));
            s.event(joins.first, waiter, "failure join");
            release.countDown();
            assertSame(sentinel, s.failure(owner, ExecutionException.class).getCause());
            assertSame(sentinel, s.failure(waiter, ExecutionException.class).getCause());
            assertEquals(entries("b", "b", "c", "c"), cache.snapshot());
            assertEquals(1, calls.get());
            assertEquals("67", assertDoesNotThrow(() -> cache.get("a"), "T05 failed flight must retire"));
            assertEquals(2, calls.get());
            assertEquals(entries("c", "c", "a", "67"), cache.snapshot());
            assertEquals(List.of("join-one:a"), List.copyOf(joins.seen));
            s.clean();
        }
        for (RuntimeException cause : List.of(new CompletionException(new IOException("nested")),
                new CancellationException("task exception"), new IllegalArgumentException("unchecked"))) {
            AtomicInteger calls = new AtomicInteger();
            LoadingCache cache = new LoadingCache(1, key -> {
                if (calls.incrementAndGet() == 1) throw cause;
                return "";
            });
            assertSame(cause, assertThrows(ExecutionException.class, () -> cache.get("a")).getCause());
            assertEquals(List.of(), cache.snapshot());
            assertEquals("", cache.get("a"));
            assertEquals(2, calls.get());
        }
        try (Scenario s = new Scenario()) {
            AtomicInteger calls = new AtomicInteger();
            CompletableFuture<Void> entered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            Joins joins = new Joins();
            LoadingCache cache = new LoadingCache(1, key -> {
                if (calls.incrementAndGet() != 1) return "valid";
                entered.complete(null);
                s.permitted(release);
                return null;
            }, joins::observe);
            Actor<String> owner = s.start("owner", () -> cache.get("a"));
            s.event(entered, owner, "null owner");
            Actor<String> waiter = s.start("join-one", () -> cache.get("a"));
            s.event(joins.first, waiter, "null join");
            release.countDown();
            Throwable cause = s.failure(owner, ExecutionException.class).getCause();
            assertInstanceOf(NullPointerException.class, cause);
            assertSame(cause, s.failure(waiter, ExecutionException.class).getCause());
            assertEquals(List.of(), cache.snapshot());
            assertEquals("valid", cache.get("a"));
            assertEquals(2, calls.get());
            s.clean();
        }
    }

    @Test void t06InterruptAndErrorIsolation() throws Exception {
        for (Throwable sentinel : List.of(new InterruptedException("owner sentinel"), new AssertionError("owner sentinel"))) {
            try (Scenario s = new Scenario()) {
                AtomicInteger calls = new AtomicInteger();
                CompletableFuture<Void> entered = new CompletableFuture<>();
                CountDownLatch release = s.gate();
                Joins joins = new Joins();
                LoadingCache cache = new LoadingCache(1, key -> {
                    if (calls.incrementAndGet() != 1) return "retry";
                    entered.complete(null);
                    s.permitted(release);
                    if (sentinel instanceof InterruptedException ie) throw ie;
                    throw (AssertionError) sentinel;
                }, joins::observe);
                Actor<String> owner = s.start("owner", () -> cache.get("a"));
                s.event(entered, owner, "owner error entry");
                Actor<String> waiter = s.start("join-one", () -> cache.get("a"));
                s.event(joins.first, waiter, "owner error join");
                release.countDown();
                assertSame(sentinel, s.failure(owner, sentinel.getClass()));
                assertSame(sentinel, s.failure(waiter, ExecutionException.class).getCause());
                assertEquals(List.of(), cache.snapshot());
                assertEquals("retry", cache.get("a"));
                assertEquals(2, calls.get());
                s.clean();
            }
        }
        try (Scenario s = new Scenario()) {
            AtomicInteger calls = new AtomicInteger();
            AtomicInteger exits = new AtomicInteger();
            CompletableFuture<Void> entered = new CompletableFuture<>();
            CountDownLatch release = s.gate();
            Joins joins = new Joins();
            LoadingCache cache = new LoadingCache(1, key -> {
                if (calls.incrementAndGet() != 1) return "DUPLICATE";
                entered.complete(null);
                try { s.permitted(release); return "67"; }
                finally { exits.incrementAndGet(); }
            }, joins::observe);
            Actor<String> owner = s.start("owner", () -> cache.get("a"));
            s.event(entered, owner, "owner held");
            Actor<String> first = s.start("join-one", () -> cache.get("a"));
            Actor<String> second = s.start("join-two", () -> cache.get(new String("a")));
            s.event(joins.first, first, "first join");
            s.event(joins.second, second, "second join");
            first.thread.interrupt();
            s.failure(first, InterruptedException.class);
            assertEquals(1L, release.getCount());
            release.countDown();
            assertEquals("67", s.success(owner));
            assertEquals("67", s.success(second));
            assertEquals(1, calls.get());
            assertEquals(1, exits.get());
            assertEquals(entries("a", "67"), cache.snapshot());
            assertEquals(2, joins.seen.size());
            s.clean();
            System.out.println("T06 interruptedWaiterJoinedBeforeRelease=true survivingLoadCount=" + calls.get());
        }
    }

    @Test void t07PendingInterruptAndGenerations() throws Exception {
        try (Scenario s = new Scenario()) {
            AtomicInteger calls = new AtomicInteger();
            LoadingCache cache = new LoadingCache(2, key -> key + calls.incrementAndGet());
            assertEquals("a1", cache.get("a"));
            assertEquals("b2", cache.get("b"));
            for (String key : List.of("a", "absent")) {
                Actor<String> actor = s.start("pending-" + key, () -> {
                    Thread.currentThread().interrupt();
                    try { return cache.get(key); }
                    catch (InterruptedException expected) {
                        assertFalse(Thread.currentThread().isInterrupted(), "entry check must clear flag");
                        throw expected;
                    }
                });
                s.failure(actor, InterruptedException.class);
                assertEquals(2, calls.get());
                assertEquals(entries("a", "a1", "b", "b2"), cache.snapshot());
            }
            Actor<String> invalid = s.start("invalid-pending", () -> {
                Thread.currentThread().interrupt();
                try { return cache.get(" "); }
                catch (IllegalArgumentException expected) {
                    assertTrue(Thread.currentThread().isInterrupted(), "validate before interrupt check");
                    throw expected;
                } finally { Thread.interrupted(); }
            });
            s.failure(invalid, IllegalArgumentException.class);
            assertEquals("c3", cache.get("c"));
            assertEquals(entries("b", "b2", "c", "c3"), cache.snapshot());
            assertEquals("a4", cache.get("a"));
            assertEquals(entries("c", "c3", "a", "a4"), cache.snapshot());
            assertEquals(4, calls.get());
            s.clean();
        }
    }
}
