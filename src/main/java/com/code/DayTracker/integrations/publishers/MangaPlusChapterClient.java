package com.code.DayTracker.integrations.publishers;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Component
public class MangaPlusChapterClient {
    private static final Pattern CHAPTER = Pattern.compile("(?i)^(?:#|chapter\\s*|ch\\.?\\s*)?([0-9]+(?:\\.[0-9]+)?)$");
    private final RestClient client;

    public MangaPlusChapterClient(RestClient.Builder builder) {
        this.client = builder.clone().baseUrl("https://jumpg-webapi.tokyo-cdn.com/api").build();
    }

    public List<PublisherChapter> releases(String titleUrl) {
        String titleId = URI.create(titleUrl).getPath().substring("/titles/".length());
        if (!titleId.matches("[0-9]+")) return List.of();
        JsonNode response = client.get().uri(builder -> builder.path("/title_detailV3")
                .queryParam("title_id", titleId).queryParam("format", "json").build())
                .retrieve().body(JsonNode.class);
        JsonNode details = response == null ? null : response.path("success").path("titleDetailView");
        if (details == null || !details.isObject()) throw new IllegalStateException("MANGA Plus schedule unavailable");
        List<PublisherChapter> releases = new ArrayList<>();
        readChapters(details.path("firstChapterList"), titleUrl, releases);
        readChapters(details.path("lastChapterList"), titleUrl, releases);
        readChapters(details.path("chapterListV2"), titleUrl, releases);
        for (JsonNode group : details.path("chapterListGroup")) {
            readChapters(group.path("firstChapterList"), titleUrl, releases);
            readChapters(group.path("lastChapterList"), titleUrl, releases);
            readChapters(group.path("chapters"), titleUrl, releases);
        }
        long next = details.path("nextTimeStamp").asLong(0);
        if (next > Instant.now().getEpochSecond() && releases.stream().noneMatch(chapter -> chapter.releaseAt().equals(Instant.ofEpochSecond(next)))) {
            // The publisher explicitly announces the next release time. Its chapter name may be omitted.
            releases.add(new PublisherChapter(null, Instant.ofEpochSecond(next), titleUrl, "MANGA Plus", false));
        }
        return releases.stream().distinct().toList();
    }

    private void readChapters(JsonNode values, String source, List<PublisherChapter> releases) {
        if (!values.isArray()) return;
        for (JsonNode value : values) {
            var matcher = CHAPTER.matcher(value.path("name").asText("").trim());
            long date = value.path("startTimeStamp").asLong(0);
            if (matcher.matches() && date > 0) {
                releases.add(new PublisherChapter(matcher.group(1), Instant.ofEpochSecond(date), source, "MANGA Plus", false));
            }
        }
    }
}
