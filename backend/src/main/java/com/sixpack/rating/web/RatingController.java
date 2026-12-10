package com.sixpack.rating.web;

import com.sixpack.product.ProductRating;
import com.sixpack.rating.application.RatingService;
import com.sixpack.rating.application.RatingService.Rated;
import com.sixpack.rating.application.RatingService.ReviewPage;
import com.sixpack.rating.domain.RatingRepository;
import com.sixpack.shared.security.AuthUser;
import com.sixpack.shared.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/product")
class RatingController {

    private static final String MESSAGE = "must be 1 to 5";

    record RatingRequest(@NotNull(message = MESSAGE) @Min(value = 1, message = MESSAGE)
                         @Max(value = 5, message = MESSAGE) Integer stars,
                         @Size(max = 100, message = "must be at most 100 characters") String title,
                         @Size(max = 2000, message = "must be at most 2000 characters") String body) {
    }

    /** Trimmed; null (not sent) stays null so stored text is kept, blank becomes "" so it is cleared. */
    private static String text(String value) {
        return value == null ? null : value.trim();
    }

    private final RatingService service;

    RatingController(RatingService service) {
        this.service = service;
    }

    @PostMapping("/{id}/rating")
    Map<String, Object> rate(@PathVariable String id, @Valid @RequestBody RatingRequest request,
                             @AuthenticationPrincipal Jwt jwt) {
        Rated rated = service.rate(AuthUser.from(jwt).id(), id, request.stars(), text(request.title()), text(request.body()));
        ProductRating r = rated.rating();
        Map<String, Object> rating = new LinkedHashMap<>();
        rating.put("average", r.average());
        rating.put("count", r.count());
        rating.put("stars", r.stars());
        return ApiResponse.of("rating", rating, "myRating", rated.myRating());
    }

    @GetMapping("/{id}/reviews")
    ResponseEntity<Map<String, Object>> reviews(@PathVariable String id, @RequestParam(defaultValue = "1") int page,
                                                @AuthenticationPrincipal Jwt jwt) {
        ReviewPage r = service.reviews(jwt == null ? null : AuthUser.from(jwt).id(), id, page);
        Map<String, Object> body = ApiResponse.of("reviews", r.reviews(), "page", r.page());
        body.put("totalPages", r.totalPages());
        body.put("total", r.total());
        body.put("mine", r.mine() == null ? null : mine(r.mine()));
        ResponseEntity.BodyBuilder res = ResponseEntity.ok();
        if (jwt != null) {
            res.cacheControl(CacheControl.noStore());
        }
        return res.body(body);
    }

    private static Map<String, Object> mine(RatingRepository.Entry e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stars", e.stars());
        m.put("title", e.title());
        m.put("body", e.body());
        return m;
    }
}
