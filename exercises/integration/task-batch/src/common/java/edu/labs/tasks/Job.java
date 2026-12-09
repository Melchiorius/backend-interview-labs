// Theory: knowledge/01-java-core/records.md
// Theory: knowledge/03-concurrency/executors.md

package edu.labs.tasks;

import java.util.Objects;
import java.util.concurrent.Callable;

/** A validated input slot. Equal ids are rejected by the batch. */
public record Job(String id, Callable<Integer> action) {
    public Job {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(action, "action");
        if (id.isBlank()) throw new IllegalArgumentException("blank id");
    }
}
