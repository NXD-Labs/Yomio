package com.code.DayTracker.services;

import com.code.DayTracker.dto.CatalogMediaResponse;
import com.code.DayTracker.dto.RecommendationResponse;
import com.code.DayTracker.dto.RecommendationSignal;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.ReadingStatus;
import com.code.DayTracker.services.RecommendationCatalogCache.Candidate;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Deterministic content and behavior ranking. This class uses only immutable data and performs no I/O. */
public class RecommendationRanker {
    private static final Map<String, String> GENRE_ALIASES = Map.ofEntries(
            Map.entry("accion", "action"), Map.entry("aventura", "adventure"),
            Map.entry("comedia", "comedy"), Map.entry("fantasia", "fantasy"),
            Map.entry("misterio", "mystery"), Map.entry("ciencia ficcion", "sci-fi"),
            Map.entry("terror", "horror"), Map.entry("sobrenatural", "supernatural"),
            Map.entry("deportes", "sports"), Map.entry("psicologico", "psychological"),
            Map.entry("vida cotidiana", "slice of life"), Map.entry("musica", "music"),
            Map.entry("chicas magicas", "mahou shoujo"), Map.entry("suspense", "thriller"),
            Map.entry("sci fi", "sci-fi"), Map.entry("scifi", "sci-fi"));

    public Ranking rank(RecommendationDataStore.ProfileData data, RecommendationCatalogCache.Snapshot catalog, Instant now) {
        Profile profile = buildProfile(data, catalog, now);
        List<Ranked> ranked = catalog.candidates().stream()
                .filter(candidate -> !data.dismissed().contains(candidate.media().id()))
                .filter(candidate -> profile.preferredFormats().isEmpty()
                        || profile.preferredFormats().contains(candidate.media().type()))
                .map(candidate -> new Ranked(candidate, score(candidate, profile)))
                .sorted(Comparator.comparingInt(Ranked::score).reversed()
                        .thenComparing(item -> item.candidate().media().id()))
                .toList();
        return new Ranking(catalog.version(), profile, ranked);
    }

    public List<RecommendationResponse> select(Ranking ranking, MediaType type, String genre, String status,
                                               Integer maxLength, boolean includeFinished) {
        return select(ranking, type, genre, status, maxLength, includeFinished, false);
    }

    public List<RecommendationResponse> select(Ranking ranking, MediaType type, String genre, String status,
                                               Integer maxLength, boolean includeFinished, boolean includeAdult) {
        String genreKey = genreKey(genre);
        return ranking.ranked().stream()
                .filter(item -> includeAdult || !item.candidate().media().adultContent())
                .filter(item -> eligible(ranking.profile(), item.candidate().media().id(), includeFinished))
                .filter(item -> type == null || item.candidate().media().type() == type)
                .filter(item -> genreKey.isEmpty() || item.candidate().genres().contains(genreKey))
                .filter(item -> status == null || status.isBlank() || status.equalsIgnoreCase(item.candidate().media().status()))
                .filter(item -> maxLength == null || length(item.candidate().media()) == null
                        || length(item.candidate().media()) <= maxLength)
                .limit(100)
                .map(item -> explain(item, ranking.profile()))
                .toList();
    }

    private boolean eligible(Profile profile, Long mediaId, boolean includeFinished) {
        ReadingStatus status = profile.tracked().get(mediaId);
        return status == null || (includeFinished && (status == ReadingStatus.COMPLETED || status == ReadingStatus.DROPPED));
    }

