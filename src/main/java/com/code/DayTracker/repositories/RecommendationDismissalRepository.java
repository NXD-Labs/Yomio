package com.code.DayTracker.repositories;

import com.code.DayTracker.models.RecommendationDismissal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationDismissalRepository extends JpaRepository<RecommendationDismissal, Long> {
    @Query("select d.media.id from RecommendationDismissal d where d.user.id = :userId")
    List<Long> mediaIds(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            insert into recommendation_dismissals (user_id, catalog_media_id) values (:userId, :mediaId)
            on conflict (user_id, catalog_media_id) do nothing
            """, nativeQuery = true)
    int dismiss(@Param("userId") Long userId, @Param("mediaId") Long mediaId);
}
