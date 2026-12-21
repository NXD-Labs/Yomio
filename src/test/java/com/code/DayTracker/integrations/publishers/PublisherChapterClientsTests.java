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
    void kMangaUsesPublishedChapterNameAndRejectsFuturePublication() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://kmanga.kodansha.com/series")).andRespond(withSuccess("""
                <a class="c-series-item" href="/title/100/episode/10"><h3 class="c-series-item__ttl">Example Manga</h3></a>
                """, MediaType.TEXT_HTML));
        server.expect(requestTo("https://kmanga.kodansha.com/title/100/episode/10")).andRespond(withSuccess("""
                <script id="__NUXT_DATA__" type="application/json">[{}, {"title_id":2,"title_name":3,"episode_id_list":4},100,"Example Manga",[5,6],10,20]</script>
                """, MediaType.TEXT_HTML));
        server.expect(requestTo("https://kmanga.kodansha.com/title/100/episode/20")).andRespond(withSuccess("""
                <script id="__NUXT_DATA__" type="application/json">[{}, {"title_id":2,"episode_id":3,"episode_name":4,"start_time":5},100,20,"CHAPTER8 finale","2026-12-25 10:00:00"]</script>
                """, MediaType.TEXT_HTML));
        server.expect(requestTo("https://kmanga.kodansha.com/title/100/episode/10")).andRespond(withSuccess("""
                <script id="__NUXT_DATA__" type="application/json">[{}, {"title_id":2,"episode_id":3,"episode_name":4,"start_time":5},100,10,"Chapter 7(2) previous","2026-12-15 10:00:00"]</script>
                """, MediaType.TEXT_HTML));
        var client = new KMangaChapterClient(builder, new tools.jackson.databind.ObjectMapper());
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        assertThat(client.latestChapter(null, "Example Manga", now)).isEqualTo(7);
        assertThat(client.latestChapter(null, "Different Title", now)).isNull();
        server.verify();
    }

    @Test
    void kMangaAcceptsNumberWithoutSpaceAndRejectsExtras() {
        var mapper = new tools.jackson.databind.ObjectMapper();
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        var chapter = mapper.readTree("""
                [{}, {"title_id":2,"episode_id":3,"episode_name":4,"start_time":5},100,20,"CHAPTER148 To the Promised Land","2026-11-25 10:00:00"]
                """);
        var extra = mapper.readTree("""
                [{}, {"title_id":2,"episode_id":3,"episode_name":4,"start_time":5},100,20,"Extra(1) Part One","2026-12-06 10:00:00"]
                """);
        assertThat(KMangaChapterClient.publishedChapter(chapter, 100, 20, now)).isEqualTo(148);
        assertThat(KMangaChapterClient.publishedChapter(extra, 100, 20, now)).isNull();
    }

    @Test
    void lectorXdRequiresMatchingTitleAndFormatAndRejectsAmbiguousSeries() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://lectorxd.com/")).andRespond(withSuccess("""
                <div data-preference-card data-preference-type="manhwa">
                    <a href="/manga/example/leer/12.5" title="Example Capítulo 12.5">Capítulo 12.5</a>
                </div>
                <div data-preference-card data-preference-type="manga">
                    <a href="/manga/example-manga/leer/90" title="Example Capítulo 90">Capítulo 90</a>
                </div>
                <div data-preference-card data-preference-type="manhwa">
                    <a href="/manga/ambiguous-a/leer/29" title="Ambiguous Capítulo 29">Capítulo 29</a>
                    <a href="/manga/ambiguous-b/leer/45" title="Ambiguous Capítulo 45">Capítulo 45</a>
                </div>
                """, MediaType.TEXT_HTML));
        var client = new LectorXdChapterClient(builder);
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        assertThat(client.latestChapter(null, "Example", com.code.DayTracker.models.MediaType.MANHWA, now)).isEqualTo(12);
        assertThat(client.latestChapter(null, "Example", com.code.DayTracker.models.MediaType.MANGA, now)).isEqualTo(90);
        assertThat(client.latestChapter(null, "Ambiguous", com.code.DayTracker.models.MediaType.MANHWA, now)).isNull();
        assertThat(client.latestChapter(null, "Example", com.code.DayTracker.models.MediaType.ANIME, now)).isNull();
        server.verify();
    }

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
