// Theory: knowledge/01-java-core/records.md
// Theory: knowledge/01-java-core/immutability.md
// Theory: knowledge/01-java-core/exceptions.md

package edu.labs.tasks;

import java.util.Objects;

/** failure == null denotes success, including a null value. */
public record TaskOutcome(String id, Integer value, Exception failure) {
    public TaskOutcome {
        Objects.requireNonNull(id, "id");
        if (id.isBlank() || (failure != null && value != null)) {
            throw new IllegalArgumentException("invalid outcome");
        }
    }

    public boolean succeeded() {
        return failure == null;
    }
}
