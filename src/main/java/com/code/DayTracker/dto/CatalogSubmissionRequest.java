package com.code.DayTracker.dto;

import com.code.DayTracker.models.MediaType;
import jakarta.validation.constraints.*;

public record CatalogSubmissionRequest(
        @NotBlank @Size(max = 180) String title,
        @NotNull MediaType type,
        @NotBlank @Size(max = 4000) String description,
        @Size(max = 500) String coverImage,
        @Size(max = 1000) String referenceUrl,
        @NotBlank @Pattern(regexp = "RELEASING|FINISHED|NOT_YET_RELEASED|CANCELLED|HIATUS") String status,
        @Min(1) @Max(9999999) Integer totalUnits,
        @Min(0) @Max(9999999) Integer latestReleasedUnit,
        @Min(1800) @Max(2100) Integer startYear,
        Boolean adultContent
) {
    public CatalogSubmissionRequest(String title, MediaType type, String description, String coverImage,
                                    String referenceUrl, String status, Integer totalUnits, Integer latestReleasedUnit,
                                    Integer startYear) {
        this(title, type, description, coverImage, referenceUrl, status, totalUnits, latestReleasedUnit, startYear, false);
    }
}
