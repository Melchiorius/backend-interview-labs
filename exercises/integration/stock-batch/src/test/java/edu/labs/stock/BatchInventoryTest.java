package edu.labs.stock;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static edu.labs.stock.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

final class BatchInventoryTest {
    private static final StockKey A = key("A"), B = key("B"), C = key("C"),
            D = key("D"), MISSING = key("missing"), Q = new StockKey("A", "Q");
    private static final int MAX = Integer.MAX_VALUE;

    @BeforeAll
    static void reportSelectedClass() {
        // Diagnostic, not a requirement on the student's algorithm.
        System.out.println("STOCK_BATCH_CODESOURCE=" +
                BatchInventory.class.getProtectionDomain().getCodeSource().getLocation());
    }

    private static StockKey key(String location) {
        return new StockKey(location, "P");
    }

    private static Move move(StockKey from, StockKey to, int units) {
        return new Move(from, to, units);
    }

    private static Map<StockKey, Integer> abc(int a, int b, int c) {
        return Map.of(A, a, B, b, C, c);
    }

    private static Map<StockKey, Long> totalsByProductPositions(Map<StockKey, Integer> map) {
        // The returned keys identify products, not individual stock positions.
        Map<StockKey, Long> totals = new HashMap<>();
        map.forEach((key, value) -> totals.merge(
                new StockKey("all", key.product()), (long) value, Long::sum));
        return totals;
    }

    private static long total(Map<StockKey, Integer> map) {
        return map.values().stream().mapToLong(Integer::longValue).sum();
    }

    private static void state(Map<StockKey, Integer> initial,
                              Map<StockKey, Integer> actual,
                              Map<StockKey, Integer> expected) {
        assertEquals(expected, actual, "complete map");
        assertEquals(initial.keySet(), actual.keySet(), "fixed key set");
        assertTrue(actual.values().stream().allMatch(v -> v != null && v >= 0),
                "nonnegative int balances");
        assertEquals(totalsByProductPositions(initial), totalsByProductPositions(actual),
                "per-product conservation");
        assertEquals(total(initial), total(actual), "long total");
    }

    private static void rejected(BatchInventory inventory, Map<StockKey, Integer> before,
                                 Outcome expected, List<Move> moves) {
        assertEquals(expected, inventory.transferBatch(moves));
        state(before, inventory.snapshot(), before);
    }

    private static void invalidShape(BatchInventory inventory, Map<StockKey, Integer> before,
                                     Class<? extends Throwable> type, List<Move> moves) {
        assertThrows(type, () -> inventory.transferBatch(moves));
        state(before, inventory.snapshot(), before);
    }

