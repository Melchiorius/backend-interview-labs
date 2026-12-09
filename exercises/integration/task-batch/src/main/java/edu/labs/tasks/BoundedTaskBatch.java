// Theory: knowledge/03-concurrency/executors.md
// Theory: knowledge/03-concurrency/futures.md
// Theory: knowledge/03-concurrency/blocking-queues.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/01-java-core/resources.md

package edu.labs.tasks;

import java.util.List;
import java.util.concurrent.ExecutorService;

/** Implement the contract in the exercise README. */
public final class BoundedTaskBatch {
    public List<TaskOutcome> run(List<Job> jobs, int limit, ExecutorService owned)
            throws InterruptedException {
        throw new UnsupportedOperationException("TODO: run");
    }
}
