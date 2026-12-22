package com.code.DayTracker.repositories;

import com.code.DayTracker.models.TrackedItem;
import com.code.DayTracker.dto.RecommendationSignal;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrackedItemRepository extends JpaRepository<TrackedItem, Long> {

    List<TrackedItem> findAllByUserUsernameOrderByUpdatedAtDesc(String username);

    @Query("""
            select new com.code.DayTracker.dto.RecommendationSignal(m.id, t.title, t.type, m.genres,
                t.readingStatus, t.finished, t.score, t.favorite, t.currentChapter, t.totalChapters, t.updatedAt,
                case when m.id is null or m.adultContent = false then false else true end)
            from TrackedItem t left join t.catalogMedia m
            where t.user.id = :userId order by t.updatedAt desc
            """)
    List<RecommendationSignal> recommendationSignals(@Param("userId") Long userId);

    List<TrackedItem> findAllByUserUsernameAndReadingStatusNotOrderByUpdatedAtDesc(String username, com.code.DayTracker.models.ReadingStatus readingStatus);

    Optional<TrackedItem> findByIdAndUserUsername(Long id, String username);

    Optional<TrackedItem> findByCatalogMediaIdAndUserUsername(Long catalogMediaId, String username);

    List<TrackedItem> findAllByUserUsernameAndReadingStatusOrderByUpdatedAtDesc(String username, com.code.DayTracker.models.ReadingStatus readingStatus);

    List<TrackedItem> findAllByUserIdAndReadingStatusNot(Long userId, com.code.DayTracker.models.ReadingStatus readingStatus);
}
