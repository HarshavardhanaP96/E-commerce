package com.sixpack.product;

/** Implemented by the rating module so the product page can say what the signed-in shopper may do. */
public interface ProductRatingLookup {

    /** @param myRating 1 to 5, or null if the shopper has not rated; @param canRate true for a verified buyer */
    record Mine(Integer myRating, boolean canRate) {
    }

    Mine forUser(String userId, String productId);
}
