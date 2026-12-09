package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.exception.NotFoundException;
import com.example.PersonalDiaryApplication.exception.ValidationException;
import com.example.PersonalDiaryApplication.model.Habit;
import com.example.PersonalDiaryApplication.service.StateStore;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
public class HabitsController {

    private final StateStore store;

    public HabitsController(StateStore store) {
        this.store = store;
    }

    public record HabitRequest(String title) {}
    public record ToggleRequest(String date) {}


    @PostMapping("/api/habits")
    public Habit add(@RequestBody HabitRequest req) {
        String title = req.title() == null ? "" : req.title().trim();
        if (title.isBlank()) {
            throw new ValidationException("Введите название привычки");
        }
        return store.write(st -> {
            Habit h = new Habit();
            h.id = UUID.randomUUID().toString();
            h.title = title;
            h.emoji = "✅"; // иконка по умолчанию
            st.habits.add(h);
            return h; // возвращаем созданный объект
        });
    }


    @DeleteMapping("/api/habits/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        return store.write(st -> {
            boolean removed = st.habits.removeIf(h -> h.id.equals(id));
            if (!removed) {
                throw new NotFoundException("Привычка не найдена");
            }
            return Map.of("ok", true);
        });
    }

    /** Поставить или снять отметку на выбранную дату. Один метод на оба действия. */
    @PostMapping("/api/habits/{id}/toggle")
    public Map<String, Object> toggle(@PathVariable String id, @RequestBody ToggleRequest req) {
        LocalDate d;
        try {
            d = LocalDate.parse(req.date());
        } catch (Exception e) {
            throw new ValidationException("Некорректная дата");
        }
        if (d.isAfter(LocalDate.now())) {
            throw new ValidationException("Нельзя отметить будущий день");
        }
        return store.write(st -> {
            Habit h = st.habits.stream()
                    .filter(x -> x.id.equals(id))
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Привычка не найдена"));
            String key = d.toString();
            if (Boolean.TRUE.equals(h.marks.get(key))) {
                h.marks.remove(key);
            } else {
                h.marks.put(key, true);
            }
            return Map.of("ok", true, "marked", h.marks.containsKey(key));
        });
    }
}
