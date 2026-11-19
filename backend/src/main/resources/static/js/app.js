/* ============================================================
 * CloudTodo Web 端（原生 JS SPA）
 * 功能：账号登录/注册、我的一天/重要/已计划/所有/已完成视图、
 *       任务 CRUD、步骤子清单、附件上传下载、多端增量同步。
 * ============================================================ */
'use strict';

/* ---------------- 状态 ---------------- */
const state = {
  token: localStorage.getItem('ct_token') || null,
  user: null,
  lists: new Map(),       // id -> list
  tasks: new Map(),       // id -> task
  steps: new Map(),       // id -> step
  attachments: new Map(), // id -> attachment
  view: 'myday',          // myday | important | planned | all | completed | list:<id> | search:<kw>
  searchKeyword: '',
  selectedTaskId: null,
  lastSync: localStorage.getItem('ct_last_sync') || null,
  storageType: null,
  online: navigator.onLine,
  // 新任务是否默认加入“我的一天”（可配置）
  defaultMyDay: localStorage.getItem('ct_default_myday') === '1',
};

const $ = (id) => document.getElementById(id);
const els = {
  authView: $('auth-view'), appView: $('app-view'),
  tabLogin: $('tab-login'), tabRegister: $('tab-register'),
  fieldDisplayname: $('field-displayname'), inputDisplayname: $('input-displayname'),
  inputEmail: $('input-email'), inputPassword: $('input-password'),
  authError: $('auth-error'), authForm: $('auth-form'), authSubmit: $('auth-submit'),
  smartNav: $('smart-nav'), listNav: $('list-nav'), btnNewList: $('btn-new-list'),
  syncDot: $('sync-dot'), syncText: $('sync-text'), btnSync: $('btn-sync'),
  storageBadge: $('storage-badge'), userName: $('user-name'), btnLogout: $('btn-logout'),
  viewTitle: $('view-title'), viewSubtitle: $('view-subtitle'),
  btnClearCompleted: $('btn-clear-completed'),
  quickAdd: $('quick-add-input'), taskList: $('task-list'),
  btnQuickDetail: $('btn-quick-detail'),
  settingDefaultMyday: $('setting-default-myday'),
  createModal: $('create-modal'), createModalClose: $('create-modal-close'),
  createTitle: $('create-title'), createList: $('create-list'), createDue: $('create-due'),
  createReminder: $('create-reminder'), createRepeat: $('create-repeat'),
  createImportant: $('create-important'), createMyday: $('create-myday'),
  createNotes: $('create-notes'), createCancel: $('create-cancel'), createConfirm: $('create-confirm'),
  detailPanel: $('detail-panel'), btnCloseDetail: $('btn-close-detail'),
  detailStar: $('detail-star'), detailTitle: $('detail-title'),
  detailComplete: $('detail-complete'), detailMyday: $('detail-myday'),
  detailList: $('detail-list'), detailDue: $('detail-due'),
  detailReminder: $('detail-reminder'), detailRepeat: $('detail-repeat'),
  detailNotes: $('detail-notes'), detailSteps: $('detail-steps'), stepInput: $('step-input'),
  detailAttachments: $('detail-attachments'), fileInput: $('file-input'),
  detailDelete: $('detail-delete'), detailMeta: $('detail-meta'),
  toast: $('toast'),
};

let authMode = 'login';

/* ---------------- 工具 ---------------- */
function escapeHtml(s) {
  if (s == null) return '';
  return String(s).replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[c]));
}

