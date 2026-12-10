package com.sixpack.product.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.sixpack.product.ProductRating;
import com.sixpack.product.ProductRatingLookup.Mine;
import com.sixpack.product.domain.Product;
import com.sixpack.product.domain.ProductDetails;
import com.sixpack.product.domain.ProductSpec;
import com.sixpack.product.domain.ProductVariants;
import com.sixpack.product.domain.SizeChart;
import java.time.Instant;
import java.util.List;

record ProductView(@JsonProperty("_id") String id, String name, String photo, double price, int stock,
                   String category, Instant createdAt, String slug, String sku, String description, String brand,
                   Double mrp, Double taxRate, String hsn, String status, List<String> tags, List<String> images,
                   String categoryId, String countryOfOrigin, VariantsView variants, Integer lowStockThreshold,
                   int lowStockAt, SizeChartView sizeChart, RatingView rating, List<ProductSpec> specifications,
                   @JsonUnwrapped Mine mine) {

    /** @param stars ratings per star 1..5; only on the details response */
    record RatingView(double average, int count, @JsonInclude(JsonInclude.Include.NON_NULL) List<Integer> stars) {
    }

    /** Null when the product has no size guide. */
    record SizeChartView(List<String> columns, List<List<String>> rows, String note) {
        static SizeChartView from(SizeChart c) {
            return c.isEmpty() ? null : new SizeChartView(c.columns(), c.rows(), c.note());
        }
    }

    record VariantsView(List<AxisView> axes, List<VariantView> items) {
        static VariantsView from(ProductVariants v) {
            return new VariantsView(
                    v.axes().stream().map(a -> new AxisView(a.name(), a.type().name(), a.values().stream()
                            .map(x -> new ValueView(x.label(), x.hex(), x.images())).toList())).toList(),
                    v.items().stream().map(i -> new VariantView(i.id(), i.sku(), i.label(),
                            i.options().stream().map(o -> new ChoiceView(o.name(), o.value())).toList(), i.price(),
                            i.mrp(), i.stock(), i.status().name())).toList());
        }
    }

    record AxisView(String name, String type, List<ValueView> values) {
    }

    record ValueView(String label, String hex, List<String> images) {
    }

    record VariantView(String id, String sku, String label, List<ChoiceView> options, double price, Double mrp,
                       int stock, String status) {
    }

    record ChoiceView(String name, String value) {
    }

    /** @param lowStockDefault the store-wide threshold, used when the product has none of its own */
    static ProductView from(Product p, int lowStockDefault) {
        ProductDetails d = p.details();
        return new ProductView(p.id(), p.name(), p.photo(), p.price(), p.stock(), p.category(), p.createdAt(),
                d.slug(), d.sku(), d.description(), d.brand(), d.mrp(), d.taxRate(), d.hsn(), d.status().name(),
                d.tags(), d.images(), d.categoryId(), d.countryOfOrigin(), VariantsView.from(d.variants()),
                d.lowStockThreshold(), d.lowStockAt(lowStockDefault), SizeChartView.from(d.sizeChart()),
                new RatingView(d.rating().average(), d.rating().count(), null), d.specifications(), null);
    }

    /** The product page: adds the per-star counts and, for a signed-in shopper, their own rating and whether they may rate. */
    static ProductView detailed(Product p, int lowStockDefault, Mine mine) {
        ProductView v = from(p, lowStockDefault);
        ProductRating r = p.details().rating();
        return new ProductView(v.id, v.name, v.photo, v.price, v.stock, v.category, v.createdAt, v.slug, v.sku,
                v.description, v.brand, v.mrp, v.taxRate, v.hsn, v.status, v.tags, v.images, v.categoryId,
                v.countryOfOrigin, v.variants, v.lowStockThreshold, v.lowStockAt, v.sizeChart,
                new RatingView(r.average(), r.count(), r.stars()), v.specifications, mine);
    }
}
