package com.code.DayTracker.repositories;

import com.code.DayTracker.models.RecommendationPreference;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationPreferenceRepository extends JpaRepository<RecommendationPreference, Long> {
    Optional<RecommendationPreference> findByUserId(Long userId);

    @Modifying
    @Query(value = """
            insert into recommendation_preferences (user_id, genres, formats, updated_at)
            values (:userId, :genres, :formats, :updatedAt)
            on conflict (user_id) do update set genres = excluded.genres, formats = excluded.formats,
                updated_at = excluded.updated_at
            where recommendation_preferences.genres is distinct from excluded.genres
                or recommendation_preferences.formats is distinct from excluded.formats
            """, nativeQuery = true)
    int upsert(@Param("userId") Long userId, @Param("genres") String genres,
                @Param("formats") String formats, @Param("updatedAt") Instant updatedAt);
}
