/* ============================================================
 * CloudTodo Web 原型交互脚本（纯前端模拟 · 无任何网络请求）
 * DOM 结构与交互行为对齐真实实现 backend/.../static/js/app.js，
 * 数据全部为内置模拟种子数据，刷新页面即恢复初始状态。
 * 页面改动流程：先改本原型 → 用户确认 → 再同步修改 static/ 真实代码。
 * ============================================================ */
'use strict';

/* ---------------- 工具（与真实 app.js 一致） ---------------- */
function escapeHtml(s) {
  if (s == null) return '';
  return String(s).replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[c]));
}

/** 内联 SVG 图标（精灵在 index.html，stroke/fill 由 CSS 继承 currentColor） */
function ic(name, cls = 'ic') {
  return `<svg class="${cls}"><use href="#i-${name}"></use></svg>`;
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
  const d = new Date(r.length <= 10 ? r + 'T00:00:00' : r);
  if (isNaN(d)) return r.replace('T', ' ');
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function fmtLocalDate(iso) {
  if (!iso) return '-';
  const d = new Date(iso);
  if (isNaN(d)) return String(iso).slice(0, 10);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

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

function fmtTime(d) {
  if (!d) return '';
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

let toastTimer = null;
function toast(msg, type = '') {
  els.toast.textContent = msg;
  els.toast.className = 'toast ' + type;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.add('hidden'), 2600);
}

/* ---------------- 元素引用（与真实页面 id 一致） ---------------- */
const $ = (id) => document.getElementById(id);
const els = {
  authView: $('auth-view'), appView: $('app-view'), landingView: $('landing-view'),
  tabLogin: $('tab-login'), tabRegister: $('tab-register'),
  fieldDisplayname: $('field-displayname'), inputDisplayname: $('input-displayname'),
  inputEmail: $('input-email'), inputPassword: $('input-password'),
  authError: $('auth-error'), authForm: $('auth-form'), authSubmit: $('auth-submit'),
  searchInput: $('search-input'),
  smartNav: $('smart-nav'), smartNavBottom: $('smart-nav-bottom'), folderNav: $('folder-nav'),
  btnNewList: $('btn-new-list'), btnNewFolder: $('btn-new-folder'),
  tagNav: $('tag-nav'), tagSection: $('tag-section'), tagSectionToggle: $('tag-section-toggle'),
  btnManageTags: $('btn-manage-tags'),
  syncDot: $('sync-dot'), syncText: $('sync-text'), btnSync: $('btn-sync'),
  userName: $('user-name'), userAvatar: $('user-avatar'), btnSettings: $('btn-settings'),
  btnLogout: $('btn-logout'),
  btnLandingLogin: $('btn-landing-login'), btnLandingRegister: $('btn-landing-register'),
  btnLandingCta: $('btn-landing-cta'), btnLandingLoginHero: $('btn-landing-login-hero'),
  settingsUserName: $('settings-user-name'), settingsUserEmail: $('settings-user-email'),
  settingsTabAccount: $('settings-tab-account'), settingsTabApikey: $('settings-tab-apikey'),
  settingsPanelAccount: $('settings-panel-account'), settingsPanelApikey: $('settings-panel-apikey'),
  btnTheme: $('btn-theme'), btnEnableNotify: $('btn-enable-notify'),
  viewTitle: $('view-title'), viewSubtitle: $('view-subtitle'),
  btnClearCompleted: $('btn-clear-completed'),
  btnSort: $('btn-sort'), btnSortLabel: $('btn-sort-label'), sortMenu: $('sort-menu'),
  filterChips: $('filter-chips'),
  quickAdd: $('quick-add-input'), btnQuickDetail: $('btn-quick-detail'),
  parsePreview: $('parse-preview'), taskList: $('task-list'),
  detailPanel: $('detail-panel'), btnCloseDetail: $('btn-close-detail'),
  detailStar: $('detail-star'), detailTitle: $('detail-title'),
  detailComplete: $('detail-complete'), detailMyday: $('detail-myday'),
  detailList: $('detail-list'), detailDue: $('detail-due'),
  detailDueTime: $('detail-duetime'), detailDueTimeEnd: $('detail-duetime-end'),
  detailReminder: $('detail-reminder'), detailRepeat: $('detail-repeat'),
  detailNotes: $('detail-notes'), detailSteps: $('detail-steps'), stepInput: $('step-input'),
  detailAttachments: $('detail-attachments'), fileInput: $('file-input'),
  detailDelete: $('detail-delete'), detailMeta: $('detail-meta'),
  detailTags: $('detail-tags'), detailTagAdd: $('detail-tag-add'),
  createModal: $('create-modal'), createModalClose: $('create-modal-close'),
  createTitle: $('create-title'), createList: $('create-list'), createDue: $('create-due'),
  createDueTime: $('create-duetime'), createDueTimeEnd: $('create-duetime-end'),
  createReminder: $('create-reminder'), createRepeat: $('create-repeat'),
  createImportant: $('create-important'), createMyday: $('create-myday'),
  createNotes: $('create-notes'), createCancel: $('create-cancel'), createConfirm: $('create-confirm'),
  createSteps: $('create-steps'), createStepInput: $('create-step-input'),
  createTags: $('create-tags'), createTagAdd: $('create-tag-add'),
  listModal: $('list-modal'), listModalTitle: $('list-modal-title'), listModalClose: $('list-modal-close'),
  listEditName: $('list-edit-name'), listEditFolder: $('list-edit-folder'),
  emojiPicker: $('emoji-picker'), colorPicker: $('color-picker'),
  listEditCancel: $('list-edit-cancel'), listEditConfirm: $('list-edit-confirm'),
  folderModal: $('folder-modal'), folderModalTitle: $('folder-modal-title'), folderModalClose: $('folder-modal-close'),
  folderName: $('folder-name'), folderCancel: $('folder-cancel'), folderConfirm: $('folder-confirm'),
  tagModal: $('tag-modal'), tagModalClose: $('tag-modal-close'), tagModalDone: $('tag-modal-done'),
  tagManageList: $('tag-manage-list'), tagNewName: $('tag-new-name'), tagNewConfirm: $('tag-new-confirm'),
  tagPicker: $('tag-picker'), tagPickerClose: $('tag-picker-close'),
  tagPickerList: $('tag-picker-list'), tagPickerNew: $('tag-picker-new'),
  settingsModal: $('settings-modal'), settingsModalClose: $('settings-modal-close'),
  apikeyCreatedBox: $('apikey-created-box'), apikeyCreatedName: $('apikey-created-name'),
  apikeyCreatedValue: $('apikey-created-value'), btnCopyKey: $('btn-copy-key'),
  apikeyList: $('apikey-list'), apikeyName: $('apikey-name'),
  apikeyCreate: $('apikey-create'),
  toast: $('toast'),
  // 原型工具栏（仅原型有）
  protoGoAuth: $('proto-go-auth'), protoGoApp: $('proto-go-app'), protoGoLanding: $('proto-go-landing'), protoReload: $('proto-reload'),
};

/* ---------------- 常量（与真实 app.js 一致） ---------------- */
const SORT_LABELS = { smart: '智能', due: '截止日期', importance: '重要性', alpha: '名称', created: '创建时间', manual: '手动' };
const THEME_MODES = [
  { key: 'auto', icon: 'monitor', label: '跟随系统' },
  { key: 'light', icon: 'sun', label: '浅色' },
  { key: 'dark', icon: 'moon', label: '深色' },
];
const COLORS = ['#2564cf', '#107c10', '#d13438', '#ffb900', '#8764b8', '#00b7c3', '#e86a92', '#7a7574', '#ca5010', '#038387'];

/* ---------------- 模拟账号 ---------------- */
const MOCK_USER = { displayName: '演示用户', email: 'demo@cloudtodo.local' };

/* ---------------- 状态 ---------------- */
let authMode = 'login';
let listEditId = null;        // 正在编辑的清单 id（null = 新建）
let folderEditId = null;      // 正在编辑的分组 id（null = 新建）
let listEditIcon = '📋';
let listEditColor = COLORS[0];
let createSteps = [];          // 创建弹窗中的草稿步骤（回车添加，确认时随任务创建）
let createTags = [];           // 创建弹窗中的草稿标签 id（确认时随任务创建）
let emojiCategoryIndex = 0;
let uid = 100;                // 模拟数据自增 id
let syncTime = new Date();    // 模拟最近同步时间
let dragTaskId = null;

const state = {
  view: 'myday',          // myday | important | planned | calendar | all | completed | trash | list:<id> | search:<kw>
  searchKeyword: '',
  searchCompleted: '',
  selectedTaskId: null,
  sort: 'smart',
  // 原型固定从浅色起步（「跟随系统」在深色系统下首次打开会与预期不符）
  themeMode: 'light',
  lists: new Map(),
  folders: new Map(),
  tags: new Map(),
  tasks: new Map(),
  steps: new Map(),
  attachments: new Map(),
  keys: [],
};

/* ---------------- 模拟种子数据（相对今天生成，保证示例永远新鲜） ---------------- */
const T = todayStr();
const D = (n) => addDaysStr(T, n);
const iso = (dayOffset, hm) => `${D(dayOffset)}T${hm}:00`;

function seed() {
  // 分组
  [['f1', '工作', 10], ['f2', '个人', 20]].forEach(([id, name, so], i) => {
    state.folders.set(id, { id, name, sortOrder: so, createdAt: iso(-30 + i, '09:00'), updatedAt: iso(-2, '09:00') });
  });
  // 清单
  const L = (id, name, icon, color, folderId, so) =>
    state.lists.set(id, { id, name, icon, color, folderId, sortOrder: so, createdAt: iso(-28, '10:00'), updatedAt: iso(-2, '10:00') });
  L('l1', '项目排期', '📋', '#2564cf', 'f1', 10);
  L('l2', '日常开发', '💻', '#00b7c3', 'f1', 20);
  L('l3', '购物清单', '🛒', '#107c10', 'f2', 10);
  L('l4', '学习笔记', '📚', '#8764b8', null, 30);
  // 标签（跨清单的用户级标签，一个任务可挂多个）
  [['g1', '工作'], ['g2', '私事'], ['g3', '紧急']].forEach(([id, name], i) => {
    state.tags.set(id, { id, name, createdAt: iso(-20 + i, '11:00'), updatedAt: iso(-2, '11:00') });
  });
  // 任务
  const Tk = (id, p) => state.tasks.set(id, Object.assign({
    id, listId: null, title: '', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null,
    important: false, myDayDate: null, completed: false, repeatType: 'NONE',
    repeatInterval: 1, deleted: false, sortOrder: 0, tagIds: [],
    createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00'),
  }, p));
  Tk('t1', { title: '整理季度 OKR 评审材料', listId: 'l1', dueDate: T, dueTime: '15:00', dueEndTime: '17:00', reminderAt: iso(0, '14:00'), important: true, myDayDate: T, sortOrder: 10, notes: '重点补充 Q4 增长数据与风险项。', tagIds: ['g1', 'g3'], updatedAt: iso(0, '08:30') });
  Tk('t2', { title: '修复同步冲突时步骤丢失的问题', listId: 'l2', dueDate: T, myDayDate: T, sortOrder: 20, notes: '复现路径：双端同时编辑同一任务的步骤。', tagIds: ['g1'], updatedAt: iso(0, '08:31') });
  Tk('t3', { title: '回复合作方邮件（合同条款确认）', dueDate: D(-1), dueTime: '10:00', dueEndTime: '11:30', important: true, sortOrder: 30, tagIds: ['g1', 'g3'] });
  Tk('t13', { title: '给客户发送项目进度周报', listId: 'l1', important: true, sortOrder: 40, tagIds: ['g1'] });
  Tk('t4', { title: '准备周五周会演示', listId: 'l1', dueDate: D(1), dueTime: '10:00', dueEndTime: '11:00', repeatType: 'WEEKLY', sortOrder: 50, tagIds: ['g1'] });
  Tk('t5', { title: '采购周末露营物资', listId: 'l3', dueDate: D(3), sortOrder: 60, tagIds: ['g2'] });
  Tk('t6', { title: '阅读《深入浅出 React》第 5 章', listId: 'l4', dueDate: D(7), dueTime: '21:00', dueEndTime: '22:30', sortOrder: 70, tagIds: ['g2'] });
  Tk('t7', { title: '预约年度体检', reminderAt: iso(1, '09:00'), myDayDate: T, sortOrder: 80, tagIds: ['g2'] });
  Tk('t8', { title: '写周报', listId: 'l2', completed: true, sortOrder: 90, updatedAt: iso(-1, '18:00') });
  Tk('t9', { title: '更新 API 文档 sync 一节', listId: 'l2', completed: true, important: true, sortOrder: 100, updatedAt: iso(-2, '18:00') });
  Tk('t10', { title: '缴纳水电费', listId: 'l3', completed: true, sortOrder: 110, updatedAt: iso(-3, '18:00') });
  Tk('t11', { title: '旧版原型页面归档', deleted: true, updatedAt: iso(-1, '20:00') });
  Tk('t12', { title: '过期的临时便签', deleted: true, updatedAt: iso(-2, '20:00') });
  // 步骤
  const S = (id, taskId, title, completed, so) => state.steps.set(id, { id, taskId, title, completed, sortOrder: so });
  S('s1', 't1', '汇总各团队数据', true, 10);
  S('s2', 't1', '制作评审 PPT', true, 20);
  S('s3', 't1', '内部预演一遍', false, 30);
  S('s4', 't2', '复现冲突场景', true, 10);
  S('s5', 't2', '补充回归测试', false, 20);
  S('s6', 't2', '修复 SyncService', false, 30);
  S('s7', 't2', '多端验证', false, 40);
  S('s8', 't5', '帐篷 / 防潮垫', false, 10);
  S('s9', 't5', '炉具与燃料', false, 20);
  S('s10', 't5', '食品与饮水', false, 30);
  S('s11', 't5', '头灯与备用电池', false, 40);
  // 附件
  state.attachments.set('a1', { id: 'a1', taskId: 't1', name: 'OKR评审材料-v3.docx', size: 493872 });
  state.attachments.set('a2', { id: 'a2', taskId: 't1', name: '数据汇总.xlsx', size: 98413 });
  // API Key（模拟）
  state.keys = [
    { id: 'k1', name: 'Claude Code', keyPrefix: 'ctka_1a2b', createdAt: iso(-9, '11:00'), lastUsedAt: iso(-1, '15:20') },
    { id: 'k2', name: 'Cherry Studio', keyPrefix: 'ctka_9f8e', createdAt: iso(-6, '16:40'), lastUsedAt: null },
  ];
}

/* ---------------- 本地查询（与真实 app.js 逻辑一致） ---------------- */
function liveTasks() {
  return [...state.tasks.values()].filter((t) => !t.deleted);
}

function tasksOfView() {
  const today = todayStr();
  let tasks;
  const view = state.view;
  if (view === 'trash') {
    tasks = [...state.tasks.values()].filter((t) => t.deleted);
  } else if (view === 'myday') {
    tasks = liveTasks().filter((t) => !t.completed &&
      ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today)));
  } else if (view === 'important') {
    tasks = liveTasks().filter((t) => !t.completed && t.important);
  } else if (view === 'planned') {
    tasks = liveTasks().filter((t) => !t.completed && t.dueDate);
  } else if (view === 'all') {
    tasks = liveTasks().filter((t) => !t.completed);
  } else if (view === 'completed') {
    tasks = liveTasks().filter((t) => t.completed);
  } else if (view.startsWith('list:')) {
    const id = view.slice(5);
    tasks = liveTasks().filter((t) => t.listId === id && !t.completed);
  } else if (view.startsWith('tag:')) {
    const id = view.slice(4);
    tasks = liveTasks().filter((t) => !t.completed && (t.tagIds || []).includes(id));
  } else if (view.startsWith('search:')) {
    const kw = state.searchKeyword.toLowerCase();
    tasks = liveTasks().filter((t) => (t.title || '').toLowerCase().includes(kw));
  } else {
    tasks = liveTasks();
  }
  if (state.searchCompleted && view !== 'trash' && view !== 'completed') {
    const want = state.searchCompleted === 'true';
    tasks = tasks.filter((t) => !!t.completed === want);
  }
  return applyClientSort(tasks);
}

