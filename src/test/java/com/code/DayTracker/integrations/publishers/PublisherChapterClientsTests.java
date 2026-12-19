package com.code.DayTracker.integrations.publishers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import com.code.DayTracker.integrations.anilist.AniListMedia;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PublisherChapterClientsTests {
    @Test
    void mangaUpdatesUsesExactIdentityAndPublisherRecordsOnly() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.mangaupdates.com/v1/series/search"))
                .andRespond(withSuccess("""
                        {"results":[{"record":{"title":"One Piece","year":"1997","series_id":55099564912}},{"record":{"title":"One Piece Party","year":"2014","series_id":99}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.mangaupdates.com/v1/releases/search"))
                .andExpect(jsonPath("$.search").value("55099564912"))
                .andExpect(jsonPath("$.start_date").value("2026-12-01"))
                .andRespond(withSuccess("""
                        {"total_hits":3,"results":[
                          {"record":{"chapter":"1201","release_date":"2026-12-06","groups":[{"name":"MANGA Plus"}]},"metadata":{"series":{"series_id":55099564912}}},
                          {"record":{"chapter":"1202","release_date":"2026-12-10","groups":[{"name":"Fan Group"}]},"metadata":{"series":{"series_id":55099564912}}},
                          {"record":{"chapter":"2","release_date":"2026-12-10","groups":[{"name":"Viz"}]},"metadata":{"series":{"series_id":99}}}
                        ]}
                        """, MediaType.APPLICATION_JSON));
        var title = new PublicationTitle(30013, new AniListMedia.AniListTitle("ONE PIECE", "One Piece", null), List.of(), new AniListMedia.AniListDate(1997), List.of());
        var releases = new MangaUpdatesChapterClient(builder).releases(title, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"));
        assertThat(releases).singleElement().satisfies(chapter -> {
            assertThat(chapter.unit()).isEqualTo("1201");
            assertThat(chapter.dateOnly()).isTrue();
            assertThat(chapter.releaseAt()).isEqualTo(Instant.parse("2026-12-06T00:00:00Z"));
        });
        server.verify();
    }

    @Test
    void webtoonUsesPublishedTimestampAndFollowsCursor() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://m.webtoons.com/api/v1/webtoon/95/episodes?pageSize=1000"))
                .andRespond(withSuccess("""
                        {"result":{"episodeList":[{"episodeNo":1,"exposureDateMillis":1404176400000,"viewerLink":"/en/fantasy/tower-of-god/viewer?title_no=95&episode_no=1"}],"nextCursor":10}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://m.webtoons.com/api/v1/webtoon/95/episodes?pageSize=1000&cursor=10"))
                .andRespond(withSuccess("""
                        {"result":{"episodeList":[{"episodeNo":2,"exposureDateMillis":1404276400000}],"nextCursor":0}}
                        """, MediaType.APPLICATION_JSON));
        var releases = new WebtoonChapterClient(builder).releases("http://www.webtoons.com/en/fantasy/tower-of-god/list?title_no=95");
        assertThat(releases).extracting(PublisherChapter::unit).containsExactly("1", "2");
        assertThat(releases.getFirst().releaseAt()).isEqualTo(Instant.ofEpochMilli(1404176400000L));
        server.verify();
    }

    @Test
    void mangaPlusUsesAnnouncedTimeWithoutInventingChapterNumber() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        long upcoming = Instant.now().plusSeconds(86400).getEpochSecond();
        server.expect(requestTo("https://jumpg-webapi.tokyo-cdn.com/api/title_detailV3?title_id=100020&format=json"))
                .andRespond(withSuccess("""
                        {"success":{"titleDetailView":{"lastChapterList":[{"name":"#1201","startTimeStamp":1796511600}],"nextTimeStamp":%d}}}
                        """.formatted(upcoming), MediaType.APPLICATION_JSON));
        var releases = new MangaPlusChapterClient(builder).releases("https://mangaplus.shueisha.co.jp/titles/100020");
        assertThat(releases).hasSize(2);
        assertThat(releases.getLast().unit()).isNull();
        assertThat(releases.getLast().releaseAt()).isEqualTo(Instant.ofEpochSecond(upcoming));
        server.verify();
    }
    @Test
    void naverIncludesOriginalDatesAndExplicitFreeCountdownWithoutGuessingTime() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        String published = today.minusDays(4).format(java.time.format.DateTimeFormatter.ofPattern("yy.MM.dd"));
        server.expect(requestTo("https://comic.naver.com/api/article/list?titleId=717481&page=1"))
                .andRespond(withSuccess("""
                        {"articleList":[{"no":426,"serviceDateDescription":"%s"}],
                         "chargeFolderArticleList":[{"no":427,"serviceDateDescription":"3일 후 무료"},{"no":428,"serviceDateDescription":"미리보기"}],
                         "pageInfo":{"totalPages":1}}
                        """.formatted(published), MediaType.APPLICATION_JSON));
        var releases = new NaverChapterClient(builder).releases("http://comic.naver.com/webtoon/list.nhn?titleId=717481",
                today.minusDays(7), today.plusDays(10));
        assertThat(releases).extracting(PublisherChapter::unit).containsExactlyInAnyOrder("426", "427");
        assertThat(releases.stream().filter(release -> "427".equals(release.unit())).findFirst()).hasValueSatisfying(release -> {
            assertThat(release.sourceName()).isEqualTo("NAVER WEBTOON (FREE)");
            assertThat(release.dateOnly()).isTrue();
            assertThat(release.releaseAt()).isEqualTo(today.plusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        });
        server.verify();
    }

}
