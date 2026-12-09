Быстрый GET: http://localhost:8080/api/state


1. Профиль — валидная запись:
cmd
curl -X POST http://localhost:8080/api/profile -H "Content-Type: application/json" -d "{\"name\":\"Саша\",\"birthDate\":\"1990-05-17\",\"interests\":[\"спорт\",\"кино\"]}"
Ожидание: {"ok":true}

2. Профиль — валидация:
cmd
curl -X POST http://localhost:8080/api/profile -H "Content-Type: application/json" -d "{\"name\":\"Саша\",\"birthDate\":\"2090-05-17\"}"
curl -X POST http://localhost:8080/api/profile -H "Content-Type: application/json" -d "{\"name\":\"Саша\",\"birthDate\":\"привет\"}"
Ожидание: {"status":400,"error":"Дата рождения не может быть в будущем"} и {"status":400,"error":"Дата рождения некорректна. Формат: ГГГГ-ММ-ДД"}

3. Привычки — полный жизненный цикл:
cmd
curl -X POST http://localhost:8080/api/habits -H "Content-Type: application/json" -d "{\"title\":\"Зарядка\"}"
Ожидание: JSON с id — он нужен в следующих командах:

cmd
curl -X POST http://localhost:8080/api/habits/<id>/toggle -H "Content-Type: application/json" -d "{\"date\":\"2026-12-09\"}"
curl -X POST http://localhost:8080/api/habits/<id>/toggle -H "Content-Type: application/json" -d "{\"date\":\"2026-12-09\"}"
curl -X POST http://localhost:8080/api/habits/<id>/toggle -H "Content-Type: application/json" -d "{\"date\":\"2026-12-15\"}"
curl -X DELETE http://localhost:8080/api/habits/<id>
curl -X DELETE http://localhost:8080/api/habits/<id>
Ожидания по очереди:
первая toggle — "marked":true,
вторая — "marked":false (сняли),
третья — 400 («нельзя отметить будущий день»),
первый DELETE — ok,
второй DELETE — 404 «Привычка не найдена».

4. Таро — три нажатия подряд:
cmd
curl -X POST http://localhost:8080/api/fortune/tarot
curl -X POST http://localhost:8080/api/fortune/tarot
curl -X POST http://localhost:8080/api/fortune/tarot
Ожидание:
первый — карта и «вытянута, перетянуть можно ещё раз»,
второй — новая карта и «перетянули»,
третий — та же карта, что во второй раз, и запрет «результат зафиксирован до завтра».


5. Кубик:
cmd
curl -X POST http://localhost:8080/api/fortune/dice
Ожидание: значение 1–6 и растущий historySize. История не превышает 20

6. Новости:
В браузере в блоке news должны появиться реальные заголовки;
в unavailableSources — либо пусто (все ленты ответили), либо список недоступных.

2. Лайк новости

Копи link любой новости из ответа:

cmd
curl -X POST http://localhost:8080/api/news/feedback -H "Content-Type: application/json" -d "{\"link\":\"<скопированная-ссылка>\",\"liked\":true}"
Ожидание: в ответе category (тема новости) и weight (вес темы после прибавления).
В /api/state новости этой темы получают баллы и строку reason — поднимаются выше.
Дизлайк другой новости ("liked":false) — штраф и понижение.

3. Сброс адаптации
cmd
curl -X POST http://localhost:8080/api/adaptation/reset
Веса обнуляются, подборка возвращается к базовому порядку (интересы из профиля продолжают работать — это отдельный механизм).

4. Сохранение состояния
data/state.json в корне проекта: там должны лежать профиль, отметки привычек, карта, броски, feedback.
Перезапустить приложение — открыть /api/state: всё на месте.
Это ключевая проверка «перезапуск не теряет данные» (атомарная запись в StateStore).
