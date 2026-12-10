// Theory: knowledge/02-collections/hash-collections.md
// Theory: knowledge/02-collections/concurrent.md
// Theory: knowledge/02-collections/contracts.md
// Theory: knowledge/03-concurrency/monitors.md
// Theory: knowledge/03-concurrency/countdown-latch.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/01-java-core/immutability.md

package edu.labs.cache;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Implement the contract in README.md; do not change the supplied types or tests. */
public final class LoadingCache {
    public LoadingCache(int capacity, Loader loader) {
        this(capacity, loader, key -> {});
    }

    // Test-only observation of genuine joined generation selection.
    LoadingCache(int capacity, Loader loader, Consumer<String> onJoin) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity");
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(onJoin, "onJoin");
    }

    public String get(String key) throws InterruptedException, ExecutionException {
        throw new UnsupportedOperationException("TODO: get");
    }

    public List<CacheEntry> snapshot() {
        throw new UnsupportedOperationException("TODO: snapshot");
    }
}