    @Test
    void t01ConstructorAndValueTypes() {
        StockKey equalA = key("A");
        assertNotSame(A, equalA);
        assertEquals(A, equalA);
        assertEquals(A.hashCode(), equalA.hashCode());
        assertNotEquals(A, Q);
        assertNotEquals(A, key("a"));
        assertNotEquals(A, key(" A"));
        Map<StockKey, Integer> initial = Map.of(A, 0, B, MAX, Q, 7);
        BatchInventory inventory = new BatchInventory(initial);
        state(initial, inventory.snapshot(), initial);
        assertEquals(0, inventory.snapshot().get(equalA));
        assertEquals(2147483654L, total(inventory.snapshot()));

        assertThrows(NullPointerException.class, () -> new BatchInventory(null));
        Map<StockKey, Integer> nullKey = new HashMap<>();
        nullKey.put(null, 0);
        assertThrows(NullPointerException.class, () -> new BatchInventory(nullKey));
        Map<StockKey, Integer> nullValue = new HashMap<>();
        nullValue.put(A, null);
        assertThrows(NullPointerException.class, () -> new BatchInventory(nullValue));
        assertThrows(IllegalArgumentException.class, () -> new BatchInventory(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new BatchInventory(Map.of(A, -1)));
        Map<StockKey, Integer> sixteen = new HashMap<>();
        for (int i = 0; i < 16; i++) sixteen.put(key("S" + i), 0);
        state(sixteen, new BatchInventory(sixteen).snapshot(), sixteen);
        sixteen.put(key("S16"), 0);
        assertThrows(IllegalArgumentException.class, () -> new BatchInventory(sixteen));

        assertThrows(NullPointerException.class, () -> new StockKey(null, "P"));
        assertThrows(NullPointerException.class, () -> new StockKey("A", null));
        assertThrows(IllegalArgumentException.class, () -> new StockKey(" ", "P"));
        assertThrows(IllegalArgumentException.class, () -> new StockKey("A", ""));
        assertThrows(NullPointerException.class, () -> new Move(null, B, 1));
        assertThrows(NullPointerException.class, () -> new Move(A, null, 1));
        assertThrows(IllegalArgumentException.class, () -> move(A, equalA, 1));
        assertThrows(IllegalArgumentException.class, () -> move(A, Q, 1));
        assertThrows(IllegalArgumentException.class, () -> move(A, B, 0));
        assertThrows(IllegalArgumentException.class, () -> move(A, B, -1));
    }

    @Test
    void t02SingleMovesAndPrecedence() {
        Map<StockKey, Integer> initial = Map.of(A, 67, B, 0, Q, 7);
        BatchInventory inventory = new BatchInventory(initial);
        assertEquals(APPLIED, inventory.transferBatch(List.of(move(key("A"), key("B"), 7))));
        Map<StockKey, Integer> next = Map.of(A, 60, B, 7, Q, 7);
        state(initial, inventory.snapshot(), next);
        rejected(inventory, next, UNKNOWN_KEY, List.of(move(MISSING, B, 1)));
        rejected(inventory, next, UNKNOWN_KEY, List.of(move(A, MISSING, 1)));
        rejected(inventory, next, UNKNOWN_KEY, List.of(move(A, MISSING, 67)));
        rejected(inventory, next, INSUFFICIENT, List.of(move(A, B, 61)));
        assertEquals(APPLIED, inventory.transferBatch(List.of(move(A, B, 60))));
        state(initial, inventory.snapshot(), Map.of(A, 0, B, 67, Q, 7));

        Map<StockKey, Integer> full = Map.of(A, 0, B, MAX);
        rejected(new BatchInventory(full), full, INSUFFICIENT, List.of(move(A, B, 1)));
    }

    @Test
    void t03OrderedChainAndDuplicateLeg() {
        Map<StockKey, Integer> initial = abc(67, 0, 0);
        BatchInventory inventory = new BatchInventory(initial);
        Move repeated = move(A, B, 7);
        assertEquals(APPLIED, inventory.transferBatch(
                List.of(move(A, B, 40), move(B, C, 30), repeated, repeated)));
        state(initial, inventory.snapshot(), abc(13, 24, 30));
        rejected(new BatchInventory(initial), initial, INSUFFICIENT,
                List.of(move(B, C, 30), move(A, B, 40)));
    }

    @Test
    void t04RollbackAndWholeShapeValidation() {
        Map<StockKey, Integer> initial = abc(67, 0, 0);
        BatchInventory inventory = new BatchInventory(initial);
        Move prefix = move(A, B, 40);
        rejected(inventory, initial, INSUFFICIENT, List.of(prefix, move(B, C, 41)));
        rejected(inventory, initial, UNKNOWN_KEY, List.of(prefix, move(B, MISSING, 1)));
        invalidShape(inventory, initial, NullPointerException.class, null);
        List<Move> lateNull = new ArrayList<>();
        lateNull.add(prefix);
        lateNull.add(null);
        invalidShape(inventory, initial, NullPointerException.class, lateNull);
        // Shape takes priority even over a business rejection at the first leg.
        lateNull.set(0, move(B, C, 1));
        invalidShape(inventory, initial, NullPointerException.class, lateNull);
        invalidShape(inventory, initial, IllegalArgumentException.class, List.of());
        invalidShape(inventory, initial, IllegalArgumentException.class,
                Collections.nCopies(17, move(A, B, 1)));
        assertEquals(APPLIED, inventory.transferBatch(List.of(prefix, move(B, C, 30))));
        state(initial, inventory.snapshot(), abc(27, 10, 30));
    }

    @Test
    void t05OverflowAtIntermediateLegAndBoundary() {
        Map<StockKey, Integer> initial = abc(2, 0, MAX);
        List<Move> overflow = List.of(move(A, B, 1), move(B, C, 1));
        rejected(new BatchInventory(initial), initial, OVERFLOW, overflow);
        rejected(new BatchInventory(initial), initial, OVERFLOW,
                List.of(move(A, B, 1), move(B, C, 1), move(C, A, 1)));
        assertEquals(2147483649L, total(initial));

        Map<StockKey, Integer> boundary = Map.of(A, 1, C, MAX - 1);
        BatchInventory inventory = new BatchInventory(boundary);
        assertEquals(APPLIED, inventory.transferBatch(List.of(move(A, C, 1))));
        state(boundary, inventory.snapshot(), Map.of(A, 0, C, MAX));
        assertEquals(2147483647L, total(inventory.snapshot()));
        assertEquals(APPLIED, inventory.transferBatch(List.of(move(C, A, 1))));
        state(boundary, inventory.snapshot(), boundary);
    }

    @Test
    void t06OwnershipAndDetachedSnapshots() {
        Map<StockKey, Integer> initial = abc(67, 0, 0);
        Map<StockKey, Integer> caller = new HashMap<>(initial);
        BatchInventory inventory = new BatchInventory(caller);
        caller.put(A, 5);
        caller.remove(B);
        caller.put(D, 99);
        Map<StockKey, Integer> old = inventory.snapshot();
        state(initial, old, initial);
        assertThrows(UnsupportedOperationException.class, () -> old.put(A, 1));
        assertThrows(UnsupportedOperationException.class,
                () -> old.entrySet().iterator().next().setValue(1));
        state(initial, old, initial);
        List<Move> moves = new ArrayList<>(List.of(move(A, B, 7)));
        List<Move> saved = List.copyOf(moves);
        assertEquals(APPLIED, inventory.transferBatch(moves));
        assertEquals(saved, moves, "caller list not modified");
        moves.clear(); // only after the synchronous operation
        state(initial, inventory.snapshot(), abc(60, 7, 0));
        state(initial, old, initial);
        rejected(inventory, abc(60, 7, 0), INSUFFICIENT, List.of(move(A, B, 61)));
        state(initial, old, initial);
    }

    @Test
    void t07CompetingBatchesAndObserver() throws Throwable {
        Map<StockKey, Integer> initial = Map.of(A, 67, B, 0, C, 0, D, 0);
        Map<StockKey, Integer> x = Map.of(A, 27, B, 35, C, 0, D, 5);
        Map<StockKey, Integer> y = Map.of(A, 27, B, 0, C, 33, D, 7);
        BatchInventory inventory = new BatchInventory(initial);
        Map<StockKey, Integer> before = inventory.snapshot();
        state(initial, before, initial);
        Outcome[] outcomes = new Outcome[2];
        List<Map<StockKey, Integer>> samples = new ArrayList<>();
        runActors(
                () -> outcomes[0] = inventory.transferBatch(List.of(move(A, B, 40), move(B, D, 5))),
                () -> outcomes[1] = inventory.transferBatch(List.of(move(A, C, 40), move(C, D, 7))),
                () -> {
                    for (int i = 0; i < 64; i++) {
                        samples.add(inventory.snapshot());
                    }
                });
        boolean xWon = outcomes[0] == APPLIED && outcomes[1] == INSUFFICIENT;
        boolean yWon = outcomes[1] == APPLIED && outcomes[0] == INSUFFICIENT;
        assertTrue(xWon || yWon, "one accepted, one rejected");
        state(initial, inventory.snapshot(), xWon ? x : y);
        state(initial, before, initial);
        assertEquals(64, samples.size());
        for (Map<StockKey, Integer> sample : samples) {
            assertTrue(initial.equals(sample) || x.equals(sample) || y.equals(sample),
                    "only complete states are observable");
            state(initial, sample, sample);
        }
        System.out.println("T07 observedSnapshots=" + samples.size() + " joinedActors=3");
    }

    @Test
    void t08OpposingBatchesComplete() throws Throwable {
        Map<StockKey, Integer> initial = abc(67, 67, 0);
        BatchInventory inventory = new BatchInventory(initial);
        Outcome[] outcomes = new Outcome[2];
        runActors(
                () -> outcomes[0] = inventory.transferBatch(List.of(move(A, B, 10), move(B, C, 3))),
                () -> outcomes[1] = inventory.transferBatch(List.of(move(B, A, 7), move(A, C, 2))));
        assertArrayEquals(new Outcome[]{APPLIED, APPLIED}, outcomes);
        state(initial, inventory.snapshot(), abc(62, 67, 5));
        assertEquals(134L, total(inventory.snapshot()));
        System.out.println("T08 bothApplied=true joinedActors=2");
    }

    private static long remaining(long deadline) {
        long left = deadline - System.nanoTime();
        if (left <= 0) throw new AssertionError("actor budget expired");
        return left;
    }

    // Test-local coordination, independent of the implementation's locking choice.
    // The surrounding Gradle process/job watchdog is needed for an uninterruptible
    // broken implementation; a non-terminated actor is never considered a success.
    private static void runActors(Runnable... actions) throws Throwable {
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
                    if (!gate.await(remaining(deadline), TimeUnit.NANOSECONDS)) {
                        throw new AssertionError("start gate timeout");
                    }
                    remaining(deadline);
                    if (!abort.get()) actions[index].run();
                } catch (Throwable failure) {
                    errors[index] = failure;
                }
            }, "stock-actor-" + i);
            threads[i].setDaemon(false);
        }

        try {
            for (Thread thread : threads) thread.start();
            assertTrue(ready.await(remaining(deadline), TimeUnit.NANOSECONDS), "ready timeout");
            remaining(deadline);
            gate.countDown();
            for (Thread thread : threads) {
                assertTrue(thread.join(Duration.ofNanos(remaining(deadline))), "join timeout");
                assertFalse(thread.isAlive(), "actor still alive");
                remaining(deadline);
            }
            Throwable actorFailure = null;
            for (Throwable error : errors) {
                if (error == null) continue;
                if (actorFailure == null) actorFailure = error;
                else if (actorFailure != error) actorFailure.addSuppressed(error);
            }
            if (actorFailure != null) throw actorFailure;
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
                    if (thread.isAlive() &&
                            !thread.join(Duration.ofNanos(remaining(cleanupDeadline)))) {
                        throw new AssertionError("cleanup join timeout");
                    }
                    if (thread.isAlive()) throw new AssertionError("cleanup left live actor");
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
}
