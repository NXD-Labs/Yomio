package com.code.DayTracker.services;

import com.code.DayTracker.dto.ChapterReleaseRequest;
import com.code.DayTracker.dto.ReleaseCalendarResponse;
import com.code.DayTracker.dto.ReleaseEventResponse;
import com.code.DayTracker.dto.TrackedItemResponse;
import com.code.DayTracker.exceptions.ResourceNotFoundException;
import com.code.DayTracker.integrations.anilist.AniListClient;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import com.code.DayTracker.repositories.CatalogChapterReleaseRepository;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import com.code.DayTracker.security.AdultContentAccess;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReleaseCalendarService {
    private final TrackedItemService trackedItems;
    private final AniListClient aniList;
    private final CatalogMediaRepository catalog;
    private final CatalogChapterReleaseRepository chapters;
    private final ApplicationEventPublisher publisher;
    private final PublisherChapterScheduleService publisherSchedules;

    public ReleaseCalendarService(TrackedItemService trackedItems, AniListClient aniList,
                                  CatalogMediaRepository catalog, CatalogChapterReleaseRepository chapters,
                                  ApplicationEventPublisher publisher, PublisherChapterScheduleService publisherSchedules) {
        this.trackedItems = trackedItems;
        this.aniList = aniList;
        this.catalog = catalog;
        this.chapters = chapters;
        this.publisher = publisher;
        this.publisherSchedules = publisherSchedules;
    }

    public ReleaseCalendarResponse releases(String username, long start, long end) {
        long now = Instant.now().getEpochSecond();
        if (start < 0 || end <= start || end - start > 44 * 86400L || end > now + 366 * 86400L) {
            throw new IllegalArgumentException("Invalid release date interval");
        }
        List<TrackedItemResponse> items = trackedItems.findAll(username).stream()
                .filter(item -> item.readingStatus() != ReadingStatus.DROPPED && item.catalogMediaId() != null).toList();
        Map<Integer, Long> anime = items.stream()
                .filter(item -> item.type() == MediaType.ANIME && item.anilistId() != null)
                .collect(Collectors.toMap(TrackedItemResponse::anilistId, TrackedItemResponse::catalogMediaId, (first, second) -> first));
        List<Long> comics = items.stream().filter(item -> item.type() == MediaType.MANGA || item.type() == MediaType.MANHWA)
                .map(TrackedItemResponse::catalogMediaId).distinct().toList();
        List<ReleaseEventResponse> events = new ArrayList<>();
        if (!comics.isEmpty()) {
            List<TrackedItemResponse> comicItems = items.stream().filter(item -> comics.contains(item.catalogMediaId())).toList();
            events.addAll(publisherSchedules.releases(comicItems, Instant.ofEpochSecond(start), Instant.ofEpochSecond(end)));
            chapters.findAllByCatalogMedia_IdInAndReleaseAtGreaterThanEqualAndReleaseAtLessThan(
                    comics, Instant.ofEpochSecond(start), Instant.ofEpochSecond(end)).stream()
                    .filter(chapter -> events.stream().noneMatch(event -> java.util.Objects.equals(event.catalogMediaId(), chapter.getCatalogMediaId())
                            && java.util.Objects.equals(event.unit(), chapter.getChapter().stripTrailingZeros().toPlainString())))
                    .forEach(chapter -> events.add(new ReleaseEventResponse(chapter.getCatalogMediaId(), chapter.getChapter().stripTrailingZeros().toPlainString(),
                            chapter.getReleaseAt(), chapter.getSourceUrl())));
        }
        try {
            aniList.airingSchedule(List.copyOf(anime.keySet()), start, end).stream()
                    .filter(event -> anime.containsKey(event.mediaId()) && event.episode() != null && event.airingAt() != null)
                    .map(event -> new ReleaseEventResponse(anime.get(event.mediaId()), event.episode().toString(),
                            Instant.ofEpochSecond(event.airingAt()), null)).distinct().forEach(events::add);
            return new ReleaseCalendarResponse(events, true);
        } catch (RuntimeException exception) {
            return new ReleaseCalendarResponse(events, false);
        }
    }

    @Transactional(readOnly = true)
    public List<ReleaseEventResponse> confirmedChapters(Long mediaId) {
        catalog.findById(mediaId).map(AdultContentAccess::requireVisible).orElseThrow(() -> new ResourceNotFoundException("Catalog title not found"));
        return chapters.findAllByCatalogMedia_IdOrderByChapterAsc(mediaId).stream()
                .map(chapter -> new ReleaseEventResponse(chapter.getCatalogMediaId(), chapter.getChapter().stripTrailingZeros().toPlainString(),
                        chapter.getReleaseAt(), chapter.getSourceUrl())).toList();
    }

    @Transactional
    public void confirmChapter(Long mediaId, ChapterReleaseRequest request) {
        var media = catalog.findById(mediaId).map(AdultContentAccess::requireVisible).orElseThrow(() -> new ResourceNotFoundException("Catalog title not found"));
        if (media.getType() != MediaType.MANGA && media.getType() != MediaType.MANHWA) {
            throw new IllegalArgumentException("Only manga and manhwa chapters can be confirmed manually");
        }
        URI source = URI.create(request.sourceUrl());
        if (!"https".equalsIgnoreCase(source.getScheme()) || source.getHost() == null || source.getUserInfo() != null) {
            throw new IllegalArgumentException("A public HTTPS source URL is required");
        }
        chapters.upsert(mediaId, request.chapter(), request.releaseAt(), source.toString());
        notifyAfterCommit(mediaId);
    }

    @Transactional
    public void cancelChapter(Long mediaId, BigDecimal chapter) {
        chapters.deleteByCatalogMedia_IdAndChapter(mediaId, chapter);
        notifyAfterCommit(mediaId);
    }
    private void notifyAfterCommit(Long mediaId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publisher.publishEvent(new ReleaseCatalogChanged(List.of(mediaId)));
            }
        });
    }

}
