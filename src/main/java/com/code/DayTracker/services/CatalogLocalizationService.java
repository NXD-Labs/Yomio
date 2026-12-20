package com.code.DayTracker.services;

import com.code.DayTracker.integrations.mangadex.MangaDexClient;
import com.code.DayTracker.integrations.mangadex.MangaDexTitle;
import com.code.DayTracker.integrations.translation.SpanishTranslationClient;
import com.code.DayTracker.models.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class CatalogLocalizationService {
    private final CatalogService catalog;
    private final SpanishTranslationClient translator;
    private final MangaDexClient mangaDex;
    private final Map<Long, String> nativeDescriptions = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, String> eldest) { return size() > 1000; }
    };

    public CatalogLocalizationService(CatalogService catalog, SpanishTranslationClient translator, MangaDexClient mangaDex) {
        this.catalog = catalog;
        this.translator = translator;
        this.mangaDex = mangaDex;
    }

    public String description(Long id) {
        var media = catalog.findById(id);
        if (media.anilistId() != null && (media.type() == MediaType.MANGA || media.type() == MediaType.MANHWA)) {
            synchronized (nativeDescriptions) {
                if (nativeDescriptions.containsKey(id)) return nativeDescriptions.get(id);
            }
            try {
                String language = media.type() == MediaType.MANHWA ? "ko" : "ja";
                String nativeDescription = mangaDex.searchTitles(media.title(), 10, language).stream()
                        .filter(title -> Objects.equals(title.anilistId(), media.anilistId()))
                        .map(MangaDexTitle::spanishDescription)
                        .filter(value -> value != null && !value.isBlank()).findFirst().orElse(null);
                if (nativeDescription != null) {
                    synchronized (nativeDescriptions) { nativeDescriptions.put(id, nativeDescription); }
                    return nativeDescription;
                }
            } catch (RuntimeException exception) {
                // Continue with the configured translation provider.
            }
        }
        return translator.translate(media.description());
    }
}
