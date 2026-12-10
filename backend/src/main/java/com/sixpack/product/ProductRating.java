package com.sixpack.product;

import java.util.List;

/**
 * A product's rating counters. {@code stars} holds the number of ratings per star, index 0 = 1 star.
 * A product that was never rated, or that predates ratings, reads as {@link #NONE}.
 */
public record ProductRating(int count, long sum, List<Integer> stars) {

    public static final ProductRating NONE = new ProductRating(0, 0, null);

    public ProductRating {
        stars = stars == null || stars.size() != 5 ? List.of(0, 0, 0, 0, 0) : List.copyOf(stars);
    }

    /** Rounded to one decimal; 0 when there are no ratings. */
    public double average() {
        return count == 0 ? 0 : Math.round(sum * 10.0 / count) / 10.0;
    }
}
