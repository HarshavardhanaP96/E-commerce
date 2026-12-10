package com.sixpack.product.web;

import com.sixpack.product.application.ProductService.DetailsCommand;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import org.springframework.web.multipart.MultipartFile;

/** Optional multipart fields shared by product create and update. */
record ProductDetailsForm(
        @Size(max = 80) String slug,
        @Size(max = 60) String sku,
        @Size(max = 5000) String description,
        @Size(max = 60) String brand,
        @PositiveOrZero @DecimalMax("10000000") Double mrp,
        @DecimalMin("0") @DecimalMax("100") Double taxRate,
        @Pattern(regexp = "\\d{4,8}|") String hsn,
        @Pattern(regexp = "(?i)draft|active|archived|") String status,
        @Size(max = 20) List<@Size(max = 30) String> tags,
        @Size(max = 64) String categoryId,
        @Size(max = 56) String countryOfOrigin,
        @PositiveOrZero @jakarta.validation.constraints.Max(1_000_000) Integer lowStockThreshold,
        @Size(max = 10) List<MultipartFile> images) {

    DetailsCommand toCommand() {
        List<byte[]> files = images == null ? null : images.stream().map(Uploads::bytes)
                .filter(Objects::nonNull).toList();
        return new DetailsCommand(slug, sku, description, brand, mrp, taxRate, hsn, status, tags, categoryId,
                countryOfOrigin, lowStockThreshold, files);
    }
}
