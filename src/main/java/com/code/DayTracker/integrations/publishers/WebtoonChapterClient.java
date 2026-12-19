package com.code.DayTracker.integrations.publishers;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WebtoonChapterClient {
    private final RestClient client;

    public WebtoonChapterClient(RestClient.Builder builder) {
        client = builder.clone().baseUrl("https://m.webtoons.com").build();
    }

    public List<PublisherChapter> releases(String titleUrl) {
        URI url = URI.create(titleUrl);
        String titleNo = java.util.Arrays.stream(url.getRawQuery().split("&"))
                .filter(param -> param.matches("title_no=[0-9]+"))
                .map(param -> param.substring("title_no=".length())).findFirst().orElseThrow();
        List<PublisherChapter> releases = new ArrayList<>();
        Set<Long> cursors = new HashSet<>();
        Long cursor = null;
        do {
            Long pageCursor = cursor;
            EpisodeResponse response = client.get().uri(builder -> {
                builder.path("/api/v1/webtoon/{id}/episodes").queryParam("pageSize", 1000);
                if (pageCursor != null) builder.queryParam("cursor", pageCursor);
                return builder.build(titleNo);
            }).retrieve().body(EpisodeResponse.class);
            if (response == null || response.result() == null || response.result().episodeList() == null) {
                throw new IllegalStateException("WEBTOON schedule unavailable");
            }
            for (Episode episode : response.result().episodeList()) {
                if (episode.episodeNo() == null || episode.exposureDateMillis() == null || episode.exposureDateMillis() <= 0) continue;
                String source = "https://www.webtoons.com" + url.getRawPath() + "?title_no=" + titleNo;
                if (episode.viewerLink() != null && episode.viewerLink().startsWith("/") && !episode.viewerLink().startsWith("//")) {
                    source = "https://www.webtoons.com" + episode.viewerLink();
                }
                releases.add(new PublisherChapter(episode.episodeNo().toString(), Instant.ofEpochMilli(episode.exposureDateMillis()), source, "WEBTOON", false));
            }
            cursor = response.result().nextCursor();
        } while (cursor != null && cursor > 0 && cursors.add(cursor));
        return releases;
    }

    private record EpisodeResponse(EpisodeResult result) {}
    private record EpisodeResult(List<Episode> episodeList, Long nextCursor) {}
    private record Episode(Integer episodeNo, Long exposureDateMillis, String viewerLink) {}
}
