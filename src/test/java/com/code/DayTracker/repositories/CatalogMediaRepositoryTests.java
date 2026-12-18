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

    private CatalogMedia save(int anilistId, MediaType type, String title, String status, int popularity) {
        CatalogMedia media = new CatalogMedia(anilistId, type);
        media.updateDetails(title, null, null, null, null, null, null, null, status,
                null, null, null, 80, popularity, null, null, null, null, null, null, null);
        return repository.saveAndFlush(media);
    }
}
