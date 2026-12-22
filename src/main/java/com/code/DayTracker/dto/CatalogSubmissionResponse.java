package com.code.DayTracker.dto;

import com.code.DayTracker.models.CatalogSubmission;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import java.time.Instant;

public record CatalogSubmissionResponse(
        Long id, String username, String title, MediaType type, String description, String coverImage,
        String referenceUrl, String status, Integer totalUnits, Integer latestReleasedUnit, Integer startYear,
        ReviewStatus reviewStatus, Instant createdAt, Instant reviewedAt, Long catalogMediaId,
        String rejectionReason, long version, boolean adultContent
) {
    public static CatalogSubmissionResponse from(CatalogSubmission submission) {
        return new CatalogSubmissionResponse(submission.getId(), submission.getUser().getUsername(),
                submission.getTitle(), submission.getType(), submission.getDescription(), submission.getCoverImage(),
                submission.getReferenceUrl(), submission.getStatus(), submission.getTotalUnits(),
                submission.getLatestReleasedUnit(), submission.getStartYear(), submission.getReviewStatus(),
                submission.getCreatedAt(), submission.getReviewedAt(),
                submission.getCatalogMedia() == null ? null : submission.getCatalogMedia().getId(),
                submission.getRejectionReason(), submission.getVersion(), submission.isAdultContent());
    }
}
