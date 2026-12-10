package com.sixpack.rating.infra.mongo;

import com.sixpack.shared.tenant.TenantDocument;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/** One shopper's rating of one product; the unique index is what keeps it to one. */
@Document("product_ratings")
@CompoundIndex(name = "tenant_product_user", def = "{'tenantId': 1, 'productId': 1, 'userId': 1}", unique = true)
class RatingDocument extends TenantDocument {
    @Id
    String id;
    String productId;
    String userId;
    Integer stars;
    Instant createdAt;
    Instant updatedAt;
}
