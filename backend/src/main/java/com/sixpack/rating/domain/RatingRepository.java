package com.sixpack.rating.domain;

/** Persistence port for one shopper's rating of one product. */
public interface RatingRepository {

    /**
     * Sets the shopper's rating in one atomic upsert and returns what it replaced, so concurrent writers form a
     * chain and the counter deltas computed from the returned values add up exactly.
     *
     * @return the previous stars, or null if this is the shopper's first rating of the product
     */
    Integer upsert(String productId, String userId, int stars);

    /** The shopper's rating of the product, or null. */
    Integer find(String productId, String userId);

    boolean anyFor(String productId);

    /** Number of ratings per star for the product, index 0 = 1 star. */
    int[] countByStars(String productId);
}
