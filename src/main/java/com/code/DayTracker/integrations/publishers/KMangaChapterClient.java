package com.code.DayTracker.integrations.publishers;

import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class KMangaChapterClient {
    private static final Pattern DETAIL_PATH = Pattern.compile("/title/([0-9]+)/episode/([0-9]+)");
    private static final Pattern CHAPTER = Pattern.compile("(?i)^Chapter\\s*([0-9]{1,7})(?:\\.[0-9]{1,3})?(?:\\s*\\([0-9]{1,3}\\))?(?:\\s.*)?$");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private final RestClient client;
    private final ObjectMapper objectMapper;
    private List<Entry> index = List.of();
    private Instant expiresAt = Instant.MIN;

    public KMangaChapterClient(RestClient.Builder builder, ObjectMapper objectMapper) {
        client = builder.clone().baseUrl("https://kmanga.kodansha.com").defaultHeader("User-Agent", "Yomio/1.0 (metadata only)").build();
        this.objectMapper = objectMapper;
    }

    public synchronized Integer latestChapter(PublicationTitle title, String catalogTitle, Instant now) {
        if (!now.isBefore(expiresAt)) {
            index = List.of();
            expiresAt = now.plus(Duration.ofHours(6));
            index = parseIndex(client.get().uri("/series").retrieve().body(String.class));
        }
        Set<String> names = PublicationNames.names(title, catalogTitle);
        List<Entry> matches = index.stream().filter(entry -> names.contains(entry.name())).toList();
        if (matches.stream().map(Entry::titleId).distinct().count() != 1) return null;
        Entry match = matches.getFirst();
        JsonNode payload = detail(match.titleId(), match.episodeId());
        JsonNode metadata = titleMetadata(payload, match.titleId());
        if (metadata == null || (!names.contains(PublicationNames.normalize(value(payload, metadata, "title_name").asText("")))
                && !names.contains(PublicationNames.normalize(value(payload, metadata, "title_in_japanese").asText(""))))) return null;
        JsonNode episodes = value(payload, metadata, "episode_id_list");
        if (!episodes.isArray()) return null;
        // Public series pages point to their first episode. The ordered IDs in the page metadata identify recent episodes.
        for (int i = episodes.size() - 1; i >= Math.max(0, episodes.size() - 3); i--) {
            long episodeId = dereference(payload, episodes.get(i)).asLong(0);
            if (episodeId <= 0) continue;
            Integer chapter = publishedChapter(detail(match.titleId(), episodeId), match.titleId(), episodeId, now);
            if (chapter != null) return chapter;
        }
        return null;
    }

    private JsonNode detail(long titleId, long episodeId) {
        String html = client.get().uri("/title/{titleId}/episode/{episodeId}", titleId, episodeId).retrieve().body(String.class);
        var script = html == null ? null : Jsoup.parse(html).selectFirst("script#__NUXT_DATA__[type=application/json]");
        if (script == null) throw new IllegalStateException("K MANGA metadata unavailable");
        JsonNode payload = objectMapper.readTree(script.data());
        if (!payload.isArray()) throw new IllegalStateException("K MANGA metadata invalid");
        return payload;
    }

    static List<Entry> parseIndex(String html) {
        List<Entry> result = new ArrayList<>();
        if (html == null) return result;
        for (var link : Jsoup.parse(html).select("a.c-series-item[href]")) {
            var matcher = DETAIL_PATH.matcher(link.attr("href"));
            var name = link.selectFirst(".c-series-item__ttl");
            if (matcher.matches() && name != null) {
                result.add(new Entry(PublicationNames.normalize(name.text()), Long.parseLong(matcher.group(1)), Long.parseLong(matcher.group(2))));
            }
        }
        return List.copyOf(result);
    }

    static JsonNode titleMetadata(JsonNode payload, long titleId) {
        for (JsonNode node : payload) {
            if (node.isObject() && node.has("episode_id_list") && node.has("title_name")
                    && value(payload, node, "title_id").asLong(0) == titleId) return node;
        }
        return null;
    }

    static Integer publishedChapter(JsonNode payload, long titleId, long episodeId, Instant now) {
        for (JsonNode node : payload) {
            if (!node.isObject() || !node.has("episode_name") || value(payload, node, "title_id").asLong(0) != titleId
                    || value(payload, node, "episode_id").asLong(0) != episodeId) continue;
            var match = CHAPTER.matcher(value(payload, node, "episode_name").asText(""));
            String start = value(payload, node, "start_time").asText("");
            if (!match.matches() || start.isBlank()) continue;
            try {
                // The public payload has a timezone-free timestamp. UTC-12 is conservative for publication eligibility.
                if (!LocalDateTime.parse(start, DATE).toInstant(ZoneOffset.ofHours(-12)).isAfter(now)) {
                    return Integer.valueOf(match.group(1));
                }
            } catch (java.time.format.DateTimeParseException ignored) { /* Unverified date. */ }
        }
        return null;
    }

    private static JsonNode value(JsonNode payload, JsonNode node, String key) {
        return dereference(payload, node.path(key));
    }

    private static JsonNode dereference(JsonNode payload, JsonNode index) {
        return index.isIntegralNumber() && index.asInt(-1) >= 0 ? payload.path(index.asInt()) : payload.path(-1);
    }

    record Entry(String name, long titleId, long episodeId) {}
}
