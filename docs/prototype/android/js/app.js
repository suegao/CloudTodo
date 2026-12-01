/* ============================================================
 * CloudTodo Android 原型交互脚本（纯前端模拟 · 无任何网络请求）
 * 模拟 android/.../ui/screens/ 的交互行为（登录页 / 主界面 / 任务详情），
 * 免费版核心体验对标滴答清单：宽屏列表-详情、完整添加底部面板、
 * 智能语法识别与取消、计划/完成分组、日历月/周/日/议程、长按改期、
 * 搜索筛选、批量整理、设置与本地模拟同步。
 * 数据全部为内置模拟数据，刷新页面即恢复初始状态。
 * ============================================================ */
'use strict';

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
  const [y, m, d] = dateStr.split('-').map(Number);
  const dt = new Date(y, m - 1, d + n);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-${String(dt.getDate()).padStart(2, '0')}`;
}

/** 截止日期展示：与 DateUtils.formatDue 一致（今天 / 明天 / 已逾期 / 周几 M月d日） */
function fmtDue(due, today = todayStr()) {
  if (!due) return '';
  if (due === today) return '今天';
  if (due === addDaysStr(today, 1)) return '明天';
  if (due < today) return '已逾期';
  const [y, m, d] = due.split('-').map(Number);
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][new Date(y, m - 1, d).getDay()];
  return `${week} ${m}月${d}日`;
}

function isOverdue(due, today = todayStr()) { return !!due && due < today; }

function fmtSize(bytes) {
  if (bytes < 1024) return bytes + ' B';
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
  return (bytes / 1024 / 1024).toFixed(1) + ' MB';
}

const $ = (id) => document.getElementById(id);
const els = {};

/* ---------------- Material 图标（与 Compose Icons.Filled.* 对应） ---------------- */
const ICONS = {
  search: 'M15.5 14h-.79l-.28-.27a6.5 6.5 0 1 0-.7.7l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0A4.5 4.5 0 1 1 14 9.5 4.5 4.5 0 0 1 9.5 14z',
  sort: 'M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z',
  sync: 'M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46A7.93 7.93 0 0 0 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6 0-1.01.25-1.97.7-2.8L5.24 7.74A7.93 7.93 0 0 0 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z',
  more: 'M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z',
  add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z',
  back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
  clear: 'M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 12z',
  delete: 'M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z',
  undo: 'M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z',
  upload: 'M9 16h6v-6h4l-7-7-7 7h4zm-4 2h14v2H5z',
  check_circle: 'M16.59 7.58 10 14.17l-2.59-2.58L6 13l4 4 8-8zM12 2A10 10 0 1 0 2 12a10 10 0 0 0 10 10zm0 18a8 8 0 1 1 8-8 8 8 0 0 1-8 8z',
  circle: 'M12 2A10 10 0 1 0 2 12a10 10 0 0 0 10 10zm0 18a8 8 0 1 1 8-8 8 8 0 0 1-8 8z',
  visibility: 'M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17a5 5 0 1 1 5-5 5 5 0 0 1-5 5zm0-8a3 3 0 1 0 3 3 3 3 0 0 0-3-3z',
  visibility_off: 'M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.02 2.02c1.16-1.06 2.07-2.45 2.65-4.11-1.72-4.38-6-7.49-11-7.49-1.28 0-2.49.2-3.64.55l2.14 2.14A4.99 4.99 0 0 1 12 7zM2 4.27l2.28 2.28.46.46A11.8 11.8 0 0 0 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.82l3.35 3.35L21.14 20.6 3.41 3.27 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78 3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z',
};

function icon(name) {
  return `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${ICONS[name] || ''}"/></svg>`;
}

function hydrateIcons(root = document) {
  root.querySelectorAll('[data-icon]').forEach((el) => { el.innerHTML = icon(el.dataset.icon); });
}

/* ---------------- 常量（与 TaskFilter.kt / SortMode 一致） ---------------- */
/* 日历（🗓）为本原型提案项：对齐 Web 端，真实 App 尚未实现 */
const SMART_VIEWS = [
  { key: 'myday', label: '我的一天', icon: '☀' },
  { key: 'important', label: '重要', icon: '★' },
  { key: 'planned', label: '已计划', icon: '📅' },
  { key: 'calendar', label: '日历', icon: '🗓' },
  { key: 'all', label: '所有任务', icon: '📋' },
  { key: 'completed', label: '已完成', icon: '✅' },
  { key: 'trash', label: '回收站', icon: '🗑' },
];
const VIEW_LABELS = Object.fromEntries(SMART_VIEWS.map((v) => [v.key, v.label]));
const SORT_MODES = [
  { key: 'SMART', label: '智能排序' },
  { key: 'DUE', label: '按截止日期' },
  { key: 'IMPORTANCE', label: '按重要性' },
  { key: 'ALPHA', label: '按名称' },
  { key: 'CREATED', label: '按创建时间' },
  { key: 'MANUAL', label: '手动排序' },
];
const REPEAT_OPTIONS = [
  { key: 'NONE', label: '不重复' },
  { key: 'DAILY', label: '每天' },
  { key: 'WEEKLY', label: '每周' },
  { key: 'MONTHLY', label: '每月' },
  { key: 'YEARLY', label: '每年' },
];
const LIST_COLORS = ['#3b6fd4', '#107C10', '#D13438', '#FFB900', '#8764B8', '#00B7C3', '#E86A92', '#7A7574'];
/** 官方云端服务器（真实实现：SettingsStore.DEFAULT_BASE_URL） */
const DEFAULT_BASE_URL = 'https://todo.codesue.dev';

/* ---------------- 状态 ---------------- */
const state = {
  screen: 'login',           // login | main | detail
  filter: { type: 'myday', listId: null, tagId: null, keyword: '', includeCompleted: false },
  sort: 'SMART',
  calView: 'month',          // month | week
  calAnchor: todayStr(),     // 日历当前聚焦日期（任一日期）
  theme: 'light',
  appearance: 'system',    // light | dark | system
  fontScale: 1,
  notifications: true,
  syncStatus: 'idle',       // idle | syncing | error
  wide: false,               // 宽屏（折叠屏展开）：三栏「导航栏 | 列表 | 详情」
  selectedTaskId: null,
  selectionMode: false,
  selectedIds: new Set(),
  searchFilters: { listId: null, tagId: null, priority: null, date: null },
  quickPreview: [],
  quickRemoved: [],
  screenReturn: 'main',
  syncing: false,
  lastSyncText: '尚未同步',
  data: null,                // { folders, lists, tags, tasks, steps, attachments }（Map 结构）
  uid: 100,
  loginMode: 'login',        // login | register
  baseUrl: DEFAULT_BASE_URL, // 当前生效的服务器地址（真实实现存 DataStore）
  showServer: false,         // 「设置自建服务器」是否展开
};

function loadData() {
  const seed = buildSeedData();
  state.data = {
    folders: new Map(seed.folders.map((x) => [x.id, x])),
    lists: new Map(seed.lists.map((x) => [x.id, x])),
    tags: new Map(seed.tags.map((x) => [x.id, x])),
    tasks: new Map(seed.tasks.map((x) => [x.id, x])),
    steps: new Map(seed.steps.map((x) => [x.id, x])),
    attachments: new Map(seed.attachments.map((x) => [x.id, x])),
  };
}

function newId(prefix) { return `${prefix}${++state.uid}`; }
function nowHM() {
  const d = new Date();
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}
function touch(t) { t.updatedAt = `${todayStr()}T${nowHM()}:00`; }

/* ---------------- 本地查询（对齐真实过滤逻辑） ---------------- */
function liveTasks() { return [...state.data.tasks.values()].filter((t) => !t.deleted); }

function tasksOfView() {
  const today = todayStr();
  const f = state.filter;
  let tasks;
  if (f.type === 'trash') {
    tasks = [...state.data.tasks.values()].filter((t) => t.deleted);
  } else if (f.type === 'myday') {
    tasks = liveTasks().filter((t) => !t.completed &&
      ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today)));
  } else if (f.type === 'important') {
    tasks = liveTasks().filter((t) => !t.completed && t.important);
  } else if (f.type === 'planned') {
    tasks = liveTasks().filter((t) => !t.completed && t.dueDate);
  } else if (f.type === 'all') {
    tasks = liveTasks().filter((t) => !t.completed);
  } else if (f.type === 'completed') {
    tasks = liveTasks().filter((t) => t.completed);
  } else if (f.type === 'list') {
    tasks = liveTasks().filter((t) => t.listId === f.listId && !t.completed);
  } else if (f.type === 'tag') {
    tasks = liveTasks().filter((t) => !t.completed && (t.tagIds || []).includes(f.tagId));
  } else if (f.type === 'search') {
    const kw = (f.keyword || '').toLowerCase();
    tasks = liveTasks().filter((t) => (t.title || '').toLowerCase().includes(kw) && matchesSearchFilters(t));
    if (!f.includeCompleted) tasks = tasks.filter((t) => !t.completed);
  } else {
    tasks = liveTasks().filter((t) => !t.completed);
  }
  return applyClientSort(tasks);
}

function applyClientSort(tasks) {
  const arr = [...tasks];
  const s = state.sort;
  if (s === 'DUE') arr.sort((a, b) => (a.dueDate || '9999').localeCompare(b.dueDate || '9999'));
  else if (s === 'IMPORTANCE') arr.sort((a, b) => (b.important ? 1 : 0) - (a.important ? 1 : 0));
  else if (s === 'ALPHA') arr.sort((a, b) => (a.title || '').localeCompare(b.title || '', 'zh'));
  else if (s === 'CREATED') arr.sort((a, b) => (a.createdAt || '').localeCompare(b.createdAt || ''));
  else if (s === 'MANUAL') arr.sort((a, b) => (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9));
  return arr;
}

/** 我的一天建议区：重要或今天截止（未加入我的一天） */
function suggestions() {
  const today = todayStr();
  return liveTasks().filter((t) => !t.completed &&
    (!t.myDayDate || t.myDayDate > today) &&
    (t.important || (t.dueDate && t.dueDate <= today)));
}

/** 今日任务（含已完成，未删除）：我的一天日期 ≤ 今天，或截止日期 ≤ 今天（对齐服务端 myday + completed=true 语义） */
function todayTasksAll() {
  const today = todayStr();
  return liveTasks().filter((t) =>
    (t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today));
}

/** 今日任务排序：未完成在前，组内重要优先、按截止日期（与智能排序一致） */
function sortTodayTasks(tasks) {
  const done = tasks.filter((t) => t.completed);
  const pending = tasks.filter((t) => !t.completed).sort((a, b) =>
    (b.important ? 1 : 0) - (a.important ? 1 : 0) ||
    (a.dueDate || '9999').localeCompare(b.dueDate || '9999') ||
    (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9));
  return { pending, done };
}

function stepsOfTask(taskId) {
  return [...state.data.steps.values()].filter((s) => s.taskId === taskId)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
}
function attachmentsOfTask(taskId) {
  return [...state.data.attachments.values()].filter((a) => a.taskId === taskId);
}
function listById(id) { return id ? state.data.lists.get(id) : null; }

/* ---------------- 屏幕切换 ----------------
 * 窄屏：login / main / detail 三者互斥（详情整屏）。
 * 宽屏：main 常驻，右栏二选一——选中任务显示详情，未选中显示「我的一天」面板；
 *       login 仍独占整屏。
 */
function showScreen(name) {
  state.screen = name;
  const wide = state.wide;
  els.screenSettings.classList.toggle('hidden', name !== 'settings');
  els.screenLogin.classList.toggle('hidden', name !== 'login');
  els.screenMain.classList.toggle('hidden', name === 'login' || name === 'settings' || (!wide && name === 'detail'));
  els.screenMyday.classList.toggle('hidden', name === 'login' || name === 'settings' || !wide || !!state.selectedTaskId);
  els.screenDetail.classList.toggle('hidden', name === 'login' || name === 'settings' || (!wide && name !== 'detail') || !state.selectedTaskId);
  els.phone.classList.toggle('show-login', name === 'login');
  if (name === 'settings') renderSettings();
  if (name === 'main') renderDrawer();
  if (name === 'main' || (wide && name === 'detail')) renderMain();
}

/** 宽屏右栏：选中任务 → 详情；未选中 → 「我的一天」面板 */
function renderRightPane() {
  if (!state.wide) return;
  if (state.selectedTaskId) {
    els.screenMyday.classList.add('hidden');
    els.screenDetail.classList.remove('hidden');
    renderDetail();
  } else {
    els.screenDetail.classList.add('hidden');
    els.screenMyday.classList.remove('hidden');
    renderMyDay();
  }
}

/** 宽屏 / 窄屏切换（折叠屏展开 ↔ 折叠） */
function setWide(on) {
  state.wide = on;
  els.phone.classList.toggle('wide', on);
  $('proto-wide').textContent = on ? '📱 手机' : '📱 折叠屏';
  showScreen(state.screen === 'login' ? 'login' : state.screen);
  renderDetail();
}

/* ---------------- 登录页（模拟） ---------------- */
function initLogin() {
  $('login-baseurl').value = state.baseUrl;
  $('login-email').value = MOCK_USER.email;
  $('login-password').value = '123456';

  $('login-eye').addEventListener('click', () => {
    const input = $('login-password');
    const show = input.type === 'password';
    input.type = show ? 'text' : 'password';
    $('login-eye').innerHTML = icon(show ? 'visibility_off' : 'visibility');
  });

  // 「设置自建服务器」：默认收起，展开后露出地址输入框
  $('login-server-toggle').addEventListener('click', () => {
    state.showServer = !state.showServer;
    renderServerSetting();
  });
  renderServerSetting();

  $('login-toggle').addEventListener('click', () => {
    state.loginMode = state.loginMode === 'login' ? 'register' : 'login';
    const reg = state.loginMode === 'register';
    $('login-displayname-wrap').classList.toggle('hidden', !reg);
    $('login-submit').textContent = reg ? '注 册' : '登 录';
    $('login-toggle').textContent = reg ? '已有账号？去登录' : '没有账号？去注册';
  });

  $('login-submit').addEventListener('click', () => {
    const err = $('login-error');
    const pwd = $('login-password').value;
    if (pwd.length < 6) {
      err.textContent = '密码至少 6 位';
      err.classList.remove('hidden');
      return;
    }
    err.classList.add('hidden');
    // 服务器地址：填了就用填的；清空则回落到官方云端
    const typed = $('login-baseurl').value.trim();
    state.baseUrl = typed || DEFAULT_BASE_URL;
    $('login-baseurl').value = state.baseUrl;
    $('login-submit').innerHTML = '<span class="spinner"></span>';
    $('login-submit').disabled = true;
    setTimeout(() => {
      $('login-submit').textContent = state.loginMode === 'register' ? '注 册' : '登 录';
      $('login-submit').disabled = false;
      state.lastSyncText = '刚刚同步 ' + nowHM();
      showScreen('main');
      renderDrawer();
      toast(`${state.loginMode === 'register' ? '注册' : '登录'}成功（模拟）· ${state.baseUrl}`);
    }, 700);
  });
}

/** 渲染「设置自建服务器」区域的展开/收起 */
function renderServerSetting() {
  $('login-baseurl-wrap').classList.toggle('hidden', !state.showServer);
  $('login-server-toggle').textContent = state.showServer ? '收起服务器设置' : '设置自建服务器';
}

/* ---------------- 主界面渲染 ---------------- */
function renderMain() {
  const f = state.filter;
  els.viewTitle.textContent = f.type === 'list'
    ? ((listById(f.listId) || {}).name || '清单任务')
    : f.type === 'tag' ? `# ${(state.data.tags.get(f.tagId) || {}).name || '标签'}`
    : f.type === 'search' ? `搜索: ${f.keyword}` : (VIEW_LABELS[f.type] || '');
  els.viewSync.textContent = state.lastSyncText;
  renderBatchBar();
  $('search-filters').classList.toggle('hidden', f.type !== 'search');
  const adding = f.type !== 'trash' && f.type !== 'settings';
  // 回收站视图不提供添加入口（FAB 与底部快速输入栏均隐藏）
  els.fab.classList.toggle('hidden', !adding);
  els.quickAdd.classList.toggle('hidden', !adding);
  renderContent();
  renderRail();
  renderRightPane();  // 宽屏右栏随中栏视图/数据联动
}

