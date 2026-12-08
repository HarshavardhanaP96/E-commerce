package com.sixpack.product.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param variantsEnabled platform default for the {@code variants} feature (see {@code app.features.defaults}); on by
 *                        default now that checkout, orders, the storefront and the admin editor all support variants.
 *                        A store can override it; the gate itself reads {@link com.sixpack.shared.tenant.TenantFeatures}.
 * @param demoCatalog     local/dev only: fill an empty default store with demo products at startup ({@link DemoCatalog}).
 *                        Off unless {@code DEMO_CATALOG=true}; only the local Docker Compose file sets it.
 */
@ConfigurationProperties("app.products")
public record ProductProperties(boolean variantsEnabled, boolean demoCatalog) {
}
