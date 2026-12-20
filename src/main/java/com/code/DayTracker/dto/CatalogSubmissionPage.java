package com.code.DayTracker.dto;

import java.util.List;
import org.springframework.data.domain.Page;
import com.code.DayTracker.models.CatalogSubmission;

public record CatalogSubmissionPage(List<CatalogSubmissionResponse> items, int page, int totalPages, long totalItems) {
    public static CatalogSubmissionPage from(Page<CatalogSubmission> page) {
        return new CatalogSubmissionPage(page.map(CatalogSubmissionResponse::from).getContent(),
                page.getNumber(), page.getTotalPages(), page.getTotalElements());
    }
}