function applyClientSort(tasks) {
  const s = state.sort;
  if (s === 'smart') return tasks;
  const arr = [...tasks];
  if (s === 'due') arr.sort((a, b) => (a.dueDate || '9999').localeCompare(b.dueDate || '9999'));
  else if (s === 'importance') arr.sort((a, b) => (b.important ? 1 : 0) - (a.important ? 1 : 0));
  else if (s === 'alpha') arr.sort((a, b) => (a.title || '').localeCompare(b.title || '', 'zh'));
  else if (s === 'created') arr.sort((a, b) => (a.createdAt || '').localeCompare(b.createdAt || ''));
  else if (s === 'manual') arr.sort((a, b) => (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9));
  return arr;
}

function suggestions() {
  const today = todayStr();
  return liveTasks().filter((t) => !t.completed &&
    (!t.myDayDate || t.myDayDate > today) &&
    (t.important || (t.dueDate && t.dueDate <= today)));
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
    trash: [...state.tasks.values()].filter((t) => t.deleted).length,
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
  const NAV_ICONS = {
    myday: 'sun', important: 'star', planned: 'calendar-check', calendar: 'calendar',
    all: 'list', completed: 'check-circle', trash: 'trash',
  };
  const NAV_LABELS = {
    myday: '我的一天', important: '重要', planned: '已计划', calendar: '日历',
    all: '所有任务', completed: '已完成', trash: '回收站',
  };
  const navItem = (v, n) => `<button class="nav-item ${state.view === v ? 'active' : ''}" data-view="${v}">
      <span class="nav-icon">${ic(NAV_ICONS[v])}</span>${NAV_LABELS[v]}
      ${n ? `<span class="nav-count">${n}</span>` : ''}</button>`;

  // 上部：任务视图（我的一天 / 重要 / 已计划 / 所有任务）→ 分隔线 → 日历
  els.smartNav.innerHTML =
    navItem('myday', c.myday) +
    navItem('important', c.important) +
    navItem('planned') +
    navItem('all') +
    '<div class="nav-divider"></div>' +
    navItem('calendar');
  els.smartNav.querySelectorAll('.nav-item').forEach((b) =>
    b.addEventListener('click', () => { state.view = b.dataset.view; renderAll(); }));

  // 底部：已完成 / 回收站
  els.smartNavBottom.innerHTML = navItem('completed', c.completed) + navItem('trash', c.trash);
  els.smartNavBottom.querySelectorAll('.nav-item').forEach((b) =>
    b.addEventListener('click', () => { state.view = b.dataset.view; renderAll(); }));

  // 清单：按分组渲染 + 未分组
  const folders = [...state.folders.values()]
    .sort((a, b) => (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9) || (a.createdAt || '').localeCompare(b.createdAt || ''));
  const lists = [...state.lists.values()];
  let html = '';
  const renderList = (l) => {
    const n = liveTasks().filter((t) => t.listId === l.id && !t.completed).length;
    return `<div class="list-row ${state.view === 'list:' + l.id ? 'active' : ''}" data-view="list:${l.id}">
      <button class="nav-item list-nav-item" data-view="list:${l.id}">
        <span class="nav-icon list-icon">${escapeHtml(l.icon || '📄')}</span><span class="list-name">${escapeHtml(l.name)}</span>
        ${n ? `<span class="nav-count">${n}</span>` : ''}
      </button>
      <button class="icon-btn list-edit-btn" data-list-edit="${l.id}" title="编辑清单">${ic('pencil', 'ic-sm')}</button>
    </div>`;
  };
  folders.forEach((f) => {
    const folderLists = lists.filter((l) => l.folderId === f.id);
    html += `<div class="folder-group">
      <div class="folder-title" data-folder="${f.id}">
        <span class="folder-toggle">${ic('chevron-down', 'ic-sm')}</span><span>${escapeHtml(f.name)}</span>
        <span class="folder-actions">
          <button class="icon-btn" data-folder-rename="${f.id}" title="重命名分组">${ic('pencil', 'ic-sm')}</button>
          <button class="icon-btn" data-folder-delete="${f.id}" title="删除分组">${ic('x', 'ic-sm')}</button>
        </span>
      </div>
      <nav class="sidebar-nav folder-lists">${folderLists.map(renderList).join('') || '<div class="folder-empty">空分组</div>'}</nav>
    </div>`;
  });
  const ungrouped = lists.filter((l) => !l.folderId || !state.folders.has(l.folderId));
  if (ungrouped.length) {
    html += `<div class="folder-group">
      <div class="folder-title folder-title-plain"><span class="folder-toggle">${ic('chevron-down', 'ic-sm')}</span><span>未分组</span></div>
      <nav class="sidebar-nav folder-lists">${ungrouped.map(renderList).join('')}</nav>
    </div>`;
  }
  if (!lists.length) {
    html += `<div class="folder-empty" style="padding:4px 10px 6px">暂无清单，点击 ＋ 新建</div>`;
  }
  els.folderNav.innerHTML = html;

  els.folderNav.querySelectorAll('[data-view]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); state.view = b.dataset.view; renderAll(); }));
  els.folderNav.querySelectorAll('[data-list-edit]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openListModal(b.dataset.listEdit); }));
  els.folderNav.querySelectorAll('[data-folder-rename]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openFolderModal(b.dataset.folderRename); }));
  els.folderNav.querySelectorAll('[data-folder-delete]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); deleteFolder(b.dataset.folderDelete); }));
  els.folderNav.querySelectorAll('.folder-title[data-folder]').forEach((el) =>
    el.addEventListener('click', () => el.closest('.folder-group').classList.toggle('collapsed')));

  // 标签分区：# 字形 + 名称 + 未完成任务数（与清单计数同口径）
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagNav.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => !t.completed && (t.tagIds || []).includes(g.id)).length;
    return `<button class="nav-item tag-nav-item ${state.view === 'tag:' + g.id ? 'active' : ''}" data-view="tag:${g.id}">
      <span class="nav-icon">${ic('hash')}</span><span class="tag-nav-name">${escapeHtml(g.name)}</span>
      ${n ? `<span class="nav-count">${n}</span>` : ''}
    </button>`;
  }).join('') || '<div class="sidebar-empty">暂无标签，点击铅笔新建</div>';
  els.tagNav.querySelectorAll('[data-view]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); state.view = b.dataset.view; renderAll(); }));

  els.userName.textContent = MOCK_USER.displayName;
  els.userAvatar.textContent = (MOCK_USER.displayName || '·').trim().charAt(0).toUpperCase() || '·';
  els.settingsUserName.textContent = MOCK_USER.displayName;
  els.settingsUserEmail.textContent = MOCK_USER.email;
}

function viewTitleText() {
  const titles = {
    myday: '我的一天', important: '重要', planned: '已计划', calendar: '日历',
    all: '所有任务', completed: '已完成', trash: '回收站',
  };
  if (state.view.startsWith('list:')) {
    const l = state.lists.get(state.view.slice(5));
    return l ? `${l.icon || '📄'} ${l.name}` : '清单';
  }
  if (state.view.startsWith('tag:')) {
    const g = state.tags.get(state.view.slice(4));
    return g ? `# ${g.name}` : '标签';
  }
  if (state.view.startsWith('search:')) {
    return `搜索: ${state.searchKeyword}`;
  }
  return titles[state.view] || '任务';
}

function renderMain() {
  els.viewTitle.textContent = viewTitleText();

  // 日历视图：独立渲染月/周网格（网格始终显示，不走任务列表空态/排序逻辑）
  if (state.view === 'calendar') {
    if (!calAnchor) initCalToday();
    const all = calendarTasks();
    let n;
    if (calView === 'week') {
      const ws = calWeekStart();
      n = all.filter((t) => t.dueDate >= ws && t.dueDate <= addDaysStr(ws, 6)).length;
    } else {
      n = all.filter((t) => (t.dueDate || '').startsWith(calMonthKey())).length;
    }
    els.viewSubtitle.textContent = `${n} 个任务 · ` + (calView === 'week'
      ? '点击或拖选时段新建，拖拽任务可改期/改时间'
      : '点击空白格新建，拖拽任务可改期');
    els.btnClearCompleted.style.display = 'none';
    els.btnSortLabel.textContent = SORT_LABELS[state.sort] || '智能';
    els.filterChips.querySelectorAll('.filter-chip').forEach((chip) => {
      chip.classList.toggle('active', chip.dataset.completed === state.searchCompleted);
    });
    renderCalendar();
    return;
  }

  const tasks = tasksOfView();
  const open = tasks.filter((t) => !t.completed);
  const done = tasks.filter((t) => t.completed);

  const today = todayStr();
  let subtitle = `${open.length} 个未完成` + (done.length ? ` · ${done.length} 个已完成` : '');
  if (state.view === 'myday') subtitle += ` · ${today}`;
  els.viewSubtitle.textContent = subtitle;
  els.btnClearCompleted.style.display = (state.view === 'completed') ? 'inline-flex' : 'none';
  els.btnSortLabel.textContent = SORT_LABELS[state.sort] || '智能';
  els.filterChips.querySelectorAll('.filter-chip').forEach((chip) => {
    chip.classList.toggle('active', chip.dataset.completed === state.searchCompleted);
  });

  let html = '';

  // 我的一天：建议区
  if (state.view === 'myday') {
    const sug = suggestions();
    if (sug.length) {
      html += `<div class="suggestions">
        <div class="suggestions-title">${ic('sparkles', 'ic-sm')}建议（重要或今天截止的任务）</div>
        ${sug.slice(0, 5).map((t) => `
          <div class="suggestion-item" data-id="${t.id}">
            <span class="suggestion-title">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
            ${t.dueDate ? `<span class="task-chip ${dueClass(t.dueDate)}">${fmtDue(t.dueDate)}</span>` : ''}
            <button class="btn btn-text suggestion-add" data-add-myday="${t.id}">${ic('plus', 'ic-sm')}加入</button>
          </div>`).join('')}
      </div>`;
    }
  }

  if (!tasks.length) {
    const tips = {
      myday: ['sun', '今天还没有安排任务', '在上方输入框添加，或把建议区的任务加入“我的一天”'],
      important: ['star', '没有重要任务', '点击任务右侧的星标即可标记为重要'],
      planned: ['calendar-check', '没有已计划的任务', '在任务详情中设置截止日期'],
      completed: ['check-circle', '还没有完成的任务', '完成任务后会出现在这里'],
      trash: ['trash', '回收站是空的', '删除的任务会先进入回收站，可恢复或彻底删除'],
      all: ['inbox', '还没有任务', '在上方输入框添加第一个任务吧'],
    };
    const tip = tips[state.view] || (state.view.startsWith('tag:')
      ? ['hash', '这个标签还没有任务', '在上方输入框添加任务，或在详情面板给任务打标签']
      : ['folder', '这个清单还是空的', '在上方输入框添加任务']);
    html += `<div class="empty-tip">${ic(tip[0], 'ic-xl')}<div>${tip[1]}</div><div class="empty-tip-sub">${tip[2]}</div></div>`;    els.taskList.innerHTML = html;
    bindTaskListEvents();
    return;
  }

  const row = (t) => {
    const steps = stepsOfTask(t.id);
    const doneSteps = steps.filter((s) => s.completed).length;
    const atts = attachmentsOfTask(t.id);
    const today = todayStr();
    const chips = [];
    if (t.myDayDate && t.myDayDate <= today) chips.push(`<span class="task-chip myday">${ic('sun', 'ic-sm')}我的一天</span>`);
    if (t.dueDate) chips.push(`<span class="task-chip ${dueClass(t.dueDate)}">${ic('calendar', 'ic-sm')}${fmtDue(t.dueDate)}${t.dueTime ? ' ' + t.dueTime + (t.dueEndTime ? '–' + t.dueEndTime : '') : ''}</span>`);
    if (t.reminderAt) chips.push(`<span class="task-chip">${ic('bell', 'ic-sm')}${fmtReminder(t.reminderAt)}</span>`);
    if (t.repeatType && t.repeatType !== 'NONE') chips.push(`<span class="task-chip">${ic('repeat', 'ic-sm')}重复</span>`);
    if (steps.length) chips.push(`<span class="task-chip steps">${ic('list-checks', 'ic-sm')}${doneSteps}/${steps.length}</span>`);
    if (atts.length) chips.push(`<span class="task-chip steps">${ic('paperclip', 'ic-sm')}${atts.length}</span>`);
    (t.tagIds || []).forEach((gid) => {
      const g = state.tags.get(gid);
      if (g && !g.deleted) chips.push(`<span class="task-chip tag">${ic('hash', 'ic-hash')}${escapeHtml(g.name)}</span>`);
    });
    if (t.deleted) chips.push('<span class="task-chip deleted-chip">已删除</span>');
    const draggable = (state.view !== 'trash' && state.view !== 'completed') ? 'draggable="true"' : '';
    return `<div class="task-item ${t.completed ? 'completed' : ''} ${state.selectedTaskId === t.id ? 'selected' : ''}" data-id="${t.id}" ${draggable}>
      <button class="task-check" data-act="complete" title="${t.completed ? '重新打开' : '完成'}"></button>
      <div class="task-main">
        <div class="task-title">${escapeHtml(t.title)}</div>
        ${chips.length ? `<div class="task-meta">${chips.join('')}</div>` : ''}
      </div>
      ${t.deleted ? `<div class="task-actions">
          <button class="btn btn-text" data-act="restore" title="恢复任务">${ic('rotate-ccw', 'ic-sm')}恢复</button>
          <button class="btn btn-text danger-text" data-act="permanent" title="彻底删除">${ic('trash', 'ic-sm')}彻底删除</button>
        </div>` :
      `<div class="task-actions">
        <button class="star-btn ${t.important ? 'active' : ''}" data-act="star" title="重要">${ic('star')}</button>
      </div>`}
    </div>`;
  };

  html += (open.length ? open.map(row).join('') : '') +
    (done.length ? `<div class="task-group-title">已完成 (${done.length})</div>` + done.map(row).join('') : '');
  els.taskList.innerHTML = html;
  bindTaskListEvents();
}

function bindTaskListEvents() {
  els.taskList.querySelectorAll('.task-item').forEach((el) => {
    const id = el.dataset.id;
    el.addEventListener('click', (e) => {
      const act = e.target.dataset ? e.target.dataset.act : null;
      if (act === 'complete') { e.stopPropagation(); toggleComplete(id); return; }
      if (act === 'star') { e.stopPropagation(); toggleStar(id); return; }
      if (act === 'restore') { e.stopPropagation(); restoreTask(id); return; }
      if (act === 'permanent') { e.stopPropagation(); permanentDeleteTask(id); return; }
      state.selectedTaskId = id;
      renderAll();
    });
    // 拖拽排序（纯本地模拟）
    el.addEventListener('dragstart', () => {
      dragTaskId = id;
      el.classList.add('dragging');
    });
    el.addEventListener('dragend', () => {
      el.classList.remove('dragging');
      dragTaskId = null;
    });
    el.addEventListener('dragover', (e) => {
      e.preventDefault();
      el.classList.add('drag-over');
    });
    el.addEventListener('dragleave', () => el.classList.remove('drag-over'));
    el.addEventListener('drop', (e) => {
      e.preventDefault();
      el.classList.remove('drag-over');
      handleDrop(id);
    });
  });
  els.taskList.querySelectorAll('[data-add-myday]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      toggleMyDay(b.dataset.addMyday);
    }));
}

