package com.sixpack.product.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sixpack.product.application.ProductService.DetailsCommand;
import com.sixpack.product.domain.ProductSpec;
import com.sixpack.shared.ApiException;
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
        @Size(max = 10) List<MultipartFile> images,
        String specifications) {

    private static final ObjectMapper JSON = new ObjectMapper();

    DetailsCommand toCommand() {
        List<byte[]> files = images == null ? null : images.stream().map(Uploads::bytes)
                .filter(Objects::nonNull).toList();
        return new DetailsCommand(slug, sku, description, brand, mrp, taxRate, hsn, status, tags, categoryId,
                countryOfOrigin, lowStockThreshold, files, specs());
    }

    /** Null when the field is absent (keep the stored list); otherwise the parsed JSON list, possibly empty. */
    private List<ProductSpec> specs() {
        if (specifications == null) {
            return null;
        }
        try {
            return JSON.readValue(specifications, new TypeReference<List<ProductSpec>>() { });
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("specifications: must be a list of {name, value}");
        }
    }
}
