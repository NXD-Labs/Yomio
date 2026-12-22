package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;

import com.code.DayTracker.dto.CatalogMediaResponse;
import com.code.DayTracker.dto.RecommendationPreferenceResponse;
import com.code.DayTracker.dto.RecommendationResponse;
import com.code.DayTracker.dto.RecommendationSignal;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RecommendationRankerTests {
    private final RecommendationRanker ranker = new RecommendationRanker();
    private final Instant now = Instant.parse("2026-12-18T10:00:00Z");
    private final CatalogMediaResponse fantasy = media(1, MediaType.ANIME, "Fantasy saga", "Fantasy|Adventure", 80, 1000);
    private final CatalogMediaResponse horror = media(2, MediaType.ANIME, "Horror film", "Horror", 95, 90000);
    private final CatalogMediaResponse movie = media(3, MediaType.MOVIE, "Fantasy movie", "Fantasy", 70, 800);
    private final CatalogMediaResponse seed = media(4, MediaType.ANIME, "Loved saga", "Fantasy|Adventure", 85, 1000);

    @Test
    void explicitSpanishGenrePreferencesAndMovieFormatAreSupported() {
        var result = ranker.rank(new RecommendationDataStore.ProfileData(List.of(),
                new RecommendationPreferenceResponse(List.of("Fantasía"), List.of(MediaType.MOVIE)), Set.of()),
                catalog(fantasy, horror, movie), now);
        assertThat(ranker.select(result, MediaType.MOVIE, "fantasía", "FINISHED", 12, false))
                .singleElement().satisfies(item -> {
                    assertThat(item.media().id()).isEqualTo(3L);
                    assertThat(item.reason().kind()).isEqualTo("PREFERRED_GENRES");
                    assertThat(item.reason().genres()).containsExactly("fantasy");
                });
    }

    @Test
    void combinesPositiveHistoryNegativeFeedbackAndPublicQualityWithGroundedExplanation() {
        var history = List.of(signal(4, "Loved saga", "Fantasy|Adventure", ReadingStatus.COMPLETED, 10, true),
                signal(5, "Abandoned horror", "Horror", ReadingStatus.DROPPED, 2, false));
        var result = ranker.rank(new RecommendationDataStore.ProfileData(history,
                new RecommendationPreferenceResponse(List.of(), List.of()), Set.of(3L)),
                catalog(fantasy, horror, movie, seed), now);
        List<RecommendationResponse> recommendations = ranker.select(result, null, null, null, null, false);
        assertThat(recommendations).extracting(item -> item.media().id()).containsExactly(1L, 2L);
        assertThat(recommendations.getFirst().reason().kind()).isEqualTo("SIMILAR_TITLE");
        assertThat(recommendations.getFirst().reason().title()).isEqualTo("Loved saga");
        assertThat(recommendations.getFirst().explanation()).contains("Loved saga");
        assertThat(recommendations).allSatisfy(item -> assertThat(item.matchScore()).isBetween(0, 100));
        assertThat(ranker.select(result, null, null, null, null, true)).extracting(item -> item.media().id()).contains(4L).doesNotContain(3L);
    }

    @Test
    void coldStartUsesPublicQualityWithoutInventingPrivateHistory() {
        var result = ranker.rank(new RecommendationDataStore.ProfileData(List.of(),
                new RecommendationPreferenceResponse(List.of(), List.of()), Set.of()), catalog(fantasy, horror), now);
        var items = ranker.select(result, null, null, null, null, false);
        assertThat(items.getFirst().media().id()).isEqualTo(2L);
        assertThat(items.getFirst().reason().kind()).isEqualTo("QUALITY");
        assertThat(items.getFirst().reason().title()).isNull();
    }

    @Test
    void adultCandidatesAreOptInAndAdultHistoryCannotAppearInExplanations() {
        CatalogMedia restricted = new CatalogMedia(20, MediaType.MANGA);
        ReflectionTestUtils.setField(restricted, "id", 20L);
        restricted.updateDetails("Restricted example", null, null, null, null, null, null, null,
                "FINISHED", null, 10, null, 90, 1000, "Fantasy", null, null, null, null, null, null);
        restricted.classifyAdultContent(true);
        var history = List.of(new RecommendationSignal(21L, "Private restricted reading", MediaType.MANGA, "Fantasy",
                ReadingStatus.COMPLETED, true, 10, true, 10, 10, now, true));
        var result = ranker.rank(new RecommendationDataStore.ProfileData(history,
                new RecommendationPreferenceResponse(List.of(), List.of()), Set.of()),
                catalog(fantasy, CatalogMediaResponse.from(restricted)), now);
        var publicResults = ranker.select(result, null, null, null, null, false);
        assertThat(publicResults).singleElement().satisfies(item -> {
            assertThat(item.media().id()).isEqualTo(1L);
            assertThat(item.explanation()).doesNotContain("Private restricted reading");
        });
        assertThat(ranker.select(result, null, null, null, null, false, true))
                .extracting(item -> item.media().id()).containsExactlyInAnyOrder(1L, 20L);
    }

    static CatalogMediaResponse media(long id, MediaType type, String title, String genres, int quality, int popularity) {
        CatalogMedia media = new CatalogMedia(Math.toIntExact(id), type);
        ReflectionTestUtils.setField(media, "id", id);
        media.updateDetails(title, null, null, null, null, null, null, null, "FINISHED", 12,
                null, null, quality, popularity, genres, null, null, null, null, null, null);
        return CatalogMediaResponse.from(media);
    }

    private RecommendationSignal signal(long id, String title, String genres, ReadingStatus status, int score, boolean favorite) {
        return new RecommendationSignal(id, title, MediaType.ANIME, genres, status, status == ReadingStatus.COMPLETED,
                score, favorite, 12, 12, now);
    }

    private RecommendationCatalogCache.Snapshot catalog(CatalogMediaResponse... media) {
        var candidates = java.util.Arrays.stream(media).map(item -> new RecommendationCatalogCache.Candidate(item,
                RecommendationRanker.genres(item.genres()))).toList();
        return new RecommendationCatalogCache.Snapshot(1, 0, now, candidates,
                candidates.stream().collect(Collectors.toMap(item -> item.media().id(), Function.identity())));
    }
}
