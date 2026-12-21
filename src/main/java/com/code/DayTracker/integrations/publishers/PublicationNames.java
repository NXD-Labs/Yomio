package com.code.DayTracker.integrations.publishers;

import com.code.DayTracker.integrations.anilist.AniListClient.PublicationTitle;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class PublicationNames {
    private PublicationNames() {}

    static String normalize(String title) {
        return title == null ? "" : Normalizer.normalize(title, Normalizer.Form.NFKC)
                .strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static Set<String> names(PublicationTitle publication, String catalogTitle) {
        Set<String> names = new HashSet<>();
        names.add(normalize(catalogTitle));
        if (publication != null) {
            if (publication.title() != null) {
                names.add(normalize(publication.title().romaji()));
                names.add(normalize(publication.title().english()));
                names.add(normalize(publication.title().nativeTitle()));
            }
            if (publication.synonyms() != null) publication.synonyms().forEach(name -> names.add(normalize(name)));
        }
        names.remove("");
        return names;
    }
}
