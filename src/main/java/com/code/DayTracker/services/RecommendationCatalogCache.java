package com.code.DayTracker.services;

import com.code.DayTracker.dto.CatalogMediaResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class RecommendationCatalogCache {
    private final RecommendationDataStore store;
    private final Duration lifetime;
    private final int perFormat;
    private final AtomicLong catalogChanges = new AtomicLong();
    private long snapshotVersion;
    private volatile Snapshot snapshot;
    private volatile Instant retryAt = Instant.MIN;

    public RecommendationCatalogCache(RecommendationDataStore store,
                                      @Value("${app.recommendations.catalog-hours:6}") long hours,
                                      @Value("${app.recommendations.candidates-per-format:1500}") int perFormat) {
        this.store = store;
        this.lifetime = Duration.ofHours(Math.max(1, hours));
        this.perFormat = Math.max(100, Math.min(3000, perFormat));
    }

    public Snapshot current() {
        Snapshot current = snapshot;
        if (fresh(current)) return current;
        synchronized (this) {
            current = snapshot;
            if (fresh(current)) return current;
            if (Instant.now().isBefore(retryAt)) {
                if (current != null) return current;
                throw new IllegalStateException("Recommendation catalog temporarily unavailable");
            }
            try {
                long revision = catalogChanges.get();
                List<Candidate> candidates = store.catalogCandidates(perFormat).stream()
                        .map(media -> new Candidate(media, RecommendationRanker.genres(media.genres())))
                        .toList();
                Map<Long, Candidate> byId = candidates.stream().collect(Collectors.toUnmodifiableMap(
                        candidate -> candidate.media().id(), Function.identity()));
                snapshot = new Snapshot(++snapshotVersion, revision,
                        Instant.now(), candidates, byId);
                return snapshot;
            } catch (RuntimeException exception) {
                retryAt = Instant.now().plusSeconds(30);
                if (current != null) return current;
                throw exception;
            }
        }
    }

    public boolean isVersionCurrent(long version) {
        Snapshot current = snapshot;
        return current != null && current.version() == version
                && (fresh(current) || Instant.now().isBefore(retryAt));
    }

    private boolean fresh(Snapshot current) {
        if (current == null) return false;
        Instant now = Instant.now();
        if (!now.isBefore(current.loadedAt().plus(lifetime))) return false;
        // Release events can be frequent. Rebuild only on demand and at most once per 30 minutes.
        return current.revision() == catalogChanges.get()
                || now.isBefore(current.loadedAt().plus(Duration.ofMinutes(30)));
    }

    @EventListener
    public void catalogChanged(ReleaseCatalogChanged event) {
        catalogChanges.incrementAndGet();
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void catalogImported(RecommendationCatalogChanged event) {
        catalogChanges.incrementAndGet();
    }

    @TransactionalEventListener
    public synchronized void adultClassificationChanged(CatalogAdultClassificationChanged event) {
        catalogChanges.incrementAndGet();
        snapshot = null;
        retryAt = Instant.MIN;
    }

    public record Candidate(CatalogMediaResponse media, Set<String> genres) {}
    public record Snapshot(long version, long revision, Instant loadedAt, List<Candidate> candidates,
                           Map<Long, Candidate> byId) {}
}
