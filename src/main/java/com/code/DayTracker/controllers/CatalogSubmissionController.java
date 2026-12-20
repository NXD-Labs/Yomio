package com.code.DayTracker.controllers;

import com.code.DayTracker.dto.CatalogSubmissionPage;
import com.code.DayTracker.dto.CatalogSubmissionRequest;
import com.code.DayTracker.dto.CatalogSubmissionResponse;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.services.CatalogSubmissionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
public class CatalogSubmissionController {
    private final CatalogSubmissionService service;

    public CatalogSubmissionController(CatalogSubmissionService service) {
        this.service = service;
    }

    @PostMapping("/api/catalog-submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogSubmissionResponse submit(@Valid @RequestBody CatalogSubmissionRequest request, Principal principal) {
        return service.submit(principal.getName(), request);
    }

    @GetMapping("/api/catalog-submissions")
    public CatalogSubmissionPage mine(Principal principal, @RequestParam(defaultValue = "0") @Min(0) int page,
                                      @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
                                      @RequestParam(required = false) @Size(max = 180) String query,
                                      @RequestParam(required = false) MediaType type,
                                      @RequestParam(required = false) ReviewStatus status) {
        return service.mine(principal.getName(), page, size, query, type, status);
    }

    @GetMapping("/api/admin/catalog-submissions")
    public CatalogSubmissionPage pending(@RequestParam(defaultValue = "0") @Min(0) int page,
                                         @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
                                         @RequestParam(required = false) @Size(max = 180) String query,
                                         @RequestParam(required = false) MediaType type) {
        return service.pending(page, size, query, type);
    }

    @GetMapping("/api/admin/catalog-submissions/count")
    public Map<String, Long> count() {
        return Map.of("pending", service.pendingCount());
    }

    @PutMapping("/api/admin/catalog-submissions/{id}")
    public CatalogSubmissionResponse edit(@PathVariable Long id, @RequestParam @Min(0) long version,
                                           @Valid @RequestBody CatalogSubmissionRequest request) {
        return service.edit(id, version, request);
    }

    @PatchMapping("/api/admin/catalog-submissions/{id}/review")
    public CatalogSubmissionResponse review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        return service.review(id, request.decision(), request.rejectionReason(), request.version());
    }

    public record ReviewRequest(@NotNull ReviewStatus decision, @Size(max = 1000) String rejectionReason,
                                @Min(0) Long version) {}
}
