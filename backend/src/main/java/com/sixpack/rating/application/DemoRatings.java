package com.sixpack.rating.application;

import com.sixpack.product.CatalogReads;
import com.sixpack.rating.domain.RatingRepository;
import com.sixpack.shared.tenant.DefaultTenant;
import com.sixpack.shared.tenant.TenantContext;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Local/dev only (same flag as the demo catalog, and it runs after it): gives each demo product 3 to 40 ratings from
 * synthetic shoppers, mostly 4 and 5 stars. Goes through the counter path, then recounts each product once.
 * A product that already has ratings is only given the demo review text it was seeded without (older stores).
 */
@Component
@Order(20)
public class DemoRatings implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoRatings.class);
    private static final String DEMO_BRAND = "6Pack Demo";
    /** Cumulative chance of 1..5 stars: 3%, 5%, 12%, 35%, 45%. */
    private static final int[] CUMULATIVE = {3, 8, 20, 55, 100};

    /** Short demo reviews per star count: {title, body}. */
    private static final String[][][] TEXTS = {
            {{"Broke quickly", "Stopped working after two weeks.\nNot what I expected."},
                    {"Disappointed", "The quality is well below the photos."}},
            {{"Not great", "It does the job but feels cheap."}, {"Meh", "Arrived late and the finish was scuffed."}},
            {{"Okay for the price", "Decent, nothing special. Fine for occasional use."},
                    {"Average", "Works as described, packaging could be better."}},
            {{"Good buy", "Solid build and quick delivery. Would buy again."},
                    {"Happy with it", "Looks good and works well.\nA small scratch on arrival, otherwise great."}},
            {{"Love it", "Exactly what I wanted, great quality for the money."},
                    {"Excellent", "Better than expected. Highly recommended!"},
                    {"Five stars", "Fast shipping and it feels premium."}}};

    private final boolean enabled;
    private final CatalogReads catalog;
    private final RatingRepository ratings;
    private final RatingService service;
    private final DefaultTenant defaultTenant;

    DemoRatings(@Value("${app.products.demo-catalog:false}") boolean enabled, CatalogReads catalog,
                RatingRepository ratings, RatingService service, DefaultTenant defaultTenant) {
        this.enabled = enabled;
        this.catalog = catalog;
        this.ratings = ratings;
        this.service = service;
        this.defaultTenant = defaultTenant;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (enabled) {
            seedIfMissing();
        }
    }

    /** Rates every demo product that has no ratings yet, or adds missing review text; returns how many changed. */
    public int seedIfMissing() {
        return TenantContext.callAs(defaultTenant.get(), () -> {
            Set<String> demoProducts = new LinkedHashSet<>();
            catalog.forEachListing(10_000, l -> {
                if (DEMO_BRAND.equals(l.brand())) {
                    demoProducts.add(l.productId());
                }
            });
            int seeded = 0;
            for (String productId : demoProducts) {
                if (!ratings.anyFor(productId)) {
                    rateProduct(productId, false);
                    seeded++;
                } else if (ratings.reviews(productId, 1, 1).total() == 0 && rateProduct(productId, true) > 0) {
                    seeded++;
                }
            }
            if (seeded > 0) {
                log.info("Demo ratings: rated {} products", seeded);
            }
            return seeded;
        });
    }

    /**
     * Seeds the product's demo ratings. With {@code textOnly} it replays the same raters and only adds text to an
     * existing demo rating that still has the replayed stars, so counters never move. Returns ratings written.
     */
    private int rateProduct(String productId, boolean textOnly) {
        Random random = new Random(productId.hashCode()); // the same product always gets the same demo ratings
        int raters = 3 + random.nextInt(38);
        int written = 0;
        for (int n = 1; n <= raters; n++) {
            int stars = stars(random.nextInt(100));
            String[] text = random.nextInt(100) < 35 ? TEXTS[stars - 1][random.nextInt(TEXTS[stars - 1].length)] : null;
            String rater = "demo-rater-" + n;
            if (textOnly) {
                RatingRepository.Entry entry = text == null ? null : ratings.findEntry(productId, rater);
                if (entry == null || entry.stars() == null || entry.stars() != stars) {
                    continue;
                }
            }
            service.record(productId, rater, stars, text == null ? null : text[0], text == null ? null : text[1]);
            written++;
        }
        if (!textOnly) {
            service.recount(productId);
        }
        return written;
    }

    private static int stars(int roll) {
        for (int i = 0; i < CUMULATIVE.length; i++) {
            if (roll < CUMULATIVE[i]) {
                return i + 1;
            }
        }
        return 5;
    }
}
