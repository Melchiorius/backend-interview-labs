package edu.labs.stock;

import java.util.Objects;

/** One positive transfer between distinct positions of the same product. */
public record Move(StockKey from, StockKey to, int units) {
    public Move {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from.equals(to) || !from.product().equals(to.product()) || units <= 0) {
            throw new IllegalArgumentException("invalid move");
        }
    }
}
