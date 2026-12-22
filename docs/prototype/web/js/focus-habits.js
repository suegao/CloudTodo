/* 番茄钟与习惯打卡原型扩展；纯本地模拟，不发起网络请求。 */
(function () {
  'use strict';

  const STORAGE_KEY = 'cloudtodo-prototype-focus-habits-v1';
  const MODE_LABELS = { focus: '专注', short: '短休息', long: '长休息' };
  const HABIT_ICONS = ['📚', '💧', '🏃', '🧘', '✍️', '🌱', '🛌', '🎧', '🥗', '🧹'];
  const HABIT_COLORS = ['#3b6fd4', '#107c10', '#d13438', '#ffb900', '#8764b8', '#00b7c3', '#e86a92'];
  const $id = (id) => document.getElementById(id);
  const taskMain = $id('task-list').closest('main');
  const detailPanel = $id('detail-panel');
  const focusView = $id('focus-view');
  const habitsView = $id('habits-view');

  function seedSessions() {
    const minutes = [50, 75, 25, 0, 50, 100, 25];
    return minutes.map((mins, idx) => {
      const date = addDaysStr(todayStr(), -idx);
      const done = mins > 0;
      const start = new Date(`${date}T09:00:00`);
      const end = new Date(start.getTime() + mins * 60000);
      return {
        id: `seed-focus-${idx}`,
        taskId: idx % 2 === 0 ? 't1' : null,
        taskTitle: idx % 2 === 0 ? '整理季度 OKR 评审材料' : '自由专注',
        focusDate: date,
        startedAt: start.toISOString(),
        endedAt: done ? end.toISOString() : null,
        plannedDurationSeconds: 25 * 60,
        actualDurationSeconds: mins * 60,
        status: done ? 'COMPLETED' : 'STOPPED',
      };
    }).filter((s) => s.actualDurationSeconds > 0);
  }

  function seedHabits() {
    const today = todayStr();
    const dates = (offsets) => offsets.map((n) => addDaysStr(today, n));
    return [
      { id: 'h1', name: '阅读 20 分钟', icon: '📚', color: HABIT_COLORS[0], archived: false, checkins: dates([0, -1, -2, -3, -5, -6]) },
      { id: 'h2', name: '喝够 8 杯水', icon: '💧', color: HABIT_COLORS[5], archived: false, checkins: dates([0, -1, -3, -4]) },
      { id: 'h3', name: '运动 30 分钟', icon: '🏃', color: HABIT_COLORS[1], archived: false, checkins: dates([-1, -2, -4, -5]) },
      { id: 'h4', name: '整理房间', icon: '🧹', color: HABIT_COLORS[3], archived: true, checkins: dates([-10, -11, -12]) },
    ];
  }

  function defaultState() {
    return {
      feature: null,
      durations: { focus: 25, short: 5, long: 15 },
      timer: {
        mode: 'focus', totalSeconds: 1500, remainingSeconds: 1500, running: false,
        endAt: null, startedAt: null, taskId: '', noiseEnabled: false,
      },
      sessions: seedSessions(),
      habits: seedHabits(),
      habitEditId: null,
      habitIcon: HABIT_ICONS[0],
      habitColor: HABIT_COLORS[0],
    };
  }

  function restoreState() {
    const base = defaultState();
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return base;
      const saved = JSON.parse(raw);
      return {
        ...base,
        ...saved,
        durations: { ...base.durations, ...(saved.durations || {}) },
        timer: { ...base.timer, ...(saved.timer || {}) },
        sessions: Array.isArray(saved.sessions) ? saved.sessions : base.sessions,
        habits: Array.isArray(saved.habits) ? saved.habits : base.habits,
      };
    } catch (_) {
      return base;
    }
  }

  const feature = restoreState();
  let ticker = null;
  let audioContext = null;
  let noiseSource = null;
  let noiseGain = null;

  function saveState() {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(feature)); } catch (_) { /* 原型允许内存模式 */ }
  }

  function activeHabits() { return feature.habits.filter((h) => !h.archived); }
  function archivedHabits() { return feature.habits.filter((h) => h.archived); }
  function habitById(id) { return feature.habits.find((h) => h.id === id); }
  function isChecked(habit, date = todayStr()) { return habit.checkins.includes(date); }

  function streak(habit) {
    const today = todayStr();
    let cursor = isChecked(habit, today) ? today : addDaysStr(today, -1);
    let count = 0;
    while (isChecked(habit, cursor)) {
      count += 1;
      cursor = addDaysStr(cursor, -1);
    }
    return count;
  }

  function showTaskView() {
    feature.feature = null;
    taskMain.classList.remove('hidden');
    focusView.classList.add('hidden');
    habitsView.classList.add('hidden');
    renderDetail();
    document.querySelectorAll('.feature-nav-item').forEach((b) => b.classList.remove('active'));
  }

  function showFeature(name) {
    if (!focusView || !habitsView) return;
    feature.feature = name;
    state.selectedTaskId = null;
    renderDetail();
    taskMain.classList.add('hidden');
    detailPanel.classList.add('hidden');
    focusView.classList.toggle('hidden', name !== 'focus');
    habitsView.classList.toggle('hidden', name !== 'habits');
    document.querySelectorAll('.feature-nav-item').forEach((b) => b.classList.toggle('active', b.dataset.feature === name));
    if (name === 'focus') {
      populateTaskSelect();
      renderFocus();
    } else {
      renderHabits();
    }
  }

  function populateTaskSelect() {
    const select = $id('focus-task-select');
    const current = feature.timer.taskId || '';
    const tasks = liveTasks().filter((t) => !t.completed);
    select.innerHTML = '<option value="">不关联任务</option>' + tasks.map((t) =>
      `<option value="${escapeHtml(t.id)}">${escapeHtml(t.title)}</option>`).join('');
    select.value = tasks.some((t) => t.id === current) ? current : '';
    feature.timer.taskId = select.value;
  }

  function durationFor(mode) { return feature.durations[mode] * 60; }
  function elapsedSeconds() { return Math.max(0, feature.timer.totalSeconds - feature.timer.remainingSeconds); }
  function formatClock(seconds) {
    const safe = Math.max(0, Math.ceil(seconds));
    return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`;
  }
  function formatMinutes(seconds) {
    // 与 Android 的 formatMinutes 一致：向下取整，不足 1 分钟单独提示
    const mins = Math.floor(seconds / 60);
    return mins > 0 ? `${mins} 分钟` : '不足 1 分钟';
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
    if (noiseGain) {
      noiseGain.disconnect();
      noiseGain = null;
    }
  }

  function syncNoise() {
    const shouldPlay = feature.timer.running && feature.timer.mode === 'focus' && feature.timer.noiseEnabled;
    if (shouldPlay) startNoise(); else stopNoise();
  }

  function ensureTicker() {
    if (ticker) return;
    ticker = setInterval(() => {
      if (!feature.timer.running || !feature.timer.endAt) return;
      feature.timer.remainingSeconds = Math.max(0, Math.ceil((feature.timer.endAt - Date.now()) / 1000));
      if (feature.timer.remainingSeconds <= 0) completeTimer();
      else { updateTimerDisplay(); saveState(); }
    }, 250);
  }

  function startTimer() {
    if (feature.timer.running) return;
    if (feature.timer.remainingSeconds <= 0) {
      feature.timer.remainingSeconds = durationFor(feature.timer.mode);
      feature.timer.startedAt = null;
    }
    if (!feature.timer.startedAt) feature.timer.startedAt = new Date().toISOString();
    feature.timer.running = true;
    feature.timer.endAt = Date.now() + feature.timer.remainingSeconds * 1000;
    ensureTicker();
    syncNoise();
    renderFocus();
    saveState();
  }

  function pauseTimer() {
    if (!feature.timer.running) return;
    feature.timer.remainingSeconds = Math.max(0, Math.ceil((feature.timer.endAt - Date.now()) / 1000));
    feature.timer.running = false;
    feature.timer.endAt = null;
    stopNoise();
    renderFocus();
    saveState();
  }

  function toggleTimer() {
    if (feature.timer.running) pauseTimer(); else startTimer();
  }

  function resetTimer(mode = feature.timer.mode) {
    feature.timer.mode = mode;
    feature.timer.totalSeconds = durationFor(mode);
    feature.timer.remainingSeconds = feature.timer.totalSeconds;
    feature.timer.running = false;
    feature.timer.endAt = null;
    feature.timer.startedAt = null;
    if (mode !== 'focus') feature.timer.noiseEnabled = false;
    stopNoise();
    renderFocus();
    saveState();
  }

  function changeMode(mode) {
    if (feature.timer.running) { toast('请先暂停或结束当前计时'); return; }
    resetTimer(mode);
  }

  function taskSnapshot(taskId) {
    const task = taskId ? state.tasks.get(taskId) : null;
    return task ? task.title : '自由专注';
  }

  function addFocusSession(status) {
    const actual = status === 'COMPLETED' ? feature.timer.totalSeconds : elapsedSeconds();
    if (actual < 1) return;
    const startedAt = feature.timer.startedAt || new Date(Date.now() - actual * 1000).toISOString();
    const startDate = new Date(startedAt);
    const focusDate = `${startDate.getFullYear()}-${String(startDate.getMonth() + 1).padStart(2, '0')}-${String(startDate.getDate()).padStart(2, '0')}`;
    feature.sessions.unshift({
      id: `focus-${Date.now()}`,
      taskId: feature.timer.taskId || null,
      taskTitle: taskSnapshot(feature.timer.taskId),
      focusDate,
      startedAt,
      endedAt: new Date().toISOString(),
      plannedDurationSeconds: feature.timer.totalSeconds,
      actualDurationSeconds: actual,
      status,
    });
    saveState();
  }

  function completeTimer() {
    if (!feature.timer.running) return;
    feature.timer.running = false;
    feature.timer.remainingSeconds = 0;
    feature.timer.endAt = null;
    stopNoise();
    if (feature.timer.mode === 'focus') {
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
    saveState();
  }

  function requestEndTimer() {
    if (!feature.timer.running && (feature.timer.remainingSeconds === feature.timer.totalSeconds || feature.timer.remainingSeconds <= 0)) return;
    if (feature.timer.mode !== 'focus' || elapsedSeconds() < 1) {
      resetTimer();
      return;
    }
    $id('focus-elapsed').textContent = formatMinutes(elapsedSeconds());
    $id('focus-end-modal').classList.remove('hidden');
  }

  function saveStoppedTimer() {
    addFocusSession('STOPPED');
    $id('focus-end-modal').classList.add('hidden');
    resetTimer();
    renderFocusStats();
    toast('已保存提前结束记录', 'success');
  }

  function discardTimer() {
    $id('focus-end-modal').classList.add('hidden');
    resetTimer();
    toast('已丢弃本次专注');
  }

  function updateTimerDisplay() {
    const timer = feature.timer;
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
    document.querySelectorAll('[data-focus-mode]').forEach((b) => b.classList.toggle('active', b.dataset.focusMode === feature.timer.mode));
    $id('focus-task-select').disabled = feature.timer.mode !== 'focus';
    updateTimerDisplay();
  }

  function renderFocusStats() {
    const today = todayStr();
    const todaySessions = feature.sessions.filter((s) => s.focusDate === today);
    const todaySeconds = todaySessions.reduce((sum, s) => sum + s.actualDurationSeconds, 0);
    // 与 Android 端「今日专注」口径一致：按整分钟向下取整
    $id('focus-today-minutes').textContent = `${Math.floor(todaySeconds / 60)} 分钟`;
    $id('focus-today-count').textContent = `${todaySessions.filter((s) => s.status === 'COMPLETED').length} 个`;
    const days = Array.from({ length: 7 }, (_, i) => addDaysStr(today, i - 6));
    const values = days.map((date) => Math.round(feature.sessions.filter((s) => s.focusDate === date).reduce((sum, s) => sum + s.actualDurationSeconds, 0) / 60));
    const max = Math.max(25, ...values);
    $id('focus-chart').innerHTML = days.map((date, i) => {
      const label = date.slice(5).replace('-', '/');
      return `<div class="focus-bar-item ${date === today ? 'today' : ''}" title="${label}：${values[i]} 分钟"><div class="focus-bar-track"><div class="focus-bar" style="height:${Math.max(3, values[i] / max * 100)}%"></div></div><span class="focus-bar-label">${label}</span></div>`;
    }).join('');
    const recent = [...feature.sessions].sort((a, b) => (b.startedAt || '').localeCompare(a.startedAt || '')).slice(0, 8);
    $id('focus-history').innerHTML = recent.length ? recent.map((s) => `<div class="focus-history-row"><span class="focus-history-title">${escapeHtml(s.taskTitle || '自由专注')}</span><span class="focus-history-meta">${escapeHtml(s.focusDate.slice(5))} · ${formatMinutes(s.actualDurationSeconds)} · ${s.status === 'COMPLETED' ? '完成' : '提前结束'}</span></div>`).join('') : '<div class="focus-empty">还没有专注记录</div>';
  }

  function habitRow(habit) {
    const done = isChecked(habit);
    const count = streak(habit);
    return `<div class="habit-row ${done ? 'done' : ''}" data-habit-row="${escapeHtml(habit.id)}">
      <button class="habit-check" type="button" data-habit-toggle="${escapeHtml(habit.id)}" aria-label="${done ? '取消打卡' : '打卡'}" ${habit.archived ? 'disabled' : ''}>${done ? '✓' : ''}</button>
      <span class="habit-emoji" style="background:${habit.color}18">${escapeHtml(habit.icon)}</span>
      <div class="habit-info"><div class="habit-name">${escapeHtml(habit.name)}</div><div class="habit-meta">${count ? `连续 ${count} 天` : done ? '今天已打卡' : '今天还未打卡'}</div></div>
      <button class="icon-btn habit-edit" type="button" data-habit-edit="${escapeHtml(habit.id)}" title="编辑习惯">${ic('pencil', 'ic-sm')}</button>
    </div>`;
  }

  function renderHabitCalendar() {
    const today = todayStr();
    const [year, month] = today.split('-').map(Number);
    const first = new Date(year, month - 1, 1);
    const mondayIndex = (first.getDay() + 6) % 7;
    const daysInMonth = new Date(year, month, 0).getDate();
    const checkedDates = new Set(feature.habits.flatMap((h) => h.checkins));
    const monthDates = Array.from({ length: daysInMonth }, (_, i) => `${year}-${String(month).padStart(2, '0')}-${String(i + 1).padStart(2, '0')}`);
    $id('habit-month-count').textContent = `${monthDates.filter((d) => checkedDates.has(d)).length} 天`;
    $id('habit-calendar').innerHTML = '<div class="habit-calendar-week"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>' +
      '<div class="habit-calendar-grid">' +
      Array.from({ length: mondayIndex }, () => '<span class="habit-day muted"></span>').join('') +
      monthDates.map((date) => `<span class="habit-day ${checkedDates.has(date) ? 'done' : ''} ${date === today ? 'today' : ''}">${Number(date.slice(-2))}</span>`).join('') +
      '</div>';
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

  function toggleHabit(id) {
    const habit = habitById(id);
    if (!habit || habit.archived) return;
    const today = todayStr();
    habit.checkins = isChecked(habit, today) ? habit.checkins.filter((d) => d !== today) : [...habit.checkins, today];
    saveState();
    renderHabits();
  }

  function renderHabitPickers() {
    $id('habit-icon-picker').innerHTML = HABIT_ICONS.map((icon) => `<button class="habit-icon-choice ${icon === feature.habitIcon ? 'active' : ''}" type="button" data-habit-icon="${icon}">${icon}</button>`).join('');
    $id('habit-color-picker').innerHTML = HABIT_COLORS.map((color) => `<button class="color-btn ${color === feature.habitColor ? 'active' : ''}" type="button" data-habit-color="${color}" style="background:${color}" title="${color}"></button>`).join('');
  }

  function openHabitModal(id = null) {
    const habit = id ? habitById(id) : null;
    feature.habitEditId = habit ? habit.id : null;
    feature.habitIcon = habit ? habit.icon : HABIT_ICONS[0];
    feature.habitColor = habit ? habit.color : HABIT_COLORS[0];
    $id('habit-modal-title').textContent = habit ? '编辑习惯' : '新建习惯';
    $id('habit-name').value = habit ? habit.name : '';
    $id('habit-archive-flag').checked = habit ? habit.archived : false;
    renderHabitPickers();
    $id('habit-modal').classList.remove('hidden');
    setTimeout(() => $id('habit-name').focus(), 0);
  }

  function closeHabitModal() { $id('habit-modal').classList.add('hidden'); }

  function saveHabit() {
    const name = $id('habit-name').value.trim();
    if (!name) { toast('请输入习惯名称'); return; }
    const archived = $id('habit-archive-flag').checked;
    if (feature.habitEditId) {
      const habit = habitById(feature.habitEditId);
      if (habit) Object.assign(habit, { name, icon: feature.habitIcon, color: feature.habitColor, archived });
    } else {
      feature.habits.push({ id: `habit-${Date.now()}`, name, icon: feature.habitIcon, color: feature.habitColor, archived, checkins: [] });
    }
    saveState();
    closeHabitModal();
    renderHabits();
    toast('习惯已保存', 'success');
  }

  function openFocusSettings() {
    $id('focus-minutes').value = feature.durations.focus;
    $id('short-minutes').value = feature.durations.short;
    $id('long-minutes').value = feature.durations.long;
    $id('focus-settings-modal').classList.remove('hidden');
  }

  function saveFocusSettings() {
    const values = ['focus', 'short', 'long'].map((key) => Number($id(`${key}-minutes`).value));
    if (values.some((v) => !Number.isFinite(v) || v < 1 || v > 120)) { toast('时长需在 1–120 分钟之间'); return; }
    feature.durations = { focus: values[0], short: values[1], long: values[2] };
    $id('focus-settings-modal').classList.add('hidden');
    if (!feature.timer.running) resetTimer(feature.timer.mode);
    saveState();
    toast('时长设置已保存', 'success');
  }

  function bindEvents() {
    document.querySelectorAll('.feature-nav-item').forEach((button) => {
      button.addEventListener('click', () => showFeature(button.dataset.feature));
    });
    ['smart-nav', 'smart-nav-bottom', 'folder-nav', 'tag-nav'].forEach((id) => {
      const nav = $id(id);
      if (nav) nav.addEventListener('click', showTaskView);
    });
    $id('search-input').addEventListener('keydown', (e) => { if (e.key === 'Enter') showTaskView(); });

    $id('detail-focus').addEventListener('click', () => {
      const taskId = state.selectedTaskId;
      if (feature.timer.running) { toast('当前已有专注正在进行'); return; }
      feature.timer.taskId = taskId || '';
      resetTimer('focus');
      populateTaskSelect();
      showFeature('focus');
    });

    document.querySelectorAll('[data-focus-mode]').forEach((button) => {
      button.addEventListener('click', () => changeMode(button.dataset.focusMode));
    });
    $id('focus-toggle').addEventListener('click', toggleTimer);
    $id('focus-end').addEventListener('click', requestEndTimer);
    $id('focus-noise').addEventListener('change', (e) => {
      feature.timer.noiseEnabled = e.target.checked;
      syncNoise();
      updateTimerDisplay();
      saveState();
    });
    $id('focus-task-select').addEventListener('change', (e) => {
      feature.timer.taskId = e.target.value;
      saveState();
    });
    $id('focus-settings-btn').addEventListener('click', openFocusSettings);
    $id('focus-settings-close').addEventListener('click', () => $id('focus-settings-modal').classList.add('hidden'));
    $id('focus-settings-cancel').addEventListener('click', () => $id('focus-settings-modal').classList.add('hidden'));
    $id('focus-settings-save').addEventListener('click', saveFocusSettings);
    $id('focus-save').addEventListener('click', saveStoppedTimer);
    $id('focus-discard').addEventListener('click', discardTimer);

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
    $id('habit-modal-close').addEventListener('click', closeHabitModal);
    $id('habit-cancel').addEventListener('click', closeHabitModal);
    $id('habit-save').addEventListener('click', saveHabit);
    $id('habit-icon-picker').addEventListener('click', (e) => {
      const button = e.target.closest('[data-habit-icon]');
      if (!button) return;
      feature.habitIcon = button.dataset.habitIcon;
      renderHabitPickers();
    });
    $id('habit-color-picker').addEventListener('click', (e) => {
      const button = e.target.closest('[data-habit-color]');
      if (!button) return;
      feature.habitColor = button.dataset.habitColor;
      renderHabitPickers();
    });

    ['proto-reload', 'btn-reset-demo'].forEach((id) => {
      const button = $id(id);
      if (button) button.addEventListener('click', () => localStorage.removeItem(STORAGE_KEY), true);
    });
    document.addEventListener('keydown', (e) => {
      if (e.key !== 'Escape') return;
      ['focus-settings-modal', 'focus-end-modal', 'habit-modal'].forEach((id) => $id(id).classList.add('hidden'));
    });
    window.addEventListener('beforeunload', saveState);
  }

  function init() {
    feature.feature = null;
    bindEvents();
    renderFocusStats();
    renderHabits();
    renderFocus();
    if (feature.timer.running && feature.timer.endAt) {
      feature.timer.remainingSeconds = Math.max(0, Math.ceil((feature.timer.endAt - Date.now()) / 1000));
      if (feature.timer.remainingSeconds <= 0) completeTimer();
      else { feature.timer.noiseEnabled = false; ensureTicker(); saveState(); }
    }
  }

  init();
})();
