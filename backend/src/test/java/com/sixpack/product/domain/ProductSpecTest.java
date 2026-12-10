package com.sixpack.product.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sixpack.shared.ApiException;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ProductSpecTest {

    @Test
    void trimsDropsBlankEntriesAndKeepsOrder() {
        List<ProductSpec> out = ProductSpec.normalize(List.of(new ProductSpec(" Material ", " Cotton "),
                new ProductSpec(" ", " "), new ProductSpec("", ""), new ProductSpec("Fit", "Relaxed")));

        assertThat(out).containsExactly(new ProductSpec("Material", "Cotton"), new ProductSpec("Fit", "Relaxed"));
        assertThat(ProductSpec.normalize(null)).isEmpty();
    }

    @Test
    void rejectsHalfFilledRowsLongTextTooManyAndDuplicates() {
        assertBad(List.of(new ProductSpec("Material", " ")), "value");
        assertBad(List.of(new ProductSpec(" ", "Cotton")), "name");
        assertBad(List.of(new ProductSpec("n".repeat(61), "v")), "60");
        assertBad(List.of(new ProductSpec("n", "v".repeat(301))), "300");
        assertBad(List.of(new ProductSpec("Fit", "a"), new ProductSpec(" fit ", "b")), "listed twice");
        assertBad(IntStream.rangeClosed(1, 31).mapToObj(i -> new ProductSpec("n" + i, "v")).toList(), "30");
        assertThat(ProductSpec.normalize(IntStream.rangeClosed(1, 30)
                .mapToObj(i -> new ProductSpec("n" + i, "v")).toList())).hasSize(30);
    }

    private static void assertBad(List<ProductSpec> specs, String mention) {
        assertThatThrownBy(() -> ProductSpec.normalize(specs)).isInstanceOf(ApiException.class)
                .hasMessageContaining("specifications").hasMessageContaining(mention);
    }
}
