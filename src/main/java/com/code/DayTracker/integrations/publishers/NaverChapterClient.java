package com.code.DayTracker.integrations.publishers;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NaverChapterClient {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE = new DateTimeFormatterBuilder()
            .appendValueReduced(ChronoField.YEAR, 2, 2, 2000).appendPattern(".MM.dd").toFormatter();
    private static final Pattern FREE_COUNTDOWN = Pattern.compile("^(\\d+)\\s*일\\s*후\\s*무료$");
    private final RestClient client;

    public NaverChapterClient(RestClient.Builder builder) {
        client = builder.clone().baseUrl("https://comic.naver.com").build();
    }

    public List<PublisherChapter> releases(String titleUrl, LocalDate first, LocalDate last) {
        URI url = URI.create(titleUrl);
        String titleId = java.util.Arrays.stream(url.getRawQuery().split("&"))
                .filter(param -> param.matches("titleId=[0-9]+"))
                .map(param -> param.substring("titleId=".length())).findFirst().orElseThrow();
        LocalDate announcedOn = LocalDate.now(KOREA);
        List<PublisherChapter> releases = new ArrayList<>();
        for (int page = 1; ; page++) {
            int pageNumber = page;
            ArticleResponse response = client.get().uri(builder -> builder.path("/api/article/list")
                    .queryParam("titleId", titleId).queryParam("page", pageNumber).build())
                    .retrieve().body(ArticleResponse.class);
            if (response == null || response.articleList() == null || response.pageInfo() == null) {
                throw new IllegalStateException("NAVER WEBTOON publication data unavailable");
            }
            if (page == 1 && response.chargeFolderArticleList() != null) {
                for (Article article : response.chargeFolderArticleList()) {
                    if (article.no() == null || article.serviceDateDescription() == null) continue;
                    var countdown = FREE_COUNTDOWN.matcher(article.serviceDateDescription().trim());
                    if (countdown.matches()) {
                        LocalDate freeDate = announcedOn.plusDays(Long.parseLong(countdown.group(1)));
                        add(releases, article, titleId, freeDate, first, last, "NAVER WEBTOON (FREE)");
                    }
                }
            }
            LocalDate oldest = null;
            for (Article article : response.articleList()) {
                if (article.no() == null || article.serviceDateDescription() == null) continue;
                try {
                    LocalDate date = LocalDate.parse(article.serviceDateDescription(), DATE);
                    if (oldest == null || date.isBefore(oldest)) oldest = date;
                    add(releases, article, titleId, date, first, last, "NAVER WEBTOON");
                } catch (java.time.format.DateTimeParseException ignored) {
                    // A preview without a published date is not a confirmed release.
                }
            }
            if (response.articleList().isEmpty() || page >= response.pageInfo().totalPages()
                    || (oldest != null && oldest.isBefore(first))) break;
        }
        return releases.stream().distinct().toList();
    }

    private void add(List<PublisherChapter> releases, Article article, String titleId, LocalDate date,
                     LocalDate first, LocalDate last, String source) {
        if (date.isBefore(first) || date.isAfter(last)) return;
        releases.add(new PublisherChapter(article.no().toString(), date.atStartOfDay(ZoneOffset.UTC).toInstant(),
                "https://comic.naver.com/webtoon/detail?titleId=" + titleId + "&no=" + article.no(), source, true));
    }

    private record ArticleResponse(List<Article> articleList, List<Article> chargeFolderArticleList, PageInfo pageInfo) {}
    private record Article(Integer no, String serviceDateDescription) {}
    private record PageInfo(int totalPages) {}
}
