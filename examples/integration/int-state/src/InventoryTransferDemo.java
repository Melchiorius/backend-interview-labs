import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** A worked, bounded single-transfer inventory; no external dependencies. */
public final class InventoryTransferDemo {
    record StockKey(String location, String product) {
        StockKey {
            Objects.requireNonNull(location);
            Objects.requireNonNull(product);
            if (location.isBlank() || product.isBlank()) {
                throw new IllegalArgumentException("blank stock key component");
            }
        }
    }

    record Move(StockKey from, StockKey to, int units) {
        Move {
            Objects.requireNonNull(from);
            Objects.requireNonNull(to);
            if (from.equals(to) || !from.product().equals(to.product()) || units <= 0) {
                throw new IllegalArgumentException("invalid move");
            }
        }
    }

    enum Outcome { APPLIED, UNKNOWN_KEY, INSUFFICIENT, OVERFLOW }

    static final class Inventory {
        private final Object guard = new Object();
        private Map<StockKey, Integer> state;

        Inventory(Map<StockKey, Integer> initial) {
            Map<StockKey, Integer> owned = new HashMap<>(Objects.requireNonNull(initial));
            for (var entry : owned.entrySet()) {
                Objects.requireNonNull(entry.getKey());
                Objects.requireNonNull(entry.getValue());
            }
            if (owned.isEmpty() || owned.size() > 16 ||
                    owned.values().stream().anyMatch(value -> value < 0)) {
                throw new IllegalArgumentException("invalid inventory");
            }
            state = owned;
        }

        Outcome transfer(Move move) {
            Objects.requireNonNull(move);
            synchronized (guard) {
                Integer from = state.get(move.from());
                Integer to = state.get(move.to());
                if (from == null || to == null) return Outcome.UNKNOWN_KEY;
                if (from < move.units()) return Outcome.INSUFFICIENT;
                long nextTo = (long) to + move.units();
                if (nextTo > Integer.MAX_VALUE) return Outcome.OVERFLOW;

                // Prepare both values before replacing the published state.
                Map<StockKey, Integer> candidate = new HashMap<>(state);
                candidate.put(move.from(), from - move.units());
                candidate.put(move.to(), (int) nextTo);
                state = candidate;
                return Outcome.APPLIED;
            }
        }

        Map<StockKey, Integer> snapshot() {
            synchronized (guard) {
                return Map.copyOf(state);
            }
        }
    }

    private static final StockKey A = new StockKey("A", "P");
    private static final StockKey B = new StockKey("B", "P");
    private static final StockKey C = new StockKey("C", "P");
    private static final StockKey Q = new StockKey("A", "Q");
    private static final int MAX = Integer.MAX_VALUE;

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static Map<String, Long> totals(Map<StockKey, Integer> map) {
        Map<String, Long> totals = new HashMap<>();
        map.forEach((key, value) -> totals.merge(key.product(), (long) value, Long::sum));
        return totals;
    }

    private static long total(Map<StockKey, Integer> map) {
        return map.values().stream().mapToLong(Integer::longValue).sum();
    }

    private static boolean verify(Map<StockKey, Integer> initial,
                                  Map<StockKey, Integer> actual,
                                  Map<StockKey, Integer> expected) {
        boolean valid = actual.equals(expected) && initial.keySet().equals(actual.keySet()) &&
                actual.values().stream().allMatch(v -> v != null && v >= 0) &&
                totals(initial).equals(totals(actual)) && total(initial) == total(actual);
        check(valid, "state invariant or full map mismatch");
        return valid;
    }

    private static String expect(Class<? extends RuntimeException> type, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException error) {
            if (error.getClass() != type) throw error;
            return error.getClass().getSimpleName();
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }

    private static String c01() {
        Map<StockKey, Integer> initial = Map.of(A, 67, B, 0, Q, 7);
        Inventory inventory = new Inventory(initial);
        Map<StockKey, Integer> s0 = inventory.snapshot();
        boolean valid = verify(initial, s0, initial);
        StockKey equalA = new StockKey("A", "P"), equalB = new StockKey("B", "P");
        boolean equalKeys = equalA != A && equalB != B && equalA.equals(A) &&
                equalB.equals(B) && equalA.hashCode() == A.hashCode() &&
                equalB.hashCode() == B.hashCode();
        check(equalKeys, "value identity");
        Outcome outcome = inventory.transfer(new Move(equalA, equalB, 7));
        check(outcome == Outcome.APPLIED, "C01 outcome");
        Map<StockKey, Integer> s1 = inventory.snapshot();
        valid &= verify(initial, s1, Map.of(A, 60, B, 7, Q, 7));
        boolean old = verify(initial, s0, initial);
        boolean sameProduct = !A.equals(Q) && totals(s1).equals(totals(initial)) &&
                s1.get(Q).equals(s0.get(Q));
        check(sameProduct, "product conservation and distinct keys");
        return "C01 outcome=" + outcome + " stock=" + s1.get(A) + "," + s1.get(B) + "," + s1.get(Q)
                + " sumP=" + totals(s1).get("P") + " sumQ=" + totals(s1).get("Q")
                + " total=" + total(s1) + " equalKeys=" + equalKeys + " sameProduct=" + sameProduct
                + " old=" + old + " valid=" + (valid && old);
    }