function todayStr() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function addDaysStr(dateStr, n) {
  const d = new Date(dateStr + 'T00:00:00');
  d.setDate(d.getDate() + n);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function fmtDue(d) {
  if (!d) return '';
  const today = todayStr();
  if (d === today) return '今天';
  if (d === addDaysStr(today, 1)) return '明天';
  if (d < today) return '已逾期 ' + d.slice(5);
  return d.slice(5).replace('-', '月') + '日';
}

function dueClass(d) {
  if (!d) return '';
  const today = todayStr();
  if (d < today) return 'overdue';
  if (d === today) return 'today';
  return '';
}

function fmtReminder(r) {
  if (!r) return '';
  // 本地时区展示："11月22日 09:30"
  const d = new Date(r.length <= 10 ? r + 'T00:00:00' : r);
  if (isNaN(d)) return '⏰ ' + r.replace('T', ' ');
  return `⏰ ${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

/** 服务端 UTC 时间转本地日期 "2026-11-20" */
function fmtLocalDate(iso) {
  if (!iso) return '-';
  const d = new Date(iso);
  if (isNaN(d)) return String(iso).slice(0, 10);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** 服务端 UTC 时间转本地日期时间 "2026-11-20 04:00" */
function fmtLocalDateTime(iso) {
  if (!iso) return '-';
  const d = new Date(iso);
  if (isNaN(d)) return String(iso).slice(0, 16).replace('T', ' ');
  return `${fmtLocalDate(iso)} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function fmtSize(bytes) {
  if (bytes < 1024) return bytes + ' B';
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
  return (bytes / 1024 / 1024).toFixed(1) + ' MB';
}

function fmtTime(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

let toastTimer = null;
function toast(msg, type = '') {
  els.toast.textContent = msg;
  els.toast.className = 'toast ' + type;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.add('hidden'), 2600);
}

/* ---------------- API ---------------- */
async function api(path, opts = {}) {
  const headers = Object.assign({}, opts.headers || {});
  if (state.token) headers['Authorization'] = 'Bearer ' + state.token;
  if (opts.body && !(opts.body instanceof FormData)) headers['Content-Type'] = 'application/json';
  const resp = await fetch(path, Object.assign({}, opts, { headers }));
  if (resp.status === 401) {
    logout(false);
    throw new Error('登录已过期，请重新登录');
  }
  if (resp.status === 204) return null;
  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) {
    throw new Error(data.message || ('请求失败 ' + resp.status));
  }
  return data;
}

/* ---------------- 同步 ---------------- */
function upsert(map, item) {
  const old = map.get(item.id);
  if (old && old.updatedAt && item.updatedAt && old.updatedAt > item.updatedAt) return;
  map.set(item.id, item);
}

function applySync(data) {
  (data.lists || []).forEach((l) => upsert(state.lists, l));
  (data.tasks || []).forEach((t) => {
    upsert(state.tasks, t);
    // 任务内联全量步骤（含已删除）
    (t.steps || []).forEach((s) => {
      if (s.deleted) state.steps.delete(s.id);
      else upsert(state.steps, s);
    });
  });
  (data.steps || []).forEach((s) => {
    if (s.deleted) state.steps.delete(s.id);
    else upsert(state.steps, s);
  });
  (data.attachments || []).forEach((a) => {
    if (a.deleted) state.attachments.delete(a.id);
    else upsert(state.attachments, a);
  });
}

function setSyncStatus(status) {
  els.syncDot.className = 'sync-dot ' + (status === 'ok' ? 'ok' : status === 'syncing' ? 'syncing' : status === 'offline' ? 'offline' : '');
  els.syncText.textContent =
    status === 'syncing' ? '同步中…' :
    status === 'offline' ? '离线（等待网络）' :
    status === 'ok' ? `已同步 ${fmtTime(state.lastSync)}` : '等待同步…';
}

async function syncNow(showErrors = false, forceFull = false) {
  if (!state.online) { setSyncStatus('offline'); return; }
  setSyncStatus('syncing');
  try {
    // 页面刷新后内存缓存已清空，首次同步必须全量拉取（forceFull），
    // 之后再用 lastSync 水位线做增量同步。
    const since = (!forceFull && state.lastSync) ? encodeURIComponent(state.lastSync) : 'epoch';
    const data = await api('/api/sync/changes?since=' + since);
    applySync(data);
    state.lastSync = data.serverTime;
    localStorage.setItem('ct_last_sync', data.serverTime);
    setSyncStatus('ok');
    renderAll();
  } catch (e) {
    setSyncStatus('offline');
    if (showErrors) toast('同步失败: ' + e.message, 'error');
  }
}

/* ---------------- 查询（本地缓存过滤） ---------------- */
function liveTasks() {
  return [...state.tasks.values()].filter((t) => !t.deleted);
}

function tasksOfView() {
  const today = todayStr();
  const tasks = liveTasks();
  const view = state.view;
  if (view === 'myday') {
    return tasks.filter((t) => !t.completed &&
      ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today)));
  }
  if (view === 'important') return tasks.filter((t) => !t.completed && t.important);
  if (view === 'planned') return tasks.filter((t) => !t.completed && t.dueDate);
  if (view === 'all') return tasks.filter((t) => !t.completed);
  if (view === 'completed') return tasks.filter((t) => t.completed);
  if (view.startsWith('list:')) {
    const id = view.slice(5);
    return tasks.filter((t) => t.listId === id && !t.completed);
  }
  if (view.startsWith('search:')) {
    const kw = state.searchKeyword.toLowerCase();
    return tasks.filter((t) => (t.title || '').toLowerCase().includes(kw));
  }
  return tasks;
}