/** 全量刷新：抽屉计数 + 列表 + 宽屏右栏（数据变更后统一走这里） */
function refreshAll() {
  renderDrawer();
  renderMain();
}

/** 智能列表计数（抽屉角标与导航栏共用） */
function navCounts() {
  const today = todayStr();
  const live = liveTasks();
  return {
    myday: live.filter((t) => !t.completed && ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today))).length,
    important: live.filter((t) => !t.completed && t.important).length,
    completed: live.filter((t) => t.completed).length,
    trash: [...state.data.tasks.values()].filter((t) => t.deleted).length,
  };
}

function matchesSearchFilters(t) {
  const sf = state.searchFilters;
  if (sf.listId && t.listId !== sf.listId) return false;
  if (sf.tagId && !(t.tagIds || []).includes(sf.tagId)) return false;
  if (sf.priority === 'high' && !t.important) return false;
  if (sf.priority === 'normal' && t.important) return false;
  const today = todayStr();
  if (sf.date === 'overdue' && !isOverdue(t.dueDate)) return false;
  if (sf.date === 'today' && t.dueDate !== today) return false;
  if (sf.date === 'week' && (!t.dueDate || t.dueDate < today || t.dueDate > addDaysStr(today, 7))) return false;
  return true;
}

function groupTasks(tasks) {
  const groups = [];
  const add = (label, items) => { if (items.length) groups.push({ label, tasks: items }); };
  if (state.filter.type === 'planned') {
    const today = todayStr();
    const tomorrow = addDaysStr(today, 1);
    const [y, m, d] = today.split('-').map(Number);
    const weekEnd = addDaysStr(today, (7 - new Date(y, m - 1, d).getDay()) % 7);
    add('已逾期', tasks.filter((t) => isOverdue(t.dueDate)));
    add('今天', tasks.filter((t) => t.dueDate === today));
    add('明天', tasks.filter((t) => t.dueDate === tomorrow));
    add('本周', tasks.filter((t) => t.dueDate > tomorrow && t.dueDate <= weekEnd));
    add('以后', tasks.filter((t) => t.dueDate > weekEnd));
  } else if (state.filter.type === 'completed') {
    const dates = [...new Set(tasks.map((t) => (t.updatedAt || t.createdAt || todayStr()).slice(0, 10)))].sort().reverse();
    dates.forEach((date) => add(date === todayStr() ? '今天完成' : `${Number(date.slice(5, 7))}月${Number(date.slice(8))}日完成`, tasks.filter((t) => (t.updatedAt || t.createdAt || todayStr()).slice(0, 10) === date)));
  } else {
    add('未完成', tasks.filter((t) => !t.completed));
    add('已完成', tasks.filter((t) => t.completed));
  }
  return groups;
}

function emptyStateHtml(type) {
  const icons = { myday: '☀', important: '★', planned: '📅', completed: '✅', trash: '🗑', search: '🔍', tag: '#', calendar: '🗓' };
  let text = '暂无任务，点击添加开始记录';
  if (type === 'myday') text = '今天还没有任务，添加一件小事开始吧';
  else if (type === 'trash') text = '回收站是空的';
  else if (type === 'search') text = '没有找到相关任务，试试调整关键词或筛选';
  else if (type === 'tag') text = '这个标签还没有任务，点击添加';
  else if (type === 'completed') text = '还没有已完成的任务';
  else if (type === 'important') text = '还没有重要任务';
  return `<div class="empty-state"><div class="empty-icon">${icons[type] || '📋'}</div><div class="empty-text">${text}</div>${type === 'trash' ? '' : '<button class="text-btn primary" data-empty-add type="button">＋ 添加任务</button>'}</div>`;
}

function renderContent() {
  const f = state.filter;
  if (f.type === 'calendar') { renderCalendar(); return; }
  if (f.type === 'search') renderSearchFilters();
  const frag = [];
  if (f.type === 'myday') {
    const sugg = suggestions();
    if (sugg.length) {
      frag.push('<div class="suggest-card"><div class="suggest-card-title">💡 建议 · 重要或今天截止</div>');
      sugg.slice(0, 3).forEach((t) => {
        frag.push(`<div class="suggest-row"><span class="suggest-title">${t.important ? '⭐ ' : ''}${escapeHtml(t.title)}</span>
          ${t.dueDate ? `<span class="suggest-due${isOverdue(t.dueDate) ? ' overdue' : ''}">${fmtDue(t.dueDate)}</span>` : ''}
          <button class="suggest-add" data-add-myday="${t.id}" type="button">＋ 加入</button></div>`);
      });
      frag.push('</div>');
    }
  }
  const tasks = tasksOfView();
  if (!tasks.length) frag.push(emptyStateHtml(f.type));
  else {
    groupTasks(tasks).forEach((g) => {
      frag.push(`<div class="group-header">${escapeHtml(g.label)} (${g.tasks.length})</div>`);
      frag.push(g.tasks.map(taskCardHtml).join(''));
    });
  }
  els.mainContent.innerHTML = frag.join('');
}

function taskCardHtml(t) {
  const inTrash = state.filter.type === 'trash';
  const chips = taskChips(t);
  let right;
  if (inTrash) {
    right = `<span class="task-trash-actions">
      <button class="text-btn" data-restore="${t.id}" type="button">恢复</button>
      <button class="text-btn danger" data-purge="${t.id}" type="button">彻底删除</button>
    </span>`;
  } else {
    right = t.important ? '<span class="task-star">★</span>' : '';
  }
  const selected = state.selectedTaskId === t.id ? ' selected' : '';
  const check = inTrash ? '<span class="task-trash-icon">' + icon('delete') + '</span>'
    : state.selectionMode
      ? `<button class="task-check batch-check${state.selectedIds.has(t.id) ? ' checked' : ''}" data-select-task="${t.id}" type="button">${icon(state.selectedIds.has(t.id) ? 'check_circle' : 'circle')}</button>`
      : `<button class="task-check" data-toggle="${t.id}" type="button" title="${t.completed ? '标记未完成' : '标记完成'}">${icon(t.completed ? 'check_circle' : 'circle')}</button>`;
  return `<div class="task-card${t.completed ? ' completed' : ''}${selected}" data-task="${t.id}">
    ${check}
    <div class="task-main">
      <div class="task-title" title="${escapeHtml(t.title)}">${escapeHtml(t.title)}</div>
      ${chips.length ? `<div class="task-chips">${chips.map((c) => `<span class="task-chip ${c.cls || ''}">${c.text}</span>`).join('')}</div>` : ''}
    </div>
    ${right}
  </div>`;
}

/** 任务行 chips：日期 / 清单 / 标签 / 优先级，长标题由 CSS 单行省略 */
function taskChips(t) {
  const today = todayStr();
  const chips = [];
  if (t.dueDate) chips.push({ text: '📅 ' + fmtDue(t.dueDate, today), cls: isOverdue(t.dueDate, today) ? 'overdue' : '' });
  const list = listById(t.listId);
  chips.push({ text: (list ? `${list.icon || '📄'} ${list.name}` : '未归类') + (t.dueTime ? ` · ${t.dueTime}` : ''), cls: 'list' });
  (t.tagIds || []).forEach((gid) => {
    const g = state.data.tags.get(gid);
    if (g && !g.deleted) chips.push({ text: '# ' + g.name, cls: 'tag' });
  });
  if (t.important) chips.push({ text: '★ 高优先级', cls: 'priority' });
  return chips;
}

function repeatLabel(key) { return (REPEAT_OPTIONS.find((o) => o.key === key) || {}).label || '不重复'; }

/* ---------------- 主界面交互（事件委托） ---------------- */
/** 任务列表 / 我的一天面板共用的点击处理（宽屏右栏与中栏一致） */
function onTaskListClick(e) {
  if (Date.now() - gesture.lastSwipeAt < 300) return;
  if (e.target.closest('[data-empty-add]')) { openAddDialog(); return; }
  const select = e.target.closest('[data-select-task]');
  if (select) {
    const id = select.dataset.selectTask;
    if (state.selectedIds.has(id)) state.selectedIds.delete(id); else state.selectedIds.add(id);
    renderContent(); renderBatchBar(); return;
  }
  const addMyday = e.target.closest('[data-add-myday]');
  if (addMyday) { setMyDay(addMyday.dataset.addMyday, todayStr()); return; }
  if (e.target.closest('[data-myday-add]')) { openAddDialog({ myDay: true }); return; }
  const restore = e.target.closest('[data-restore]');
  if (restore) { restoreTask(restore.dataset.restore); return; }
  const purge = e.target.closest('[data-purge]');
  if (purge) {
    openConfirm('彻底删除', '该任务将被彻底清除（记录保留 purged 标记，模拟为直接移除），确定吗？', '彻底删除', true, () => {
      purgeTask(purge.dataset.purge);
    });
    return;
  }
  const toggle = e.target.closest('[data-toggle]');
  if (toggle) { toggleComplete(toggle.dataset.toggle); return; }
  const card = e.target.closest('[data-task]');
  if (card && state.filter.type !== 'trash') {
    if (state.selectionMode) {
      const id = card.dataset.task;
      if (state.selectedIds.has(id)) state.selectedIds.delete(id); else state.selectedIds.add(id);
      renderContent(); renderBatchBar();
    } else openTask(card.dataset.task);
  }
}

function initMainEvents() {
  els.mainContent.addEventListener('click', onTaskListClick);
  els.mydayBody.addEventListener('click', onTaskListClick);

  // 顶栏
  $('btn-menu').addEventListener('click', () => setDrawer(true));
  $('btn-search').addEventListener('click', () => {
    els.searchBar.classList.toggle('hidden');
    if (!els.searchBar.classList.contains('hidden')) $('search-input').focus();
  });
  $('btn-sort').addEventListener('click', (e) => {
    e.stopPropagation();
    openMenu(e.currentTarget, SORT_MODES.map((m) => ({
      label: m.label,
      checked: state.sort === m.key,
      onClick: () => { state.sort = m.key; renderContent(); },
    })), 'right');
  });
  $('btn-sync').addEventListener('click', () => fakeSync());

  // 底部快速输入栏：回车 / 点发送即建（智能语法），与 FAB 弹窗互补
  $('quick-add-input').addEventListener('input', (e) => {
    const value = e.target.value.trim();
    $('quick-add-send').disabled = !value;
    state.quickPreview = value ? parseSmartSyntax(value).parsed : [];
    state.quickRemoved = [];
    renderQuickPreview();
  });
  $('quick-add-input').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); quickCreate(); }
  });
  $('quick-add-send').addEventListener('click', () => quickCreate());
  $('btn-more').addEventListener('click', (e) => {
    e.stopPropagation();
    openMenu(e.currentTarget, [
      { label: '批量选择', onClick: enterSelectionMode },
      { label: '设置', onClick: openSettings },
      { label: '清除已完成任务', onClick: () => {
        openConfirm('清除已完成任务', '将删除所有已完成的任务（会同步到其他设备），确定吗？', '确定', true, clearCompleted);
      } },
      { label: '退出登录', onClick: logout },
    ], 'right');
  });

  // 搜索栏
  $('search-input').addEventListener('input', () => {
    $('btn-search-clear').classList.toggle('hidden', !$('search-input').value);
    $('btn-search-go').disabled = !$('search-input').value.trim();
  });
  $('btn-search-clear').addEventListener('click', () => {
    $('search-input').value = '';
    $('btn-search-clear').classList.add('hidden');
    $('btn-search-go').disabled = true;
    if (state.filter.type === 'search') { state.filter = { type: 'myday', listId: null, keyword: '', includeCompleted: false }; renderMain(); }
    $('search-input').focus();
  });
  $('search-include').addEventListener('change', () => {
    if (state.filter.type === 'search') {
      state.filter.includeCompleted = $('search-include').checked;
      renderMain();
    }
  });
  $('search-filters').addEventListener('click', (e) => {
    const list = e.target.closest('[data-filter-list]');
    const tag = e.target.closest('[data-filter-tag]');
    const extra = e.target.closest('[data-filter-priority], [data-filter-date], [data-filter-clear]');
    if (list) state.searchFilters.listId = state.searchFilters.listId === list.dataset.filterList ? null : list.dataset.filterList;
    else if (tag) state.searchFilters.tagId = state.searchFilters.tagId === tag.dataset.filterTag ? null : tag.dataset.filterTag;
    else if (extra) {
      if (extra.hasAttribute('data-filter-clear')) state.searchFilters = { listId: null, tagId: null, priority: null, date: null };
      if (extra.dataset.filterPriority) state.searchFilters.priority = state.searchFilters.priority === extra.dataset.filterPriority ? null : extra.dataset.filterPriority;
      if (extra.dataset.filterDate) state.searchFilters.date = state.searchFilters.date === extra.dataset.filterDate ? null : extra.dataset.filterDate;
    } else return;
    renderMain();
  });
  $('btn-search-go').addEventListener('click', () => {
    const kw = $('search-input').value.trim();
    if (!kw) return;
    state.filter = { type: 'search', listId: null, keyword: kw, includeCompleted: $('search-include').checked };
    state.searchFilters = { listId: null, tagId: null, priority: null, date: null };
    renderMain();
  });

  // FAB
  els.fab.addEventListener('click', () => openAddDialog());

  // 退出登录（抽屉内）
  $('btn-logout').addEventListener('click', logout);
}

function renderSearchFilters() {
  const sf = state.searchFilters;
  $('search-filters').classList.remove('hidden');
  $('filter-lists').innerHTML = [...state.data.lists.values()].map((l) =>
    `<button class="chip${sf.listId === l.id ? ' selected' : ''}" data-filter-list="${l.id}" type="button">${l.icon || '📄'} ${escapeHtml(l.name)}</button>`).join('');
  $('filter-tags').innerHTML = [...state.data.tags.values()].filter((g) => !g.deleted).map((g) =>
    `<button class="chip${sf.tagId === g.id ? ' selected' : ''}" data-filter-tag="${g.id}" type="button"># ${escapeHtml(g.name)}</button>`).join('');
  $('filter-extra').querySelectorAll('[data-filter-priority], [data-filter-date]').forEach((b) => {
    b.classList.toggle('selected', sf.priority === b.dataset.filterPriority || sf.date === b.dataset.filterDate);
  });
}

function enterSelectionMode() {
  if (state.filter.type === 'trash') { toast('回收站请使用行内恢复或删除'); return; }
  state.selectionMode = true;
  state.selectedIds.clear();
  renderMain();
}

function renderBatchBar() {
  els.batchBar.classList.toggle('hidden', !state.selectionMode);
  $('batch-count').textContent = `已选 ${state.selectedIds.size} 项`;
}

function initBatchEvents() {
  $('batch-close').addEventListener('click', () => { state.selectionMode = false; state.selectedIds.clear(); renderMain(); });
  $('batch-all').addEventListener('click', () => {
    const ids = tasksOfView().map((t) => t.id);
    if (ids.every((id) => state.selectedIds.has(id))) state.selectedIds.clear(); else ids.forEach((id) => state.selectedIds.add(id));
    renderMain();
  });
  $('batch-bar').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-batch]');
    if (!btn) return;
    const ids = [...state.selectedIds];
    if (!ids.length) { toast('请先选择任务'); return; }
    const action = btn.dataset.batch;
    if (action === 'complete') {
      ids.forEach((id) => { const t = state.data.tasks.get(id); if (t && !t.completed) { t.completed = true; touch(t); } });
      finishBatch(`已完成 ${ids.length} 个任务`);
    } else if (action === 'delete') {
      openConfirm('批量删除', `确定删除选中的 ${ids.length} 个任务吗？`, '删除', true, () => {
        ids.forEach((id) => { const t = state.data.tasks.get(id); if (t) { t.deleted = true; touch(t); } });
        finishBatch(`已删除 ${ids.length} 个任务`);
      });
    } else if (action === 'move') {
      openMenu(btn, [...state.data.lists.values()].map((l) => ({ label: `${l.icon || '📄'} ${l.name}`, onClick: () => {
        ids.forEach((id) => { const t = state.data.tasks.get(id); if (t) { t.listId = l.id; touch(t); } });
        finishBatch(`已移动到「${l.name}」`);
      } })));
    } else if (action === 'tag') {
      openMenu(btn, [...state.data.tags.values()].filter((g) => !g.deleted).map((g) => ({ label: `# ${g.name}`, onClick: () => {
        ids.forEach((id) => { const t = state.data.tasks.get(id); if (t) { t.tagIds = [...new Set([...(t.tagIds || []), g.id])]; touch(t); } });
        finishBatch(`已添加标签「${g.name}」`);
      } })));
    } else if (action === 'priority') {
      openMenu(btn, [{ label: '★ 高优先级', onClick: () => batchPriority(ids, true) }, { label: '普通优先级', onClick: () => batchPriority(ids, false) }]);
    }
  });
}

