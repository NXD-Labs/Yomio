package com.code.DayTracker.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CatalogMediaRepositoryTests {

    @Autowired
    CatalogMediaRepository repository;

    @Test
    void searchesWithOptionalTypeAndStatusAndPreservesPagination() {
        String title = "CatalogSearchRegression-" + java.util.UUID.randomUUID();
        CatalogMedia anime = save(2_000_000_001, MediaType.ANIME, title, "RELEASING", 200);
        CatalogMedia finished = save(2_000_000_002, MediaType.ANIME, title, "FINISHED", 100);
        CatalogMedia manga = save(2_000_000_003, MediaType.MANGA, title, "RELEASING", 300);
        PageRequest firstPage = PageRequest.of(0, 1);

        var animeResults = repository.search(title.toLowerCase(java.util.Locale.ROOT), MediaType.ANIME, null, firstPage);
        assertThat(animeResults.getContent()).containsExactly(anime);
        assertThat(animeResults.getTotalElements()).isEqualTo(2);
        assertThat(repository.search(title, MediaType.ANIME, null, PageRequest.of(1, 1)).getContent())
                .containsExactly(finished);
        assertThat(repository.search(title, null, null, firstPage).getContent()).containsExactly(manga);
        assertThat(repository.search(title, MediaType.ANIME, "releasing", firstPage).getContent()).containsExactly(anime);
        assertThat(repository.search(title, null, "RELEASING", firstPage).getTotalElements()).isEqualTo(2);
        assertThat(repository.search(null, MediaType.ANIME, "RELEASING", PageRequest.of(0, 1)).getTotalElements())
                .isGreaterThanOrEqualTo(1);
        assertThat(repository.search(title, MediaType.MANHWA, null, firstPage).isEmpty()).isTrue();
    }

    @Autowired
    CatalogChapterReleaseRepository chapterReleases;

    @Test
    void confirmedChapterDatesCanBeRescheduledAndAreFilteredByTitle() {
        CatalogMedia manga = save(2_000_000_011, MediaType.MANGA, "Release test", "RELEASING", 10);
        CatalogMedia manhwa = save(2_000_000_012, MediaType.MANHWA, "Other release test", "RELEASING", 10);
        java.math.BigDecimal chapter = new java.math.BigDecimal("12.5");
        java.time.Instant original = java.time.Instant.parse("2026-12-20T12:00:00Z");
        java.time.Instant corrected = original.plusSeconds(86400);
        chapterReleases.upsert(manga.getId(), chapter, original, "https://example.com/first");
        chapterReleases.upsert(manga.getId(), chapter, corrected, "https://example.com/corrected");
        chapterReleases.upsert(manhwa.getId(), chapter, original, "https://example.com/other");
        assertThat(chapterReleases.findAllByCatalogMedia_IdInAndReleaseAtGreaterThanEqualAndReleaseAtLessThan(
                java.util.List.of(manga.getId()), original, corrected.plusSeconds(1)))
                .singleElement().satisfies(release -> {
                    assertThat(release.getReleaseAt()).isEqualTo(corrected);
                    assertThat(release.getSourceUrl()).isEqualTo("https://example.com/corrected");
                });
        chapterReleases.deleteByCatalogMedia_IdAndChapter(manga.getId(), chapter);
        assertThat(chapterReleases.findAllByCatalogMedia_IdInAndReleaseAtGreaterThanEqualAndReleaseAtLessThan(
                java.util.List.of(manga.getId()), original, corrected.plusSeconds(1))).isEmpty();
    }

    @Test
    void releaseSnapshotUpdateRejectsStaleDataAndHandlesNullReleaseFields() {
        CatalogMedia media = save(2_000_000_021, MediaType.ANIME, "Worker test", "RELEASING", 10);
        var snapshot = repository.releaseSnapshots().stream().filter(row -> row.id().equals(media.getId())).findFirst().orElseThrow();
        java.time.Instant date = java.time.Instant.parse("2026-12-19T12:00:00Z");
        assertThat(repository.updateRelease(snapshot.id(), snapshot.lastSyncedAt(), snapshot.status(), null,
                null, null, null, "RELEASING", 7, date, 12, null)).isEqualTo(1);
        assertThat(repository.updateRelease(snapshot.id(), snapshot.lastSyncedAt(), snapshot.status(), null,
                null, null, null, "RELEASING", 3, null, null, null)).isZero();
        var updated = repository.releaseSnapshots().stream().filter(row -> row.id().equals(media.getId())).findFirst().orElseThrow();
        assertThat(updated.latestUnit()).isEqualTo(7);
        assertThat(updated.nextReleaseAt()).isEqualTo(date);
    }

    private CatalogMedia save(int anilistId, MediaType type, String title, String status, int popularity) {
        CatalogMedia media = new CatalogMedia(anilistId, type);
        media.updateDetails(title, null, null, null, null, null, null, null, status,
                null, null, null, 80, popularity, null, null, null, null, null, null, null);
        return repository.saveAndFlush(media);
    }
}