function stepsOfTask(taskId) {
  return [...state.steps.values()].filter((s) => s.taskId === taskId);
}

function attachmentsOfTask(taskId) {
  return [...state.attachments.values()].filter((a) => a.taskId === taskId);
}

function counts() {
  const today = todayStr();
  const tasks = liveTasks();
  return {
    myday: tasks.filter((t) => !t.completed &&
      ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today))).length,
    important: tasks.filter((t) => !t.completed && t.important).length,
    completed: tasks.filter((t) => t.completed).length,
  };
}

/* ---------------- 渲染 ---------------- */
function renderAll() {
  renderSidebar();
  renderMain();
  renderDetail();
}

function renderSidebar() {
  const c = counts();
  const labels = { myday: '我的一天', important: '重要', planned: '已计划', all: '所有任务', completed: '已完成' };
  els.smartNav.innerHTML = ['myday', 'important', 'planned', 'all', 'completed'].map((v) => {
    const n = v === 'myday' ? c.myday : v === 'important' ? c.important : v === 'completed' ? c.completed : null;
    return `<button class="nav-item ${state.view === v ? 'active' : ''}" data-view="${v}">
      <span class="nav-icon">${{ myday: '☀️', important: '⭐', planned: '📅', all: '📋', completed: '✅' }[v]}</span>${labels[v]}
      ${n ? `<span class="nav-count">${n}</span>` : ''}</button>`;
  }).join('');
  els.smartNav.querySelectorAll('.nav-item').forEach((b) =>
    b.addEventListener('click', () => { state.view = b.dataset.view; renderAll(); }));

  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  els.listNav.innerHTML = lists.map((l) => {
    const n = liveTasks().filter((t) => t.listId === l.id && !t.completed).length;
    return `<button class="nav-item ${state.view === 'list:' + l.id ? 'active' : ''}" data-view="list:${l.id}">
      <span class="nav-icon">📂</span>${escapeHtml(l.name)}
      ${n ? `<span class="nav-count">${n}</span>` : ''}</button>`;
  }).join('') || '<div class="nav-item" style="color:var(--text-3);cursor:default">暂无清单</div>';
  els.listNav.querySelectorAll('.nav-item[data-view]').forEach((b) =>
    b.addEventListener('click', () => { state.view = b.dataset.view; renderAll(); }));

  els.userName.textContent = state.user ? state.user.displayName + ' · ' + state.user.email : '';
}

