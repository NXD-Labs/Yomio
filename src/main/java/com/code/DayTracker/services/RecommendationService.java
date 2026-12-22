package com.code.DayTracker.services;

import com.code.DayTracker.dto.RecommendationPreferenceRequest;
import com.code.DayTracker.dto.RecommendationPreferenceResponse;
import com.code.DayTracker.dto.RecommendationResponse;
import com.code.DayTracker.models.MediaType;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class RecommendationService {
    private static final Logger LOG = LoggerFactory.getLogger(RecommendationService.class);
    private final RecommendationDataStore store;
    private final RecommendationCatalogCache catalog;
    private final Executor executor;
    private final RecommendationRanker ranker = new RecommendationRanker();
    private final Duration lifetime;
    private final int maxUsers;
    // Access-order LRU. The key is the authenticated, immutable database user ID, never a request parameter.
    private final Map<Long, Entry> cache = new LinkedHashMap<>(16, 0.75f, true);

    public RecommendationService(RecommendationDataStore store, RecommendationCatalogCache catalog,
                                 @Qualifier("recommendationExecutor") Executor executor,
                                 @Value("${app.recommendations.profile-minutes:30}") long minutes,
                                 @Value("${app.recommendations.max-cached-users:128}") int maxUsers) {
        this.store = store;
        this.catalog = catalog;
        this.executor = executor;
        this.lifetime = Duration.ofMinutes(Math.max(5, minutes));
        this.maxUsers = Math.max(1, Math.min(256, maxUsers));
    }

    public CompletableFuture<List<RecommendationResponse>> recommend(Long userId, MediaType type, String genre,
                                                                      String status, Integer maxLength, boolean includeFinished) {
        return recommend(userId, type, genre, status, maxLength, includeFinished, false);
    }

    public CompletableFuture<List<RecommendationResponse>> recommend(Long userId, MediaType type, String genre,
                                                                      String status, Integer maxLength, boolean includeFinished,
                                                                      boolean includeAdult) {
        return ranking(userId).thenApply(result -> ranker.select(result, type, genre, status, maxLength, includeFinished, includeAdult));
    }

    private synchronized CompletableFuture<RecommendationRanker.Ranking> ranking(Long userId) {
        Entry current = cache.get(userId);
        if (current != null) {
            if (!current.result.isDone()) return current.result;
            if (Instant.now().isBefore(current.expiresAt)) {
                if (current.result.isCompletedExceptionally()) return current.result;
                var ranking = current.result.getNow(null);
                if (ranking != null && catalog.isVersionCurrent(ranking.catalogVersion())) return current.result;
            }
            cache.remove(userId);
        }
        if (cache.size() >= maxUsers) {
            var iterator = cache.entrySet().iterator();
            while (iterator.hasNext()) {
                if (iterator.next().getValue().result.isDone()) {
                    iterator.remove();
                    break;
                }
            }
            if (cache.size() >= maxUsers) return CompletableFuture.failedFuture(new PendingException());
        }
        Entry entry = new Entry();
        cache.put(userId, entry);
        try {
            executor.execute(() -> calculate(userId, entry));
        } catch (RejectedExecutionException exception) {
            cache.remove(userId, entry);
            entry.result.completeExceptionally(new PendingException());
        }
        return entry.result;
    }

    private void calculate(Long userId, Entry entry) {
        if (entry.result.isDone()) return;
        try {
            RecommendationCatalogCache.Snapshot candidates = catalog.current();
            if (entry.result.isDone()) return;
            var data = store.profile(userId);
            var ranked = ranker.rank(data, candidates, Instant.now());
            synchronized (this) {
                if (cache.get(userId) != entry) return;
                entry.expiresAt = Instant.now().plus(lifetime);
                entry.result.complete(ranked);
            }
        } catch (RuntimeException exception) {
            LOG.warn("Recommendation calculation failed ({})", exception.getClass().getSimpleName());
            // Failures are cached briefly to prevent a burst of retries against an unavailable database.
            synchronized (this) {
                if (cache.get(userId) != entry) return;
                entry.expiresAt = Instant.now().plusSeconds(30);
                entry.result.completeExceptionally(exception);
            }
        }
    }

    @TransactionalEventListener
    public void invalidate(RecommendationProfileChanged event) {
        synchronized (this) {
            Entry removed = cache.remove(event.userId());
            if (removed != null) removed.result.completeExceptionally(new PendingException());
        }
    }

    @TransactionalEventListener
    public synchronized void invalidateAdultClassification(CatalogAdultClassificationChanged event) {
        var previous = List.copyOf(cache.values());
        cache.clear();
        previous.forEach(entry -> entry.result.completeExceptionally(new PendingException()));
    }

    public void dismiss(Long userId, Long mediaId) {
        store.dismiss(userId, mediaId);
    }

    public RecommendationPreferenceResponse preference(Long userId) {
        return store.preference(userId);
    }

    public RecommendationPreferenceResponse savePreference(Long userId, RecommendationPreferenceRequest request) {
        return store.savePreference(userId, request);
    }

    private static final class Entry {
        private final CompletableFuture<RecommendationRanker.Ranking> result = new CompletableFuture<>();
        private Instant expiresAt = Instant.MAX;
    }

    public static final class PendingException extends RuntimeException {}
}
