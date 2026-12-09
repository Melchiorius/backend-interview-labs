package edu.labs.stock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One guard for the complete state, not for individual keys.
 * All ordinary rejection paths leave the published state untouched.
 */
public final class BatchInventory {
    private final Object guard = new Object();
    private Map<StockKey, Integer> state;

    public BatchInventory(Map<StockKey, Integer> initial) {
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

    public Outcome transferBatch(List<Move> moves) {
        // Copy and validate all elements before looking at shared state.
        List<Move> owned = List.copyOf(moves);
        if (owned.isEmpty() || owned.size() > 16) {
            throw new IllegalArgumentException("invalid batch size");
        }
        synchronized (guard) {
            Map<StockKey, Integer> candidate = new HashMap<>(state);
            for (Move move : owned) {
                Integer from = candidate.get(move.from());
                Integer to = candidate.get(move.to());
                if (from == null || to == null) {
                    return Outcome.UNKNOWN_KEY;
                }
                if (from < move.units()) {
                    return Outcome.INSUFFICIENT;
                }
                long nextTo = (long) to + move.units();
                if (nextTo > Integer.MAX_VALUE) {
                    return Outcome.OVERFLOW;
                }
                candidate.put(move.from(), from - move.units());
                candidate.put(move.to(), (int) nextTo);
            }
            // Only here is the complete batch published.
            state = candidate;
            return Outcome.APPLIED;
        }
    }

    public Map<StockKey, Integer> snapshot() {
        synchronized (guard) {
            return Map.copyOf(state);
        }
    }
}
