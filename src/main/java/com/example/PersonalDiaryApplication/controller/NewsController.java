package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.exception.ValidationException;
import com.example.PersonalDiaryApplication.service.NewsService;
import com.example.PersonalDiaryApplication.service.StateStore;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class NewsController {

    private final StateStore store;
    private final NewsService newsService;

    public NewsController(StateStore store, NewsService newsService) {
        this.store = store;
        this.newsService = newsService;
    }

    public record FeedbackRequest(String link, Boolean liked) {}

   //Отметка «интересно», «не интересно» под конкретной новостью
    @PostMapping("/api/news/feedback")
    public Map<String, Object> feedback(@RequestBody FeedbackRequest req) {
        if (req.link() == null || req.link().isBlank() || req.liked() == null) {
            throw new ValidationException("Некорректный запрос: нужны link и liked");
        }
        return store.write(st -> {
            String cat = newsService.applyFeedback(st, req.link(), req.liked());
            return Map.of(
                    "ok", true,
                    "category", cat == null ? "" : cat,
                    "weight", cat == null ? 0 : st.categoryWeights.get(cat)
            );
        });
    }

    @PostMapping("/api/adaptation/reset")
    public Map<String, Object> reset() {
        return store.write(st -> {
            st.feedback.clear();
            st.categoryWeights.clear();
            return Map.of("ok", true);
        });
    }
}