package com.code.DayTracker.integrations.translation;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class SpanishTranslationClient {
    private final RestClient client;
    private final String endpoint;
    private final String apiKey;
    private final Map<String, String> cache = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 1000;
        }
    };

    public SpanishTranslationClient(@Qualifier("translationRestClientBuilder") RestClient.Builder builder,
            @Value("${app.translation.url:}") String endpoint,
            @Value("${app.translation.api-key:}") String apiKey) {
        this.client = builder.clone().build();
        this.endpoint = endpoint;
        this.apiKey = apiKey;
    }

    public String translate(String description) {
        if (endpoint.isBlank() || description == null || description.isBlank()) return null;
        synchronized (cache) {
            if (cache.containsKey(description)) return cache.get(description);
        }
        try {
            Map<String, String> request = new LinkedHashMap<>(Map.of("q", description, "source", "auto",
                    "target", "es", "format", "text"));
            if (!apiKey.isBlank()) request.put("api_key", apiKey);
            Translation response = client.post().uri(endpoint).body(request).retrieve().body(Translation.class);
            String translated = response == null ? null : response.translatedText();
            if (translated != null && !translated.isBlank()) {
                synchronized (cache) { cache.put(description, translated); }
                return translated;
            }
        } catch (RuntimeException exception) {
            // The original catalog description remains available during provider outages.
        }
        return null;
    }

    private record Translation(String translatedText) {}
}