/** 拖拽放置：把 dragTaskId 移动到目标 id 位置（本地排序模拟） */
function handleDrop(targetId) {
  if (!dragTaskId || dragTaskId === targetId) return;
  const tasks = tasksOfView();
  const ids = tasks.map((t) => t.id);
  const from = ids.indexOf(dragTaskId);
  const to = ids.indexOf(targetId);
  if (from < 0 || to < 0) return;
  ids.splice(to, 0, ids.splice(from, 1)[0]);
  ids.forEach((id, i) => {
    const t = state.tasks.get(id);
    if (t) t.sortOrder = (i + 1) * 10;
  });
  renderAll();
}

/* ---------------- 日历视图（月/周网格，原型先行功能） ---------------- */
let calAnchor = null;   // 日历锚点日期 YYYY-MM-DD（null = 首次进入取今天），月/周视图共用
let calView = 'month';  // 'month' | 'week'

function initCalToday() { calAnchor = todayStr(); }

function dateStrOf(d) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function calMonthKey() { return calAnchor.slice(0, 7); }

/** 周视图锚点所在周的周一日期 */
function calWeekStart() {
  const d = new Date(calAnchor + 'T00:00:00');
  d.setDate(d.getDate() - (d.getDay() + 6) % 7); // 周一=0
  return dateStrOf(d);
}

/** 周区间标题：2026年11月16日 – 22日 / 跨月跨年自动展开 */
function fmtWeekRange(a, b) {
  const [ay, am, ad] = a.split('-').map(Number);
  const [by, bm, bd] = b.split('-').map(Number);
  if (ay === by && am === bm) return `${ay}年${am}月${ad}日 – ${bd}日`;
  if (ay === by) return `${ay}年${am}月${ad}日 – ${bm}月${bd}日`;
  return `${ay}年${am}月${ad}日 – ${by}年${bm}月${bd}日`;
}

/** 有截止日期的任务（尊重顶部完成状态过滤 chips） */
function calendarTasks() {
  const tasks = liveTasks().filter((t) => t.dueDate);
  if (state.searchCompleted) {
    const want = state.searchCompleted === 'true';
    return tasks.filter((t) => !!t.completed === want);
  }
  return tasks;
}

function calChip(t, compact) {
  const cls = t.completed ? 'cal-chip completed' : `cal-chip ${dueClass(t.dueDate)}`;
  const time = t.dueTime ? `${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}` : '';
  return `<div class="${cls}${compact ? ' compact' : ''}" data-id="${t.id}" draggable="true" title="${escapeHtml(t.title)}">
    ${time ? `<span class="cal-chip-time">${time}</span>` : ''}
    <span class="cal-chip-title">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
  </div>`;
}

/** 日历工具栏：年月/周区间标题 + 月/周切换 + 前后导航 */
function calToolbarHtml(titleText) {
  const unit = calView === 'week' ? '周' : '月';
  return `
    <div class="calendar-toolbar">
      <div class="calendar-title">${titleText}</div>
      <div class="calendar-actions">
        <div class="cal-view-switch" role="group" aria-label="日历视图切换">
          <button type="button" class="cal-view-btn ${calView === 'month' ? 'active' : ''}" data-calview="month">月</button>
          <button type="button" class="cal-view-btn ${calView === 'week' ? 'active' : ''}" data-calview="week">周</button>
        </div>
        <button class="icon-btn" data-cal="prev" title="上一个${unit}">${ic('chevron-left')}</button>
        <button class="btn btn-text" data-cal="today">今天</button>
        <button class="icon-btn" data-cal="next" title="下一个${unit}">${ic('chevron-right')}</button>
      </div>
    </div>`;
}

