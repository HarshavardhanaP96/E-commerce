package com.sixpack.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sixpack.product.application.DemoCatalog;
import com.sixpack.product.application.ProductService;
import com.sixpack.product.application.ProductService.DetailsCommand;
import com.sixpack.product.application.ProductService.ProductCommand;
import com.sixpack.product.domain.Product;
import com.sixpack.product.domain.ProductRepository;
import com.sixpack.storage.TestImages;
import java.util.List;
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
                    .andExpect(content().contentType("image/jpeg")); // opaque PNGs are re-encoded as JPEG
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

    @Autowired
    ProductRepository productRepository;
    @Autowired
    ProductService productService;
    @Test
    void everyDemoProductShowsFiveToTenPicturesWithSizes() throws Exception {
        demo.seedIfEmpty();

        for (Product p : productRepository.findAll()) {
            // the storefront gallery is the main photo followed by the gallery images
            assertThat(1 + p.details().images().size()).isBetween(5, 10);
            assertThat(p.details().images()).doesNotHaveDuplicates();
            for (String path : p.details().images()) {
                assertThat(path).matches(".*-1600\\.jpg");
                mvc.perform(get("/" + path.replace("-1600.", "-480.")))
                        .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
            }
        }
    }

    @Test
    void demoProductsUseTheBundledRealPhotos() {
        demo.seedIfEmpty();

        for (Product p : productRepository.findAll()) {
            int bundled = DemoCatalog.photos(p.name()).size();
            assertThat(bundled).as(p.name()).isBetween(5, 10);
            assertThat(p.details().tags()).contains(DemoCatalog.PHOTOS_TAG);
            assertThat(p.details().images()).as(p.name()).hasSize(bundled - 1);
        }
    }

    @Test
    void startupSwapsGeneratedPicturesOfAnOlderDemoStoreForRealPhotosOnce() {
        Product old = productService.create(new ProductCommand("Wool Beanie", 599.0, 5, "Accessories",
                TestImages.png(), new DetailsCommand(null, null, null, "6Pack Demo", null, null, null, null,
                        List.of("demo"), null, null, null, List.of(TestImages.png(), TestImages.png(),
                        TestImages.png(), TestImages.png(), TestImages.png()))));

        assertThat(demo.topUpGalleries()).isEqualTo(1);

        Product now = productRepository.findById(old.id()).orElseThrow();
        assertThat(now.photo()).isNotEqualTo(old.photo()).endsWith("-1600.jpg");
        assertThat(now.details().images()).hasSize(DemoCatalog.photos("Wool Beanie").size() - 1)
                .doesNotContainAnyElementsOf(old.details().images());
        assertThat(now.details().tags()).contains("demo", DemoCatalog.PHOTOS_TAG);
        assertThat(demo.topUpGalleries()).isZero();
    }

    @Test
    void uploadsAreServedAsOneYearImmutable() throws Exception {
        demo.seedIfEmpty();
        String photo = productRepository.findAll().get(0).photo();

        mvc.perform(get("/" + photo)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }

    @Test
    void topUpAddsImagesToDemoProductsWithFewerThanFiveAndLeavesOthersAlone() throws Exception {
        demo.seedIfEmpty();
        Product demoProduct = productRepository.findAll().get(0);
        productService.update(demoProduct.id(), new ProductCommand(null, null, null, null, null,
                new DetailsCommand(null, null, null, null, null, null, null, null, null, null, null, null,
                        List.of(TestImages.png()))));
        Product shopOwn = productService.create(new ProductCommand("Own", 10.0, 1, "x", TestImages.png(),
                new DetailsCommand(null, null, null, "Acme", null, null, null, null, null, null, null, null, null)));
        Product demoNoBrandMatch = productService.create(new ProductCommand("Other", 10.0, 1, "x",
                TestImages.png(), DetailsCommand.NONE));
        assertThat(productRepository.findById(demoProduct.id()).orElseThrow().details().images()).hasSize(1);

        int topped = demo.topUpGalleries();

        assertThat(topped).isEqualTo(1);
        assertThat(productRepository.findById(demoProduct.id()).orElseThrow().details().images())
                .hasSizeBetween(5, 10);
        assertThat(productRepository.findById(shopOwn.id()).orElseThrow().details().images()).isEmpty();
        assertThat(productRepository.findById(demoNoBrandMatch.id()).orElseThrow().details().images()).isEmpty();
        assertThat(demo.topUpGalleries()).isZero(); // idempotent
    }

    @Test
    void demoProductsGetFourToEightSpecsAndOlderOnesAreToppedUpOnce() {
        demo.seedIfEmpty();
        for (Product p : productRepository.findAll()) {
            assertThat(p.details().specifications()).hasSizeBetween(4, 8);
        }
        Product demoProduct = productRepository.findAll().get(0);
        productService.update(demoProduct.id(), new ProductCommand(null, null, null, null, null,
                new DetailsCommand(null, null, null, null, null, null, null, null, null, null, null, null, null,
                        List.of())));
        assertThat(productRepository.findById(demoProduct.id()).orElseThrow().details().specifications()).isEmpty();

        assertThat(demo.topUpSpecifications()).isEqualTo(1);

        assertThat(productRepository.findById(demoProduct.id()).orElseThrow().details().specifications())
                .hasSizeBetween(4, 8);
        assertThat(demo.topUpSpecifications()).isZero();
    }

    @Test
    void topUpIsAuditedAsTheSystem() throws Exception {
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        demo.seedIfEmpty();
        Product p = productRepository.findAll().get(0);
        productService.update(p.id(), new ProductCommand(null, null, null, null, null,
                new DetailsCommand(null, null, null, null, null, null, null, null, null, null, null, null,
                        List.of(TestImages.png()))));
        int updatesBefore = auditEntries("PRODUCT_UPDATED").size();

        demo.topUpGalleries();

        assertThat(auditEntries("PRODUCT_UPDATED")).hasSize(updatesBefore + 1);
        assertThat(auditEntries("PRODUCT_UPDATED").get(0).getString("actorRole")).isEqualTo("SYSTEM");
    }
}
