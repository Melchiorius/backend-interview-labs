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
