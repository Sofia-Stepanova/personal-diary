const API = '/api';
const state = { data: null, selectedDate: localDateString(new Date()), busy: false };
const $ = (id) => document.getElementById(id);

// Формируем локальную дату без UTC-сдвига, чтобы календарь совпадал с датой пользователя
function localDateString(date) {
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, '0');
    const d = String(date.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
}
function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, (char) => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
}
function showError(block, message = '') {
    const element = $(block);
    element.textContent = message;
    element.hidden = !message;
}

// Единая обертка разбирает JSON и серверный формат ошибок {status, error}.
async function api(path, options = {}) {
    const response = await fetch(`${API}${path}`, {
        ...options,
        headers: { ...(options.body ? {'Content-Type':'application/json'} : {}), ...(options.headers || {}) }
    });
    const raw = await response.text();
    let payload = null;
    try { payload = raw ? JSON.parse(raw) : null; } catch { payload = raw; }
    if (!response.ok) {
        const message = payload && typeof payload === 'object' && payload.error
        ? `${payload.error} (код ${payload.status ?? response.status})`
        : `Ошибка запроса (код ${response.status})`;
        throw new Error(message);
    }
    return payload;
}
const postJson = (path, body) => api(path, { method:'POST', body:JSON.stringify(body) });

async function loadState(date = state.selectedDate) {
    state.selectedDate = date;
    showError('profile-error'); showError('habits-error'); showError('news-error'); showError('fortune-error');
    try {
        state.data = await api(`/state?date=${encodeURIComponent(date)}`);
        renderAll();
    } catch (error) {
        ['profile-error','habits-error','news-error','fortune-error'].forEach(id => showError(id, error.message));
        $('profile-summary').innerHTML = '<p class="muted">Не удалось загрузить данные.</p>';
        $('habits-list').innerHTML = '<p class="muted">Не удалось загрузить привычки.</p>';
        $('news-list').innerHTML = '<p class="muted">Не удалось загрузить новости.</p>';
    }
}
function renderAll() {
    renderProfile(); renderHabits(); renderNews(); renderFortune();
    $('today-label').textContent = `Сегодня · ${formatDate(state.data.today)}`;
}
function formatDate(value) {
    if (!value) return '—';
    const [y,m,d] = value.split('-');
    return `${d}.${m}.${y}`;
}
function renderProfile() {
    const p = state.data?.profile || {};
    const interests = Array.isArray(p.interests) ? p.interests : [];
    $('profile-summary').innerHTML = `
    <span class="profile-chip"><strong>${escapeHtml(p.name || 'Имя не указано')}</strong></span>
    <span class="profile-chip">${p.age == null ? 'Возраст не указан' : `${escapeHtml(p.age)} лет`}</span>
    <span class="profile-chip">${escapeHtml(p.zodiac || 'Знак не определён')}</span>
    <span class="profile-chip">${interests.length ? escapeHtml(interests.join(' · ')) : 'Интересы не указаны'}</span>`;
    $('profile-name').value = p.name || '';
    $('profile-birth').value = p.birthDate || '';
    $('profile-interests').value = interests.join(', ');
}
function renderHabits() {
    const habits = state.data?.habits || [];
    $('habit-date').value = state.selectedDate;
    const day = state.selectedDate;
    const futureDay = day > (state.data?.today || localDateString(new Date()));
    if (!habits.length) {
        $('habits-list').innerHTML = `<p class="muted">${futureDay ? 'Для будущей даты отметки недоступны.' : 'Пока нет привычек. Добавь первую — маленькие шаги тоже считаются.'}</p>`;
    } else {
        $('habits-list').innerHTML = habits.map(h => {
            const done = Boolean(h.marks?.[day]);
            return `<div class="habit-row">
        <span class="habit-emoji">${escapeHtml(h.emoji || '✦')}</span>
        <span class="habit-name">${escapeHtml(h.title)}</span>
        <span class="habit-date-status">${done ? 'Выполнено' : 'Не отмечено'}</span>
        <button class="habit-toggle ${done ? 'done' : ''}" type="button" data-toggle-habit="${escapeHtml(h.id)}" aria-label="${done ? 'Снять отметку' : 'Отметить выполнение'}" ${futureDay?'disabled':''}>${done ? '✓' : '+'}</button>
      </div>`;
        }).join('');
    }
    renderCalendar(habits);
}
function renderCalendar(habits) {
    const selected = new Date(`${state.selectedDate}T12:00:00`);
    const year = selected.getFullYear(), month = selected.getMonth();
    const firstDay = new Date(year, month, 1);
    const days = new Date(year, month + 1, 0).getDate();
    const offset = (firstDay.getDay() + 6) % 7;
    $('calendar-title').textContent = selected.toLocaleDateString('ru-RU', {month:'long',year:'numeric'});
    const labels = ['Пн','Вт','Ср','Чт','Пт','Сб','Вс'];
    let html = labels.map(x => `<div class="calendar-day head">${x}</div>`).join('');
    for (let i=0;i<offset;i++) html += '<div class="calendar-day" aria-hidden="true"></div>';
    for (let n=1;n<=days;n++) {
        const date = localDateString(new Date(year,month,n));
        const doneCount = habits.filter(h => Boolean(h.marks?.[date])).length;
        const isFuture = date > (state.data?.today || localDateString(new Date()));
        const classes = ['calendar-day',date===state.selectedDate?'selected':'',date===state.data?.today?'today':'',isFuture?'future':''].filter(Boolean).join(' ');
        html += `<button class="${classes}" type="button" data-calendar-date="${date}" ${isFuture?'disabled':''} aria-label="${n} число, выполнено привычек: ${doneCount}"><span>${n}</span>${doneCount?'<i class="dot"></i>':''}</button>`;
    }
    $('calendar-grid').innerHTML = html;
}
function renderNews() {
    const news = [...(state.data?.news || [])].sort((a,b) => Number(b.score || 0) - Number(a.score || 0)).slice(0,12);
    const unavailable = state.data?.unavailableSources || [];
    $('unavailable-sources').hidden = !unavailable.length;
    $('unavailable-sources').textContent = unavailable.length ? `Не удалось получить новости из источников: ${unavailable.join(', ')}` : '';
    if (!news.length) {
        $('news-list').innerHTML = '<p class="muted">Пока новостей нет. Попробуй заглянуть позже.</p>';
        return;
    }
    $('news-list').innerHTML = news.map(item => {
        const reasons = Array.isArray(item.reasons) ? item.reasons.join(' · ') : '';
        const liked = item.liked === true, disliked = item.liked === false;
        return `<article class="news-item">
      <div class="news-meta"><span>${escapeHtml(item.source || 'Источник')}</span><span class="tag">${escapeHtml(item.category || 'Без категории')}</span><span>score: ${escapeHtml(item.score ?? 0)}</span></div>
      <h3><a href="${escapeHtml(item.link || '#')}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title || 'Без заголовка')}</a></h3>
      ${reasons ? `<p class="news-reasons">${escapeHtml(reasons)}</p>` : ''}
      <div class="news-actions">
        <button class="feedback-button ${liked?'active':''}" type="button" data-feedback-link="${escapeHtml(item.link)}" data-liked="true" ${liked?'disabled':''}>♡ Интересно</button>
        <button class="feedback-button ${disliked?'active':''}" type="button" data-feedback-link="${escapeHtml(item.link)}" data-liked="false" ${disliked?'disabled':''}>Не интересно</button>
      </div>
    </article>`;
    }).join('');
}
function renderFortune() {
    const fortune = state.data?.fortune || {};
    const tarot = fortune.tarot;
    $('tarot-name').textContent = tarot?.card || 'Карта ещё не вытянута';
    $('tarot-meaning').textContent = tarot?.meaning || 'Посмотри, какой символ выпадет сегодня.';
    $('tarot-button').textContent = !tarot ? 'Вытянуть карту' : tarot.redrawn ? 'До завтра' : 'Перетянуть карту';
    $('tarot-button').disabled = Boolean(tarot?.redrawn);
    $('tarot-note').textContent = tarot?.redrawn ? 'Сегодня карта уже перетянута. Новая попытка будет доступна завтра.' : tarot ? 'Можно перетянуть карту ещё один раз сегодня.' : 'После первой карты будет доступна одна перетяжка.';
    const dice = (fortune.dice || []).slice(-10).reverse();
    $('dice-history').innerHTML = dice.length ? dice.map(r => `<li title="${escapeHtml(formatDate(r.date))} ${escapeHtml(r.at || '')}">${escapeHtml(r.value)}</li>`).join('') : '<li class="muted">Пока бросков нет</li>';
    if (fortune.horoscope) { $('horoscope').hidden = false; $('horoscope-text').textContent = fortune.horoscope; }
    else $('horoscope').hidden = true;
}

