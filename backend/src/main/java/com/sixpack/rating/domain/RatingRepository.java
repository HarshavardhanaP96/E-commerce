package com.sixpack.rating.domain;

/** Persistence port for one shopper's rating of one product. */
public interface RatingRepository {

    /** A stored rating; title and body are null when the shopper wrote none. */
    record Entry(Integer stars, String title, String body) {
    }

    /** One review in a list. */
    record Row(String id, String userId, int stars, String title, String body, java.time.Instant createdAt,
               java.time.Instant updatedAt) {
    }

    record RowPage(java.util.List<Row> rows, long total) {
    }

    /**
     * Sets the shopper's rating in one atomic upsert and returns what it replaced, so concurrent writers form a
     * chain and the counter deltas computed from the returned values add up exactly.
     *
     * @param title null keeps the stored title, "" clears it, anything else replaces it (same for body)
     * @return what was stored before, or null if this is the shopper's first rating of the product
     */
    Entry upsert(String productId, String userId, int stars, String title, String body);

    /** The shopper's whole rating, or null. */
    Entry findEntry(String productId, String userId);

    /** Ratings that carry a title or body, newest update first; page is 1-based. */
    RowPage reviews(String productId, int page, int size);

    /** The shopper's rating of the product, or null. */
    Integer find(String productId, String userId);

    boolean anyFor(String productId);

    /** Number of ratings per star for the product, index 0 = 1 star. */
    int[] countByStars(String productId);
}
