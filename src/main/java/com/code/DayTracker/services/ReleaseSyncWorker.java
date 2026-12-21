package com.code.DayTracker.services;

import com.code.DayTracker.dto.ReleaseSnapshot;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.integrations.anilist.AniListMedia;
import com.code.DayTracker.integrations.mangadex.MangaDexClient;
import com.code.DayTracker.integrations.publishers.KMangaChapterClient;
import com.code.DayTracker.integrations.publishers.LectorXdChapterClient;
import com.code.DayTracker.models.MediaType;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

@Service
public class ReleaseSyncWorker {
    private static final Logger LOG = LoggerFactory.getLogger(ReleaseSyncWorker.class);
    private static final Set<String> ACTIVE = Set.of("RELEASING", "NOT_YET_RELEASED", "HIATUS");
    private static final Set<String> TERMINAL = Set.of("FINISHED", "CANCELLED");
    private final ReleaseSyncStore store;
    private final AniListClient aniList;
    private final MangaDexClient mangaDex;
    private final PublisherChapterScheduleService publishers;
    private final KMangaChapterClient kManga;
    private final LectorXdChapterClient lectorXd;
    private final ApplicationEventPublisher events;
    private final boolean enabled;
    private final Duration discoveryInterval;
    private final int batchSize;
    private final AtomicBoolean refreshRequested;
    // All state below belongs exclusively to the single fixed-delay scheduler invocation.
    private final Map<Long, Pending> pending = new HashMap<>();
    private final Map<Integer, MangaSource> mangaSources = new HashMap<>();
    private Instant nextDiscovery = Instant.now().plus(Duration.ofMinutes(5));
    private Instant providerRetryAt = Instant.MIN;
    private Instant mangaRetryAt = Instant.MIN;
    private Instant nextForcedDiscovery = Instant.MIN;

    public ReleaseSyncWorker(ReleaseSyncStore store, AniListClient aniList, MangaDexClient mangaDex,
                             ApplicationEventPublisher events, PublisherChapterScheduleService publishers,
                             KMangaChapterClient kManga, LectorXdChapterClient lectorXd,
                             @Value("${app.release-sync.enabled:true}") boolean enabled,
                             @Value("${app.release-sync.discovery-hours:6}") long discoveryHours,
                             @Value("${app.release-sync.batch-size:20}") int batchSize,
                             @Value("${app.catalog.release-audit-on-startup:false}") boolean auditOnStartup) {
        this.store = store;
        this.aniList = aniList;
        this.mangaDex = mangaDex;
        this.events = events;
        this.publishers = publishers;
        this.kManga = kManga;
        this.lectorXd = lectorXd;
        this.enabled = enabled;
        this.discoveryInterval = Duration.ofHours(Math.max(1, discoveryHours));
        this.batchSize = Math.max(1, Math.min(50, batchSize));
        this.refreshRequested = new AtomicBoolean(auditOnStartup);
    }

    /** Requests are coalesced and handled on the background scheduler, never on a servlet thread. */
    public boolean requestRefresh() {
        if (!enabled) return false;
        refreshRequested.set(true);
        return true;
    }

    @Scheduled(fixedDelayString = "${app.release-sync.tick-ms:60000}", initialDelay = 60000)
    public void tick() {
        if (!enabled) return;
        Instant now = Instant.now();
        try {
            boolean forced = refreshRequested.get() && !now.isBefore(nextForcedDiscovery);
            if (forced || !now.isBefore(nextDiscovery)) {
                discover(now, forced);
                if (forced) refreshRequested.set(false);
                if (forced) nextForcedDiscovery = now.plus(Duration.ofMinutes(10));
                nextDiscovery = now.plus(discoveryInterval);
            }
            if (!now.isBefore(providerRetryAt)) processDue(now);
        } catch (RuntimeException exception) {
            LOG.warn("Release sync tick failed ({})", exception.getClass().getSimpleName());
            // Avoid repeatedly waking the database if discovery or persistence is unavailable.
            nextDiscovery = now.plus(Duration.ofMinutes(30));
            nextForcedDiscovery = nextDiscovery;
            providerRetryAt = now.plus(Duration.ofMinutes(30));
        }
    }