function renderCalendar() {
  if (calView === 'week') renderWeekGrid(); else renderMonthGrid();
}

function renderMonthGrid() {
  const today = todayStr();
  const monthKey = calMonthKey();
  // 按日期分组，格内按任务时间排序
  const monthTasks = calendarTasks().filter((t) => (t.dueDate || '').startsWith(monthKey));
  const byDate = new Map();
  monthTasks.forEach((t) => {
    if (!byDate.has(t.dueDate)) byDate.set(t.dueDate, []);
    byDate.get(t.dueDate).push(t);
  });
  byDate.forEach((arr) => arr.sort((a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99')));

  // 月网格：周一开头，固定 6 行覆盖任何月份
  const [y, m] = monthKey.split('-').map(Number);
  const first = new Date(y, m - 1, 1);
  const startOffset = (first.getDay() + 6) % 7; // 周一=0
  const gridStart = new Date(y, m - 1, 1 - startOffset);
  const cellDate = (i) => {
    const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
    return dateStrOf(d);
  };

  let html = calToolbarHtml(`${y}年${m}月`);
  html += `
    <div class="calendar-grid">
      ${['一', '二', '三', '四', '五', '六', '日'].map((w) => `<div class="cal-weekday">${w}</div>`).join('')}`;
  for (let i = 0; i < 42; i++) {
    const dateStr = cellDate(i);
    const inMonth = dateStr.startsWith(monthKey);
    const isToday = dateStr === today;
    const dayTasks = byDate.get(dateStr) || [];
    html += `<div class="cal-cell ${inMonth ? '' : 'other-month'} ${isToday ? 'today' : ''}" data-date="${dateStr}" title="点击新建该日任务，拖入任务可改期">
      <div class="cal-day-num">${Number(dateStr.slice(8))}${isToday ? '<span class="cal-today-tag">今天</span>' : ''}</div>
      <div class="cal-day-tasks">${dayTasks.map((t) => calChip(t)).join('')}</div>
    </div>`;
  }
  html += '</div>';
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

/* 周视图时间块：槽节距 = 40px 槽高 + 3px 行距；时间字符串与分钟互转 */
const WEEK_ROW_H = 43;
const toMin = (s) => { const [h, m] = s.split(':').map(Number); return h * 60 + m; };
const toHHmm = (min) => `${String(Math.min(Math.floor(min / 60), 23)).padStart(2, '0')}:${String(Math.min(min % 60, 59)).padStart(2, '0')}`;
const byStartTime = (arr) => arr.sort((a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99'));

/** 周视图：全天行（无时间任务）+ 小时槽背景（拖选/落点）+ 绝对定位时间块层（按时长跨行，泳道防重叠） */
function renderWeekGrid() {
  const today = todayStr();
  const ws = calWeekStart();
  const days = Array.from({ length: 7 }, (_, i) => addDaysStr(ws, i));

  const weekTasks = calendarTasks().filter((t) => t.dueDate >= ws && t.dueDate <= days[6]);
  const allDay = new Map(); // 日期 -> 无时间任务
  const timed = new Map();  // 日期 -> 有时间任务
  weekTasks.forEach((t) => {
    if (!t.dueTime) {
      if (!allDay.has(t.dueDate)) allDay.set(t.dueDate, []);
      allDay.get(t.dueDate).push(t);
    } else {
      if (!timed.has(t.dueDate)) timed.set(t.dueDate, []);
      timed.get(t.dueDate).push(t);
    }
  });

  const names = ['一', '二', '三', '四', '五', '六', '日'];
  let html = calToolbarHtml(fmtWeekRange(ws, days[6]));
  html += `<div class="week-grid">
    <div class="week-corner"></div>
    ${days.map((d, i) => `
      <div class="week-day-head ${d === today ? 'today' : ''}">
        ${names[i]}<span class="week-day-num">${Number(d.slice(8))}</span>
        ${d === today ? '<span class="cal-today-tag">今天</span>' : ''}
      </div>`).join('')}
    <div class="week-allday-label">全天</div>
    ${days.map((d) => `
      <div class="week-allday-cell" data-date="${d}" title="点击新建全天任务，拖入任务改为全天">
        ${byStartTime(allDay.get(d) || []).map((t) => calChip(t, true)).join('')}
      </div>`).join('')}
    <div class="week-hours">
      <div class="week-rows">`;
  for (let h = 0; h < 24; h++) {
    html += `<div class="week-row" data-hour="${h}">
      <div class="week-gutter">${String(h).padStart(2, '0')}</div>
      ${days.map((d) => `<div class="week-slot" data-date="${d}" data-hour="${h}" title="按住拖选连续时段新建任务，拖入任务可改期"></div>`).join('')}
    </div>`;
  }
  // 时间块层：与背景槽列对齐（首列需放刻度占位符，否则整体左移一列）
  html += `</div>
    <div class="week-cols">
      <div class="week-col-spacer"></div>
      ${days.map((d) => `<div class="week-col" data-date="${d}">${weekDayChipsHtml(timed.get(d) || [])}</div>`).join('')}`;
  // 当前时间红线（仅查看本周时显示）
  if (days.includes(today)) {
    const now = new Date();
    const top = Math.round((now.getHours() * 60 + now.getMinutes()) / 60 * WEEK_ROW_H);
    html += `<div class="now-line" style="top:${top}px"><span class="now-dot"></span></div>`;
  }
  html += '</div></div>';
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

/** 一天的时间任务 → 绝对定位 chip：结束时间决定高度，重叠任务按泳道并排 */
function weekDayChipsHtml(tasks) {
  const startMin = (t) => toMin(t.dueTime);
  const endMin = (t) => t.dueEndTime && toMin(t.dueEndTime) > startMin(t) ? toMin(t.dueEndTime) : startMin(t) + 60;
  const sorted = [...tasks].sort((a, b) => startMin(a) - startMin(b) || endMin(b) - endMin(a));
  const laneEnds = []; // 每条泳道当前的结束时刻
  const placed = sorted.map((t) => {
    let lane = laneEnds.findIndex((end) => end <= startMin(t));
    if (lane === -1) { lane = laneEnds.length; laneEnds.push(0); }
    laneEnds[lane] = endMin(t);
    return { t, lane };
  });
  const laneCount = Math.max(1, laneEnds.length);
  return placed.map(({ t, lane }) => {
    const top = Math.round(startMin(t) / 60 * WEEK_ROW_H);
    const height = Math.max(Math.round((endMin(t) - startMin(t)) / 60 * WEEK_ROW_H) - 2, 18);
    const cls = t.completed ? 'cal-chip completed' : `cal-chip ${dueClass(t.dueDate)}`;
    return `<div class="${cls} compact week-task" data-id="${t.id}" draggable="true"
      style="top:${top}px;left:calc(${lane * 100 / laneCount}% + 1px);width:calc(${100 / laneCount}% - 3px);height:${height}px"
      title="${escapeHtml(t.title)}">
      <span class="cal-chip-title">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
    </div>`;
  }).join('');
}

/** 周视图拖选时段：在小时空格上按下并移动扩展选区（限同一天），松开按区间创建（单击 = 1 小时） */
let weekSel = null; // { date, anchor, cur }

function bindWeekSelect() {
  els.taskList.querySelectorAll('.week-slot').forEach((slot) => {
    slot.addEventListener('mousedown', (e) => {
      if (e.button !== 0) return;
      e.preventDefault(); // 防止触发文本选择
      weekSel = { date: slot.dataset.date, anchor: +slot.dataset.hour, cur: +slot.dataset.hour };
      paintWeekSelect();
    });
  });
}

function paintWeekSelect() {
  if (!weekSel) return;
  const [a, b] = [Math.min(weekSel.anchor, weekSel.cur), Math.max(weekSel.anchor, weekSel.cur)];
  els.taskList.querySelectorAll('.week-slot').forEach((s) => {
    s.classList.toggle('selecting', s.dataset.date === weekSel.date && +s.dataset.hour >= a && +s.dataset.hour <= b);
  });
}

function clearWeekSelect() {
  els.taskList.querySelectorAll('.week-slot.selecting').forEach((s) => s.classList.remove('selecting'));
}

function bindCalendarEvents() {
  // 月/周视图切换：月内切周自动对齐到今天所在周
  els.taskList.querySelectorAll('[data-calview]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      if (b.dataset.calview === calView) return;
      calView = b.dataset.calview;
      if (calView === 'week' && calMonthKey() === todayStr().slice(0, 7)) initCalToday();
      renderAll();
    }));
  // 前后导航：月视图 ±1 月，周视图 ±7 天
  els.taskList.querySelectorAll('[data-cal]').forEach((b) =>
    b.addEventListener('click', () => {
      if (b.dataset.cal === 'prev') {
        if (calView === 'week') calAnchor = addDaysStr(calAnchor, -7);
        else {
          const [y, m] = calMonthKey().split('-').map(Number);
          const nm = m === 1 ? 12 : m - 1;
          calAnchor = `${m === 1 ? y - 1 : y}-${String(nm).padStart(2, '0')}-01`;
        }
      } else if (b.dataset.cal === 'next') {
        if (calView === 'week') calAnchor = addDaysStr(calAnchor, 7);
        else {
          const [y, m] = calMonthKey().split('-').map(Number);
          const nm = m === 12 ? 1 : m + 1;
          calAnchor = `${m === 12 ? y + 1 : y}-${String(nm).padStart(2, '0')}-01`;
        }
      } else {
        initCalToday();
      }
      renderAll();
    }));
  // 任务 chip：点击开详情，拖拽改期/改时间
  els.taskList.querySelectorAll('.cal-chip').forEach((el) => {
    el.addEventListener('click', (e) => {
      e.stopPropagation();
      state.selectedTaskId = el.dataset.id;
      renderAll();
    });
    el.addEventListener('dragstart', () => { dragTaskId = el.dataset.id; el.classList.add('dragging'); });
    el.addEventListener('dragend', () => { el.classList.remove('dragging'); dragTaskId = null; });
  });
  // 月视图日期格：点击空白处新建（保留原时间）；接收拖入任务改期
  els.taskList.querySelectorAll('.cal-cell').forEach((cell) => {
    cell.addEventListener('click', () => openCreateModal(cell.dataset.date));
    cell.addEventListener('dragover', (e) => { e.preventDefault(); cell.classList.add('drag-over'); });
    cell.addEventListener('dragleave', () => cell.classList.remove('drag-over'));
    cell.addEventListener('drop', (e) => {
      e.preventDefault();
      cell.classList.remove('drag-over');
      handleCalendarDrop(cell.dataset.date);
    });
  });
  // 周视图全天格：点击新建全天任务；拖入改为全天（清除时间）
  els.taskList.querySelectorAll('.week-allday-cell').forEach((cell) => {
    cell.addEventListener('click', () => openCreateModal(cell.dataset.date));
    cell.addEventListener('dragover', (e) => { e.preventDefault(); cell.classList.add('drag-over'); });
    cell.addEventListener('dragleave', () => cell.classList.remove('drag-over'));
    cell.addEventListener('drop', (e) => {
      e.preventDefault();
      cell.classList.remove('drag-over');
      handleCalendarDrop(cell.dataset.date, null);
    });
  });
  // 周视图小时槽：点击/拖选创建由 bindWeekSelect 的按下-松开流程接管；此处只接收拖入改期
  els.taskList.querySelectorAll('.week-slot').forEach((slot) => {
    slot.addEventListener('dragover', (e) => { e.preventDefault(); slot.classList.add('drag-over'); });
    slot.addEventListener('dragleave', () => slot.classList.remove('drag-over'));
    slot.addEventListener('drop', (e) => {
      e.preventDefault();
      slot.classList.remove('drag-over');
      handleCalendarDrop(slot.dataset.date, `${String(slot.dataset.hour).padStart(2, '0')}:00`);
    });
  });
  bindWeekSelect();
}

/** 拖拽改期：timeMode 缺省保留原时间；null 改为全天；'HH:00' 平移开始时间并保持时长 */
function handleCalendarDrop(dateStr, timeMode) {
  if (!dragTaskId) return;
  const t = state.tasks.get(dragTaskId);
  dragTaskId = null;
  if (!t) return;
  let newStart = t.dueTime || null;
  let newEnd = t.dueEndTime || null;
  if (timeMode === null) {
    newStart = null;
    newEnd = null;
  } else if (typeof timeMode === 'string') {
    newStart = timeMode;
    if (newStart && newEnd && toMin(t.dueEndTime) > toMin(t.dueTime || newStart)) {
      const dur = toMin(t.dueEndTime) - toMin(t.dueTime || newStart);
      newEnd = toHHmm(toMin(newStart) + dur);
    } else {
      newEnd = null;
    }
  }
  if (t.dueDate === dateStr && (t.dueTime || null) === newStart && (t.dueEndTime || null) === newEnd) return;
  t.dueDate = dateStr;
  t.dueTime = newStart;
  t.dueEndTime = newEnd;
  touch(t);
  renderAll();
  toast(`已改期至 ${fmtDue(dateStr)}${newStart ? ' ' + newStart + (newEnd ? '–' + newEnd : '') : '（全天）'}`, 'success');
}

/* ---------------- 详情面板 ---------------- */
function selectedTask() {
  return state.selectedTaskId ? state.tasks.get(state.selectedTaskId) : null;
}

function renderDetail() {
  const t = selectedTask();
  if (!t || t.deleted) { els.detailPanel.classList.add('hidden'); return; }
  els.detailPanel.classList.remove('hidden');

  els.detailStar.classList.toggle('active', !!t.important);
  els.detailTitle.value = t.title || '';
  els.detailComplete.innerHTML = t.completed
    ? `${ic('rotate-ccw', 'ic-sm')}重新打开`
    : `${ic('check', 'ic-sm')}标记完成`;
  const inMyDay = t.myDayDate && t.myDayDate <= todayStr();
  els.detailMyday.innerHTML = inMyDay
    ? `${ic('sun', 'ic-sm')}已在我的一天`
    : `${ic('plus', 'ic-sm')}加入我的一天`;
  els.detailMyday.classList.toggle('active', !!inMyDay);

  const lists = [...state.lists.values()];
  els.detailList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${l.id}" ${t.listId === l.id ? 'selected' : ''}>${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  els.detailDue.value = t.dueDate || '';
  els.detailDueTime.value = t.dueTime || '';
  els.detailDueTimeEnd.value = t.dueEndTime || '';
  els.detailReminder.value = t.reminderAt ? t.reminderAt.slice(0, 16) : '';
  els.detailRepeat.value = t.repeatType || 'NONE';
  els.detailNotes.value = t.notes || '';

  renderDetailTags(t);

  const steps = stepsOfTask(t.id).sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  els.detailSteps.innerHTML = steps.map((s) => `
    <div class="step-item ${s.completed ? 'done' : ''}" data-id="${s.id}">
      <button class="step-check" data-act="toggle" title="完成"></button>
      <span class="step-title">${escapeHtml(s.title)}</span>
      <button class="step-del" data-act="del" title="删除步骤">${ic('x', 'ic-sm')}</button>
    </div>`).join('') || '<div class="empty-inline">暂无步骤</div>';
  els.detailSteps.querySelectorAll('.step-item').forEach((el) => {
    const id = el.dataset.id;
    el.querySelector('[data-act="toggle"]').addEventListener('click', () => toggleStep(id));
    el.querySelector('[data-act="del"]').addEventListener('click', () => deleteStep(id));
  });

  const atts = attachmentsOfTask(t.id);
  els.detailAttachments.innerHTML = atts.map((a) => `
    <div class="attachment-item" data-id="${a.id}">
      <span class="att-icon">${ic('paperclip', 'ic-sm')}</span>
      <span class="att-name">${escapeHtml(a.name)}</span>
      <span class="att-size">${fmtSize(a.size)}</span>
      <a href="#" data-act="download">${ic('download', 'ic-sm')}下载</a>
      <button class="att-del" data-act="del" title="删除">${ic('x', 'ic-sm')}</button>
    </div>`).join('') || '<div class="empty-inline">暂无附件</div>';
  els.detailAttachments.querySelectorAll('.attachment-item').forEach((el) => {
    const id = el.dataset.id;
    el.querySelector('[data-act="download"]').addEventListener('click', (e) => {
      e.preventDefault();
      toast('原型演示：附件下载需在真实环境验证');
    });
    el.querySelector('[data-act="del"]').addEventListener('click', () => deleteAttachment(id));
  });

  els.detailMeta.innerHTML = `创建 ${fmtLocalDate(t.createdAt)}<br>更新 ${fmtLocalDateTime(t.updatedAt)}`;
}

/* ---------------- 标签 ---------------- */

/** 任务的标签 chips（详情面板 / 新建任务弹窗共用） */
function tagChipsHtml(tagIds) {
  const ids = tagIds || [];
  if (!ids.length) return '';
  return ids.map((gid) => {
    const g = state.tags.get(gid);
    if (!g || g.deleted) return '';
    return `<span class="tag-chip" data-tag="${g.id}">${ic('hash', 'ic-hash')}${escapeHtml(g.name)}
      <button class="tag-chip-remove" data-tag-remove="${g.id}" title="移除标签">${ic('x', 'ic-sm')}</button>
    </span>`;
  }).join('');
}

/** 渲染详情面板的标签行 */
function renderDetailTags(t) {
  els.detailTags.innerHTML = tagChipsHtml(t.tagIds) || '<span class="sidebar-empty">暂无标签</span>';
  els.detailTags.querySelectorAll('[data-tag-remove]').forEach((b) =>
    b.addEventListener('click', () => removeTagFromTask(t.id, b.dataset.tagRemove)));
}

/** 打开标签选择浮层（作用于当前选中任务，或新建任务弹窗的草稿标签） */
let tagPickerTarget = null;   // { taskId: 't1' } 或 { draft: true }（对应全局 createTags）
function openTagPicker(target) {
  tagPickerTarget = target;
  const selected = target.taskId
    ? ((state.tasks.get(target.taskId) || {}).tagIds || [])
    : createTags;
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagPickerList.innerHTML = tags.map((g) => `
    <button class="tag-picker-item ${selected.includes(g.id) ? 'on' : ''}" data-pick="${g.id}" type="button">
      <span class="tag-picker-box"></span><span>${escapeHtml(g.name)}</span>
    </button>`).join('') || '<div class="tag-picker-empty">还没有标签，先在下方新建</div>';
  els.tagPickerList.querySelectorAll('[data-pick]').forEach((b) =>
    b.addEventListener('click', () => toggleTagInPicker(b.dataset.pick)));
  els.tagPickerNew.value = '';
  // 定位到触发按钮下方
  const anchor = target.taskId ? els.detailTagAdd : els.createTagAdd;
  const r = anchor.getBoundingClientRect();
  els.tagPicker.classList.remove('hidden');
  const pr = els.tagPicker.getBoundingClientRect();
  const left = Math.min(Math.max(8, r.left), window.innerWidth - pr.width - 8);
  let top = r.bottom + 6;
  if (top + pr.height > window.innerHeight - 8) top = Math.max(8, r.top - pr.height - 6);
  els.tagPicker.style.left = left + 'px';
  els.tagPicker.style.top = top + 'px';
}

function closeTagPicker() {
  els.tagPicker.classList.add('hidden');
  tagPickerTarget = null;
}

/** 浮层内勾选/取消勾选标签 */
function toggleTagInPicker(tagId) {
  if (!tagPickerTarget) return;
  if (tagPickerTarget.taskId) {
    const t = state.tasks.get(tagPickerTarget.taskId);
    if (!t) return;
    const cur = (t.tagIds || []).slice();
    const i = cur.indexOf(tagId);
    if (i >= 0) cur.splice(i, 1);
    else cur.push(tagId);
    t.tagIds = cur;
    touch(t);
  } else {
    const i = createTags.indexOf(tagId);
    if (i >= 0) createTags.splice(i, 1);
    else createTags.push(tagId);
    renderCreateTags();
  }
  const box = els.tagPickerList.querySelector(`[data-pick="${tagId}"]`);
  if (box) box.classList.toggle('on');
  renderAll();
}

/** 浮层内新建标签并立即勾选 */
function createTagFromPicker() {
  const name = (els.tagPickerNew.value || '').trim();
  if (!name) return;
  const g = createTag(name);
  if (!g) return;
  els.tagPickerNew.value = '';
  if (tagPickerTarget) {
    if (tagPickerTarget.taskId) {
      const t = state.tasks.get(tagPickerTarget.taskId);
      if (t) {
        t.tagIds = (t.tagIds || []).concat([g.id]);
        touch(t);
      }
    } else {
      createTags.push(g.id);
      renderCreateTags();
    }
  }
  renderAll();
  openTagPicker(tagPickerTarget);
}

/** 从任务上移除标签 */
function removeTagFromTask(taskId, tagId) {
  const t = state.tasks.get(taskId);
  if (!t) return;
  t.tagIds = (t.tagIds || []).filter((x) => x !== tagId);
  touch(t);
  renderAll();
}

/** 新建标签（同名返回 null 并提示，与服务端唯一约束一致） */
function createTag(name) {
  name = (name || '').trim();
  if (!name) return null;
  const dup = [...state.tags.values()].find((g) => !g.deleted && g.name === name);
  if (dup) { toast(`标签“${name}”已存在`, 'error'); return null; }
  const g = { id: 'g' + (++uid), name, deleted: false, createdAt: new Date().toISOString().slice(0, 19) };
  state.tags.set(g.id, g);
  toast(`标签「${name}」已创建`, 'success');
  return g;
}

/** 重命名标签 */
function renameTag(id, name) {
  name = (name || '').trim();
  if (!name) return;
  const g = state.tags.get(id);
  if (!g) return;
  const dup = [...state.tags.values()].find((x) => x.id !== id && !x.deleted && x.name === name);
  if (dup) { toast(`标签“${name}”已存在`, 'error'); return; }
  g.name = name;
  renderAll();
}

/** 删除标签（软删：任务上的引用保留，UI 隐藏该标签） */
function deleteTag(id) {
  const g = state.tags.get(id);
  if (!g) return;
  g.deleted = true;
  if (state.view === 'tag:' + id) state.view = 'all';
  renderAll();
  toast(`标签「${g.name}」已删除`);
}

/** 管理标签弹窗 */
function openTagModal() {
  renderTagManageList();
  els.tagNewName.value = '';
  els.tagModal.classList.remove('hidden');
}

function closeTagModal() {
  els.tagModal.classList.add('hidden');
}

function renderTagManageList() {
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagManageList.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => (t.tagIds || []).includes(g.id)).length;
    return `<div class="tag-manage-row" data-row="${g.id}">
      <span class="nav-icon">${ic('hash')}</span>
      <span class="tag-manage-name" data-name="${g.id}">${escapeHtml(g.name)}</span>
      <span class="tag-manage-count">${n} 个任务</span>
      <button class="icon-btn icon-btn-sm" data-tag-rename="${g.id}" title="重命名">${ic('pencil', 'ic-sm')}</button>
      <button class="icon-btn icon-btn-sm" data-tag-delete="${g.id}" title="删除">${ic('x', 'ic-sm')}</button>
    </div>`;
  }).join('') || '<div class="sidebar-empty">还没有标签，在下方新建</div>';

  els.tagManageList.querySelectorAll('[data-tag-rename]').forEach((b) =>
    b.addEventListener('click', () => startRenameTag(b.dataset.tagRename)));
  els.tagManageList.querySelectorAll('[data-tag-delete]').forEach((b) =>
    b.addEventListener('click', () => deleteTag(b.dataset.tagDelete)));
}

/** 进入重命名态（行内输入框，回车保存 / Esc 取消） */
function startRenameTag(id) {
  const row = els.tagManageList.querySelector(`[data-row="${id}"]`);
  const g = state.tags.get(id);
  if (!row || !g) return;
  const nameEl = row.querySelector(`[data-name="${id}"]`);
  const input = document.createElement('input');
  input.className = 'tag-manage-rename';
  input.value = g.name;
  input.maxLength = 64;
  nameEl.replaceWith(input);
  input.focus();
  input.select();
  const commit = () => { renameTag(id, input.value); renderTagManageList(); };
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); commit(); }
    if (e.key === 'Escape') { e.preventDefault(); renderTagManageList(); }
  });
  input.addEventListener('blur', commit);
}

