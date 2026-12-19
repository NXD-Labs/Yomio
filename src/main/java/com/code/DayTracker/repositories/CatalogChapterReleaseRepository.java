package com.code.DayTracker.repositories;

import com.code.DayTracker.models.CatalogChapterRelease;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CatalogChapterReleaseRepository extends JpaRepository<CatalogChapterRelease, Long> {
    List<CatalogChapterRelease> findAllByCatalogMedia_IdInAndReleaseAtGreaterThanEqualAndReleaseAtLessThan(
            List<Long> mediaIds, Instant start, Instant end);

    List<CatalogChapterRelease> findAllByCatalogMedia_IdOrderByChapterAsc(Long mediaId);

    @Modifying
    @Query(value = """
            INSERT INTO catalog_chapter_release (catalog_media_id, chapter, release_at, source_url)
            VALUES (:mediaId, :chapter, :releaseAt, :sourceUrl)
            ON CONFLICT (catalog_media_id, chapter) DO UPDATE
            SET release_at = EXCLUDED.release_at, source_url = EXCLUDED.source_url
            """, nativeQuery = true)
    void upsert(Long mediaId, BigDecimal chapter, Instant releaseAt, String sourceUrl);

    void deleteByCatalogMedia_IdAndChapter(Long mediaId, BigDecimal chapter);
}
