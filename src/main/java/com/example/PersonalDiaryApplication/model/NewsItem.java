package com.example.PersonalDiaryApplication.model;

import java.util.List;

public class NewsItem {

    //обогащенный объект: сырые данные + логика подбора + мнение

    public String title;// Заголовок из RSS-ленты источника
    public String link;
    public String source;
    public String category; //категорию определяет мой сервер, а не источник
    public String published;// Дата публикации в ISO
    public int score;

    public Boolean liked;
    public List<String> reasons;// Итоговый вес релевантности

}
