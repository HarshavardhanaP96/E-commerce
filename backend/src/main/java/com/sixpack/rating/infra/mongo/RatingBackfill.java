package com.sixpack.rating.infra.mongo;

import com.sixpack.shared.tenant.BackfillTarget;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RatingBackfill {

    @Bean
    BackfillTarget ratingsBackfill() {
        return () -> "product_ratings";
    }
}