    private static String c02() {
        Map<StockKey, Integer> initial = Map.of(A, 67, B, 0, Q, 7);
        Map<StockKey, Integer> caller = new HashMap<>(initial);
        Inventory inventory = new Inventory(caller);
        caller.put(A, 5);
        caller.remove(B);
        caller.put(C, 99);
        Map<StockKey, Integer> saved = inventory.snapshot();
        boolean owned = verify(initial, saved, initial);
        String immutable = expect(UnsupportedOperationException.class, () -> saved.put(A, 1));
        boolean valid = owned & verify(initial, saved, initial) &
                verify(initial, inventory.snapshot(), initial);
        String self = expect(IllegalArgumentException.class,
                () -> new Move(A, new StockKey("A", "P"), 1));
        String cross = expect(IllegalArgumentException.class, () -> new Move(A, Q, 1));
        String zero = expect(IllegalArgumentException.class, () -> new Move(A, B, 0));

        Outcome unknown = inventory.transfer(new Move(A, C, 1));
        check(unknown == Outcome.UNKNOWN_KEY, "unknown key");
        boolean rejectedUnchanged = verify(initial, inventory.snapshot(), initial);
        Outcome insufficient = inventory.transfer(new Move(A, B, 68));
        check(insufficient == Outcome.INSUFFICIENT, "insufficient");
        rejectedUnchanged &= verify(initial, inventory.snapshot(), initial);
        valid &= verify(initial, saved, initial);

        Map<StockKey, Integer> overInitial = Map.of(A, 1, B, MAX);
        Inventory over = new Inventory(overInitial);
        Map<StockKey, Integer> overSaved = over.snapshot();
        valid &= verify(overInitial, overSaved, overInitial);
        Outcome overflow = over.transfer(new Move(A, B, 1));
        check(overflow == Outcome.OVERFLOW, "overflow");
        Map<StockKey, Integer> overAfter = over.snapshot();
        rejectedUnchanged &= verify(overInitial, overAfter, overInitial);
        valid &= verify(overInitial, overSaved, overInitial);
        long totalOverflow = total(overAfter);
        check(totalOverflow == 2147483648L, "long overflow total");

        Map<StockKey, Integer> boundaryInitial = Map.of(A, 1, B, MAX - 1);
        Inventory edge = new Inventory(boundaryInitial);
        Map<StockKey, Integer> edgeSaved = edge.snapshot();
        valid &= verify(boundaryInitial, edgeSaved, boundaryInitial);
        Outcome boundary = edge.transfer(new Move(A, B, 1));
        check(boundary == Outcome.APPLIED, "MAX boundary");
        Map<StockKey, Integer> atMax = edge.snapshot();
        boolean maxBoundary = verify(boundaryInitial, atMax, Map.of(A, 0, B, MAX));
        Outcome reverse = edge.transfer(new Move(B, A, 1));
        check(reverse == Outcome.APPLIED, "reverse boundary");
        Map<StockKey, Integer> reversed = edge.snapshot();
        maxBoundary &= verify(boundaryInitial, reversed, boundaryInitial);
        valid &= verify(boundaryInitial, edgeSaved, boundaryInitial);
        valid &= verify(boundaryInitial, atMax, Map.of(A, 0, B, MAX));
        long totalBoundary = total(reversed);
        check(totalBoundary == 2147483647L, "boundary total");

        return "C02 owned=" + owned + " immutable=" + immutable + " self=" + self
                + " cross=" + cross + " zero=" + zero + " unknown=" + unknown
                + " insufficient=" + insufficient + " overflow=" + overflow
                + " rejectedUnchanged=" + rejectedUnchanged + " totalOverflow=" + totalOverflow
                + " boundary=" + boundary + " reverse=" + reverse + " maxBoundary=" + maxBoundary
                + " totalBoundary=" + totalBoundary + " valid=" + (valid && rejectedUnchanged && maxBoundary);
    }

