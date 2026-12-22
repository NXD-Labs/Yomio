package com.code.DayTracker.controllers;

import com.code.DayTracker.dto.RecommendationPreferenceRequest;
import com.code.DayTracker.dto.RecommendationPreferenceResponse;
import com.code.DayTracker.dto.RecommendationResponse;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.services.RecommendationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.concurrent.CompletionException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.server.ResponseStatusException;

@Validated
@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {
    private final RecommendationService service;

    public RecommendationController(RecommendationService service) {
        this.service = service;
    }

    @GetMapping
    public DeferredResult<ResponseEntity<List<RecommendationResponse>>> list(
            @RequestParam(required = false) MediaType type,
            @RequestParam(required = false) @Size(max = 40) String genre,
            @RequestParam(required = false) @Size(max = 40) String status,
            @RequestParam(required = false) @Min(1) Integer maxLength,
            @RequestParam(defaultValue = "false") boolean includeFinished,
            Authentication auth) {
        Long userId = owner(auth);
        var response = new DeferredResult<ResponseEntity<List<RecommendationResponse>>>(10_000L);
        response.onTimeout(() -> response.setResult(pending()));
        boolean includeAdult = auth.getPrincipal() instanceof AppUser user && user.isShowAdultContent();
        var recommendations = includeAdult
                ? service.recommend(userId, type, genre, status, maxLength, includeFinished, true)
                : service.recommend(userId, type, genre, status, maxLength, includeFinished);
        recommendations.whenComplete((items, error) -> {
            if (error == null) {
                response.setResult(ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(items));
            } else {
                Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                if (cause instanceof RecommendationService.PendingException) response.setResult(pending());
                else response.setErrorResult(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Recommendations unavailable"));
            }
        });
        return response;
    }

    private ResponseEntity<List<RecommendationResponse>> pending() {
        return ResponseEntity.accepted().header(HttpHeaders.RETRY_AFTER, "4")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(List.of());
    }

    @PostMapping("/{mediaId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@PathVariable Long mediaId, Authentication auth) {
        service.dismiss(owner(auth), mediaId);
    }

    @GetMapping("/preferences")
    public RecommendationPreferenceResponse preferences(Authentication auth) {
        return service.preference(owner(auth));
    }

    @PutMapping("/preferences")
    public RecommendationPreferenceResponse preferences(@Valid @RequestBody RecommendationPreferenceRequest request, Authentication auth) {
        return service.savePreference(owner(auth), request);
    }

    private Long owner(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AppUser user && user.getId() != null) return user.getId();
        throw new AccessDeniedException("Authenticated owner required");
    }
}
