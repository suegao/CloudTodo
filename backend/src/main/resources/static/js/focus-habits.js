/* 番茄钟与习惯打卡：Web 真实功能，接入 REST 与现有 sync 缓存。 */
(function () {
  'use strict';

  const TIMER_KEY = 'ct_focus_timer_v1';
  const SETTINGS_KEY = 'ct_focus_settings_v1';
  const OUTBOX_KEY = 'ct_focus_outbox_v1';
  const MODE_LABELS = { focus: '专注', short: '短休息', long: '长休息' };
  const HABIT_ICONS = ['📚', '💧', '🏃', '🧘', '✍️', '🌱', '🛌', '🎧', '🥗', '🧹'];
  const HABIT_COLORS = ['#3b6fd4', '#107c10', '#d13438', '#ffb900', '#8764b8', '#00b7c3', '#e86a92'];
  const $id = (id) => document.getElementById(id);
  const taskMain = $id('task-list').closest('main');
  const detailPanel = $id('detail-panel');
  const focusView = $id('focus-view');
  const habitsView = $id('habits-view');

  function readJson(key, fallback) {
    try { return JSON.parse(localStorage.getItem(key)) || fallback; } catch (_) { return fallback; }
  }

  function writeJson(key, value) {
    try { localStorage.setItem(key, JSON.stringify(value)); } catch (_) { /* 存储不可用时保留内存状态 */ }
  }

  function uuid() {
    if (window.crypto && typeof window.crypto.randomUUID === 'function') return window.crypto.randomUUID();
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
      const r = Math.random() * 16 | 0;
      const v = c === 'x' ? r : (r & 0x3) | 0x8;
      return v.toString(16);
    });
  }

  const settings = Object.assign({ focus: 25, short: 5, long: 15 }, readJson(SETTINGS_KEY, {}));
  const defaultTimer = {
    mode: 'focus', totalSeconds: settings.focus * 60, remainingSeconds: settings.focus * 60,
    running: false, endAt: null, startedAt: null, taskId: '', noiseEnabled: false,
  };
  const timer = Object.assign({}, defaultTimer, readJson(TIMER_KEY, {}));
  let outbox = readJson(OUTBOX_KEY, []);
  if (!Array.isArray(outbox)) outbox = [];
  let ticker = null;
  let flushing = false;
  let audioContext = null;
  let noiseSource = null;
  let noiseGain = null;
  let habitEditId = null;
  let habitIcon = HABIT_ICONS[0];
  let habitColor = HABIT_COLORS[0];

  function saveTimer() { writeJson(TIMER_KEY, timer); }
  function saveOutbox() { writeJson(OUTBOX_KEY, outbox); }
  function durationFor(mode) { return Math.max(1, Math.min(120, Number(settings[mode]) || 1)) * 60; }
  function elapsedSeconds() { return Math.max(0, timer.totalSeconds - timer.remainingSeconds); }
  function formatClock(seconds) {
    const safe = Math.max(0, Math.ceil(seconds));
    return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`;
  }
  function formatMinutes(seconds) {
    // 与 Android 的 formatMinutes 一致：向下取整，不足 1 分钟单独提示
    const mins = Math.floor(seconds / 60);
    return mins > 0 ? `${mins} 分钟` : '不足 1 分钟';
  }
  function activeHabits() { return [...state.habits.values()].filter((h) => !h.deleted && !h.archived); }
  function archivedHabits() { return [...state.habits.values()].filter((h) => !h.deleted && h.archived); }
  function habitById(id) { return state.habits.get(id); }
  function habitColorValue(color) {
    return typeof color === 'string' && /^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$/.test(color) ? color : '#3b6fd4';
  }
  function isChecked(habit, date = todayStr()) {
    return [...state.habitCheckins.values()].some((c) => !c.deleted && c.habitId === habit.id && c.checkinDate === date && c.completed);
  }
  function streak(habit) {
    let cursor = isChecked(habit, todayStr()) ? todayStr() : addDaysStr(todayStr(), -1);
    let count = 0;
    while (isChecked(habit, cursor)) { count += 1; cursor = addDaysStr(cursor, -1); }
    return count;
  }

  function showFeature(name) {
    state.feature = name;
    state.selectedTaskId = null;
    renderAll();
  }

  function renderFeatureState() {
    const feature = state.feature;
    const task = state.selectedTaskId ? state.tasks.get(state.selectedTaskId) : null;
    taskMain.classList.toggle('hidden', !!feature);
    detailPanel.classList.toggle('hidden', !!feature || !task || task.deleted || task.purged);
    focusView.classList.toggle('hidden', feature !== 'focus');
    habitsView.classList.toggle('hidden', feature !== 'habits');
    document.querySelectorAll('.feature-nav-item').forEach((b) => {
      const active = b.dataset.feature === feature;
      b.classList.toggle('active', active);
      if (active) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current');
    });
    if (feature === 'focus') { populateTaskSelect(); renderFocus(); renderFocusStats(); }
    if (feature === 'habits') renderHabits();
  }

  function populateTaskSelect() {
    const select = $id('focus-task-select');
    const current = timer.taskId || '';
    const tasks = liveTasks().filter((t) => !t.completed);
    select.innerHTML = '<option value="">不关联任务</option>' + tasks.map((t) =>
      `<option value="${attr(t.id)}">${escapeHtml(t.title)}</option>`).join('');
    select.value = tasks.some((t) => t.id === current) ? current : '';
    timer.taskId = select.value;
  }

  function startNoise() {
    if (noiseSource) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    audioContext = audioContext || new AudioCtx();
    if (audioContext.state === 'suspended') audioContext.resume();
    const buffer = audioContext.createBuffer(1, audioContext.sampleRate * 2, audioContext.sampleRate);
    const data = buffer.getChannelData(0);
    for (let i = 0; i < data.length; i += 1) data[i] = Math.random() * 2 - 1;
    noiseSource = audioContext.createBufferSource();
    noiseGain = audioContext.createGain();
    noiseSource.buffer = buffer;
    noiseSource.loop = true;
    noiseGain.gain.value = 0.035;
    noiseSource.connect(noiseGain).connect(audioContext.destination);
    noiseSource.start();
  }

  function stopNoise() {
    if (noiseSource) {
      try { noiseSource.stop(); } catch (_) { /* 已停止 */ }
      noiseSource.disconnect();
      noiseSource = null;
    }
    if (noiseGain) { noiseGain.disconnect(); noiseGain = null; }
  }

  function syncNoise() {
    const shouldPlay = timer.running && timer.mode === 'focus' && timer.noiseEnabled;
    if (shouldPlay) startNoise(); else stopNoise();
  }

  function ensureTicker() {
    if (ticker) return;
    ticker = setInterval(() => {
      if (!timer.running || !timer.endAt) return;
      timer.remainingSeconds = Math.max(0, Math.ceil((timer.endAt - Date.now()) / 1000));
      if (timer.remainingSeconds <= 0) completeTimer();
      else { updateTimerDisplay(); saveTimer(); }
    }, 250);
  }

  function startTimer() {
    if (timer.running) return;
    if (timer.remainingSeconds <= 0) {
      timer.remainingSeconds = durationFor(timer.mode);
      timer.startedAt = null;
    }
    if (!timer.startedAt) timer.startedAt = new Date().toISOString();
    timer.running = true;
    timer.endAt = Date.now() + timer.remainingSeconds * 1000;
    ensureTicker();
    syncNoise();
    renderFocus();
    saveTimer();
  }

  function pauseTimer() {
    if (!timer.running) return;
    timer.remainingSeconds = Math.max(0, Math.ceil((timer.endAt - Date.now()) / 1000));
    timer.running = false;
    timer.endAt = null;
    stopNoise();
    renderFocus();
    saveTimer();
  }

  function resetTimer(mode = timer.mode) {
    timer.mode = mode;
    timer.totalSeconds = durationFor(mode);
    timer.remainingSeconds = timer.totalSeconds;
    timer.running = false;
    timer.endAt = null;
    timer.startedAt = null;
    if (mode !== 'focus') timer.noiseEnabled = false;
    stopNoise();
    renderFocus();
    saveTimer();
  }

  function changeMode(mode) {
    if (timer.running) { toast('请先暂停或结束当前计时', 'error'); return; }
    resetTimer(mode);
  }

  function taskSnapshot(taskId) {
    const task = taskId ? state.tasks.get(taskId) : null;
    return task ? task.title : '自由专注';
  }

  function addFocusSession(status) {
    const actual = status === 'COMPLETED' ? timer.totalSeconds : elapsedSeconds();
    if (actual < 1) return;
    const startedAt = timer.startedAt || new Date(Date.now() - actual * 1000).toISOString();
    const startDate = new Date(startedAt);
    const focusDate = `${startDate.getFullYear()}-${String(startDate.getMonth() + 1).padStart(2, '0')}-${String(startDate.getDate()).padStart(2, '0')}`;
    const payload = {
      id: uuid(), taskId: timer.taskId || null, focusDate,
      startedAt, endedAt: new Date().toISOString(),
      plannedDurationSeconds: timer.totalSeconds, actualDurationSeconds: actual, status,
    };
    outbox.push(payload);
    saveOutbox();
    upsert(state.focusSessions, Object.assign({}, payload, { taskTitle: taskSnapshot(payload.taskId), local: true }));
    renderFocusStats();
    flushFocusOutbox();
  }

  async function flushFocusOutbox() {
    if (flushing || !state.online || !state.token || !outbox.length) return;
    flushing = true;
    try {
      while (outbox.length) {
        const payload = outbox[0];
        try {
          const saved = await api('/api/focus/sessions', { method: 'POST', body: JSON.stringify(payload) });
          upsert(state.focusSessions, saved);
          outbox.shift();
          saveOutbox();
        } catch (e) {
          if (e.status === 409) {
            await syncNow(true, true);
            outbox.shift();
            saveOutbox();
          } else {
            break;
          }
        }
      }
    } finally {
      flushing = false;
      if (state.feature === 'focus') renderFocusStats();
    }
  }

  function completeTimer() {
    if (!timer.running) return;
    timer.running = false;
    timer.remainingSeconds = 0;
    timer.endAt = null;
    stopNoise();
    if (timer.mode === 'focus') {
      addFocusSession('COMPLETED');
      toast('专注完成，已保存记录', 'success');
      try {
        if ('Notification' in window && Notification.permission === 'granted') {
          new Notification('专注完成', { body: '休息一下吧，本次专注已记录。' });
        }
      } catch (_) { /* 浏览器可能限制通知 */ }
    } else {
      toast('休息结束', 'success');
    }
    renderFocus();
    renderFocusStats();
    saveTimer();
  }

  function requestEndTimer() {
    if (!timer.running && (timer.remainingSeconds === timer.totalSeconds || timer.remainingSeconds <= 0)) return;
    if (timer.mode !== 'focus' || elapsedSeconds() < 1) { resetTimer(); return; }
    $id('focus-elapsed').textContent = formatMinutes(elapsedSeconds());
    showModal($id('focus-end-modal'));
  }

  function saveStoppedTimer() {
    addFocusSession('STOPPED');
    hideModal($id('focus-end-modal'));
    resetTimer();
    renderFocusStats();
    toast('已保存提前结束记录', 'success');
  }

  function discardTimer() {
    hideModal($id('focus-end-modal'));
    resetTimer();
    toast('已丢弃本次专注');
  }

  function updateTimerDisplay() {
    $id('focus-time').textContent = formatClock(timer.remainingSeconds);
    $id('focus-state').textContent = timer.running ? '正在进行' : timer.remainingSeconds <= 0 ? '已完成' : timer.remainingSeconds < timer.totalSeconds ? '已暂停' : '准备开始';
    $id('focus-toggle').textContent = timer.running ? '暂停' : timer.remainingSeconds < timer.totalSeconds && timer.remainingSeconds > 0 ? '继续' : timer.remainingSeconds <= 0 ? '再来一次' : timer.mode === 'focus' ? '开始专注' : '开始休息';
    $id('focus-end').classList.toggle('hidden', !timer.running && (timer.remainingSeconds === timer.totalSeconds || timer.remainingSeconds <= 0));
    $id('focus-noise').checked = timer.noiseEnabled;
    $id('focus-noise').disabled = timer.mode !== 'focus';
    $id('focus-noise-state').textContent = timer.noiseEnabled && timer.mode === 'focus' ? (timer.running ? '播放中' : '已开启') : '关闭';
    const progress = timer.totalSeconds > 0 ? (1 - timer.remainingSeconds / timer.totalSeconds) * 360 : 0;
    $id('focus-ring').style.setProperty('--progress', `${progress}deg`);
  }

  function renderFocus() {
    document.querySelectorAll('[data-focus-mode]').forEach((b) => b.classList.toggle('active', b.dataset.focusMode === timer.mode));
    $id('focus-task-select').disabled = timer.mode !== 'focus';
    updateTimerDisplay();
  }

  function renderFocusStats() {
    const sessions = [...state.focusSessions.values()].filter((s) => !s.deleted);
    const today = todayStr();
    const todaySessions = sessions.filter((s) => s.focusDate === today);
    const todaySeconds = todaySessions.reduce((sum, s) => sum + s.actualDurationSeconds, 0);
    // 与 Android 端「今日专注」口径一致：按整分钟向下取整
    $id('focus-today-minutes').textContent = `${Math.floor(todaySeconds / 60)} 分钟`;
    $id('focus-today-count').textContent = `${todaySessions.filter((s) => s.status === 'COMPLETED').length} 个`;
    const days = Array.from({ length: 7 }, (_, i) => addDaysStr(today, i - 6));
    const values = days.map((date) => Math.round(sessions.filter((s) => s.focusDate === date).reduce((sum, s) => sum + s.actualDurationSeconds, 0) / 60));
    const max = Math.max(25, ...values);
    $id('focus-chart').innerHTML = days.map((date, i) => {
      const label = date.slice(5).replace('-', '/');
      return `<div class="focus-bar-item ${date === today ? 'today' : ''}" title="${label}：${values[i]} 分钟"><div class="focus-bar-track"><div class="focus-bar" style="height:${Math.max(3, values[i] / max * 100)}%"></div></div><span class="focus-bar-label">${label}</span></div>`;
    }).join('');
    const recent = [...sessions].sort((a, b) => (b.startedAt || '').localeCompare(a.startedAt || '')).slice(0, 8);
    $id('focus-history').innerHTML = recent.length ? recent.map((s) => `<div class="focus-history-row"><span class="focus-history-title">${escapeHtml(s.taskTitle || '自由专注')}</span><span class="focus-history-meta">${escapeHtml(s.focusDate.slice(5))} · ${formatMinutes(s.actualDurationSeconds)} · ${s.status === 'COMPLETED' ? '完成' : '提前结束'}</span></div>`).join('') : '<div class="focus-empty">还没有专注记录</div>';
  }

  function habitRow(habit) {
    const done = isChecked(habit);
    const count = streak(habit);
    return `<div class="habit-row ${done ? 'done' : ''}" data-habit-row="${attr(habit.id)}">
      <button class="habit-check" type="button" data-habit-toggle="${attr(habit.id)}" aria-label="${done ? '取消打卡' : '打卡'}" ${habit.archived ? 'disabled' : ''}>${done ? '✓' : ''}</button>
      <span class="habit-emoji" style="background:${habitColorValue(habit.color)}18">${escapeHtml(habit.icon || '🌱')}</span>
      <div class="habit-info"><div class="habit-name">${escapeHtml(habit.name)}</div><div class="habit-meta">${count ? `连续 ${count} 天` : done ? '今天已打卡' : '今天还未打卡'}</div></div>
      <button class="icon-btn habit-edit" type="button" data-habit-edit="${attr(habit.id)}" title="编辑习惯">${ic('pencil', 'ic-sm')}</button>
    </div>`;
  }

  function renderHabitCalendar() {
    const today = todayStr();
    const [year, month] = today.split('-').map(Number);
    const first = new Date(year, month - 1, 1);
    const mondayIndex = (first.getDay() + 6) % 7;
    const daysInMonth = new Date(year, month, 0).getDate();
    const checkedDates = new Set([...state.habitCheckins.values()].filter((c) => !c.deleted && c.completed).map((c) => c.checkinDate));
    const monthDates = Array.from({ length: daysInMonth }, (_, i) => `${year}-${String(month).padStart(2, '0')}-${String(i + 1).padStart(2, '0')}`);
    $id('habit-month-count').textContent = `${monthDates.filter((d) => checkedDates.has(d)).length} 天`;
    $id('habit-calendar').innerHTML = '<div class="habit-calendar-week"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>' +
      '<div class="habit-calendar-grid">' + Array.from({ length: mondayIndex }, () => '<span class="habit-day muted"></span>').join('') +
      monthDates.map((date) => `<span class="habit-day ${checkedDates.has(date) ? 'done' : ''} ${date === today ? 'today' : ''}">${Number(date.slice(-2))}</span>`).join('') + '</div>';
  }

  function renderHabits() {
    const active = activeHabits();
    const archived = archivedHabits();
    $id('habit-today-list').innerHTML = active.length ? active.map(habitRow).join('') : '<div class="focus-empty">还没有习惯，先创建一个小小的开始。</div>';
    $id('habit-archived').classList.toggle('hidden', archived.length === 0);
    $id('habit-archived').innerHTML = archived.length ? `<div class="habit-archived-title">已归档</div>${archived.map(habitRow).join('')}` : '';
    $id('habits-subtitle').textContent = `今天完成 ${active.filter((h) => isChecked(h)).length} / ${active.length}`;
    renderHabitCalendar();
  }

  async function toggleHabit(id) {
    const habit = habitById(id);
    if (!habit || habit.archived) return;
    const completed = !isChecked(habit);
    try {
      const saved = await api(`/api/habits/${encodeURIComponent(id)}/checkins/${todayStr()}`, {
        method: 'PUT', body: JSON.stringify({ completed }),
      });
      upsert(state.habitCheckins, saved);
      renderHabits();
    } catch (e) {
      toast('打卡失败: ' + e.message, 'error');
    }
  }

  function renderHabitPickers() {
    $id('habit-icon-picker').innerHTML = HABIT_ICONS.map((icon) => `<button class="habit-icon-choice ${icon === habitIcon ? 'active' : ''}" type="button" data-habit-icon="${icon}">${icon}</button>`).join('');
    $id('habit-color-picker').innerHTML = HABIT_COLORS.map((color) => `<button class="color-btn ${color === habitColor ? 'active' : ''}" type="button" data-habit-color="${color}" style="background:${color}" title="${color}"></button>`).join('');
  }

  function openHabitModal(id = null) {
    const habit = id ? habitById(id) : null;
    habitEditId = habit ? habit.id : null;
    habitIcon = habit ? habit.icon : HABIT_ICONS[0];
    habitColor = habit ? habit.color : HABIT_COLORS[0];
    $id('habit-modal-title').textContent = habit ? '编辑习惯' : '新建习惯';
    $id('habit-name').value = habit ? habit.name : '';
    $id('habit-archive-flag').checked = habit ? habit.archived : false;
    renderHabitPickers();
    showModal($id('habit-modal'), $id('habit-name'));
  }

  async function saveHabit() {
    const name = $id('habit-name').value.trim();
    if (!name) { toast('请输入习惯名称', 'error'); return; }
    const archived = $id('habit-archive-flag').checked;
    const payload = { name, icon: habitIcon, color: habitColor, archived };
    try {
      const saved = habitEditId
        ? await api(`/api/habits/${encodeURIComponent(habitEditId)}`, { method: 'PUT', body: JSON.stringify(payload) })
        : await api('/api/habits', { method: 'POST', body: JSON.stringify({ id: uuid(), name, icon: habitIcon, color: habitColor }) });
      upsert(state.habits, saved);
      hideModal($id('habit-modal'));
      renderHabits();
      toast('习惯已保存', 'success');
    } catch (e) {
      toast('保存习惯失败: ' + e.message, 'error');
    }
  }

  function openFocusSettings() {
    $id('focus-minutes').value = settings.focus;
    $id('short-minutes').value = settings.short;
    $id('long-minutes').value = settings.long;
    showModal($id('focus-settings-modal'), $id('focus-minutes'));
  }

  function saveFocusSettings() {
    const values = ['focus', 'short', 'long'].map((key) => Number($id(`${key}-minutes`).value));
    if (values.some((v) => !Number.isFinite(v) || v < 1 || v > 120)) { toast('时长需在 1–120 分钟之间', 'error'); return; }
    Object.assign(settings, { focus: values[0], short: values[1], long: values[2] });
    writeJson(SETTINGS_KEY, settings);
    hideModal($id('focus-settings-modal'));
    if (!timer.running) resetTimer(timer.mode);
    saveTimer();
    toast('时长设置已保存', 'success');
  }

  function bindEvents() {
    document.querySelectorAll('.feature-nav-item').forEach((button) => {
      button.addEventListener('click', () => showFeature(button.dataset.feature));
    });
    $id('detail-focus').addEventListener('click', () => {
      if (timer.running) { toast('当前已有专注正在进行', 'error'); return; }
      timer.taskId = state.selectedTaskId || '';
      resetTimer('focus');
      showFeature('focus');
    });
    document.querySelectorAll('[data-focus-mode]').forEach((button) => {
      button.addEventListener('click', () => changeMode(button.dataset.focusMode));
    });
    $id('focus-toggle').addEventListener('click', () => timer.running ? pauseTimer() : startTimer());
    $id('focus-end').addEventListener('click', requestEndTimer);
    $id('focus-noise').addEventListener('change', (e) => {
      timer.noiseEnabled = e.target.checked;
      syncNoise();
      updateTimerDisplay();
      saveTimer();
    });
    $id('focus-task-select').addEventListener('change', (e) => { timer.taskId = e.target.value; saveTimer(); });
    $id('focus-settings-btn').addEventListener('click', openFocusSettings);
    $id('focus-settings-close').addEventListener('click', () => hideModal($id('focus-settings-modal')));
    $id('focus-settings-cancel').addEventListener('click', () => hideModal($id('focus-settings-modal')));
    $id('focus-settings-save').addEventListener('click', saveFocusSettings);
    $id('focus-save').addEventListener('click', saveStoppedTimer);
    $id('focus-discard').addEventListener('click', discardTimer);
    $id('focus-settings-modal').addEventListener('click', (e) => { if (e.target === $id('focus-settings-modal')) hideModal($id('focus-settings-modal')); });

    $id('habit-add').addEventListener('click', () => openHabitModal());
    $id('habit-today-list').addEventListener('click', (e) => {
      const toggle = e.target.closest('[data-habit-toggle]');
      const edit = e.target.closest('[data-habit-edit]');
      if (toggle) toggleHabit(toggle.dataset.habitToggle);
      if (edit) openHabitModal(edit.dataset.habitEdit);
    });
    $id('habit-archived').addEventListener('click', (e) => {
      const edit = e.target.closest('[data-habit-edit]');
      if (edit) openHabitModal(edit.dataset.habitEdit);
    });
    $id('habit-modal-close').addEventListener('click', () => hideModal($id('habit-modal')));
    $id('habit-cancel').addEventListener('click', () => hideModal($id('habit-modal')));
    $id('habit-save').addEventListener('click', saveHabit);
    $id('habit-name').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); saveHabit(); } });
    $id('habit-modal').addEventListener('click', (e) => { if (e.target === $id('habit-modal')) hideModal($id('habit-modal')); });
    $id('habit-icon-picker').addEventListener('click', (e) => {
      const button = e.target.closest('[data-habit-icon]');
      if (!button) return;
      habitIcon = button.dataset.habitIcon;
      renderHabitPickers();
    });
    $id('habit-color-picker').addEventListener('click', (e) => {
      const button = e.target.closest('[data-habit-color]');
      if (!button) return;
      habitColor = button.dataset.habitColor;
      renderHabitPickers();
    });

    window.addEventListener('online', flushFocusOutbox);
    window.addEventListener('beforeunload', saveTimer);
    document.addEventListener('cloudtodo:logout', () => {
      stopNoise();
      Object.assign(timer, defaultTimer);
      saveTimer();
      outbox = [];
      saveOutbox();
      state.feature = null;
      renderFeatureState();
    });
  }

  function init() {
    if (!MODE_LABELS[timer.mode]) timer.mode = 'focus';
    if (!Number.isFinite(timer.totalSeconds) || timer.totalSeconds <= 0) timer.totalSeconds = durationFor(timer.mode);
    if (!Number.isFinite(timer.remainingSeconds) || timer.remainingSeconds < 0 || timer.remainingSeconds > timer.totalSeconds) {
      timer.remainingSeconds = timer.totalSeconds;
    }
    window.renderFeatureState = renderFeatureState;
    bindEvents();
    outbox.forEach((payload) => {
      upsert(state.focusSessions, Object.assign({}, payload, { taskTitle: taskSnapshot(payload.taskId), local: true }));
    });
    renderFeatureState();
    if (timer.running && timer.endAt) {
      timer.remainingSeconds = Math.max(0, Math.ceil((timer.endAt - Date.now()) / 1000));
      if (timer.remainingSeconds <= 0) completeTimer();
      else { timer.noiseEnabled = false; ensureTicker(); saveTimer(); }
    }
    flushFocusOutbox();
  }

  init();
})();
