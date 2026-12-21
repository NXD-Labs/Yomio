package com.code.DayTracker.integrations.publishers;

import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import com.code.DayTracker.models.MediaType;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class LectorXdChapterClient {
    private static final Pattern CHAPTER_PATH = Pattern.compile("/manga/([a-z0-9-]+)/leer/([0-9]{1,7}(?:\\.[0-9]{1,3})?)");
    private final RestClient client;
    private List<Entry> entries = List.of();
    private Instant expiresAt = Instant.MIN;

    public LectorXdChapterClient(RestClient.Builder builder) {
        client = builder.clone().baseUrl("https://lectorxd.com").defaultHeader("User-Agent", "Yomio/1.0 (metadata only)").build();
    }

    public synchronized Integer latestChapter(PublicationTitle title, String catalogTitle, MediaType type, Instant now) {
        if (!now.isBefore(expiresAt)) {
            // One public recent-list request per cache interval; never open a reader or private API.
            entries = List.of();
            expiresAt = now.plus(Duration.ofHours(1));
            byte[] html = client.get().uri("/").retrieve().body(byte[].class);
            entries = parse(html == null ? null : new String(html, java.nio.charset.StandardCharsets.UTF_8));
        }
        Set<String> names = PublicationNames.names(title, catalogTitle);
        String format = type == MediaType.MANGA ? "manga" : type == MediaType.MANHWA ? "manhwa" : "";
        List<Entry> matches = entries.stream().filter(entry -> entry.type().equals(format) && names.contains(entry.name())).toList();
        if (matches.stream().map(Entry::slug).distinct().count() != 1) return null;
        return matches.stream().map(Entry::chapter).max(Integer::compareTo).orElse(null);
    }

    static List<Entry> parse(String html) {
        List<Entry> result = new ArrayList<>();
        if (html == null) return result;
        for (var card : Jsoup.parse(html).select("[data-preference-card][data-preference-type]")) {
            String type = card.attr("data-preference-type").strip().toLowerCase(java.util.Locale.ROOT);
            if (!type.equals("manga") && !type.equals("manhwa")) continue;
            for (var link : card.select("a[href][title]")) {
                var path = CHAPTER_PATH.matcher(link.attr("href"));
                if (!path.matches()) continue;
                String suffix = " Cap\u00edtulo " + path.group(2);
                String label = link.attr("title");
                if (!label.endsWith(suffix)) continue;
                String name = PublicationNames.normalize(label.substring(0, label.length() - suffix.length()));
                if (name.isBlank()) continue;
                int chapter = new java.math.BigDecimal(path.group(2)).intValue();
                result.add(new Entry(name, type, path.group(1), chapter));
            }
        }
        return List.copyOf(result);
    }

    record Entry(String name, String type, String slug, Integer chapter) {}
}
