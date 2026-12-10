package com.sixpack.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.sixpack.product.application.DemoCatalog;
import com.sixpack.rating.application.DemoRatings;
import com.sixpack.rating.application.RatingService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class RatingIntegrationTest extends IntegrationTest {

    @Autowired
    RatingService ratings;
    @Autowired
    DemoCatalog demoCatalog;
    @Autowired
    DemoRatings demoRatings;

    private ResultActions rate(String token, String productId, Object stars) throws Exception {
        MockHttpServletRequestBuilder req = post("/api/v1/product/" + productId + "/rating")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(stars == null ? Map.of() : Map.of("stars", stars)));
        if (token != null) {
            req.header("Authorization", bearer(token));
        }
        return mvc.perform(req);
    }

    private ResultActions review(String token, String productId, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/v1/product/" + productId + "/rating").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).header("Authorization", bearer(token)));
    }

    private JsonNode reviews(String productId, String token, String query) throws Exception {
        MockHttpServletRequestBuilder req = get("/api/v1/product/" + productId + "/reviews" + query);
        if (token != null) {
            req.header("Authorization", bearer(token));
        }
        return body(mvc.perform(req).andExpect(status().isOk()).andReturn());
    }

    private String buyer(String email, String productId) throws Exception {
        String token = register(email);
        placeOrder(token, productId);
        return token;
    }

    private Document product(String id) {
        return mongo.getCollection("products").find(new Document("_id", new ObjectId(id))).first();
    }

    private List<Integer> stars(String id) {
        return product(id).getList("ratingStars", Integer.class);
    }

    private long sum(String id) {
        return ((Number) product(id).get("ratingSum")).longValue();
    }

    private void clearCaches() {
        cacheManager.getCacheNames().forEach(n -> cacheManager.getCache(n).clear());
    }

    @Test
    void newRatingUpdatesAverageCountAndStars() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        String b = buyer("b@x.dev", id);

        rate(a, id, 5).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.rating.average").value(5.0)).andExpect(jsonPath("$.rating.count").value(1))
                .andExpect(jsonPath("$.myRating").value(5));
        rate(b, id, 2).andExpect(status().isOk()).andExpect(jsonPath("$.rating.average").value(3.5))
                .andExpect(jsonPath("$.rating.count").value(2))
                .andExpect(jsonPath("$.rating.stars.length()").value(5))
                .andExpect(jsonPath("$.rating.stars[1]").value(1)).andExpect(jsonPath("$.rating.stars[4]").value(1));

        assertThat(stars(id)).containsExactly(0, 1, 0, 0, 1);
        assertThat(product(id).getInteger("ratingCount")).isEqualTo(2);
        assertThat(sum(id)).isEqualTo(7);
    }

    @Test
    void changingARatingMovesItBetweenStarsWithoutChangingTheCount() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        rate(a, id, 5).andExpect(status().isOk());

        rate(a, id, 3).andExpect(status().isOk()).andExpect(jsonPath("$.rating.count").value(1))
                .andExpect(jsonPath("$.rating.average").value(3.0)).andExpect(jsonPath("$.myRating").value(3));

        assertThat(stars(id)).containsExactly(0, 0, 1, 0, 0);
        assertThat(mongo.getCollection("product_ratings").countDocuments()).isEqualTo(1);
    }

    @Test
    void sameStarsAgainChangesNothingAndIsNotAudited() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        rate(a, id, 4).andExpect(status().isOk());
        rate(a, id, 4).andExpect(status().isOk()).andExpect(jsonPath("$.rating.count").value(1))
                .andExpect(jsonPath("$.rating.average").value(4.0));

        assertThat(stars(id)).containsExactly(0, 0, 0, 1, 0);
        assertThat(auditEntries("PRODUCT_RATED")).hasSize(1);
    }

    @Test
    void manyDifferentUsersRatingAtOnceGiveExactCounters() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 100, "home");
        int n = 20;
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            tokens.add(buyer("u" + i + "@x.dev", id));
        }
        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String token = tokens.get(i);
            int stars = i % 5 + 1;
            jobs.add(() -> {
                rate(token, id, stars).andExpect(status().isOk());
                return stars;
            });
        }
        runConcurrently(jobs);

        assertThat(product(id).getInteger("ratingCount")).isEqualTo(n);
        assertThat(sum(id)).isEqualTo(4 * (1 + 2 + 3 + 4 + 5));
        assertThat(stars(id)).containsExactly(4, 4, 4, 4, 4);
        assertThat(mongo.getCollection("product_ratings").countDocuments()).isEqualTo(n);
    }

    @Test
    void theSameUserRatingConcurrentlyLeavesOneRatingAndMatchingCounters() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 10, "home");
        String a = buyer("a@x.dev", id);
        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            int stars = i % 5 + 1;
            jobs.add(() -> {
                rate(a, id, stars).andExpect(status().isOk());
                return stars;
            });
        }
        runConcurrently(jobs);

        List<Document> docs = mongo.getCollection("product_ratings").find().into(new ArrayList<>());
        assertThat(docs).hasSize(1);
        int finalStars = docs.get(0).getInteger("stars");
        assertThat(product(id).getInteger("ratingCount")).isEqualTo(1);
        assertThat(sum(id)).isEqualTo(finalStars);
        assertThat(stars(id).get(finalStars - 1)).isEqualTo(1);
        assertThat(stars(id).stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
    }

    private void runConcurrently(List<Callable<Integer>> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        try {
            for (Future<Integer> f : pool.invokeAll(jobs)) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void whoMayRateAndWhatIsRefused() throws Exception {
        String admin = adminToken();
        String id = createProduct(admin, "Lamp", 400, 50, "home");
        String other = createProduct(admin, "Desk", 900, 50, "home");
        String stranger = register("stranger@x.dev");
        String boughtOther = buyer("o@x.dev", other);

        rate(stranger, id, 5).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only customers who bought this product can rate it"));
        rate(boughtOther, id, 5).andExpect(status().isForbidden()); // bought something else
        rate(null, id, 5).andExpect(status().isUnauthorized());

        String buyer = buyer("b@x.dev", id);
        rate(buyer, id, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("stars: must be 1 to 5"));
        rate(buyer, id, 6).andExpect(status().isBadRequest());
        rate(buyer, id, null).andExpect(status().isBadRequest());
        rate(buyer, "000000000000000000000000", 5).andExpect(status().isNotFound());
        assertThat(mongo.getCollection("product_ratings").countDocuments()).isZero();
    }

    @Test
    void aRefundedOrderNoLongerCountsAsABuyer() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        mongo.getCollection("orders").updateMany(new Document(),
                new Document("$set", new Document("payment.status", "REFUNDED")));

        rate(a, id, 5).andExpect(status().isForbidden());
    }

    @Test
    void anUnpublishedProductCannotBeRated() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        mongo.getCollection("products").updateOne(new Document("_id", new ObjectId(id)),
                new Document("$set", new Document("status", "DRAFT")));

        rate(a, id, 5).andExpect(status().isNotFound());
    }

    @Test
    void recountRebuildsTheCountersFromTheRatings() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        rate(buyer("a@x.dev", id), id, 5).andExpect(status().isOk());
        rate(buyer("b@x.dev", id), id, 1).andExpect(status().isOk());
        mongo.getCollection("products").updateOne(new Document("_id", new ObjectId(id)),
                new Document("$set", new Document("ratingCount", 99).append("ratingSum", 1L)
                        .append("ratingStars", List.of(9, 9, 9, 9, 9))));

        ratings.recount(id);

        assertThat(product(id).getInteger("ratingCount")).isEqualTo(2);
        assertThat(sum(id)).isEqualTo(6);
        assertThat(stars(id)).containsExactly(1, 0, 0, 0, 1);
    }

    @Test
    void aRatingIsAuditedWithActorEntityAndOnlyTheStars() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        String aId = userId(a);
        rate(a, id, 4).andExpect(status().isOk());
        rate(a, id, 2).andExpect(status().isOk());

        List<Document> entries = auditEntries("PRODUCT_RATED");
        assertThat(entries).hasSize(2);
        Document latest = entries.get(0);
        assertThat(latest.getString("actorId")).isEqualTo(aId);
        assertThat(latest.getString("actorRole")).isEqualTo("USER");
        assertThat(latest.getString("entityType")).isEqualTo("product");
        assertThat(latest.getString("entityId")).isEqualTo(id);
        assertThat(latest.getList("changes", Document.class)).extracting(c -> c.getString("field"))
                .containsExactly("stars", "textChanged");
        assertThat(changeOf(latest, "textChanged").get("after")).isEqualTo(false);
        assertThat(changeOf(latest, "stars").get("before")).isEqualTo(4);
        assertThat(changeOf(latest, "stars").get("after")).isEqualTo(2);
        assertThat(latest.toJson()).doesNotContain(a).doesNotContain("a@x.dev");
        assertThat(changeOf(entries.get(1), "stars").get("before")).isNull();
    }

    @Test
    void productPageShowsMyRatingAndCanRateForASignedInBuyer() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        String fresh = buyer("f@x.dev", id);
        String stranger = register("s@x.dev");
        rate(a, id, 4).andExpect(status().isOk());

        mvc.perform(get("/api/v1/product/" + id).header("Authorization", bearer(a))).andExpect(status().isOk())
                .andExpect(jsonPath("$.product.myRating").value(4)).andExpect(jsonPath("$.product.canRate").value(true))
                .andExpect(jsonPath("$.product.rating.average").value(4.0))
                .andExpect(jsonPath("$.product.rating.count").value(1))
                .andExpect(jsonPath("$.product.rating.stars[3]").value(1))
                .andExpect(jsonPath("$.product.name").value("Lamp"));
        mvc.perform(get("/api/v1/product/" + id).header("Authorization", bearer(fresh))).andExpect(status().isOk())
                .andExpect(jsonPath("$.product.myRating").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.product.canRate").value(true));
        mvc.perform(get("/api/v1/product/" + id).header("Authorization", bearer(stranger)))
                .andExpect(jsonPath("$.product.myRating").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.product.canRate").value(false));
        mvc.perform(get("/api/v1/product/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.product.canRate").doesNotExist())
                .andExpect(jsonPath("$.product.myRating").doesNotExist())
                .andExpect(jsonPath("$.product.rating.count").value(1));
    }

    @Test
    void listsShowAverageAndCountAndAProductWithoutCountersReadsAsZero() throws Exception {
        String admin = adminToken();
        String rated = createProduct(admin, "Lamp", 400, 50, "home");
        String plain = createProduct(admin, "Desk", 900, 50, "home");
        rate(buyer("a@x.dev", rated), rated, 5).andExpect(status().isOk());
        rate(buyer("b@x.dev", rated), rated, 4).andExpect(status().isOk());
        assertThat(product(plain).containsKey("ratingCount")).isFalse(); // legacy shape: no counters at all
        clearCaches();

        for (String url : List.of("/api/v1/product/latest", "/api/v1/product/all", "/api/v1/product/admin-products")) {
            MockHttpServletRequestBuilder req = get(url);
            if (url.endsWith("admin-products")) {
                req.header("Authorization", bearer(admin));
            }
            JsonNode products = body(mvc.perform(req).andExpect(status().isOk()).andReturn()).get("products");
            assertThat(products.size()).isEqualTo(2);
            for (JsonNode p : products) {
                boolean isRated = p.get("_id").asText().equals(rated);
                assertThat(p.get("rating").get("count").asInt()).as(url).isEqualTo(isRated ? 2 : 0);
                assertThat(p.get("rating").get("average").asDouble()).isEqualTo(isRated ? 4.5 : 0.0);
                assertThat(p.get("rating").has("stars")).isFalse();
                assertThat(p.has("canRate")).isFalse();
                assertThat(p.get("name")).isNotNull(); // existing fields stay
            }
        }
    }

    @Test
    void demoRatingsSeedEachDemoProductOnceThroughTheCounters() {
        demoCatalog.seedIfEmpty();
        int seeded = demoRatings.seedIfMissing();
        long docs = mongo.getCollection("product_ratings").countDocuments();

        assertThat(seeded).isGreaterThanOrEqualTo(8);
        double total = 0;
        for (Document p : mongo.getCollection("products").find()) {
            String id = p.getObjectId("_id").toHexString();
            long n = mongo.getCollection("product_ratings").countDocuments(new Document("productId", id));
            assertThat(n).isBetween(3L, 40L);
            assertThat(p.getInteger("ratingCount")).isEqualTo((int) n);
            assertThat(p.getList("ratingStars", Integer.class).stream().mapToInt(Integer::intValue).sum())
                    .isEqualTo((int) n);
            total += ((Number) p.get("ratingSum")).doubleValue() / n;
        }
        assertThat(total / seeded).isGreaterThan(3.8);
        long withText = mongo.getCollection("product_ratings")
                .countDocuments(new Document("body", new Document("$ne", null)));
        assertThat(withText).isBetween(1L, docs - 1);
        assertThat(demoRatings.seedIfMissing()).isZero();
        assertThat(mongo.getCollection("product_ratings").countDocuments()).isEqualTo(docs);
    }

    @Test
    void demoRatingsSeededBeforeReviewsGetTextOnceWithoutChangingStarsOrCounters() {
        demoCatalog.seedIfEmpty();
        demoRatings.seedIfMissing();
        // An older demo store: ratings were seeded before review text existed.
        mongo.getCollection("product_ratings").updateMany(new Document(),
                new Document("$unset", new Document("title", "").append("body", "")));
        List<Document> before = mongo.getCollection("products").find().into(new ArrayList<>());
        long stars = mongo.getCollection("product_ratings").find().into(new ArrayList<>()).stream()
                .mapToLong(d -> d.getInteger("stars")).sum();

        assertThat(demoRatings.seedIfMissing()).isGreaterThanOrEqualTo(8);

        long withText = mongo.getCollection("product_ratings")
                .countDocuments(new Document("body", new Document("$ne", null)));
        assertThat(withText).isPositive();
        assertThat(mongo.getCollection("product_ratings").find().into(new ArrayList<>()).stream()
                .mapToLong(d -> d.getInteger("stars")).sum()).isEqualTo(stars);
        for (Document p : before) {
            Document now = mongo.getCollection("products").find(new Document("_id", p.get("_id"))).first();
            assertThat(now.get("ratingCount")).isEqualTo(p.get("ratingCount"));
            assertThat(now.get("ratingSum")).isEqualTo(p.get("ratingSum"));
        }
        assertThat(demoRatings.seedIfMissing()).isZero();
    }

    @Test
    void reviewTextIsTrimmedBlankBecomesNullAndOnlyStarsKeepsStoredText() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        review(a, id, Map.of("stars", 4, "title", "  Great  ", "body", " Works well\nreally ")).andExpect(status().isOk());
        Document d = mongo.getCollection("product_ratings").find().first();
        assertThat(d.getString("title")).isEqualTo("Great");
        assertThat(d.getString("body")).isEqualTo("Works well\nreally");

        rate(a, id, 5).andExpect(status().isOk());
        d = mongo.getCollection("product_ratings").find().first();
        assertThat(d.getString("title")).isEqualTo("Great");
        assertThat(d.getInteger("stars")).isEqualTo(5);

        review(a, id, Map.of("stars", 5, "title", "   ", "body", "")).andExpect(status().isOk());
        d = mongo.getCollection("product_ratings").find().first();
        assertThat(d.get("title")).isNull();
        assertThat(d.get("body")).isNull();
    }

    @Test
    void tooLongTitleOrBodyIsRejected() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        review(a, id, Map.of("stars", 4, "title", "x".repeat(101))).andExpect(status().isBadRequest());
        review(a, id, Map.of("stars", 4, "body", "x".repeat(2001))).andExpect(status().isBadRequest());
        review(a, id, Map.of("stars", 4, "title", "x".repeat(100), "body", "x".repeat(2000)))
                .andExpect(status().isOk());
    }

    @Test
    void nonBuyerStillCannotReview() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        review(register("s@x.dev"), id, Map.of("stars", 4, "body", "hi")).andExpect(status().isForbidden());
    }

    @Test
    void auditKeepsStarsAddsTextChangedAndNeverCopiesTheText() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        review(a, id, Map.of("stars", 4, "body", "secret-words")).andExpect(status().isOk());
        review(a, id, Map.of("stars", 4, "body", "secret-words")).andExpect(status().isOk()); // nothing changed
        review(a, id, Map.of("stars", 4, "body", "other-words")).andExpect(status().isOk()); // text only

        List<Document> entries = auditEntries("PRODUCT_RATED");
        assertThat(entries).hasSize(2);
        assertThat(changeOf(entries.get(0), "textChanged").get("after")).isEqualTo(true);
        assertThat(changeOf(entries.get(1), "textChanged").get("after")).isEqualTo(true);
        assertThat(entries.get(0).toJson()).doesNotContain("secret-words").doesNotContain("other-words");
        assertThat(entries.get(1).toJson()).doesNotContain("secret-words");
    }

    @Test
    void reviewsListNewestFirstOnlyWithTextMaskedAuthorsAndPaging() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String plain = buyer("plain@x.dev", id);
        rate(plain, id, 3).andExpect(status().isOk()); // stars only: not a review
        for (int i = 1; i <= 12; i++) {
            String t = buyer("u" + i + "@x.dev", id);
            review(t, id, Map.of("stars", 4, "title", "T" + i, "body", "B" + i)).andExpect(status().isOk());
            Thread.sleep(5);
        }
        JsonNode p1 = reviews(id, null, "?page=1");
        assertThat(p1.get("total").asInt()).isEqualTo(12);
        assertThat(p1.get("totalPages").asInt()).isEqualTo(2);
        assertThat(p1.get("page").asInt()).isEqualTo(1);
        assertThat(p1.get("reviews").size()).isEqualTo(10);
        assertThat(p1.get("reviews").get(0).get("title").asText()).isEqualTo("T12");
        assertThat(p1.get("reviews").get(0).get("author").asText()).isEqualTo("Test U.");
        assertThat(p1.get("reviews").get(0).get("verified").asBoolean()).isTrue();
        assertThat(p1.get("reviews").get(0).has("userId")).isFalse();
        assertThat(p1.get("mine").isNull()).isTrue();
        JsonNode p2 = reviews(id, null, "?page=2");
        assertThat(p2.get("reviews").size()).isEqualTo(2);
        assertThat(p2.get("reviews").get(1).get("title").asText()).isEqualTo("T1");
    }

    @Test
    void authorIsCustomerWhenTheAccountIsGoneAndMineAndNoStoreWhenSignedIn() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        String a = buyer("a@x.dev", id);
        String b = buyer("b@x.dev", id);
        review(a, id, Map.of("stars", 5, "title", "Mine", "body", "Body")).andExpect(status().isOk());
        review(b, id, Map.of("stars", 2, "title", "Other")).andExpect(status().isOk());
        mongo.getCollection("users").deleteOne(new Document("_id", new ObjectId(userId(b))));

        var res = mvc.perform(get("/api/v1/product/" + id + "/reviews").header("Authorization", bearer(a)))
                .andExpect(status().isOk()).andReturn();
        assertThat(res.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode j = body(res);
        assertThat(j.get("mine").get("stars").asInt()).isEqualTo(5);
        assertThat(j.get("mine").get("title").asText()).isEqualTo("Mine");
        assertThat(j.get("mine").get("body").asText()).isEqualTo("Body");
        assertThat(j.get("reviews").get(0).get("author").asText()).isEqualTo("Customer");
        assertThat(j.get("reviews").get(1).get("author").asText()).isEqualTo("Test U.");
    }

    @Test
    void reviewsAreScopedToTheTenant() throws Exception {
        String id = createProduct(adminToken(), "Lamp", 400, 50, "home");
        mongo.getCollection("product_ratings").insertOne(new Document("tenantId", "other-tenant")
                .append("productId", id).append("userId", "x").append("stars", 5).append("title", "Foreign")
                .append("createdAt", new java.util.Date()).append("updatedAt", new java.util.Date()));
        assertThat(reviews(id, null, "").get("total").asInt()).isZero();
    }
}