/** 管理标签弹窗底部的新建 */
function confirmNewTag() {
  const name = (els.tagNewName.value || '').trim();
  if (!name) { els.tagNewName.focus(); return; }
  const g = createTag(name);
  if (!g) return;
  els.tagNewName.value = '';
  renderTagManageList();
  renderAll();
}

/* ---------------- 任务操作（模拟服务端行为） ---------------- */
function touch(t) {
  t.updatedAt = new Date().toISOString().slice(0, 19);
}

function toggleComplete(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  t.completed = !t.completed;
  touch(t);
  // 真实实现中重复任务仅在服务端完成时生成下一次，客户端不预生成（原型同样不生成）
  renderAll();
}

function toggleStar(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  t.important = !t.important;
  touch(t);
  renderAll();
}

function toggleMyDay(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  const today = todayStr();
  if (t.myDayDate && t.myDayDate <= today) t.myDayDate = null;
  else t.myDayDate = today;
  touch(t);
  renderAll();
}

function deleteTask(id) {
  if (!confirm('确定删除这个任务吗？可在回收站恢复。')) return;
  const t = state.tasks.get(id);
  if (!t) return;
  t.deleted = true;
  touch(t);
  if (state.selectedTaskId === id) state.selectedTaskId = null;
  renderAll();
  toast('已移入回收站', 'success');
}

