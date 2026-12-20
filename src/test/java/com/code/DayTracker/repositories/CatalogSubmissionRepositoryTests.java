package com.code.DayTracker.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.code.DayTracker.dto.CatalogSubmissionRequest;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.services.CatalogService;
import com.code.DayTracker.services.CatalogSubmissionService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CatalogSubmissionRepositoryTests {
    @Autowired CatalogSubmissionService submissions;
    @Autowired CatalogService catalog;
    @Autowired CatalogMediaRepository media;
    @Autowired UserRepository users;

    @Test
    void onlyApprovedSubmissionsEnterPublicCatalogAndHistoryIsOwned() {
        String suffix = UUID.randomUUID().toString();
        String username = "reader-" + suffix;
        String otherUsername = "other-" + suffix;
        users.save(new AppUser(username, username + "@example.test", "unused", Role.USER));
        users.save(new AppUser(otherUsername, otherUsername + "@example.test", "unused", Role.USER));
        String title = "Community work " + suffix;

        var pending = submissions.submit(username, new CatalogSubmissionRequest(title, MediaType.MANHWA,
                "Synopsis", "https://example.test/cover.jpg", null, "RELEASING", 30, 12, 2025));
        assertThat(catalog.search(title, MediaType.MANHWA, 10)).isEmpty();
        assertThat(submissions.mine(otherUsername, 0, 10).items()).isEmpty();
        assertThat(submissions.mine(username, 0, 10).items()).singleElement()
                .extracting(item -> item.reviewStatus()).isEqualTo(ReviewStatus.PENDING);
        assertThat(submissions.pending(0, 50).items()).anyMatch(item -> item.id().equals(pending.id()));

        var approved = submissions.review(pending.id(), ReviewStatus.APPROVED);
        assertThat(approved.catalogMediaId()).isNotNull();
        assertThat(catalog.findById(approved.catalogMediaId()).addedBy()).isEqualTo(username);
        assertThat(catalog.search(title, MediaType.MANHWA, 10)).singleElement().satisfies(item -> {
            assertThat(item.anilistId()).isNull();
            assertThat(item.addedBy()).isEqualTo(username);
            assertThat(item.latestReleasedUnit()).isEqualTo(12);
        });
        assertThat(media.releaseSnapshots()).noneMatch(snapshot -> snapshot.id().equals(approved.catalogMediaId()));
        assertThat(submissions.pending(0, 50).items()).noneMatch(item -> item.id().equals(pending.id()));
    }
}
