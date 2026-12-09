package edu.labs.stock;

import java.util.List;
import java.util.Map;

/** Student implementation: implement the contract in README.md. */
public final class BatchInventory {
    public BatchInventory(Map<StockKey, Integer> initial) {
        // TODO: own and validate the initial state.
        throw new UnsupportedOperationException("TODO: constructor");
    }

    public Outcome transferBatch(List<Move> moves) {
        // TODO: validate shape and implement a whole atomic batch.
        throw new UnsupportedOperationException("TODO: transferBatch");
    }

    public Map<StockKey, Integer> snapshot() {
        // TODO: return a detached, unmodifiable, coherent snapshot.
        throw new UnsupportedOperationException("TODO: snapshot");
    }
}