function batchPriority(ids, important) {
  ids.forEach((id) => { const t = state.data.tasks.get(id); if (t) { t.important = important; touch(t); } });
  finishBatch(important ? '已设为高优先级' : '已设为普通优先级');
}

function finishBatch(message) {
  state.selectionMode = false;
  state.selectedIds.clear();
  refreshAll();
  toast(message);
}

function logout() {
  setDrawer(false);
  showScreen('login');
  toast('已退出登录（模拟）');
}

function toggleComplete(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  t.completed = !t.completed;
  touch(t);
  if (t.completed && t.repeatType && t.repeatType !== 'NONE') {
    toast('重复任务的下一次由服务端生成（模拟）');
  }
  refreshAll();
}

function setMyDay(id, date) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  t.myDayDate = date;
  touch(t);
  refreshAll();
  toast(date ? '已加入我的一天' : '已从我的一天移除');
}

/** 软删除（进回收站）+ Snackbar 撤销（对齐真实实现的 restoreTask） */
function softDeleteTask(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  t.deleted = true;
  touch(t);
  if (state.selectedTaskId === id) state.selectedTaskId = null;
  refreshAll();
  toast('任务已删除', '撤销', () => {
    t.deleted = false;
    touch(t);
    refreshAll();
  });
}

/** 回收站内彻底清除（模拟 purged：直接移除） */
function purgeTask(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  state.data.tasks.delete(id);
  if (state.selectedTaskId === id) state.selectedTaskId = null;
  refreshAll();
  toast('已彻底删除');
}

function restoreTask(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  t.deleted = false;
  touch(t);
  refreshAll();
  toast('已恢复');
}

function clearCompleted() {
  let n = 0;
  liveTasks().forEach((t) => { if (t.completed) { t.deleted = true; touch(t); n++; } });
  refreshAll();
  toast(n ? `已清除 ${n} 个已完成任务` : '没有已完成的任务');
}

/* ---------------- 同步（模拟；顶栏按钮与下拉刷新共用） ---------------- */
function fakeSync() {
  if (state.syncing) return;
  state.syncing = true;
  state.syncStatus = 'syncing';
  $('btn-sync').classList.add('spinning');
  els.viewSync.textContent = '正在同步…';
  setTimeout(() => {
    state.syncing = false;
    state.syncStatus = 'idle';
    $('btn-sync').classList.remove('spinning');
    state.lastSyncText = '刚刚同步 ' + nowHM();
    els.viewSync.textContent = state.lastSyncText;
    toast('同步完成（模拟）');
    if (state.screen === 'settings') renderSettings();
  }, 1200);
}

/* ---------------- 底部快速输入栏（提案） ----------------
 * 复用添加任务弹窗的智能语法解析；清单 / 标签继承当前视图预填。 */
function renderQuickPreview() {
  let box = $('quick-preview');
  if (!box) {
    box = document.createElement('div');
    box.id = 'quick-preview';
    box.className = 'quick-preview hidden';
    $('quick-add').before(box);
    box.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-quick-remove]');
      if (!btn) return;
      state.quickRemoved.push(Number(btn.dataset.quickRemove));
      renderQuickPreview();
    });
  }
  const visible = state.quickPreview.filter((_, i) => !state.quickRemoved.includes(i));
  box.classList.toggle('hidden', !visible.length);
  box.innerHTML = visible.length ? '<span class="quick-preview-label">识别</span>' + visible.map((label) =>
    `<button class="chip quick-chip" data-quick-remove="${state.quickPreview.indexOf(label)}" type="button" title="点击取消识别">${escapeHtml(label)} ×</button>`).join('') : '';
}

function quickCreate() {
  const input = $('quick-add-input');
  let raw = input.value.trim();
  if (!raw) { input.focus(); return; }
  const p = parseSmartSyntax(raw);
  if (p.tokens) {
    state.quickRemoved.forEach((i) => {
      const token = p.tokens[i];
      if (token && token.raw) raw = raw.replace(token.raw, ' ');
    });
    const remaining = parseSmartSyntax(raw);
    Object.keys(p).forEach((key) => { if (key !== 'parsed' && key !== 'tokens' && key !== 'title') p[key] = remaining[key]; });
    p.title = remaining.title || raw.trim();
    p.parsed = remaining.parsed;
  }
  const t = {
    id: newId('t'),
    listId: p.listId ?? (state.filter.type === 'list' ? state.filter.listId : null),
    title: p.title || raw,
    notes: null,
    dueDate: p.dueDate ?? null,
    dueTime: p.dueTime ?? null,
    dueEndTime: null,
    reminderAt: null,
    important: !!p.important,
    // 我的一天视图下创建自动加入我的一天（对齐 MainViewModel.createTask）
    myDayDate: p.myDayDate ?? (state.filter.type === 'myday' ? todayStr() : null),
    completed: false,
    repeatType: p.repeatType || 'NONE',
    repeatInterval: 1,
    deleted: false,
    // 标签：当前标签视图预填 + 语法解析，合并去重（与弹窗一致）
    tagIds: [...new Set([...(state.filter.type === 'tag' ? [state.filter.tagId] : []), ...(p.tagIds || [])])],
    sortOrder: liveTasks().length * 10 + 10,
    createdAt: `${todayStr()}T${nowHM()}:00`,
    updatedAt: `${todayStr()}T${nowHM()}:00`,
  };
  state.data.tasks.set(t.id, t);
  input.value = '';
  state.quickPreview = [];
  state.quickRemoved = [];
  renderQuickPreview();
  $('quick-add-send').disabled = true;
  refreshAll();
  toast(p.parsed.length ? `✨ 已识别：${p.parsed.join('、')}` : `已添加「${t.title}」`);
}

/* ---------------- 抽屉 ---------------- */
function setDrawer(open) {
  els.drawer.classList.toggle('open', open);
  els.drawerMask.classList.toggle('hidden', !open);
}

function renderDrawer() {
  const counts = navCounts();
  const key = currentKey();

  els.drawerSmart.innerHTML = SMART_VIEWS.map((v) => {
    const count = counts[v.key];
    return `<button class="drawer-item${key === v.key ? ' active' : ''}" data-view="${v.key}" type="button">
      <span class="nav-icon">${v.icon}</span><span class="nav-label">${v.label}</span>
      ${count ? `<span class="nav-count">${count}</span>` : ''}
    </button>`;
  }).join('');

  const folders = [...state.data.folders.values()].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  const lists = [...state.data.lists.values()].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  let html = '';
  folders.forEach((folder) => {
    const folderLists = lists.filter((l) => l.folderId === folder.id);
    html += `<div class="drawer-folder">
      <span class="folder-name">📁 ${escapeHtml(folder.name)}</span>
      <button class="icon-btn-sm" data-folder-rename="${folder.id}" type="button" title="重命名分组">${icon('edit')}</button>
      <button class="icon-btn-sm" data-folder-delete="${folder.id}" type="button" title="删除分组">${icon('delete')}</button>
    </div>`;
    if (!folderLists.length) {
      html += '<div class="drawer-empty-hint" style="padding-left:36px">空分组</div>';
    } else {
      folderLists.forEach((l) => { html += drawerListHtml(l, key); });
    }
  });
  const ungrouped = lists.filter((l) => !l.folderId || !folders.some((f) => f.id === l.folderId));
  if (ungrouped.length) {
    html += '<div class="drawer-section-head" style="padding-top:8px"><span>未分组</span></div>';
    ungrouped.forEach((l) => { html += drawerListHtml(l, key); });
  }
  if (!lists.length && !folders.length) {
    html += '<div class="drawer-empty-hint">暂无清单，点击 + 新建</div>';
  }
  els.drawerLists.innerHTML = html;

  // 标签分区：# 字形 + 名称 + 未完成任务数（与清单计数同口径）
  const tags = [...state.data.tags.values()].filter((g) => !g.deleted);
  els.drawerTags.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => !t.completed && (t.tagIds || []).includes(g.id)).length;
    return `<button class="drawer-item${key === `tag:${g.id}` ? ' active' : ''}" data-view="tag:${g.id}" type="button">
      <span class="nav-icon">#</span><span class="nav-label">${escapeHtml(g.name)}</span>
      ${n ? `<span class="nav-count">${n}</span>` : ''}
    </button>`;
  }).join('') || '<div class="drawer-empty-hint">暂无标签，点击 + 新建</div>';

  els.drawerStorage.textContent = '存储: 本地磁盘';
}

/** 当前视图的选中标识（抽屉 / 导航栏共用） */
function currentKey() {
  const f = state.filter;
  if (f.type === 'list') return `list:${f.listId}`;
  if (f.type === 'tag') return `tag:${f.tagId}`;
  return f.type;
}

function drawerListHtml(l, currentKey) {
  return `<div class="drawer-list-row">
    <button class="drawer-item${currentKey === `list:${l.id}` ? ' active' : ''}" data-view="list:${l.id}" type="button">
      <span class="nav-icon">${l.icon || '📄'}</span><span class="nav-label">${escapeHtml(l.name)}</span>
    </button>
    ${l.color ? `<span class="drawer-list-color" style="background:${escapeHtml(l.color)}"></span>` : ''}
    <button class="icon-btn-sm drawer-list-edit" data-edit-list="${l.id}" type="button" title="编辑清单">${icon('edit')}</button>
  </div>`;
}

/* ---------------- 导航栏（宽屏常驻，对应 NavigationRail） ---------------- */
function renderRail() {
  const counts = navCounts();
  const key = currentKey();

  let html = SMART_VIEWS.map((v) => {
    const count = counts[v.key];
    return `<button class="rail-item${key === v.key ? ' active' : ''}" data-view="${v.key}" type="button">
      <span class="rail-icon">${v.icon}</span><span class="rail-label">${v.label}</span>
      ${count ? `<span class="rail-count">${count}</span>` : ''}
    </button>`;
  }).join('');

  html += '<div class="rail-sep"></div>';
  const lists = [...state.data.lists.values()].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  html += lists.map((l) => `<button class="rail-item${key === `list:${l.id}` ? ' active' : ''}" data-view="list:${l.id}" type="button">
      <span class="rail-icon">${l.icon || '📄'}</span><span class="rail-label">${escapeHtml(l.name)}</span>
    </button>`).join('');

  // 标签分组（放在清单之后）
  const tags = [...state.data.tags.values()].filter((g) => !g.deleted);
  if (tags.length) {
    html += '<div class="rail-sep"></div>';
    html += tags.map((g) => `<button class="rail-item${key === `tag:${g.id}` ? ' active' : ''}" data-view="tag:${g.id}" type="button">
      <span class="rail-icon">#</span><span class="rail-label">${escapeHtml(g.name)}</span>
    </button>`).join('');
  }

  html += `<div class="rail-foot">
    <button class="rail-item" data-rail="new-list" type="button"><span class="rail-icon">＋</span><span class="rail-label">新建清单</span></button>
    <button class="rail-item" data-rail="settings" type="button"><span class="rail-icon">⚙</span><span class="rail-label">设置</span></button>
    <button class="rail-item" data-rail="logout" type="button"><span class="rail-icon">🚪</span><span class="rail-label">退出</span></button>
  </div>`;
  els.rail.innerHTML = html;
}

function initRailEvents() {
  els.rail.addEventListener('click', (e) => {
    const item = e.target.closest('[data-view]');
    if (item) {
      const v = item.dataset.view;
      if (v.startsWith('list:')) {
        state.filter = { type: 'list', listId: v.slice(5), tagId: null, keyword: '', includeCompleted: false };
      } else if (v.startsWith('tag:')) {
        state.filter = { type: 'tag', listId: null, tagId: v.slice(4), keyword: '', includeCompleted: false };
      } else {
        state.filter = { type: v, listId: null, tagId: null, keyword: '', includeCompleted: false };
      }
      renderMain();
      return;
    }
    const rail = e.target.closest('[data-rail]');
    if (!rail) return;
    if (rail.dataset.rail === 'new-list') openListDialog(null);
    else if (rail.dataset.rail === 'settings') openSettings();
    else if (rail.dataset.rail === 'logout') logout();
  });
}

function initDrawerEvents() {
  els.drawerMask.addEventListener('click', () => setDrawer(false));
  els.drawerSmart.addEventListener('click', (e) => {
    const item = e.target.closest('[data-view]');
    if (!item) return;
    const v = item.dataset.view;
    if (v.startsWith('list:')) {
      state.filter = { type: 'list', listId: v.slice(5), tagId: null, keyword: '', includeCompleted: false };
    } else {
      state.filter = { type: v, listId: null, tagId: null, keyword: '', includeCompleted: false };
    }
    setDrawer(false);
    renderMain();
  });
  els.drawerLists.addEventListener('click', (e) => {
    const edit = e.target.closest('[data-edit-list]');
    if (edit) { openListDialog(edit.dataset.editList); return; }
    const rename = e.target.closest('[data-folder-rename]');
    if (rename) { openFolderDialog(rename.dataset.folderRename); return; }
    const del = e.target.closest('[data-folder-delete]');
    if (del) {
      const folder = state.data.folders.get(del.dataset.folderDelete);
      openConfirm('删除分组', `删除分组「${folder.name}」？其中清单将变为未分组。`, '删除', true, () => {
        state.data.folders.delete(folder.id);
        state.data.lists.forEach((l) => { if (l.folderId === folder.id) l.folderId = null; });
        if (state.filter.type === 'list' && !state.data.lists.get(state.filter.listId)) {
          state.filter = { type: 'myday', listId: null, keyword: '', includeCompleted: false };
        }
        renderDrawer();
        renderMain();
        toast('分组已删除');
      });
      return;
    }
    const item = e.target.closest('[data-view]');
    if (item) {
      state.filter = { type: 'list', listId: item.dataset.view.slice(5), tagId: null, keyword: '', includeCompleted: false };
      setDrawer(false);
      renderMain();
    }
  });
  // 标签分区
  els.drawerTags.addEventListener('click', (e) => {
    const item = e.target.closest('[data-view]');
    if (!item) return;
    state.filter = { type: 'tag', listId: null, tagId: item.dataset.view.slice(4), keyword: '', includeCompleted: false };
    setDrawer(false);
    renderMain();
  });
  $('btn-new-folder').addEventListener('click', () => openFolderDialog(null));
  $('btn-new-list').addEventListener('click', () => openListDialog(null));
  $('btn-new-tag').addEventListener('click', () => openTagManageDialog());
  $('btn-manage-tags').addEventListener('click', () => openTagManageDialog());
  $('btn-settings').addEventListener('click', openSettings);
}

/* ---------------- 日历视图（提案：对齐 Web 端） ---------------- */
function calendarTasks() {
  return liveTasks().filter((t) => t.dueDate);
}

function calChipHtml(t, compact) {
  const cls = t.completed ? 'cal-chip completed' : `cal-chip${isOverdue(t.dueDate) ? ' overdue' : ''}`;
  const time = t.dueTime ? `${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}` : '';
  return `<div class="${cls}${compact ? ' compact' : ''}" data-cal-task="${t.id}" title="${escapeHtml(t.title)}">
    ${time ? `<span class="cal-chip-time">${time}</span>` : ''}
    <span class="cal-chip-title">${t.important ? '⭐ ' : ''}${escapeHtml(t.title)}</span>
  </div>`;
}