function renderMain() {
  const titles = {
    myday: '我的一天', important: '重要', planned: '已计划',
    all: '所有任务', completed: '已完成',
  };
  let title = titles[state.view] || '任务';
  let subtitle = '';
  if (state.view.startsWith('list:')) {
    const l = state.lists.get(state.view.slice(5));
    title = l ? l.name : '清单';
  }
  const tasks = tasksOfView();
  const open = tasks.filter((t) => !t.completed);
  const done = tasks.filter((t) => t.completed);
  subtitle = `${open.length} 个未完成` + (done.length ? ` · ${done.length} 个已完成` : '');
  if (state.view === 'myday') {
    const today = todayStr();
    subtitle += ` · ${today}`;
  }
  els.viewTitle.textContent = title;
  els.viewSubtitle.textContent = subtitle;
  els.btnClearCompleted.style.visibility = state.view === 'completed' ? 'visible' : 'hidden';

  if (!tasks.length) {
    const tips = {
      myday: ['🌞', '今天还没有安排任务', '在上方输入框添加，或把已有任务加入“我的一天”'],
      important: ['⭐', '没有重要任务', '点击任务右侧的星标即可标记为重要'],
      planned: ['📅', '没有已计划的任务', '在任务详情中设置截止日期'],
      completed: ['🎉', '还没有完成的任务', '完成任务后会出现在这里'],
      all: ['📋', '还没有任务', '在上方输入框添加第一个任务吧'],
    };
    const tip = tips[state.view] || ['📂', '这个清单还是空的', '在上方输入框添加任务'];
    els.taskList.innerHTML = `<div class="empty-tip"><span class="emoji">${tip[0]}</span>${tip[1]}<br><span style="font-size:12px">${tip[2]}</span></div>`;
    return;
  }

  const row = (t) => {
    const steps = stepsOfTask(t.id);
    const doneSteps = steps.filter((s) => s.completed).length;
    const atts = attachmentsOfTask(t.id);
    const chips = [];
    if (t.myDayDate && t.myDayDate <= todayStr()) chips.push('<span class="task-chip myday">☀ 我的一天</span>');
    if (t.dueDate) chips.push(`<span class="task-chip ${dueClass(t.dueDate)}">📅 ${fmtDue(t.dueDate)}</span>`);
    if (t.reminderAt) chips.push(`<span class="task-chip">${fmtReminder(t.reminderAt)}</span>`);
    if (t.repeatType && t.repeatType !== 'NONE') chips.push('<span class="task-chip">🔁 重复</span>');
    if (steps.length) chips.push(`<span class="task-chip steps">☑ ${doneSteps}/${steps.length}</span>`);
    if (atts.length) chips.push(`<span class="task-chip steps">📎 ${atts.length}</span>`);
    return `<div class="task-item ${t.completed ? 'completed' : ''} ${state.selectedTaskId === t.id ? 'selected' : ''}" data-id="${t.id}">
      <button class="task-check" data-act="complete" title="${t.completed ? '重新打开' : '完成'}"></button>
      <div class="task-main">
        <div class="task-title">${escapeHtml(t.title)}</div>
        ${chips.length ? `<div class="task-meta">${chips.join('')}</div>` : ''}
      </div>
      <div class="task-actions">
        <button class="star-btn ${t.important ? 'active' : ''}" data-act="star" title="重要">${t.important ? '★' : '☆'}</button>
      </div>
    </div>`;
  };

  els.taskList.innerHTML =
    (open.length ? open.map(row).join('') : '') +
    (done.length ? `<div class="task-group-title">已完成 (${done.length})</div>` + done.map(row).join('') : '');

  els.taskList.querySelectorAll('.task-item').forEach((el) => {
    const id = el.dataset.id;
    el.addEventListener('click', (e) => {
      const act = e.target.dataset ? e.target.dataset.act : null;
      if (act === 'complete') { e.stopPropagation(); toggleComplete(id); return; }
      if (act === 'star') { e.stopPropagation(); toggleStar(id); return; }
      state.selectedTaskId = id;
      renderAll();
    });
  });
}

/* ---------------- 详情面板 ---------------- */
function selectedTask() {
  return state.selectedTaskId ? state.tasks.get(state.selectedTaskId) : null;
}

