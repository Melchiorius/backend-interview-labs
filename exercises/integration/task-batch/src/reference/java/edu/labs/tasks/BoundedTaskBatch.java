// Theory: knowledge/03-concurrency/executors.md
// Theory: knowledge/03-concurrency/futures.md
// Theory: knowledge/03-concurrency/blocking-queues.md
// Theory: knowledge/03-concurrency/threads.md
// Theory: knowledge/01-java-core/exceptions.md
// Theory: knowledge/01-java-core/resources.md
// Theory: knowledge/01-java-core/generics.md
// Theory: knowledge/02-collections/contracts.md

package edu.labs.tasks;

import java.util.*;
import java.util.concurrent.*;

/** One owner, finite sliding window, no worker writes to the result slots. */
public final class BoundedTaskBatch {
    private record Indexed(int index, TaskOutcome outcome) {}

    public List<TaskOutcome> run(List<Job> jobs, int limit, ExecutorService owned)
            throws InterruptedException {
        List<Job> input = validate(jobs, limit, owned, 16);
        List<Future<Indexed>> handles = new ArrayList<>();
        try {
            interruptPoint();
            ExecutorCompletionService<Indexed> completions = new ExecutorCompletionService<>(owned);
            TaskOutcome[] slots = new TaskOutcome[input.size()];
            int next = 0;
            int consumed = 0;
            while (consumed < input.size()) {
                // Invariant: next - consumed is the number of accepted, unconsumed results.
                while (next < input.size() && next - consumed < limit) {
                    interruptPoint();
                    int index = next;
                    Job job = input.get(index);
                    Future<Indexed> handle = completions.submit(() -> new Indexed(index, evaluate(job)));
                    handles.add(handle);
                    next++;
                    interruptPoint();
                }
                interruptPoint();
                Indexed done = get(completions.take());
                interruptPoint();
                int index = done.index();
                if (index < 0 || index >= slots.length || slots[index] != null
                        || !input.get(index).id().equals(done.outcome().id())) {
                    throw new IllegalStateException("invalid completion association");
                }
                slots[index] = done.outcome();
                consumed++;
            }
            List<TaskOutcome> result = List.copyOf(Arrays.asList(slots));
            finish(owned);
            interruptPoint();
            return result;
        } catch (InterruptedException | RuntimeException | Error primary) {
            abort(owned, handles, primary);
            throw primary;
        }
    }

    private static void interruptPoint() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("batch owner interrupted");
    }

    private static TaskOutcome evaluate(Job job) {
        Integer value;
        try {
            value = job.action().call();
        } catch (Exception failure) {
            return new TaskOutcome(job.id(), null, failure);
        }
        return new TaskOutcome(job.id(), value, null);
    }

    private static <T> T get(Future<T> handle) throws InterruptedException {
        try {
            return handle.get();
        } catch (ExecutionException failure) {
            throw new IllegalStateException("unexpected task failure", failure.getCause());
        } catch (CancellationException failure) {
            throw new IllegalStateException("unexpected handle cancellation", failure);
        }
    }

    private static List<Job> validate(List<Job> jobs, int limit, ExecutorService owned, int max) {
        Objects.requireNonNull(owned, "owned");
        List<Job> copy = List.copyOf(jobs);
        if (limit < 1 || limit > 4 || copy.size() > max) {
            throw new IllegalArgumentException("invalid batch size or limit");
        }
        Set<String> ids = new HashSet<>();
        for (Job job : copy) {
            if (!ids.add(job.id())) throw new IllegalArgumentException("duplicate id");
        }
        return copy;
    }

    private static void finish(ExecutorService owned) throws InterruptedException {
        interruptPoint();
        long start = System.nanoTime();
        owned.shutdown();
        long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
        if (remaining <= 0 || !owned.awaitTermination(remaining, TimeUnit.NANOSECONDS)
                || !owned.isTerminated()) {
            throw new IllegalStateException("normal termination not confirmed");
        }
        interruptPoint();
    }

    private static void suppress(Throwable primary, Throwable failure) {
        if (primary != failure) primary.addSuppressed(failure);
    }

    // One cleanup budget. Never await a completion for an unaccepted task or wrapper.
    private static void abort(ExecutorService owned, List<? extends Future<?>> handles,
                              Throwable primary) {
        long start = System.nanoTime();
        boolean interrupted = Thread.interrupted();
        if (interrupted) suppress(primary, new InterruptedException("pending interrupt during cleanup"));
        try {
            for (Future<?> handle : handles) {
                try {
                    if (!handle.isDone()) handle.cancel(true);
                } catch (RuntimeException | Error failure) {
                    suppress(primary, failure);
                }
            }
            try {
                owned.shutdownNow();
            } catch (RuntimeException | Error failure) {
                suppress(primary, failure);
            }
            boolean terminated = false;
            try {
                while (!(terminated = owned.isTerminated())) {
                    long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - start);
                    if (remaining <= 0) break;
                    try {
                        terminated = owned.awaitTermination(remaining, TimeUnit.NANOSECONDS)
                                && owned.isTerminated();
                        if (terminated) break;
                    } catch (InterruptedException failure) {
                        interrupted = true;
                        suppress(primary, failure);
                    }
                }
                if (!terminated) suppress(primary, new IllegalStateException("cleanup termination not confirmed"));
            } catch (RuntimeException | Error failure) {
                suppress(primary, failure);
            }
        } finally {
            // An interrupt from cleanup, not the already-propagated primary IE.
            if (Thread.interrupted()) {
                interrupted = true;
                suppress(primary, new InterruptedException("late cleanup interrupt"));
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }
}
