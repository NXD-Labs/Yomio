package com.code.DayTracker.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "catalog_chapter_release", uniqueConstraints = @UniqueConstraint(columnNames = {"catalog_media_id", "chapter"}))
public class CatalogChapterRelease {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "catalog_media_id", nullable = false)
    private CatalogMedia catalogMedia;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal chapter;

    @Column(name = "release_at", nullable = false)
    private Instant releaseAt;

    @Column(name = "source_url", nullable = false, length = 1000)
    private String sourceUrl;

    protected CatalogChapterRelease() {}

    public Long getCatalogMediaId() { return catalogMedia.getId(); }
    public BigDecimal getChapter() { return chapter; }
    public Instant getReleaseAt() { return releaseAt; }
    public String getSourceUrl() { return sourceUrl; }
}