function calToolbarHtml(title) {
  return `<div class="cal-toolbar">
    <div class="cal-title">${title}</div>
    <div class="cal-actions">
      <div class="cal-view-switch">
        <button class="cal-view-btn${state.calView === 'month' ? ' active' : ''}" data-calview="month" type="button">月</button>
        <button class="cal-view-btn${state.calView === 'week' ? ' active' : ''}" data-calview="week" type="button">周</button>
        <button class="cal-view-btn${state.calView === 'day' ? ' active' : ''}" data-calview="day" type="button">日</button>
        <button class="cal-view-btn${state.calView === 'agenda' ? ' active' : ''}" data-calview="agenda" type="button">议程</button>
      </div>
      <button class="cal-nav-btn" data-cal="prev" type="button">‹</button>
      <button class="cal-today-btn" data-cal="today" type="button">今天</button>
      <button class="cal-nav-btn" data-cal="next" type="button">›</button>
    </div>
  </div>`;
}

function renderCalendar() {
  if (state.calView === 'week') renderWeekGrid();
  else if (state.calView === 'day') renderDayAgenda(true);
  else if (state.calView === 'agenda') renderDayAgenda(false);
  else renderMonthGrid();
  bindCalendarEvents();
}

function renderMonthGrid() {
  const today = todayStr();
  const monthKey = state.calAnchor.slice(0, 7);
  const byDate = new Map();
  calendarTasks().filter((t) => t.dueDate.startsWith(monthKey)).forEach((t) => {
    if (!byDate.has(t.dueDate)) byDate.set(t.dueDate, []);
    byDate.get(t.dueDate).push(t);
  });
  byDate.forEach((arr) => arr.sort((a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99')));

  const [y, m] = monthKey.split('-').map(Number);
  const first = new Date(y, m - 1, 1);
  const startOffset = (first.getDay() + 6) % 7; // 周一 = 0
  const gridStart = new Date(y, m - 1, 1 - startOffset);
  const cellDate = (i) => {
    const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  };

  let html = calToolbarHtml(`${y}年${m}月`);
  html += '<div class="cal-weekdays">' + ['一', '二', '三', '四', '五', '六', '日'].map((w) => `<span>${w}</span>`).join('') + '</div>';
  html += '<div class="cal-grid">';
  for (let i = 0; i < 42; i++) {
    const dateStr = cellDate(i);
    const inMonth = dateStr.startsWith(monthKey);
    const dayTasks = byDate.get(dateStr) || [];
    const shown = dayTasks.slice(0, 3);
    const numHtml = dateStr === today
      ? `<span class="day-badge today-badge">${Number(dateStr.slice(8))}</span>`
      : String(Number(dateStr.slice(8)));
    html += `<div class="cal-cell${inMonth ? '' : ' other-month'}${dateStr === today ? ' today' : ''}" data-cal-date="${dateStr}">
      <div class="cal-day-num">${numHtml}</div>
      <div class="cal-day-tasks">${shown.map((t) => calChipHtml(t)).join('')}
        ${dayTasks.length > 3 ? `<div class="cal-more">+${dayTasks.length - 3}</div>` : ''}</div>
    </div>`;
  }
  html += '</div>';
  els.mainContent.innerHTML = html;
}

const WEEK_ROW_H = 26;
function toMin(s) { const [h, m] = s.split(':').map(Number); return h * 60 + m; }
function fmtWeekRange(ws, we) {
  const [ay, am, ad] = ws.split('-').map(Number);
  const [by, bm, bd] = we.split('-').map(Number);
  if (ay === by && am === bm) return `${am}月${ad}日 – ${bd}日`;
  if (ay === by) return `${am}月${ad}日 – ${bm}月${bd}日`;
  return `${ay}年${am}月${ad}日 – ${by}年${bm}月${bd}日`;
}

function renderWeekGrid() {
  const today = todayStr();
  // 周一开头
  const [y, m, d] = state.calAnchor.split('-').map(Number);
  const dow = (new Date(y, m - 1, d).getDay() + 6) % 7;
  const ws = addDaysStr(state.calAnchor, -dow);
  const days = Array.from({ length: 7 }, (_, i) => addDaysStr(ws, i));

  const weekTasks = calendarTasks().filter((t) => t.dueDate >= ws && t.dueDate <= days[6]);
  const allDay = new Map();
  const timed = new Map();
  weekTasks.forEach((t) => {
    const bucket = t.dueTime ? timed : allDay;
    if (!bucket.has(t.dueDate)) bucket.set(t.dueDate, []);
    bucket.get(t.dueDate).push(t);
  });

  let html = calToolbarHtml(fmtWeekRange(ws, days[6]));
  html += '<div class="week-scroll"><div class="week-head">';
  html += '<div class="week-day-head"></div>';
  html += days.map((dd, i) => `<div class="week-day-head${dd === today ? ' today' : ''}">${['一', '二', '三', '四', '五', '六', '日'][i]}<span class="week-day-num">${Number(dd.slice(8))}</span></div>`).join('');
  html += '</div><div class="week-allday"><div class="week-allday-label">全天</div>';
  html += days.map((dd) => `<div class="week-allday-cell" data-cal-date="${dd}">${(allDay.get(dd) || []).map((t) => calChipHtml(t, true)).join('')}</div>`).join('');
  html += '</div><div class="week-hours">';
  // 时间刻度列
  html += '<div class="week-gutter">';
  for (let h = 0; h < 24; h++) {
    html += `<div class="week-hour-label" style="top:${h * WEEK_ROW_H + 4}px">${String(h).padStart(2, '0')}:00</div>`;
  }
  html += '</div>';
  // 7 天列：小时槽背景 + 绝对定位事件块（泳道防重叠）
  html += days.map((dd) => {
    const dayTimed = (timed.get(dd) || []).sort((a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99'));
    const laneEnds = [];
    const events = dayTimed.map((t) => {
      const start = toMin(t.dueTime);
      const end = t.dueEndTime && toMin(t.dueEndTime) > start ? toMin(t.dueEndTime) : start + 60;
      let lane = laneEnds.findIndex((e) => e <= start);
      if (lane === -1) { lane = laneEnds.length; laneEnds.push(0); }
      laneEnds[lane] = end;
      return { t, start, end, lane };
    });
    const lanes = Math.max(1, laneEnds.length);
    const slots = Array.from({ length: 24 }, (_, h) => `<div class="week-slot" data-cal-slot="${dd}T${String(h).padStart(2, '0')}:00"></div>`).join('');
    const evHtml = events.map(({ t, start, end, lane }) => {
      const w = 100 / lanes;
      const height = Math.max(16, (end - start) / 60 * WEEK_ROW_H - 2);
      const top = start / 60 * WEEK_ROW_H + 1;
      const left = `calc(${lane * w}% + 1px)`;
      return `<div class="week-event${isOverdue(t.dueDate) ? ' overdue' : ''}${t.completed ? ' completed' : ''}"
        data-cal-task="${t.id}" title="${escapeHtml(t.title)}"
        style="top:${top}px;height:${height}px;left:${left};width:calc(${w}% - 3px)">
        <span class="cal-chip-time">${t.dueTime}</span> ${escapeHtml(t.title)}</div>`;
    }).join('');
    return `<div class="week-day-col" data-cal-date="${dd}">${slots}${evHtml}</div>`;
  }).join('');
  // 当前时间红线（仅查看本周时显示）
  if (days.includes(today)) {
    const now = new Date();
    const top = (now.getHours() * 60 + now.getMinutes()) / 60 * WEEK_ROW_H;
    html += `<div class="now-line" style="top:${top}px"></div>`;
  }
  html += '</div></div>';
  els.mainContent.innerHTML = html;

  // 滚动到当前时段附近
  const scroll = els.mainContent.querySelector('.week-scroll');
  if (scroll) scroll.scrollTop = Math.max(0, (new Date().getHours() - 2) * WEEK_ROW_H);
}

function renderDayAgenda(dayOnly) {
  const today = todayStr();
  const tasks = calendarTasks().filter((t) => dayOnly ? t.dueDate === state.calAnchor : t.dueDate >= state.calAnchor)
    .sort((a, b) => a.dueDate.localeCompare(b.dueDate) || (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99'));
  let html = calToolbarHtml(dayOnly ? fmtDue(state.calAnchor) : '议程 · 从所选日期起');
  html += '<div class="agenda-hint">长按任务可打开改期面板</div>';
  if (!tasks.length) html += emptyStateHtml('calendar');
  const dates = [...new Set(tasks.map((t) => t.dueDate))];
  dates.forEach((date) => {
    html += `<div class="agenda-date">${date === today ? '今天' : fmtDue(date)}<span>${date.slice(5)}</span></div>`;
    html += tasks.filter((t) => t.dueDate === date).map((t) => `<div class="agenda-row${t.completed ? ' completed' : ''}" data-cal-task="${t.id}" tabindex="0">
      <span class="agenda-time">${t.dueTime || '全天'}${t.dueEndTime ? `<small>${t.dueEndTime}</small>` : ''}</span>
      <span class="agenda-title">${t.important ? '★ ' : ''}${escapeHtml(t.title)}</span>
      ${taskChips(t).map((c) => `<span class="task-chip ${c.cls || ''}">${c.text}</span>`).join('')}
    </div>`).join('');
  });
  els.mainContent.innerHTML = html;
}

let calPressTimer = null;
function bindCalendarLongPress() {
  els.mainContent.querySelectorAll('[data-cal-task]').forEach((el) => {
    el.addEventListener('pointerdown', () => {
      clearTimeout(calPressTimer);
      delete el.dataset.longPressed;
      calPressTimer = setTimeout(() => { el.dataset.longPressed = '1'; openReschedule(el.dataset.calTask); }, 550);
    });
    el.addEventListener('pointerup', () => clearTimeout(calPressTimer));
    el.addEventListener('pointerleave', () => clearTimeout(calPressTimer));
    el.addEventListener('pointercancel', () => clearTimeout(calPressTimer));
  });
}

function bindCalendarEvents() {
  // 工具栏（切换 / 前后导航 / 今天）
  els.mainContent.querySelectorAll('[data-calview]').forEach((btn) => {
    btn.addEventListener('click', () => { state.calView = btn.dataset.calview; renderCalendar(); });
  });
  const prev = els.mainContent.querySelector('[data-cal="prev"]');
  const next = els.mainContent.querySelector('[data-cal="next"]');
  const todayBtn = els.mainContent.querySelector('[data-cal="today"]');
  if (prev) prev.addEventListener('click', () => { state.calAnchor = calShift(-1); renderCalendar(); });
  if (next) next.addEventListener('click', () => { state.calAnchor = calShift(1); renderCalendar(); });
  if (todayBtn) todayBtn.addEventListener('click', () => { state.calAnchor = todayStr(); renderCalendar(); });

  // 点任务 chip → 详情
  els.mainContent.querySelectorAll('[data-cal-task]').forEach((el) => {
    el.addEventListener('click', (e) => {
      e.stopPropagation();
      if (el.dataset.longPressed === '1') { el.dataset.longPressed = '0'; return; }
      openTask(el.dataset.calTask);
    });
  });
  // 点日期空格 → 新建该日任务
  els.mainContent.querySelectorAll('.cal-cell[data-cal-date], .week-allday-cell[data-cal-date], .week-day-col[data-cal-date]').forEach((el) => {
    el.addEventListener('click', (e) => {
      if (e.target.closest('[data-cal-task]')) return;
      openAddDialog({ date: el.dataset.calDate });
    });
  });
  // 周视图点时段 → 新建该日该时段任务
  els.mainContent.querySelectorAll('[data-cal-slot]').forEach((el) => {
    el.addEventListener('click', (e) => {
      if (e.target.closest('[data-cal-task]')) return;
      e.stopPropagation();
      const [date, hm] = el.dataset.calSlot.split('T');
      const h = Number(hm.slice(0, 2));
      openAddDialog({ date, time: `${String(h).padStart(2, '0')}:00`, endTime: `${String(Math.min(h + 1, 23)).padStart(2, '0')}:00` });
    });
  });
  bindCalendarLongPress();
}

/** 日历前后导航（月视图 ±1 月，周视图 ±7 天） */
function calShift(sign) {
  if (state.calView === 'week') return addDaysStr(state.calAnchor, sign * 7);
  if (state.calView === 'day' || state.calView === 'agenda') return addDaysStr(state.calAnchor, sign);
  const [y, m] = state.calAnchor.slice(0, 7).split('-').map(Number);
  const dt = new Date(y, m - 1 + sign, 1);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-01`;
}

/* ---------------- 长按改期 ---------------- */
let rescheduleTaskId = null;
let rescheduleDate = null;

function openReschedule(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  rescheduleTaskId = id;
  rescheduleDate = t.dueDate || todayStr();
  $('reschedule-task').textContent = t.title;
  renderReschedule();
  openDialog('dlg-reschedule');
}

function renderReschedule() {
  const date = rescheduleDate;
  $('reschedule-chips').innerHTML = [
    ['today', '今天'], ['tomorrow', '明天'], ['weekend', '本周末'], ['nextweek', '下周'], ['none', '无日期'],
  ].map(([key, label]) => `<button class="chip${key !== 'none' && key !== 'today' && key !== 'tomorrow' && key !== 'weekend' && key !== 'nextweek' ? '' : ''}" data-reschedule="${key}" type="button">${label}</button>`).join('');
  $('reschedule-pick').querySelector('strong').textContent = date ? fmtDue(date) : '无日期';
}

function initReschedule() {
  $('reschedule-chips').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-reschedule]');
    if (!btn) return;
    const today = todayStr();
    const key = btn.dataset.reschedule;
    if (key === 'none') rescheduleDate = null;
    else if (key === 'today') rescheduleDate = today;
    else if (key === 'tomorrow') rescheduleDate = addDaysStr(today, 1);
    else if (key === 'nextweek') rescheduleDate = addDaysStr(today, 7);
    else if (key === 'weekend') {
      const [y, m, d] = today.split('-').map(Number);
      const diff = (6 - new Date(y, m - 1, d).getDay() + 7) % 7 || 7;
      rescheduleDate = addDaysStr(today, diff);
    }
    renderReschedule();
  });
  $('reschedule-pick').addEventListener('click', () => openDatePicker('计划日期', rescheduleDate || todayStr(), (date) => {
    rescheduleDate = date;
    renderReschedule();
  }));
  $('reschedule-ok').addEventListener('click', () => {
    const t = state.data.tasks.get(rescheduleTaskId);
    if (t) {
      t.dueDate = rescheduleDate;
      if (!rescheduleDate) { t.dueTime = null; t.dueEndTime = null; }
      touch(t);
      refreshAll();
      toast(rescheduleDate ? `已改期到 ${fmtDue(rescheduleDate)}` : '已取消计划日期');
    }
    closeDialog();
  });
}

/* ---------------- 标签 ---------------- */

/** 标签 chips（详情行 / 添加任务弹窗共用） */
function tagChipRowHtml(tagIds) {
  const ids = tagIds || [];
  if (!ids.length) return '';
  return ids.map((gid) => {
    const g = state.data.tags.get(gid);
    if (!g || g.deleted) return '';
    return `<span class="tag-chip" data-tag="${g.id}"># ${escapeHtml(g.name)}</span>`;
  }).join('');
}

/** 新建标签（同名返回 null，与服务端唯一约束一致） */
function createTag(name) {
  name = (name || '').trim();
  if (!name) return null;
  const dup = [...state.data.tags.values()].find((g) => !g.deleted && g.name === name);
  if (dup) { toast(`标签「${name}」已存在`); return null; }
  const g = { id: newId('g'), name, deleted: false, createdAt: `${todayStr()}T${nowHM()}:00` };
  state.data.tags.set(g.id, g);
  return g;
}

/** 重命名标签 */
function renameTag(id, name) {
  name = (name || '').trim();
  if (!name) return;
  const g = state.data.tags.get(id);
  if (!g) return;
  const dup = [...state.data.tags.values()].find((x) => x.id !== id && !x.deleted && x.name === name);
  if (dup) { toast(`标签「${name}」已存在`); return; }
  g.name = name;
}

/** 删除标签（软删：任务上的引用保留，UI 隐藏） */
function deleteTag(id) {
  const g = state.data.tags.get(id);
  if (!g) return;
  g.deleted = true;
  if (state.filter.type === 'tag' && state.filter.tagId === id) {
    state.filter = { type: 'myday', listId: null, tagId: null, keyword: '', includeCompleted: false };
  }
  renderDrawer();
  renderMain();
  toast(`标签「${g.name}」已删除`);
}

/** 管理标签对话框 */
function openTagManageDialog() {
  renderTagManageList();
  $('tag-new-name').value = '';
  openDialog('dlg-tag');
}

function renderTagManageList() {
  const tags = [...state.data.tags.values()].filter((g) => !g.deleted);
  els.tagManageList.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => (t.tagIds || []).includes(g.id)).length;
    return `<div class="tag-manage-row" data-row="${g.id}">
      <span class="nav-icon">#</span>
      <span class="tag-manage-name" data-name="${g.id}">${escapeHtml(g.name)}</span>
      <span class="tag-manage-count">${n} 个任务</span>
      <button class="icon-btn-sm" data-tag-rename="${g.id}" type="button" title="重命名">${icon('edit')}</button>
      <button class="icon-btn-sm" data-tag-delete="${g.id}" type="button" title="删除">${icon('delete')}</button>
    </div>`;
  }).join('') || '<div class="drawer-empty-hint">还没有标签，在下方新建</div>';

  els.tagManageList.querySelectorAll('[data-tag-rename]').forEach((b) =>
    b.addEventListener('click', () => startRenameTag(b.dataset.tagRename)));
  els.tagManageList.querySelectorAll('[data-tag-delete]').forEach((b) =>
    b.addEventListener('click', () => {
      const g = state.data.tags.get(b.dataset.tagDelete);
      openConfirm('删除标签', `删除标签「${g.name}」？任务上的该标签引用会保留但不再显示。`, '删除', true, () => {
        deleteTag(g.id);
        renderTagManageList();
      });
    }));
}

/** 行内重命名 */
function startRenameTag(id) {
  const row = els.tagManageList.querySelector(`[data-row="${id}"]`);
  const g = state.data.tags.get(id);
  if (!row || !g) return;
  const nameEl = row.querySelector(`[data-name="${id}"]`);
  const input = document.createElement('input');
  input.className = 'tag-manage-rename';
  input.value = g.name;
  input.maxLength = 64;
  nameEl.replaceWith(input);
  input.focus();
  input.select();
  const commit = () => { renameTag(id, input.value); renderTagManageList(); renderDrawer(); renderMain(); };
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); commit(); }
    if (e.key === 'Escape') { e.preventDefault(); renderTagManageList(); }
  });
  input.addEventListener('blur', commit);
}

