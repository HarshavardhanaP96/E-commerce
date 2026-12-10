package com.sixpack.rating.infra.mongo;

import com.sixpack.rating.domain.RatingRepository;
import com.sixpack.shared.tenant.TenantMongo;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
class MongoRatingRepository implements RatingRepository {

    private static final String COLLECTION = "product_ratings";

    private final TenantMongo mongo;

    MongoRatingRepository(TenantMongo mongo) {
        this.mongo = mongo;
    }

    @Override
    public Integer upsert(String productId, String userId, int stars) {
        Instant now = Instant.now();
        Update update = new Update().set("stars", stars).set("updatedAt", now).setOnInsert("createdAt", now);
        FindAndModifyOptions returnPrevious = FindAndModifyOptions.options().upsert(true).returnNew(false);
        try {
            return previous(productId, userId, update, returnPrevious);
        } catch (DuplicateKeyException e) {
            // Two first-time upserts raced on the unique index; the loser now updates the winner's row.
            return previous(productId, userId, update, returnPrevious);
        }
    }

    private Integer previous(String productId, String userId, Update update, FindAndModifyOptions options) {
        return mongo.findAndModify(mine(productId, userId), update, options, RatingDocument.class)
                .map(d -> d.stars).orElse(null);
    }

    @Override
    public Integer find(String productId, String userId) {
        return mongo.findOne(mine(productId, userId), RatingDocument.class).map(d -> d.stars).orElse(null);
    }

    @Override
    public boolean anyFor(String productId) {
        return mongo.exists(Query.query(Criteria.where("productId").is(productId)), RatingDocument.class);
    }

    @Override
    public int[] countByStars(String productId) {
        int[] counts = new int[5];
        mongo.aggregate(List.of(Aggregation.match(Criteria.where("productId").is(productId)),
                        Aggregation.group("stars").count().as("n")), COLLECTION, org.bson.Document.class)
                .forEach(row -> counts[row.getInteger("_id") - 1] = row.getInteger("n"));
        return counts;
    }

    private static Query mine(String productId, String userId) {
        return Query.query(Criteria.where("productId").is(productId).and("userId").is(userId));
    }
}
