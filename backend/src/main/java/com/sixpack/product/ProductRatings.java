package com.sixpack.product;

import java.util.Optional;

/** Public API of the product module for the rating module: the counters live on the product document. */
public interface ProductRatings {

    /** True when the product exists in the current store and is visible to shoppers. */
    boolean isPublic(String productId);

    /**
     * Moves the counters with one atomic increment, never a read-modify-write.
     *
     * @param oldStars the shopper's previous rating, or 0 for a first rating
     */
    void applyRating(String productId, int oldStars, int newStars);

    /** Replaces the counters (a recount). */
    void setRating(String productId, ProductRating rating);

    Optional<ProductRating> rating(String productId);
}
