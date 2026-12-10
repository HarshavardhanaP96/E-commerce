package com.sixpack.rating.web;

import com.sixpack.product.ProductRating;
import com.sixpack.rating.application.RatingService;
import com.sixpack.rating.application.RatingService.Rated;
import com.sixpack.shared.security.AuthUser;
import com.sixpack.shared.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/product")
class RatingController {

    private static final String MESSAGE = "must be 1 to 5";

    record RatingRequest(@NotNull(message = MESSAGE) @Min(value = 1, message = MESSAGE)
                         @Max(value = 5, message = MESSAGE) Integer stars) {
    }

    private final RatingService service;

    RatingController(RatingService service) {
        this.service = service;
    }

    @PostMapping("/{id}/rating")
    Map<String, Object> rate(@PathVariable String id, @Valid @RequestBody RatingRequest request,
                             @AuthenticationPrincipal Jwt jwt) {
        Rated rated = service.rate(AuthUser.from(jwt).id(), id, request.stars());
        ProductRating r = rated.rating();
        Map<String, Object> rating = new LinkedHashMap<>();
        rating.put("average", r.average());
        rating.put("count", r.count());
        rating.put("stars", r.stars());
        return ApiResponse.of("rating", rating, "myRating", rated.myRating());
    }
}
