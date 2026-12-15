package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.model.DiceRoll;
import com.example.PersonalDiaryApplication.model.TarotDraw;
import com.example.PersonalDiaryApplication.service.FortuneService;
import com.example.PersonalDiaryApplication.service.StateStore;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;


@RestController
public class FortuneController {

    private static final int DICE_HISTORY_LIMIT = 20;

    private final StateStore store;
    private final FortuneService fortune;

    public FortuneController(StateStore store, FortuneService fortune) {
        this.store = store;
        this.fortune = fortune;
    }

    @PostMapping("/api/fortune/tarot")
    public Map<String, Object> tarot() {
        LocalDate today = LocalDate.now();
        return store.write(st -> {
            TarotDraw existing = st.tarot.get(today.toString());
            boolean existed = existing != null;

            if (existed && existing.redrawn) {
                Map<String, Object> r = view(existing);
                r.put("message", "Карта на сегодня уже перетягивалась — результат зафиксирован до завтра.");
                return r;
            }

            FortuneService.Card c = fortune.randomCard();
            TarotDraw draw = new TarotDraw();
            draw.date = today.toString();
            draw.card = c.name();
            draw.meaning = c.meaning();
            draw.redrawn = existed; // первая вытяжка — false, замена — true
            st.tarot.put(today.toString(), draw);

            Map<String, Object> r = view(draw);
            r.put("message", existed
                    ? "Вы перетянули карту — новый результат заменяет прежний."
                    : "Карта дня вытянута. Перетянуть можно ещё один раз.");
            return r;
        });
    }

    private Map<String, Object> view(TarotDraw d) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("card", d.card);
        r.put("meaning", d.meaning);
        r.put("redrawn", d.redrawn);
        return r;
    }


    @PostMapping("/api/fortune/dice")
    public Map<String, Object> dice() {
        int value = ThreadLocalRandom.current().nextInt(1, 7);
        String time = LocalTime.now().withNano(0).toString();

        return store.write(st -> {
            DiceRoll roll = new DiceRoll();
            roll.date = LocalDate.now().toString();
            roll.at = time;
            roll.value = value;
            st.dice.add(roll);
            while (st.dice.size() > DICE_HISTORY_LIMIT) {
                st.dice.remove(0); // отрезаем самые старые
            }

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("value", value);
            r.put("at", time);
            r.put("historySize", st.dice.size());
            return r;
        });
    }
}
