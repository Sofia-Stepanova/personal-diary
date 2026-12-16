package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.exception.ValidationException;
import com.example.PersonalDiaryApplication.service.StateStore;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@RestController
public class ProfileController {

    private final StateStore store;

    public ProfileController(StateStore store) {
        this.store = store;
    }

    public record ProfileRequest(String name, String birthDate, java.util.List<String> interests) {}

    @PostMapping("/api/profile")
    public Map<String, Object> save(@RequestBody ProfileRequest req) {
        if (req.birthDate() == null || req.birthDate().isBlank()) {
            throw new ValidationException("Укажите дату рождения");
        }
        LocalDate bd;
        try {
            bd = LocalDate.parse(req.birthDate().trim());
        } catch (Exception e) {
            throw new ValidationException("Дата рождения некорректна. Формат: ГГГГ-ММ-ДД");
        }
        if (bd.isAfter(LocalDate.now())) {
            throw new ValidationException("Дата рождения не может быть в будущем");
        }
        if (bd.isBefore(LocalDate.of(1900, 1, 1))) {
            throw new ValidationException("Проверьте дату: год должен быть не раньше 1900");
        }


        Set<String> interests = new LinkedHashSet<>();
        if (req.interests() != null) {
            req.interests().forEach(i -> {
                if (i != null && !i.isBlank()) interests.add(i.trim().toLowerCase());
            });
        }

        store.write(st -> {
            st.name = req.name() == null ? "" : req.name().trim();
            st.birthDate = bd;
            st.interests = new LinkedHashSet<>(interests);
            return null;
        });
        return Map.of("ok", true);
    }
}