function restoreTask(id) {
  const t = state.tasks.get(id);
  if (!t) return;
  t.deleted = false;
  touch(t);
  renderAll();
  toast('任务已恢复', 'success');
}

function permanentDeleteTask(id) {
  if (!confirm('彻底删除后将无法恢复，确定吗？')) return;
  state.tasks.delete(id);
  if (state.selectedTaskId === id) state.selectedTaskId = null;
  renderAll();
  toast('已彻底删除', 'success');
}

function clearCompleted() {
  if (!confirm('确定清除所有已完成任务吗？（会进入回收站）')) return;
  let n = 0;
  [...state.tasks.values()].forEach((t) => {
    if (t.completed && !t.deleted) { t.deleted = true; touch(t); n++; }
  });
  renderAll();
  toast(`已清除 ${n} 个任务`, 'success');
}

/** 创建任务（模拟 POST /api/tasks） */
function createTask(body) {
  const t = Object.assign({
    id: 't' + (++uid),
    listId: null, title: '', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null,
    important: false, myDayDate: null, completed: false, repeatType: 'NONE',
    repeatInterval: 1, deleted: false, tagIds: [],
    sortOrder: Math.max(0, ...[...state.tasks.values()].map((x) => x.sortOrder || 0)) + 10,
    createdAt: new Date().toISOString().slice(0, 19),
  }, body);
  touch(t);
  state.tasks.set(t.id, t);
  return t;
}

/* ---------------- 步骤 / 附件（模拟） ---------------- */
function addStep(taskId, title) {
  title = (title || '').trim();
  if (!title) return;
  const t = state.tasks.get(taskId);
  if (!t) return;
  const so = Math.max(0, ...stepsOfTask(taskId).map((s) => s.sortOrder || 0)) + 10;
  state.steps.set('s' + (++uid), { id: 's' + uid, taskId, title, completed: false, sortOrder: so });
  touch(t);
  renderAll();
}

function toggleStep(stepId) {
  const s = state.steps.get(stepId);
  if (!s) return;
  s.completed = !s.completed;
  const t = state.tasks.get(s.taskId);
  if (t) touch(t);
  renderAll();
}

function deleteStep(stepId) {
  const s = state.steps.get(stepId);
  if (!s) return;
  state.steps.delete(stepId);
  const t = state.tasks.get(s.taskId);
  if (t) touch(t);
  renderAll();
}

function addAttachment(taskId, name, size) {
  state.attachments.set('a' + (++uid), { id: 'a' + uid, taskId, name, size });
  const t = state.tasks.get(taskId);
  if (t) touch(t);
  renderAll();
}

function deleteAttachment(id) {
  const a = state.attachments.get(id);
  if (!a) return;
  state.attachments.delete(id);
  const t = state.tasks.get(a.taskId);
  if (t) touch(t);
  renderAll();
}

/* ---------------- 清单 / 分组（模拟） ---------------- */
function createList(name, folderId, color, icon) {
  name = (name || '').trim();
  if (!name) return;
  const id = 'l' + (++uid);
  state.lists.set(id, { id, name, icon: icon || '📋', color: color || COLORS[0], folderId: folderId || null, sortOrder: 999, createdAt: new Date().toISOString().slice(0, 19) });
}

function updateList(id, name, folderId, color, icon) {
  const l = state.lists.get(id);
  if (!l) return;
  Object.assign(l, { name, folderId: folderId || null, color: color || null, icon: icon || '📋' });
}

function deleteFolder(id) {
  const f = state.folders.get(id);
  if (!confirm(`确定删除分组“${f ? f.name : ''}”吗？组内清单将变为未分组（不会删除清单）。`)) return;
  state.folders.delete(id);
  renderAll();
}

/* ---------------- 清单编辑弹窗 ---------------- */
function openListModal(listId) {
  listEditId = listId || null;
  const l = listId ? state.lists.get(listId) : null;
  els.listModalTitle.textContent = l ? '编辑清单' : '新建清单';
  els.listEditName.value = l ? l.name : '';
  const folders = [...state.folders.values()];
  els.listEditFolder.innerHTML = '<option value="">未分组</option>' +
    folders.map((f) => `<option value="${f.id}" ${l && l.folderId === f.id ? 'selected' : ''}>${escapeHtml(f.name)}</option>`).join('');
  listEditIcon = l && l.icon ? l.icon : '📋';
  listEditColor = l && l.color ? l.color : COLORS[0];
  renderEmojiPicker();
  renderColorPicker();
  els.listModal.classList.remove('hidden');
  setTimeout(() => els.listEditName.focus(), 50);
}

function renderEmojiPicker() {
  const cats = (typeof EMOJI_CATEGORIES !== 'undefined') ? EMOJI_CATEGORIES : [{ name: '常用', icons: ['📋'] }];
  if (emojiCategoryIndex >= cats.length) emojiCategoryIndex = 0;
  const cat = cats[emojiCategoryIndex];
  const tabs = cats.map((c, i) =>
    `<button type="button" class="emoji-tab ${i === emojiCategoryIndex ? 'active' : ''}" data-cat="${i}">${c.name}</button>`).join('');
  const icons = cat.icons.map((e) =>
    `<button type="button" class="emoji-btn ${e === listEditIcon ? 'active' : ''}" data-emoji="${e}">${e}</button>`).join('');
  els.emojiPicker.innerHTML =
    `<div class="emoji-tabs">${tabs}</div>
     <div class="emoji-version">${typeof EMOJI_ICON_VERSION !== 'undefined' ? EMOJI_ICON_VERSION : ''}</div>
     <div class="emoji-grid">${icons}</div>`;
  els.emojiPicker.querySelectorAll('[data-cat]').forEach((b) =>
    b.addEventListener('click', () => {
      emojiCategoryIndex = parseInt(b.dataset.cat, 10);
      renderEmojiPicker();
    }));
  els.emojiPicker.querySelectorAll('[data-emoji]').forEach((b) =>
    b.addEventListener('click', () => {
      listEditIcon = b.dataset.emoji;
      renderEmojiPicker();
    }));
}

function renderColorPicker() {
  els.colorPicker.innerHTML = COLORS.map((c) =>
    `<button type="button" class="color-btn ${c === listEditColor ? 'active' : ''}" data-color="${c}" style="background:${c}"></button>`).join('');
  els.colorPicker.querySelectorAll('[data-color]').forEach((b) =>
    b.addEventListener('click', () => {
      listEditColor = b.dataset.color;
      renderColorPicker();
    }));
}

function confirmListEdit() {
  const name = els.listEditName.value.trim();
  if (!name) { toast('请填写清单名称', 'error'); return; }
  const folderId = els.listEditFolder.value || null;
  if (listEditId) updateList(listEditId, name, folderId, listEditColor, listEditIcon);
  else createList(name, folderId, listEditColor, listEditIcon);
  els.listModal.classList.add('hidden');
  renderAll();
}

/* ---------------- 分组弹窗 ---------------- */
function openFolderModal(folderId) {
  folderEditId = folderId || null;
  const f = folderEditId ? state.folders.get(folderEditId) : null;
  els.folderModalTitle.textContent = f ? '重命名分组' : '新建分组';
  els.folderConfirm.textContent = f ? '保存' : '创建';
  els.folderName.value = f ? f.name : '';
  els.folderModal.classList.remove('hidden');
  setTimeout(() => els.folderName.focus(), 50);
}

function confirmFolder() {
  const name = els.folderName.value.trim();
  if (!name) { toast('请填写分组名称', 'error'); return; }
  if (folderEditId) {
    const f = state.folders.get(folderEditId);
    if (f) f.name = name;
  } else {
    const id = 'f' + (++uid);
    state.folders.set(id, { id, name, sortOrder: 999, createdAt: new Date().toISOString().slice(0, 19) });
  }
  els.folderModal.classList.add('hidden');
  renderAll();
}

/* ---------------- 设置弹窗（左侧导航 + 右侧详情，模拟） ---------------- */
function openSettingsModal() {
  switchSettingsTab('account');
  els.apikeyName.value = '';
  closeApikeyCreatedBox();
  els.settingsModal.classList.remove('hidden');
  renderApikeyList();
}

function switchSettingsTab(tab) {
  const isAccount = tab !== 'apikey';
  els.settingsTabAccount.classList.toggle('active', isAccount);
  els.settingsTabApikey.classList.toggle('active', !isAccount);
  els.settingsPanelAccount.classList.toggle('hidden', !isAccount);
  els.settingsPanelApikey.classList.toggle('hidden', isAccount);
}

function closeSettingsModal() {
  els.settingsModal.classList.add('hidden');
  closeApikeyCreatedBox();
}

function closeApikeyCreatedBox() {
  els.apikeyCreatedBox.classList.add('hidden');
  els.apikeyCreatedValue.textContent = '';
}

function renderApikeyList() {
  if (!state.keys.length) {
    els.apikeyList.innerHTML = '<div class="apikey-empty">还没有 API Key，创建一个供 MCP 客户端接入使用。</div>';
    return;
  }
  els.apikeyList.innerHTML = state.keys.map((k) => `
    <div class="apikey-item">
      <div class="apikey-item-main">
        <div class="apikey-item-name">${escapeHtml(k.name)}</div>
        <div class="apikey-item-meta">${escapeHtml(k.keyPrefix)}… · 创建于 ${fmtLocalDate(k.createdAt)}${k.lastUsedAt ? ' · 最近使用 ' + fmtLocalDateTime(k.lastUsedAt) : ''}</div>
      </div>
      <button class="btn btn-danger-outline" type="button" data-revoke="${escapeHtml(k.id)}">吊销</button>
    </div>`).join('');
  els.apikeyList.querySelectorAll('[data-revoke]').forEach((b) =>
    b.addEventListener('click', () => revokeApiKey(b.dataset.revoke)));
}

