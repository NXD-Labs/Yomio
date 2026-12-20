package com.code.DayTracker.services;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.code.DayTracker.dto.CatalogSubmissionRequest;
import com.code.DayTracker.exceptions.ConflictException;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.CatalogSubmission;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import com.code.DayTracker.repositories.CatalogSubmissionRepository;
import com.code.DayTracker.repositories.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

class CatalogSubmissionServiceTests {
    private final CatalogSubmissionRepository submissions = mock(CatalogSubmissionRepository.class);
    private final CatalogMediaRepository catalog = mock(CatalogMediaRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CatalogSubmissionService service = new CatalogSubmissionService(submissions, catalog, users, events);
    private final AppUser reader = new AppUser("reader", "reader@example.test", "unused", Role.USER);

    @BeforeEach
    void setup() {
        when(users.findByUsername("reader")).thenReturn(Optional.of(reader));
        when(submissions.saveAndFlush(any(CatalogSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(catalog.save(any(CatalogMedia.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void proposalRemainsPrivateUntilApprovedAndUsesAuthenticatedUsername() {
        var request = new CatalogSubmissionRequest("  Unknown title  ", MediaType.MANGA, "Synopsis", null,
                "https://example.test/work", "FINISHED", 18, null, 2025);
        var result = service.submit("reader", request);
        assertThat(result.title()).isEqualTo("Unknown title");
        assertThat(result.username()).isEqualTo("reader");
        assertThat(result.reviewStatus()).isEqualTo(ReviewStatus.PENDING);
        assertThat(result.latestReleasedUnit()).isEqualTo(18);
        verify(catalog, never()).save(any());
        verify(events).publishEvent(any(CatalogSubmissionsChanged.class));
    }

    @Test
    void unknownLengthWorksForSeriesAndMoviesHaveOneUnit() {
        var series = service.submit("reader", new CatalogSubmissionRequest("Unknown length", MediaType.MANHWA,
                "Synopsis", null, null, "FINISHED", null, null, null));
        assertThat(series.totalUnits()).isNull();
        assertThat(series.latestReleasedUnit()).isNull();
        var movie = service.submit("reader", new CatalogSubmissionRequest("Film", MediaType.MOVIE,
                "Synopsis", null, null, "FINISHED", null, null, null));
        assertThat(movie.totalUnits()).isEqualTo(1);
        assertThat(movie.latestReleasedUnit()).isEqualTo(1);
    }

    @Test
    void approvalPublishesOnlyOnceAndKeepsContributorAndReleaseLimits() {
        var submission = pending();
        when(submissions.findForReview(9L)).thenReturn(Optional.of(submission));
        var approved = service.review(9L, ReviewStatus.APPROVED);
        assertThat(approved.reviewStatus()).isEqualTo(ReviewStatus.APPROVED);
        var media = submission.getCatalogMedia();
        assertThat(media.getAnilistId()).isNull();
        assertThat(media.getAddedBy()).isSameAs(reader);
        assertThat(media.getChapters()).isEqualTo(50);
        assertThat(media.getLatestReleasedUnit()).isEqualTo(12);
        assertThat(media.getCoverImage()).isEqualTo("https://example.test/cover.jpg");
        service.review(9L, ReviewStatus.APPROVED);
        verify(catalog, times(1)).save(any());
        assertThatThrownBy(() -> service.review(9L, ReviewStatus.REJECTED)).isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectionAndDuplicateTitlesNeverPublish() {
        when(submissions.findForReview(9L)).thenReturn(Optional.of(pending()));
        assertThat(service.review(9L, ReviewStatus.REJECTED).reviewStatus()).isEqualTo(ReviewStatus.REJECTED);
        when(catalog.existsMatchingTitle(MediaType.MANGA, "Existing")).thenReturn(true);
        assertThatThrownBy(() -> service.submit("reader", new CatalogSubmissionRequest("Existing", MediaType.MANGA,
                "Synopsis", null, null, "FINISHED", null, null, null))).isInstanceOf(ConflictException.class);
        verify(catalog, never()).save(any());
    }

    @Test
    void rejectsUnsafeLinksAndImpossibleProgress() {
        assertThatThrownBy(() -> service.submit("reader", new CatalogSubmissionRequest("Title", MediaType.ANIME,
                "Synopsis", "javascript:alert(1)", null, "RELEASING", 10, 5, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.submit("reader", new CatalogSubmissionRequest("Title", MediaType.ANIME,
                "Synopsis", null, null, "RELEASING", 10, 11, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(submissions, never()).saveAndFlush(any());
    }

    @Test
    void historyIsFilteredByAuthenticatedOwner() {
        when(submissions.findByUserUsernameOrderByCreatedAtDescIdDesc("reader", PageRequest.of(0, 10)))
                .thenReturn(Page.empty());
        service.mine("reader", 0, 10);
        verify(submissions).findByUserUsernameOrderByCreatedAtDescIdDesc("reader", PageRequest.of(0, 10));
    }

    private CatalogSubmission pending() {
        return new CatalogSubmission(reader, "Title", MediaType.MANGA, "Synopsis",
                "https://example.test/cover.jpg", null, "RELEASING", 50, 12, 2024);
    }
}
