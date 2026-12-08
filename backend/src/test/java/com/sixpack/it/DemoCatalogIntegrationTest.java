package com.sixpack.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sixpack.product.application.DemoCatalog;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

class DemoCatalogIntegrationTest extends IntegrationTest {

    @Autowired
    DemoCatalog demo;

    @Test
    void offByDefaultSoStartupLeavesTheStoreEmpty() throws Exception {
        demo.run(new DefaultApplicationArguments());

        assertThat(mongo.getCollection("products").countDocuments()).isZero();
    }

    @Test
    void seedsCategoriesAndProductsWithServableImages() throws Exception {
        int created = demo.seedIfEmpty();

        assertThat(created).isGreaterThanOrEqualTo(8);
        assertThat(mongo.getCollection("categories").countDocuments()).isGreaterThanOrEqualTo(3);
        mvc.perform(get("/api/v1/product/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products.length()").value(org.hamcrest.Matchers.greaterThan(0)));

        for (Document p : mongo.getCollection("products").find()) {
            String photo = p.getString("photo");
            assertThat(photo).startsWith("uploads/");
            assertThat(p.getString("category")).isNotBlank();
            mvc.perform(get("/" + photo))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"));
        }
    }

    @Test
    void doesNothingWhenTheStoreAlreadyHasProducts() {
        demo.seedIfEmpty();
        long before = mongo.getCollection("products").countDocuments();

        assertThat(demo.seedIfEmpty()).isZero();
        assertThat(mongo.getCollection("products").countDocuments()).isEqualTo(before);
    }

    @Test
    void seededProductsAreAuditedAsTheSystem() {
        // The test runner binds a mock request to every test; startup has none, which is what makes the actor SYSTEM.
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        int created = demo.seedIfEmpty();

        assertThat(auditEntries("PRODUCT_CREATED")).hasSize(created)
                .extracting(e -> e.getString("actorRole")).containsOnly("SYSTEM");
    }
}