function createApiKey() {
  const name = els.apikeyName.value.trim();
  if (!name) { toast('请填写名称', 'error'); els.apikeyName.focus(); return; }
  // 模拟生成 Key（真实实现由服务端生成并仅返回一次）
  const key = 'ctka_demo_' + Math.random().toString(16).slice(2, 10) + Math.random().toString(16).slice(2, 10) + Math.random().toString(16).slice(2, 10);
  const k = { id: 'k' + (++uid), name, keyPrefix: key.slice(0, 10), createdAt: new Date().toISOString().slice(0, 19), lastUsedAt: null };
  state.keys.push(k);
  els.apikeyName.value = '';
  els.apikeyCreatedName.textContent = name;
  els.apikeyCreatedValue.textContent = key;
  els.apikeyCreatedBox.classList.remove('hidden');
  renderApikeyList();
  toast('Key 已创建，请立即复制保存', 'success');
}

function revokeApiKey(id) {
  if (!confirm('确定吊销这个 Key？使用它的 MCP 客户端将立即失去访问权限。')) return;
  state.keys = state.keys.filter((k) => k.id !== id);
  renderApikeyList();
  toast('已吊销', 'success');
}

function copyApiKey() {
  const key = els.apikeyCreatedValue.textContent;
  if (!key) return;
  try {
    if (!navigator.clipboard || !navigator.clipboard.writeText) throw new Error('no clipboard api');
    navigator.clipboard.writeText(key).then(
      () => toast('已复制到剪贴板', 'success'),
      () => toast('复制失败，请手动选择复制', 'error'));
  } catch (e) {
    toast('复制失败，请手动选择复制', 'error');
  }
}

/* ---------------- 详细创建弹窗 ---------------- */
function openCreateModal(dueDate, dueTime, dueEndTime) {
  // 打开创建弹窗时收起右侧详情（一次只呈现一个面板）
  state.selectedTaskId = null;
  renderDetail();
  const lists = [...state.lists.values()];
  els.createList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${l.id}">${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  if (state.view.startsWith('list:')) els.createList.value = state.view.slice(5);
  els.createTitle.value = '';
  els.createDue.value = dueDate || '';
  els.createDueTime.value = dueTime || '';
  els.createDueTimeEnd.value = dueEndTime || '';
  els.createReminder.value = '';
  els.createRepeat.value = 'NONE';
  els.createImportant.checked = false;
  els.createMyday.checked = state.view === 'myday';
  els.createNotes.value = '';
  createSteps = [];
  els.createStepInput.value = '';
  createTags = [];
  renderCreateSteps();
  renderCreateTags();
  els.createModal.classList.remove('hidden');
  setTimeout(() => els.createTitle.focus(), 50);
}

/** 新建任务弹窗的草稿标签 chips */
function renderCreateTags() {
  els.createTags.innerHTML = tagChipsHtml(createTags) || '<span class="sidebar-empty">暂无标签</span>';
  els.createTags.querySelectorAll('[data-tag-remove]').forEach((b) =>
    b.addEventListener('click', () => {
      createTags = createTags.filter((x) => x !== b.dataset.tagRemove);
      renderCreateTags();
    }));
}

/** 创建弹窗的草稿步骤列表（与详情面板步骤样式一致） */
function renderCreateSteps() {
  els.createSteps.innerHTML = createSteps.map((s, i) => `
    <div class="step-item">
      <span class="step-title">${escapeHtml(s)}</span>
      <button class="step-del" data-create-step-del="${i}" title="删除步骤">${ic('x', 'ic-sm')}</button>
    </div>`).join('') || '<div class="empty-inline">暂无步骤</div>';
  els.createSteps.querySelectorAll('[data-create-step-del]').forEach((b) =>
    b.addEventListener('click', () => {
      createSteps.splice(+b.dataset.createStepDel, 1);
      renderCreateSteps();
    }));
}

function closeCreateModal() { els.createModal.classList.add('hidden'); }

function confirmCreate() {
  const title = els.createTitle.value.trim();
  if (!title) { toast('请填写任务标题', 'error'); els.createTitle.focus(); return; }
  const t = createTask({
    title,
    listId: els.createList.value || null,
    dueDate: els.createDue.value || null,
    dueTime: els.createDueTime.value || null,
    dueEndTime: els.createDueTimeEnd.value || null,
    reminderAt: els.createReminder.value || null,
    repeatType: els.createRepeat.value || 'NONE',
    important: els.createImportant.checked,
    myDayDate: els.createMyday.checked ? todayStr() : null,
    notes: els.createNotes.value || null,
    tagIds: createTags.slice(),
  });
  // 草稿步骤随任务一起创建（与详情面板的步骤一致）
  createSteps.forEach((stepTitle) => addStep(t.id, stepTitle));
  createSteps = [];
  createTags = [];
  closeCreateModal();
  renderAll();
  toast('任务已创建', 'success');
}

/* ---------------- 主题（三态循环） ---------------- */
function systemPrefersDark() {
  return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
}

function effectiveDark() {
  if (state.themeMode === 'auto') return systemPrefersDark();
  return state.themeMode === 'dark';
}

function applyTheme() {
  const dark = effectiveDark();
  document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
  const mode = THEME_MODES.find((m) => m.key === state.themeMode) || THEME_MODES[0];
  els.btnTheme.innerHTML = ic(mode.icon);
  els.btnTheme.title = `主题：${mode.label}（点击切换：跟随系统 → 浅色 → 深色）`;
}

function cycleTheme() {
  const idx = THEME_MODES.findIndex((m) => m.key === state.themeMode);
  const next = THEME_MODES[(idx + 1) % THEME_MODES.length];
  state.themeMode = next.key;
  applyTheme();
  toast(`主题已切换为「${next.label}」`);
}

/* ---------------- 同步状态（模拟） ---------------- */
function setSyncStatus(status) {
  els.syncDot.className = 'sync-dot ' + (status === 'ok' ? 'ok' : status === 'syncing' ? 'syncing' : status === 'offline' ? 'offline' : '');
  els.syncText.textContent =
    status === 'syncing' ? '同步中…' :
    status === 'offline' ? '离线（等待网络）' :
    status === 'ok' ? `已同步 ${fmtTime(syncTime)}` : '等待同步…';
}

/* ---------------- 认证（模拟，直接切换视图） ---------------- */
function setAuthMode(mode) {
  authMode = mode;
  els.tabLogin.classList.toggle('active', mode === 'login');
  els.tabRegister.classList.toggle('active', mode === 'register');
  els.fieldDisplayname.style.display = mode === 'register' ? 'flex' : 'none';
  els.authSubmit.textContent = mode === 'register' ? '注 册' : '登 录';
  els.authError.textContent = '';
}

function showApp() {
  els.landingView.classList.add('hidden');
  els.authView.classList.add('hidden');
  els.appView.classList.remove('hidden');
  renderAll();
}

function showAuth() {
  els.landingView.classList.add('hidden');
  els.appView.classList.add('hidden');
  els.authView.classList.remove('hidden');
}

function showLanding() {
  els.authView.classList.add('hidden');
  els.appView.classList.add('hidden');
  els.landingView.classList.remove('hidden');
}

/* ---------------- 快速添加智能语法（原型轻量模拟，真实环境由 POST /api/tasks/parse-smart 解析） ----------------
 * 模拟解析「日期 + 时间」并落到新语义：日期→截止日期、时间→任务时间（不自动设置提醒）。
 * 支持：今天/明天/后天/大后天/N天后/周X（下周X）+ HH:MM / N点[半] / (上午|下午|晚上)N点[半]。
 */
