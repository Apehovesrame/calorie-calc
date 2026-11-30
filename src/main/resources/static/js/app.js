(() => {
    const MEALS = [
        { type: 'BREAKFAST', title: 'Завтрак', pct: 30 },
        { type: 'LUNCH', title: 'Обед', pct: 40 },
        { type: 'DINNER', title: 'Ужин', pct: 20 },
        { type: 'SNACK', title: 'Перекус', pct: 10 }
    ];

    const state = {
        token: localStorage.getItem('caloriecalc_jwt') || '',
        authMode: 'login',
        user: null,
        categories: [],
        products: [],
        recipes: [],
        diary: [],
        waterLogs: [],
        activities: [],
        dailyNote: null,
        insights: null,
        measurements: [],
        notifications: null,
        historyItems: [],
        builderRows: [],
        builderKbjuMode: 'total',
        favoriteProductIds: JSON.parse(localStorage.getItem('caloriecalc_fav_products') || '[]'),
        recentProductIds: JSON.parse(localStorage.getItem('caloriecalc_recent_products') || '[]'),
        activeMealDetail: null,
        modalZIndex: 80,
        catalogOffRows: [],
        picker: {
            mealType: 'BREAKFAST',
            tab: 'products',
            selected: null,
            externalRows: [],
            externalLoading: false
        },
        ingPicker: {
            tab: 'recent',
            selected: null,
            externalRows: [],
            externalLoading: false
        },
        copyModal: {
            mode: 'COPY',
            sourceMeal: 'BREAKFAST',
            entryId: null,
            itemName: '',
            sourceDateIso: '',
            year: new Date().getFullYear(),
            month: new Date().getMonth(),
            selectedDates: new Set()
        },
        selectedMood: '',
        diarySettings: (() => {
            const defaults = {
                showSummary: true,
                showFiberBar: true,
                showInsightsBar: true,
                showWater: true,
                showActivityTracker: true,
                showDailyNote: true,
                showFastingTracker: true,
                showWeightQuick: true,
                visibleMeals: ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']
            };
            try {
                const raw = JSON.parse(localStorage.getItem('caloriecalc_diary_settings') || 'null');
                if (!raw || typeof raw !== 'object') return defaults;
                const meals = Array.isArray(raw.visibleMeals) && raw.visibleMeals.length > 0 ? raw.visibleMeals : defaults.visibleMeals;
                return {
                    showSummary: raw.showSummary !== false,
                    showFiberBar: raw.showFiberBar !== false,
                    showInsightsBar: raw.showInsightsBar !== false,
                    showWater: raw.showWater !== false,
                    showActivityTracker: raw.showActivityTracker !== false,
                    showDailyNote: raw.showDailyNote !== false,
                    showFastingTracker: raw.showFastingTracker !== false,
                    showWeightQuick: raw.showWeightQuick !== false,
                    visibleMeals: meals
                };
            } catch (_) {
                return defaults;
            }
        })(),
        fasting: { protocol: '16:8', fastingHours: 16, eatingHours: 8, active: false, startedAtEpochMs: null },
        diarySettingsPage: 'MAIN',
        firedNotifKeys: new Set()
    };

    const $ = (id) => document.getElementById(id);
    const localIsoFromDate = (d) => {
        const y = d.getFullYear();
        const m = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        return `${y}-${m}-${day}`;
    };
    const todayIso = () => localIsoFromDate(new Date());
    const shiftIsoDate = (iso, deltaDays) => {
        const [y, m, d] = (iso || todayIso()).split('-').map(Number);
        const dt = new Date(y, (m || 1) - 1, d || 1);
        dt.setDate(dt.getDate() + deltaDays);
        return localIsoFromDate(dt);
    };
    const daysAgoIso = (n) => shiftIsoDate(todayIso(), -n);
    const MONTHS_RU_GEN = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];
    function formatPrettyDiaryDate(iso) {
        const today = todayIso();
        const [y, m, d] = (iso || today).split('-').map(Number);
        const monthWord = MONTHS_RU_GEN[(m || 1) - 1] || '';
        const base = `${d} ${monthWord}`;
        if (iso === today) return `Сегодня, ${base}`;
        if (iso === shiftIsoDate(today, -1)) return `Вчера, ${base}`;
        if (iso === shiftIsoDate(today, 1)) return `Завтра, ${base}`;
        const curYear = new Date().getFullYear();
        return y !== curYear ? `${base} ${y}` : base;
    }

    function showToast(msg, isError = false) {
        const el = $('toastBanner');
        el.textContent = msg;
        el.classList.toggle('is-error', isError);
        el.classList.remove('hidden');
        clearTimeout(showToast._timer);
        showToast._timer = setTimeout(() => el.classList.add('hidden'), 5000);
    }

    async function apiFetch(url, options = {}) {
        const headers = Object.assign({}, options.headers || {});
        if (state.token && !url.startsWith('/api/auth/')) {
            headers['Authorization'] = `Bearer ${state.token}`;
        }
        if (options.body && !(options.body instanceof FormData) && !headers['Content-Type']) {
            headers['Content-Type'] = 'application/json';
        }
        const res = await fetch(url, Object.assign({}, options, { headers }));
        if (res.status === 204) return null;

        const contentType = res.headers.get('content-type') || '';
        if (!res.ok) {
            let message = `Ошибка HTTP ${res.status}`;
            try {
                const errJson = await res.json();
                if (errJson && errJson.message) message = errJson.message;
            } catch (_) { /* ignore non-JSON */ }
            if (res.status === 401 && !url.startsWith('/api/auth/')) {
                logout(false);
            }
            throw new Error(message);
        }
        return contentType.includes('application/json') ? res.json() : res;
    }

    function validateEmail(email) {
        return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
    }

    function validatePassword(pass) {
        return pass.length >= 6 && /[A-Za-zА-Яа-яЁё]/.test(pass) && /\d/.test(pass);
    }

    function setAuthMode(mode) {
        state.authMode = mode;
        $('tabLoginBtn').classList.toggle('active', mode === 'login');
        $('tabRegisterBtn').classList.toggle('active', mode === 'register');
        $('fullNameGroup').classList.toggle('hidden', mode === 'login');
        $('authSubmitBtn').textContent = mode === 'login' ? 'Войти в систему' : 'Зарегистрироваться';
        $('authErrorBox').classList.add('hidden');
    }

    async function handleAuthSubmit(e) {
        e.preventDefault();
        const email = $('authEmail').value.trim();
        const password = $('authPassword').value;
        const fullName = $('authFullName').value.trim();
        const errBox = $('authErrorBox');

        if (!validateEmail(email)) {
            errBox.textContent = 'Введите корректный адрес электронной почты (клиентская проверка)';
            errBox.classList.remove('hidden');
            return;
        }
        if (state.authMode === 'register') {
            if (fullName.length < 2) {
                errBox.textContent = 'Имя должно содержать не менее 2 символов';
                errBox.classList.remove('hidden');
                return;
            }
            if (!validatePassword(password)) {
                errBox.textContent = 'Пароль должен быть от 6 символов и содержать букву и цифру';
                errBox.classList.remove('hidden');
                return;
            }
        } else if (!password) {
            errBox.textContent = 'Введите пароль';
            errBox.classList.remove('hidden');
            return;
        }
        errBox.classList.add('hidden');

        try {
            const endpoint = state.authMode === 'login' ? '/api/auth/login' : '/api/auth/register';
            const payload = state.authMode === 'login'
                ? { email, password }
                : { email, password, fullName };
            const auth = await apiFetch(endpoint, { method: 'POST', body: JSON.stringify(payload) });
            state.token = auth.token;
            state.user = auth.user;
            localStorage.setItem('caloriecalc_jwt', auth.token);
            await enterApp();
            showToast(`Добро пожаловать, ${auth.user.fullName}!`);
        } catch (err) {
            errBox.textContent = err.message;
            errBox.classList.remove('hidden');
        }
    }

    function logout(notify = true) {
        state.token = '';
        state.user = null;
        localStorage.removeItem('caloriecalc_jwt');
        $('authSection').classList.remove('hidden');
        $('appSection').classList.add('hidden');
        $('userChip').classList.add('hidden');
        if (notify) showToast('Вы вышли из системы');
    }

    async function enterApp() {
        $('authSection').classList.add('hidden');
        $('appSection').classList.remove('hidden');
        $('userChip').classList.remove('hidden');
        $('userNameBadge').textContent = state.user.fullName;
        $('userRoleBadge').textContent = state.user.role;
        $('adminNavTab').classList.toggle('hidden', state.user.role !== 'ADMIN');

        if (!$('diaryDateInput').value) $('diaryDateInput').value = todayIso();
        if (!$('measDateInput').value) $('measDateInput').value = todayIso();
        if (!$('repToInput').value) $('repToInput').value = todayIso();
        if (!$('repFromInput').value) $('repFromInput').value = daysAgoIso(7);
        if (!$('emailDateInput').value) $('emailDateInput').value = todayIso();

        await refreshAllData();
    }

    async function refreshAllData() {
        const [profile, categories, products, recipes, measurements, notifications, fasting] = await Promise.all([
            apiFetch('/api/profile/me'),
            apiFetch('/api/categories'),
            apiFetch('/api/products'),
            apiFetch('/api/recipes'),
            apiFetch('/api/tracking/measurements'),
            apiFetch('/api/notifications/preferences').catch(() => null),
            apiFetch('/api/tracking/fasting').catch(() => null)
        ]);
        state.user = profile;
        state.categories = categories;
        state.products = products;
        state.recipes = recipes;
        state.measurements = measurements;
        state.notifications = notifications;
        if (fasting) state.fasting = fasting;

        $('userNameBadge').textContent = profile.fullName;
        $('userRoleBadge').textContent = profile.role;
        $('adminNavTab').classList.toggle('hidden', profile.role !== 'ADMIN');

        await Promise.all([refreshDayLogs(), refreshBmi(), refreshRecentHistory()]);
        renderFastingCard();
        renderCatalogSelectors();
        renderProductsTable();
        renderRecipes();
        renderProfileForm();
        renderMeasurements(true);
        renderNotificationsForm();
        renderBuilderRows();
        if (profile.role === 'ADMIN') {
            await refreshAdminUsers();
        }
    }

    async function refreshDayLogs() {
        const date = $('diaryDateInput').value || todayIso();
        $('diaryDatePretty').textContent = formatPrettyDiaryDate(date);
        const enc = encodeURIComponent(date);
        const [diary, waterLogs, activities, dailyNote, insights] = await Promise.all([
            apiFetch(`/api/diary?date=${enc}`),
            apiFetch(`/api/tracking/water?date=${enc}`),
            apiFetch(`/api/tracking/activities?date=${enc}`).catch(() => []),
            apiFetch(`/api/tracking/notes?date=${enc}`).catch(() => null),
            apiFetch(`/api/diary/insights?date=${enc}`).catch(() => null)
        ]);
        state.diary = diary;
        state.waterLogs = waterLogs;
        state.activities = Array.isArray(activities) ? activities : [];
        state.dailyNote = dailyNote;
        state.insights = insights;
        renderDiarySummaryAndMeals();
        renderWaterBalance();
        renderActivities();
        renderDailyNote();
        renderInsights();
    }

    async function refreshRecentHistory() {
        try {
            const summaries = await apiFetch(`/api/diary/summary?from=${daysAgoIso(14)}&to=${todayIso()}`);
            const dates = (summaries || []).filter((s) => s.entriesCount > 0).slice(0, 5).map((s) => s.dateIso);
            const dayLists = await Promise.all(dates.map((d) => apiFetch(`/api/diary?date=${encodeURIComponent(d)}`)));
            const seen = new Set();
            const items = [];
            dayLists.flat().forEach((e) => {
                const key = `${e.itemType}:${e.productId || ''}:${e.recipeId || ''}:${e.itemName}`;
                if (!seen.has(key)) {
                    seen.add(key);
                    items.push({
                        itemType: e.itemType,
                        productId: e.productId,
                        recipeId: e.recipeId,
                        itemName: e.itemName,
                        weightGrams: e.weightGrams,
                        calories: e.calories
                    });
                }
            });
            state.historyItems = items;
        } catch (_) {
            state.historyItems = [];
        }
    }

    function renderDiarySummaryAndMeals() {
        const u = state.user;
        const tot = state.diary.reduce((acc, e) => ({
            cal: acc.cal + e.calories,
            p: acc.p + e.protein,
            f: acc.f + e.fat,
            c: acc.c + e.carbs,
            fiber: acc.fiber + (e.fiber || 0)
        }), { cal: 0, p: 0, f: 0, c: 0, fiber: 0 });
        const burned = state.activities.reduce((s, a) => s + (a.caloriesBurned || 0), 0);
        const effectiveTarget = u.dailyCaloriesTarget + Math.round(burned);

        $('sumCaloriesValue').textContent = Math.round(tot.cal);
        $('sumCaloriesTarget').textContent = `/ ${effectiveTarget} ккал`;
        const burnedEl = $('sumCaloriesBurned');
        if (burned > 0) {
            burnedEl.textContent = `+${Math.round(burned)} спорт`;
            burnedEl.classList.remove('hidden');
        } else {
            burnedEl.classList.add('hidden');
        }
        const circ = 314;
        const calRatio = Math.min(1, tot.cal / Math.max(1, effectiveTarget));
        $('calorieRingArc').style.strokeDashoffset = String(circ * (1 - calRatio));

        const setBar = (barId, labelId, val, target) => {
            $(labelId).textContent = `${val.toFixed(1)} / ${target} г`;
            $(barId).style.width = `${Math.min(100, (val / Math.max(1, target)) * 100)}%`;
        };
        setBar('sumProteinBar', 'sumProteinLabel', tot.p, u.proteinTargetG);
        setBar('sumFatBar', 'sumFatLabel', tot.f, u.fatTargetG);
        setBar('sumCarbsBar', 'sumCarbsLabel', tot.c, u.carbsTargetG);
        setBar('sumFiberBar', 'sumFiberLabel', tot.fiber, 30);

        $('entriesCountBadge').textContent = `${state.diary.length} позиций за день`;
        $('diaryWeightQuickSub').textContent = `Сейчас: ${Number(u.weightKg || 0).toFixed(1)} кг • Цель: ${Number(u.targetWeightKg || 0).toFixed(1)} кг`;
        const visibleSet = new Set(state.diarySettings.visibleMeals || []);
        const filteredMeals = MEALS.filter((m) => visibleSet.has(m.type) || state.diary.some((e) => e.mealType === m.type));
        $('mealCardsGrid').innerHTML = filteredMeals.map((meal) => {
            const entries = state.diary.filter((e) => e.mealType === meal.type);
            const mealKcal = Math.round(entries.reduce((s, e) => s + e.calories, 0));
            const mealTarget = Math.round((u.dailyCaloriesTarget * meal.pct) / 100);
            const lastTime = entries.length > 0 ? entries[entries.length - 1].timeHhMm : null;
            const cardAttr = entries.length > 0
                ? `data-open-meal-detail="${meal.type}"`
                : `data-open-meal="${meal.type}"`;
            return `
                <div class="meal-card" ${cardAttr}>
                    <div class="meal-card__head">
                        <span class="meal-card__title">${meal.title}</span>
                        ${entries.length > 0
                            ? `<span class="meal-card__time" title="Позиций: ${entries.length}">${escapeHtml(lastTime || `${entries.length} поз.`)}</span>`
                            : `<button type="button" class="meal-card__plus" data-open-meal="${meal.type}" title="Добавить в ${meal.title}">+</button>`}
                    </div>
                    <div class="meal-card__bottom">
                        <span class="meal-card__kcal">${mealKcal}</span>
                        <span class="meal-card__sub">из ${mealTarget} ккал</span>
                    </div>
                </div>
            `;
        }).join('');
        if (!$('mealDetailModal').classList.contains('hidden') && state.activeMealDetail) {
            renderMealDetailModal();
        }
        applyDiaryVisibility();
    }

    function bringModalToFront(modalEl) {
        if (!modalEl) return;
        state.modalZIndex = Math.max(80, Number(state.modalZIndex) || 80) + 1;
        modalEl.style.zIndex = String(state.modalZIndex);
    }

    async function searchOpenFoodFactsByName(query) {
        const clean = (query || '').trim();
        if (clean.length < 2) {
            throw new Error('Введите минимум 2 символа для поиска в Open Food Facts');
        }
        const items = await apiFetch(`/api/products/external-search?query=${encodeURIComponent(clean)}`);
        return filterUnimportedOffItems(items);
    }

    function filterUnimportedOffItems(items) {
        const localBarcodes = new Set(
            state.products.map((p) => (p.barcode || '').trim()).filter(Boolean)
        );
        const localNames = new Set(
            state.products.map((p) => (p.name || '').trim().toLowerCase()).filter(Boolean)
        );
        return (Array.isArray(items) ? items : []).filter((ext) => {
            const code = (ext.barcode || '').trim();
            const name = (ext.name || '').trim().toLowerCase();
            if (code && localBarcodes.has(code)) return false;
            if (name && localNames.has(name)) return false;
            return true;
        });
    }

    async function importExternalProduct(ext) {
        const prod = await apiFetch('/api/products/import-barcode', {
            method: 'POST',
            body: JSON.stringify({
                barcode: ext.barcode || null,
                name: ext.name,
                categoryName: ext.categoryName || null,
                caloriesPer100g: Math.max(0, Math.min(950, Number(ext.caloriesPer100g) || 0)),
                proteinPer100g: Math.max(0, Math.min(100, Number(ext.proteinPer100g) || 0)),
                fatPer100g: Math.max(0, Math.min(100, Number(ext.fatPer100g) || 0)),
                carbsPer100g: Math.max(0, Math.min(100, Number(ext.carbsPer100g) || 0)),
                fiberPer100g: Math.max(0, Math.min(100, Number(ext.fiberPer100g) || 0)),
                defaultServingG: Math.max(1, Math.min(2000, Number(ext.defaultServingG) || 100))
            })
        });
        const idx = state.products.findIndex((p) => Number(p.id) === Number(prod.id));
        if (idx >= 0) state.products[idx] = prod;
        else state.products.unshift(prod);
        renderProductsTable();
        return prod;
    }

    function openMealDetail(mealType) {
        state.activeMealDetail = mealType;
        $('mealDetailMenu').classList.add('hidden');
        const modal = $('mealDetailModal');
        modal.classList.remove('hidden');
        bringModalToFront(modal);
        renderMealDetailModal();
    }

    function renderMealDetailModal() {
        const mealType = state.activeMealDetail || 'BREAKFAST';
        const mealObj = MEALS.find((m) => m.type === mealType) || MEALS[0];
        const entries = state.diary.filter((e) => e.mealType === mealType);
        const curDate = $('diaryDateInput').value || todayIso();
        const u = state.user;
        const mealTarget = Math.round(((u?.dailyCaloriesTarget || 2000) * mealObj.pct) / 100);
        const tot = entries.reduce((acc, e) => ({
            cal: acc.cal + e.calories,
            p: acc.p + e.protein,
            f: acc.f + e.fat,
            c: acc.c + e.carbs,
            fiber: acc.fiber + (e.fiber || 0),
            w: acc.w + (e.itemType === 'QUICK' ? 0 : (e.weightGrams || 0))
        }), { cal: 0, p: 0, f: 0, c: 0, fiber: 0, w: 0 });
        const pct = Math.min(100, (tot.cal / Math.max(1, mealTarget)) * 100);

        $('mealDetailTitle').textContent = mealObj.title;
        $('mealDetailDate').textContent = formatPrettyDiaryDate(curDate);

        const timePill = $('mealDetailTimePill');
        if (entries.length > 0 && entries[entries.length - 1].timeHhMm) {
            timePill.textContent = entries[entries.length - 1].timeHhMm;
            timePill.classList.remove('hidden');
        } else {
            timePill.classList.add('hidden');
        }

        $('mealDetailSummaryBox').innerHTML = `
            <div style="display:flex;justify-content:space-between;align-items:baseline;gap:8px;">
                <strong style="font-size:1.3rem;">${Math.round(tot.cal)} ккал</strong>
                <span class="small muted">из ${mealTarget} ккал</span>
            </div>
            <div class="progress"><div class="progress__fill progress--p" style="width:${pct}%"></div></div>
            <div class="builder-kbju-macros" style="margin-top:4px;">
                <div class="metric-tile"><div class="metric-tile__label">Белки</div><div class="metric-tile__value">${tot.p.toFixed(1)} г</div></div>
                <div class="metric-tile"><div class="metric-tile__label">Жиры</div><div class="metric-tile__value">${tot.f.toFixed(1)} г</div></div>
                <div class="metric-tile"><div class="metric-tile__label">Углеводы</div><div class="metric-tile__value">${tot.c.toFixed(1)} г</div></div>
            </div>
            <div class="small muted">Общий вес: ${Math.round(tot.w)} г${tot.fiber > 0 ? ` • Клетчатка: ${tot.fiber.toFixed(1)} г` : ''}</div>
        `;

        const listEl = $('mealDetailEntriesList');
        if (entries.length === 0) {
            listEl.innerHTML = '';
            return;
        }
        listEl.innerHTML = entries.map((e) => `
            <div class="item-row">
                <div style="min-width:0;flex:1;">
                    <div><strong>${escapeHtml(e.itemName)}</strong></div>
                    <div class="item-row__meta">${Math.round(e.calories)} ккал • ${e.itemType === 'QUICK' ? 'Быстрая запись' : `${Math.round(e.weightGrams)} г`} • Б ${e.protein} / Ж ${e.fat} / У ${e.carbs}</div>
                </div>
                <div class="kebab-menu-wrap">
                    <button type="button" class="btn btn--icon" data-entry-kebab="${e.id}" aria-label="Действия с записью">⋮</button>
                    <div class="kebab-menu hidden" id="entryMenu_${e.id}">
                        <button type="button" class="kebab-item" data-entry-copy="${e.id}">Скопировать</button>
                        <button type="button" class="kebab-item" data-entry-move="${e.id}">Перенести</button>
                        ${e.itemType !== 'QUICK' ? `<button type="button" class="kebab-item" data-edit-diary="${e.id}" data-weight="${e.weightGrams}">Изменить массу</button>` : ''}
                        <button type="button" class="kebab-item kebab-item--danger" data-del-diary="${e.id}">Удалить из списка</button>
                    </div>
                </div>
            </div>
        `).join('');
    }

    function openScoreDetailModal() {
        const ins = state.insights;
        const body = $('scoreDetailBody');
        if (!ins) {
            body.innerHTML = '<div class="muted small">Добавьте записи в дневник за дату, чтобы увидеть расчёт индекса дня.</div>';
        } else {
            const rows = [
                { label: 'Попадание в норму калорий (±10%)', val: ins.calorieScore, max: 40, cls: 'progress--p' },
                { label: 'Баланс БЖУ (по ±15% на каждый макрос)', val: ins.macroScore, max: 30, cls: 'progress--f' },
                { label: 'Водный баланс', val: ins.waterScore, max: 15, cls: 'progress--w' },
                { label: 'Клетчатка (цель 30 г/день)', val: ins.fiberScore, max: 15, cls: 'progress--fiber' }
            ];
            body.innerHTML = `
                <div class="pill-box">
                    <div style="font-size:1.4rem;font-weight:800;color:var(--primary);">${ins.score} / 100 — ${escapeHtml(ins.scoreLabel || '')}</div>
                    <div class="small muted" style="margin-top:4px;">Оценка показывает, насколько близко текущий рацион, вода и клетчатка за выбранный день подошли к вашим суточным нормам.</div>
                </div>
                ${rows.map((r) => `
                    <div class="score-breakdown-row">
                        <div class="score-breakdown-row__head">
                            <span>${r.label}</span>
                            <span>${r.val} / ${r.max}</span>
                        </div>
                        <div class="progress"><div class="progress__fill ${r.cls}" style="width:${Math.min(100, (r.val / r.max) * 100)}%"></div></div>
                    </div>
                `).join('')}
                <div class="small muted">Шкала: 85–100 Отлично • 65–84 Хорошо • 40–64 Удовлетворительно • 0–39 Нужно скорректировать.</div>
            `;
        }
        const modal = $('scoreDetailModal');
        modal.classList.remove('hidden');
        bringModalToFront(modal);
    }

    function renderInsights() {
        const ins = state.insights;
        if (!ins) {
            $('diaryStreakBadge').textContent = '🔥 Серия: 0 дн.';
            $('diaryScoreBadge').textContent = 'Индекс дня: — ⓘ';
            $('diaryActivitySummaryText').textContent = 'Активность: 0 ккал';
            $('diaryForecastText').textContent = 'Прогноз цели: недостаточно данных';
            return;
        }
        $('diaryStreakBadge').textContent = `🔥 Серия: ${ins.streakDays} дн.`;
        $('diaryScoreBadge').textContent = ins.score > 0 ? `Индекс дня: ${ins.score} / 100 (${ins.scoreLabel}) ⓘ` : 'Индекс дня: 0 / 100 ⓘ';
        $('diaryScoreBadge').title = `Калории: ${ins.calorieScore}/40 • БЖУ: ${ins.macroScore}/30 • Вода: ${ins.waterScore}/15 • Клетчатка: ${ins.fiberScore}/15 (нажмите для подробностей)`;
        const burned = Math.round(ins.burnedCalories || 0);
        const remaining = Math.round((state.user.dailyCaloriesTarget + burned) - (ins.consumedCalories || 0));
        $('diaryActivitySummaryText').textContent = `Активность: ${burned > 0 ? `−${burned}` : '0'} ккал • ${remaining >= 0 ? `Остаток: ${remaining} ккал` : `Перебор: ${-remaining} ккал`}`;
        $('diaryForecastText').textContent = ins.forecastSummary || 'Прогноз цели: —';
    }

    function renderActivities() {
        const burned = Math.round(state.activities.reduce((s, a) => s + (a.caloriesBurned || 0), 0));
        $('activityTotalBadge').textContent = `${burned} ккал сожжено`;
        const wrap = $('activityList');
        if (state.activities.length === 0) {
            wrap.innerHTML = '<div class="muted small">Тренировок за эту дату пока нет.</div>';
            return;
        }
        wrap.innerHTML = state.activities.map((a) => `
            <div class="item-row">
                <div>
                    <div><strong>${escapeHtml(a.title)}</strong> <span class="muted small">(${escapeHtml(a.activityTypeName)})</span></div>
                    <div class="item-row__meta">${a.timeHhMm} • ${a.durationMin} мин • −${Math.round(a.caloriesBurned)} ккал</div>
                </div>
                <button type="button" class="btn btn--danger btn--sm" data-del-act="${a.id}">×</button>
            </div>
        `).join('');
    }

    function renderDailyNote() {
        const n = state.dailyNote || { sleepHours: null, energyLevel: null, mood: '', noteText: '' };
        state.selectedMood = n.mood || '';
        const moodLabels = { GREAT: 'Отлично', GOOD: 'Хорошее', NEUTRAL: 'Обычное', TIRED: 'Устал', STRESSED: 'Стресс' };
        $('noteMoodBadge').textContent = state.selectedMood ? (moodLabels[state.selectedMood] || state.selectedMood) : 'За дату';
        document.querySelectorAll('#noteMoodChips .mood-chip').forEach((btn) => {
            btn.classList.toggle('active', btn.getAttribute('data-mood') === state.selectedMood);
        });
        $('noteSleepInput').value = n.sleepHours != null ? n.sleepHours : '';
        $('noteEnergySelect').value = n.energyLevel != null ? String(n.energyLevel) : '';
        $('noteTextInput').value = n.noteText || '';
    }

    function currentWaterTotalMl() {
        return state.waterLogs.reduce((s, w) => s + w.amountMl, 0);
    }

    function renderWaterBalance() {
        const total = currentWaterTotalMl();
        const target = state.user.waterTargetMl || 2250;
        $('waterSummaryLabel').textContent = `${total} / ${target} мл`;
        $('waterLitersValue').textContent = (total / 1000).toFixed(2);
        $('waterBar').style.width = `${Math.min(100, (total / Math.max(1, target)) * 100)}%`;
        $('subWaterBtn').disabled = total <= 0;
    }

    function showPickerBrowseView() {
        $('pickerBrowseView').classList.remove('hidden');
        $('pickerFoodDetailView').classList.add('hidden');
        state.picker.selected = null;
    }

    function openMealPicker(mealType) {
        const mealObj = MEALS.find((m) => m.type === mealType) || MEALS[0];
        state.picker.mealType = mealObj.type;
        state.picker.selected = null;
        state.picker.externalRows = [];
        state.picker.externalLoading = false;
        $('pickerModalTitle').textContent = `Добавить в «${mealObj.title}»`;
        $('pickerSearchInput').value = '';
        showPickerBrowseView();
        const modal = $('foodPickerModal');
        modal.classList.remove('hidden');
        bringModalToFront(modal);
        renderPickerItems();
    }

    function resolvePickerDetailModel(itemType, id, weightOverride = null, historyFallback = null, fromExternal = false) {
        if (itemType === 'PRODUCT') {
            const p = state.products.find((x) => Number(x.id) === Number(id));
            if (p) {
                const favSet = new Set((state.favoriteProductIds || []).map(Number));
                return {
                    itemType: 'PRODUCT',
                    id: p.id,
                    name: p.name,
                    subtitle: p.categoryName || 'Продукт',
                    caloriesPer100g: Number(p.caloriesPer100g) || 0,
                    proteinPer100g: Number(p.proteinPer100g) || 0,
                    fatPer100g: Number(p.fatPer100g) || 0,
                    carbsPer100g: Number(p.carbsPer100g) || 0,
                    fiberPer100g: Number(p.fiberPer100g) || 0,
                    defaultWeight: weightOverride || p.defaultServingG || 100,
                    servingHintG: p.defaultServingG || 100,
                    barcode: p.barcode || null,
                    isVerified: !fromExternal && p.isVerified !== false,
                    isFavorite: favSet.has(Number(p.id))
                };
            }
        } else if (itemType === 'RECIPE') {
            const r = state.recipes.find((x) => Number(x.id) === Number(id));
            if (r) {
                const totalW = Math.max(1, Number(r.totalWeightG) || 100);
                const scale = 100 / totalW;
                const servingW = Math.max(30, Math.round(totalW / Math.max(1, r.servingsCount || 1)));
                return {
                    itemType: 'RECIPE',
                    id: r.id,
                    name: r.name,
                    subtitle: `${r.categoryName || 'Рецепт'} • блюдо ${Math.round(totalW)} г`,
                    caloriesPer100g: Math.round((r.totalCalories * scale) * 10) / 10,
                    proteinPer100g: Math.round((r.totalProtein * scale) * 10) / 10,
                    fatPer100g: Math.round((r.totalFat * scale) * 10) / 10,
                    carbsPer100g: Math.round((r.totalCarbs * scale) * 10) / 10,
                    fiberPer100g: Math.round(((r.totalFiber || 0) * scale) * 10) / 10,
                    defaultWeight: weightOverride || servingW,
                    servingHintG: servingW,
                    barcode: null,
                    isVerified: !!r.isSystem,
                    isFavorite: !!r.isFavorite
                };
            }
        }
        if (historyFallback) {
            const w = Math.max(1, Number(historyFallback.weightGrams) || 100);
            const scale = 100 / w;
            return {
                itemType,
                id,
                name: historyFallback.name,
                subtitle: 'Из недавней истории',
                caloriesPer100g: Math.round((Number(historyFallback.calories || 0) * scale) * 10) / 10,
                proteinPer100g: Math.round((Number(historyFallback.protein || 0) * scale) * 10) / 10,
                fatPer100g: Math.round((Number(historyFallback.fat || 0) * scale) * 10) / 10,
                carbsPer100g: Math.round((Number(historyFallback.carbs || 0) * scale) * 10) / 10,
                fiberPer100g: Math.round((Number(historyFallback.fiber || 0) * scale) * 10) / 10,
                defaultWeight: w,
                servingHintG: Math.round(w),
                barcode: null,
                isVerified: false,
                isFavorite: false
            };
        }
        return null;
    }

    function openPickerFoodDetail(detail) {
        if (!detail) return;
        state.picker.selected = detail;
        $('pickerDetailHeaderTitle').textContent = detail.itemType === 'RECIPE' ? 'Блюдо / Рецепт' : 'Продукт';
        $('pickerDetailName').textContent = detail.name;
        $('pickerDetailSubtitle').textContent = detail.subtitle || '';
        $('detailTargetMealSelect').value = state.picker.mealType || 'BREAKFAST';
        $('pickerWeightInput').value = String(Math.max(1, Math.round(detail.defaultWeight || 100)));

        const badgeParts = [];
        if (detail.itemType === 'RECIPE') {
            badgeParts.push('<span class="pill">✓ Домашний / системный рецепт</span>');
        } else if (detail.isVerified) {
            badgeParts.push('<span class="pill">✓ Мы проверили этот продукт</span>');
        } else {
            badgeParts.push('<span class="pill">Open Food Facts</span>');
        }
        if (detail.barcode) {
            badgeParts.push(`<span class="pill">Штрихкод: ${escapeHtml(detail.barcode)}</span>`);
        }
        $('pickerDetailBadgeRow').innerHTML = `<div class="row-wrap">${badgeParts.join('')}</div>`;

        const presets = [...new Set([50, 100, Math.round(detail.servingHintG || 150), 200])]
            .filter((g) => g >= 10 && g <= 1000)
            .sort((a, b) => a - b);
        $('detailPortionPresets').innerHTML = presets.map((g) => {
            const lbl = g === Math.round(detail.servingHintG) ? `Порция ${g} г` : `${g} г`;
            return `<button type="button" class="mood-chip" data-detail-preset="${g}">${lbl}</button>`;
        }).join('');

        syncPickerDetailFavoriteIcon();
        updatePickerFoodDetailMacros();
        $('pickerBrowseView').classList.add('hidden');
        $('pickerFoodDetailView').classList.remove('hidden');
    }

    function syncPickerDetailFavoriteIcon() {
        const d = state.picker.selected;
        const favBtn = $('pickerDetailFavBtn');
        if (!d || !favBtn) return;
        let isFav = false;
        if (d.itemType === 'PRODUCT') {
            isFav = (state.favoriteProductIds || []).map(Number).includes(Number(d.id));
        } else if (d.itemType === 'RECIPE') {
            const rec = state.recipes.find((r) => Number(r.id) === Number(d.id));
            isFav = !!rec?.isFavorite;
        }
        favBtn.textContent = isFav ? '★' : '☆';
        favBtn.classList.toggle('is-fav', isFav);
    }

    function updatePickerFoodDetailMacros() {
        const d = state.picker.selected;
        if (!d) return;
        const w = Math.max(0, Number(($('pickerWeightInput').value || '').replace(',', '.')) || 0);
        const factor = w / 100;
        const kcal = Math.round(d.caloriesPer100g * factor);
        const p = (d.proteinPer100g * factor).toFixed(1);
        const f = (d.fatPer100g * factor).toFixed(1);
        const c = (d.carbsPer100g * factor).toFixed(1);
        const fib = (d.fiberPer100g * factor).toFixed(1);

        $('pickerDetailCalories').textContent = `${kcal} Ккал`;
        $('pickerDetailProt').textContent = `${p} г`;
        $('pickerDetailFat').textContent = `${f} г`;
        $('pickerDetailCarb').textContent = `${c} г`;

        document.querySelectorAll('#detailPortionPresets [data-detail-preset]').forEach((btn) => {
            btn.classList.toggle('active', Number(btn.getAttribute('data-detail-preset')) === Math.round(w));
        });

        const rows = [
            { label: 'Калорийность', val: `${kcal} ккал`, per100: `${Math.round(d.caloriesPer100g)} ккал` },
            { label: 'Белки', val: `${p} г`, per100: `${Number(d.proteinPer100g).toFixed(1)} г` },
            { label: 'Жиры', val: `${f} г`, per100: `${Number(d.fatPer100g).toFixed(1)} г` },
            { label: 'Углеводы', val: `${c} г`, per100: `${Number(d.carbsPer100g).toFixed(1)} г` },
            { label: 'Клетчатка', val: `${fib} г`, per100: `${Number(d.fiberPer100g).toFixed(1)} г` }
        ];
        $('pickerDetailBreakdown').innerHTML = rows.map((r) => `
            <div class="food-detail-row">
                <span>${r.label}</span>
                <div class="food-detail-row__vals">
                    <span>${r.val}</span>
                    <span class="small muted">(${r.per100} / 100 г)</span>
                </div>
            </div>
        `).join('');
    }

    function renderPickerItems() {
        const q = ($('pickerSearchInput').value || '').trim().toLowerCase();
        const tab = state.picker.tab;
        document.querySelectorAll('#pickerTabBar .nav-tab').forEach((btn) => {
            btn.classList.toggle('active', btn.getAttribute('data-picker-tab') === tab);
        });
        const isQuick = tab === 'quick';
        $('pickerCatalogWrap').classList.toggle('hidden', isQuick);
        $('pickerQuickCalForm').classList.toggle('hidden', !isQuick);
        if (isQuick) return;

        let rows = [];
        if (tab === 'products') {
            rows = state.products
                .filter((p) => !q || p.name.toLowerCase().includes(q) || (p.barcode && p.barcode.toLowerCase().includes(q)))
                .map((p) => ({
                    itemType: 'PRODUCT',
                    id: p.id,
                    name: p.name,
                    meta: `${p.categoryName || ''} • ${p.caloriesPer100g} ккал/100 г${p.barcode ? ` • штрихкод ${p.barcode}` : ''}`,
                    defaultWeight: p.defaultServingG || 100
                }));
        } else if (tab === 'recipes') {
            rows = state.recipes
                .filter((r) => !q || r.name.toLowerCase().includes(q))
                .map((r) => ({
                    itemType: 'RECIPE',
                    id: r.id,
                    name: r.name,
                    meta: `${r.categoryName || ''} • ${r.caloriesPer100g} ккал/100 г (${r.totalWeightG} г)`,
                    defaultWeight: Math.min(500, Math.max(50, Math.round(r.totalWeightG || 200)))
                }));
        } else if (tab === 'favorites') {
            const favSet = new Set((state.favoriteProductIds || []).map(Number));
            const favProducts = state.products
                .filter((p) => favSet.has(Number(p.id)) && (!q || p.name.toLowerCase().includes(q)))
                .map((p) => ({
                    itemType: 'PRODUCT',
                    id: p.id,
                    name: `★ ${p.name}`,
                    meta: `${p.categoryName || ''} • ${p.caloriesPer100g} ккал/100 г`,
                    defaultWeight: p.defaultServingG || 100
                }));
            const favRecipes = state.recipes
                .filter((r) => r.isFavorite && (!q || r.name.toLowerCase().includes(q)))
                .map((r) => ({
                    itemType: 'RECIPE',
                    id: r.id,
                    name: `★ ${r.name}`,
                    meta: `${r.caloriesPer100g} ккал/100 г • ${r.totalWeightG} г`,
                    defaultWeight: Math.min(500, Math.max(50, Math.round(r.totalWeightG || 200)))
                }));
            rows = [...favProducts, ...favRecipes];
        } else if (tab === 'history') {
            rows = state.historyItems
                .filter((h) => !q || h.itemName.toLowerCase().includes(q))
                .map((h) => ({
                    itemType: h.itemType,
                    id: h.itemType === 'PRODUCT' ? h.productId : h.recipeId,
                    name: h.itemName,
                    meta: `Недавнее • ${h.weightGrams} г • ${h.calories} ккал`,
                    defaultWeight: h.weightGrams || 150,
                    historyEntry: h
                }))
                .filter((r) => r.id != null);
        }

        const listEl = $('pickerItemsList');
        const extRows = tab === 'products' ? (state.picker.externalRows || []) : [];
        const extLoading = tab === 'products' && !!state.picker.externalLoading;
        if (rows.length === 0 && extRows.length === 0) {
            if (extLoading) {
                listEl.innerHTML = `<div class="muted small">Ищем «${escapeHtml(q)}» в онлайн-базе Open Food Facts...</div>`;
            } else {
                listEl.innerHTML = tab === 'products' && q.length >= 2
                    ? `<div class="muted small">В локальном справочнике совпадений нет. Нажмите <strong>«Онлайн»</strong> для поиска брендов по «${escapeHtml(q)}».</div>`
                    : `<div class="muted small">Ничего не найдено в разделе.</div>`;
            }
            listEl._currentRows = [];
            listEl._extRows = [];
            return;
        }
        const localHtml = rows.map((r, idx) => {
            const isSel = state.picker.selected && state.picker.selected.itemType === r.itemType && state.picker.selected.id === r.id;
            return `
                <button type="button" class="picker-item ${isSel ? 'selected' : ''}" data-pick-idx="${idx}">
                    <div>
                        <div><strong>${escapeHtml(r.name)}</strong></div>
                        <div class="small muted">${escapeHtml(r.meta)}</div>
                    </div>
                    <span class="pill">+ Выбрать</span>
                </button>
            `;
        }).join('');
        const offHtml = extRows.map((ext, idx) => `
            <button type="button" class="picker-item picker-item--off" data-pick-off-idx="${idx}">
                <div>
                    <div><strong>${escapeHtml(ext.name)}</strong></div>
                    <div class="small muted">Open Food Facts • ${ext.caloriesPer100g} ккал/100 г • Б ${ext.proteinPer100g} / Ж ${ext.fatPer100g} / У ${ext.carbsPer100g}${ext.barcode ? ` • ${escapeHtml(ext.barcode)}` : ''}</div>
                </div>
                <span class="pill">+ Импорт</span>
            </button>
        `).join('');
        const loadingFooter = extLoading
            ? '<div class="small muted" style="padding:6px 4px">Загружаем бренды и варианты из Open Food Facts...</div>'
            : '';
        listEl.innerHTML = localHtml + offHtml + loadingFooter;
        listEl._currentRows = rows;
        listEl._extRows = extRows;
    }

    function getMergedLatestMeasurements() {
        const merged = {
            weightKg: state.measurements[0]?.weightKg ?? state.user?.weightKg ?? null,
            shouldersCm: null,
            chestCm: null,
            armsCm: null,
            waistCm: null,
            abdomenCm: null,
            hipsCm: null,
            thighCm: null
        };
        for (const m of state.measurements) {
            if (merged.shouldersCm == null && m.shouldersCm != null) merged.shouldersCm = m.shouldersCm;
            if (merged.chestCm == null && m.chestCm != null) merged.chestCm = m.chestCm;
            if (merged.armsCm == null && m.armsCm != null) merged.armsCm = m.armsCm;
            if (merged.waistCm == null && m.waistCm != null) merged.waistCm = m.waistCm;
            if (merged.abdomenCm == null && m.abdomenCm != null) merged.abdomenCm = m.abdomenCm;
            if (merged.hipsCm == null && m.hipsCm != null) merged.hipsCm = m.hipsCm;
            if (merged.thighCm == null && m.thighCm != null) merged.thighCm = m.thighCm;
        }
        return merged;
    }

    function renderMeasurements(prefillInputs = false) {
        const latest = state.measurements[0] || null;
        const merged = getMergedLatestMeasurements();
        $('measLastDateBadge').textContent = latest ? `Последний: ${latest.dateIso}` : 'Нет замеров';

        if (prefillInputs) {
            const setInput = (id, v) => { $(id).value = v != null ? String(v) : ''; };
            setInput('measWeightInput', merged.weightKg);
            setInput('measShouldersInput', merged.shouldersCm);
            setInput('measChestInput', merged.chestCm);
            setInput('measArmsInput', merged.armsCm);
            setInput('measWaistInput', merged.waistCm);
            setInput('measAbdomenInput', merged.abdomenCm);
            setInput('measHipsInput', merged.hipsCm);
            setInput('measThighInput', merged.thighCm);
        }

        const fields = [
            { label: 'Вес', val: merged.weightKg, unit: 'кг' },
            { label: 'Плечи', val: merged.shouldersCm, unit: 'см' },
            { label: 'Грудь', val: merged.chestCm, unit: 'см' },
            { label: 'Руки', val: merged.armsCm, unit: 'см' },
            { label: 'Талия', val: merged.waistCm, unit: 'см' },
            { label: 'Живот', val: merged.abdomenCm, unit: 'см' },
            { label: 'Бёдра', val: merged.hipsCm, unit: 'см' },
            { label: 'Ноги', val: merged.thighCm, unit: 'см' }
        ];
        $('latestMetricsGrid').innerHTML = fields.map((f) => `
            <div class="metric-tile">
                <div class="metric-tile__label">${f.label}</div>
                <div class="metric-tile__value">${f.val != null ? `${f.val} ${f.unit}` : '—'}</div>
            </div>
        `).join('');

        const list = $('measurementsList');
        if (state.measurements.length === 0) {
            list.innerHTML = '<div class="muted small">Замеров пока нет. Заполните форму справа, чтобы отслеживать динамику веса и обхватов.</div>';
            return;
        }
        list.innerHTML = state.measurements.map((m) => {
            const parts = [
                m.shouldersCm != null ? `Плечи ${m.shouldersCm}` : null,
                m.chestCm != null ? `Грудь ${m.chestCm}` : null,
                m.armsCm != null ? `Руки ${m.armsCm}` : null,
                m.waistCm != null ? `Талия ${m.waistCm}` : null,
                m.abdomenCm != null ? `Живот ${m.abdomenCm}` : null,
                m.hipsCm != null ? `Бёдра ${m.hipsCm}` : null,
                m.thighCm != null ? `Ноги ${m.thighCm}` : null
            ].filter(Boolean).join(' • ');
            return `
                <div class="item-row">
                    <div>
                        <div><strong>${m.dateIso} • Вес: ${m.weightKg} кг</strong></div>
                        ${parts ? `<div class="item-row__meta">${parts} (см)</div>` : '<div class="item-row__meta">Только вес</div>'}
                    </div>
                    <button type="button" class="btn btn--danger btn--sm" data-del-meas="${m.id}">Удалить</button>
                </div>
            `;
        }).join('');
    }

    function renderNotificationsForm() {
        const n = state.notifications || {
            breakfastEnabled: true, breakfastTime: '08:00',
            snackEnabled: false, snackTime: '10:00',
            lunchEnabled: true, lunchTime: '12:00',
            dinnerEnabled: true, dinnerTime: '18:00',
            waterEnabled: true, waterTimes: ['12:00'],
            activityEnabled: false, activityTime: '19:00',
            weighInEnabled: true, weighInDayOfWeek: 1, weighInTime: '07:30',
            emailDigestEnabled: true
        };
        $('notifBreakfastEn').checked = !!n.breakfastEnabled;
        $('notifBreakfastTime').value = n.breakfastTime || '08:00';
        $('notifSnackEn').checked = !!n.snackEnabled;
        $('notifSnackTime').value = n.snackTime || '10:00';
        $('notifLunchEn').checked = !!n.lunchEnabled;
        $('notifLunchTime').value = n.lunchTime || '12:00';
        $('notifDinnerEn').checked = !!n.dinnerEnabled;
        $('notifDinnerTime').value = n.dinnerTime || '18:00';
        $('notifWaterEn').checked = !!n.waterEnabled;
        state._notifWaterTimes = Array.isArray(n.waterTimes) && n.waterTimes.length > 0 ? [...n.waterTimes] : ['12:00'];
        renderNotifWaterTimes();
        $('notifActivityEn').checked = !!n.activityEnabled;
        $('notifActivityTime').value = n.activityTime || '19:00';
        $('notifWeighEn').checked = !!n.weighInEnabled;
        $('notifWeighDay').value = String(n.weighInDayOfWeek || 1);
        $('notifWeighTime').value = n.weighInTime || '07:30';
        $('notifEmailEn').checked = !!n.emailDigestEnabled;
    }

    function renderNotifWaterTimes() {
        const list = state._notifWaterTimes || ['12:00'];
        $('notifWaterTimesList').innerHTML = list.map((t, idx) => `
            <div class="notif-row" style="padding: 4px 0; border-bottom: none;">
                <span class="small muted">Напоминание #${idx + 1}</span>
                <div class="notif-row__right">
                    <input type="time" class="notif-time-input" data-water-time-idx="${idx}" value="${escapeHtml(t)}">
                    ${list.length > 1 ? `<button type="button" class="btn btn--danger btn--sm" data-del-water-time="${idx}">×</button>` : ''}
                </div>
            </div>
        `).join('');
    }

    function collectNotificationPayload() {
        const waterTimes = (state._notifWaterTimes || ['12:00'])
            .map((t) => (t || '').trim())
            .filter((t) => /^([01]\d|2[0-3]):[0-5]\d$/.test(t));
        return {
            breakfastEnabled: $('notifBreakfastEn').checked,
            breakfastTime: $('notifBreakfastTime').value || '08:00',
            snackEnabled: $('notifSnackEn').checked,
            snackTime: $('notifSnackTime').value || '10:00',
            lunchEnabled: $('notifLunchEn').checked,
            lunchTime: $('notifLunchTime').value || '12:00',
            dinnerEnabled: $('notifDinnerEn').checked,
            dinnerTime: $('notifDinnerTime').value || '18:00',
            waterEnabled: $('notifWaterEn').checked,
            waterTimes: waterTimes.length > 0 ? [...new Set(waterTimes)] : ['12:00'],
            activityEnabled: $('notifActivityEn').checked,
            activityTime: $('notifActivityTime').value || '19:00',
            weighInEnabled: $('notifWeighEn').checked,
            weighInDayOfWeek: Number($('notifWeighDay').value) || 1,
            weighInTime: $('notifWeighTime').value || '07:30',
            emailDigestEnabled: $('notifEmailEn').checked
        };
    }

    function notifyUser(title, body) {
        if ('Notification' in window && Notification.permission === 'granted') {
            try { new Notification(title, { body }); } catch (_) {}
        }
        showToast(`${title}: ${body}`);
    }

    const GOAL_OPTIONS = [
        { value: 'LOSE_WEIGHT', label: 'Похудеть', desc: 'Умеренный дефицит −15% для безопасного снижения веса' },
        { value: 'MAINTAIN', label: 'Поддерживать форму', desc: 'Баланс калорий для сохранения текущего веса' },
        { value: 'GAIN_MUSCLE', label: 'Набрать мышечную массу', desc: 'Профицит +15% с повышенным акцентом на белок' }
    ];

    const THEME_OPTIONS = [
        { value: 'system', label: 'Системная' },
        { value: 'light', label: 'Светлая' },
        { value: 'dark', label: 'Тёмная' }
    ];

    function formatMealsCountLabel(n) {
        if (n === 1) return '1 приём';
        if (n >= 2 && n <= 4) return `${n} приёма`;
        return `${n} приёмов`;
    }

    function saveDiarySettings() {
        localStorage.setItem('caloriecalc_diary_settings', JSON.stringify(state.diarySettings));
    }

    function applyDiaryVisibility() {
        const s = state.diarySettings;
        $('diarySummaryCard').classList.toggle('hidden', !s.showSummary);
        $('sumFiberRow').classList.toggle('hidden', !s.showFiberBar);
        $('diaryInsightsBar').classList.toggle('hidden', !s.showInsightsBar);
        $('diaryStreakBadge').classList.toggle('hidden', !s.showInsightsBar);
        $('diaryScoreBadge').classList.toggle('hidden', !s.showInsightsBar);
        $('diaryWaterCard').classList.toggle('hidden', !s.showWater);
        $('diaryTopGrid').classList.toggle('hidden', !s.showSummary && !s.showWater);
        $('diaryTopGrid').style.gridTemplateColumns = (s.showSummary && s.showWater) ? '' : '1fr';
        $('diaryActivityCard').classList.toggle('hidden', !s.showActivityTracker);
        $('diaryNoteCard').classList.toggle('hidden', !s.showDailyNote);
        $('diaryTrackersGrid').classList.toggle('hidden', !s.showActivityTracker && !s.showDailyNote);
        $('diaryTrackersGrid').style.gridTemplateColumns = (s.showActivityTracker && s.showDailyNote) ? '' : '1fr';
        $('diaryFastingCard').classList.toggle('hidden', !s.showFastingTracker);
        $('diaryWeightQuickCard').classList.toggle('hidden', !s.showWeightQuick);
    }

    function formatDurationHms(ms) {
        const totalSec = Math.max(0, Math.floor(ms / 1000));
        const h = String(Math.floor(totalSec / 3600)).padStart(2, '0');
        const m = String(Math.floor((totalSec % 3600) / 60)).padStart(2, '0');
        const s = String(totalSec % 60).padStart(2, '0');
        return `${h}:${m}:${s}`;
    }

    function renderFastingCard() {
        const f = state.fasting || { protocol: '16:8', fastingHours: 16, eatingHours: 8, active: false, startedAtEpochMs: null };
        document.querySelectorAll('#fastingProtocolsBar [data-fast-proto]').forEach((btn) => {
            btn.classList.toggle('active', btn.getAttribute('data-fast-proto') === f.protocol);
        });
        const badge = $('fastingStatusBadge');
        const arc = $('fastingRingArc');
        const elapsedEl = $('fastingElapsedLabel');
        const subEl = $('fastingSubLabel');
        const windowEndEl = $('fastingWindowEndText');
        const btn = $('toggleFastingBtn');
        const circ = 314;

        if (!f.active || !f.startedAtEpochMs) {
            badge.textContent = 'Не запущен';
            elapsedEl.textContent = `00:00:00`;
            subEl.textContent = `${f.protocol} • ${f.fastingHours} ч`;
            arc.style.strokeDashoffset = String(circ);
            windowEndEl.textContent = `Протокол ${f.protocol}: ${f.fastingHours} ч голодания и ${f.eatingHours} ч пищевого окна.`;
            btn.textContent = 'Начать голодание';
            return;
        }

        const nowMs = Date.now();
        const totalFastMs = f.fastingHours * 3600 * 1000;
        const cycleEndMs = f.startedAtEpochMs + totalFastMs;
        const elapsedMs = Math.max(0, nowMs - f.startedAtEpochMs);
        const remainingMs = Math.max(0, cycleEndMs - nowMs);
        const pct = Math.min(100, Math.round((elapsedMs / Math.max(1, totalFastMs)) * 100));
        const endDate = new Date(cycleEndMs);
        const endTimeStr = `${String(endDate.getHours()).padStart(2, '0')}:${String(endDate.getMinutes()).padStart(2, '0')}`;
        const endDayLabel = localIsoFromDate(endDate) === todayIso() ? 'сегодня' : formatPrettyDiaryDate(localIsoFromDate(endDate));

        if (remainingMs > 0) {
            badge.textContent = 'Идёт голодание';
            elapsedEl.textContent = formatDurationHms(elapsedMs);
            subEl.textContent = `${pct}% • ост. ${formatDurationHms(remainingMs)}`;
            windowEndEl.textContent = `Начало пищевого окна (${f.protocol}): ${endDayLabel} в ${endTimeStr}`;
        } else {
            const eatEndMs = cycleEndMs + f.eatingHours * 3600 * 1000;
            const eatEndDt = new Date(eatEndMs);
            const eatEndTime = `${String(eatEndDt.getHours()).padStart(2, '0')}:${String(eatEndDt.getMinutes()).padStart(2, '0')}`;
            badge.textContent = 'Пищевое окно открыто';
            elapsedEl.textContent = formatDurationHms(elapsedMs);
            subEl.textContent = 'Цель достигнута ✓';
            windowEndEl.textContent = `Окончание пищевого окна (${f.eatingHours} ч): в ${eatEndTime}`;
        }
        arc.style.strokeDashoffset = String(circ * (1 - pct / 100));
        btn.textContent = 'Завершить голодание';
    }

    function switchAppTab(tabName) {
        document.querySelectorAll('#mainNav .nav-tab').forEach((t) => {
            t.classList.toggle('active', t.getAttribute('data-tab') === tabName);
        });
        document.querySelectorAll('.tab-panel').forEach((p) => {
            p.classList.toggle('hidden', p.id !== `tab-${tabName}`);
        });
    }

    function renderDiarySettingsModal() {
        const page = state.diarySettingsPage || 'MAIN';
        const s = state.diarySettings;
        const themeMode = localStorage.getItem('caloriecalc_theme_mode') || 'system';
        const themeLabel = (THEME_OPTIONS.find((t) => t.value === themeMode) || THEME_OPTIONS[0]).label;
        const goalCode = state.user?.goal || 'MAINTAIN';
        const goalLabel = (GOAL_OPTIONS.find((g) => g.value === goalCode) || GOAL_OPTIONS[1]).label;
        const mealsLabel = formatMealsCountLabel((s.visibleMeals || []).length);

        const titles = {
            MAIN: 'Настройки дневника',
            DASHBOARD: 'Дашборд',
            TRACKERS: 'Трекеры',
            MEALS: 'Приёмы пищи',
            GOAL: 'Изменить цель',
            THEME: 'Тема оформления'
        };
        $('diarySettingsTitle').textContent = titles[page] || titles.MAIN;
        $('diarySettingsBackBtn').classList.toggle('hidden', page === 'MAIN');

        const icons = {
            pie: `<svg class="settings-row__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21.21 15.89A10 10 0 1 1 8 2.83"/><path d="M22 12A10 10 0 0 0 12 2v10z"/></svg>`,
            checkCircle: `<svg class="settings-row__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg>`,
            meal: `<svg class="settings-row__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2"/><path d="M7 2v20"/><path d="M21 15V2v0a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7"/></svg>`,
            target: `<svg class="settings-row__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1.5" fill="currentColor"/></svg>`,
            moon: `<svg class="settings-row__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>`
        };

        const body = $('diarySettingsBody');
        if (page === 'MAIN') {
            body.innerHTML = `
                <div class="settings-group-title">Главный экран</div>
                <button type="button" class="settings-row-btn" data-settings-page="DASHBOARD">
                    <span class="settings-row__left">${icons.pie}<span>Дашборд</span></span>
                    <span class="settings-row__right">${s.showSummary ? '' : 'Скрыт'} <span>›</span></span>
                </button>
                <button type="button" class="settings-row-btn" data-settings-page="TRACKERS">
                    <span class="settings-row__left">${icons.checkCircle}<span>Трекеры</span></span>
                    <span class="settings-row__right"><span>›</span></span>
                </button>

                <div class="settings-group-title">Персонализация</div>
                <button type="button" class="settings-row-btn" data-settings-page="MEALS">
                    <span class="settings-row__left">${icons.meal}<span>Приёмы пищи</span></span>
                    <span class="settings-row__right"><span>${escapeHtml(mealsLabel)}</span><span>›</span></span>
                </button>
                <button type="button" class="settings-row-btn" data-settings-page="GOAL">
                    <span class="settings-row__left">${icons.target}<span>Изменить цель</span></span>
                    <span class="settings-row__right"><span>${escapeHtml(goalLabel)}</span><span>›</span></span>
                </button>

                <div class="settings-group-title">Оформление</div>
                <button type="button" class="settings-row-btn" data-settings-page="THEME">
                    <span class="settings-row__left">${icons.moon}<span>Тема оформления</span></span>
                    <span class="settings-row__right"><span>${escapeHtml(themeLabel)}</span><span>›</span></span>
                </button>
            `;
            return;
        }

        if (page === 'DASHBOARD') {
            body.innerHTML = `
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Сводка питания за дату</strong></div>
                        <div class="small muted">Кольцо калорий и шкалы белков, жиров и углеводов</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showSummary" ${s.showSummary ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Шкала клетчатки (г / 30 г)</strong></div>
                        <div class="small muted">Пищевые волокна под шкалами БЖУ</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showFiberBar" ${s.showFiberBar ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Стрик, индекс дня и прогноз цели</strong></div>
                        <div class="small muted">Серия дней, оценка 0–100 и прогноз веса</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showInsightsBar" ${s.showInsightsBar ? 'checked' : ''}>
                </label>
            `;
            return;
        }

        if (page === 'TRACKERS') {
            body.innerHTML = `
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Водный баланс</strong></div>
                        <div class="small muted">Счётчик воды с кнопками − / + 250 мл</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showWater" ${s.showWater ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Активность и тренировки</strong></div>
                        <div class="small muted">Учёт сожжённых калорий и тренировок</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showActivityTracker" ${s.showActivityTracker ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Заметки и самочувствие</strong></div>
                        <div class="small muted">Сон, энергия, настроение и комментарий к дню</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showDailyNote" ${s.showDailyNote ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Интервальное голодание</strong></div>
                        <div class="small muted">Таймер 16:8 / 14:10 / 20:4 и окончание пищевого окна</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showFastingTracker" ${s.showFastingTracker ? 'checked' : ''}>
                </label>
                <label class="settings-toggle-row">
                    <div>
                        <div><strong>Трекер веса в дневнике</strong></div>
                        <div class="small muted">Карточка текущего веса и перехода к замерам</div>
                    </div>
                    <input type="checkbox" data-toggle-setting="showWeightQuick" ${s.showWeightQuick ? 'checked' : ''}>
                </label>
            `;
            return;
        }

        if (page === 'MEALS') {
            const visible = new Set(s.visibleMeals || []);
            body.innerHTML = `
                <div class="small muted">Выберите приёмы пищи, отображаемые в дневнике:</div>
                ${MEALS.map((m) => {
                    const checked = visible.has(m.type);
                    const disabled = checked && visible.size <= 1 ? 'disabled' : '';
                    return `
                        <label class="settings-toggle-row">
                            <div>
                                <div><strong>${m.title}</strong></div>
                                <div class="small muted">Доля суточной нормы: ${m.pct}%</div>
                            </div>
                            <input type="checkbox" data-toggle-meal="${m.type}" ${checked ? 'checked' : ''} ${disabled}>
                        </label>
                    `;
                }).join('')}
            `;
            return;
        }

        if (page === 'GOAL') {
            body.innerHTML = `
                <div class="small muted">При выборе цели норма КБЖУ автоматически пересчитается по формуле Миффлина — Сан Жеора.</div>
                ${GOAL_OPTIONS.map((g) => `
                    <button type="button" class="settings-row-btn ${goalCode === g.value ? 'is-selected' : ''}" data-select-goal="${g.value}">
                        <div>
                            <div><strong>${g.label}</strong></div>
                            <div class="small muted">${g.desc}</div>
                        </div>
                        <span class="settings-row__right">${goalCode === g.value ? '✓' : ''}</span>
                    </button>
                `).join('')}
                <button type="button" id="settingsOpenProfileBtn" class="btn btn--outline">Открыть параметры тела в Профиле</button>
            `;
            return;
        }

        if (page === 'THEME') {
            body.innerHTML = THEME_OPTIONS.map((t) => `
                <button type="button" class="settings-row-btn ${themeMode === t.value ? 'is-selected' : ''}" data-theme-mode="${t.value}">
                    <span>${t.label}</span>
                    <span class="settings-row__right">${themeMode === t.value ? '✓' : ''}</span>
                </button>
            `).join('');
        }
    }

    function applyThemeMode(mode) {
        const safeMode = (mode === 'light' || mode === 'dark' || mode === 'system') ? mode : 'system';
        localStorage.setItem('caloriecalc_theme_mode', safeMode);
        const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
        const resolvedDark = safeMode === 'dark' || (safeMode === 'system' && prefersDark);
        document.documentElement.setAttribute('data-theme', resolvedDark ? 'dark' : 'light');
        $('themeMoonIcon').classList.toggle('hidden', resolvedDark);
        $('themeSunIcon').classList.toggle('hidden', !resolvedDark);
        if (!$('diarySettingsModal').classList.contains('hidden')) {
            renderDiarySettingsModal();
        }
    }

    function renderCatalogSelectors() {
        const prodCats = state.categories.filter((c) => c.type === 'PRODUCT');
        const recCats = state.categories.filter((c) => c.type === 'RECIPE');
        $('productCategoryFilter').innerHTML = `<option value="">Все категории продуктов</option>` +
            prodCats.map((c) => `<option value="${c.id}">${escapeHtml(c.name)}</option>`).join('');
        $('recCatSelect').innerHTML = recCats.map((c) => `<option value="${c.id}">${escapeHtml(c.name)}</option>`).join('');
        $('admProdCat').innerHTML = prodCats.map((c) => `<option value="${c.id}">${escapeHtml(c.name)}</option>`).join('');
    }

    function toggleFavoriteProduct(productId) {
        const id = Number(productId);
        const set = new Set((state.favoriteProductIds || []).map(Number));
        if (set.has(id)) set.delete(id); else set.add(id);
        state.favoriteProductIds = [...set];
        localStorage.setItem('caloriecalc_fav_products', JSON.stringify(state.favoriteProductIds));
        renderProductsTable();
        if (!$('ingPickerModal').classList.contains('hidden')) renderIngPickerItems();
    }

    function recordRecentProduct(productId) {
        const id = Number(productId);
        const next = [id, ...(state.recentProductIds || []).map(Number).filter((x) => x !== id)].slice(0, 20);
        state.recentProductIds = next;
        localStorage.setItem('caloriecalc_recent_products', JSON.stringify(next));
    }

    function getRecentIngredientProducts() {
        const ids = [];
        (state.recentProductIds || []).forEach((id) => ids.push(Number(id)));
        (state.historyItems || []).forEach((h) => {
            if (h.itemType === 'PRODUCT' && h.productId) ids.push(Number(h.productId));
        });
        const seen = new Set();
        const result = [];
        ids.forEach((id) => {
            if (seen.has(id)) return;
            const prod = state.products.find((p) => Number(p.id) === id);
            if (prod) {
                seen.add(id);
                result.push(prod);
            }
        });
        return result;
    }

    function renderProductsTable() {
        const query = ($('productSearchInput').value || '').trim().toLowerCase();
        const catId = $('productCategoryFilter').value;
        const favSet = new Set((state.favoriteProductIds || []).map(Number));
        const filtered = state.products.filter((p) =>
            (!catId || String(p.categoryId) === catId) &&
            (!query || p.name.toLowerCase().includes(query) || (p.barcode && p.barcode.toLowerCase().includes(query)))
        );
        $('productsTableBody').innerHTML = filtered.map((p) => {
            const isFav = favSet.has(Number(p.id));
            return `
            <tr>
                <td>
                    <strong>${escapeHtml(p.name)}</strong>
                    ${p.barcode ? `<div class="small muted">Штрихкод: ${escapeHtml(p.barcode)}</div>` : ''}
                </td>
                <td>${escapeHtml(p.categoryName || '')}</td>
                <td>100 г</td>
                <td>${p.caloriesPer100g}</td>
                <td>${p.proteinPer100g} / ${p.fatPer100g} / ${p.carbsPer100g}</td>
                <td>
                    <button type="button" class="fav-star-btn ${isFav ? 'is-fav' : ''}" data-fav-product="${p.id}" title="В избранное">${isFav ? '★' : '☆'}</button>
                </td>
            </tr>
        `;
        }).join('') || '<tr><td colspan="6" class="muted">Ничего не найдено</td></tr>';
    }

    function renderRecipes() {
        const favOnly = $('onlyFavFilter').checked;
        const list = state.recipes.filter((r) => !favOnly || r.isFavorite);
        $('recipesList').innerHTML = list.map((r) => `
            <div class="item-row">
                <div>
                    <div>
                        <strong>${escapeHtml(r.name)}</strong>
                        <span class="pill">${escapeHtml(r.categoryName || 'Блюдо')}</span>
                        ${r.isSystem ? '<span class="pill">Системный</span>' : ''}
                    </div>
                    <div class="item-row__meta">
                        Масса: ${r.totalWeightG} г • Итого: ${r.totalCalories} ккал (Б ${r.totalProtein} / Ж ${r.totalFat} / У ${r.totalCarbs}) • На 100 г: ${r.caloriesPer100g} ккал
                    </div>
                </div>
                <div class="item-row__actions">
                    <button type="button" class="btn btn--outline btn--sm" data-fav-recipe="${r.id}">${r.isFavorite ? '★ В избр.' : '☆ Избр.'}</button>
                    ${(!r.isSystem || state.user.role === 'ADMIN') ? `<button type="button" class="btn btn--danger btn--sm" data-del-recipe="${r.id}">Удалить</button>` : ''}
                </div>
            </div>
        `).join('') || '<div class="muted small">Рецепты не найдены.</div>';
    }

    function renderBuilderRows() {
        const wrap = $('builderIngredientsWrap');
        if (state.builderRows.length === 0) {
            wrap.innerHTML = '';
            updateBuilderPreview();
            return;
        }
        wrap.innerHTML = state.builderRows.map((row, idx) => {
            const p = state.products.find((item) => Number(item.id) === Number(row.productId));
            const g = Number(row.weightGrams) || 0;
            const kcal = p ? ((p.caloriesPer100g * g) / 100).toFixed(0) : '0';
            return `
                <div class="builder-ing-card">
                    <div>
                        <div><strong>${escapeHtml(p?.name || 'Продукт')}</strong></div>
                        <div class="small muted">${kcal} ккал</div>
                    </div>
                    <input type="number" min="1" max="5000" step="1" value="${row.weightGrams}" data-ing-grams="${idx}" title="Масса (г)">
                    <button type="button" class="btn btn--danger btn--sm" data-ing-remove="${idx}">×</button>
                </div>
            `;
        }).join('');
        updateBuilderPreview();
    }

    function updateBuilderPreview() {
        let totalW = 0;
        let totalCal = 0;
        let totalP = 0;
        let totalF = 0;
        let totalC = 0;
        state.builderRows.forEach((row) => {
            const p = state.products.find((item) => Number(item.id) === Number(row.productId));
            const g = Number(row.weightGrams) || 0;
            if (p && g > 0) {
                const factor = g / 100;
                totalW += g;
                totalCal += p.caloriesPer100g * factor;
                totalP += p.proteinPer100g * factor;
                totalF += p.fatPer100g * factor;
                totalC += p.carbsPer100g * factor;
            }
        });
        $('builderWeightLabel').textContent = `Вес готового блюда: ${Math.round(totalW)} г`;
        document.querySelectorAll('#builderKcalModeSwitch .segmented__btn').forEach((btn) => {
            btn.classList.toggle('active', btn.getAttribute('data-kbju-mode') === state.builderKbjuMode);
        });
        const scale = state.builderKbjuMode === 'per100' && totalW > 0 ? (100 / totalW) : 1;
        const showCal = Math.round(totalCal * scale);
        const showP = (totalP * scale).toFixed(1);
        const showF = (totalF * scale).toFixed(1);
        const showC = (totalC * scale).toFixed(1);
        $('builderPreviewBox').innerHTML = `
            <div class="builder-kbju-kcal">${showCal} ккал</div>
            <div class="builder-kbju-macros">
                <div class="metric-tile"><div class="metric-tile__label">Белки</div><div class="metric-tile__value">${showP} г</div></div>
                <div class="metric-tile"><div class="metric-tile__label">Жиры</div><div class="metric-tile__value">${showF} г</div></div>
                <div class="metric-tile"><div class="metric-tile__label">Углеводы</div><div class="metric-tile__value">${showC} г</div></div>
            </div>
        `;
    }

    function openIngPickerModal() {
        const recent = getRecentIngredientProducts();
        state.ingPicker.tab = recent.length > 0 ? 'recent' : 'catalog';
        state.ingPicker.selected = null;
        state.ingPicker.externalRows = [];
        $('ingPickerSearchInput').value = '';
        $('ingPickerConfirmBox').classList.add('hidden');
        const modal = $('ingPickerModal');
        modal.classList.remove('hidden');
        bringModalToFront(modal);
        renderIngPickerItems();
    }

    function renderIngPickerItems() {
        const q = ($('ingPickerSearchInput').value || '').trim().toLowerCase();
        const tab = state.ingPicker.tab;
        const favSet = new Set((state.favoriteProductIds || []).map(Number));

        document.querySelectorAll('#ingPickerTabBar .nav-tab').forEach((btn) => {
            btn.classList.toggle('active', btn.getAttribute('data-ing-tab') === tab);
        });

        let pool = state.products;
        if (!q) {
            if (tab === 'recent') {
                pool = getRecentIngredientProducts();
            } else if (tab === 'favorites') {
                pool = state.products.filter((p) => favSet.has(Number(p.id)));
            }
        } else {
            if (tab === 'favorites') {
                const favMatches = state.products.filter((p) => favSet.has(Number(p.id)) && p.name.toLowerCase().includes(q));
                pool = favMatches.length > 0 ? favMatches : state.products.filter((p) => p.name.toLowerCase().includes(q));
            } else {
                pool = state.products.filter((p) => p.name.toLowerCase().includes(q));
            }
        }

        const listEl = $('ingPickerItemsList');
        const extRows = state.ingPicker.externalRows || [];
        const extLoading = !!state.ingPicker.externalLoading;
        if (pool.length === 0 && extRows.length === 0) {
            const msg = extLoading
                ? `Ищем «${escapeHtml(q)}» в онлайн-базе Open Food Facts...`
                : tab === 'recent'
                    ? 'Недавних ингредиентов пока нет — перейдите во вкладку «Справочник» или введите название в поиск.'
                    : tab === 'favorites'
                        ? 'Нет избранных продуктов. Нажмите ☆ на любом продукте, чтобы добавить в избранное.'
                        : 'Ничего не найдено. Нажмите «Онлайн» для поиска в Open Food Facts.';
            listEl.innerHTML = `<div class="muted small" style="padding:12px 4px">${msg}</div>`;
            listEl._rows = [];
            listEl._extRows = [];
            return;
        }

        const localHtml = pool.slice(0, 60).map((p, idx) => {
            const isSel = state.ingPicker.selected && Number(state.ingPicker.selected.id) === Number(p.id);
            const isFav = favSet.has(Number(p.id));
            return `
                <div class="picker-item ${isSel ? 'selected' : ''}" data-ing-pick-idx="${idx}">
                    <div style="flex:1">
                        <div><strong>${escapeHtml(p.name)}</strong></div>
                        <div class="small muted">${p.caloriesPer100g} ккал / 100 г • Б ${p.proteinPer100g} / Ж ${p.fatPer100g} / У ${p.carbsPer100g}</div>
                    </div>
                    <button type="button" class="fav-star-btn ${isFav ? 'is-fav' : ''}" data-picker-fav="${p.id}" title="Избранное">${isFav ? '★' : '☆'}</button>
                    <span class="pill">+</span>
                </div>
            `;
        }).join('');
        const offHtml = extRows.map((ext, idx) => `
            <div class="picker-item picker-item--off" data-ing-off-idx="${idx}">
                <div style="flex:1">
                    <div><strong>${escapeHtml(ext.name)}</strong></div>
                    <div class="small muted">Open Food Facts • ${ext.caloriesPer100g} ккал/100 г • Б ${ext.proteinPer100g} / Ж ${ext.fatPer100g} / У ${ext.carbsPer100g}</div>
                </div>
                <span class="pill">+ Импорт</span>
            </div>
        `).join('');
        const loadingFooter = extLoading
            ? '<div class="small muted" style="padding:6px 4px">Загружаем бренды из Open Food Facts...</div>'
            : '';
        listEl.innerHTML = localHtml + offHtml + loadingFooter;
        listEl._rows = pool.slice(0, 60);
        listEl._extRows = extRows;
    }

    function computeUserMacroPercents(u) {
        const pKcal = (u.proteinTargetG || 0) * 4;
        const fKcal = (u.fatTargetG || 0) * 9;
        const cKcal = (u.carbsTargetG || 0) * 4;
        const sum = pKcal + fKcal + cKcal;
        if (sum <= 0) return { p: 27, f: 28, c: 45 };
        let p = Math.max(5, Math.min(80, Math.round((pKcal / sum) * 100)));
        let f = Math.max(5, Math.min(80, Math.round((fKcal / sum) * 100)));
        if (p + f > 95) f = Math.max(5, 95 - p);
        let c = 100 - p - f;
        if (c > 80) {
            const overflow = c - 80;
            const addP = Math.min(overflow, 80 - p);
            p += addP;
            f += overflow - addP;
            c = 80;
        }
        return { p, f, c };
    }

    function renderProfileForm() {
        const u = state.user;
        $('accountHeaderName').textContent = u.fullName;
        $('accountHeaderMeta').textContent = `${u.email} • Роль: ${u.role}`;
        $('profName').value = u.fullName;
        $('profGender').value = u.gender;
        $('profBirth').value = u.birthDateIso;
        $('profHeight').value = u.heightCm;
        $('profWeight').value = u.weightKg;
        $('profTargetWeight').value = u.targetWeightKg;
        $('profGoal').value = u.goal;
        $('profActivity').value = u.activityLevel;

        $('targetsSummaryBox').textContent =
            `${u.dailyCaloriesTarget} ккал/день • Б ${u.proteinTargetG} г • Ж ${u.fatTargetG} г • У ${u.carbsTargetG} г • Вода ${u.waterTargetMl} мл`;
        $('tgtCaloriesInput').value = u.dailyCaloriesTarget;
        $('tgtWaterInput').value = u.waterTargetMl;
        const pct = computeUserMacroPercents(u);
        $('tgtProtPctInput').value = pct.p;
        $('tgtFatPctInput').value = pct.f;
        $('tgtCarbPctInput').value = pct.c;
    }

    function bmiPointerPercent(bmi) {
        const segs = [
            { min: 12, max: 16, start: 0, end: 1.35 / 7 },
            { min: 16, max: 18.5, start: 1.35 / 7, end: 2.20 / 7 },
            { min: 18.5, max: 25, start: 2.20 / 7, end: 3.80 / 7 },
            { min: 25, max: 30, start: 3.80 / 7, end: 5.00 / 7 },
            { min: 30, max: 40, start: 5.00 / 7, end: 1.0 }
        ];
        const clamped = Math.max(12, Math.min(40, Number(bmi) || 22));
        for (const s of segs) {
            if (clamped <= s.max) {
                const t = (clamped - s.min) / (s.max - s.min);
                return Math.max(3, Math.min(97, (s.start + t * (s.end - s.start)) * 100)).toFixed(1);
            }
        }
        return '97';
    }

    async function refreshBmi() {
        const bmi = await apiFetch('/api/profile/bmi');
        $('bmiValueLabel').textContent = bmi.bmi;
        $('bmiPointerNum').textContent = bmi.bmi;
        $('bmiPointerEl').style.left = `${bmiPointerPercent(bmi.bmi)}%`;
        $('bmiCategoryLabel').textContent = bmi.categoryTitle;
        $('bmiAdviceLabel').textContent = bmi.advice;
        $('bmiRangeLabel').innerHTML = `Диапазон нормального веса: <strong>${bmi.minIdealWeightKg} ... ${bmi.maxIdealWeightKg} кг</strong>`;
    }

    async function refreshAdminUsers() {
        const users = await apiFetch('/api/admin/users');
        $('adminUsersBody').innerHTML = users.map((u) => `
            <tr>
                <td>${u.id}</td>
                <td><strong>${escapeHtml(u.fullName)}</strong><br><span class="small muted">${escapeHtml(u.email)}</span></td>
                <td>${u.role}</td>
                <td>${u.isActive ? 'Активен' : 'Заблокирован'}</td>
                <td>
                    ${u.id !== state.user.id ? `
                        <button type="button" class="btn btn--outline btn--sm" data-toggle-role="${u.id}" data-cur-role="${u.role}" data-cur-active="${u.isActive}">Сменить роль</button>
                        <button type="button" class="btn btn--danger btn--sm" data-toggle-block="${u.id}" data-cur-role="${u.role}" data-cur-active="${u.isActive}">${u.isActive ? 'Блок.' : 'Разблок.'}</button>
                    ` : '<span class="small muted">Вы</span>'}
                </td>
            </tr>
        `).join('');
    }

    async function downloadReport(format) {
        const from = $('repFromInput').value;
        const to = $('repToInput').value;
        if (!from || !to || from > to) {
            showToast('Укажите корректный интервал дат отчёта', true);
            return;
        }
        try {
            const res = await fetch(`/api/reports/export?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}&format=${format}`, {
                headers: { Authorization: `Bearer ${state.token}` }
            });
            if (!res.ok) throw new Error('Не удалось сформировать отчёт на сервере');
            const blob = await res.blob();
            const link = document.createElement('a');
            link.href = URL.createObjectURL(blob);
            link.download = `calorie_report_${from}_${to}.${format}`;
            link.click();
            URL.revokeObjectURL(link.href);
            showToast(`Отчёт .${format} загружен`);
        } catch (err) {
            showToast(err.message, true);
        }
    }

    function optNumber(id) {
        const raw = $(id).value.trim();
        if (!raw) return null;
        const num = Number(raw.replace(',', '.'));
        return Number.isFinite(num) ? num : null;
    }

    function escapeHtml(str) {
        return String(str ?? '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    function bindEvents() {
        $('themeToggleBtn').addEventListener('click', () => {
            const next = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
            applyThemeMode(next);
        });
        $('diarySettingsBtn').addEventListener('click', () => {
            state.diarySettingsPage = 'MAIN';
            const modal = $('diarySettingsModal');
            modal.classList.remove('hidden');
            bringModalToFront(modal);
            renderDiarySettingsModal();
        });
        $('diarySettingsBackBtn').addEventListener('click', () => {
            state.diarySettingsPage = 'MAIN';
            renderDiarySettingsModal();
        });
        $('closeDiarySettingsBtn').addEventListener('click', () => $('diarySettingsModal').classList.add('hidden'));
        $('diarySettingsModal').addEventListener('click', (e) => {
            if (e.target === $('diarySettingsModal')) $('diarySettingsModal').classList.add('hidden');
        });
        $('diarySettingsBody').addEventListener('change', (e) => {
            const toggleEl = e.target.closest('[data-toggle-setting]');
            if (toggleEl) {
                const key = toggleEl.getAttribute('data-toggle-setting');
                state.diarySettings[key] = toggleEl.checked;
                saveDiarySettings();
                applyDiaryVisibility();
                return;
            }
            const mealEl = e.target.closest('[data-toggle-meal]');
            if (mealEl) {
                const meal = mealEl.getAttribute('data-toggle-meal');
                const next = new Set(state.diarySettings.visibleMeals || []);
                if (mealEl.checked) next.add(meal);
                else if (next.size > 1) next.delete(meal);
                state.diarySettings.visibleMeals = [...next];
                saveDiarySettings();
                renderDiarySummaryAndMeals();
                renderDiarySettingsModal();
            }
        });
        $('diarySettingsBody').addEventListener('click', async (e) => {
            const navBtn = e.target.closest('[data-settings-page]');
            if (navBtn) {
                state.diarySettingsPage = navBtn.getAttribute('data-settings-page');
                renderDiarySettingsModal();
                return;
            }
            const themeBtn = e.target.closest('[data-theme-mode]');
            if (themeBtn) {
                applyThemeMode(themeBtn.getAttribute('data-theme-mode'));
                return;
            }
            const goalBtn = e.target.closest('[data-select-goal]');
            if (goalBtn && state.user) {
                const newGoal = goalBtn.getAttribute('data-select-goal');
                const u = state.user;
                try {
                    await apiFetch('/api/profile/me', {
                        method: 'PUT',
                        body: JSON.stringify({
                            fullName: u.fullName,
                            gender: u.gender,
                            birthDateIso: u.birthDateIso,
                            heightCm: u.heightCm,
                            weightKg: u.weightKg,
                            targetWeightKg: u.targetWeightKg,
                            goal: newGoal,
                            activityLevel: u.activityLevel,
                            recalculateTargets: true
                        })
                    });
                    await refreshAllData();
                    state.diarySettingsPage = 'MAIN';
                    renderDiarySettingsModal();
                    showToast('Цель обновлена, нормы КБЖУ пересчитаны');
                } catch (err) {
                    showToast(err.message, true);
                }
                return;
            }
            if (e.target.closest('#settingsOpenProfileBtn')) {
                $('diarySettingsModal').classList.add('hidden');
                switchAppTab('profile');
            }
        });
        $('openMeasurementsTabBtn').addEventListener('click', () => switchAppTab('measurements'));
        if (window.matchMedia) {
            window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
                if ((localStorage.getItem('caloriecalc_theme_mode') || 'system') === 'system') {
                    applyThemeMode('system');
                }
            });
        }

        $('tabLoginBtn').addEventListener('click', () => setAuthMode('login'));
        $('tabRegisterBtn').addEventListener('click', () => setAuthMode('register'));
        $('togglePasswordBtn').addEventListener('click', () => {
            const input = $('authPassword');
            const isHidden = input.type === 'password';
            input.type = isHidden ? 'text' : 'password';
            $('eyeOpenIcon').classList.toggle('hidden', isHidden);
            $('eyeClosedIcon').classList.toggle('hidden', !isHidden);
            $('togglePasswordBtn').setAttribute('aria-label', isHidden ? 'Скрыть пароль' : 'Показать пароль');
            $('togglePasswordBtn').setAttribute('title', isHidden ? 'Скрыть пароль' : 'Показать пароль');
        });
        $('authForm').addEventListener('submit', handleAuthSubmit);
        $('logoutBtn').addEventListener('click', () => logout(true));

        $('demoUserBtn').addEventListener('click', () => {
            setAuthMode('login');
            $('authEmail').value = 'm.zonin@mail.ru';
            $('authPassword').value = 'User123';
            $('authForm').requestSubmit();
        });
        $('demoAdminBtn').addEventListener('click', () => {
            setAuthMode('login');
            $('authEmail').value = 'admin@caloriecalc.ru';
            $('authPassword').value = 'Admin123';
            $('authForm').requestSubmit();
        });

        $('mainNav').addEventListener('click', (e) => {
            const btn = e.target.closest('.nav-tab');
            if (!btn) return;
            switchAppTab(btn.getAttribute('data-tab'));
        });

        $('diaryDateInput').addEventListener('change', () => refreshDayLogs().catch((e) => showToast(e.message, true)));
        $('prevDayBtn').addEventListener('click', () => {
            $('diaryDateInput').value = shiftIsoDate($('diaryDateInput').value || todayIso(), -1);
            refreshDayLogs().catch((e) => showToast(e.message, true));
        });
        $('nextDayBtn').addEventListener('click', () => {
            $('diaryDateInput').value = shiftIsoDate($('diaryDateInput').value || todayIso(), 1);
            refreshDayLogs().catch((e) => showToast(e.message, true));
        });

        const MONTHS_UPPER = ['ЯНВАРЬ', 'ФЕВРАЛЬ', 'МАРТ', 'АПРЕЛЬ', 'МАЙ', 'ИЮНЬ', 'ИЮЛЬ', 'АВГУСТ', 'СЕНТЯБРЬ', 'ОКТЯБРЬ', 'НОЯБРЬ', 'ДЕКАБРЬ'];

        const renderCopyCalendar = () => {
            const cm = state.copyModal;
            $('copyCalMonthLabel').textContent = `${MONTHS_UPPER[cm.month]}, ${cm.year}`;
            const firstDay = new Date(cm.year, cm.month, 1);
            const daysInMonth = new Date(cm.year, cm.month + 1, 0).getDate();
            const startDow = (firstDay.getDay() + 6) % 7; // Mon=0 .. Sun=6
            const curToday = todayIso();
            let cellsHtml = '';
            for (let i = 0; i < startDow; i++) {
                cellsHtml += '<span></span>';
            }
            for (let day = 1; day <= daysInMonth; day++) {
                const iso = `${cm.year}-${String(cm.month + 1).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
                const selCls = cm.selectedDates.has(iso) ? 'is-selected' : '';
                const todayCls = iso === curToday ? 'is-today' : '';
                cellsHtml += `<button type="button" class="copy-cal-day ${todayCls} ${selCls}" data-cal-iso="${iso}">${day}</button>`;
            }
            $('copyCalDaysGrid').innerHTML = cellsHtml;
            const count = cm.selectedDates.size;
            const btnLabel = cm.mode === 'MOVE' ? 'Перенести' : 'Скопировать';
            $('confirmCopyToDateBtn').textContent = count > 1 ? `${btnLabel} (${count} дн.)` : btnLabel;
            $('confirmCopyToDateBtn').disabled = count === 0;
        };

        const openCopyModal = ({ mode = 'COPY', sourceMeal = 'BREAKFAST', entryId = null, itemName = '' }) => {
            const cur = $('diaryDateInput').value || todayIso();
            const [cy, cm, cd] = cur.split('-').map(Number);
            state.copyModal = {
                mode,
                sourceMeal,
                entryId,
                itemName,
                sourceDateIso: cur,
                year: cy || new Date().getFullYear(),
                month: (cm || 1) - 1,
                selectedDates: new Set([mode === 'MOVE' ? cur : shiftIsoDate(cur, 1)])
            };
            $('copyTargetMealSelect').value = sourceMeal;
            $('copyDiaryTitle').textContent = mode === 'MOVE'
                ? 'Перенести запись'
                : (entryId ? `Скопировать: ${itemName}` : 'Скопировать приём пищи');
            $('copyCalHint').textContent = mode === 'MOVE' ? 'Выберите дату и приём пищи' : 'Можно выбрать несколько дат';
            renderCopyCalendar();
            const copyModal = $('copyDiaryModal');
            copyModal.classList.remove('hidden');
            bringModalToFront(copyModal);
        };

        $('diaryScoreBadge').addEventListener('click', openScoreDetailModal);
        $('closeScoreDetailBtn').addEventListener('click', () => $('scoreDetailModal').classList.add('hidden'));
        $('scoreDetailModal').addEventListener('click', (e) => {
            if (e.target === $('scoreDetailModal')) $('scoreDetailModal').classList.add('hidden');
        });

        $('closeCopyDiaryBtn').addEventListener('click', () => $('copyDiaryModal').classList.add('hidden'));
        $('copyDiaryModal').addEventListener('click', (e) => {
            if (e.target === $('copyDiaryModal')) $('copyDiaryModal').classList.add('hidden');
        });
        $('copyCalPrevBtn').addEventListener('click', () => {
            const cm = state.copyModal;
            cm.month -= 1;
            if (cm.month < 0) { cm.month = 11; cm.year -= 1; }
            renderCopyCalendar();
        });
        $('copyCalNextBtn').addEventListener('click', () => {
            const cm = state.copyModal;
            cm.month += 1;
            if (cm.month > 11) { cm.month = 0; cm.year += 1; }
            renderCopyCalendar();
        });
        $('copyCalDaysGrid').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-cal-iso]');
            if (!btn) return;
            const iso = btn.getAttribute('data-cal-iso');
            const cm = state.copyModal;
            if (cm.mode === 'MOVE') {
                cm.selectedDates = new Set([iso]);
            } else if (cm.selectedDates.has(iso)) {
                cm.selectedDates.delete(iso);
            } else {
                cm.selectedDates.add(iso);
            }
            renderCopyCalendar();
        });
        $('confirmCopyToDateBtn').addEventListener('click', async () => {
            const cm = state.copyModal;
            const dates = [...cm.selectedDates];
            const targetMealType = $('copyTargetMealSelect').value;
            if (dates.length === 0) {
                showToast('Выберите хотя бы одну дату в календаре', true);
                return;
            }
            try {
                const res = await apiFetch('/api/diary/copy', {
                    method: 'POST',
                    body: JSON.stringify({
                        sourceDateIso: cm.sourceDateIso,
                        targetDateIso: dates[0],
                        mealType: cm.sourceMeal,
                        targetMealType,
                        targetDateIsos: dates,
                        entryId: cm.entryId,
                        deleteSource: cm.mode === 'MOVE'
                    })
                });
                $('copyDiaryModal').classList.add('hidden');
                if (cm.mode === 'MOVE' && dates.length === 1) {
                    $('diaryDateInput').value = dates[0];
                }
                await Promise.all([refreshDayLogs(), refreshRecentHistory()]);
                const count = Array.isArray(res) ? res.length : 1;
                showToast(cm.mode === 'MOVE' ? 'Запись перенесена' : `Скопировано позиций: ${count}`);
            } catch (err) {
                showToast(err.message, true);
            }
        });

        $('mealCardsGrid').addEventListener('click', (e) => {
            const plusBtn = e.target.closest('[data-open-meal]');
            if (plusBtn) {
                e.stopPropagation();
                openMealPicker(plusBtn.getAttribute('data-open-meal'));
                return;
            }
            const detailCard = e.target.closest('[data-open-meal-detail]');
            if (detailCard) {
                openMealDetail(detailCard.getAttribute('data-open-meal-detail'));
            }
        });

        document.addEventListener('click', (e) => {
            if (!e.target.closest('.kebab-menu-wrap')) {
                document.querySelectorAll('.kebab-menu').forEach((m) => m.classList.add('hidden'));
            }
        });

        $('closeMealDetailBtn').addEventListener('click', () => {
            $('mealDetailModal').classList.add('hidden');
            state.activeMealDetail = null;
        });
        $('mealDetailModal').addEventListener('click', (e) => {
            if (e.target === $('mealDetailModal')) {
                $('mealDetailModal').classList.add('hidden');
                state.activeMealDetail = null;
            }
        });
        $('mealDetailMoreBtn').addEventListener('click', (e) => {
            e.stopPropagation();
            $('mealDetailMenu').classList.toggle('hidden');
        });
        $('mealDetailCopyBtn').addEventListener('click', () => {
            $('mealDetailMenu').classList.add('hidden');
            openCopyModal({ mode: 'COPY', sourceMeal: state.activeMealDetail || 'BREAKFAST' });
        });
        $('mealDetailAddMenuBtn').addEventListener('click', () => {
            $('mealDetailMenu').classList.add('hidden');
            openMealPicker(state.activeMealDetail || 'BREAKFAST');
        });
        $('mealDetailFooterAddBtn').addEventListener('click', () => {
            openMealPicker(state.activeMealDetail || 'BREAKFAST');
        });

        $('mealDetailEntriesList').addEventListener('click', async (e) => {
            const kebabBtn = e.target.closest('[data-entry-kebab]');
            if (kebabBtn) {
                e.stopPropagation();
                const id = kebabBtn.getAttribute('data-entry-kebab');
                document.querySelectorAll('#mealDetailEntriesList .kebab-menu').forEach((m) => {
                    if (m.id !== `entryMenu_${id}`) m.classList.add('hidden');
                });
                const menu = $(`entryMenu_${id}`);
                if (menu) menu.classList.toggle('hidden');
                return;
            }
            const copyEntryBtn = e.target.closest('[data-entry-copy]');
            if (copyEntryBtn) {
                const entry = state.diary.find((x) => String(x.id) === copyEntryBtn.getAttribute('data-entry-copy'));
                document.querySelectorAll('.kebab-menu').forEach((m) => m.classList.add('hidden'));
                if (entry) {
                    openCopyModal({ mode: 'COPY', sourceMeal: entry.mealType, entryId: entry.id, itemName: entry.itemName });
                }
                return;
            }
            const moveEntryBtn = e.target.closest('[data-entry-move]');
            if (moveEntryBtn) {
                const entry = state.diary.find((x) => String(x.id) === moveEntryBtn.getAttribute('data-entry-move'));
                document.querySelectorAll('.kebab-menu').forEach((m) => m.classList.add('hidden'));
                if (entry) {
                    openCopyModal({ mode: 'MOVE', sourceMeal: entry.mealType, entryId: entry.id, itemName: entry.itemName });
                }
                return;
            }
            const delBtn = e.target.closest('[data-del-diary]');
            if (delBtn) {
                try {
                    await apiFetch(`/api/diary/${delBtn.getAttribute('data-del-diary')}`, { method: 'DELETE' });
                    await Promise.all([refreshDayLogs(), refreshRecentHistory()]);
                    showToast('Запись удалена');
                } catch (err) { showToast(err.message, true); }
                return;
            }
            const editBtn = e.target.closest('[data-edit-diary]');
            if (editBtn) {
                document.querySelectorAll('.kebab-menu').forEach((m) => m.classList.add('hidden'));
                const raw = prompt('Новая масса порции (1–5000 г):', editBtn.getAttribute('data-weight'));
                if (!raw) return;
                const w = Number(raw.replace(',', '.'));
                if (!Number.isFinite(w) || w < 1 || w > 5000) {
                    showToast('Масса должна быть от 1 до 5000 г', true);
                    return;
                }
                try {
                    await apiFetch(`/api/diary/${editBtn.getAttribute('data-edit-diary')}`, {
                        method: 'PATCH',
                        body: JSON.stringify({ weightGrams: w })
                    });
                    await refreshDayLogs();
                    showToast('Масса порции обновлена');
                } catch (err) { showToast(err.message, true); }
            }
        });

        $('closePickerBtn').addEventListener('click', () => $('foodPickerModal').classList.add('hidden'));
        $('closePickerDetailBtn').addEventListener('click', () => $('foodPickerModal').classList.add('hidden'));
        $('pickerDetailBackBtn').addEventListener('click', showPickerBrowseView);
        $('pickerWeightInput').addEventListener('input', updatePickerFoodDetailMacros);
        $('detailPortionPresets').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-detail-preset]');
            if (!btn) return;
            $('pickerWeightInput').value = btn.getAttribute('data-detail-preset');
            updatePickerFoodDetailMacros();
        });
        $('detailTargetMealSelect').addEventListener('change', () => {
            state.picker.mealType = $('detailTargetMealSelect').value || 'BREAKFAST';
        });
        $('pickerDetailFavBtn').addEventListener('click', async () => {
            const d = state.picker.selected;
            if (!d || !d.id) return;
            if (d.itemType === 'PRODUCT') {
                toggleFavoriteProduct(d.id);
                syncPickerDetailFavoriteIcon();
                renderPickerItems();
            } else if (d.itemType === 'RECIPE') {
                try {
                    await apiFetch(`/api/recipes/${d.id}/favorite`, { method: 'PATCH' });
                    await refreshAllData();
                    syncPickerDetailFavoriteIcon();
                    renderPickerItems();
                } catch (err) {
                    showToast(err.message, true);
                }
            }
        });
        $('foodPickerModal').addEventListener('click', (e) => {
            if (e.target === $('foodPickerModal')) $('foodPickerModal').classList.add('hidden');
        });
        $('pickerTabBar').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-picker-tab]');
            if (!btn) return;
            state.picker.tab = btn.getAttribute('data-picker-tab');
            state.picker.selected = null;
            renderPickerItems();
        });
        let pickerSearchTimer = null;
        let pickerSearchSeq = 0;
        const triggerPickerExternalSearch = async (showToasts = false) => {
            const q = ($('pickerSearchInput').value || '').trim();
            if (q.length < 2) {
                if (showToasts) showToast('Введите название продукта (от 2 букв) для онлайн-поиска', true);
                return;
            }
            if (/^\d+$/.test(q) && !showToasts) return;
            const mySeq = ++pickerSearchSeq;
            const btn = $('pickerExternalSearchBtn');
            state.picker.externalLoading = true;
            btn.disabled = true;
            btn.textContent = '...';
            if (state.picker.tab === 'products') renderPickerItems();
            try {
                if (showToasts) state.picker.tab = 'products';
                const found = await searchOpenFoodFactsByName(q);
                if (mySeq !== pickerSearchSeq) return;
                state.picker.externalRows = found;
                state.picker.externalLoading = false;
                renderPickerItems();
                if (showToasts) {
                    showToast(found.length > 0
                        ? `Найдено в Open Food Facts: ${found.length}`
                        : `В Open Food Facts по «${q}» новых вариантов не найдено`, found.length === 0);
                }
            } catch (err) {
                if (mySeq === pickerSearchSeq) {
                    state.picker.externalLoading = false;
                    renderPickerItems();
                    if (showToasts) showToast(err.message || 'Ошибка онлайн-поиска Open Food Facts', true);
                }
            } finally {
                btn.disabled = false;
                btn.textContent = 'Онлайн';
            }
        };

        $('pickerSearchInput').addEventListener('input', () => {
            clearTimeout(pickerSearchTimer);
            pickerSearchSeq++;
            state.picker.externalRows = [];
            state.picker.externalLoading = false;
            renderPickerItems();
            const q = ($('pickerSearchInput').value || '').trim();
            if (state.picker.tab === 'products' && q.length >= 3 && !/^\d+$/.test(q)) {
                pickerSearchTimer = setTimeout(() => triggerPickerExternalSearch(false), 450);
            }
        });
        $('pickerSearchInput').addEventListener('keydown', (e) => {
            if (e.key === 'Enter' && state.picker.tab === 'products') {
                e.preventDefault();
                clearTimeout(pickerSearchTimer);
                triggerPickerExternalSearch(true);
            }
        });
        $('pickerExternalSearchBtn').addEventListener('click', () => {
            clearTimeout(pickerSearchTimer);
            triggerPickerExternalSearch(true);
        });
        $('pickerBarcodeLookupBtn').addEventListener('click', async () => {
            const rawCode = ($('pickerSearchInput').value || '').trim() || prompt('Введите штрихкод (EAN-13 / UPC), напр. 4607025390011:', '') || '';
            const cleanCode = rawCode.replace(/\s+/g, '');
            if (cleanCode.length < 4) {
                showToast('Укажите корректный штрихкод (от 4 цифр)', true);
                return;
            }
            $('pickerSearchInput').value = cleanCode;
            const btn = $('pickerBarcodeLookupBtn');
            btn.disabled = true;
            btn.textContent = '...';
            try {
                let prod = null;
                try {
                    prod = await apiFetch(`/api/products/barcode/${encodeURIComponent(cleanCode)}`);
                } catch (_) {
                    const ext = await apiFetch(`/api/products/openfoodfacts/barcode/${encodeURIComponent(cleanCode)}`).catch(() => null);
                    if (ext) {
                        prod = await importExternalProduct(ext);
                    }
                }
                if (!prod) {
                    showToast(`Продукт со штрихкодом ${cleanCode} не найден в локальной БД и Open Food Facts`, true);
                    return;
                }
                state.picker.tab = 'products';
                openPickerFoodDetail(resolvePickerDetailModel('PRODUCT', prod.id, prod.defaultServingG || 100));
                showToast(`Найден продукт: ${prod.name}`);
            } catch (err) {
                showToast(err.message || 'Ошибка поиска по штрихкоду', true);
            } finally {
                btn.disabled = false;
                btn.textContent = 'Штрихкод';
            }
        });
        $('pickerItemsList').addEventListener('click', async (e) => {
            const offBtn = e.target.closest('[data-pick-off-idx]');
            if (offBtn) {
                const extRows = $('pickerItemsList')._extRows || [];
                const ext = extRows[Number(offBtn.getAttribute('data-pick-off-idx'))];
                if (!ext) return;
                offBtn.disabled = true;
                try {
                    const prod = await importExternalProduct(ext);
                    state.picker.externalRows = [];
                    openPickerFoodDetail(resolvePickerDetailModel('PRODUCT', prod.id, prod.defaultServingG || 100, null, true));
                } catch (err) {
                    offBtn.disabled = false;
                    showToast(err.message || 'Не удалось импортировать продукт', true);
                }
                return;
            }
            const btn = e.target.closest('[data-pick-idx]');
            if (!btn) return;
            const rows = $('pickerItemsList')._currentRows || [];
            const picked = rows[Number(btn.getAttribute('data-pick-idx'))];
            if (!picked) return;
            const detail = resolvePickerDetailModel(
                picked.itemType,
                picked.id,
                picked.defaultWeight,
                picked.historyEntry || null
            );
            openPickerFoodDetail(detail);
        });
        $('pickerConfirmBtn').addEventListener('click', async () => {
            const sel = state.picker.selected;
            const targetMeal = $('detailTargetMealSelect').value || state.picker.mealType || 'BREAKFAST';
            const weightGrams = Number($('pickerWeightInput').value.replace(',', '.'));
            if (!sel || !Number.isFinite(weightGrams) || weightGrams < 1 || weightGrams > 5000) {
                showToast('Укажите массу порции от 1 до 5000 г', true);
                return;
            }
            const now = new Date();
            const hh = String(now.getHours()).padStart(2, '0');
            const mm = String(now.getMinutes()).padStart(2, '0');
            try {
                await apiFetch('/api/diary', {
                    method: 'POST',
                    body: JSON.stringify({
                        dateIso: $('diaryDateInput').value || todayIso(),
                        timeHhMm: `${hh}:${mm}`,
                        mealType: targetMeal,
                        itemType: sel.itemType,
                        productId: sel.itemType === 'PRODUCT' ? sel.id : null,
                        recipeId: sel.itemType === 'RECIPE' ? sel.id : null,
                        weightGrams
                    })
                });
                $('foodPickerModal').classList.add('hidden');
                await Promise.all([refreshDayLogs(), refreshRecentHistory()]);
                showToast(`Добавлено в приём пищи: ${sel.name}`);
            } catch (err) { showToast(err.message, true); }
        });

        $('pickerQuickCalForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const cal = Number(($('quickCalInput').value || '').replace(',', '.'));
            if (!Number.isFinite(cal) || cal < 1 || cal > 5000) {
                showToast('Укажите калорийность от 1 до 5000 ккал', true);
                return;
            }
            const now = new Date();
            const hh = String(now.getHours()).padStart(2, '0');
            const mm = String(now.getMinutes()).padStart(2, '0');
            const name = ($('quickCalNameInput').value || '').trim() || 'Быстрые калории';
            try {
                await apiFetch('/api/diary', {
                    method: 'POST',
                    body: JSON.stringify({
                        dateIso: $('diaryDateInput').value || todayIso(),
                        timeHhMm: `${hh}:${mm}`,
                        mealType: state.picker.mealType,
                        itemType: 'QUICK',
                        itemName: name,
                        weightGrams: 100.0,
                        calories: cal,
                        protein: optNumber('quickProtInput') || 0,
                        fat: optNumber('quickFatInput') || 0,
                        carbs: optNumber('quickCarbInput') || 0,
                        fiber: optNumber('quickFiberInput') || 0
                    })
                });
                $('quickCalNameInput').value = '';
                $('quickCalInput').value = '';
                $('quickProtInput').value = '';
                $('quickFatInput').value = '';
                $('quickCarbInput').value = '';
                $('quickFiberInput').value = '';
                $('foodPickerModal').classList.add('hidden');
                await Promise.all([refreshDayLogs(), refreshRecentHistory()]);
                showToast(`Добавлено: ${name} (${Math.round(cal)} ккал)`);
            } catch (err) { showToast(err.message, true); }
        });

        $('addActivityForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const durationMin = Math.round(Number(($('actDurationInput').value || '').replace(',', '.')));
            if (!Number.isFinite(durationMin) || durationMin < 1 || durationMin > 600) {
                showToast('Укажите длительность от 1 до 600 мин', true);
                return;
            }
            try {
                await apiFetch('/api/tracking/activities', {
                    method: 'POST',
                    body: JSON.stringify({
                        dateIso: $('diaryDateInput').value || todayIso(),
                        activityType: $('actTypeSelect').value,
                        title: ($('actTitleInput').value || '').trim() || null,
                        durationMin
                    })
                });
                $('actTitleInput').value = '';
                await refreshDayLogs();
                showToast('Активность добавлена');
            } catch (err) { showToast(err.message, true); }
        });

        $('activityList').addEventListener('click', async (e) => {
            const btn = e.target.closest('[data-del-act]');
            if (!btn) return;
            try {
                await apiFetch(`/api/tracking/activities/${btn.getAttribute('data-del-act')}`, { method: 'DELETE' });
                await refreshDayLogs();
                showToast('Запись активности удалена');
            } catch (err) { showToast(err.message, true); }
        });

        $('fastingProtocolsBar').addEventListener('click', async (e) => {
            const btn = e.target.closest('[data-fast-proto]');
            if (!btn) return;
            const protocol = btn.getAttribute('data-fast-proto');
            const fastingHours = Number(btn.getAttribute('data-fast-h')) || 16;
            const eatingHours = Number(btn.getAttribute('data-eat-h')) || 8;
            const prev = state.fasting || {};
            try {
                state.fasting = await apiFetch('/api/tracking/fasting', {
                    method: 'PUT',
                    body: JSON.stringify({
                        protocol,
                        fastingHours,
                        eatingHours,
                        active: !!prev.active,
                        startedAtEpochMs: prev.startedAtEpochMs || null
                    })
                });
                renderFastingCard();
            } catch (err) { showToast(err.message, true); }
        });

        $('toggleFastingBtn').addEventListener('click', async () => {
            const f = state.fasting || { protocol: '16:8', fastingHours: 16, eatingHours: 8, active: false, startedAtEpochMs: null };
            const nextActive = !f.active;
            try {
                state.fasting = await apiFetch('/api/tracking/fasting', {
                    method: 'PUT',
                    body: JSON.stringify({
                        protocol: f.protocol,
                        fastingHours: f.fastingHours,
                        eatingHours: f.eatingHours,
                        active: nextActive,
                        startedAtEpochMs: nextActive ? Date.now() : null
                    })
                });
                renderFastingCard();
                showToast(nextActive ? `Интервальное голодание ${f.protocol} запущено` : 'Интервал голодания завершён');
            } catch (err) { showToast(err.message, true); }
        });

        $('noteMoodChips').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-mood]');
            if (!btn) return;
            const m = btn.getAttribute('data-mood');
            state.selectedMood = state.selectedMood === m ? '' : m;
            document.querySelectorAll('#noteMoodChips .mood-chip').forEach((chip) => {
                chip.classList.toggle('active', chip.getAttribute('data-mood') === state.selectedMood);
            });
        });

        $('saveDailyNoteBtn').addEventListener('click', async () => {
            try {
                const energyRaw = $('noteEnergySelect').value;
                state.dailyNote = await apiFetch('/api/tracking/notes', {
                    method: 'PUT',
                    body: JSON.stringify({
                        dateIso: $('diaryDateInput').value || todayIso(),
                        sleepHours: optNumber('noteSleepInput'),
                        energyLevel: energyRaw ? Number(energyRaw) : null,
                        mood: state.selectedMood || null,
                        noteText: $('noteTextInput').value || ''
                    })
                });
                renderDailyNote();
                showToast('Заметка за день сохранена');
            } catch (err) { showToast(err.message, true); }
        });

        const saveExactWaterMl = async (nextMl) => {
            const safeMl = Math.max(0, Math.min(5000, Math.round(Number(nextMl) || 0)));
            try {
                state.waterLogs = await apiFetch('/api/tracking/water', {
                    method: 'PUT',
                    body: JSON.stringify({ dateIso: $('diaryDateInput').value || todayIso(), amountMl: safeMl })
                });
                renderWaterBalance();
                const date = $('diaryDateInput').value || todayIso();
                state.insights = await apiFetch(`/api/diary/insights?date=${encodeURIComponent(date)}`).catch(() => state.insights);
                renderInsights();
            } catch (err) { showToast(err.message, true); }
        };

        $('subWaterBtn').addEventListener('click', () => {
            saveExactWaterMl(Math.max(0, currentWaterTotalMl() - 250));
        });
        $('addWater250Btn').addEventListener('click', () => {
            saveExactWaterMl(Math.min(5000, currentWaterTotalMl() + 250));
        });
        $('openWaterModalBtn').addEventListener('click', () => {
            $('waterModalInput').value = String(currentWaterTotalMl());
            const modal = $('waterEditModal');
            modal.classList.remove('hidden');
            bringModalToFront(modal);
        });
        $('closeWaterModalBtn').addEventListener('click', () => $('waterEditModal').classList.add('hidden'));
        $('waterEditModal').addEventListener('click', (e) => {
            if (e.target === $('waterEditModal')) $('waterEditModal').classList.add('hidden');
        });
        $('waterEditModal').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-water-delta]');
            if (!btn) return;
            const delta = Number(btn.getAttribute('data-water-delta')) || 0;
            const cur = Number($('waterModalInput').value) || 0;
            $('waterModalInput').value = String(Math.max(0, Math.min(5000, cur + delta)));
        });
        $('waterResetZeroBtn').addEventListener('click', () => {
            $('waterModalInput').value = '0';
        });
        $('waterSaveModalBtn').addEventListener('click', async () => {
            await saveExactWaterMl($('waterModalInput').value);
            $('waterEditModal').classList.add('hidden');
            showToast(`Вода обновлена: ${$('waterModalInput').value} мл`);
        });

        $('addMeasurementForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const dateIso = $('measDateInput').value || todayIso();
            const weightKg = Number($('measWeightInput').value.replace(',', '.'));
            if (!Number.isFinite(weightKg) || weightKg < 30 || weightKg > 300) {
                showToast('Укажите корректный вес (30–300 кг)', true);
                return;
            }
            try {
                await apiFetch('/api/tracking/measurements', {
                    method: 'POST',
                    body: JSON.stringify({
                        dateIso,
                        weightKg,
                        shouldersCm: optNumber('measShouldersInput'),
                        chestCm: optNumber('measChestInput'),
                        armsCm: optNumber('measArmsInput'),
                        waistCm: optNumber('measWaistInput'),
                        abdomenCm: optNumber('measAbdomenInput'),
                        hipsCm: optNumber('measHipsInput'),
                        thighCm: optNumber('measThighInput')
                    })
                });
                await refreshAllData();
                showToast('Замеры тела и вес сохранены в PostgreSQL');
            } catch (err) { showToast(err.message, true); }
        });

        $('measurementsList').addEventListener('click', async (e) => {
            const btn = e.target.closest('[data-del-meas]');
            if (!btn) return;
            try {
                await apiFetch(`/api/tracking/measurements/${btn.getAttribute('data-del-meas')}`, { method: 'DELETE' });
                await refreshAllData();
                showToast('Замер удалён');
            } catch (err) { showToast(err.message, true); }
        });

        const renderCatalogOffBox = () => {
            const box = $('catalogOffResultsBox');
            const rows = state.catalogOffRows || [];
            if (rows.length === 0) {
                box.classList.add('hidden');
                box.innerHTML = '';
                return;
            }
            box.classList.remove('hidden');
            box.innerHTML = rows.map((ext, idx) => `
                <button type="button" class="picker-item picker-item--off" data-catalog-off-idx="${idx}">
                    <div>
                        <div><strong>${escapeHtml(ext.name)}</strong></div>
                        <div class="small muted">Open Food Facts • ${ext.caloriesPer100g} ккал/100 г • Б ${ext.proteinPer100g} / Ж ${ext.fatPer100g} / У ${ext.carbsPer100g}${ext.barcode ? ` • ${escapeHtml(ext.barcode)}` : ''}</div>
                    </div>
                    <span class="pill">+ В справочник</span>
                </button>
            `).join('');
        };

        let catalogSearchTimer = null;
        let catalogSearchSeq = 0;
        const triggerCatalogExternalSearch = async (showToasts = false) => {
            const q = ($('productSearchInput').value || '').trim();
            if (q.length < 2) {
                if (showToasts) showToast('Введите название продукта (от 2 букв) в строку поиска', true);
                return;
            }
            if (/^\d+$/.test(q) && !showToasts) return;
            const mySeq = ++catalogSearchSeq;
            const btn = $('catalogOffSearchBtn');
            btn.disabled = true;
            btn.textContent = '...';
            try {
                const found = await searchOpenFoodFactsByName(q);
                if (mySeq !== catalogSearchSeq) return;
                state.catalogOffRows = found;
                renderCatalogOffBox();
                if (showToasts) {
                    showToast(found.length > 0 ? `Найдено в Open Food Facts: ${found.length}` : 'Новых вариантов в Open Food Facts не найдено', found.length === 0);
                }
            } catch (err) {
                if (mySeq === catalogSearchSeq && showToasts) {
                    showToast(err.message || 'Ошибка онлайн-поиска Open Food Facts', true);
                }
            } finally {
                btn.disabled = false;
                btn.textContent = 'Онлайн-поиск';
            }
        };

        $('productSearchInput').addEventListener('input', () => {
            clearTimeout(catalogSearchTimer);
            catalogSearchSeq++;
            const q = ($('productSearchInput').value || '').trim();
            if (!q) {
                state.catalogOffRows = [];
                renderCatalogOffBox();
            }
            renderProductsTable();
            if (q.length >= 3 && !/^\d+$/.test(q)) {
                catalogSearchTimer = setTimeout(() => triggerCatalogExternalSearch(false), 500);
            }
        });
        $('catalogOffSearchBtn').addEventListener('click', () => {
            clearTimeout(catalogSearchTimer);
            triggerCatalogExternalSearch(true);
        });
        $('catalogOffResultsBox').addEventListener('click', async (e) => {
            const btn = e.target.closest('[data-catalog-off-idx]');
            if (!btn) return;
            const ext = (state.catalogOffRows || [])[Number(btn.getAttribute('data-catalog-off-idx'))];
            if (!ext) return;
            btn.disabled = true;
            try {
                const prod = await importExternalProduct(ext);
                state.catalogOffRows = (state.catalogOffRows || []).filter((x) => x !== ext);
                renderCatalogOffBox();
                showToast(`Сохранено в справочник: ${prod.name}`);
            } catch (err) {
                btn.disabled = false;
                showToast(err.message || 'Не удалось сохранить продукт', true);
            }
        });
        $('productCategoryFilter').addEventListener('change', renderProductsTable);
        $('productsTableBody').addEventListener('click', (e) => {
            const favBtn = e.target.closest('[data-fav-product]');
            if (favBtn) toggleFavoriteProduct(favBtn.getAttribute('data-fav-product'));
        });
        $('onlyFavFilter').addEventListener('change', renderRecipes);

        $('recipesList').addEventListener('click', async (e) => {
            const favBtn = e.target.closest('[data-fav-recipe]');
            if (favBtn) {
                try {
                    await apiFetch(`/api/recipes/${favBtn.getAttribute('data-fav-recipe')}/favorite`, { method: 'PATCH' });
                    await refreshAllData();
                } catch (err) { showToast(err.message, true); }
                return;
            }
            const delBtn = e.target.closest('[data-del-recipe]');
            if (delBtn) {
                try {
                    await apiFetch(`/api/recipes/${delBtn.getAttribute('data-del-recipe')}`, { method: 'DELETE' });
                    await refreshAllData();
                    showToast('Рецепт удалён');
                } catch (err) { showToast(err.message, true); }
            }
        });

        $('addBuilderIngBtn').addEventListener('click', openIngPickerModal);
        $('closeIngPickerBtn').addEventListener('click', () => $('ingPickerModal').classList.add('hidden'));
        $('ingPickerModal').addEventListener('click', (e) => {
            if (e.target === $('ingPickerModal')) $('ingPickerModal').classList.add('hidden');
        });
        $('ingPickerTabBar').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-ing-tab]');
            if (!btn) return;
            state.ingPicker.tab = btn.getAttribute('data-ing-tab');
            state.ingPicker.selected = null;
            $('ingPickerConfirmBox').classList.add('hidden');
            renderIngPickerItems();
        });
        let ingSearchTimer = null;
        let ingSearchSeq = 0;
        const triggerIngExternalSearch = async (showToasts = false) => {
            const q = ($('ingPickerSearchInput').value || '').trim();
            if (q.length < 2) {
                if (showToasts) showToast('Введите название ингредиента (от 2 букв)', true);
                return;
            }
            if (/^\d+$/.test(q) && !showToasts) return;
            const mySeq = ++ingSearchSeq;
            const btn = $('ingPickerOffSearchBtn');
            state.ingPicker.externalLoading = true;
            btn.disabled = true;
            btn.textContent = '...';
            renderIngPickerItems();
            try {
                const found = await searchOpenFoodFactsByName(q);
                if (mySeq !== ingSearchSeq) return;
                state.ingPicker.externalRows = found;
                state.ingPicker.externalLoading = false;
                renderIngPickerItems();
                if (showToasts && found.length === 0) showToast('В Open Food Facts новых вариантов не найдено', true);
            } catch (err) {
                if (mySeq === ingSearchSeq) {
                    state.ingPicker.externalLoading = false;
                    renderIngPickerItems();
                    if (showToasts) showToast(err.message || 'Ошибка онлайн-поиска Open Food Facts', true);
                }
            } finally {
                btn.disabled = false;
                btn.textContent = 'Онлайн';
            }
        };

        $('ingPickerSearchInput').addEventListener('input', () => {
            clearTimeout(ingSearchTimer);
            ingSearchSeq++;
            state.ingPicker.externalRows = [];
            state.ingPicker.externalLoading = false;
            renderIngPickerItems();
            const q = ($('ingPickerSearchInput').value || '').trim();
            if (q.length >= 3 && !/^\d+$/.test(q)) {
                ingSearchTimer = setTimeout(() => triggerIngExternalSearch(false), 450);
            }
        });
        $('ingPickerOffSearchBtn').addEventListener('click', () => {
            clearTimeout(ingSearchTimer);
            triggerIngExternalSearch(true);
        });
        $('ingPickerItemsList').addEventListener('click', async (e) => {
            const favBtn = e.target.closest('[data-picker-fav]');
            if (favBtn) {
                e.stopPropagation();
                toggleFavoriteProduct(favBtn.getAttribute('data-picker-fav'));
                return;
            }
            const offRow = e.target.closest('[data-ing-off-idx]');
            if (offRow) {
                const extRows = $('ingPickerItemsList')._extRows || [];
                const ext = extRows[Number(offRow.getAttribute('data-ing-off-idx'))];
                if (!ext) return;
                try {
                    const prod = await importExternalProduct(ext);
                    state.ingPicker.externalRows = [];
                    state.ingPicker.selected = prod;
                    $('ingPickerSelectedLabel').textContent = `Импортирован: ${prod.name}`;
                    $('ingPickerWeightInput').value = prod.defaultServingG || 100;
                    $('ingPickerConfirmBox').classList.remove('hidden');
                    renderIngPickerItems();
                    showToast(`Добавлено в справочник: ${prod.name}`);
                } catch (err) {
                    showToast(err.message || 'Не удалось импортировать продукт', true);
                }
                return;
            }
            const row = e.target.closest('[data-ing-pick-idx]');
            if (!row) return;
            const rows = $('ingPickerItemsList')._rows || [];
            const prod = rows[Number(row.getAttribute('data-ing-pick-idx'))];
            if (!prod) return;
            state.ingPicker.selected = prod;
            $('ingPickerSelectedLabel').textContent = `Ингредиент: ${prod.name}`;
            $('ingPickerWeightInput').value = prod.defaultServingG || 100;
            $('ingPickerConfirmBox').classList.remove('hidden');
            renderIngPickerItems();
        });
        $('ingPickerConfirmBtn').addEventListener('click', () => {
            const prod = state.ingPicker.selected;
            const grams = Number($('ingPickerWeightInput').value.replace(',', '.'));
            if (!prod || !Number.isFinite(grams) || grams < 1 || grams > 5000) {
                showToast('Укажите массу ингредиента от 1 до 5000 г', true);
                return;
            }
            const existing = state.builderRows.find((r) => Number(r.productId) === Number(prod.id));
            if (existing) {
                existing.weightGrams = grams;
            } else {
                state.builderRows.push({ productId: Number(prod.id), weightGrams: grams });
            }
            recordRecentProduct(prod.id);
            $('ingPickerModal').classList.add('hidden');
            renderBuilderRows();
        });

        $('builderKcalModeSwitch').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-kbju-mode]');
            if (!btn) return;
            state.builderKbjuMode = btn.getAttribute('data-kbju-mode');
            updateBuilderPreview();
        });

        $('builderIngredientsWrap').addEventListener('input', (e) => {
            const inp = e.target.closest('[data-ing-grams]');
            if (inp) {
                const idx = Number(inp.getAttribute('data-ing-grams'));
                if (state.builderRows[idx]) {
                    const g = Number(inp.value) || 0;
                    state.builderRows[idx].weightGrams = g;
                    const p = state.products.find((item) => Number(item.id) === Number(state.builderRows[idx].productId));
                    const kcalEl = inp.closest('.builder-ing-card')?.querySelector('.muted');
                    if (kcalEl && p) kcalEl.textContent = `${((p.caloriesPer100g * g) / 100).toFixed(0)} ккал`;
                    updateBuilderPreview();
                }
            }
        });
        $('builderIngredientsWrap').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-ing-remove]');
            if (btn) {
                state.builderRows.splice(Number(btn.getAttribute('data-ing-remove')), 1);
                renderBuilderRows();
            }
        });

        $('recipeBuilderForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const name = $('recNameInput').value.trim();
            if (name.length < 2) {
                showToast('Введите название блюда (минимум 2 символа)', true);
                return;
            }
            if (state.builderRows.length === 0) {
                showToast('Добавьте хотя бы один ингредиент через кнопку «+ Добавить»', true);
                return;
            }
            try {
                await apiFetch('/api/recipes', {
                    method: 'POST',
                    body: JSON.stringify({
                        name,
                        description: $('recDescInput').value.trim(),
                        categoryId: Number($('recCatSelect').value),
                        servingsCount: 1,
                        cookingTimeMin: Number($('recTimeInput').value) || 15,
                        ingredients: state.builderRows.map((r) => ({
                            productId: Number(r.productId),
                            weightGrams: Number(r.weightGrams)
                        }))
                    })
                });
                $('recNameInput').value = '';
                $('recDescInput').value = '';
                state.builderRows = [];
                await refreshAllData();
                showToast('Блюдо создано, КБЖУ рассчитаны автоматически');
            } catch (err) { showToast(err.message, true); }
        });

        $('toggleRenameBtn').addEventListener('click', () => {
            $('renameRow').classList.toggle('hidden');
        });

        $('saveRenameBtn').addEventListener('click', async () => {
            const newName = $('profName').value.trim();
            if (newName.length < 2) {
                showToast('Имя должно содержать минимум 2 символа', true);
                return;
            }
            await submitProfileUpdate(newName);
            $('renameRow').classList.add('hidden');
        });

        async function submitProfileUpdate(fullNameOverride = null) {
            const parseNum = (id) => Number(String($(id).value || '').trim().replace(',', '.'));
            const heightCm = Math.round(parseNum('profHeight'));
            const weightKg = parseNum('profWeight');
            const targetWeightKg = parseNum('profTargetWeight');
            const birthDateIso = ($('profBirth').value || '').trim();
            const nameVal = (fullNameOverride || $('profName').value || state.user.fullName).trim();
            const goal = $('profGoal').value;
            const recalc = $('profRecalcCheck').checked;
            const statusBox = $('profileFormStatus');

            if (
                nameVal.length < 2 ||
                !/^\d{4}-\d{2}-\d{2}$/.test(birthDateIso) ||
                !Number.isFinite(heightCm) || heightCm < 100 || heightCm > 250 ||
                !Number.isFinite(weightKg) || weightKg < 30 || weightKg > 300 ||
                !Number.isFinite(targetWeightKg) || targetWeightKg < 30 || targetWeightKg > 300
            ) {
                const msg = 'Проверьте дату рождения, рост (100–250 см), вес и цель (30–300 кг)';
                statusBox.textContent = msg;
                statusBox.classList.remove('hidden');
                showToast(msg, true);
                return;
            }
            try {
                await apiFetch('/api/profile/me', {
                    method: 'PUT',
                    body: JSON.stringify({
                        fullName: nameVal,
                        gender: $('profGender').value,
                        birthDateIso,
                        heightCm,
                        weightKg,
                        targetWeightKg,
                        goal,
                        activityLevel: $('profActivity').value,
                        recalculateTargets: recalc
                    })
                });
                await refreshAllData();
                const u = state.user;
                const bmiText = $('bmiValueLabel').textContent;
                let msg = `Сохранено: ИМТ ${bmiText} • ${u.dailyCaloriesTarget} ккал/день (Б ${u.proteinTargetG} / Ж ${u.fatTargetG} / У ${u.carbsTargetG})`;
                if (targetWeightKg < weightKg - 0.5 && goal === 'MAINTAIN') {
                    msg += '. Подсказка: цель по весу ниже текущего — для дефицита калорий выберите «Похудеть» в поле «Цель».';
                } else if (targetWeightKg > weightKg + 0.5 && goal !== 'GAIN_MUSCLE') {
                    msg += '. Подсказка: цель по весу выше текущего — для набора выберите «Набрать массу» в поле «Цель».';
                }
                statusBox.textContent = msg;
                statusBox.classList.remove('hidden');
                showToast('Параметры тела и суточные нормы обновлены');
            } catch (err) {
                statusBox.textContent = err.message;
                statusBox.classList.remove('hidden');
                showToast(err.message, true);
            }
        }

        $('profileForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            await submitProfileUpdate();
        });

        $('manualTargetsForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const dailyCaloriesTarget = Number($('tgtCaloriesInput').value);
            const waterTargetMl = Number($('tgtWaterInput').value);
            const proteinPct = Number($('tgtProtPctInput').value);
            const fatPct = Number($('tgtFatPctInput').value);
            const carbsPct = Number($('tgtCarbPctInput').value);
            if (dailyCaloriesTarget < 1000 || dailyCaloriesTarget > 6000 || waterTargetMl < 1000 || waterTargetMl > 5000) {
                showToast('Калории должны быть 1000–6000, вода 1000–5000 мл', true);
                return;
            }
            if (proteinPct + fatPct + carbsPct !== 100) {
                showToast(`Сумма процентов Б+Ж+У должна быть 100% (сейчас ${proteinPct + fatPct + carbsPct}%)`, true);
                return;
            }
            try {
                await apiFetch('/api/profile/targets', {
                    method: 'PUT',
                    body: JSON.stringify({ dailyCaloriesTarget, proteinPct, fatPct, carbsPct, waterTargetMl })
                });
                await refreshAllData();
                showToast('Ручные нормы КБЖУ и воды применены');
            } catch (err) { showToast(err.message, true); }
        });

        $('notifAddWaterTimeBtn').addEventListener('click', () => {
            const list = state._notifWaterTimes || ['12:00'];
            if (list.length >= 12) return;
            const lastHour = Number((list[list.length - 1] || '12:00').split(':')[0]) || 12;
            const nextHour = String((lastHour + 2) % 24).padStart(2, '0');
            list.push(`${nextHour}:00`);
            state._notifWaterTimes = list;
            renderNotifWaterTimes();
        });
        $('notifWaterTimesList').addEventListener('input', (e) => {
            const inp = e.target.closest('[data-water-time-idx]');
            if (!inp) return;
            state._notifWaterTimes[Number(inp.getAttribute('data-water-time-idx'))] = inp.value;
        });
        $('notifWaterTimesList').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-del-water-time]');
            if (!btn) return;
            const idx = Number(btn.getAttribute('data-del-water-time'));
            if (state._notifWaterTimes.length > 1) {
                state._notifWaterTimes.splice(idx, 1);
                renderNotifWaterTimes();
            }
        });
        $('notifBrowserTestBtn').addEventListener('click', async () => {
            if ('Notification' in window && Notification.permission === 'default') {
                await Notification.requestPermission().catch(() => {});
            }
            notifyUser('CalorieCalc', 'Напоминания настроены и активны!');
        });
        $('notificationsForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                if ('Notification' in window && Notification.permission === 'default') {
                    Notification.requestPermission().catch(() => {});
                }
                const payload = collectNotificationPayload();
                state.notifications = await apiFetch('/api/notifications/preferences', {
                    method: 'PUT',
                    body: JSON.stringify(payload)
                });
                renderNotificationsForm();
                showToast('Настройки уведомлений сохранены');
            } catch (err) { showToast(err.message, true); }
        });

        $('downloadXlsxBtn').addEventListener('click', () => downloadReport('xlsx'));
        $('downloadPdfBtn').addEventListener('click', () => downloadReport('pdf'));
        $('sendEmailBtn').addEventListener('click', async () => {
            try {
                const date = $('emailDateInput').value || todayIso();
                const res = await apiFetch(`/api/notifications/send-digest?date=${encodeURIComponent(date)}`, { method: 'POST' });
                const box = $('emailStatusBox');
                box.textContent = `${res.deliveryMode}: ${res.message} (${res.recipientEmail})`;
                box.classList.remove('hidden');
                showToast(res.message);
            } catch (err) { showToast(err.message, true); }
        });

        $('adminUsersBody').addEventListener('click', async (e) => {
            const roleBtn = e.target.closest('[data-toggle-role]');
            const blockBtn = e.target.closest('[data-toggle-block]');
            const btn = roleBtn || blockBtn;
            if (!btn) return;
            const id = btn.getAttribute(roleBtn ? 'data-toggle-role' : 'data-toggle-block');
            const curRole = btn.getAttribute('data-cur-role');
            const curActive = btn.getAttribute('data-cur-active') === 'true';
            const nextRole = roleBtn ? (curRole === 'ADMIN' ? 'USER' : 'ADMIN') : curRole;
            const nextActive = blockBtn ? !curActive : curActive;
            try {
                await apiFetch(`/api/admin/users/${id}`, {
                    method: 'PUT',
                    body: JSON.stringify({ role: nextRole, isActive: nextActive })
                });
                await refreshAdminUsers();
                showToast('Данные пользователя обновлены');
            } catch (err) { showToast(err.message, true); }
        });

        $('adminProductForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const name = $('admProdName').value.trim();
            if (name.length < 2) {
                showToast('Введите название продукта (от 2 символов)', true);
                return;
            }
            try {
                await apiFetch('/api/admin/products', {
                    method: 'POST',
                    body: JSON.stringify({
                        name,
                        categoryId: Number($('admProdCat').value),
                        caloriesPer100g: Number($('admProdCal').value),
                        proteinPer100g: Number($('admProdProt').value),
                        fatPer100g: Number($('admProdFat').value),
                        carbsPer100g: Number($('admProdCarbs').value),
                        fiberPer100g: 0.0,
                        defaultServingG: Number($('admProdServing').value) || 100
                    })
                });
                $('admProdName').value = '';
                await refreshAllData();
                showToast('Продукт добавлен в справочник PostgreSQL');
            } catch (err) { showToast(err.message, true); }
        });
    }

    function startWebNotificationTicker() {
        setInterval(() => {
            const n = state.notifications;
            if (!state.token || !n) return;
            const now = new Date();
            const hhMm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
            const isoDay = now.getDay() === 0 ? 7 : now.getDay();
            const stamp = `${todayIso()}_${hhMm}`;

            const maybeFire = (key, title, body) => {
                const fullKey = `${key}_${stamp}`;
                if (state.firedNotifKeys.has(fullKey)) return;
                state.firedNotifKeys.add(fullKey);
                notifyUser(title, body);
            };

            if (n.breakfastEnabled && n.breakfastTime === hhMm) maybeFire('bf', 'Завтрак', 'Пора внести завтрак в дневник питания');
            if (n.snackEnabled && n.snackTime === hhMm) maybeFire('sn', 'Перекус', 'Не забудьте отметить перекус');
            if (n.lunchEnabled && n.lunchTime === hhMm) maybeFire('ln', 'Обед', 'Пора обедать — запишите приём пищи');
            if (n.dinnerEnabled && n.dinnerTime === hhMm) maybeFire('dn', 'Ужин', 'Пора ужинать — запишите приём пищи');
            if (n.waterEnabled && Array.isArray(n.waterTimes) && n.waterTimes.includes(hhMm)) {
                maybeFire(`wt_${hhMm}`, 'Вода', 'Выпейте стакан воды (250 мл)');
            }
            if (n.activityEnabled && n.activityTime === hhMm) maybeFire('act', 'Активность', 'Время физической активности');
            if (n.weighInEnabled && Number(n.weighInDayOfWeek) === isoDay && n.weighInTime === hhMm) {
                maybeFire('wg', 'Вес', 'Время обновить вес и замеры тела');
            }
        }, 25000);
    }

    async function bootstrap() {
        applyThemeMode(localStorage.getItem('caloriecalc_theme_mode') || localStorage.getItem('caloriecalc_theme') || 'system');
        bindEvents();
        startWebNotificationTicker();
        setInterval(() => {
            if (state.token && state.fasting && state.fasting.active) {
                renderFastingCard();
            }
        }, 1000);
        if (state.token) {
            try {
                state.user = await apiFetch('/api/profile/me');
                await enterApp();
                return;
            } catch (_) {
                logout(false);
            }
        }
    }

    bootstrap();
})();