function renderDetail() {
  const t = selectedTask();
  if (!t) { els.detailPanel.classList.add('hidden'); return; }
  els.detailPanel.classList.remove('hidden');

  els.detailStar.textContent = t.important ? '★' : '☆';
  els.detailStar.classList.toggle('active', !!t.important);
  els.detailTitle.value = t.title || '';
  els.detailComplete.textContent = t.completed ? '↩ 重新打开' : '✓ 标记完成';
  const inMyDay = t.myDayDate && t.myDayDate <= todayStr();
  els.detailMyday.textContent = inMyDay ? '☀ 已在我的一天' : '＋ 加入我的一天';
  els.detailMyday.classList.toggle('active', !!inMyDay);

  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  els.detailList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${l.id}" ${t.listId === l.id ? 'selected' : ''}>${escapeHtml(l.name)}</option>`).join('');
  els.detailDue.value = t.dueDate || '';
  els.detailReminder.value = t.reminderAt ? t.reminderAt.slice(0, 16) : '';
  els.detailRepeat.value = t.repeatType || 'NONE';
  els.detailNotes.value = t.notes || '';

  const steps = stepsOfTask(t.id).sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  els.detailSteps.innerHTML = steps.map((s) => `
    <div class="step-item ${s.completed ? 'done' : ''}" data-id="${s.id}">
      <button class="step-check" data-act="toggle" title="完成"></button>
      <span class="step-title">${escapeHtml(s.title)}</span>
      <button class="step-del" data-act="del" title="删除步骤">✕</button>
    </div>`).join('') || '<div style="color:var(--text-3);font-size:12px">暂无步骤</div>';
  els.detailSteps.querySelectorAll('.step-item').forEach((el) => {
    const id = el.dataset.id;
    el.querySelector('[data-act="toggle"]').addEventListener('click', () => toggleStep(id));
    el.querySelector('[data-act="del"]').addEventListener('click', () => deleteStep(id));
  });

  const atts = attachmentsOfTask(t.id);
  els.detailAttachments.innerHTML = atts.map((a) => `
    <div class="attachment-item" data-id="${a.id}">
      <span>📎</span>
      <span class="att-name">${escapeHtml(a.name)}</span>
      <span class="att-size">${fmtSize(a.size)}</span>
      <a href="#" data-act="download">下载</a>
      <button class="att-del" data-act="del" title="删除">✕</button>
    </div>`).join('') || '<div style="color:var(--text-3);font-size:12px">暂无附件</div>';
  els.detailAttachments.querySelectorAll('.attachment-item').forEach((el) => {
    const id = el.dataset.id;
    el.querySelector('[data-act="download"]').addEventListener('click', (e) => { e.preventDefault(); downloadAttachment(id); });
    el.querySelector('[data-act="del"]').addEventListener('click', () => deleteAttachment(id));
  });

  els.detailMeta.innerHTML = `创建 ${fmtLocalDate(t.createdAt)}<br>更新 ${fmtLocalDateTime(t.updatedAt)}`;
}

/* ---------------- 任务操作 ---------------- */
function taskRequestFrom(t, overrides = {}) {
  return Object.assign({
    listId: t.listId || null,
    title: t.title,
    notes: t.notes || null,
    dueDate: t.dueDate || null,
    reminderAt: t.reminderAt || null,
    important: !!t.important,
    myDayDate: t.myDayDate || null,
    completed: !!t.completed,
    repeatType: t.repeatType || 'NONE',
    repeatInterval: t.repeatInterval || 1,
    sortOrder: t.sortOrder != null ? t.sortOrder : null,
    steps: null,
  }, overrides);
}

/**
 * 判断新任务是否应默认加入“我的一天”：
 * 1. 在“我的一天”视图下创建 → 一定加入；
 * 2. 用户在侧边栏开启了“新任务默认加入我的一天” → 加入。
 */
function shouldDefaultMyDay() {
  return state.view === 'myday' || state.defaultMyDay;
}

async function createTask(title, openDetail = false) {
  title = (title || '').trim();
  if (!title) return;
  try {
    const myDayDate = shouldDefaultMyDay() ? todayStr() : null;
    const created = await api('/api/tasks', {
      method: 'POST',
      body: JSON.stringify({
        title,
        listId: state.view.startsWith('list:') ? state.view.slice(5) : null,
        myDayDate,
      }),
    });
    await syncNow();
    // 快速创建后自动打开详情面板，方便继续设置截止/提醒/步骤等参数
    if (openDetail && created && created.id) {
      state.selectedTaskId = created.id;
      renderAll();
    }
    return created;
  } catch (e) { toast(e.message, 'error'); }
}

