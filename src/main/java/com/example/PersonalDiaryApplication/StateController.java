package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.model.DiceRoll;
import com.example.PersonalDiaryApplication.model.TarotDraw;
import com.example.PersonalDiaryApplication.model.UserState;
import com.example.PersonalDiaryApplication.service.FortuneService;
import com.example.PersonalDiaryApplication.service.NewsService;
import com.example.PersonalDiaryApplication.service.StateStore;
import com.example.PersonalDiaryApplication.service.Zodiac;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


//Единственный GET-эндпоинт: отдает все, что нужно для отрисовки страницы,
// одним ответом

@RestController
public class StateController {

    // Максимум бросков кубика в истории ответа
    private static final int DICE_HISTORY_LIMIT = 10;

    private final StateStore store;
    private final NewsService newsService;
    private final FortuneService fortune;

    public StateController(StateStore store, NewsService newsService, FortuneService fortune) {
        this.store = store;
        this.newsService = newsService;
        this.fortune = fortune;
    }

    @GetMapping("/api/state")
    public Map<String, Object> state(@RequestParam(required = false) String date) {
        LocalDate d;
        try {
            d = (date == null || date.isBlank()) ? LocalDate.now() : LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Некорректная дата, ожидается формат ГГГГ-ММ-ДД");
        }

        // 1. Под блокировкой — только мгновенный снимок состояния
        UserState snapshot = store.read(st -> st);
        // 2. Блокировка уже отпущена: загрузка RSS и сборка ответа — снаружи
        return buildState(snapshot, d);
    }

    private Map<String, Object> buildState(UserState st, LocalDate d) {
        Map<String, Object> m = new LinkedHashMap<>();

        m.put("profile", profile(st));
        m.put("habits", st.habits);
        m.put("today", LocalDate.now().toString());

        Map<String, Object> fortuneMap = new LinkedHashMap<>();
        fortuneMap.put("horoscope", st.birthDate == null ? null : fortune.horoscope(Zodiac.of(st.birthDate), d));
        fortuneMap.put("tarot", tarotView(st, d));
        fortuneMap.put("dice", diceView(st));
        m.put("fortune", fortuneMap);

        NewsService.Result news = newsService.scoreFor(st);
        m.put("news", news.items());
        m.put("unavailableSources", news.unavailable());

        return m;
    }


    private Map<String, Object> profile(UserState st) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", st.name);
        p.put("birthDate", st.birthDate == null ? null : st.birthDate.toString());
        p.put("age", st.birthDate == null ? null : Period.between(st.birthDate, LocalDate.now()).getYears());
        p.put("zodiac", st.birthDate == null ? null : Zodiac.of(st.birthDate));
        p.put("interests", new ArrayList<>(st.interests));
        return p;
    }


    private Map<String, Object> tarotView(UserState st, LocalDate d) {
        TarotDraw t = st.tarot.get(d.toString());
        if (t == null) return null;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("card", t.card);
        r.put("meaning", t.meaning);
        r.put("redrawn", t.redrawn);
        return r;
    }

    private List<Map<String, Object>> diceView(UserState st) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (DiceRoll roll : st.dice) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("value", roll.value);
            r.put("date", roll.date);
            r.put("at", roll.at == null ? "" : roll.at);
            out.add(r);
        }

        return new ArrayList<>(out.subList(Math.max(0, out.size() - DICE_HISTORY_LIMIT), out.size()));
    }
}