    private void discover(Instant now, boolean forced) {
        Map<Long, Pending> discovered = new HashMap<>();
        List<Long> externalChanges = new ArrayList<>();
        for (ReleaseSnapshot snapshot : store.discover()) {
            Pending existing = pending.get(snapshot.id());
            boolean sameRelease = existing != null && samePublication(existing.snapshot(), snapshot);
            if (existing != null && !sameRelease) externalChanges.add(snapshot.id());
            Instant due = !forced && sameRelease ? existing.dueAt() : now;
            discovered.put(snapshot.id(), new Pending(snapshot, due));
        }
        pending.keySet().stream().filter(id -> !discovered.containsKey(id)).forEach(externalChanges::add);
        pending.clear();
        pending.putAll(discovered);
        mangaSources.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));
        if (!externalChanges.isEmpty()) events.publishEvent(new ReleaseCatalogChanged(externalChanges));
        LOG.info("Release sync discovered {} active catalog titles", pending.size());
    }

    private boolean samePublication(ReleaseSnapshot previous, ReleaseSnapshot current) {
        return previous.type() == current.type()
                && Objects.equals(previous.status(), current.status())
                && Objects.equals(previous.latestUnit(), current.latestUnit())
                && Objects.equals(previous.nextReleaseAt(), current.nextReleaseAt())
                && Objects.equals(previous.episodes(), current.episodes())
                && Objects.equals(previous.chapters(), current.chapters());
    }

    private void processDue(Instant now) {
        List<Pending> due = pending.values().stream()
                .filter(item -> !item.dueAt().isAfter(now))
                .sorted(Comparator.comparing((Pending item) -> !nearRelease(item.snapshot(), now))
                        .thenComparing(Pending::dueAt).thenComparing(item -> item.snapshot().id()))
                .limit(batchSize).toList();
        if (due.isEmpty()) return;
        Map<Integer, AniListMedia> responses = new HashMap<>();
        try {
            for (AniListMedia media : aniList.releaseDetails(due.stream().map(item -> item.snapshot().anilistId()).toList())) {
                responses.put(media.id(), media);
            }
        } catch (RuntimeException exception) {
            providerRetryAt = Instant.now().plus(Duration.ofHours(1));
            LOG.warn("Release provider batch unavailable ({})", exception.getClass().getSimpleName());
            return;
        }
        Map<Integer, AniListClient.PublicationTitle> publicationTitles = new HashMap<>();
        List<Integer> mangaIds = due.stream().map(Pending::snapshot).filter(this::isManga)
                .map(ReleaseSnapshot::anilistId).toList();
        if (!mangaIds.isEmpty()) {
            try {
                for (var title : aniList.publicationTitles(mangaIds)) publicationTitles.put(title.id(), title);
            } catch (RuntimeException exception) {
                LOG.debug("Publication links unavailable ({})", exception.getClass().getSimpleName());
            }
        }
        List<ReleaseSyncStore.Change> changes = new ArrayList<>();
        for (Pending item : due) {
            ReleaseSnapshot snapshot = item.snapshot();
            AniListMedia response = responses.get(snapshot.anilistId());
            try {
                if (response == null || response.status() == null) {
                    retry(snapshot, Duration.ofHours(3));
                    continue;
                }
                ReleaseSnapshot current = resolve(snapshot, response, publicationTitles.get(snapshot.anilistId()));
                if (snapshot.equals(current)) reschedule(current);
                else changes.add(new ReleaseSyncStore.Change(snapshot, current));
            } catch (HttpClientErrorException.TooManyRequests exception) {
                retry(snapshot, Duration.ofHours(1));
                mangaRetryAt = Instant.now().plus(Duration.ofHours(1));
            } catch (RuntimeException exception) {
                retry(snapshot, Duration.ofHours(3));
                LOG.warn("Release lookup failed for catalog id {} ({})", snapshot.id(), exception.getClass().getSimpleName());
            }
        }
        if (changes.isEmpty()) return;
        // Transaction commits before any notification. No DB connection is held during provider calls.
        Set<Long> committed = Set.copyOf(store.apply(changes));
        for (ReleaseSyncStore.Change change : changes) {
            if (committed.contains(change.current().id())) {
                reschedule(change.current());
            } else {
                nextDiscovery = Instant.now();
            }
        }
        if (!committed.isEmpty()) {
            events.publishEvent(new ReleaseCatalogChanged(List.copyOf(committed)));
            LOG.info("Release sync committed {} changed catalog titles", committed.size());
        }
    }

    private ReleaseSnapshot resolve(ReleaseSnapshot old, AniListMedia media, AniListClient.PublicationTitle publicationTitle) {
        String status = media.status();
        if (!ACTIVE.contains(status) && !TERMINAL.contains(status)) return old;
        boolean anime = old.type() == MediaType.ANIME || old.type() == MediaType.MOVIE;
        Integer unit = old.latestUnit();
        Instant nextRelease = old.nextReleaseAt();
        Integer episodes = old.episodes();
        Integer chapters = old.chapters();
        if (anime && media.episodes() != null) episodes = media.episodes();
        if (!anime && media.chapters() != null) chapters = media.chapters();
        if ("FINISHED".equals(status)) {
            Integer total = anime ? media.episodes() : media.chapters();
            if (total != null) unit = total;
            nextRelease = null;
        } else if ("CANCELLED".equals(status) || "HIATUS".equals(status)) {
            nextRelease = null;
        } else if (anime && media.nextAiringEpisode() != null) {
            var airing = media.nextAiringEpisode();
            if (airing.episode() != null && airing.episode() > 0) {
                // AniList confirms the previous episode once the next scheduled episode advances.
                unit = airing.episode() - 1;
            }
            if (airing.airingAt() != null) nextRelease = Instant.ofEpochSecond(airing.airingAt());
        } else if (!anime && "RELEASING".equals(status)) {
            Integer published = null;
            if (publicationTitle != null) {
                try {
                    published = publishers.latestWebtoonEpisode(publicationTitle, Instant.now());
                } catch (RuntimeException exception) {
                    LOG.debug("WEBTOON release metadata unavailable ({})", exception.getClass().getSimpleName());
                }
            }
            if (published == null && old.type() == MediaType.MANGA) {
                try {
                    published = kManga.latestChapter(publicationTitle, old.title(), Instant.now());
                    if (published != null && !Objects.equals(unit, greater(unit, published)))
                        LOG.info("K MANGA confirmed catalog id {} chapter {}", old.id(), published);
                } catch (RuntimeException exception) {
                    LOG.debug("K MANGA metadata unavailable ({})", exception.getClass().getSimpleName());
                }
            }
            if (published == null) {
                try {
                    published = lectorXd.latestChapter(publicationTitle, old.title(), old.type(), Instant.now());
                    if (published != null && !Objects.equals(unit, greater(unit, published)))
                        LOG.info("LectorXD confirmed catalog id {} chapter {}", old.id(), published);
                } catch (RuntimeException exception) {
                    LOG.debug("LectorXD metadata unavailable ({})", exception.getClass().getSimpleName());
                }
                if (published == null && !Instant.now().isBefore(mangaRetryAt)) published = latestMangaChapter(old);
            }
            unit = greater(unit, published);
            nextRelease = null;
        }
        return new ReleaseSnapshot(old.id(), old.anilistId(), old.type(), old.title(), status,
                unit, nextRelease, episodes, chapters, old.lastSyncedAt());
    }

    private Integer latestMangaChapter(ReleaseSnapshot snapshot) {
        Instant now = Instant.now();
        MangaSource source = mangaSources.get(snapshot.anilistId());
        if (source == null || !now.isBefore(source.expiresAt())) {
            String language = snapshot.type() == MediaType.MANHWA ? "ko" : "ja";
            pauseBetweenMangaRequests();
            var match = mangaDex.searchTitles(snapshot.title(), 10, language).stream()
                    .filter(title -> Objects.equals(title.anilistId(), snapshot.anilistId())).findFirst().orElse(null);
            source = new MangaSource(match == null ? null : match.mangaDexId(), now.plus(Duration.ofHours(24)));
            mangaSources.put(snapshot.anilistId(), source);
        }
        if (source.id() == null) return null;
        // The title's lastChapter metadata can describe the final chapter. Confirm availability in the feed.
        pauseBetweenMangaRequests();
        String value = mangaDex.latestPublishedChapter(source.id());
        if (value == null) return null;
        try {
            double chapter = Double.parseDouble(value);
            return Double.isFinite(chapter) && chapter >= 0 && chapter <= Integer.MAX_VALUE ? (int) Math.floor(chapter) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void pauseBetweenMangaRequests() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Release sync interrupted", exception);
        }
    }

    private boolean nearRelease(ReleaseSnapshot snapshot, Instant now) {
        Instant date = snapshot.nextReleaseAt();
        return date != null && date.isAfter(now.minus(Duration.ofHours(2)))
                && !date.isAfter(now.plus(Duration.ofMinutes(15)));
    }

    private boolean isManga(ReleaseSnapshot snapshot) {
        return snapshot.type() == MediaType.MANGA || snapshot.type() == MediaType.MANHWA;
    }

    private Integer greater(Integer old, Integer value) {
        if (value == null) return old;
        return old == null ? value : Math.max(old, value);
    }

    private void retry(ReleaseSnapshot snapshot, Duration delay) {
        pending.put(snapshot.id(), new Pending(snapshot, Instant.now().plus(delay)));
    }

    private void reschedule(ReleaseSnapshot snapshot) {
        if (!ACTIVE.contains(snapshot.status())) {
            pending.remove(snapshot.id());
            return;
        }
        Instant now = Instant.now();
        Instant date = snapshot.nextReleaseAt();
        Duration delay = Duration.ofHours(isManga(snapshot) ? 3 : 6);
        if ("NOT_YET_RELEASED".equals(snapshot.status()) || "HIATUS".equals(snapshot.status())) {
            delay = Duration.ofHours(24);
        }
        if (date != null) {
            Instant expected = date.plus(Duration.ofMinutes(5));
            if (expected.isAfter(now)) {
                Instant routine = now.plus(delay);
                pending.put(snapshot.id(), new Pending(snapshot, expected.isBefore(routine) ? expected : routine));
                return;
            }
            if (date.isAfter(now.minus(Duration.ofHours(2)))) delay = Duration.ofMinutes(15);
        }
        retry(snapshot, delay);
    }

    private record Pending(ReleaseSnapshot snapshot, Instant dueAt) {}
    private record MangaSource(String id, Instant expiresAt) {}
}
