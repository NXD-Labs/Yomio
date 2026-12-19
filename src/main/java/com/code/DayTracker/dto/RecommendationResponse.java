package com.code.DayTracker.dto;

import java.util.List;

public record RecommendationResponse(CatalogMediaResponse media, String explanation, int matchScore, Reason reason) {
    public record Reason(String kind, String title, List<String> genres) {
        public Reason {
            genres = List.copyOf(genres);
        }
    }
}
