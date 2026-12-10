// Theory: knowledge/01-java-core/records.md
// Theory: knowledge/01-java-core/immutability.md
// Theory: knowledge/02-collections/contracts.md

package edu.labs.cache;

import java.util.Objects;

/** Immutable snapshot element; an empty value is valid. */
public record CacheEntry(String key, String value) {
    public CacheEntry {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (key.isBlank()) throw new IllegalArgumentException("blank key");
    }
}
