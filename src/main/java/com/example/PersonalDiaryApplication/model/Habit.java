package com.example.PersonalDiaryApplication.model;

import java.util.Map;
import java.util.TreeMap;

public class Habit {

    public String id; // генерируется на севере
    public String title;
    public String emoji;
    public Map<String, Boolean> marks = new TreeMap<>(); //ключ - дата, значение - выполнена ли привычка
}
