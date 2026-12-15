package com.example.PersonalDiaryApplication.controller;

import com.example.PersonalDiaryApplication.StateController;
import com.example.PersonalDiaryApplication.model.DiceRoll;
import com.example.PersonalDiaryApplication.model.Habit;
import com.example.PersonalDiaryApplication.model.TarotDraw;
import com.example.PersonalDiaryApplication.model.UserState;
import com.example.PersonalDiaryApplication.service.FortuneService;
import com.example.PersonalDiaryApplication.service.NewsService;
import com.example.PersonalDiaryApplication.service.StateStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StateControllerTest {
    private StateStore store;
    private NewsService news;
    private FortuneService fortune;
    private StateController controller;

    @BeforeEach
    void setUp() {
        store = mock(StateStore.class);
        news = mock(NewsService.class);
        fortune = mock(FortuneService.class);
        controller = new StateController(store, news, fortune);
    }

    @Test
    void state_storeReturnsSnapshot_scoreForReceivesSnapshotNotOriginal() {
        UserState original = new UserState();
        original.name = "Тест";
        when(store.read(any())).thenAnswer(invocation -> {
            Function<UserState, Object> callback = invocation.getArgument(0);
            // Имитация контракта StateStore.read(): callback получает отдельную копию.
            UserState copy = copyOf(original);
            return callback.apply(copy);
        });
        when(news.scoreFor(any())).thenReturn(new NewsService.Result(List.of(), List.of()));

        controller.state(null);

        var captor = org.mockito.ArgumentCaptor.forClass(UserState.class);
        verify(news).scoreFor(captor.capture());
        assertThat(captor.getValue()).isNotSameAs(original);
    }

    @Test
    void state_invalidDate_throwsIllegalArgumentException() {
        // Реальный контроллер оборачивает DateTimeParseException в IllegalArgumentException.
        assertThatThrownBy(() -> controller.state("31-12-2026"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Некорректная дата");
        verifyNoInteractions(store, news, fortune);
    }

    @Test
    void state_validRequest_returnsExpectedStructureAgeAndTenLatestDiceRolls() {
        UserState state = new UserState();
        state.name = "Мария";
        state.birthDate = LocalDate.now().minusYears(30);
        state.interests.add("наука");

        Habit habit = new Habit();
        habit.id = "habit-1";
        habit.title = "Чтение";
        state.habits.add(habit);

        TarotDraw tarot = new TarotDraw();
        tarot.card = "Звезда";
        tarot.meaning = "Надежда";
        tarot.redrawn = false;
        state.tarot.put(LocalDate.now().toString(), tarot);

        for (int i = 0; i < 15; i++) {
            DiceRoll roll = new DiceRoll();
            roll.value = i % 6 + 1;
            roll.date = LocalDate.now().toString();
            roll.at = "10:00";
            state.dice.add(roll);
        }

        when(store.read(any())).thenAnswer(invocation -> {
            Function<UserState, Object> callback = invocation.getArgument(0);
            return callback.apply(copyOf(state));
        });
        when(news.scoreFor(any())).thenReturn(new NewsService.Result(List.of(), List.of("ТАСС")));

        Map<String, Object> response = controller.state(null);

        assertThat(response).containsOnlyKeys(
                "profile", "habits", "today", "fortune", "news", "unavailableSources");

        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) response.get("profile");
        assertThat(profile).containsOnlyKeys("name", "birthDate", "age", "zodiac", "interests");
        assertThat(profile.get("name")).isEqualTo("Мария");
        assertThat(profile.get("age")).isEqualTo(30);
        assertThat(profile.get("birthDate")).isEqualTo(state.birthDate.toString());

        @SuppressWarnings("unchecked")
        Map<String, Object> fortuneMap = (Map<String, Object>) response.get("fortune");
        assertThat(fortuneMap).containsOnlyKeys("horoscope", "tarot", "dice");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dice = (List<Map<String, Object>>) fortuneMap.get("dice");
        assertThat(dice).hasSize(10);
        assertThat(dice.get(0)).containsOnlyKeys("value", "date", "at");

        @SuppressWarnings("unchecked")
        Map<String, Object> tarotMap = (Map<String, Object>) fortuneMap.get("tarot");
        assertThat(tarotMap).containsEntry("card", "Звезда")
                .containsEntry("meaning", "Надежда")
                .containsEntry("redrawn", false);

        assertThat(response.get("habits")).isEqualTo(state.habits);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> newsList = (List<Map<String, Object>>) response.get("news");
        assertThat(newsList).isEmpty();

        @SuppressWarnings("unchecked")
        List<String> unavailable = (List<String>) response.get("unavailableSources");
        assertThat(unavailable).containsExactly("ТАСС");
    }

    private static UserState copyOf(UserState source) {
        UserState copy = new UserState();
        copy.name = source.name;
        copy.birthDate = source.birthDate;
        copy.interests = new LinkedHashSet<>(source.interests);
        copy.habits = new ArrayList<>(source.habits);
        copy.feedback = new LinkedHashMap<>(source.feedback);
        copy.categoryWeights = new HashMap<>(source.categoryWeights);
        copy.tarot = new LinkedHashMap<>(source.tarot);
        copy.dice = new ArrayList<>(source.dice);
        return copy;
    }
}