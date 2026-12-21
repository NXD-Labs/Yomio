package com.code.DayTracker.services;

import com.code.DayTracker.dto.ReleaseEventResponse;
import com.code.DayTracker.dto.TrackedItemResponse;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import com.code.DayTracker.integrations.publishers.MangaPlusChapterClient;
import com.code.DayTracker.integrations.publishers.MangaUpdatesChapterClient;
import com.code.DayTracker.integrations.publishers.NaverChapterClient;
import com.code.DayTracker.integrations.publishers.PublisherChapter;
import com.code.DayTracker.integrations.publishers.WebtoonChapterClient;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PublisherChapterScheduleService {
    private static final Logger LOG = LoggerFactory.getLogger(PublisherChapterScheduleService.class);
    private final AniListClient aniList;
    private final MangaUpdatesChapterClient mangaUpdates;
    private final MangaPlusChapterClient mangaPlus;
    private final WebtoonChapterClient webtoon;
    private final NaverChapterClient naver;
    private final Map<CacheKey, CachedSchedule> schedules = new ConcurrentHashMap<>();
    private final Map<Integer, CachedTitle> titles = new ConcurrentHashMap<>();

    public PublisherChapterScheduleService(AniListClient aniList, MangaUpdatesChapterClient mangaUpdates,
                                           MangaPlusChapterClient mangaPlus, WebtoonChapterClient webtoon, NaverChapterClient naver) {
        this.aniList = aniList;
        this.mangaUpdates = mangaUpdates;
        this.mangaPlus = mangaPlus;
        this.webtoon = webtoon;
        this.naver = naver;
    }

    public List<ReleaseEventResponse> releases(List<TrackedItemResponse> items, Instant start, Instant end) {
        LocalDate first = start.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate last = end.atZone(ZoneOffset.UTC).toLocalDate();
        Instant now = Instant.now();
        titles.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));
        schedules.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));
        if (titles.size() > 1000) titles.clear();
        if (schedules.size() > 1000) schedules.clear();
        List<Integer> missing = items.stream().map(TrackedItemResponse::anilistId).filter(id -> id != null)
                .distinct().filter(id -> !titles.containsKey(id)).toList();
        for (int offset = 0; offset < missing.size(); offset += 50) {
            List<Integer> batch = missing.subList(offset, Math.min(missing.size(), offset + 50));
            try {
                for (PublicationTitle title : aniList.publicationTitles(batch)) {
                    titles.put(title.id(), new CachedTitle(title, now.plus(Duration.ofHours(24))));
                }
            } catch (RuntimeException exception) {
                LOG.debug("Publication links unavailable ({})", exception.getClass().getSimpleName());
            }
        }
        List<ReleaseEventResponse> result = new ArrayList<>();
        for (TrackedItemResponse item : items) {
            if (item.anilistId() == null) continue;
            CachedTitle title = titles.get(item.anilistId());
            if (title == null) continue;
            CacheKey key = new CacheKey(item.anilistId(), first, last);
            CachedSchedule cached = schedules.compute(key, (ignored, previous) -> {
                if (previous != null && Instant.now().isBefore(previous.expiresAt())) return previous;
                return new CachedSchedule(lookup(title.title(), first, last), Instant.now().plus(Duration.ofMinutes(30)));
            });
            for (PublisherChapter chapter : cached.chapters()) {
                if (chapter.dateOnly() || (!chapter.releaseAt().isBefore(start) && chapter.releaseAt().isBefore(end))) {
                    result.add(new ReleaseEventResponse(item.catalogMediaId(), chapter.unit(), chapter.releaseAt(),
                            chapter.sourceUrl(), chapter.sourceName(), chapter.dateOnly()));
                }
            }
        }
        return result;
    }

    /** Published episodes from the explicitly linked English edition, never future previews. */
    public Integer latestWebtoonEpisode(PublicationTitle title, Instant now) {
        if (title.externalLinks() == null) return null;
        return title.externalLinks().stream()
                .filter(link -> "STREAMING".equals(link.type()) && link.url() != null && validWebtoon(link.url()))
                .findFirst().map(link -> webtoon.releases(link.url()).stream()
                        .filter(chapter -> !chapter.releaseAt().isAfter(now) && chapter.unit() != null
                                && chapter.unit().matches("[0-9]{1,9}"))
                        .map(chapter -> Integer.valueOf(chapter.unit()))
                        .max(Integer::compareTo).orElse(null)).orElse(null);
    }

    private List<PublisherChapter> lookup(PublicationTitle title, LocalDate first, LocalDate last) {
        Map<String, PublisherChapter> releases = new LinkedHashMap<>();
        List<String> links = title.externalLinks() == null ? List.of() : title.externalLinks().stream()
                .filter(link -> "STREAMING".equals(link.type()) && link.url() != null).map(link -> link.url()).distinct().toList();
        // The Korean publisher provides original dates and explicitly announced free-preview countdowns.
        links.stream().filter(this::validNaver).findFirst().ifPresent(link -> {
            try { add(releases, naver.releases(link, first, last)); }
            catch (RuntimeException exception) { LOG.debug("NAVER WEBTOON metadata unavailable ({})", exception.getClass().getSimpleName()); }
        });
        if (!releases.isEmpty()) return List.copyOf(releases.values());
        // Use the English WEBTOON edition consistently to avoid mixing regional episode numbers.
        links.stream().filter(link -> validWebtoon(link)).findFirst().ifPresent(link -> {
            try { add(releases, webtoon.releases(link)); }
            catch (RuntimeException exception) { LOG.debug("WEBTOON metadata unavailable ({})", exception.getClass().getSimpleName()); }
        });
        if (!releases.isEmpty()) return List.copyOf(releases.values());
        // AniList lists the English/global MANGA Plus edition first; localized editions must not be mixed.
        links.stream().filter(link -> validMangaPlus(link)).findFirst().ifPresent(link -> {
            try { add(releases, mangaPlus.releases(link)); }
            catch (RuntimeException exception) { LOG.debug("MANGA Plus metadata unavailable ({})", exception.getClass().getSimpleName()); }
        });
        try { add(releases, mangaUpdates.releases(title, first, last)); }
        catch (RuntimeException exception) { LOG.debug("MangaUpdates metadata unavailable ({})", exception.getClass().getSimpleName()); }
        return List.copyOf(releases.values());
    }

    private void add(Map<String, PublisherChapter> releases, List<PublisherChapter> values) {
        for (PublisherChapter value : values) {
            String key = value.unit() == null ? "next:" + value.releaseAt() : new BigDecimal(value.unit()).stripTrailingZeros().toPlainString();
            PublisherChapter normalized = value.unit() == null ? value : new PublisherChapter(key, value.releaseAt(), value.sourceUrl(), value.sourceName(), value.dateOnly());
            releases.putIfAbsent(key, normalized);
        }
    }

    private boolean validNaver(String link) {
        try {
            URI uri = URI.create(link);
            return ("comic.naver.com".equalsIgnoreCase(uri.getHost()) || "m.comic.naver.com".equalsIgnoreCase(uri.getHost()))
                    && uri.getPath().startsWith("/webtoon/list") && uri.getRawQuery() != null
                    && uri.getRawQuery().matches("(?:.*&)?titleId=[0-9]+(?:&.*)?");
        } catch (IllegalArgumentException exception) { return false; }
    }

    private boolean validWebtoon(String link) {
        try {
            URI uri = URI.create(link);
            return ("www.webtoons.com".equalsIgnoreCase(uri.getHost()) || "webtoons.com".equalsIgnoreCase(uri.getHost()))
                    && uri.getPath().startsWith("/en/") && uri.getRawQuery() != null
                    && uri.getRawQuery().matches("(?:.*&)?title_no=[0-9]+(?:&.*)?");
        } catch (IllegalArgumentException exception) { return false; }
    }

    private boolean validMangaPlus(String link) {
        try {
            URI uri = URI.create(link);
            return "mangaplus.shueisha.co.jp".equalsIgnoreCase(uri.getHost())
                    && uri.getPath().matches("/titles/[0-9]+");
        } catch (IllegalArgumentException exception) { return false; }
    }

    private record CacheKey(Integer anilistId, LocalDate first, LocalDate last) {}
    private record CachedSchedule(List<PublisherChapter> chapters, Instant expiresAt) {}
    private record CachedTitle(PublicationTitle title, Instant expiresAt) {}
}
