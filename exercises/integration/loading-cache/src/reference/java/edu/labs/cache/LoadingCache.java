// Theory: knowledge/02-collections/hash-collections.md
// Theory: knowledge/02-collections/concurrent.md
// Theory: knowledge/02-collections/contracts.md
// Theory: knowledge/03-concurrency/monitors.md
// Theory: knowledge/03-concurrency/countdown-latch.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/01-java-core/immutability.md

package edu.labs.cache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Completed LRU entries and active generations share one metadata guard. */
public final class LoadingCache {
    private final Object guard = new Object();
    private final int capacity;
    private final Loader loader;
    private final Consumer<String> onJoin;
    private final LinkedHashMap<String, String> completed = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<String, Flight> active = new HashMap<>();

    private static final class Flight {
        final CountDownLatch settled = new CountDownLatch(1);
        String value;
        Throwable failure;

        String await() throws InterruptedException, ExecutionException {
            settled.await();
            // The latch publishes these slots; they are never rewritten.
            if (failure != null) throw new ExecutionException(failure);
            return value;
        }
    }

    public LoadingCache(int capacity, Loader loader) {
        this(capacity, loader, key -> {});
    }

    LoadingCache(int capacity, Loader loader, Consumer<String> onJoin) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity");
        this.capacity = capacity;
        this.loader = Objects.requireNonNull(loader, "loader");
        this.onJoin = Objects.requireNonNull(onJoin, "onJoin");
    }

    public String get(String key) throws InterruptedException, ExecutionException {
        Objects.requireNonNull(key, "key");
        if (key.isBlank()) throw new IllegalArgumentException("blank key");
        if (Thread.interrupted()) throw new InterruptedException("pending interrupt");

        Flight flight;
        boolean owner;
        synchronized (guard) {
            String hit = completed.get(key);
            if (hit != null) return hit; // Access-order get is a metadata write.
            flight = active.get(key);
            owner = flight == null;
            if (owner) {
                flight = new Flight();
                active.put(key, flight);
            }
        }

        if (!owner) {
            // Actual captured generation. Observer and wait are outside the guard.
            onJoin.accept(key);
            return flight.await();
        }

        String value = null;
        Throwable failure = null;
        try {
            value = Objects.requireNonNull(loader.load(key), "loader returned null");
        } catch (Throwable problem) {
            // Only the external load/nonnull boundary; settle this generation.
            failure = problem;
        }

        synchronized (guard) {
            flight.value = value;
            flight.failure = failure;
            if (failure == null) {
                completed.put(key, value);
                if (completed.size() > capacity) completed.pollFirstEntry();
            }
            // Retire this exact flight before signalling. No joiner mutates metadata.
            if (active.get(key) != flight) throw new IllegalStateException("flight ownership lost");
            active.remove(key);
        }
        flight.settled.countDown();

        if (failure instanceof InterruptedException interrupted) throw interrupted;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new ExecutionException(failure);
        return value;
    }

    public List<CacheEntry> snapshot() {
        synchronized (guard) {
            List<CacheEntry> copy = new ArrayList<>(completed.size());
            completed.forEach((key, value) -> copy.add(new CacheEntry(key, value)));
            return List.copyOf(copy);
        }
    }
}
