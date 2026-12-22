package com.code.DayTracker.repositories;

import com.code.DayTracker.dto.ReleaseSnapshot;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
import java.time.Instant;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CatalogMediaRepository extends JpaRepository<CatalogMedia, Long>, JpaSpecificationExecutor<CatalogMedia> {

    Optional<CatalogMedia> findByAnilistId(Integer anilistId);

    boolean existsByAnilistId(Integer anilistId);

    Optional<CatalogMedia> findFirstByTitleIgnoreCaseOrTitleEnglishIgnoreCase(String title, String titleEnglish);

    @Query("""
            select count(m) > 0 from CatalogMedia m where m.type = :type and (
                lower(m.title) = lower(:title) or lower(m.titleEnglish) = lower(:title)
                or lower(m.titleNative) = lower(:title) or lower(m.titleLocalized) = lower(:title))
            """)
    boolean existsMatchingTitle(MediaType type, String title);

    @Override
    @EntityGraph(attributePaths = "addedBy")
    Optional<CatalogMedia> findById(Long id);

    @Override
    @EntityGraph(attributePaths = "addedBy")
    Page<CatalogMedia> findAll(Specification<CatalogMedia> spec, Pageable pageable);

    @EntityGraph(attributePaths = "addedBy")
    Page<CatalogMedia> findAllByOrderByPopularityDescAverageScoreDesc(Pageable pageable);

    @EntityGraph(attributePaths = "addedBy")
    Page<CatalogMedia> findByTypeOrderByPopularityDescAverageScoreDesc(MediaType type, Pageable pageable);

    @EntityGraph(attributePaths = "addedBy")
    @Query("""
            select m from CatalogMedia m where m.type = :type
            order by coalesce(m.popularity, 0) desc, coalesce(m.averageScore, 0) desc, m.id asc
            """)
    List<CatalogMedia> recommendationCandidates(@Param("type") MediaType type, Pageable pageable);

    @Query("""
            select new com.code.DayTracker.dto.ReleaseSnapshot(m.id, m.anilistId, m.type, m.title,
                m.status, m.latestReleasedUnit, m.nextReleaseAt, m.episodes, m.chapters, m.lastSyncedAt)
            from CatalogMedia m where m.anilistId is not null and m.status in ('RELEASING', 'NOT_YET_RELEASED', 'HIATUS')
            """)
    List<ReleaseSnapshot> releaseSnapshots();

    // Compare the snapshot so an overlapping catalog refresh cannot be overwritten by stale provider data.
    @Modifying
    @Query(value = """
            update catalog_media set status = :status, latest_released_unit = :unit,
                next_release_at = :nextRelease, episodes = :episodes, chapters = :chapters
            where id = :id and last_synced_at = :lastSyncedAt and status = :oldStatus
                and latest_released_unit is not distinct from :oldUnit
                and next_release_at is not distinct from :oldNextRelease
                and episodes is not distinct from :oldEpisodes
                and chapters is not distinct from :oldChapters
            """, nativeQuery = true)
    int updateRelease(@Param("id") Long id, @Param("lastSyncedAt") Instant lastSyncedAt,
                      @Param("oldStatus") String oldStatus, @Param("oldUnit") Integer oldUnit,
                      @Param("oldNextRelease") Instant oldNextRelease, @Param("oldEpisodes") Integer oldEpisodes,
                      @Param("oldChapters") Integer oldChapters, @Param("status") String status,
                      @Param("unit") Integer unit, @Param("nextRelease") Instant nextRelease,
                      @Param("episodes") Integer episodes, @Param("chapters") Integer chapters);

    @Query("select m.anilistId from CatalogMedia m where m.adultContent is null and m.anilistId is not null and m.anilistId > :after order by m.anilistId")
    List<Integer> unclassifiedAniListIds(@Param("after") int after, Pageable pageable);

    @Modifying
    @Query("update CatalogMedia m set m.adultContent = :adult where m.anilistId = :id and m.adultContent is null")
    int classifyUnknown(@Param("id") Integer id, @Param("adult") boolean adult);

    default Page<CatalogMedia> search(String query, MediaType type, String status, Pageable pageable) {
        return search(query, type, status, pageable, false);
    }

    default Page<CatalogMedia> search(String query, MediaType type, String status, Pageable pageable, boolean includeAdult) {
        Specification<CatalogMedia> filters = (media, criteriaQuery, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!includeAdult) predicates.add(builder.isFalse(media.get("adultContent")));
            if (type != null) {
                predicates.add(builder.equal(media.get("type"), type));
            }
            if (status != null) {
                predicates.add(builder.equal(builder.upper(media.get("status")), builder.upper(builder.literal(status))));
            }
            if (query != null) {
                var pattern = builder.lower(builder.literal("%" + query + "%"));
                predicates.add(builder.or(
                        builder.like(builder.lower(media.get("title")), pattern),
                        builder.like(builder.lower(media.get("titleEnglish")), pattern),
                        builder.like(builder.lower(media.get("titleNative")), pattern),
                        builder.like(builder.lower(media.get("titleLocalized")), pattern),
                        builder.like(builder.lower(media.get("aliases")), pattern)
                ));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        Pageable orderedPage = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "popularity", "averageScore"));
        return findAll(filters, orderedPage);
    }
}
