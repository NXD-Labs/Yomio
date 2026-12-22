package com.code.DayTracker.services;

import com.code.DayTracker.dto.CatalogMediaResponse;
import com.code.DayTracker.dto.RecommendationPreferenceRequest;
import com.code.DayTracker.dto.RecommendationPreferenceResponse;
import com.code.DayTracker.dto.RecommendationSignal;
import com.code.DayTracker.exceptions.ResourceNotFoundException;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import com.code.DayTracker.repositories.RecommendationDismissalRepository;
import com.code.DayTracker.repositories.RecommendationPreferenceRepository;
import com.code.DayTracker.repositories.TrackedItemRepository;
import com.code.DayTracker.security.AdultContentAccess;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationDataStore {
    private final CatalogMediaRepository catalog;
    private final TrackedItemRepository tracks;
    private final RecommendationPreferenceRepository preferences;
    private final RecommendationDismissalRepository dismissals;
    private final ApplicationEventPublisher events;

    public RecommendationDataStore(CatalogMediaRepository catalog, TrackedItemRepository tracks,
                                   RecommendationPreferenceRepository preferences,
                                   RecommendationDismissalRepository dismissals, ApplicationEventPublisher events) {
        this.catalog = catalog;
        this.tracks = tracks;
        this.preferences = preferences;
        this.dismissals = dismissals;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public ProfileData profile(Long userId) {
        return new ProfileData(tracks.recommendationSignals(userId), preference(userId),
                Set.copyOf(dismissals.mediaIds(userId)));
    }

    @Transactional(readOnly = true)
    public List<CatalogMediaResponse> catalogCandidates(int perFormat) {
        List<CatalogMediaResponse> result = new ArrayList<>();
        for (MediaType type : MediaType.values()) {
            catalog.recommendationCandidates(type, PageRequest.of(0, perFormat)).stream()
                    .map(CatalogMediaResponse::from).forEach(result::add);
        }
        return List.copyOf(result);
    }

    @Transactional(readOnly = true)
    public RecommendationPreferenceResponse preference(Long userId) {
        return preferences.findByUserId(userId)
                .map(p -> new RecommendationPreferenceResponse(split(p.getGenres()),
                        split(p.getFormats()).stream().map(MediaType::valueOf).toList()))
                .orElseGet(() -> new RecommendationPreferenceResponse(List.of(), List.of()));
    }

    @Transactional
    public RecommendationPreferenceResponse savePreference(Long userId, RecommendationPreferenceRequest request) {
        List<String> genres = request.genres() == null ? List.of() : request.genres().stream()
                .filter(Objects::nonNull).map(String::trim).filter(value -> !value.isBlank())
                .distinct().toList();
        List<MediaType> formats = request.formats() == null ? List.of() : request.formats().stream()
                .filter(Objects::nonNull).distinct().toList();
        int changed = preferences.upsert(userId, String.join("|", genres),
                String.join("|", formats.stream().map(MediaType::name).toList()), Instant.now());
        if (changed > 0) events.publishEvent(new RecommendationProfileChanged(userId));
        return new RecommendationPreferenceResponse(genres, formats);
    }

    @Transactional
    public void dismiss(Long userId, Long mediaId) {
        catalog.findById(mediaId).map(AdultContentAccess::requireVisible)
                .orElseThrow(() -> new ResourceNotFoundException("Catalog title not found"));
        if (dismissals.dismiss(userId, mediaId) > 0) events.publishEvent(new RecommendationProfileChanged(userId));
    }

    private List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value.split("\\|"));
    }

    public record ProfileData(List<RecommendationSignal> history, RecommendationPreferenceResponse preference,
                              Set<Long> dismissed) {}
}
