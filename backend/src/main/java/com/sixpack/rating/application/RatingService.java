package com.sixpack.rating.application;

import com.sixpack.audit.AuditAction;
import com.sixpack.audit.AuditEvent;
import com.sixpack.audit.AuditTrail;
import com.sixpack.audit.Changes;
import com.sixpack.order.PaidOrders;
import com.sixpack.product.ProductRating;
import com.sixpack.product.ProductRatings;
import com.sixpack.rating.domain.RatingRepository;
import com.sixpack.rating.domain.RatingRepository.Entry;
import com.sixpack.shared.ApiException;
import com.sixpack.user.UserDirectory;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class RatingService {

    /** Only the stars are ever logged: who rated is the entry's actor, and nothing about the shopper is copied. */
    private static final Changes.FieldPolicy POLICY = Changes.policy(java.util.List.of("stars", "textChanged"), java.util.List.of());

    public record Rated(ProductRating rating, int myRating) {
    }

    public static final int PAGE_SIZE = 10;

    /** One public review; the reviewer is only a masked display name. */
    public record Review(String id, int stars, String title, String body, String author, boolean verified,
                         java.time.Instant createdAt, java.time.Instant updatedAt) {
    }

    public record ReviewPage(java.util.List<Review> reviews, int page, int totalPages, long total, Entry mine) {
    }

    private final RatingRepository ratings;
    private final ProductRatings products;
    private final PaidOrders orders;
    private final AuditTrail audit;
    private final UserDirectory users;

    RatingService(RatingRepository ratings, ProductRatings products, PaidOrders orders, AuditTrail audit,
                  UserDirectory users) {
        this.users = users;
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
    public Rated rate(String userId, String productId, int stars, String title, String body) {
        if (!products.isPublic(productId)) {
            throw ApiException.notFound("Product not found");
        }
        if (!orders.hasBought(userId, productId)) {
            throw ApiException.forbidden("Only customers who bought this product can rate it");
        }
        Entry previous = record(productId, userId, stars, title, body);
        boolean textChanged = !same(title, previous == null ? null : previous.title())
                || !same(body, previous == null ? null : previous.body());
        if (previous == null || previous.stars() != stars || textChanged) {
            Map<String, Object> before = new HashMap<>();
            before.put("stars", previous == null ? null : previous.stars());
            // The review text itself is never copied into the audit log, only whether it changed.
            audit.record(AuditEvent.of(AuditAction.PRODUCT_RATED).on("product", productId)
                    .changing(Changes.diff(before, Map.of("stars", stars, "textChanged", textChanged), POLICY)));
        }
        return new Rated(products.rating(productId).orElse(ProductRating.NONE), stars);
    }

    /** One page of written reviews, with the signed-in shopper's own rating when there is one. */
    public ReviewPage reviews(String userId, String productId, int page) {
        if (!products.isPublic(productId)) {
            throw ApiException.notFound("Product not found");
        }
        int p = Math.max(1, page);
        RatingRepository.RowPage rows = ratings.reviews(productId, p, PAGE_SIZE);
        Map<String, String> names = users.namesByIds(
                rows.rows().stream().map(RatingRepository.Row::userId).collect(java.util.stream.Collectors.toSet()));
        java.util.List<Review> out = rows.rows().stream()
                .map(r -> new Review(r.id(), r.stars(), r.title(), r.body(), author(names.get(r.userId())), true,
                        r.createdAt(), r.updatedAt()))
                .toList();
        Entry mine = userId == null ? null : ratings.findEntry(productId, userId);
        return new ReviewPage(out, p, (int) ((rows.total() + PAGE_SIZE - 1) / PAGE_SIZE), rows.total(), mine);
    }

    /** "Asha Kumar" becomes "Asha K."; an unknown or blank name becomes "Customer". */
    static String author(String name) {
        String[] parts = name == null ? new String[0] : name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "Customer";
        }
        return parts.length == 1 ? parts[0]
                : parts[0] + " " + parts[parts.length - 1].substring(0, 1).toUpperCase() + ".";
    }

    /** True when the sent field leaves the stored text as it is; null (not sent) always does. */
    private static boolean same(String sent, String stored) {
        return sent == null || java.util.Objects.equals(sent.isEmpty() ? null : sent, stored);
    }

    /** Writes the rating and the counters without the buyer check or audit (the demo seeder uses it too). */
    Entry record(String productId, String userId, int stars, String title, String body) {
        Entry previous = ratings.upsert(productId, userId, stars, title, body);
        if (previous == null || previous.stars() != stars) {
            products.applyRating(productId, previous == null ? 0 : previous.stars(), stars);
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
