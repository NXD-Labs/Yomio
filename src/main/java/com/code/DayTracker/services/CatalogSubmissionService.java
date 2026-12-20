package com.code.DayTracker.services;

import com.code.DayTracker.dto.CatalogSubmissionPage;
import com.code.DayTracker.dto.CatalogSubmissionRequest;
import com.code.DayTracker.dto.CatalogSubmissionResponse;
import com.code.DayTracker.exceptions.ConflictException;
import com.code.DayTracker.exceptions.ResourceNotFoundException;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.CatalogSubmission;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import com.code.DayTracker.repositories.CatalogSubmissionRepository;
import com.code.DayTracker.repositories.UserRepository;
import java.net.URI;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogSubmissionService {
    private final CatalogSubmissionRepository submissions;
    private final CatalogMediaRepository catalog;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public CatalogSubmissionService(CatalogSubmissionRepository submissions, CatalogMediaRepository catalog,
                                    UserRepository users, ApplicationEventPublisher events) {
        this.submissions = submissions;
        this.catalog = catalog;
        this.users = users;
        this.events = events;
    }

    @Transactional
    public CatalogSubmissionResponse submit(String username, CatalogSubmissionRequest request) {
        var user = users.findByUsername(username).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String title = request.title().strip();
        String cover = validateUrl(request.coverImage());
        String reference = validateUrl(request.referenceUrl());
        Integer total = request.type() == MediaType.MOVIE ? Integer.valueOf(1) : request.totalUnits();
        Integer latest = "FINISHED".equals(request.status()) ? total : request.latestReleasedUnit();
        if (total != null && latest != null && latest > total) {
            throw new IllegalArgumentException("Published units cannot exceed the total");
        }
        checkCatalog(title, request.type());
        if (submissions.existsByTypeAndTitleIgnoreCaseAndReviewStatus(request.type(), title, ReviewStatus.PENDING)) {
            throw new ConflictException("This title is already awaiting review");
        }
        var submission = new CatalogSubmission(user, title, request.type(), request.description().strip(), cover,
                reference, request.status(), total, latest, request.startYear());
        try {
            submissions.saveAndFlush(submission);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("This title is already awaiting review");
        }
        events.publishEvent(new CatalogSubmissionsChanged());
        return CatalogSubmissionResponse.from(submission);
    }

    @Transactional(readOnly = true)
    public CatalogSubmissionPage mine(String username, int page, int size) {
        return CatalogSubmissionPage.from(submissions.findByUserUsernameOrderByCreatedAtDescIdDesc(username, PageRequest.of(page, size)));
    }

    @Transactional(readOnly = true)
    public CatalogSubmissionPage pending(int page, int size) {
        return CatalogSubmissionPage.from(submissions.findByReviewStatusOrderByCreatedAtAscIdAsc(ReviewStatus.PENDING, PageRequest.of(page, size)));
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return submissions.countByReviewStatus(ReviewStatus.PENDING);
    }

    @Transactional
    public CatalogSubmissionResponse review(Long id, ReviewStatus decision) {
        if (decision == null || decision == ReviewStatus.PENDING) {
            throw new IllegalArgumentException("A review must approve or reject the submission");
        }
        var submission = submissions.findForReview(id)
                .orElseThrow(() -> new ResourceNotFoundException("Catalog submission not found"));
        if (submission.getReviewStatus() == decision) return CatalogSubmissionResponse.from(submission);
        if (submission.getReviewStatus() != ReviewStatus.PENDING) {
            throw new ConflictException("This submission has already been reviewed");
        }

        CatalogMedia media = null;
        if (decision == ReviewStatus.APPROVED) {
            checkCatalog(submission.getTitle(), submission.getType());
            boolean video = submission.getType() == MediaType.ANIME || submission.getType() == MediaType.MOVIE;
            media = new CatalogMedia(null, submission.getType());
            media.updateDetails(submission.getTitle(), null, null, null, null, submission.getDescription(),
                    submission.getCoverImage(), null, submission.getStatus(), video ? submission.getTotalUnits() : null,
                    video ? null : submission.getTotalUnits(), null, null, 0, null,
                    submission.getStartYear(), null, null, null, "COMMUNITY", null);
            media.updateReleaseProgress(submission.getLatestReleasedUnit(), null);
            media.attributeTo(submission.getUser());
            media = catalog.save(media);
            events.publishEvent(new RecommendationCatalogChanged());
        }
        submission.review(decision, media);
        events.publishEvent(new CatalogSubmissionsChanged());
        return CatalogSubmissionResponse.from(submission);
    }

    private void checkCatalog(String title, MediaType type) {
        if (catalog.existsMatchingTitle(type, title)) {
            throw new ConflictException("This title already exists in the catalog");
        }
    }

    private String validateUrl(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip();
        URI uri;
        try {
            uri = URI.create(normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Enter a valid HTTPS URL");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Enter a valid HTTPS URL");
        }
        return normalized;
    }
}
