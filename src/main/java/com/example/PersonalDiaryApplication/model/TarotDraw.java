package com.example.PersonalDiaryApplication.model;

public class TarotDraw {

    public String date;
    public String card;
    public String meaning; //короткая фраза из FortuneService.CARDS

    public boolean redrawn; //перетянуть можно один раз, переживает перезапуск сервера

}
