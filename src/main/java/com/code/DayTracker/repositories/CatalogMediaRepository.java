package com.code.DayTracker.repositories;

import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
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
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CatalogMediaRepository extends JpaRepository<CatalogMedia, Long>, JpaSpecificationExecutor<CatalogMedia> {

    Optional<CatalogMedia> findByAnilistId(Integer anilistId);

    boolean existsByAnilistId(Integer anilistId);

    Optional<CatalogMedia> findFirstByTitleIgnoreCaseOrTitleEnglishIgnoreCase(String title, String titleEnglish);

    Page<CatalogMedia> findAllByOrderByPopularityDescAverageScoreDesc(Pageable pageable);

    Page<CatalogMedia> findByTypeOrderByPopularityDescAverageScoreDesc(MediaType type, Pageable pageable);

    List<CatalogMedia> findAllByStatusIgnoreCase(String status);

    default Page<CatalogMedia> search(String query, MediaType type, String status, Pageable pageable) {
        Specification<CatalogMedia> filters = (media, criteriaQuery, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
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
