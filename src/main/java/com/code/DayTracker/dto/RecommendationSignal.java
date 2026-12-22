package com.code.DayTracker.dto;

import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import java.time.Instant;

public record RecommendationSignal(Long mediaId, String title, MediaType type, String genres,
                                   ReadingStatus status, boolean finished, Integer score,
                                   boolean favorite, Integer currentChapter, Integer totalChapters,
                                   Instant updatedAt, boolean adultContent) {
    public RecommendationSignal(Long mediaId, String title, MediaType type, String genres, ReadingStatus status,
                                boolean finished, Integer score, boolean favorite, Integer currentChapter,
                                Integer totalChapters, Instant updatedAt) {
        this(mediaId, title, type, genres, status, finished, score, favorite, currentChapter, totalChapters, updatedAt, false);
    }
}
