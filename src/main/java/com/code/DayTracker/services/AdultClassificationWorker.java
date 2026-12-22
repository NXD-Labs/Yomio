package com.code.DayTracker.services;

import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.integrations.anilist.AniListMedia;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AdultClassificationWorker {
    private static final Logger LOG = LoggerFactory.getLogger(AdultClassificationWorker.class);
    private final CatalogMediaRepository catalog;
    private final AniListClient aniList;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;
    private final boolean enabled;
    private int afterId;
    private Instant retryAt = Instant.MIN;

    public AdultClassificationWorker(CatalogMediaRepository catalog, AniListClient aniList,
                                     TransactionTemplate transactions, ApplicationEventPublisher events,
                                     @Value("${app.catalog.adult-classification-enabled:true}") boolean enabled) {
        this.catalog = catalog;
        this.aniList = aniList;
        this.transactions = transactions;
        this.events = events;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${app.catalog.adult-classification-tick-ms:10000}", initialDelay = 60000)
    public void classifyLegacyTitles() {
        if (!enabled || Instant.now().isBefore(retryAt)) return;
        try {
            var ids = catalog.unclassifiedAniListIds(afterId, PageRequest.of(0, 50));
            if (ids.isEmpty()) {
                afterId = 0;
                retryAt = Instant.now().plus(Duration.ofHours(6));
                return;
            }
            var classifications = aniList.adultDetails(ids);
            transactions.executeWithoutResult(status -> {
                int changed = 0;
                for (var media : classifications) {
                    Boolean adult = classification(media);
                    if (adult != null && ids.contains(media.id())) changed += catalog.classifyUnknown(media.id(), adult);
                }
                if (changed > 0) events.publishEvent(new CatalogAdultClassificationChanged());
            });
            afterId = ids.getLast();
        } catch (RuntimeException exception) {
            retryAt = Instant.now().plus(Duration.ofHours(1));
            LOG.warn("Catalog classification unavailable ({})", exception.getClass().getSimpleName());
        }
    }

    static Boolean classification(AniListMedia media) {
        if (media.genres() != null && media.genres().stream().anyMatch(genre -> "Hentai".equalsIgnoreCase(genre))) return true;
        return media.isAdult();
    }
}