    private Profile buildProfile(RecommendationDataStore.ProfileData data, RecommendationCatalogCache.Snapshot catalog, Instant now) {
        Set<String> explicit = genres(data.preference().genres());
        Set<MediaType> formats = Set.copyOf(data.preference().formats());
        Map<String, Double> positive = new HashMap<>();
        Map<String, Double> negative = new HashMap<>();
        Map<MediaType, Double> formatAffinity = new EnumMap<>(MediaType.class);
        Map<Long, ReadingStatus> tracked = new HashMap<>();
        List<Seed> seeds = new ArrayList<>();
        for (RecommendationSignal signal : data.history()) {
            ReadingStatus status = signal.status() != null ? signal.status()
                    : signal.finished() ? ReadingStatus.COMPLETED : ReadingStatus.READING;
            if (signal.mediaId() != null) tracked.putIfAbsent(signal.mediaId(), status);
            if (signal.adultContent()) continue;
            double weight = behaviorWeight(signal, status) * recency(signal.updatedAt(), now);
            Set<String> tags = genres(split(signal.genres()));
            if (weight > 0) {
                addWeight(positive, tags, weight);
                formatAffinity.merge(signal.type(), weight, Double::sum);
                if (!tags.isEmpty() && signal.mediaId() != null && !signal.title().isBlank()
                        && (signal.favorite() || (signal.score() != null && signal.score() >= 7)
                        || status == ReadingStatus.COMPLETED)) {
                    seeds.add(new Seed(signal.mediaId(), signal.title(), tags, weight));
                }
            } else if (weight < 0) {
                addWeight(negative, tags, -weight);
            }
        }
        for (Long id : data.dismissed()) {
            Candidate dismissed = catalog.byId().get(id);
            if (dismissed != null && !dismissed.media().adultContent()) addWeight(negative, dismissed.genres(), 1.5);
        }
        List<Seed> strongestSeeds = seeds.stream().sorted(Comparator.comparingDouble(Seed::weight).reversed()
                .thenComparing(Seed::id)).limit(12).toList();
        return new Profile(explicit, formats, Map.copyOf(positive), Map.copyOf(negative), Map.copyOf(formatAffinity),
                Map.copyOf(tracked), strongestSeeds, maximum(positive), Math.max(3, maximum(negative)), maximum(formatAffinity));
    }

    private double behaviorWeight(RecommendationSignal signal, ReadingStatus status) {
        double weight = switch (status) {
            case COMPLETED -> 1.6;
            case UP_TO_DATE -> 1.4;
            case READING -> signal.currentChapter() != null && signal.currentChapter() > 0 ? 1.0 : 0.4;
            case PLAN_TO_READ -> 0.35;
            case PAUSED -> 0.15;
            case DROPPED -> -2.0;
        };
        if (signal.favorite()) weight += 3.0;
        if (signal.score() != null) weight += (signal.score() - 6) * 0.9;
        if (status == ReadingStatus.DROPPED) weight = Math.min(weight, -0.75);
        if (signal.score() != null && signal.score() <= 4 && !signal.favorite()) weight = Math.min(weight, -1.0);
        return weight;
    }

    private double recency(Instant updatedAt, Instant now) {
        if (updatedAt == null) return 0.5;
        long days = Math.max(0, Duration.between(updatedAt, now).toDays());
        return Math.max(0.25, Math.exp(-days / 180.0));
    }

    private void addWeight(Map<String, Double> target, Set<String> tags, double weight) {
        if (tags.isEmpty()) return;
        double divided = weight / Math.sqrt(tags.size());
        tags.forEach(tag -> target.merge(tag, divided, Double::sum));
    }

    private double maximum(Map<?, Double> weights) {
        return Math.max(1, weights.values().stream().mapToDouble(Double::doubleValue).max().orElse(0));
    }

    private int score(Candidate candidate, Profile profile) {
        CatalogMediaResponse media = candidate.media();
        double quality = media.averageScore() == null ? 0.50 : clamp(media.averageScore() / 100.0);
        double popularity = media.popularity() == null ? 0 : clamp(Math.log1p(Math.max(0, media.popularity())) / Math.log1p(100_000));
        double publicQuality = 0.75 * quality + 0.25 * popularity;
        double explicitMatch = candidate.genres().stream().filter(profile.explicitGenres()::contains).count()
                / (double) Math.max(1, Math.min(3, profile.explicitGenres().size()));
        double learned = strongest(candidate.genres(), profile.positive(), profile.maxPositive());
        double negative = strongest(candidate.genres(), profile.negative(), profile.maxNegative());
        double affinity = profile.explicitGenres().isEmpty() ? learned : 0.55 * clamp(explicitMatch) + 0.45 * learned;
        if (profile.positive().isEmpty() && !profile.explicitGenres().isEmpty()) affinity = clamp(explicitMatch);
        double related = bestSeed(candidate, profile).similarity();
        double format = !profile.preferredFormats().isEmpty() ? 1
                : clamp(profile.formatAffinity().getOrDefault(media.type(), 0.0) / profile.maxFormat());
        boolean personalized = !profile.explicitGenres().isEmpty() || !profile.positive().isEmpty()
                || !profile.formatAffinity().isEmpty() || !profile.preferredFormats().isEmpty();
        double total = personalized ? 0.50 * affinity + 0.20 * related + 0.10 * format + 0.20 * publicQuality
                : publicQuality;
        return (int) Math.round(100 * clamp(total - 0.25 * negative));
    }