/* 标签选择的目标：{ taskId } 表示当前详情任务，{ draft } 表示添加任务弹窗的草稿 */
let tagPickTarget = null;

function openTagPickDialog(target) {
  tagPickTarget = target;
  renderTagPickList();
  $('tag-pick-new').value = '';
  openDialog('dlg-tag-pick');
}

function renderTagPickList() {
  const selected = tagPickTarget
    ? (tagPickTarget.taskId
        ? ((state.data.tasks.get(tagPickTarget.taskId) || {}).tagIds || [])
        : tagPickTarget.draft)
    : [];
  const tags = [...state.data.tags.values()].filter((g) => !g.deleted);
  els.tagPickList.innerHTML = tags.map((g) => `
    <button class="tag-pick-item${selected.includes(g.id) ? ' on' : ''}" data-pick="${g.id}" type="button">
      <span class="tag-pick-box"></span><span>${escapeHtml(g.name)}</span>
    </button>`).join('') || '<div class="drawer-empty-hint">还没有标签，在下方新建</div>';
  els.tagPickList.querySelectorAll('[data-pick]').forEach((b) =>
    b.addEventListener('click', () => toggleTagPick(b.dataset.pick)));
}

/** 勾选/取消勾选 */
function toggleTagPick(tagId) {
  if (!tagPickTarget) return;
  if (tagPickTarget.taskId) {
    const t = state.data.tasks.get(tagPickTarget.taskId);
    if (!t) return;
    const cur = (t.tagIds || []).slice();
    const i = cur.indexOf(tagId);
    if (i >= 0) cur.splice(i, 1);
    else cur.push(tagId);
    t.tagIds = cur;
    touch(t);
  } else {
    const cur = tagPickTarget.draft;
    const i = cur.indexOf(tagId);
    if (i >= 0) cur.splice(i, 1);
    else cur.push(tagId);
    renderAddTags();
  }
  renderTagPickList();
  refreshAll();
}

/** 新建并选中 */
function createTagFromPick() {
  const name = ($('tag-pick-new').value || '').trim();
  if (!name) return;
  const g = createTag(name);
  if (!g) return;
  $('tag-pick-new').value = '';
  if (tagPickTarget) {
    if (tagPickTarget.taskId) {
      const t = state.data.tasks.get(tagPickTarget.taskId);
      if (t) { t.tagIds = (t.tagIds || []).concat([g.id]); touch(t); }
    } else {
      tagPickTarget.draft.push(g.id);
      renderAddTags();
    }
  }
  renderTagPickList();
  refreshAll();
}
/** 添加任务弹窗的标签 chips */
function renderAddTags() {
  els.addTags.innerHTML = tagChipRowHtml(addTagDraft) || '<span class="drawer-empty-hint">未选择标签</span>';
}

/* ---------------- 任务详情 ---------------- */
function openTask(id) {
  const t = state.data.tasks.get(id);
  if (!t) return;
  if (state.wide && state.selectedTaskId === id) {
    // 宽屏：再次点击已选中项 → 取消选中，右栏回到「我的一天」面板
    state.selectedTaskId = null;
    renderRightPane();
    renderContent();
    return;
  }
  state.selectedTaskId = id;
  renderDetail();
  showScreen('detail');            // 宽屏下 main 与右栏同时可见（三栏）
  if (state.wide) renderContent(); // 宽屏：刷新左侧列表的选中态
}

function currentTask() { return state.data.tasks.get(state.selectedTaskId); }

/** 宽屏右栏未选中任务时不再显示空文案，改为「我的一天」面板（见 renderMyDay） */
function renderDetailEmpty() {
  els.detailBody.innerHTML = `<div class="empty-state"><div class="empty-icon">📋</div>
    <div class="empty-text">从左侧列表选择一个任务查看详情</div></div>`;
}

/** 「我的一天」面板（宽屏右栏）：今日进度 + 今日任务 + 建议 */
function renderMyDay() {
  const today = todayStr();
  const all = todayTasksAll();
  const { pending, done } = sortTodayTasks(all);
  const [y, m, d] = today.split('-').map(Number);
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][new Date(y, m - 1, d).getDay()];
  els.mydayDate.textContent = `${m}月${d}日 ${week}`;

  const pct = all.length ? Math.round((done.length / all.length) * 100) : 0;
  let html = `<div class="myday-progress-card">
      <div class="myday-progress-head"><span>今日进度</span><span>${done.length} / ${all.length}</span></div>
      <div class="myday-progress-bar"><div class="myday-progress-fill" style="width:${pct}%"></div></div>
      <div class="myday-progress-sub">${pending.length ? `还有 ${pending.length} 个任务待完成` : '今天的任务都完成了 🎉'}</div>
    </div>`;

  if (!all.length) {
    html += `<div class="empty-state"><div class="empty-icon">☀</div>
      <div class="empty-text">今天还没有任务<br>添加一件小事，或从下方建议加入</div></div>`;
  }

  // 右栏只展示概览、建议和添加入口，不复制左侧任务列表。
  const sugg = suggestions();
  if (sugg.length) {
    html += '<div class="group-header">建议</div>';
    html += `<div class="suggest-card"><div class="suggest-card-title">💡 重要或今天截止的任务，一键加入我的一天</div>`;
    sugg.slice(0, 5).forEach((t) => {
      html += `<div class="suggest-row">
          <span class="suggest-title">${t.important ? '⭐ ' : ''}${escapeHtml(t.title)}</span>
          ${t.dueDate ? `<span class="suggest-due${isOverdue(t.dueDate) ? ' overdue' : ''}">${fmtDue(t.dueDate)}</span>` : ''}
          <button class="suggest-add" data-add-myday="${t.id}" type="button">＋ 加入</button>
        </div>`;
    });
    html += '</div>';
  }

  if (done.length) {
    html += `<div class="myday-done-note">✓ 今天已完成 ${done.length} 项</div>`;
  }

  html += `<button class="myday-add-btn" data-myday-add type="button">＋ 添加今天要做的事</button>`;
  els.mydayBody.innerHTML = html;
}

function renderDetail() {
  const t = currentTask();
  if (!t) {
    if (state.wide) { renderDetailEmpty(); return; }
    showScreen('main');
    return;
  }
  const list = listById(t.listId);

  $('btn-star').textContent = t.important ? '★ 已标星' : '☆ 标星';

  let html = `
    <div class="otf"><span class="otf-label">任务标题</span>
      <input id="detail-title" type="text" value="${escapeHtml(t.title)}"></div>
    <div class="detail-buttons">
      <button id="detail-complete" class="detail-complete" type="button">${t.completed ? '↩ 重新打开' : '✓ 标记完成'}</button>
      <button id="detail-myday" class="detail-myday" type="button">${t.myDayDate && t.myDayDate <= todayStr() ? '☀ 我的一天' : '＋ 我的一天'}</button>
    </div>
    <hr class="detail-divider">
    ${detailRow('所属清单', `<span class="detail-row-value">${list ? escapeHtml(list.icon || '') + ' ' + escapeHtml(list.name) : '未归类'}</span><span class="detail-caret">▾</span>`, 'row-list')}
    ${detailRow('标签', `<span class="detail-row-value${(t.tagIds || []).length ? '' : ' placeholder'}">${tagChipRowHtml(t.tagIds) || '未设置'}</span>
       <button class="detail-row-clear" data-row-tag-add type="button">编辑</button>`, 'row-tag')}
    ${detailRow('截止日期',
      `<span class="detail-row-value${t.dueDate && isOverdue(t.dueDate) ? ' overdue' : (t.dueDate ? '' : ' placeholder')}">${t.dueDate ? fmtDue(t.dueDate) + (isOverdue(t.dueDate) ? ' ' + t.dueDate.slice(5) : '') : '未设置'}</span>
       ${t.dueDate ? '<button class="detail-row-clear" data-row-clear="due" type="button">清除</button>' : ''}<span class="detail-row-icon">📅</span>`,
      'row-due')}
    ${detailRow('任务时间',
      `<span class="detail-row-value${t.dueTime ? '' : ' placeholder'}">${t.dueTime || '未设置'}</span>
       ${t.dueTime ? '<button class="detail-row-clear" data-row-clear="dueTime" type="button">清除</button>' : ''}<span class="detail-row-icon">🕐</span>`,
      'row-duetime')}
    ${detailRow('结束时间',
      `<span class="detail-row-value${t.dueEndTime ? '' : ' placeholder'}">${t.dueEndTime || '未设置'}</span>
       ${t.dueEndTime ? '<button class="detail-row-clear" data-row-clear="dueEndTime" type="button">清除</button>' : ''}<span class="detail-row-icon">🕔</span>`,
      'row-duetime-end')}
    ${detailRow('提醒时间',
      `<span class="detail-row-value${t.reminderAt ? '' : ' placeholder'}">${t.reminderAt ? `${t.reminderAt.slice(5, 7)}月${t.reminderAt.slice(8, 10)}日 ${t.reminderAt.slice(11, 16)}` : '未设置'}</span>
       ${t.reminderAt ? '<button class="detail-row-clear" data-row-clear="reminder" type="button">清除</button>' : ''}<span class="detail-row-icon">⏰</span>`,
      'row-reminder')}
    ${detailRow('重复', `<span class="detail-row-value">${repeatLabel(t.repeatType)}</span><span class="detail-caret">▾</span>`, 'row-repeat')}
    ${detailRow('优先级', `<span class="detail-row-value${t.important ? ' priority-text' : ''}">${t.important ? '★ 高优先级' : '普通优先级'}</span><span class="detail-caret">▾</span>`, 'row-priority')}
    <hr class="detail-divider">
    <div class="detail-section-title">备注</div>
    <div class="otf detail-notes-box"><textarea id="detail-notes" placeholder="添加备注…">${escapeHtml(t.notes || '')}</textarea></div>
    <div class="detail-section-title">步骤</div>
    <div id="detail-steps"></div>
    <div class="step-add-row">
      <div class="otf"><input id="step-input" type="text" placeholder="添加步骤"></div>
      <button id="step-add" class="icon-btn step-add-btn" type="button" title="添加">${icon('add')}</button>
    </div>
    <div class="attachment-head">
      <div class="detail-section-title">附件</div>
      <button id="btn-upload" class="attachment-upload" type="button">${icon('upload')}上传</button>
    </div>
    <div id="detail-attachments"></div>
    <button id="detail-delete" class="detail-delete-btn" type="button">${icon('delete')}删除任务</button>
    <div class="detail-meta">创建于 ${(t.createdAt || '-').slice(0, 10)} · 更新于 ${(t.updatedAt || '-').slice(0, 16).replace('T', ' ')}</div>`;
  els.detailBody.innerHTML = html;

  renderSteps(t);
  renderAttachments(t);
  bindDetailFields(t);
}

function detailRow(label, contentHtml, rowKey) {
  return `<div class="detail-row" data-row="${rowKey}">
    <div class="detail-row-label">${label}</div>
    <div class="detail-row-content">${contentHtml}</div>
  </div>`;
}

function renderSteps(t) {
  const box = $('detail-steps');
  const steps = stepsOfTask(t.id);
  box.innerHTML = steps.map((s) => `
    <div class="step-row${s.completed ? ' completed' : ''}">
      <button class="step-check${s.completed ? ' checked' : ''}" data-step-toggle="${s.id}" type="button">${icon(s.completed ? 'check_circle' : 'circle')}</button>
      <span class="step-title">${escapeHtml(s.title)}</span>
      <button class="icon-btn-sm step-delete" data-step-delete="${s.id}" type="button" title="删除步骤">${icon('delete')}</button>
    </div>`).join('');
}

function renderAttachments(t) {
  const box = $('detail-attachments');
  const atts = attachmentsOfTask(t.id);
  box.innerHTML = atts.map((a) => `
    <div class="attachment-row">
      <span class="attachment-icon">📎</span>
      <span class="attachment-name">${escapeHtml(a.name)}</span>
      <span class="attachment-size">${fmtSize(a.size)}</span>
      <button class="attachment-dl" data-att-dl="${a.id}" type="button">下载</button>
      <button class="icon-btn-sm attachment-del" data-att-del="${a.id}" type="button" title="删除附件">${icon('delete')}</button>
    </div>`).join('');
}

/** 详情页标题 / 备注 / 按钮等每次重建的元素监听（行点击委托在 initDetailRowEvents） */
function bindDetailFields(t) {
  $('detail-title').addEventListener('input', (e) => {
    if (e.target.value.trim()) { t.title = e.target.value.trim(); touch(t); }
  });
  $('detail-notes').addEventListener('input', (e) => { t.notes = e.target.value || null; touch(t); });

  $('detail-complete').addEventListener('click', () => {
    toggleComplete(t.id);
    if (currentTask()) renderDetail();
  });
  $('detail-myday').addEventListener('click', () => {
    const on = !(t.myDayDate && t.myDayDate <= todayStr());
    setMyDay(t.id, on ? todayStr() : null);
    if (currentTask()) renderDetail();
  });
  $('btn-star').addEventListener('click', () => {
    t.important = !t.important;
    touch(t);
    renderDetail();
  });

  // 步骤添加
  const addStep = () => {
    const input = $('step-input');
    const title = input.value.trim();
    if (!title) return;
    const s = { id: newId('s'), taskId: t.id, title, completed: false, sortOrder: stepsOfTask(t.id).length * 10 + 10 };
    state.data.steps.set(s.id, s);
    touch(t);
    input.value = '';
    renderSteps(t);
  };
  $('step-add').addEventListener('click', addStep);
  $('step-input').addEventListener('keydown', (e) => { if (e.key === 'Enter') addStep(); });

  // 附件上传（模拟：仅取本地文件名 / 大小展示）
  $('btn-upload').addEventListener('click', () => els.fileInput.click());
  els.fileInput.onchange = () => {
    [...els.fileInput.files].forEach((f) => {
      const a = { id: newId('a'), taskId: t.id, name: f.name, size: f.size, createdAt: `${todayStr()}T${nowHM()}:00` };
      state.data.attachments.set(a.id, a);
    });
    els.fileInput.value = '';
    renderAttachments(t);
    toast('附件已上传（模拟）');
  };

  // 删除任务
  $('detail-delete').addEventListener('click', () => {
    openConfirm('删除任务', '确定删除这个任务吗？删除会同步到其他设备。', '删除', true, () => {
      t.deleted = true;
      touch(t);
      if (state.wide) {
        // 宽屏：取消选中，右栏回到「我的一天」面板
        state.selectedTaskId = null;
        refreshAll();
      } else {
        showScreen('main');
        renderDrawer();
      }
      toast('任务已删除', '撤销', () => {
        t.deleted = false;
        touch(t);
        refreshAll();
      });
    });
  });
}

