package com.code.DayTracker.repositories;

import com.code.DayTracker.models.CatalogSubmission;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CatalogSubmissionRepository extends JpaRepository<CatalogSubmission, Long> {

    @EntityGraph(attributePaths = "user")
    Page<CatalogSubmission> findByUserUsernameOrderByCreatedAtDescIdDesc(String username, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<CatalogSubmission> findByReviewStatusOrderByCreatedAtAscIdAsc(ReviewStatus status, Pageable pageable);

    long countByReviewStatus(ReviewStatus status);

    boolean existsByTypeAndTitleIgnoreCaseAndReviewStatus(MediaType type, String title, ReviewStatus status);

    boolean existsByTypeAndTitleIgnoreCaseAndReviewStatusAndIdNot(MediaType type, String title, ReviewStatus status, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select submission from CatalogSubmission submission where submission.id = :id")
    Optional<CatalogSubmission> findForReview(Long id);
}
