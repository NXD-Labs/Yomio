package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.assertThat;

import com.code.DayTracker.dto.RecommendationPreferenceRequest;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.models.TrackedItem;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import com.code.DayTracker.repositories.TrackedItemRepository;
import com.code.DayTracker.repositories.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class RecommendationDataStoreTests {
    @Autowired private RecommendationDataStore store;
    @Autowired private UserRepository users;
    @Autowired private CatalogMediaRepository catalog;
    @Autowired private TrackedItemRepository tracks;

    @Test
    void projectionsAndConcurrentSafeFeedbackAreScopedToOwner() {
        AppUser first = user();
        AppUser second = user();
        CatalogMedia title = new CatalogMedia(2_000_000_031, MediaType.ANIME);
        title.updateDetails("Recommendation test", null, null, null, null, null, null, null, "FINISHED", 12,
                null, null, 80, 100, "Fantasy", null, null, null, null, null, null);
        title = catalog.saveAndFlush(title);
        tracks.saveAndFlush(new TrackedItem("Favorite", MediaType.ANIME, 12, 12, ReadingStatus.COMPLETED,
                9, true, null, first, title, true));
        store.savePreference(first.getId(), new RecommendationPreferenceRequest(List.of("Fantasy"), List.of(MediaType.ANIME)));
        store.savePreference(first.getId(), new RecommendationPreferenceRequest(List.of("Adventure"), List.of(MediaType.MOVIE)));
        store.dismiss(first.getId(), title.getId());
        store.dismiss(first.getId(), title.getId());

        var firstProfile = store.profile(first.getId());
        assertThat(firstProfile.history()).singleElement().satisfies(signal -> {
            assertThat(signal.title()).isEqualTo("Favorite");
            assertThat(signal.genres()).isEqualTo("Fantasy");
        });
        assertThat(firstProfile.dismissed()).containsExactly(title.getId());
        assertThat(firstProfile.preference().genres()).containsExactly("Adventure");
        assertThat(firstProfile.preference().formats()).containsExactly(MediaType.MOVIE);
        var secondProfile = store.profile(second.getId());
        assertThat(secondProfile.history()).isEmpty();
        assertThat(secondProfile.dismissed()).isEmpty();
        assertThat(secondProfile.preference().genres()).isEmpty();
    }

    private AppUser user() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return users.saveAndFlush(new AppUser("recommend-" + suffix, suffix + "@example.invalid", "test-only", Role.USER));
    }
}