/** 详情页行点击 / 步骤 / 附件的事件委托（detail-body 常驻，只绑一次） */
function initDetailRowEvents() {
  els.detailBody.addEventListener('click', (e) => {
    const t = currentTask();
    if (!t) return;
    const row = e.target.closest('[data-row]');
    if (row) {
      const key = row.dataset.row;
      if (key === 'row-list') { openListMenu(t); return; }
      if (key === 'row-tag') { openTagPickDialog({ taskId: t.id }); return; }
      if (key === 'row-due') {
        openDatePicker('截止日期', t.dueDate, (d) => { t.dueDate = d; touch(t); renderDetail(); });
        return;
      }
      if (key === 'row-duetime') {
        openTimePicker('任务时间', t.dueTime || '09:00', (hm) => { t.dueTime = hm; touch(t); renderDetail(); });
        return;
      }
      if (key === 'row-duetime-end') {
        openTimePicker('结束时间', t.dueEndTime || (t.dueTime ? addMinutes(t.dueTime, 60) : '10:00'), (hm) => { t.dueEndTime = hm; touch(t); renderDetail(); });
        return;
      }
      if (key === 'row-reminder') {
        openDatePicker('提醒日期', (t.reminderAt || '').slice(0, 10) || todayStr(), (d) => {
          openTimePicker('提醒时间', (t.reminderAt || `${d}T09:00`).slice(11, 16) || '09:00', (hm) => {
            t.reminderAt = `${d}T${hm}`;
            touch(t);
            renderDetail();
          });
        });
        return;
      }
      if (key === 'row-priority') {
        openMenu(row.querySelector('.detail-row-content'), [
          { label: '★ 高优先级', checked: t.important, onClick: () => { t.important = true; touch(t); renderDetail(); } },
          { label: '普通优先级', checked: !t.important, onClick: () => { t.important = false; touch(t); renderDetail(); } },
        ]);
        return;
      }
      if (key === 'row-repeat') {
        openMenu(row.querySelector('.detail-row-content'), REPEAT_OPTIONS.map((o) => ({
          label: o.label,
          checked: (t.repeatType || 'NONE') === o.key,
          onClick: () => { t.repeatType = o.key; touch(t); renderDetail(); },
        })));
        return;
      }
    }
    const clear = e.target.closest('[data-row-clear]');
    if (clear) {
      const field = clear.dataset.rowClear;
      if (field === 'due') { t.dueDate = null; t.dueTime = null; t.dueEndTime = null; }
      else if (field === 'dueTime') t.dueTime = null;
      else if (field === 'dueEndTime') t.dueEndTime = null;
      else if (field === 'reminder') t.reminderAt = null;
      touch(t);
      renderDetail();
      return;
    }
    const stepToggle = e.target.closest('[data-step-toggle]');
    if (stepToggle) {
      const s = state.data.steps.get(stepToggle.dataset.stepToggle);
      s.completed = !s.completed;
      touch(t);
      renderSteps(t);
      return;
    }
    const stepDelete = e.target.closest('[data-step-delete]');
    if (stepDelete) {
      state.data.steps.delete(stepDelete.dataset.stepDelete);
      touch(t);
      renderSteps(t);
      return;
    }
    const attDl = e.target.closest('[data-att-dl]');
    if (attDl) { toast('已开始下载（模拟）'); return; }
    const attDel = e.target.closest('[data-att-del]');
    if (attDel) {
      state.data.attachments.delete(attDel.dataset.attDel);
      renderAttachments(t);
      toast('附件已删除');
    }
  });
}

function addMinutes(hm, minutes) {
  const [h, m] = hm.split(':').map(Number);
  const total = h * 60 + m + minutes;
  return `${String(Math.floor(total / 60) % 24).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
}

function openListMenu(t) {
  const items = [{ label: '未归类', checked: !t.listId, onClick: () => { t.listId = null; touch(t); renderDetail(); } }];
  [...state.data.lists.values()].forEach((l) => {
    items.push({
      label: `${l.icon || '📄'} ${l.name}`,
      checked: t.listId === l.id,
      onClick: () => { t.listId = l.id; touch(t); renderDetail(); },
    });
  });
  const row = els.detailBody.querySelector('[data-row="row-list"] .detail-row-content');
  openMenu(row, items);
}

/* ---------------- 添加任务对话框（支持智能语法） ---------------- */
const SMART_SYNTAX_RE = /[!！]|今天|明天|后天|周[一二三四五六日天]|星期[一二三四五六日天]|每周|每月|每年|我的一天|#|@|\d+\s*[点:：]/;
let addPrefill = null;
let addListChoice = null;
let addTagDraft = [];
let addDraft = null;
let addDismissed = [];

function blankAddDraft(prefill) {
  return {
    notes: '', dueDate: prefill && prefill.date || null, dueTime: prefill && prefill.time || null,
    dueEndTime: prefill && prefill.endTime || null, reminderAt: null, repeatType: 'NONE',
    important: !!(prefill && prefill.important), steps: [], myDay: !!(prefill && prefill.myDay),
  };
}

function openAddDialog(prefill = null) {
  addPrefill = prefill;
  addListChoice = state.filter.type === 'list' ? state.filter.listId : null;
  addTagDraft = state.filter.type === 'tag' ? [state.filter.tagId] : [];
  addDraft = blankAddDraft(prefill);
  addDismissed = [];
  $('add-input').value = '';
  $('add-notes').value = '';
  $('add-step-input').value = '';
  $('add-ok').disabled = true;
  $('add-syntax-hint').classList.add('hidden');
  $('add-preview').classList.add('hidden');
  renderAddPrefill();
  renderAddLists();
  renderAddTags();
  renderAddOptions();
  openDialog('dlg-add');
  setTimeout(() => $('add-input').focus(), 50);
}

function renderAddPrefill() {
  const p = addPrefill;
  const box = $('add-prefill');
  if (p && p.date) {
    const [y, m, d] = p.date.split('-').map(Number);
    const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][new Date(y, m - 1, d).getDay()];
    let text = `将创建到：${m}月${d}日（${week}）`;
    if (p.time) text += ` ${p.time}${p.endTime ? '–' + p.endTime : ''}`;
    box.textContent = text;
    box.classList.remove('hidden');
  } else box.classList.add('hidden');
}

function renderAddLists() {
  const lists = [...state.data.lists.values()].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  $('add-lists').innerHTML = `<button class="chip${addListChoice == null ? ' selected' : ''}" data-addlist="" type="button">未归类</button>` + lists.map((l) =>
    `<button class="chip${addListChoice === l.id ? ' selected' : ''}" data-addlist="${l.id}" type="button">${l.icon || '📄'} ${escapeHtml(l.name)}</button>`).join('');
}

const DATE_CHOICES = [
  { key: 'none', label: '无日期' }, { key: 'today', label: '今天' }, { key: 'tomorrow', label: '明天' },
  { key: 'after', label: '后天' }, { key: 'week', label: '下周' },
];
const REMINDER_CHOICES = [
  { key: 'none', label: '不提醒' }, { key: 'ontime', label: '准时' }, { key: 'before10', label: '提前 10 分钟' },
  { key: 'before30', label: '提前 30 分钟' }, { key: 'hour', label: '提前 1 小时' }, { key: 'day', label: '提前 1 天' },
];

function renderAddOptions() {
  const d = addDraft;
  const date = d.dueDate;
  let dateKey = 'none';
  if (date === todayStr()) dateKey = 'today';
  else if (date === addDaysStr(todayStr(), 1)) dateKey = 'tomorrow';
  else if (date === addDaysStr(todayStr(), 2)) dateKey = 'after';
  else if (date === addDaysStr(todayStr(), 7)) dateKey = 'week';
  $('add-date-chips').innerHTML = DATE_CHOICES.map((c) => `<button class="chip${dateKey === c.key || (c.key === 'none' && date && !['today', 'tomorrow', 'after', 'week'].includes(dateKey)) ? ' selected' : ''}" data-add-date="${c.key}" type="button">${c.label}</button>`).join('') + (date ? `<button class="chip" data-add-date="pick" type="button">${fmtDue(date)} · 更改</button>` : '');
  $('add-start-time').querySelector('strong').textContent = d.dueTime || '设置时间';
  $('add-end-time').querySelector('strong').textContent = d.dueEndTime || '设置时间';
  $('add-repeat').querySelector('strong').textContent = repeatLabel(d.repeatType);
  $('add-priority').querySelector('strong').textContent = d.important ? '★ 高优先级' : '普通';
  $('add-reminder-chips').innerHTML = REMINDER_CHOICES.map((c) => `<button class="chip${(d.reminderAt ? 'custom' : 'none') === c.key ? ' selected' : ''}" data-add-reminder="${c.key}" type="button">${c.label}</button>`).join('');
  $('add-steps').innerHTML = d.steps.map((s, i) => `<div class="add-step-row"><span>${i + 1}. ${escapeHtml(s)}</span><button class="icon-btn-sm" data-remove-add-step="${i}" type="button">${icon('clear')}</button></div>`).join('');
}

function reminderFor(choice) {
  const d = addDraft;
  if (choice === 'none') return null;
  if (choice === 'ontime') return `${d.dueDate || todayStr()}T${d.dueTime || '09:00'}`;
  const minutes = { before10: 10, before30: 30, hour: 60, day: 1440 }[choice];
  const [y, m, day] = (d.dueDate || todayStr()).split('-').map(Number);
  const [h, min] = (d.dueTime || '09:00').split(':').map(Number);
  const dt = new Date(y, m - 1, day, h, min - minutes);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-${String(dt.getDate()).padStart(2, '0')}T${String(dt.getHours()).padStart(2, '0')}:${String(dt.getMinutes()).padStart(2, '0')}`;
}

function initAddDialog() {
  $('add-input').addEventListener('input', (e) => {
    const v = e.target.value;
    $('add-ok').disabled = !v.trim();
    $('add-syntax-hint').classList.toggle('hidden', !SMART_SYNTAX_RE.test(v));
    renderAddPreview();
  });
  $('add-lists').addEventListener('click', (e) => {
    const row = e.target.closest('[data-addlist]');
    if (!row) return;
    addListChoice = row.dataset.addlist || null;
    renderAddLists();
  });
  $('add-tag-pick').addEventListener('click', () => openTagPickDialog({ draft: addTagDraft }));
  $('add-ok').addEventListener('click', createFromAddDialog);
  $('add-date-chips').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-add-date]');
    if (!btn) return;
    const key = btn.dataset.addDate;
    if (key === 'pick') { openDatePicker('计划日期', addDraft.dueDate || todayStr(), (date) => { addDraft.dueDate = date; renderAddOptions(); }); return; }
    addDraft.dueDate = { none: null, today: todayStr(), tomorrow: addDaysStr(todayStr(), 1), after: addDaysStr(todayStr(), 2), week: addDaysStr(todayStr(), 7) }[key];
    if (!addDraft.dueDate) { addDraft.dueTime = null; addDraft.dueEndTime = null; }
    renderAddOptions();
  });
  $('add-start-time').addEventListener('click', () => openTimePicker('开始时间', addDraft.dueTime || '09:00', (hm) => {
    addDraft.dueTime = hm;
    if (addDraft.dueEndTime && toMin(addDraft.dueEndTime) <= toMin(hm)) addDraft.dueEndTime = addMinutes(hm, 60);
    renderAddOptions();
  }));
  $('add-end-time').addEventListener('click', () => openTimePicker('结束时间', addDraft.dueEndTime || addMinutes(addDraft.dueTime || '09:00', 60), (hm) => { addDraft.dueEndTime = hm; renderAddOptions(); }));
  $('add-reminder-chips').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-add-reminder]');
    if (!btn) return;
    addDraft.reminderAt = reminderFor(btn.dataset.addReminder);
    renderAddOptions();
  });
  $('add-repeat').addEventListener('click', (e) => openMenu(e.currentTarget, REPEAT_OPTIONS.map((o) => ({ label: o.label, checked: addDraft.repeatType === o.key, onClick: () => { addDraft.repeatType = o.key; renderAddOptions(); } }))));
  $('add-priority').addEventListener('click', (e) => openMenu(e.currentTarget, [
    { label: '普通', checked: !addDraft.important, onClick: () => { addDraft.important = false; renderAddOptions(); } },
    { label: '★ 高优先级', checked: addDraft.important, onClick: () => { addDraft.important = true; renderAddOptions(); } },
  ]));
  const addStep = () => {
    const input = $('add-step-input');
    const title = input.value.trim();
    if (!title) return;
    addDraft.steps.push(title);
    input.value = '';
    renderAddOptions();
  };
  $('add-step-ok').addEventListener('click', addStep);
  $('add-step-input').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); addStep(); } });
  $('add-steps').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-remove-add-step]');
    if (!btn) return;
    addDraft.steps.splice(Number(btn.dataset.removeAddStep), 1);
    renderAddOptions();
  });
  $('add-preview').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-add-dismiss]');
    if (!btn) return;
    addDismissed.push(Number(btn.dataset.addDismiss));
    renderAddPreview();
  });
}

function addTokens(raw) {
  return (parseSmartSyntax(raw).tokens || []).filter((_, i) => !addDismissed.includes(i));
}

function currentAddParse(raw) {
  let cleaned = raw;
  addDismissed.forEach((i) => {
    const token = (parseSmartSyntax(raw).tokens || [])[i];
    if (token && token.raw) cleaned = cleaned.replace(token.raw, ' ');
  });
  const parsed = parseSmartSyntax(cleaned);
  // 已取消的识别仍保留在标题里，但不会写入任务字段。
  parsed.title = cleaned.replace(/\s{2,}/g, ' ').trim();
  return parsed;
}

function renderAddPreview() {
  const raw = $('add-input').value;
  const allTokens = parseSmartSyntax(raw).tokens || [];
  const tokens = allTokens.filter((_, i) => !addDismissed.includes(i));
  const box = $('add-preview');
  box.classList.toggle('hidden', !tokens.length);
  box.innerHTML = tokens.map((t) => `<button class="chip quick-chip" data-add-dismiss="${allTokens.indexOf(t)}" type="button" title="点击取消识别">${escapeHtml(t.label)} ×</button>`).join('');
}