async function saveTaskField(id, overrides) {
  const t = state.tasks.get(id);
  if (!t) return;
  try {
    await api('/api/tasks/' + id, { method: 'PUT', body: JSON.stringify(taskRequestFrom(t, overrides)) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function toggleComplete(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  try {
    await api(`/api/tasks/${id}/${t.completed ? 'reopen' : 'complete'}`, { method: 'POST' });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function toggleStar(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  await saveTaskField(id, { important: !t.important });
}

async function toggleMyDay(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  try {
    if (t.myDayDate) {
      await api(`/api/tasks/${id}/my-day`, { method: 'DELETE' });
    } else {
      await api(`/api/tasks/${id}/my-day`, { method: 'POST' });
    }
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteTask(id) {
  if (!confirm('确定删除这个任务吗？')) return;
  try {
    await api('/api/tasks/' + id, { method: 'DELETE' });
    state.selectedTaskId = null;
    await syncNow();
    toast('任务已删除', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 步骤操作 ---------------- */
async function addStep(taskId, title) {
  title = (title || '').trim();
  if (!title) return;
  try {
    await api(`/api/tasks/${taskId}/steps`, { method: 'POST', body: JSON.stringify({ title }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function toggleStep(stepId) {
  const s = state.steps.get(stepId);
  if (!s) return;
  try {
    await api('/api/steps/' + stepId, {
      method: 'PUT',
      body: JSON.stringify({ title: s.title, completed: !s.completed, sortOrder: s.sortOrder }),
    });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteStep(stepId) {
  try {
    await api('/api/steps/' + stepId, { method: 'DELETE' });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 附件操作 ---------------- */
async function uploadFiles(taskId, files) {
  for (const file of files) {
    try {
      const fd = new FormData();
      fd.append('file', file);
      await api(`/api/tasks/${taskId}/attachments`, { method: 'POST', body: fd });
    } catch (e) { toast(`上传 ${file.name} 失败: ${e.message}`, 'error'); }
  }
  await syncNow();
  toast('附件上传完成', 'success');
}

async function downloadAttachment(id) {
  const a = state.attachments.get(id);
  if (!a) return;
  try {
    if (a.downloadUrl) {
      window.open(a.downloadUrl, '_blank');
      return;
    }
    const resp = await fetch(`/api/attachments/${id}/download`, {
      headers: { Authorization: 'Bearer ' + state.token },
    });
    if (!resp.ok) throw new Error('下载失败 ' + resp.status);
    const blob = await resp.blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = a.name || 'download';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteAttachment(id) {
  try {
    await api('/api/attachments/' + id, { method: 'DELETE' });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 清单操作 ---------------- */
async function createList() {
  const name = prompt('新建清单名称：');
  if (!name || !name.trim()) return;
  try {
    await api('/api/lists', { method: 'POST', body: JSON.stringify({ name: name.trim() }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function renameList(id) {
  const l = state.lists.get(id);
  const name = prompt('重命名清单：', l ? l.name : '');
  if (!name || !name.trim()) return;
  try {
    await api('/api/lists/' + id, { method: 'PUT', body: JSON.stringify({ name: name.trim() }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteList(id) {
  const l = state.lists.get(id);
  if (!confirm(`确定删除清单“${l ? l.name : ''}”吗？清单内的任务会变为未归类。`)) return;
  try {
    await api('/api/lists/' + id, { method: 'DELETE' });
    if (state.view === 'list:' + id) state.view = 'all';
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 详细创建弹窗 ---------------- */

function openCreateModal() {
  // 清单下拉（默认选中当前清单视图）
  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  els.createList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${l.id}">${escapeHtml(l.name)}</option>`).join('');
  if (state.view.startsWith('list:')) {
    els.createList.value = state.view.slice(5);
  }
  els.createTitle.value = '';
  els.createDue.value = '';
  els.createReminder.value = '';
  els.createRepeat.value = 'NONE';
  els.createImportant.checked = false;
  els.createMyday.checked = shouldDefaultMyDay();
  els.createNotes.value = '';
  els.createModal.classList.remove('hidden');
  setTimeout(() => els.createTitle.focus(), 50);
}

function closeCreateModal() {
  els.createModal.classList.add('hidden');
}

async function confirmCreate() {
  const title = els.createTitle.value.trim();
  if (!title) {
    toast('请填写任务标题', 'error');
    els.createTitle.focus();
    return;
  }
  try {
    await api('/api/tasks', {
      method: 'POST',
      body: JSON.stringify({
        title,
        listId: els.createList.value || null,
        dueDate: els.createDue.value || null,
        reminderAt: els.createReminder.value || null,
        repeatType: els.createRepeat.value || 'NONE',
        repeatInterval: 1,
        important: els.createImportant.checked,
        myDayDate: els.createMyday.checked ? todayStr() : null,
        notes: els.createNotes.value || null,
      }),
    });
    closeCreateModal();
    await syncNow();
    toast('任务已创建', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 认证 ---------------- */
function setAuthMode(mode) {
  authMode = mode;
  els.tabLogin.classList.toggle('active', mode === 'login');
  els.tabRegister.classList.toggle('active', mode === 'register');
  els.fieldDisplayname.style.display = mode === 'register' ? 'flex' : 'none';
  els.authSubmit.textContent = mode === 'register' ? '注 册' : '登 录';
  els.authError.textContent = '';
}

async function submitAuth(e) {
  e.preventDefault();
  els.authError.textContent = '';
  const email = els.inputEmail.value.trim();
  const password = els.inputPassword.value;
  try {
    let data;
    if (authMode === 'register') {
      const displayName = els.inputDisplayname.value.trim() || email.split('@')[0];
      data = await api('/api/auth/register', { method: 'POST', body: JSON.stringify({ email, password, displayName }) });
    } else {
      data = await api('/api/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) });
    }
    state.token = data.token;
    localStorage.setItem('ct_token', data.token);
    state.user = data.user;
    toast(authMode === 'register' ? '注册成功，欢迎使用 CloudTodo！' : '登录成功', 'success');
    await initApp();
  } catch (err) {
    els.authError.textContent = err.message;
  }
}

function logout(callApi = true) {
  state.token = null;
  state.user = null;
  state.lastSync = null;
  localStorage.removeItem('ct_token');
  localStorage.removeItem('ct_last_sync');
  state.tasks.clear(); state.lists.clear(); state.steps.clear(); state.attachments.clear();
  if (callApi) location.reload();
}

/* ---------------- 初始化 ---------------- */
async function initApp() {
  els.authView.classList.add('hidden');
  els.appView.classList.remove('hidden');
  try {
    state.user = await api('/api/auth/me');
  } catch (e) { return; }
  try {
    const info = await api('/api/system/storage-info');
    state.storageType = info.storageType;
    els.storageBadge.textContent = '存储: ' + (info.storageType === 'MINIO' ? 'MinIO 对象存储' : '本地磁盘');
  } catch (e) { /* ignore */ }
  await syncNow(true, true); // 首次加载全量同步
}

function bindEvents() {
  els.tabLogin.addEventListener('click', () => setAuthMode('login'));
  els.tabRegister.addEventListener('click', () => setAuthMode('register'));
  els.authForm.addEventListener('submit', submitAuth);
  els.btnLogout.addEventListener('click', () => logout(true));
  els.btnSync.addEventListener('click', () => syncNow(true));
  els.btnNewList.addEventListener('click', createList);
  els.btnClearCompleted.addEventListener('click', async () => {
    if (!confirm('确定清除所有已完成任务吗？')) return;
    try {
      const r = await api('/api/tasks/completed', { method: 'DELETE' });
      toast(`已清除 ${r.deleted} 个任务`, 'success');
      await syncNow();
    } catch (e) { toast(e.message, 'error'); }
  });

  els.quickAdd.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      createTask(els.quickAdd.value, true);
      els.quickAdd.value = '';
    }
  });

  els.btnQuickDetail.addEventListener('click', openCreateModal);
  els.createModalClose.addEventListener('click', closeCreateModal);
  els.createCancel.addEventListener('click', closeCreateModal);
  els.createConfirm.addEventListener('click', confirmCreate);
  els.createModal.addEventListener('click', (e) => {
    if (e.target === els.createModal) closeCreateModal();
  });
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && !els.createModal.classList.contains('hidden')) closeCreateModal();
    if (e.key === 'Enter' && e.ctrlKey && !els.createModal.classList.contains('hidden')) confirmCreate();
  });
  els.createTitle.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); confirmCreate(); }
  });

  // 设置：新任务默认加入我的一天
  els.settingDefaultMyday.checked = state.defaultMyDay;
  els.settingDefaultMyday.addEventListener('change', () => {
    state.defaultMyDay = els.settingDefaultMyday.checked;
    localStorage.setItem('ct_default_myday', state.defaultMyDay ? '1' : '0');
    toast(state.defaultMyDay ? '已开启：新任务默认加入我的一天' : '已关闭：新任务不再默认加入我的一天');
  });

  els.btnCloseDetail.addEventListener('click', () => { state.selectedTaskId = null; renderAll(); });

  // 详情编辑
  els.detailStar.addEventListener('click', () => {
    const t = selectedTask(); if (t) saveTaskField(t.id, { important: !t.important });
  });
  els.detailComplete.addEventListener('click', () => {
    const t = selectedTask(); if (t) toggleComplete(t.id);
  });
  els.detailMyday.addEventListener('click', () => {
    const t = selectedTask(); if (t) toggleMyDay(t.id);
  });
  els.detailTitle.addEventListener('change', () => {
    const t = selectedTask();
    if (t && els.detailTitle.value.trim() && els.detailTitle.value.trim() !== t.title) {
      saveTaskField(t.id, { title: els.detailTitle.value.trim() });
    }
  });
  els.detailNotes.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { notes: els.detailNotes.value });
  });
  els.detailList.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { listId: els.detailList.value || null });
  });
  els.detailDue.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { dueDate: els.detailDue.value || null });
  });
  els.detailReminder.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { reminderAt: els.detailReminder.value || null });
  });
  els.detailRepeat.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { repeatType: els.detailRepeat.value, repeatInterval: 1 });
  });
  els.detailDelete.addEventListener('click', () => {
    const t = selectedTask(); if (t) deleteTask(t.id);
  });
  els.stepInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      const t = selectedTask();
      if (t) { addStep(t.id, els.stepInput.value); els.stepInput.value = ''; }
    }
  });
  els.fileInput.addEventListener('change', () => {
    const t = selectedTask();
    if (t && els.fileInput.files.length) uploadFiles(t.id, [...els.fileInput.files]);
    els.fileInput.value = '';
  });

  // 清单重命名/删除：右键点击
  els.listNav.addEventListener('contextmenu', (e) => {
    const btn = e.target.closest('.nav-item[data-view^="list:"]');
    if (!btn) return;
    e.preventDefault();
    const id = btn.dataset.view.slice(5);
    if (confirm('点击“确定”重命名清单，“取消”改为删除清单')) {
      renameList(id);
    } else {
      deleteList(id);
    }
  });

  // 网络状态
  window.addEventListener('online', () => { state.online = true; syncNow(); });
  window.addEventListener('offline', () => { state.online = false; setSyncStatus('offline'); });
}

/* ---------------- 启动 ---------------- */
(function start() {
  bindEvents();
  setAuthMode('login');
  if (state.token) {
    initApp().catch(() => {
      els.authView.classList.remove('hidden');
      els.appView.classList.add('hidden');
    });
  } else {
    els.authView.classList.remove('hidden');
  }
  // 定期增量同步
  setInterval(() => { if (state.token && state.online) syncNow(); }, 30000);
})();
