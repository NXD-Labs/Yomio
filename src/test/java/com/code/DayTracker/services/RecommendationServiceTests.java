package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.code.DayTracker.dto.RecommendationPreferenceResponse;
import com.code.DayTracker.models.MediaType;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecommendationServiceTests {
    private final RecommendationDataStore store = mock(RecommendationDataStore.class);
    private final RecommendationCatalogCache catalog = new RecommendationCatalogCache(store, 6, 1500);
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final RecommendationService service = new RecommendationService(store, catalog, jobs::add, 30, 2);

    @BeforeEach
    void setup() {
        when(store.catalogCandidates(1500)).thenReturn(List.of(
                RecommendationRankerTests.media(1, MediaType.ANIME, "Fantasy", "Fantasy", 80, 200),
                RecommendationRankerTests.media(2, MediaType.MOVIE, "Horror", "Horror", 80, 200)));
        when(store.profile(11L)).thenReturn(profile("Fantasy", Set.of(2L)));
        when(store.profile(22L)).thenReturn(profile("Horror", Set.of(1L)));
    }

    @Test
    void concurrentRequestsShareOneJobAndCatalogAndOwnerCachesRemainIndependent() {
        var first = service.recommend(11L, null, null, null, null, false);
        var filtered = service.recommend(11L, MediaType.ANIME, "Fantasy", null, null, false);
        var second = service.recommend(22L, null, null, null, null, false);
        assertThat(jobs).hasSize(2);
        verifyNoInteractions(store);
        jobs.remove().run();
        jobs.remove().run();
        assertThat(first.join()).extracting(item -> item.media().id()).containsExactly(1L);
        assertThat(filtered.join()).extracting(item -> item.media().id()).containsExactly(1L);
        assertThat(second.join()).extracting(item -> item.media().id()).containsExactly(2L);
        assertThat(service.recommend(11L, null, null, null, null, false).join()).hasSize(1);
        verify(store).catalogCandidates(1500);
        verify(store).profile(11L);
        verify(store).profile(22L);
        assertThat(jobs).isEmpty();
    }

    @Test
    void invalidationCancelsQueuedCalculationAndOnlyRebuildsThatOwnerOnDemand() {
        var obsolete = service.recommend(11L, null, null, null, null, false);
        service.invalidate(new RecommendationProfileChanged(11L));
        assertThatThrownBy(obsolete::join).hasCauseInstanceOf(RecommendationService.PendingException.class);
        assertThat(jobs).hasSize(1);
        verifyNoInteractions(store);
        when(store.profile(11L)).thenReturn(profile("Horror", Set.of(1L)));
        var fresh = service.recommend(11L, null, null, null, null, false);
        jobs.remove().run();
        jobs.remove().run();
        assertThat(fresh.join()).extracting(item -> item.media().id()).containsExactly(2L);
        verify(store).profile(11L);
    }

    @Test
    void boundedCacheEvictsCompletedUsersButDoesNotEvictRunningJobs() {
        service.recommend(11L, null, null, null, null, false);
        service.recommend(22L, null, null, null, null, false);
        var rejected = service.recommend(33L, null, null, null, null, false);
        assertThatThrownBy(rejected::join).hasCauseInstanceOf(RecommendationService.PendingException.class);
        assertThat(jobs).hasSize(2);
        jobs.remove().run();
        jobs.remove().run();
        when(store.profile(33L)).thenReturn(profile("Fantasy", Set.of()));
        service.recommend(33L, null, null, null, null, false);
        jobs.remove().run();
        service.recommend(11L, null, null, null, null, false);
        assertThat(jobs).hasSize(1);
    }

    private RecommendationDataStore.ProfileData profile(String genre, Set<Long> dismissed) {
        return new RecommendationDataStore.ProfileData(List.of(), new RecommendationPreferenceResponse(List.of(genre), List.of()), dismissed);
    }
}