function protoSmartParse(text) {
  let title = text;
  let dueDate = null;
  let dueTime = null;
  let listName = null;
  const tagNames = [];
  const T = todayStr();
  const eat = (re) => {
    const m = title.match(re);
    if (m) title = title.replace(m[0], '').trim();
    return m;
  };
  // 标签：#标签名（可多个）
  let tm2;
  while ((tm2 = title.match(/#([^\s#]+)/))) {
    tagNames.push(tm2[1]);
    title = title.replace(tm2[0], ' ').trim();
  }
  // 清单：@清单名
  const lm = eat(/@([^\s@]+)/);
  if (lm) listName = lm[1];
  // 时间
  const tm = eat(/(?:上午|早上|下午|晚上)?\s*(\d{1,2})[:：点]\s*(半|(\d{1,2})\s*分?)?/);
  if (tm) {
    let h = parseInt(tm[1], 10);
    if (/(下午|晚上)/.test(tm[0]) && h < 12) h += 12;
    const min = tm[2] === '半' ? 30 : tm[2] ? parseInt(tm[2], 10) : 0;
    dueTime = `${String(Math.min(h, 23)).padStart(2, '0')}:${String(Math.min(min, 59)).padStart(2, '0')}`;
  }
  // 日期
  const dm = eat(/今天|明天|后天|大后天|\d+\s*天后|(?:下)?周[一二三四五六日天]|(?:下)?星期[一二三四五六日天]/);
  if (dm) {
    const w = dm[0];
    if (w === '今天') dueDate = T;
    else if (w === '明天') dueDate = addDaysStr(T, 1);
    else if (w === '后天') dueDate = addDaysStr(T, 2);
    else if (w === '大后天') dueDate = addDaysStr(T, 3);
    else if (/天后/.test(w)) dueDate = addDaysStr(T, parseInt(w, 10));
    else {
      const target = '日一二三四五六'.indexOf(w.slice(-1));
      if (target >= 0) {
        let diff = (target - new Date(T + 'T00:00:00').getDay() + 7) % 7;
        if (diff === 0) diff = 7;
        if (/下/.test(w)) diff += 7;
        dueDate = addDaysStr(T, diff);
      }
    }
  }
  return { title: title || text, dueDate, dueTime, listName, tagNames };
}

/* ---------------- 事件绑定 ---------------- */
function bindEvents() {
  // 原型工具栏
  els.protoGoAuth.addEventListener('click', showAuth);
  els.protoGoApp.addEventListener('click', showApp);
  els.protoGoLanding.addEventListener('click', showLanding);
  els.protoReload.addEventListener('click', () => location.reload());

  // 未登录介绍页入口：登录 → 登录 tab，开始使用/免费开始 → 注册 tab
  els.btnLandingLogin.addEventListener('click', () => { setAuthMode('login'); showAuth(); });
  els.btnLandingLoginHero.addEventListener('click', () => { setAuthMode('login'); showAuth(); });
  els.btnLandingRegister.addEventListener('click', () => { setAuthMode('register'); showAuth(); });
  els.btnLandingCta.addEventListener('click', () => { setAuthMode('register'); showAuth(); });

  // 登录 / 注册（模拟）
  els.tabLogin.addEventListener('click', () => setAuthMode('login'));
  els.tabRegister.addEventListener('click', () => setAuthMode('register'));
  els.authForm.addEventListener('submit', (e) => {
    e.preventDefault();
    if (!els.inputEmail.value.trim()) { els.authError.textContent = '请输入邮箱'; return; }
    if (els.inputPassword.value.length < 6) { els.authError.textContent = '密码至少 6 位'; return; }
    els.authError.textContent = '';
    toast(authMode === 'register' ? '注册成功（原型模拟）' : '登录成功（原型模拟）', 'success');
    showApp();
  });
  els.btnLogout.addEventListener('click', () => { closeSettingsModal(); showAuth(); });
  els.btnEnableNotify.addEventListener('click', () => toast('原型演示：浏览器通知权限请求'));
  els.btnSync.addEventListener('click', () => {
    setSyncStatus('syncing');
    setTimeout(() => { syncTime = new Date(); setSyncStatus('ok'); toast('已同步（原型模拟）', 'success'); }, 700);
  });

  // 搜索（回车触发）
  els.searchInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      const kw = els.searchInput.value.trim();
      if (kw) {
        state.searchKeyword = kw;
        state.view = 'search:' + kw;
      } else {
        state.view = 'myday';
      }
      renderAll();
    }
  });

  // 完成状态过滤 chips
  els.filterChips.querySelectorAll('.filter-chip').forEach((chip) =>
    chip.addEventListener('click', () => {
      state.searchCompleted = chip.dataset.completed;
      renderAll();
    }));

  // 排序菜单
  els.btnSort.addEventListener('click', (e) => {
    e.stopPropagation();
    els.sortMenu.classList.toggle('hidden');
  });
  els.sortMenu.querySelectorAll('[data-sort]').forEach((b) =>
    b.addEventListener('click', () => {
      state.sort = b.dataset.sort;
      els.sortMenu.classList.add('hidden');
      // 原型修正：高亮当前排序项（真实代码暂未同步该高亮）
      els.sortMenu.querySelectorAll('[data-sort]').forEach((x) =>
        x.classList.toggle('active', x.dataset.sort === state.sort));
      renderAll();
    }));
  document.addEventListener('click', () => els.sortMenu.classList.add('hidden'));

  // 点击详情面板以外的空白处隐藏详情；可交互元素（任务行/日历块/按钮/输入等）与弹窗内不触发
  document.addEventListener('click', (e) => {
    if (!state.selectedTaskId) return;
    const t = e.target;
    if (!t || !t.closest) return;
    if (t.closest('#detail-panel')) return;
    if (t.closest('button, input, select, textarea, a, label, #toast, .task-item, .suggestion-item, .cal-chip, .week-task, .cal-cell, .week-slot, .week-allday-cell, .modal-mask, .dropdown-menu, .filter-chip, .nav-item, .list-row, .folder-title, .proto-bar')) return;
    state.selectedTaskId = null;
    renderAll();
  });

  // 清除已完成
  els.btnClearCompleted.addEventListener('click', clearCompleted);

  // 周视图拖选时段：移动扩展选区，松开按区间创建（区间换算成开始/结束时间预填弹窗）
  document.addEventListener('mousemove', (e) => {
    if (!weekSel) return;
    const rows = document.querySelector('.week-rows');
    if (!rows) { weekSel = null; return; }
    const rect = rows.getBoundingClientRect();
    weekSel.cur = Math.max(0, Math.min(23, Math.floor((e.clientY - rect.top) / WEEK_ROW_H)));
    paintWeekSelect();
  });
  document.addEventListener('mouseup', () => {
    if (!weekSel) return;
    const sel = weekSel;
    weekSel = null;
    clearWeekSelect();
    const from = Math.min(sel.anchor, sel.cur);
    const to = Math.max(sel.anchor, sel.cur);
    const start = `${String(from).padStart(2, '0')}:00`;
    const end = to >= 23 ? '23:59' : `${String(to + 1).padStart(2, '0')}:00`;
    openCreateModal(sel.date, start, end);
  });

  // 快速添加：智能语法预览 + 模拟创建（原型内模拟解析日期+时间）
  els.quickAdd.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      const v = els.quickAdd.value.trim();
      els.quickAdd.value = '';
      els.parsePreview.classList.add('hidden');
      if (!v) return;
      const p = protoSmartParse(v);
      // 标签：当前标签视图预填 + 语法解析的标签（命中已有则挂载，未命中则自动新建）
      const tagIds = state.view.startsWith('tag:') ? [state.view.slice(4)] : [];
      p.tagNames.forEach((n) => {
        const hit = [...state.tags.values()].find((g) => !g.deleted && g.name === n);
        const g = hit || createTag(n);
        if (g && !tagIds.includes(g.id)) tagIds.push(g.id);
      });
      // 清单：@清单名
      let listId = state.view.startsWith('list:') ? state.view.slice(5) : null;
      if (p.listName) {
        const match = [...state.lists.values()].find((l) => l.name === p.listName);
        if (match) listId = match.id;
        else toast(`未找到清单“${p.listName}”，任务将归入未归类`, 'error');
      }
      createTask({
        title: p.title,
        listId,
        dueDate: p.dueDate,
        dueTime: p.dueTime,
        myDayDate: state.view === 'myday' ? todayStr() : null,
        tagIds,
      });
      renderAll();
      const bits = [
        p.dueDate ? '截止 ' + fmtDue(p.dueDate) : '',
        p.dueTime ? '时间 ' + p.dueTime : '',
        p.tagNames.length ? '标签 ' + p.tagNames.map((n) => '#' + n).join(' ') : '',
        p.listName ? '清单 ' + p.listName : '',
      ].filter(Boolean).join(' · ');
      toast(bits ? `任务已创建（识别：${bits}）` : '任务已创建（原型演示）', 'success');
    }
  });
  els.quickAdd.addEventListener('input', () => {
    const v = els.quickAdd.value;
    const hasSyntax = /[!！]|今天|明天|后天|周[一二三四五六日天]|星期[一二三四五六日天]|每周|每月|每年|我的一天|#|@|\d+\s*[点:：]/.test(v);
    if (hasSyntax && v.trim()) {
      els.parsePreview.innerHTML = `${ic('sparkles', 'ic-sm')}检测到智能语法，回车后自动识别日期、标签（#标签）与清单（@清单）（原型模拟）`;
      els.parsePreview.classList.remove('hidden');
    } else {
      els.parsePreview.classList.add('hidden');
    }
  });
  // 详细 ⚙：把快速添加栏已输入的标题带入创建弹窗（草稿随之从输入栏移除，避免之后回车重复创建）
  els.btnQuickDetail.addEventListener('click', () => {
    const draft = els.quickAdd.value.trim();
    openCreateModal();
    if (draft) {
      els.createTitle.value = draft;
      els.quickAdd.value = '';
      els.parsePreview.classList.add('hidden');
      els.createTitle.focus();
    }
  });

  // 弹窗：新建任务
  els.createModalClose.addEventListener('click', closeCreateModal);
  els.createCancel.addEventListener('click', closeCreateModal);
  els.createConfirm.addEventListener('click', confirmCreate);
  els.createModal.addEventListener('click', (e) => { if (e.target === els.createModal) closeCreateModal(); });
  els.createTitle.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); confirmCreate(); } });
  // 创建弹窗内添加步骤（回车添加，✕ 删除；不触发“创建任务”）
  els.createStepInput.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    const v = els.createStepInput.value.trim();
    if (!v) return;
    createSteps.push(v);
    els.createStepInput.value = '';
    renderCreateSteps();
  });

  // 弹窗：清单编辑
  els.listModalClose.addEventListener('click', () => els.listModal.classList.add('hidden'));
  els.listEditCancel.addEventListener('click', () => els.listModal.classList.add('hidden'));
  els.listEditConfirm.addEventListener('click', confirmListEdit);
  els.listModal.addEventListener('click', (e) => { if (e.target === els.listModal) els.listModal.classList.add('hidden'); });
  els.btnNewList.addEventListener('click', () => openListModal(null));

  // 弹窗：分组
  els.folderModalClose.addEventListener('click', () => els.folderModal.classList.add('hidden'));
  els.folderCancel.addEventListener('click', () => els.folderModal.classList.add('hidden'));
  els.folderConfirm.addEventListener('click', confirmFolder);
  els.folderName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); confirmFolder(); } });
  els.folderModal.addEventListener('click', (e) => { if (e.target === els.folderModal) els.folderModal.classList.add('hidden'); });
  els.btnNewFolder.addEventListener('click', () => openFolderModal(null));

  // 标签：侧边栏分区折叠 / 管理弹窗 / 详情与新建任务里的标签选择
  els.tagSectionToggle.addEventListener('click', () => els.tagSection.classList.toggle('collapsed'));
  els.btnManageTags.addEventListener('click', openTagModal);
  els.tagModalClose.addEventListener('click', closeTagModal);
  els.tagModalDone.addEventListener('click', closeTagModal);
  els.tagModal.addEventListener('click', (e) => { if (e.target === els.tagModal) closeTagModal(); });
  els.tagNewConfirm.addEventListener('click', confirmNewTag);
  els.tagNewName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); confirmNewTag(); } });
  els.detailTagAdd.addEventListener('click', () => {
    const t = selectedTask();
    if (t) openTagPicker({ taskId: t.id });
  });
  els.createTagAdd.addEventListener('click', () => openTagPicker({ draft: true }));
  els.tagPickerClose.addEventListener('click', closeTagPicker);
  els.tagPickerNew.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); createTagFromPicker(); } });
  // 点击浮层外部关闭
  document.addEventListener('click', (e) => {
    if (els.tagPicker.classList.contains('hidden')) return;
    if (els.tagPicker.contains(e.target)) return;
    if (e.target === els.detailTagAdd || e.target === els.createTagAdd) return;
    if (e.target.closest && e.target.closest('.tag-add-btn')) return;
    closeTagPicker();
  });

  // 弹窗：设置（左侧导航切换 用户信息 / API Key 设置）
  els.btnSettings.addEventListener('click', openSettingsModal);
  els.settingsModalClose.addEventListener('click', closeSettingsModal);
  els.settingsTabAccount.addEventListener('click', () => switchSettingsTab('account'));
  els.settingsTabApikey.addEventListener('click', () => switchSettingsTab('apikey'));
  els.apikeyCreate.addEventListener('click', createApiKey);
  els.apikeyName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); createApiKey(); } });
  els.settingsModal.addEventListener('click', (e) => { if (e.target === els.settingsModal) closeSettingsModal(); });
  els.btnCopyKey.addEventListener('click', copyApiKey);

  // Escape 关闭所有弹窗与详情面板
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    [els.createModal, els.listModal, els.folderModal, els.settingsModal, els.tagModal].forEach((m) => m.classList.add('hidden'));
    closeTagPicker();
    if (state.selectedTaskId) { state.selectedTaskId = null; renderAll(); }
  });

  // 主题切换（右上角图标，三态循环）
  els.btnTheme.addEventListener('click', cycleTheme);

  // 详情面板
  els.btnCloseDetail.addEventListener('click', () => { state.selectedTaskId = null; renderAll(); });
  els.detailStar.addEventListener('click', () => {
    const t = selectedTask(); if (t) toggleStar(t.id);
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
      t.title = els.detailTitle.value.trim();
      touch(t);
      renderAll();
    }
  });
  els.detailNotes.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.notes = els.detailNotes.value || null; touch(t); }
  });
  els.detailList.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.listId = els.detailList.value || null; touch(t); renderAll(); }
  });
  els.detailDue.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.dueDate = els.detailDue.value || null; touch(t); renderAll(); }
  });
  els.detailDueTime.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.dueTime = els.detailDueTime.value || null; touch(t); renderAll(); }
  });
  els.detailDueTimeEnd.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.dueEndTime = els.detailDueTimeEnd.value || null; touch(t); renderAll(); }
  });
  els.detailReminder.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.reminderAt = els.detailReminder.value || null; touch(t); renderAll(); }
  });
  els.detailRepeat.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.repeatType = els.detailRepeat.value; touch(t); renderAll(); }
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
    if (t && els.fileInput.files.length) {
      [...els.fileInput.files].forEach((f) => addAttachment(t.id, f.name, f.size || 131072));
      toast('附件上传完成（原型模拟）', 'success');
    }
    els.fileInput.value = '';
  });
}

/* ---------------- 启动 ---------------- */
(function start() {
  applyTheme();
  seed();
  bindEvents();
  setAuthMode('login');
  setSyncStatus('ok');   // 原型模拟：固定为已同步
  showLanding();         // 原型默认打开未登录介绍页，主界面/登录页可通过左下角工具栏查看
})();
