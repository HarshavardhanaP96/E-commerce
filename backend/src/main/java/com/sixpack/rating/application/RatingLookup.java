package com.sixpack.rating.application;

import com.sixpack.order.PaidOrders;
import com.sixpack.product.ProductRatingLookup;
import com.sixpack.rating.domain.RatingRepository;
import org.springframework.stereotype.Component;

@Component
class RatingLookup implements ProductRatingLookup {

    private final RatingRepository ratings;
    private final PaidOrders orders;

    RatingLookup(RatingRepository ratings, PaidOrders orders) {
        this.ratings = ratings;
        this.orders = orders;
    }

    @Override
    public Mine forUser(String userId, String productId) {
        return new Mine(ratings.find(productId, userId), orders.hasBought(userId, productId));
    }
}