    private double strongest(Set<String> tags, Map<String, Double> weights, double max) {
        return tags.stream().mapToDouble(tag -> weights.getOrDefault(tag, 0.0) / max).max().orElse(0);
    }

    private SeedMatch bestSeed(Candidate candidate, Profile profile) {
        SeedMatch best = new SeedMatch(null, 0, List.of());
        for (Seed seed : profile.seeds()) {
            if (seed.id().equals(candidate.media().id())) continue;
            List<String> overlap = candidate.genres().stream().filter(seed.genres()::contains).sorted().toList();
            if (overlap.isEmpty()) continue;
            int union = seed.genres().size() + candidate.genres().size() - overlap.size();
            double similarity = overlap.size() / (double) union * clamp(seed.weight() / 3.0);
            if (similarity > best.similarity()) best = new SeedMatch(seed, similarity, overlap);
        }
        return best;
    }

    private RecommendationResponse explain(Ranked ranked, Profile profile) {
        Candidate candidate = ranked.candidate();
        List<String> preferred = candidate.genres().stream().filter(profile.explicitGenres()::contains).sorted().limit(2).toList();
        List<String> learned = candidate.genres().stream().filter(tag -> profile.positive().containsKey(tag))
                .sorted(Comparator.comparingDouble((String tag) -> profile.positive().get(tag)).reversed().thenComparing(tag -> tag))
                .limit(2).toList();
        SeedMatch match = bestSeed(candidate, profile);
        if (!preferred.isEmpty()) {
            return response(ranked, "PREFERRED_GENRES", null, preferred,
                    "Coincide con los géneros que elegiste: " + String.join(", ", preferred) + ".");
        }
        if (match.seed() != null && match.similarity() >= 0.15) {
            List<String> overlap = match.overlap().stream().limit(2).toList();
            return response(ranked, "SIMILAR_TITLE", match.seed().title(), overlap,
                    "Por tu seguimiento de «" + match.seed().title() + "», con géneros en común: " + String.join(", ", overlap) + ".");
        }
        if (!learned.isEmpty()) {
            return response(ranked, "HISTORY_GENRES", null, learned,
                    "Coincide con géneros afines a tu historial: " + String.join(", ", learned) + ".");
        }
        if (profile.preferredFormats().contains(candidate.media().type()) || profile.formatAffinity().containsKey(candidate.media().type())) {
            return response(ranked, "FORMAT", null, List.of(), "Encaja con los formatos de tu perfil.");
        }
        if (candidate.media().averageScore() != null && candidate.media().averageScore() >= 70) {
            return response(ranked, "QUALITY", null, List.of(), "Buena valoración en el catálogo para descubrir otros títulos.");
        }
        return response(ranked, "DISCOVERY", null, List.of(), "Una opción para explorar otros géneros y descubrir nuevos gustos.");
    }

    private RecommendationResponse response(Ranked ranked, String kind, String title, List<String> genres, String explanation) {
        return new RecommendationResponse(ranked.candidate().media(), explanation, ranked.score(),
                new RecommendationResponse.Reason(kind, title, genres));
    }

    private Integer length(CatalogMediaResponse media) {
        return media.type() == MediaType.ANIME || media.type() == MediaType.MOVIE ? media.episodes() : media.chapters();
    }

    private static double clamp(double value) { return Math.max(0, Math.min(1, value)); }

    static Set<String> genres(List<String> values) {
        if (values == null) return Set.of();
        return values.stream().filter(Objects::nonNull).map(RecommendationRanker::genreKey)
                .filter(value -> !value.isBlank()).collect(Collectors.toUnmodifiableSet());
    }

    static String genreKey(String value) {
        if (value == null) return "";
        String normalized = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return GENRE_ALIASES.getOrDefault(normalized, normalized);
    }

    private static List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value.split("\\|"));
    }

    public record Ranking(long catalogVersion, Profile profile, List<Ranked> ranked) {}
    public record Ranked(Candidate candidate, int score) {}
    public record Profile(Set<String> explicitGenres, Set<MediaType> preferredFormats, Map<String, Double> positive,
                          Map<String, Double> negative, Map<MediaType, Double> formatAffinity, Map<Long, ReadingStatus> tracked,
                          List<Seed> seeds, double maxPositive, double maxNegative, double maxFormat) {}
    public record Seed(Long id, String title, Set<String> genres, double weight) {}
    private record SeedMatch(Seed seed, double similarity, List<String> overlap) {}
}