    private static String c03() throws Throwable {
        Map<StockKey, Integer> initial = Map.of(A, 67, B, 0, C, 0);
        Inventory inventory = new Inventory(initial);
        boolean valid = verify(initial, inventory.snapshot(), initial);
        Outcome[] outcomes = new Outcome[2];
        boolean joined = runActors(
                () -> outcomes[0] = inventory.transfer(new Move(A, B, 40)),
                () -> outcomes[1] = inventory.transfer(new Move(A, C, 40)));
        int accepted = 0, rejected = 0;
        for (Outcome outcome : outcomes) {
            if (outcome == Outcome.APPLIED) accepted++;
            if (outcome == Outcome.INSUFFICIENT) rejected++;
        }
        check(accepted == 1 && rejected == 1, "C03 outcomes");
        StockKey winner = outcomes[0] == Outcome.APPLIED ? B : C;
        StockKey loser = winner.equals(B) ? C : B;
        Map<StockKey, Integer> after = inventory.snapshot();
        Map<StockKey, Integer> expected = Map.of(A, 27, winner, 40, loser, 0);
        boolean winnerMatch = after.equals(expected);
        check(winnerMatch, "outcome-matched map");
        valid &= verify(initial, after, expected);
        return "C03 accepted=" + accepted + " rejected=" + rejected + " source=" + after.get(A)
                + " winner=" + after.get(winner) + " loser=" + after.get(loser)
                + " total=" + total(after) + " winnerMatch=" + winnerMatch
                + " valid=" + valid + " joined=" + joined;
    }

    private static long remaining(long deadline) {
        long left = deadline - System.nanoTime();
        check(left > 0, "actor budget expired");
        return left;
    }

    private static boolean runActors(Runnable... actions) throws Throwable {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        var ready = new CountDownLatch(actions.length);
        var gate = new CountDownLatch(1);
        var abort = new AtomicBoolean();
        Thread[] threads = new Thread[actions.length];
        Throwable[] errors = new Throwable[actions.length];
        for (int i = 0; i < actions.length; i++) {
            int index = i;
            threads[i] = new Thread(() -> {
                try {
                    ready.countDown();
                    check(gate.await(remaining(deadline), TimeUnit.NANOSECONDS), "gate timeout");
                    remaining(deadline);
                    if (!abort.get()) actions[index].run();
                } catch (Throwable failure) {
                    errors[index] = failure;
                }
            }, "transfer-actor-" + i);
            threads[i].setDaemon(false);
        }

        try {
            for (Thread thread : threads) thread.start();
            check(ready.await(remaining(deadline), TimeUnit.NANOSECONDS), "ready timeout");
            remaining(deadline);
            gate.countDown();
            boolean joined = true;
            for (Thread thread : threads) {
                check(thread.join(Duration.ofNanos(remaining(deadline))), "join timeout");
                joined &= !thread.isAlive();
                check(joined, "live actor");
                remaining(deadline);
            }
            Throwable actorFailure = null;
            for (Throwable error : errors) {
                if (error == null) continue;
                if (actorFailure == null) actorFailure = error;
                else if (actorFailure != error) actorFailure.addSuppressed(error);
            }
            if (actorFailure != null) throw actorFailure;
            return joined;
        } catch (Throwable primary) {
            boolean interrupted = Thread.interrupted() || primary instanceof InterruptedException;
            long cleanupDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            abort.set(true);
            gate.countDown();
            for (Thread thread : threads) {
                try {
                    if (thread.isAlive()) thread.interrupt();
                } catch (Throwable failure) {
                    if (failure != primary) primary.addSuppressed(failure);
                }
            }
            for (Thread thread : threads) {
                if (thread.getState() == Thread.State.NEW) continue;
                try {
                    if (thread.isAlive()) {
                        check(thread.join(Duration.ofNanos(remaining(cleanupDeadline))), "cleanup join timeout");
                    }
                    check(!thread.isAlive(), "cleanup left live actor");
                } catch (Throwable failure) {
                    if (failure instanceof InterruptedException) interrupted = true;
                    if (failure != primary) primary.addSuppressed(failure);
                }
            }
            for (int i = 0; i < threads.length; i++) {
                if (!threads[i].isAlive() && errors[i] != null && errors[i] != primary) {
                    boolean alreadyAttached = false;
                    for (Throwable attached : primary.getSuppressed()) {
                        if (attached == errors[i]) alreadyAttached = true;
                    }
                    if (!alreadyAttached) primary.addSuppressed(errors[i]);
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
            throw primary;
        }
    }

    public static void main(String[] args) throws Throwable {
        String first = c01();
        String second = c02();
        String third = c03();
        // Publish only after all checks and actual worker termination.
        System.out.println(first);
        System.out.println(second);
        System.out.println(third);
    }
}