/** 模拟 SmartParseUtil 解析（真实环境由 POST /api/tasks/parse-smart 完成） */
function parseSmartSyntax(raw) {
  let title = raw;
  const out = { parsed: [], tokens: [] };
  const today = todayStr();
  const recognize = (label, token, key, value) => {
    out.parsed.push(label);
    out.tokens.push({ label, raw: token, key, value });
    if (key) out[key] = value;
    title = title.replace(token, ' ');
  };

  let tagMatch;
  while ((tagMatch = title.match(/#([^\s#]+)/u))) {
    const name = tagMatch[1];
    let g = [...state.data.tags.values()].find((x) => !x.deleted && x.name === name);
    if (!g) g = createTag(name);
    if (g) {
      out.tagIds = out.tagIds || [];
      if (!out.tagIds.includes(g.id)) out.tagIds.push(g.id);
      recognize(`标签「${g.name}」`, tagMatch[0]);
    } else title = title.replace(tagMatch[0], ' ');
  }
  const listMatch = title.match(/@([^\s@]+)/u);
  if (listMatch) {
    const l = [...state.data.lists.values()].find((x) => x.name === listMatch[1]);
    if (l) recognize(`清单「${l.name}」`, listMatch[0], 'listId', l.id);
    else title = title.replace(listMatch[0], ' ');
  }
  if (/[!！]/.test(title)) {
    recognize('星标', title.match(/[!！]/)[0], 'important', true);
    title = title.replace(/[!！]/g, ' ');
  }
  if (/我的一天/.test(title)) recognize('我的一天', '我的一天', 'myDayDate', today);
  const repeat = ['每周', '每月', '每年'].find((x) => title.includes(x));
  if (repeat) recognize(repeat, repeat, 'repeatType', { 每周: 'WEEKLY', 每月: 'MONTHLY', 每年: 'YEARLY' }[repeat]);
  const day = ['今天', '明天', '后天'].find((x) => title.includes(x));
  if (day) recognize(day, day, 'dueDate', addDaysStr(today, ['今天', '明天', '后天'].indexOf(day)));
  else {
    const weekMatch = title.match(/(?:周|星期)([一二三四五六日天])/);
    if (weekMatch) {
      const map = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 0, 天: 0 };
      const target = map[weekMatch[1]];
      const [y, m, d] = today.split('-').map(Number);
      let diff = (target - new Date(y, m - 1, d).getDay() + 7) % 7;
      if (diff === 0) diff = 7;
      recognize('周' + weekMatch[1], weekMatch[0], 'dueDate', addDaysStr(today, diff));
    }
  }
  const timeMatch = title.match(/(上午|早上|中午|下午|晚上|傍晚)?\s*(\d{1,2})\s*[点:：]\s*(半|\d{1,2})?/);
  if (timeMatch) {
    const meridian = timeMatch[1];
    let h = Number(timeMatch[2]);
    const mm = timeMatch[3] === '半' ? 30 : Number(timeMatch[3] || 0);
    // 中文待办语境里未带上/下午的 1–6 点通常指下午；显式午间标记仍按字面处理。
    if (meridian) {
      if ((meridian === '下午' || meridian === '晚上' || meridian === '傍晚') && h < 12) h += 12;
      if ((meridian === '上午' || meridian === '早上') && h === 12) h = 0;
    } else if (h >= 1 && h <= 6) {
      h += 12;
    }
    const hm = `${String(Math.min(h, 23)).padStart(2, '0')}:${String(Math.min(mm, 59)).padStart(2, '0')}`;
    recognize(hm, timeMatch[0], 'dueTime', hm);
  }
  out.title = title.replace(/\s{2,}/g, ' ').trim();
  return out;
}

function createFromAddDialog() {
  const raw = $('add-input').value.trim();
  if (!raw || !addDraft) return;
  const p = currentAddParse(raw);
  const d = addDraft;
  const t = {
    id: newId('t'),
    listId: p.listId ?? addListChoice ?? null,
    title: p.title || raw,
    notes: $('add-notes').value.trim() || null,
    dueDate: p.dueDate ?? d.dueDate,
    dueTime: p.dueTime ?? d.dueTime,
    dueEndTime: d.dueEndTime,
    reminderAt: d.reminderAt,
    important: p.important || d.important,
    myDayDate: p.myDayDate ?? (d.myDay || state.filter.type === 'myday' ? todayStr() : null),
    completed: false,
    repeatType: p.repeatType || d.repeatType || 'NONE',
    repeatInterval: 1,
    deleted: false,
    tagIds: [...new Set([...addTagDraft, ...(p.tagIds || [])])],
    sortOrder: liveTasks().length * 10 + 10,
    createdAt: `${todayStr()}T${nowHM()}:00`,
    updatedAt: `${todayStr()}T${nowHM()}:00`,
  };
  state.data.tasks.set(t.id, t);
  d.steps.forEach((title, i) => {
    const id = newId('s');
    state.data.steps.set(id, { id, taskId: t.id, title, completed: false, sortOrder: (i + 1) * 10 });
  });
  closeDialog();
  refreshAll();
  toast(p.parsed.length ? `已添加「${t.title}」· 识别 ${p.parsed.length} 项` : `已添加「${t.title}」`);
}

/* ---------------- 清单编辑 / 新建对话框 ---------------- */
let listEditId = null;       // null = 新建
let listEditIcon = '📋';
let listEditColor = LIST_COLORS[0];
let emojiCatIndex = 0;

function openListDialog(id) {
  listEditId = id;
  emojiCatIndex = 0;
  const l = id ? state.data.lists.get(id) : null;
  $('list-dlg-title').textContent = id ? '编辑清单' : '新建清单';
  $('list-name').value = l ? l.name : '';
  listEditIcon = l ? (l.icon || '📋') : '📋';
  listEditColor = l ? (l.color || LIST_COLORS[0]) : LIST_COLORS[0];
  $('list-delete').classList.toggle('hidden', !id);
  $('emoji-version-label').textContent = `图标（${typeof EMOJI_ICON_VERSION !== 'undefined' ? EMOJI_ICON_VERSION : ''}）`;
  renderListFolderRadio(l ? l.folderId : null);
  renderEmojiCats();
  renderEmojiGrid();
  renderColorDots();
  $('list-ok').disabled = !$('list-name').value.trim();
  setDrawer(false);
  openDialog('dlg-list');
}

function renderListFolderRadio(current) {
  const folders = [...state.data.folders.values()];
  const html = [`<div class="radio-row${current == null ? ' selected' : ''}" data-listfolder=""><span class="radio-dot"></span>未分组</div>`];
  folders.forEach((f) => {
    html.push(`<div class="radio-row${current === f.id ? ' selected' : ''}" data-listfolder="${f.id}"><span class="radio-dot"></span>📁 ${escapeHtml(f.name)}</div>`);
  });
  const box = $('list-folder-radio');
  box.innerHTML = html.join('');
  box.dataset.choice = current || '';
}

function renderEmojiCats() {
  const cats = typeof EMOJI_CATEGORIES !== 'undefined' ? EMOJI_CATEGORIES : [];
  $('emoji-cats').innerHTML = '<div class="chip-row">' + cats.map((c, i) =>
    `<button class="chip${i === emojiCatIndex ? ' selected' : ''}" data-emoji-cat="${i}" type="button">${c.name}</button>`).join('') + '</div>';
}

function renderEmojiGrid() {
  const cats = typeof EMOJI_CATEGORIES !== 'undefined' ? EMOJI_CATEGORIES : [];
  const icons = (cats[emojiCatIndex] || {}).icons || [];
  $('emoji-grid').innerHTML = icons.map((e) =>
    `<button class="emoji-cell${e === listEditIcon ? ' selected' : ''}" data-emoji="${e}" type="button">${e}</button>`).join('');
}

function renderColorDots() {
  $('color-dots').innerHTML = LIST_COLORS.map((c) =>
    `<button class="color-dot${c === listEditColor ? ' selected' : ''}" data-color="${c}" style="background:${c}" type="button">${c === listEditColor ? '✓' : ''}</button>`).join('');
}

function initListDialog() {
  $('list-name').addEventListener('input', (e) => { $('list-ok').disabled = !e.target.value.trim(); });
  $('list-folder-radio').addEventListener('click', (e) => {
    const row = e.target.closest('[data-listfolder]');
    if (!row) return;
    renderListFolderRadio(row.dataset.listfolder || null);
  });
  $('emoji-cats').addEventListener('click', (e) => {
    const chip = e.target.closest('[data-emoji-cat]');
    if (!chip) return;
    emojiCatIndex = Number(chip.dataset.emojiCat);
    renderEmojiCats();
    renderEmojiGrid();
  });
  $('emoji-grid').addEventListener('click', (e) => {
    const cell = e.target.closest('[data-emoji]');
    if (!cell) return;
    listEditIcon = cell.dataset.emoji;
    renderEmojiGrid();
  });
  $('color-dots').addEventListener('click', (e) => {
    const dot = e.target.closest('[data-color]');
    if (!dot) return;
    listEditColor = dot.dataset.color;
    renderColorDots();
  });
  $('list-ok').addEventListener('click', () => {
    const name = $('list-name').value.trim();
    if (!name) return;
    const folderChoice = $('list-folder-radio').dataset.choice || null;
    if (listEditId) {
      const l = state.data.lists.get(listEditId);
      l.name = name;
      l.icon = listEditIcon;
      l.color = listEditColor;
      l.folderId = folderChoice;
      touch(l);
      closeDialog();
      toast('清单已保存');
    } else {
      const l = {
        id: newId('l'), name, icon: listEditIcon, color: listEditColor, folderId: folderChoice,
        sortOrder: state.data.lists.size * 10 + 10,
        createdAt: `${todayStr()}T${nowHM()}:00`, updatedAt: `${todayStr()}T${nowHM()}:00`,
      };
      state.data.lists.set(l.id, l);
      closeDialog();
      toast('清单已创建');
    }
    renderDrawer();
    renderMain();
  });
  $('list-delete').addEventListener('click', () => {
    const l = state.data.lists.get(listEditId);
    openConfirm('删除清单', `删除清单「${l.name}」？其中任务将变为未归类（会同步到其他设备）。`, '删除', true, () => {
      state.data.lists.delete(l.id);
      state.data.tasks.forEach((t) => { if (t.listId === l.id) t.listId = null; });
      if (state.filter.type === 'list' && state.filter.listId === l.id) {
        state.filter = { type: 'myday', listId: null, keyword: '', includeCompleted: false };
      }
      closeDialog();
      renderDrawer();
      renderMain();
      toast('清单已删除');
    });
  });
}

/* ---------------- 分组新建 / 重命名 ---------------- */
let folderEditId = null;

function openFolderDialog(id) {
  folderEditId = id;
  const f = id ? state.data.folders.get(id) : null;
  $('folder-dlg-title').textContent = id ? '重命名分组' : '新建分组';
  $('folder-name').value = f ? f.name : '';
  $('folder-ok').textContent = id ? '保存' : '创建';
  $('folder-ok').disabled = !$('folder-name').value.trim();
  setDrawer(false);
  openDialog('dlg-folder');
  setTimeout(() => $('folder-name').focus(), 50);
}

function initFolderDialog() {
  $('folder-name').addEventListener('input', (e) => { $('folder-ok').disabled = !e.target.value.trim(); });
  $('folder-ok').addEventListener('click', () => {
    const name = $('folder-name').value.trim();
    if (!name) return;
    if (folderEditId) {
      const f = state.data.folders.get(folderEditId);
      f.name = name;
      touch(f);
      closeDialog();
      toast('分组已保存');
    } else {
      const f = {
        id: newId('f'), name, sortOrder: state.data.folders.size * 10 + 10,
        createdAt: `${todayStr()}T${nowHM()}:00`, updatedAt: `${todayStr()}T${nowHM()}:00`,
      };
      state.data.folders.set(f.id, f);
      closeDialog();
      toast('分组已创建');
    }
    renderDrawer();
  });
}

/* ---------------- 通用弹窗（支持叠层：确认框盖在编辑框上） ---------------- */
const dlgStack = [];

function openDialog(id) {
  const top = dlgStack[dlgStack.length - 1];
  if (top) $(top).classList.add('hidden');
  dlgStack.push(id);
  els.dlgMask.classList.remove('hidden');
  $(id).classList.remove('hidden');
}

function closeDialog() {
  const top = dlgStack.pop();
  if (top) $(top).classList.add('hidden');
  if (dlgStack.length) $(dlgStack[dlgStack.length - 1]).classList.remove('hidden');
  else els.dlgMask.classList.add('hidden');
}

let confirmCallback = null;

function openConfirm(title, text, confirmText, danger, onOk) {
  $('confirm-title').textContent = title;
  $('confirm-text').textContent = text;
  const ok = $('confirm-ok');
  ok.textContent = confirmText || '确定';
  ok.classList.toggle('danger', !!danger);
  confirmCallback = onOk;
  openDialog('dlg-confirm');
}

function initDialogs() {
  els.dlgMask.addEventListener('click', (e) => {
    if (e.target === els.dlgMask) closeDialog();
  });
  document.querySelectorAll('[data-dlg-close]').forEach((btn) => {
    btn.addEventListener('click', closeDialog);
  });
  $('confirm-ok').addEventListener('click', () => {
    const cb = confirmCallback;
    confirmCallback = null;
    closeDialog();
    if (cb) cb();
  });
}

/* ---------------- 日期选择器 ---------------- */
let dpState = null;

function openDatePicker(title, value, onOk) {
  dpState = { value: value || todayStr(), month: (value || todayStr()).slice(0, 7), onOk };
  $('date-dlg-title').textContent = title || '选择日期';
  renderDatePicker();
  openDialog('dlg-date');
}

function renderDatePicker() {
  const [y, m] = dpState.month.split('-').map(Number);
  $('dp-month').textContent = `${y}年${m}月`;
  const first = new Date(y, m - 1, 1);
  const startOffset = (first.getDay() + 6) % 7;
  const gridStart = new Date(y, m - 1, 1 - startOffset);
  const today = todayStr();
  let html = '';
  for (let i = 0; i < 42; i++) {
    const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
    const ds = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    const inMonth = ds.startsWith(dpState.month);
    html += `<button class="dp-cell${inMonth ? '' : ' other-month'}${ds === today ? ' today' : ''}${ds === dpState.value ? ' selected' : ''}" data-dp="${ds}" type="button">${d.getDate()}</button>`;
  }
  $('dp-grid').innerHTML = html;
}

function initDatePicker() {
  $('dp-prev').addEventListener('click', () => {
    const [y, m] = dpState.month.split('-').map(Number);
    const dt = new Date(y, m - 2, 1);
    dpState.month = `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}`;
    renderDatePicker();
  });
  $('dp-next').addEventListener('click', () => {
    const [y, m] = dpState.month.split('-').map(Number);
    const dt = new Date(y, m, 1);
    dpState.month = `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}`;
    renderDatePicker();
  });
  $('dp-today').addEventListener('click', () => {
    dpState.month = todayStr().slice(0, 7);
    renderDatePicker();
  });
  $('dp-grid').addEventListener('click', (e) => {
    const cell = e.target.closest('[data-dp]');
    if (!cell) return;
    dpState.value = cell.dataset.dp;
    dpState.month = dpState.value.slice(0, 7);
    renderDatePicker();
  });
  $('dp-ok').addEventListener('click', () => {
    const cb = dpState && dpState.onOk;
    const value = dpState && dpState.value;
    closeDialog();
    if (cb && value) cb(value);
  });
}

/* ---------------- 时间选择器（24 小时制简化版） ---------------- */
let tpState = null;

function openTimePicker(title, value, onOk) {
  const hm = (value || '09:00').split(':');
  tpState = { h: Number(hm[0] || 9), m: Number(hm[1] || 0), onOk };
  $('time-dlg-title').textContent = title || '选择时间';
  renderTimePicker();
  openDialog('dlg-time');
}

function renderTimePicker() {
  $('time-preview').textContent = `${String(tpState.h).padStart(2, '0')}:${String(tpState.m).padStart(2, '0')}`;
  $('tp-hours').innerHTML = Array.from({ length: 24 }, (_, h) =>
    `<button class="tp-cell${h === tpState.h ? ' selected' : ''}" data-tph="${h}" type="button">${h}</button>`).join('');
  $('tp-minutes').innerHTML = Array.from({ length: 12 }, (_, i) => i * 5).map((mm) =>
    `<button class="tp-cell${mm === tpState.m ? ' selected' : ''}" data-tpm="${mm}" type="button">${String(mm).padStart(2, '0')}</button>`).join('');
}

function initTimePicker() {
  $('tp-hours').addEventListener('click', (e) => {
    const cell = e.target.closest('[data-tph]');
    if (!cell) return;
    tpState.h = Number(cell.dataset.tph);
    renderTimePicker();
  });
  $('tp-minutes').addEventListener('click', (e) => {
    const cell = e.target.closest('[data-tpm]');
    if (!cell) return;
    tpState.m = Number(cell.dataset.tpm);
    renderTimePicker();
  });
  $('tp-ok').addEventListener('click', () => {
    const cb = tpState && tpState.onOk;
    const hm = tpState ? `${String(tpState.h).padStart(2, '0')}:${String(tpState.m).padStart(2, '0')}` : null;
    closeDialog();
    if (cb && hm) cb(hm);
  });
}

/* ---------------- 下拉菜单（模拟 DropdownMenu） ---------------- */
function closeMenu() { $('menu-layer').innerHTML = ''; }

/** anchor：锚点元素；align：'left' | 'right'；items：{label, checked, danger, onClick} */
function openMenu(anchor, items, align = 'left') {
  const phoneRect = els.phone.getBoundingClientRect();
  const rect = anchor.getBoundingClientRect();
  const menu = document.createElement('div');
  menu.className = 'menu';
  menu.innerHTML = items.map((it, i) => `
    <button class="menu-item${it.danger ? ' danger' : ''}" data-menu="${i}" type="button">
      <span class="menu-check">${it.checked ? '✓' : ''}</span>
      <span class="menu-label">${escapeHtml(it.label)}</span>
    </button>`).join('');
  $('menu-layer').innerHTML = '';
  $('menu-layer').appendChild(menu);

  // 定位（相对手机壳，超出底部则改到锚点上方）
  let top = rect.bottom - phoneRect.top + 4;
  menu.style.visibility = 'hidden';
  requestAnimationFrame(() => {
    const menuH = menu.offsetHeight;
    if (top + menuH > phoneRect.height - 10) top = Math.max(10, rect.top - phoneRect.top - menuH - 4);
    menu.style.top = top + 'px';
    if (align === 'right') {
      menu.style.right = Math.max(8, phoneRect.right - rect.right) + 'px';
      menu.style.left = 'auto';
    } else {
      menu.style.left = Math.max(8, rect.left - phoneRect.left) + 'px';
      menu.style.right = 'auto';
    }
    menu.style.visibility = 'visible';
  });

  menu.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-menu]');
    if (!btn) return;
    closeMenu();
    items[Number(btn.dataset.menu)].onClick();
  });
}

