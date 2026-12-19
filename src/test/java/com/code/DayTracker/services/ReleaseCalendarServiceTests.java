package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.code.DayTracker.dto.TrackedItemResponse;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import com.code.DayTracker.repositories.CatalogChapterReleaseRepository;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseCalendarServiceTests {
    @Test
    void onlyRequestsAndReturnsSchedulesForTheAuthenticatedUsersTrackedTitles() {
        TrackedItemService tracked = mock(TrackedItemService.class);
        AniListClient aniList = mock(AniListClient.class);
        CatalogChapterReleaseRepository chapters = mock(CatalogChapterReleaseRepository.class);
        ReleaseCalendarService service = new ReleaseCalendarService(tracked, aniList, mock(CatalogMediaRepository.class), chapters, mock(org.springframework.context.ApplicationEventPublisher.class), mock(PublisherChapterScheduleService.class));
        long start = Instant.parse("2026-12-01T00:00:00Z").getEpochSecond();
        long end = start + 86400;
        TrackedItemResponse anime = mock(TrackedItemResponse.class);
        when(anime.type()).thenReturn(MediaType.ANIME);
        when(anime.catalogMediaId()).thenReturn(1L);
        when(anime.anilistId()).thenReturn(12);
        when(anime.readingStatus()).thenReturn(ReadingStatus.READING);
        TrackedItemResponse manga = mock(TrackedItemResponse.class);
        when(manga.type()).thenReturn(MediaType.MANGA);
        when(manga.catalogMediaId()).thenReturn(2L);
        when(manga.readingStatus()).thenReturn(ReadingStatus.UP_TO_DATE);
        when(tracked.findAll("reader")).thenReturn(List.of(anime, manga));
        when(aniList.airingSchedule(List.of(12), start, end)).thenReturn(List.of(
                new AniListClient.ScheduledEpisode(12, 3, start + 1),
                new AniListClient.ScheduledEpisode(99, 5, start + 2)));
        var response = service.releases("reader", start, end);
        assertThat(response.animeAvailable()).isTrue();
        assertThat(response.events()).singleElement().satisfies(event -> {
            assertThat(event.catalogMediaId()).isEqualTo(1L);
            assertThat(event.unit()).isEqualTo("3");
        });
        verify(chapters).findAllByCatalogMedia_IdInAndReleaseAtGreaterThanEqualAndReleaseAtLessThan(
                List.of(2L), Instant.ofEpochSecond(start), Instant.ofEpochSecond(end));
        verify(tracked).findAll("reader");
    }
}
