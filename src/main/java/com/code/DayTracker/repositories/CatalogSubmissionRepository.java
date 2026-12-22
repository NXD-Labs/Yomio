package com.code.DayTracker.repositories;

import com.code.DayTracker.models.CatalogSubmission;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CatalogSubmissionRepository extends JpaRepository<CatalogSubmission, Long>, JpaSpecificationExecutor<CatalogSubmission> {

    @EntityGraph(attributePaths = "user")
    Page<CatalogSubmission> findByUserUsernameOrderByCreatedAtDescIdDesc(String username, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<CatalogSubmission> findByReviewStatusOrderByCreatedAtAscIdAsc(ReviewStatus status, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "user")
    Page<CatalogSubmission> findAll(Specification<CatalogSubmission> specification, Pageable pageable);

    default Page<CatalogSubmission> search(String owner, String query, MediaType type, ReviewStatus status, Pageable pageable) {
        return search(owner, query, type, status, pageable, false);
    }

    default Page<CatalogSubmission> search(String owner, String query, MediaType type, ReviewStatus status,
                                          Pageable pageable, boolean includeAdult) {
        Specification<CatalogSubmission> specification = (submission, criteria, builder) -> {
            List<Predicate> filters = new ArrayList<>();
            if (!includeAdult) filters.add(builder.isFalse(submission.get("adultContent")));
            if (owner != null) {
                filters.add(builder.equal(submission.get("user").get("username"), owner));
            }
            if (type != null) filters.add(builder.equal(submission.get("type"), type));
            if (status != null) filters.add(builder.equal(submission.get("reviewStatus"), status));
            if (query != null && !query.isBlank()) {
                var pattern = builder.lower(builder.literal("%" + query.strip()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"));
                Predicate title = builder.like(builder.lower(submission.get("title")), pattern, '\\');
                filters.add(owner != null ? title : builder.or(title,
                        builder.like(builder.lower(submission.get("user").get("username")), pattern, '\\')));
            }
            return builder.and(filters.toArray(Predicate[]::new));
        };
        return findAll(specification, pageable);
    }

    long countByReviewStatus(ReviewStatus status);

    boolean existsByTypeAndTitleIgnoreCaseAndReviewStatus(MediaType type, String title, ReviewStatus status);

    boolean existsByTypeAndTitleIgnoreCaseAndReviewStatusAndIdNot(MediaType type, String title, ReviewStatus status, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select submission from CatalogSubmission submission where submission.id = :id")
    Optional<CatalogSubmission> findForReview(Long id);
}
