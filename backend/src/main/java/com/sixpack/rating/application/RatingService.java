package com.sixpack.rating.application;

import com.sixpack.audit.AuditAction;
import com.sixpack.audit.AuditEvent;
import com.sixpack.audit.AuditTrail;
import com.sixpack.audit.Changes;
import com.sixpack.order.PaidOrders;
import com.sixpack.product.ProductRating;
import com.sixpack.product.ProductRatings;
import com.sixpack.rating.domain.RatingRepository;
import com.sixpack.shared.ApiException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class RatingService {

    /** Only the stars are ever logged: who rated is the entry's actor, and nothing about the shopper is copied. */
    private static final Changes.FieldPolicy POLICY = Changes.policy(java.util.List.of("stars"), java.util.List.of());

    public record Rated(ProductRating rating, int myRating) {
    }

    private final RatingRepository ratings;
    private final ProductRatings products;
    private final PaidOrders orders;
    private final AuditTrail audit;

    RatingService(RatingRepository ratings, ProductRatings products, PaidOrders orders, AuditTrail audit) {
        this.ratings = ratings;
        this.products = products;
        this.orders = orders;
        this.audit = audit;
    }

    /**
     * A verified buyer rates a product, or changes their rating. One atomic upsert of the rating, then one atomic
     * increment of the product counters; nothing is read and written back, so concurrent raters lose no update.
     *
     * @throws ApiException 404 for an unknown or unpublished product, 403 for someone who did not buy it
     */
    public Rated rate(String userId, String productId, int stars) {
        if (!products.isPublic(productId)) {
            throw ApiException.notFound("Product not found");
        }
        if (!orders.hasBought(userId, productId)) {
            throw ApiException.forbidden("Only customers who bought this product can rate it");
        }
        Integer previous = record(productId, userId, stars);
        if (previous == null || previous != stars) {
            Map<String, Object> before = new HashMap<>();
            before.put("stars", previous);
            audit.record(AuditEvent.of(AuditAction.PRODUCT_RATED).on("product", productId)
                    .changing(Changes.diff(before, Map.of("stars", stars), POLICY)));
        }
        return new Rated(products.rating(productId).orElse(ProductRating.NONE), stars);
    }

    /** Writes the rating and the counters without the buyer check or audit (the demo seeder uses it too). */
    Integer record(String productId, String userId, int stars) {
        Integer previous = ratings.upsert(productId, userId, stars);
        if (previous == null || previous != stars) {
            products.applyRating(productId, previous == null ? 0 : previous, stars);
        }
        return previous;
    }

    /** Rebuilds a product's counters from its ratings, to repair the drift a crash between the two writes leaves. */
    public void recount(String productId) {
        int[] counts = ratings.countByStars(productId);
        int count = 0;
        long sum = 0;
        java.util.List<Integer> stars = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            count += counts[i];
            sum += (long) counts[i] * (i + 1);
            stars.add(counts[i]);
        }
        products.setRating(productId, new ProductRating(count, sum, stars));
    }
}
