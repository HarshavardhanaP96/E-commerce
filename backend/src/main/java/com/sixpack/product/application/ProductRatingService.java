package com.sixpack.product.application;

import static com.sixpack.shared.config.CacheConfig.PRODUCTS_ADMIN;
import static com.sixpack.shared.config.CacheConfig.PRODUCTS_BY_ID;
import static com.sixpack.shared.config.CacheConfig.PRODUCTS_LATEST;

import com.sixpack.product.ProductRating;
import com.sixpack.product.ProductRatings;
import com.sixpack.product.domain.ProductRepository;
import java.util.Optional;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

@Service
class ProductRatingService implements ProductRatings {

    private final ProductRepository products;

    ProductRatingService(ProductRepository products) {
        this.products = products;
    }

    @Override
    public boolean isPublic(String productId) {
        return products.findById(productId).filter(p -> p.details().status().isPublic()).isPresent();
    }

    @Override
    @CacheEvict(cacheNames = {PRODUCTS_LATEST, PRODUCTS_ADMIN, PRODUCTS_BY_ID}, allEntries = true)
    public void applyRating(String productId, int oldStars, int newStars) {
        products.applyRating(productId, oldStars, newStars);
    }

    @Override
    @CacheEvict(cacheNames = {PRODUCTS_LATEST, PRODUCTS_ADMIN, PRODUCTS_BY_ID}, allEntries = true)
    public void setRating(String productId, ProductRating rating) {
        products.setRating(productId, rating);
    }

    @Override
    public Optional<ProductRating> rating(String productId) {
        return products.findById(productId).map(p -> p.details().rating());
    }
}
