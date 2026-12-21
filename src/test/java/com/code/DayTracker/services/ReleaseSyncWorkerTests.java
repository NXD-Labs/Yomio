package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

import com.code.DayTracker.dto.ReleaseSnapshot;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.integrations.anilist.AniListMedia;
import com.code.DayTracker.integrations.mangadex.MangaDexClient;
import com.code.DayTracker.integrations.publishers.KMangaChapterClient;
import com.code.DayTracker.integrations.publishers.LectorXdChapterClient;
import com.code.DayTracker.integrations.mangadex.MangaDexTitle;
import com.code.DayTracker.models.MediaType;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class ReleaseSyncWorkerTests {
    private final ReleaseSyncStore store = mock(ReleaseSyncStore.class);
    private final AniListClient aniList = mock(AniListClient.class);
    private final MangaDexClient mangaDex = mock(MangaDexClient.class);
    private final KMangaChapterClient kManga = mock(KMangaChapterClient.class);
    private final LectorXdChapterClient lectorXd = mock(LectorXdChapterClient.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReleaseSyncWorker worker = new ReleaseSyncWorker(store, aniList,
            mangaDex, events, mock(PublisherChapterScheduleService.class), kManga,
            lectorXd, true, 6, 20, false);
    private ReleaseSnapshot title;
    private Instant nextRelease;

    @BeforeEach
    void setup() {
        when(kManga.latestChapter(any(), anyString(), any())).thenReturn(null);
        when(lectorXd.latestChapter(any(), anyString(), any(), any())).thenReturn(null);
        nextRelease = Instant.now().plusSeconds(86400).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        title = new ReleaseSnapshot(17L, 123, MediaType.ANIME, "Example", "RELEASING", 5,
                nextRelease, 12, null, Instant.now());
        when(store.discover()).thenReturn(List.of(title));
    }

    @Test
    void idleTickDoesNotUseDatabaseAndManualRequestReturnsImmediately() {
        worker.tick();
        assertThat(worker.requestRefresh()).isTrue();
        verifyNoInteractions(store, aniList, events);
    }

    @Test
    void unchangedReleaseUsesNoWriteOrEventAndDoesNotPollDatabaseOnNextTick() {
        when(aniList.releaseDetails(List.of(123))).thenReturn(List.of(anime(6)));
        worker.requestRefresh();
        worker.tick();
        worker.tick();
        verify(store).discover();
        verify(aniList).releaseDetails(List.of(123));
        verify(store, never()).apply(anyList());
        verifyNoInteractions(events);
    }

    @Test
    void confirmedReleaseWritesOnceAndPublishesOnlyAfterPersistence() {
        when(aniList.releaseDetails(List.of(123))).thenReturn(List.of(anime(7)));
        when(store.apply(anyList())).thenReturn(List.of(17L));
        worker.requestRefresh();
        worker.tick();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ReleaseSyncStore.Change>> changes = ArgumentCaptor.forClass(List.class);
        var ordered = inOrder(store, events);
        ordered.verify(store).apply(changes.capture());
        ordered.verify(events).publishEvent(new ReleaseCatalogChanged(List.of(17L)));
        assertThat(changes.getValue()).singleElement().satisfies(change -> {
            assertThat(change.previous()).isEqualTo(title);
            assertThat(change.current().latestUnit()).isEqualTo(6);
        });
    }

    @Test
    void concurrentCatalogChangeIsNotBroadcast() {
        when(aniList.releaseDetails(List.of(123))).thenReturn(List.of(anime(7)));
        when(store.apply(anyList())).thenReturn(List.of());
        worker.requestRefresh();
        worker.tick();
        verifyNoInteractions(events);
    }

    @Test
    void rediscoveryBroadcastsConcurrentCommittedChangeAfterConflict() {
        var updated = new ReleaseSnapshot(17L, 123, MediaType.ANIME, "Example", "RELEASING", 6,
                nextRelease, 12, null, Instant.now());
        when(store.discover()).thenReturn(List.of(title), List.of(updated));
        when(aniList.releaseDetails(List.of(123))).thenReturn(List.of(anime(7)));
        when(store.apply(anyList())).thenReturn(List.of());
        worker.requestRefresh();
        worker.tick();
        verifyNoInteractions(events);
        worker.tick();
        verify(events).publishEvent(new ReleaseCatalogChanged(List.of(17L)));
        verify(store).apply(anyList());
    }

    @Test
    void mangaUsesPublishedFeedInsteadOfDeclaredFinalChapter() {
        var manga = new ReleaseSnapshot(18L, 456, MediaType.MANGA, "Manga", "RELEASING", 4,
                null, null, null, Instant.now());
        when(store.discover()).thenReturn(List.of(manga));
        when(aniList.releaseDetails(List.of(456))).thenReturn(List.of(new AniListMedia(456, null, null,
                null, null, "RELEASING", null, null, null, null, null, null, null, null, null, null,
                null, null, null, null)));
        when(mangaDex.searchTitles("Manga", 10, "ja")).thenReturn(List.of(
                new MangaDexTitle("source-id", 456, null, List.of(), "200", null)));
        when(mangaDex.latestPublishedChapter("source-id")).thenReturn("5.5");
        when(store.apply(anyList())).thenReturn(List.of(18L));
        worker.requestRefresh();
        worker.tick();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ReleaseSyncStore.Change>> changes = ArgumentCaptor.forClass(List.class);
        verify(store).apply(changes.capture());
        assertThat(changes.getValue()).singleElement().satisfies(change -> {
            assertThat(change.current().latestUnit()).isEqualTo(5);
            assertThat(change.current().nextReleaseAt()).isNull();
        });
    }

    private AniListMedia anime(int nextEpisode) {
        return new AniListMedia(123, null, null, null, null, "RELEASING", 12, null, null,
                null, null, null, null, null, null, null, null, null, null,
                new AniListMedia.AniListAiring(nextEpisode, nextRelease.getEpochSecond()));
    }
}
