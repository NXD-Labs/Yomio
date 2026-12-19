package com.code.DayTracker.integrations.publishers;

import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Component
public class MangaUpdatesChapterClient {
    private static final Set<String> OFFICIAL_GROUPS = Set.of("viz", "manga plus", "webtoon", "tapas", "tappytoon",
            "lezhin", "lezhin comics", "manta", "pocket comics", "k manga", "comikey", "manga up!", "mangaup!",
            "azuki", "inkr", "bilibili comics", "netcomics", "toomics", "webcomics", "copin comics");
    private final RestClient client;

    public MangaUpdatesChapterClient(RestClient.Builder builder) {
        client = builder.clone().baseUrl("https://api.mangaupdates.com/v1").build();
    }

    public List<PublisherChapter> releases(PublicationTitle title, LocalDate start, LocalDate end) {
        Long seriesId = findSeries(title);
        if (seriesId == null) return List.of();
        List<PublisherChapter> releases = new ArrayList<>();
        for (int page = 1; ; page++) {
            JsonNode response = client.post().uri("/releases/search").body(Map.of(
                    "search", seriesId.toString(), "search_type", "series", "include_metadata", true,
                    "start_date", start.toString(), "end_date", end.toString(), "orderby", "date", "page", page, "perpage", 100))
                    .retrieve().body(JsonNode.class);
            if (response == null || !response.path("results").isArray()) throw new IllegalStateException("MangaUpdates releases unavailable");
            JsonNode results = response.path("results");
            for (JsonNode hit : results) {
                JsonNode release = hit.path("record");
                if (hit.path("metadata").path("series").path("series_id").asLong(-1) != seriesId) continue;
                boolean official = false;
                for (JsonNode group : release.path("groups")) {
                    if (OFFICIAL_GROUPS.contains(group.path("name").asText("").trim().toLowerCase(Locale.ROOT))) official = true;
                }
                String chapter = release.path("chapter").asText("");
                if (!official || !chapter.matches("[0-9]+(?:\\.[0-9]+)?")) continue;
                LocalDate date;
                try { date = LocalDate.parse(release.path("release_date").asText()); }
                catch (RuntimeException exception) { continue; }
                if (date.isBefore(start) || date.isAfter(end)) continue;
                releases.add(new PublisherChapter(chapter, date.atStartOfDay(ZoneOffset.UTC).toInstant(),
                        "https://www.mangaupdates.com/series.html?id=" + seriesId, "MangaUpdates", true));
            }
            if (results.size() < 100 || page * 100 >= response.path("total_hits").asLong(Long.MAX_VALUE)) break;
        }
        return releases.stream().distinct().toList();
    }

    private Long findSeries(PublicationTitle title) {
        if (title.title() == null || title.startDate() == null || title.startDate().year() == null) return null;
        Set<String> names = new HashSet<>();
        List<String> queries = new ArrayList<>();
        for (String value : new String[]{title.title().english(), title.title().romaji(), title.title().nativeTitle()}) {
            if (value != null && !value.isBlank()) { names.add(normalize(value)); queries.add(value); }
        }
        if (title.synonyms() != null) title.synonyms().stream().filter(Objects::nonNull).map(this::normalize).forEach(names::add);
        for (String query : queries) {
            JsonNode response = client.post().uri("/series/search").body(Map.of("search", query, "perpage", 20))
                    .retrieve().body(JsonNode.class);
            if (response == null || !response.path("results").isArray()) throw new IllegalStateException("MangaUpdates search unavailable");
            Set<Long> matches = new HashSet<>();
            for (JsonNode hit : response.path("results")) {
                JsonNode record = hit.path("record");
                int year = record.path("year").asInt(-1);
                long id = record.path("series_id").asLong(-1);
                if (id > 0 && year == title.startDate().year()
                        && (names.contains(normalize(record.path("title").asText(""))) || names.contains(normalize(hit.path("hit_title").asText(""))))) {
                    matches.add(id);
                }
            }
            if (matches.size() == 1) return matches.iterator().next();
            if (matches.size() > 1) return null;
        }
        return null;
    }

    private String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
