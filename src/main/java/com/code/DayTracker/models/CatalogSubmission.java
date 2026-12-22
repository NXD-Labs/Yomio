package com.code.DayTracker.models;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "catalog_submissions")
public class CatalogSubmission {
    public enum ReviewStatus { PENDING, APPROVED, REJECTED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private AppUser user;

    @Column(nullable = false, length = 180)
    private String title;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private MediaType type;
    @Column(nullable = false, length = 4000)
    private String description;
    @Column(length = 500)
    private String coverImage;
    @Column(length = 1000)
    private String referenceUrl;
    @Column(nullable = false, length = 40)
    private String status;
    private Integer totalUnits;
    private Integer latestReleasedUnit;
    private Integer startYear;
    @Column(nullable = false)
    private boolean adultContent;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    private Instant reviewedAt;
    @Column(length = 1000)
    private String rejectionReason;
    @Version
    @Column(nullable = false)
    private long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "catalog_media_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CatalogMedia catalogMedia;

    protected CatalogSubmission() {}

    public CatalogSubmission(AppUser user, String title, MediaType type, String description, String coverImage,
                             String referenceUrl, String status, Integer totalUnits, Integer latestReleasedUnit,
                             Integer startYear) {
        this.user = user;
        updateDetails(title, type, description, coverImage, referenceUrl, status, totalUnits, latestReleasedUnit, startYear);
    }

    public void updateDetails(String title, MediaType type, String description, String coverImage,
                              String referenceUrl, String status, Integer totalUnits, Integer latestReleasedUnit,
                              Integer startYear) {
        this.title = title;
        this.type = type;
        this.description = description;
        this.coverImage = coverImage;
        this.referenceUrl = referenceUrl;
        this.status = status;
        this.totalUnits = totalUnits;
        this.latestReleasedUnit = latestReleasedUnit;
        this.startYear = startYear;
    }

    public void review(ReviewStatus decision, CatalogMedia publishedMedia, String rejectionReason) {
        this.reviewStatus = decision;
        this.catalogMedia = publishedMedia;
        this.rejectionReason = rejectionReason;
        this.reviewedAt = Instant.now();
    }

    public Long getId() { return id; }
    public AppUser getUser() { return user; }
    public String getTitle() { return title; }
    public MediaType getType() { return type; }
    public String getDescription() { return description; }
    public String getCoverImage() { return coverImage; }
    public String getReferenceUrl() { return referenceUrl; }
    public String getStatus() { return status; }
    public Integer getTotalUnits() { return totalUnits; }
    public Integer getLatestReleasedUnit() { return latestReleasedUnit; }
    public Integer getStartYear() { return startYear; }
    public boolean isAdultContent() { return adultContent; }
    public void classifyAdultContent(boolean adultContent) { this.adultContent = adultContent; }
    public ReviewStatus getReviewStatus() { return reviewStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public long getVersion() { return version; }
    public CatalogMedia getCatalogMedia() { return catalogMedia; }
}
