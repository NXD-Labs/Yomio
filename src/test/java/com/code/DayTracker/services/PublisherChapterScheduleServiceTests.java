package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.code.DayTracker.dto.TrackedItemResponse;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.integrations.anilist.AniListClient.PublicationLink;
import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import com.code.DayTracker.integrations.anilist.AniListMedia;
import com.code.DayTracker.integrations.publishers.MangaPlusChapterClient;
import com.code.DayTracker.integrations.publishers.MangaUpdatesChapterClient;
import com.code.DayTracker.integrations.publishers.NaverChapterClient;
import com.code.DayTracker.integrations.publishers.PublisherChapter;
import com.code.DayTracker.integrations.publishers.WebtoonChapterClient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PublisherChapterScheduleServiceTests {
    @Test
    void latestWebtoonEpisodeExcludesFutureAndOtherEditions() {
        WebtoonChapterClient webtoon = mock(WebtoonChapterClient.class);
        var schedule = new PublisherChapterScheduleService(mock(AniListClient.class), mock(MangaUpdatesChapterClient.class),
                mock(MangaPlusChapterClient.class), webtoon, mock(NaverChapterClient.class));
        String link = "https://www.webtoons.com/en/fantasy/example/list?title_no=123";
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        var title = new PublicationTitle(1, null, List.of(), null, List.of(
                new PublicationLink("https://www.webtoons.com/es/fantasy/example/list?title_no=456", "WEBTOON", "STREAMING"),
                new PublicationLink(link, "WEBTOON", "STREAMING")));
        when(webtoon.releases(link)).thenReturn(List.of(
                new PublisherChapter("100", now.minusSeconds(1), link, "WEBTOON", false),
                new PublisherChapter("101", now.plusSeconds(1), link, "WEBTOON", false),
                new PublisherChapter(null, now, link, "WEBTOON", false)));
        assertThat(schedule.latestWebtoonEpisode(title, now)).isEqualTo(100);
        verify(webtoon).releases(link);
        verifyNoMoreInteractions(webtoon);
    }

    @Test
    void publisherRecordsAppearAutomaticallyAndAreCachedWithAttribution() {
        AniListClient aniList = mock(AniListClient.class);
        MangaUpdatesChapterClient mangaUpdates = mock(MangaUpdatesChapterClient.class);
        MangaPlusChapterClient mangaPlus = mock(MangaPlusChapterClient.class);
        WebtoonChapterClient webtoon = mock(WebtoonChapterClient.class);
        var schedule = new PublisherChapterScheduleService(aniList, mangaUpdates, mangaPlus, webtoon, mock(NaverChapterClient.class));
        String link = "https://mangaplus.shueisha.co.jp/titles/100020";
        var title = new PublicationTitle(30013, new AniListMedia.AniListTitle("ONE PIECE", "One Piece", null),
                List.of(), new AniListMedia.AniListDate(1997), List.of(new PublicationLink(link, "MANGA Plus", "STREAMING")));
        var item = mock(TrackedItemResponse.class);
        when(item.anilistId()).thenReturn(30013);
        when(item.catalogMediaId()).thenReturn(7L);
        when(aniList.publicationTitles(List.of(30013))).thenReturn(List.of(title));
        when(mangaPlus.releases(link)).thenThrow(new IllegalStateException("Unavailable"));
        var date = Instant.parse("2026-12-06T00:00:00Z");
        when(mangaUpdates.releases(title, LocalDate.parse("2026-12-01"), LocalDate.parse("2027-01-01")))
                .thenReturn(List.of(new PublisherChapter("1201", date, "https://www.mangaupdates.com/series.html?id=55099564912", "MangaUpdates", true)));
        Instant start = Instant.parse("2026-12-01T00:00:00Z");
        Instant end = Instant.parse("2027-01-01T00:00:00Z");
        assertThat(schedule.releases(List.of(item), start, end)).singleElement().satisfies(event -> {
            assertThat(event.catalogMediaId()).isEqualTo(7L);
            assertThat(event.unit()).isEqualTo("1201");
            assertThat(event.sourceName()).isEqualTo("MangaUpdates");
            assertThat(event.dateOnly()).isTrue();
        });
        assertThat(schedule.releases(List.of(item), start, end)).hasSize(1);
        verify(mangaUpdates, times(1)).releases(title, LocalDate.parse("2026-12-01"), LocalDate.parse("2027-01-01"));
        verify(aniList, times(1)).publicationTitles(List.of(30013));
        verifyNoInteractions(webtoon);
    }
}
