package com.example.PersonalDiaryApplication.model;

import java.time.LocalDate;
import java.util.*;

public class UserState {

    public String name = "";
    public LocalDate birthDate;

    public LinkedHashSet<String> interests = new LinkedHashSet<>();
    public List<Habit> habits = new ArrayList<>();

    public Map<String, Boolean> feedback = new LinkedHashMap<>(); //память о предпочтениях в новостях, ключ - ссылка на новость
    public Map<String, Integer> categoryWeights = new HashMap<>(); //шкала симпатий к темам новостей

    public Map<String, TarotDraw> tarot = new LinkedHashMap<>(); //карта дня, ключ - дата, значение - карта
    public List<DiceRoll> dice = new ArrayList<>();//история бросков кубика

}