function initMenuLayer() {
  document.addEventListener('click', (e) => {
    if (!e.target.closest('.menu') && !e.target.closest('#btn-sort') && !e.target.closest('#btn-more') &&
        !e.target.closest('[data-row]') && !e.target.closest('.batch-bar') && !e.target.closest('#dlg-add') &&
        !e.target.closest('#dlg-reschedule')) {
      closeMenu();
    }
  });
}

/* ---------------- Snackbar ----------------
 * toast(msg, actionText?, onAction?)：带动作的 Snackbar（如删除后「撤销」） */
let toastTimer = null;
function toast(msg, actionText, onAction) {
  els.snackbar.textContent = msg;
  els.snackbar.classList.remove('hidden');
  const old = els.snackbar.querySelector('.snackbar-action');
  if (old) old.remove();
  if (actionText && onAction) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'snackbar-action';
    btn.textContent = actionText;
    btn.addEventListener('click', () => {
      els.snackbar.classList.add('hidden');
      onAction();
    });
    els.snackbar.appendChild(btn);
  }
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.snackbar.classList.add('hidden'), 2600);
}

/* ---------------- 设置（本地模拟） ---------------- */
function applyAppearance() {
  const dark = state.appearance === 'dark' || (state.appearance === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches);
  state.theme = dark ? 'dark' : 'light';
  els.phone.classList.toggle('dark', dark);
  els.phone.style.setProperty('--font-scale', state.fontScale);
  $('proto-theme').textContent = dark ? '🌓 浅色' : '🌓 深色';
}

function openSettings() {
  if (state.screen !== 'settings') state.screenReturn = state.screen === 'detail' ? 'main' : state.screen;
  setDrawer(false);
  state.selectionMode = false;
  state.selectedIds.clear();
  showScreen('settings');
}

function renderSettings() {
  const sections = [
    { title: '外观', rows: [
      { label: '主题', html: `<div class="add-choice-row">${[['light', '浅色'], ['dark', '深色'], ['system', '跟随系统']].map(([key, label]) => `<button class="chip${state.appearance === key ? ' selected' : ''}" data-appearance="${key}" type="button">${label}</button>`).join('')}</div>` },
      { label: '基础字号', html: `<div class="add-choice-row">${[[0.9, '小'], [1, '标准'], [1.15, '大']].map(([scale, label]) => `<button class="chip${state.fontScale === scale ? ' selected' : ''}" data-font-scale="${scale}" type="button">${label}</button>`).join('')}</div>` },
    ] },
    { title: '提醒通知', rows: [
      { label: '任务提醒', html: `<button class="switch${state.notifications ? ' on' : ''}" data-notifications type="button" role="switch" aria-checked="${state.notifications}"><span></span></button>` },
      { label: '通知说明', hint: '本地原型仅模拟开关，不申请系统通知权限。' },
    ] },
    { title: '账号与服务器', rows: [
      { label: '当前账号', value: `${MOCK_USER.displayName} · ${MOCK_USER.email}` },
      { label: '服务器地址', value: state.baseUrl, html: '<button class="chip" data-edit-server type="button">修改</button>' },
    ] },
    { title: '同步', rows: [
      { label: '同步状态', value: state.syncStatus === 'syncing' ? '正在同步…' : state.syncStatus === 'error' ? '同步失败，请重试' : state.lastSyncText },
      { label: '存储位置', value: '仅当前页面内存（刷新重置）' },
    ] },
    { title: '关于', rows: [
      { label: 'CloudTodo', value: '免费版核心体验原型 · 1.0.0' },
      { label: '体验目标', hint: '对标滴答清单的快速捕获、计划与批量整理；枫哥待办品牌与 Material 3 风格。' },
      { label: '原型说明', hint: '全部数据为本地 mock，无网络请求。' },
    ] },
  ];
  $('settings-body').innerHTML = sections.map((s) => `<div class="settings-card"><div class="settings-section">${s.title}</div>${s.rows.map((r) => `<div class="settings-row"><div class="settings-label">${r.label}${r.hint ? `<div class="settings-hint">${r.hint}</div>` : ''}</div><div class="settings-value">${r.value || ''}${r.html || ''}</div></div>`).join('')}</div>`).join('') +
    `<button id="settings-sync" class="settings-sync-btn" type="button" ${state.syncing ? 'disabled' : ''}>${state.syncing ? '正在同步…' : '重试同步'}</button>
     <button id="settings-error" class="text-btn" type="button">模拟同步失败</button>`;
}

function initSettings() {
  $('btn-settings-back').addEventListener('click', () => showScreen(state.screenReturn === 'login' ? 'main' : state.screenReturn));
  $('settings-body').addEventListener('click', (e) => {
    const appearance = e.target.closest('[data-appearance]');
    const font = e.target.closest('[data-font-scale]');
    if (appearance) { state.appearance = appearance.dataset.appearance; applyAppearance(); renderSettings(); return; }
    if (font) { state.fontScale = Number(font.dataset.fontScale); applyAppearance(); renderSettings(); return; }
    if (e.target.closest('[data-notifications]')) { state.notifications = !state.notifications; renderSettings(); toast(state.notifications ? '任务提醒已开启（模拟）' : '任务提醒已关闭（模拟）'); }
    if (e.target.closest('[data-edit-server]')) {
      $('settings-server-input').value = state.baseUrl;
      openDialog('dlg-server');
    }
  });
  $('settings-server-ok').addEventListener('click', () => {
    const url = $('settings-server-input').value.trim();
    if (!/^https?:\/\//.test(url)) { toast('请输入以 http:// 或 https:// 开头的地址'); return; }
    state.baseUrl = url;
    $('login-baseurl').value = url;
    closeDialog();
    renderSettings();
    toast('服务器地址已保存（模拟）');
  });
  $('settings-body').addEventListener('click', (e) => {
    if (e.target.closest('#settings-sync')) { state.syncStatus = 'idle'; fakeSync(); }
    if (e.target.closest('#settings-error')) {
      state.syncStatus = 'error';
      state.lastSyncText = '上次同步失败';
      renderSettings();
      toast('已模拟同步失败，可点击重试');
    }
  });
}

/* ---------------- 状态栏时钟 ---------------- */
function initClock() {
  const update = () => {
    const d = new Date();
    $('sb-time').textContent = `${d.getHours()}:${String(d.getMinutes()).padStart(2, '0')}`;
  };
  update();
  setInterval(update, 30000);
}

/* ---------------- 原型工具栏 ---------------- */
function initProtoBar() {
  $('proto-go-login').addEventListener('click', () => showScreen('login'));
  $('proto-go-main').addEventListener('click', () => { state.filter = { type: 'myday', listId: null, keyword: '', includeCompleted: false }; showScreen('main'); });
  $('proto-go-detail').addEventListener('click', () => openTask('t1'));
  $('proto-wide').addEventListener('click', () => setWide(!state.wide));
  $('proto-theme').addEventListener('click', () => {
    state.appearance = state.theme === 'light' ? 'dark' : 'light';
    applyAppearance();
  });
  $('proto-reload').addEventListener('click', () => location.reload());
}

/* ---------------- 标签事件 ---------------- */
function initTagEvents() {
  $('tag-new-ok').addEventListener('click', () => {
    const name = ($('tag-new-name').value || '').trim();
    if (!name) { $('tag-new-name').focus(); return; }
    const g = createTag(name);
    if (!g) return;
    $('tag-new-name').value = '';
    renderTagManageList();
    renderDrawer();
    renderMain();
    toast(`标签「${g.name}」已创建`);
  });
  $('tag-new-name').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); $('tag-new-ok').click(); }
  });
  $('tag-pick-new-ok').addEventListener('click', createTagFromPick);
  $('tag-pick-new').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); createTagFromPick(); }
  });
}

/* ---------------- 列表手势：滑动操作 + 下拉刷新（提案） ----------------
 * 对应 Compose 实现：
 *   · SwipeToDismissBox——任务行右滑完成（回收站内为恢复）、左滑删除（回收站内为彻底删除）
 *   · PullToRefreshBox——列表顶部下拉触发同步
 * 原型用 Pointer Events 模拟：横向拖动 = 滑动操作；列表顶部纵向下拉 = 刷新。
 */
const gesture = { lastSwipeAt: 0 };  // 最近一次滑动的时刻（供点击委托防误触）

const SWIPE_THRESHOLD = 100;  // 触发操作的位移阈值（px）
const SWIPE_MAX = 140;        // 滑动最大位移（超出后阻尼）
const PTR_THRESHOLD = 52;     // 下拉刷新触发阈值（px）
const PTR_MAX = 80;           // 下拉最大位移

let drag = null;  // 当前拖拽会话

function initListGestures() {
  [els.mainContent, els.mydayBody].forEach((box) => {
    box.addEventListener('pointerdown', onPointerDown);
  });
  window.addEventListener('pointermove', onPointerMove, { passive: false });
  window.addEventListener('pointerup', onPointerUp);
  window.addEventListener('pointercancel', onPointerUp);
}

function onPointerDown(e) {
  if (e.button !== 0 || drag) return;
  const box = e.currentTarget;
  // 日历视图有自己的点击语义，不挂手势
  if (box === els.mainContent && state.filter.type === 'calendar') return;
  const card = e.target.closest('.task-card');
  // 卡片上的按钮（勾选 / 恢复 / 彻底删除）不启动滑动
  if (!card || e.target.closest('button')) return;
  drag = {
    box, card,
    x0: e.clientX, y0: e.clientY,
    dx: 0, dy: 0,
    axis: null,                      // 'x' 滑动 | 'y' 下拉刷新 | null 未判定
    id: card.dataset.task,
    ptrActive: box.scrollTop <= 0,   // 仅列表在顶部时允许下拉刷新
    ico: null,
  };
}

function onPointerMove(e) {
  if (!drag) return;
  const dx = e.clientX - drag.x0;
  const dy = e.clientY - drag.y0;
  if (!drag.axis) {
    if (Math.abs(dx) > 8 && Math.abs(dx) > Math.abs(dy)) drag.axis = 'x';
    else if (dy > 8 && Math.abs(dy) > Math.abs(dx) && drag.ptrActive) drag.axis = 'y';
    else if (Math.abs(dy) > 8) { drag = null; return; }  // 纵向滚动，交还原生
    else return;
    if (drag.axis === 'x') {
      gesture.lastSwipeAt = Date.now();
      drag.card.style.transition = 'none';
    }
  }
  if (drag.axis === 'x') {
    drag.dx = damp(dx, SWIPE_MAX);
    applySwipe(drag.dx);
  } else if (drag.axis === 'y') {
    drag.dy = damp(dy, PTR_MAX);
    els.ptr.classList.remove('hidden');
    els.ptr.style.transform = `translateY(${drag.dy * 0.6}px)`;
  }
}

function onPointerUp() {
  if (!drag) return;
  const d = drag;
  drag = null;
  if (d.axis === 'x' && Math.abs(d.dx) >= SWIPE_THRESHOLD) {
    // 达到阈值：卡片向同侧飞出后执行操作
    const out = (d.dx > 0 ? 1 : -1) * (d.box.offsetWidth || 400);
    d.card.style.transition = 'transform .18s ease';
    d.card.style.transform = `translateX(${out}px)`;
    setTimeout(() => performSwipeAction(d), 160);
    return;
  }
  if (d.axis === 'x') {
    // 未达到阈值：回弹
    d.card.style.transition = 'transform .18s ease';
    d.card.style.transform = '';
    d.card.style.background = '';
    if (d.ico) d.ico.remove();
    return;
  }
  if (d.axis === 'y') {
    els.ptr.style.transform = '';
    els.ptr.classList.add('hidden');
    if (d.dy >= PTR_THRESHOLD) fakeSync();
  }
}

/** 滑动中的视觉：卡片位移 + 露出方向色块与图标（右滑完成=绿 ✓，左滑删除=红 🗑） */
function applySwipe(dx) {
  const card = drag.card;
  card.style.transform = `translateX(${dx}px)`;
  const trash = state.filter.type === 'trash';
  card.style.background = dx > 0 ? 'var(--success-subtle)' : 'var(--danger-subtle)';
  if (!drag.ico) {
    drag.ico = document.createElement('span');
    card.appendChild(drag.ico);
  }
  const glyph = dx > 0
    ? (trash ? icon('undo') : icon('check_circle'))
    : icon('delete');
  drag.ico.className = `swipe-ico ${dx > 0 ? 'left' : 'right'}`;
  drag.ico.innerHTML = glyph;
  drag.ico.style.opacity = String(Math.min(1, Math.abs(dx) / SWIPE_THRESHOLD));
}

function performSwipeAction(d) {
  const right = d.dx > 0;
  if (state.filter.type === 'trash') {
    if (right) restoreTask(d.id); else purgeTask(d.id);
  } else if (right) {
    toggleComplete(d.id);
  } else {
    softDeleteTask(d.id);
  }
}

/** 位移阻尼：阈值内线性，超出后按 20% 延续（模拟 SwipeToDismissBox 的阻力） */
function damp(v, max) {
  const a = Math.abs(v);
  return Math.sign(v) * (a <= max ? a : max + (a - max) * 0.2);
}

/* ---------------- 初始化 ---------------- */
function init() {
  // 元素引用（id 转驼峰作为键）
  ['screen-login', 'screen-main', 'screen-detail', 'screen-myday', 'screen-settings', 'main-content', 'myday-body', 'myday-date',
   'fab', 'quick-add', 'quick-add-input', 'quick-add-send', 'ptr', 'search-bar', 'view-title', 'view-sync', 'batch-bar',
   'drawer', 'drawer-mask', 'drawer-smart', 'drawer-lists', 'drawer-tags', 'drawer-storage', 'detail-body', 'dlg-mask',
   'snackbar', 'phone', 'file-input', 'rail', 'add-tags', 'tag-manage-list', 'tag-pick-list']
    .forEach((id) => { els[id.replace(/-(\w)/g, (_, c) => c.toUpperCase())] = $(id); });
  hydrateIcons();

  loadData();
  initLogin();
  initMainEvents();
  initBatchEvents();
  initSettings();
  initDrawerEvents();
  initRailEvents();
  initDetailRowEvents();
  initTagEvents();
  initListGestures();   // 滑动手势 + 下拉刷新（提案）
  $('btn-back').addEventListener('click', () => {
    if (state.wide) {
      // 宽屏：返回即取消选中，右栏回到「我的一天」面板
      state.selectedTaskId = null;
      renderRightPane();
      renderContent();
      return;
    }
    showScreen('main');
  });
  initAddDialog();
  initReschedule();
  applyAppearance();
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { if (state.appearance === 'system') applyAppearance(); });
  initListDialog();
  initFolderDialog();
  initDialogs();
  initDatePicker();
  initTimePicker();
  initMenuLayer();
  initClock();
  initProtoBar();

  // 默认展示登录页（主界面 / 任务详情可用原型工具栏直达）
  showScreen('login');
}

document.addEventListener('DOMContentLoaded', init);