// Сохранение профиля
$('profile-form').addEventListener('submit', async (event) => {
    event.preventDefault(); showError('profile-error'); $('profile-status').textContent = 'Сохраняем…';
    const interests = $('profile-interests').value.split(',').map(x => x.trim()).filter(Boolean);
    try {
        await postJson('/profile', {name:$('profile-name').value, birthDate:$('profile-birth').value, interests});
        $('profile-status').textContent = 'Профиль сохранён';
        await loadState();
    } catch (error) { $('profile-status').textContent = ''; showError('profile-error', error.message); }
});

// Добавление привычки и переключение отметки
$('habit-form').addEventListener('submit', async (event) => {
    event.preventDefault(); showError('habits-error');
    const title = $('habit-title').value.trim();
    if (!title) return;
    try { await postJson('/habits', {title}); $('habit-title').value = ''; await loadState(); }
    catch (error) { showError('habits-error', error.message); }
});
$('habits-list').addEventListener('click', async (event) => {
    const button = event.target.closest('[data-toggle-habit]');
    if (!button) return;
    showError('habits-error');
    try {
        await postJson(`/habits/${encodeURIComponent(button.dataset.toggleHabit)}/toggle`, {date:state.selectedDate});
        await loadState();
    } catch (error) { showError('habits-error', error.message); }
});
$('habit-date').addEventListener('change', (event) => loadState(event.target.value || localDateString(new Date())));
$('calendar-grid').addEventListener('click', (event) => {
    const button = event.target.closest('[data-calendar-date]');
    if (button && !button.disabled) loadState(button.dataset.calendarDate);
});

// Фидбек принимает ссылку и Boolean liked; после ответа перечитываем персональную ленту.
$('news-list').addEventListener('click', async (event) => {
    const button = event.target.closest('[data-feedback-link]');
    if (!button || button.disabled) return;
    showError('news-error');
    try {
        await postJson('/news/feedback', {link:button.dataset.feedbackLink, liked:button.dataset.liked === 'true'});
        await loadState();
    } catch (error) { showError('news-error', error.message); }
});

$('tarot-button').addEventListener('click', async () => {
    showError('fortune-error'); $('tarot-button').disabled = true;
    try { await postJson('/fortune/tarot', {}); await loadState(); }
    catch (error) { showError('fortune-error', error.message); $('tarot-button').disabled = false; }
});
$('dice-button').addEventListener('click', async () => {
    showError('fortune-error'); $('dice-button').disabled = true;
    try {
        const result = await postJson('/fortune/dice', {});
        $('dice-face').textContent = ['⚀','⚁','⚂','⚃','⚄','⚅'][Number(result.value)-1] || String(result.value);
        await loadState();
    } catch (error) { showError('fortune-error', error.message); }
    finally { $('dice-button').disabled = false; }
});


$('habit-date').value = state.selectedDate;
loadState();
