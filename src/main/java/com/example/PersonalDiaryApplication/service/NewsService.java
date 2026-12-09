package com.example.PersonalDiaryApplication.service;

import com.example.PersonalDiaryApplication.model.NewsItem;
import com.example.PersonalDiaryApplication.model.UserState;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class NewsService {

    private static final int NEWS_LIMIT = 12;

    public record Feed(String name, String url) {
    }

    public record Result(List<NewsItem> items, List<String> unavailable) {
    }

    private record Raw(String title, String link, String source, String category, LocalDateTime published) {
    }

    private record Cache(List<Raw> items, List<String> unavailable, LocalDateTime at) {
    }

    // Результат опроса одного источника: либо новости, либо имя упавшего источника
    private record FeedOutcome(List<Raw> items, String failed) {
    }

    static final List<Feed> FEEDS = List.of(
            new Feed("РИА Новости", "https://ria.ru/export/rss2/archive/index.xml"),
            new Feed("Лента.ру", "https://lenta.ru/rss/"),
            new Feed("ТАСС", "https://tass.ru/rss/v2.xml")
    );

    private static final Map<String, List<String>> KEYWORDS = Map.of(
            "технологии", List.of("технолог", "искусственн", "интернет", "цифров", "смартфон", "приложени"),
            "спорт", List.of("спорт", "футбол", "хоккей", "олимпиад", "турнир", "чемпионат", "сборн"),
            "наука", List.of("наук", "космос", "исследован", "учен", "учён", "экспедици"),
            "культура", List.of("культур", "кино", "фильм", "музык", "концерт", "театр", "выставк", "премьер"),
            "экономика", List.of("экономик", "рубл", "доллар", "банк", "нефт", "инфляц", "бюджет", "рынок"),
            "путешествия", List.of("турист", "путешеств", "авиа", "рейс", "отель")
    );

    private final RestTemplate http;
    private final long cacheMinutes;
    private Cache cache;

    private final Map<String, String> linkCategory = new ConcurrentHashMap<>();

    public NewsService(@Value("${news.cache-minutes:5}") long cacheMinutes) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5)); // соединения не дольше 5 секунд
        f.setReadTimeout(Duration.ofSeconds(8));    // ответ не дольше 8 секунд
        this.http = new RestTemplate(f);
        this.cacheMinutes = cacheMinutes;
    }


    public synchronized Result scoreFor(UserState st) {
        Cache fresh = load();
        List<NewsItem> scored = new ArrayList<>();
        for (Raw r : fresh.items()) scored.add(score(r, st));
        // Сначала по убыванию релевантности, при равенстве — самые свежие сверху
        scored.sort(Comparator.comparingInt((NewsItem n) -> n.score).reversed()
                .thenComparing(n -> n.published, Comparator.nullsLast(Comparator.reverseOrder())));
        // Копия вместо subList: наружу уходит независимый список
        return new Result(new ArrayList<>(scored.subList(0, Math.min(NEWS_LIMIT, scored.size()))), fresh.unavailable);
    }

    private Cache load() {
        if (cache != null && cache.at().isAfter(LocalDateTime.now().minusMinutes(cacheMinutes))) {
            return cache;
        }
        // Источники опрашиваем параллельно: worst case ~13 секунд (один таймаут)
        // вместо ~39 при последовательном обходе. RestTemplate потокобезопасен,
        // parseFeed — чистая функция без общего состояния.
        List<FeedOutcome> outcomes = FEEDS.parallelStream()
                .map(f -> {
                    try {
                        byte[] data = http.getForObject(URI.create(f.url()), byte[].class);
                        return new FeedOutcome(parseFeed(f.name(), data), null);
                    } catch (Exception e) {
                        return new FeedOutcome(List.<Raw>of(), f.name()); //если источник не отвечает
                    }
                })
                .toList();

        List<Raw> all = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (FeedOutcome o : outcomes) {
            all.addAll(o.items());
            if (o.failed() != null) failed.add(o.failed());
        }

        // Категории обновляем целиком, а не дописываем: иначе карта ссылок
        // растет бесконечно и со временем съедает память
        Map<String, String> freshLinks = new HashMap<>();
        for (Raw r : all) freshLinks.put(r.link(), r.category());
        linkCategory.clear();
        linkCategory.putAll(freshLinks);

        Cache fresh = new Cache(all, failed, LocalDateTime.now());
        cache = fresh;
        return fresh;
    }

    private List<Raw> parseFeed(String source, byte[] data) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setExpandEntityReferences(false);
        dbf.setXIncludeAware(false);
        Document doc = dbf.newDocumentBuilder().parse(new InputSource(new ByteArrayInputStream(data)));

        List<Raw> out = new ArrayList<>();
        NodeList nodes = doc.getElementsByTagName("item");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            String title = tag(e, "title");
            String link = tag(e, "link");
            if (title == null || link == null) continue; // новость без заголовка или ссылки бесполезна
            out.add(new Raw(title.trim(), link.trim(), source, categoryOf(title), parseRfc(tag(e, "pubDate"))));
        }
        return out;
    }

    private String tag(Element parent, String name) {
        NodeList nl = parent.getElementsByTagName(name);
        return nl.getLength() == 0 ? null : nl.item(0).getTextContent();
    }

    private LocalDateTime parseRfc(String s) {
        if (s == null) return null;
        // Ленты пишут даты по-разному: "GMT" и числовое смещение. Пробуем оба варианта.
        for (String variant : List.of(s.trim(), s.trim().replace("GMT", "+0000"))) {
            try {
                return ZonedDateTime.parse(variant, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDateTime();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    static String categoryOf(String title) {
        String t = title.toLowerCase();
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, List<String>> en : KEYWORDS.entrySet()) {
            int cnt = 0;
            for (String k : en.getValue()) if (t.contains(k)) cnt++;
            if (cnt > bestCount) {
                bestCount = cnt;
                best = en.getKey();
            }
        }
        return best == null ? "общество" : best;
    }

    private NewsItem score(Raw r, UserState st) {
        NewsItem n = new NewsItem();
        n.title = r.title();
        n.link = r.link();
        n.source = r.source();
        n.category = r.category();
        n.published = r.published() == null ? null : r.published().toString();

        List<String> reasons = new ArrayList<>();
        int s = 1; // базовый вес: любая новость может показаться сама по себе

        for (String in : st.interests) {
            if (in.length() < 3) continue;
            if (n.category.contains(in) || in.contains(n.category)) {
                s += 3;
                reasons.add("совпадает с интересом «" + in + "»");
            }
        }

        int w = st.categoryWeights.getOrDefault(n.category, 0);
        if (w > 0) {
            s += w * 2;
            reasons.add("вы отмечали похожие новости как интересные");
        } else if (w < 0) {
            s -= Math.min(5, -w * 2);
            reasons.add("похожие новости вы отмечали как неинтересные — приоритет понижен");
        }

        Boolean fb = st.feedback.get(n.link);
        if (Boolean.TRUE.equals(fb)) {
            s += 4;
            reasons.add("вы отметили ее «интересно»");
        } else if (fb != null) {
            s -= 8;
            reasons.add("вы отметили ее «не интересно»");
        }

        n.score = s;
        n.reasons = reasons.isEmpty() ? List.of("свежая новость общего потока") : reasons;
        n.liked = fb;
        return n;
    }

    public String applyFeedback(UserState st, String link, boolean liked) {
        String cat = linkCategory.get(link);
        if (cat != null) {
            int w = st.categoryWeights.getOrDefault(cat, 0);
            st.categoryWeights.put(cat, Math.max(-3, Math.min(3, w + (liked ? 1 : -1))));
        }
        st.feedback.put(link, liked);
        return cat;
    }
}