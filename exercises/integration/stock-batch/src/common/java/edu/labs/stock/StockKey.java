package edu.labs.stock;

import java.util.Objects;

/** Immutable position identity; no normalization of either component. */
public record StockKey(String location, String product) {
    public StockKey {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(product, "product");
        if (location.isBlank() || product.isBlank()) {
            throw new IllegalArgumentException("blank stock key component");
        }
    }
}
