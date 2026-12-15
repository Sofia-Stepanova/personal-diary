package com.example.PersonalDiaryApplication.service;

import com.example.PersonalDiaryApplication.model.NewsItem;
import com.example.PersonalDiaryApplication.model.UserState;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class NewsServiceTest {
    private static final String VALID_RSS =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<rss version=\"2.0\"><channel>" +
                    "<item><title>Новые технологии и интернет</title>" +
                    "<link>https://example.test/tech</link>" +
                    "<pubDate>Fri, 02 Jan 2026 10:15:00 GMT</pubDate></item>" +
                    "<item><title>Футбольный спортивный турнир</title>" +
                    "<link>https://example.test/sport</link>" +
                    "<pubDate>Sat, 03 Jan 2026 11:20:00 GMT</pubDate></item>" +
                    "</channel></rss>";

    private static byte[] xml(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static void stubEveryFeed(RestTemplate http, String rss) {
        for (NewsService.Feed feed : NewsService.FEEDS) {
            when(http.getForObject(URI.create(feed.url()), byte[].class)).thenReturn(xml(rss));
        }
    }

    @Test
    void scoreFor_validRss_parsesTitleLinkDateAndKeywordCategory() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);

        NewsService.Result result = new NewsService(http, 5).scoreFor(new UserState());
        assertThat(result.items()).hasSize(6);

        NewsItem tech = result.items().stream()
                .filter(n -> n.link.equals("https://example.test/tech")).findFirst().orElseThrow();
        NewsItem sport = result.items().stream()
                .filter(n -> n.link.equals("https://example.test/sport")).findFirst().orElseThrow();

        assertThat(tech.title).isEqualTo("Новые технологии и интернет");
        assertThat(tech.link).isEqualTo("https://example.test/tech");
        assertThat(tech.published).isEqualTo("2026-01-02T10:15");
        assertThat(tech.category).isEqualTo("технологии");

        assertThat(sport.title).isEqualTo("Футбольный спортивный турнир");
        assertThat(sport.link).isEqualTo("https://example.test/sport");
        assertThat(sport.published).isEqualTo("2026-01-03T11:20");
        assertThat(sport.category).isEqualTo("спорт");
    }

    @Test
    void scoreFor_doctypeInFeed_doesNotThrowAndMarksSourceUnavailable() {
        RestTemplate http = mock(RestTemplate.class);
        String withDoctype = "<?xml version=\"1.0\"?>" +
                "<!DOCTYPE rss [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>" +
                "<rss><channel><item><title>&xxe;</title>" +
                "<link>https://bad.test/item</link></item></channel></rss>";

        when(http.getForObject(URI.create(NewsService.FEEDS.get(0).url()), byte[].class))
                .thenReturn(xml(withDoctype));
        when(http.getForObject(URI.create(NewsService.FEEDS.get(1).url()), byte[].class))
                .thenReturn(xml(VALID_RSS));
        when(http.getForObject(URI.create(NewsService.FEEDS.get(2).url()), byte[].class))
                .thenReturn(xml(VALID_RSS));

        NewsService.Result result = new NewsService(http, 5).scoreFor(new UserState());

        assertThat(result.unavailable()).contains(NewsService.FEEDS.get(0).name());
        assertThat(result.items()).isNotEmpty();
        assertThat(result.items()).noneMatch(n -> n.link.equals("https://bad.test/item"));
    }

    @Test
    void scoreFor_oneRestTemplateCallFails_otherFeedsAreProcessedAndFailureIsReported() {
        RestTemplate http = mock(RestTemplate.class);
        when(http.getForObject(URI.create(NewsService.FEEDS.get(0).url()), byte[].class))
                .thenThrow(new RestClientException("Источник временно недоступен"));
        when(http.getForObject(URI.create(NewsService.FEEDS.get(1).url()), byte[].class))
                .thenReturn(xml(VALID_RSS));
        when(http.getForObject(URI.create(NewsService.FEEDS.get(2).url()), byte[].class))
                .thenReturn(xml(VALID_RSS));

        NewsService.Result result = new NewsService(http, 5).scoreFor(new UserState());

        assertThat(result.unavailable()).containsExactly(NewsService.FEEDS.get(0).name());
        assertThat(result.items()).hasSize(4);
        verify(http).getForObject(URI.create(NewsService.FEEDS.get(1).url()), byte[].class);
        verify(http).getForObject(URI.create(NewsService.FEEDS.get(2).url()), byte[].class);
    }

    @Test
    void scoreFor_freshCache_reusesSingleFetchForSeveralCalls() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);
        NewsService service = new NewsService(http, 5);

        service.scoreFor(new UserState());
        service.scoreFor(new UserState());
        service.scoreFor(new UserState());

        for (NewsService.Feed feed : NewsService.FEEDS)
            verify(http, times(1)).getForObject(URI.create(feed.url()), byte[].class);
    }

    @Test
    void scoreFor_zeroCacheMinutes_fetchesFeedsOnEveryCall() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);
        NewsService service = new NewsService(http, 0);

        service.scoreFor(new UserState());
        service.scoreFor(new UserState());

        for (NewsService.Feed feed : NewsService.FEEDS)
            verify(http, times(2)).getForObject(URI.create(feed.url()), byte[].class);
    }

    @Test
    void scoreFor_interestAndNegativeFeedback_changeScoresAndSortDescending() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);
        UserState state = new UserState();
        state.interests.add("технологии");
        state.feedback.put("https://example.test/sport", false);

        NewsService.Result result = new NewsService(http, 5).scoreFor(state);
        NewsItem tech = result.items().stream()
                .filter(n -> n.link.equals("https://example.test/tech")).findFirst().orElseThrow();
        NewsItem disliked = result.items().stream()
                .filter(n -> n.link.equals("https://example.test/sport")).findFirst().orElseThrow();

        assertThat(tech.score).isGreaterThan(disliked.score);
        assertThat(result.items().get(0).score)
                .isEqualTo(result.items().stream().mapToInt(n -> n.score).max().orElseThrow());
        assertThat(result.items().get(0).link).isEqualTo("https://example.test/tech");
    }

    @Test
    void scoreFor_shortInterests_doNotChangeAnyScore() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);
        NewsService service = new NewsService(http, 5);
        UserState noInterest = new UserState();
        UserState shortInterest = new UserState();
        shortInterest.interests.add("кн");
        shortInterest.interests.add("е");

        var baseline = service.scoreFor(noInterest);
        var actual = service.scoreFor(shortInterest);

        assertThat(actual.items()).extracting(n -> n.score)
                .containsExactlyElementsOf(baseline.items().stream().map(n -> n.score).toList());
    }

    @Test
    void applyFeedback_repeatedLikesAndDislikes_clampsCategoryWeightToRange() {
        RestTemplate http = mock(RestTemplate.class);
        stubEveryFeed(http, VALID_RSS);
        NewsService service = new NewsService(http, 5);
        UserState state = new UserState();
        service.scoreFor(state); // Сервис заполняет соответствие ссылок категориям.

        for (int i = 0; i < 12; i++)
            service.applyFeedback(state, "https://example.test/tech", true);
        assertThat(state.categoryWeights.get("технологии")).isEqualTo(3);

        for (int i = 0; i < 12; i++)
            service.applyFeedback(state, "https://example.test/tech", false);
        assertThat(state.categoryWeights.get("технологии")).isEqualTo(-3);
    }
}