/* ============================================================
 * CloudTodo Web 原型交互脚本（纯前端模拟 · 无任何网络请求）
 * 基础 DOM 结构与交互行为对齐真实实现 backend/.../static/js/app.js，
 * 免费版核心体验扩展（智能预览、批量、日/议程、设置等）为原型先行能力。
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
  searchFilters: $('search-filters'), searchListFilter: $('search-list-filter'),
  searchTagFilter: $('search-tag-filter'), searchPriorityFilter: $('search-priority-filter'),
  searchCompletedFilter: $('search-completed-filter'), searchFilterClear: $('search-filter-clear'),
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
  settingsTabAppearance: $('settings-tab-appearance'), settingsTabNotifications: $('settings-tab-notifications'),
  settingsTabAccount: $('settings-tab-account'), settingsTabApikey: $('settings-tab-apikey'), settingsTabAbout: $('settings-tab-about'),
  settingsPanelAppearance: $('settings-panel-appearance'), settingsPanelNotifications: $('settings-panel-notifications'),
  settingsPanelAccount: $('settings-panel-account'), settingsPanelApikey: $('settings-panel-apikey'), settingsPanelAbout: $('settings-panel-about'),
  settingsThemeChoices: $('settings-theme-choices'), settingsFontChoices: $('settings-font-choices'),
  settingsSyncStatus: $('settings-sync-status'), settingsAutoSync: $('settings-auto-sync'), btnSettingsSync: $('btn-settings-sync'),
  btnTestNotify: $('btn-test-notify'), notifySound: $('notify-sound'), notifySummary: $('notify-summary'), btnResetDemo: $('btn-reset-demo'),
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
  detailReminder: $('detail-reminder'), detailRepeat: $('detail-repeat'), detailPriority: $('detail-priority'),
  detailNotes: $('detail-notes'), detailSteps: $('detail-steps'), stepInput: $('step-input'),
  detailAttachments: $('detail-attachments'), fileInput: $('file-input'),
  detailDelete: $('detail-delete'), detailMeta: $('detail-meta'),
  detailTags: $('detail-tags'), detailTagAdd: $('detail-tag-add'),
  createModal: $('create-modal'), createModalClose: $('create-modal-close'),
  createTitle: $('create-title'), createList: $('create-list'), createDue: $('create-due'),
  createDueTime: $('create-duetime'), createDueTimeEnd: $('create-duetime-end'),
  createReminder: $('create-reminder'), createRepeat: $('create-repeat'),
  createDateShortcuts: $('create-date-shortcuts'), createReminderShortcuts: $('create-reminder-shortcuts'),
  createReminderHint: $('create-reminder-hint'), createRepeatEnd: $('create-repeat-end'),
  createRepeatEndType: $('create-repeat-end-type'), createRepeatEndDate: $('create-repeat-end-date'),
  createRepeatEndCount: $('create-repeat-end-count'), createPriority: $('create-priority'),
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
  batchBar: $('batch-bar'), batchCount: $('batch-count'), batchCancel: $('batch-cancel'),
  batchModal: $('batch-modal'), batchModalTitle: $('batch-modal-title'), batchModalBody: $('batch-modal-body'),
  batchModalClose: $('batch-modal-close'), batchModalCancel: $('batch-modal-cancel'), batchModalConfirm: $('batch-modal-confirm'),
  toast: $('toast'),
  // 原型工具栏（仅原型有）
  protoGoAuth: $('proto-go-auth'), protoGoApp: $('proto-go-app'), protoGoLanding: $('proto-go-landing'), protoReload: $('proto-reload'),
};

/* ---------------- 常量（与真实 app.js 一致） ---------------- */
const SORT_LABELS = { smart: '智能', due: '截止日期', importance: '重要性', alpha: '名称', created: '创建时间', manual: '手动' };
const PRIORITY_LABELS = { 0: '无', 1: '低', 2: '中', 3: '高' };
const REPEAT_LABELS = { NONE: '不重复', DAILY: '每天', WEEKDAYS: '工作日', WEEKLY: '每周', MONTHLY: '每月', YEARLY: '每年' };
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
let longPressTimer = null;
let longPressTriggered = false;
let createPriorityValue = 0;
let quickDraft = null;          // { raw, cancelled:Set }，快速添加的原始文本与取消的识别项
let batchAction = null;
let batchValue = null;
let batchTagValues = [];

const state = {
  view: 'myday',          // myday | important | planned | calendar | all | completed | trash | list:<id> | search:<kw>
  searchKeyword: '',
  searchCompleted: '',
  searchListId: '',
  searchTagId: '',
  searchPriority: '',
  selectedTaskId: null,
  selectedTaskIds: new Set(),
  batchMode: false,
  sort: 'smart',
  themeMode: 'light',
  fontSize: 'normal',
  notificationsEnabled: false,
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
  [['g1', '工作'], ['g2', '私事'], ['g3', '紧急'], ['g4', '学习'], ['g5', '购物']].forEach(([id, name], i) => {
    state.tags.set(id, { id, name, createdAt: iso(-20 + i, '11:00'), updatedAt: iso(-2, '11:00') });
  });
  // 任务
  const Tk = (id, p) => state.tasks.set(id, Object.assign({
    id, listId: null, title: '', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null,
    important: false, priority: 0, myDayDate: null, completed: false, completedAt: null, repeatType: 'NONE',
    repeatEndType: 'never', repeatEndDate: null, repeatCount: null,
    repeatInterval: 1, deleted: false, sortOrder: 0, tagIds: [],
    createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00'),
  }, p));
  Tk('t1', { title: '整理季度 OKR 评审材料', listId: 'l1', dueDate: T, dueTime: '15:00', dueEndTime: '17:00', reminderAt: iso(0, '14:00'), important: true, priority: 3, myDayDate: T, sortOrder: 10, notes: '重点补充 Q4 增长数据与风险项。', tagIds: ['g1', 'g3'], updatedAt: iso(0, '08:30') });
  Tk('t2', { title: '修复同步冲突时步骤丢失的问题', listId: 'l2', dueDate: T, important: true, priority: 2, myDayDate: T, sortOrder: 20, notes: '复现路径：双端同时编辑同一任务的步骤。', tagIds: ['g1'], updatedAt: iso(0, '08:31') });
  Tk('t3', { title: '回复合作方邮件（合同条款确认）', listId: 'l1', dueDate: D(-1), dueTime: '10:00', dueEndTime: '11:30', important: true, priority: 3, sortOrder: 30, tagIds: ['g1', 'g3'] });
  Tk('t13', { title: '给客户发送项目进度周报', listId: 'l1', important: true, priority: 2, sortOrder: 40, tagIds: ['g1'] });
  Tk('t4', { title: '准备周五周会演示', listId: 'l1', dueDate: D(1), dueTime: '10:00', dueEndTime: '11:00', repeatType: 'WEEKLY', priority: 2, sortOrder: 50, tagIds: ['g1'] });
  Tk('t5', { title: '采购周末露营物资', listId: 'l3', dueDate: D(3), priority: 1, sortOrder: 60, tagIds: ['g2', 'g5'] });
  Tk('t6', { title: '阅读《深入浅出 React》第 5 章', listId: 'l4', dueDate: D(7), dueTime: '21:00', dueEndTime: '22:30', priority: 1, sortOrder: 70, tagIds: ['g2', 'g4'] });
  Tk('t7', { title: '预约年度体检', listId: 'l3', reminderAt: iso(1, '09:00'), priority: 2, myDayDate: T, sortOrder: 80, tagIds: ['g2'] });
  Tk('t8', { title: '写周报', listId: 'l2', completed: true, completedAt: iso(-1, '18:00'), priority: 0, sortOrder: 90, updatedAt: iso(-1, '18:00') });
  Tk('t9', { title: '更新 API 文档 sync 一节', listId: 'l2', completed: true, completedAt: iso(-2, '18:00'), important: true, priority: 2, sortOrder: 100, updatedAt: iso(-2, '18:00') });
  Tk('t10', { title: '缴纳水电费', listId: 'l3', completed: true, completedAt: iso(-3, '18:00'), priority: 1, sortOrder: 110, updatedAt: iso(-3, '18:00') });
  Tk('t11', { title: '旧版原型页面归档', deleted: true, updatedAt: iso(-1, '20:00') });
  Tk('t12', { title: '过期的临时便签', deleted: true, updatedAt: iso(-2, '20:00') });
  // 免费版核心体验补充：覆盖已计划分组、搜索筛选、日历日/议程与批量操作
  Tk('t14', { title: '提交上季度发票归档', listId: 'l1', dueDate: D(-3), dueTime: '16:00', priority: 3, tagIds: ['g1', 'g3'], sortOrder: 120 });
  Tk('t15', { title: '给阳台植物浇水', listId: 'l3', dueDate: T, priority: 0, tagIds: ['g2'], sortOrder: 130 });
  Tk('t16', { title: '整理英语学习笔记', listId: 'l4', dueDate: D(1), dueTime: '20:00', dueEndTime: '21:00', repeatType: 'WEEKDAYS', repeatEndType: 'count', repeatCount: 12, priority: 1, tagIds: ['g4'], sortOrder: 140 });
  Tk('t17', { title: '完成移动端适配评审', listId: 'l1', dueDate: D(2), dueTime: '14:00', dueEndTime: '15:30', priority: 3, tagIds: ['g1', 'g3'], sortOrder: 150 });
  Tk('t18', { title: '周末看一场电影', listId: 'l3', dueDate: D(5), priority: 0, tagIds: ['g2', 'g5'], sortOrder: 160 });
  Tk('t19', { title: '备份项目资料到移动硬盘', listId: 'l2', dueDate: D(9), priority: 2, tagIds: ['g1'], sortOrder: 170 });
  Tk('t20', { title: '今天完成任务清单检查', listId: 'l2', completed: true, completedAt: iso(0, '09:10'), priority: 0, tagIds: ['g1'], sortOrder: 180, updatedAt: iso(0, '09:10') });
  Tk('t21', { title: '回复产品群消息', listId: 'l1', completed: true, completedAt: iso(-4, '17:20'), priority: 1, tagIds: ['g1'], sortOrder: 190, updatedAt: iso(-4, '17:20') });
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
    tasks = liveTasks().filter((t) => {
      const list = state.lists.get(t.listId);
      const tagText = (t.tagIds || []).map((id) => (state.tags.get(id) || {}).name || '').join(' ');
      return (t.title || '').toLowerCase().includes(kw) ||
        (t.notes || '').toLowerCase().includes(kw) ||
        (list ? list.name.toLowerCase().includes(kw) : false) ||
        tagText.toLowerCase().includes(kw);
    });
    if (state.searchListId) tasks = tasks.filter((t) => t.listId === state.searchListId);
    if (state.searchTagId) tasks = tasks.filter((t) => (t.tagIds || []).includes(state.searchTagId));
    if (state.searchPriority !== '') tasks = tasks.filter((t) => Number(t.priority || 0) === Number(state.searchPriority));
    if (state.searchCompleted) {
      const want = state.searchCompleted === 'true';
      tasks = tasks.filter((t) => !!t.completed === want);
    }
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

/* ---------------- 展示辅助 ---------------- */
function escapeRegExp(s) {
  return String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function highlightText(text) {
  const raw = text == null ? '' : String(text);
  if (!state.searchKeyword || !state.view.startsWith('search:')) return escapeHtml(raw);
  const re = new RegExp(`(${escapeRegExp(state.searchKeyword)})`, 'gi');
  return raw.split(re).map((part, i) => i % 2 ? `<mark>${escapeHtml(part)}</mark>` : escapeHtml(part)).join('');
}

function listOfTask(t) { return t && t.listId ? state.lists.get(t.listId) : null; }
function listColor(t) { return (listOfTask(t) || {}).color || 'var(--text-3)'; }
function listDot(t) { return `<span class="list-dot" style="background:${listColor(t)}"></span>`; }

function priorityChip(t) {
  const p = Number(t.priority || 0);
  if (!p) return '';
  return `<span class="task-chip priority-${p}">${ic('flag', 'ic-sm')}${PRIORITY_LABELS[p]}</span>`;
}

function emptyStateHtml(icon, title, sub, actionLabel, action) {
  return `<div class="empty-state">
    <span class="empty-state-icon">${ic(icon, 'ic-xl')}</span>
    <div class="empty-state-title">${escapeHtml(title)}</div>
    <div class="empty-state-sub">${escapeHtml(sub)}</div>
    ${actionLabel ? `<button class="btn btn-outline" data-empty-action="${action}" type="button">${escapeHtml(actionLabel)}</button>` : ''}
  </div>`;
}

function completedGroupLabel(dateStr) {
  const today = todayStr();
  if (dateStr === today) return '今天完成';
  if (dateStr === addDaysStr(today, -1)) return '昨天完成';
  const d = new Date((dateStr || today) + 'T00:00:00');
  if (isNaN(d)) return '更早完成';
  return `${d.getMonth() + 1}月${d.getDate()}日完成`;
}

function groupCompleted(tasks) {
  const groups = new Map();
  tasks.forEach((t) => {
    const key = (t.completedAt || t.updatedAt || '').slice(0, 10) || todayStr();
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(t);
  });
  return [...groups.entries()].sort((a, b) => b[0].localeCompare(a[0]));
}

function plannedGroups(tasks) {
  const today = todayStr();
  const tomorrow = addDaysStr(today, 1);
  const weekEnd = addDaysStr(today, new Date(today + 'T00:00:00').getDay() === 0 ? 0 : 7 - new Date(today + 'T00:00:00').getDay());
  const groups = [
    { key: 'overdue', label: '逾期', tasks: [] },
    { key: 'today', label: '今天', tasks: [] },
    { key: 'tomorrow', label: '明天', tasks: [] },
    { key: 'week', label: '本周', tasks: [] },
    { key: 'later', label: '以后', tasks: [] },
  ];
  tasks.forEach((t) => {
    if (!t.dueDate) return;
    const key = t.dueDate < today ? 'overdue' : t.dueDate === today ? 'today' : t.dueDate === tomorrow ? 'tomorrow' : t.dueDate <= weekEnd ? 'week' : 'later';
    groups.find((g) => g.key === key).tasks.push(t);
  });
  groups.forEach((g) => g.tasks.sort((a, b) =>
    (a.dueDate || '').localeCompare(b.dueDate || '') || (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99')));
  return groups.filter((g) => g.tasks.length);
}

/* ---------------- 渲染 ---------------- */
function renderAll() {
  renderSidebar();
  renderMain();
  renderDetail();
  renderBatchBar();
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

function renderSearchFilters() {
  const visible = state.view.startsWith('search:');
  els.searchFilters.classList.toggle('hidden', !visible);
  if (!visible) return;
  const lists = [...state.lists.values()];
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.searchListFilter.innerHTML = '<option value="">全部清单</option>' +
    lists.map((l) => `<option value="${l.id}">${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  els.searchTagFilter.innerHTML = '<option value="">全部标签</option>' +
    tags.map((g) => `<option value="${g.id}"># ${escapeHtml(g.name)}</option>`).join('');
  els.searchListFilter.value = state.searchListId;
  els.searchTagFilter.value = state.searchTagId;
  els.searchPriorityFilter.value = state.searchPriority;
  els.searchCompletedFilter.value = state.searchCompleted;
}

function renderMain() {
  els.viewTitle.textContent = viewTitleText();
  renderSearchFilters();

  // 日历视图：独立渲染月 / 周 / 日 / 议程网格
  if (state.view === 'calendar') {
    if (!calAnchor) initCalToday();
    const all = calendarTasks();
    let n;
    if (calView === 'week') {
      const ws = calWeekStart();
      n = all.filter((t) => t.dueDate >= ws && t.dueDate <= addDaysStr(ws, 6)).length;
    } else if (calView === 'day') {
      n = all.filter((t) => t.dueDate === calAnchor).length;
    } else if (calView === 'agenda') {
      n = all.filter((t) => t.dueDate >= calAnchor && t.dueDate <= addDaysStr(calAnchor, 29)).length;
    } else {
      n = all.filter((t) => (t.dueDate || '').startsWith(calMonthKey())).length;
    }
    const hints = {
      month: '点击空白格新建，拖拽任务可改期',
      week: '点击或拖选时段新建，拖拽任务可改期/改时间',
      day: '点击小时段新建，拖拽任务可改期/改时间',
      agenda: '展示未来 30 天议程，点击任务查看详情',
    };
    els.viewSubtitle.textContent = `${n} 个任务 · ${hints[calView]}`;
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
  if (state.view.startsWith('search:')) subtitle = `找到 ${tasks.length} 个任务 · ${open.length} 个未完成`;
  els.viewSubtitle.textContent = subtitle;
  els.btnClearCompleted.style.display = (state.view === 'completed') ? 'inline-flex' : 'none';
  els.btnSortLabel.textContent = SORT_LABELS[state.sort] || '智能';
  els.filterChips.querySelectorAll('.filter-chip').forEach((chip) => {
    chip.classList.toggle('active', chip.dataset.completed === state.searchCompleted);
  });

  let html = '';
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
      myday: ['sun', '今天还没有安排任务', '添加一个任务，或把建议区的任务加入“我的一天”', '添加任务', 'create'],
      important: ['star', '没有重要任务', '点击任务右侧的星标，或新建一条重要任务', '新建任务', 'create'],
      planned: ['calendar-check', '没有已计划的任务', '给任务设置截止日期，就会按逾期、今天、明天、本周和以后分组', '新建计划', 'create'],
      completed: ['check-circle', '还没有完成的任务', '勾选任务进入批量模式，在批量栏点击“完成”', '查看所有任务', 'all'],
      trash: ['trash', '回收站是空的', '删除的任务会先进入回收站，可随时恢复', '返回所有任务', 'all'],
      all: ['inbox', '还没有任务', '从上方快速添加，或打开详细弹窗安排日期、提醒和步骤', '添加任务', 'create'],
    };
    let tip = tips[state.view];
    if (!tip && state.view.startsWith('tag:')) tip = ['hash', '这个标签还没有任务', '新建任务时选择该标签，或使用 #标签 快速添加', '新建任务', 'create'];
    if (!tip && state.view.startsWith('list:')) tip = ['folder', '这个清单还是空的', '新建一条任务，开始整理这个清单', '新建任务', 'create'];
    if (!tip && state.view.startsWith('search:')) tip = ['search', '没有找到匹配的任务', '试试更短的关键词，或清除清单、标签、优先级与状态筛选', '清除筛选', 'clear-search'];
    html += emptyStateHtml(tip[0], tip[1], tip[2], tip[3], tip[4]);
    els.taskList.innerHTML = html;
    bindTaskListEvents();
    return;
  }

  const row = (t) => {
    const steps = stepsOfTask(t.id);
    const doneSteps = steps.filter((s) => s.completed).length;
    const atts = attachmentsOfTask(t.id);
    const list = listOfTask(t);
    const chips = [];
    if (t.dueDate) chips.push(`<span class="task-chip ${dueClass(t.dueDate)}">${ic('calendar', 'ic-sm')}${fmtDue(t.dueDate)}${t.dueTime ? ' ' + t.dueTime + (t.dueEndTime ? '–' + t.dueEndTime : '') : ''}</span>`);
    if (list) chips.push(`<span class="task-chip list-chip">${listDot(t)}<span>${highlightText(list.name)}</span></span>`);
    (t.tagIds || []).forEach((gid) => {
      const g = state.tags.get(gid);
      if (g && !g.deleted) chips.push(`<span class="task-chip tag">${ic('hash', 'ic-hash')}${highlightText(g.name)}</span>`);
    });
    if (t.priority) chips.push(priorityChip(t));
    if (t.reminderAt) chips.push(`<span class="task-chip">${ic('bell', 'ic-sm')}${fmtReminder(t.reminderAt)}</span>`);
    if (t.repeatType && t.repeatType !== 'NONE') chips.push(`<span class="task-chip">${ic('repeat', 'ic-sm')}${REPEAT_LABELS[t.repeatType] || '重复'}</span>`);
    if (steps.length) chips.push(`<span class="task-chip steps">${ic('list-checks', 'ic-sm')}${doneSteps}/${steps.length}</span>`);
    if (atts.length) chips.push(`<span class="task-chip steps">${ic('paperclip', 'ic-sm')}${atts.length}</span>`);
    if (t.deleted) chips.push('<span class="task-chip deleted-chip">已删除</span>');
    const draggable = (!state.batchMode && state.view !== 'trash' && state.view !== 'completed') ? 'draggable="true"' : '';
    const batchSelected = state.selectedTaskIds.has(t.id);
    return `<div class="task-item ${t.completed ? 'completed' : ''} ${state.selectedTaskId === t.id ? 'selected' : ''} ${state.batchMode ? 'batch-mode' : ''} ${batchSelected ? 'batch-selected' : ''}" data-id="${t.id}" ${draggable}>
      <button class="task-check" data-act="select" title="${state.batchMode ? '选择/取消选择' : '点击进入批量模式'}" aria-label="${state.batchMode ? '选择任务' : '进入批量模式'}"></button>
      <div class="task-main">
        <div class="task-title" title="${escapeHtml(t.title)}">${highlightText(t.title)}</div>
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

  if (state.view === 'completed') {
    groupCompleted(done).forEach(([date, list]) => {
      html += `<div class="task-group-title">${completedGroupLabel(date)} (${list.length})</div>${list.map(row).join('')}`;
    });
  } else {
    if (state.view === 'planned') {
      plannedGroups(open).forEach((g) => {
        html += `<div class="task-group-title">${g.label} (${g.tasks.length})</div>${g.tasks.map(row).join('')}`;
      });
    } else {
      html += open.map(row).join('');
    }
    if (done.length) {
      groupCompleted(done).forEach(([date, list]) => {
        html += `<div class="task-group-title">${completedGroupLabel(date)} (${list.length})</div>${list.map(row).join('')}`;
      });
    }
  }
  els.taskList.innerHTML = html;
  bindTaskListEvents();
}

function bindTaskListEvents() {
  els.taskList.querySelectorAll('.task-item').forEach((el) => {
    const id = el.dataset.id;
    el.addEventListener('click', (e) => {
      if (longPressTriggered) {
        longPressTriggered = false;
        e.stopPropagation();
        return;
      }
      const actEl = e.target.closest ? e.target.closest('[data-act]') : null;
      const act = actEl ? actEl.dataset.act : null;
      if (act === 'select') {
        e.stopPropagation();
        if (!state.batchMode) enterBatchMode(id);
        else toggleBatchSelect(id);
        return;
      }
      if (state.batchMode) {
        e.stopPropagation();
        toggleBatchSelect(id);
        return;
      }
      if (act === 'star') { e.stopPropagation(); toggleStar(id); return; }
      if (act === 'restore') { e.stopPropagation(); restoreTask(id); return; }
      if (act === 'permanent') { e.stopPropagation(); permanentDeleteTask(id); return; }
      state.selectedTaskId = id;
      renderAll();
    });
    // 长按任务行进入批量模式（鼠标与触屏统一使用 Pointer Events）
    el.addEventListener('pointerdown', (e) => {
      if (e.button !== 0 || state.batchMode) return;
      if (e.target.closest && e.target.closest('button, a, input, select, textarea')) return;
      clearTimeout(longPressTimer);
      longPressTimer = setTimeout(() => {
        longPressTriggered = true;
        enterBatchMode(id);
        if (navigator.vibrate) navigator.vibrate(20);
        setTimeout(() => { longPressTriggered = false; }, 800);
      }, 550);
    });
    ['pointerup', 'pointerleave', 'pointercancel'].forEach((evt) =>
      el.addEventListener(evt, () => clearTimeout(longPressTimer)));
    el.addEventListener('contextmenu', (e) => e.preventDefault());
    el.addEventListener('dragstart', (e) => {
      if (state.batchMode) { e.preventDefault(); return; }
      dragTaskId = id;
      el.classList.add('dragging');
    });
    el.addEventListener('dragend', () => {
      el.classList.remove('dragging');
      dragTaskId = null;
    });
    el.addEventListener('dragover', (e) => {
      if (state.batchMode) return;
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
  els.taskList.querySelectorAll('[data-empty-action]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      const action = b.dataset.emptyAction;
      if (action === 'create') openCreateModal();
      else if (action === 'all') { state.view = 'all'; renderAll(); }
      else if (action === 'clear-search') { clearSearchFilters(); renderAll(); }
    }));
}

/* ---------------- 批量模式 ---------------- */
function enterBatchMode(id) {
  state.batchMode = true;
  state.selectedTaskId = null;
  state.selectedTaskIds = new Set(id ? [id] : []);
  renderAll();
}

function exitBatchMode() {
  state.batchMode = false;
  state.selectedTaskIds.clear();
  closeBatchModal();
  renderAll();
}

function toggleBatchSelect(id) {
  if (!state.tasks.has(id)) return;
  if (state.selectedTaskIds.has(id)) state.selectedTaskIds.delete(id);
  else state.selectedTaskIds.add(id);
  renderAll();
}

function renderBatchBar() {
  els.batchBar.classList.toggle('hidden', !state.batchMode);
  const n = state.selectedTaskIds.size;
  els.batchCount.textContent = `已选 ${n} 项`;
  els.batchBar.querySelectorAll('[data-batch]').forEach((b) => { b.disabled = n === 0; });
}

function batchSelectedTasks() {
  return [...state.selectedTaskIds].map((id) => state.tasks.get(id)).filter(Boolean);
}

function completeBatch() {
  const tasks = batchSelectedTasks();
  if (!tasks.length) return;
  tasks.forEach((t) => { t.completed = true; t.completedAt = new Date().toISOString().slice(0, 19); touch(t); });
  toast(`已完成 ${tasks.length} 个任务`, 'success');
  exitBatchMode();
}

function deleteBatch() {
  const tasks = batchSelectedTasks();
  if (!tasks.length) return;
  if (!confirm(`确定删除选中的 ${tasks.length} 个任务吗？可在回收站恢复。`)) return;
  tasks.forEach((t) => { t.deleted = true; touch(t); });
  toast(`已将 ${tasks.length} 个任务移入回收站`, 'success');
  exitBatchMode();
}

function openBatchModal(action) {
  const tasks = batchSelectedTasks();
  if (!tasks.length) return;
  batchAction = action;
  batchValue = null;
  batchTagValues = [];
  if (action === 'move') {
    els.batchModalTitle.textContent = `移动 ${tasks.length} 个任务`;
    const lists = [...state.lists.values()];
    els.batchModalBody.innerHTML = `<div class="batch-option-list">
      <button class="batch-option" data-batch-value="" type="button">${ic('inbox', 'ic-sm')}未归类</button>
      ${lists.map((l) => `<button class="batch-option" data-batch-value="${l.id}" type="button">${listDot({ listId: l.id })}<span>${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</span></button>`).join('')}
    </div>`;
    els.batchModalConfirm.textContent = '移动';
  } else if (action === 'priority') {
    els.batchModalTitle.textContent = `设置优先级（${tasks.length} 个任务）`;
    els.batchModalBody.innerHTML = `<div class="batch-option-list">
      ${[0, 1, 2, 3].map((p) => `<button class="batch-option" data-batch-value="${p}" type="button">${ic('flag', 'ic-sm')}<span>${PRIORITY_LABELS[p]}</span></button>`).join('')}
    </div>`;
    els.batchModalConfirm.textContent = '应用';
  } else if (action === 'tag') {
    els.batchModalTitle.textContent = `添加标签（${tasks.length} 个任务）`;
    const tags = [...state.tags.values()].filter((g) => !g.deleted);
    els.batchModalBody.innerHTML = tags.length
      ? `<div class="batch-tag-grid">${tags.map((g) => `<button class="batch-tag-option" data-batch-tag="${g.id}" type="button"># ${escapeHtml(g.name)}</button>`).join('')}</div><div class="settings-note">可多选，确认后为所选任务追加标签，不移除已有标签。</div>`
      : '<div class="settings-note">还没有标签，请先在侧边栏标签管理中新建。</div>';
    els.batchModalConfirm.textContent = '添加';
  }
  els.batchModalBody.querySelectorAll('[data-batch-value]').forEach((b) =>
    b.addEventListener('click', () => {
      batchValue = b.dataset.batchValue;
      els.batchModalBody.querySelectorAll('[data-batch-value]').forEach((x) => x.classList.toggle('active', x === b));
    }));
  els.batchModalBody.querySelectorAll('[data-batch-tag]').forEach((b) =>
    b.addEventListener('click', () => {
      const id = b.dataset.batchTag;
      const i = batchTagValues.indexOf(id);
      if (i >= 0) batchTagValues.splice(i, 1);
      else batchTagValues.push(id);
      b.classList.toggle('active', batchTagValues.includes(id));
    }));
  els.batchModal.classList.remove('hidden');
}

function closeBatchModal() {
  els.batchModal.classList.add('hidden');
  batchAction = null;
  batchValue = null;
  batchTagValues = [];
}

function confirmBatchModal() {
  const tasks = batchSelectedTasks();
  if (!tasks.length) { closeBatchModal(); return; }
  if (batchAction === 'move') {
    if (batchValue === null) { toast('请选择目标清单', 'error'); return; }
    tasks.forEach((t) => { t.listId = batchValue || null; touch(t); });
    toast(`已移动 ${tasks.length} 个任务`, 'success');
  } else if (batchAction === 'priority') {
    if (batchValue === null) { toast('请选择优先级', 'error'); return; }
    tasks.forEach((t) => { t.priority = Number(batchValue); touch(t); });
    toast(`已设置 ${tasks.length} 个任务的优先级`, 'success');
  } else if (batchAction === 'tag') {
    if (!batchTagValues.length) { toast('请至少选择一个标签', 'error'); return; }
    tasks.forEach((t) => {
      t.tagIds = [...new Set((t.tagIds || []).concat(batchTagValues))];
      touch(t);
    });
    toast(`已为 ${tasks.length} 个任务添加标签`, 'success');
  }
  closeBatchModal();
  exitBatchMode();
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
    <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
    ${time ? `<span class="cal-chip-time">${time}</span>` : ''}
    <span class="cal-chip-title"><span class="cal-chip-title-text">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span></span>
  </div>`;
}

/** 日历工具栏：标题 + 月/周/日/议程切换 + 前后导航 */
function calToolbarHtml(titleText) {
  const labels = {
    month: ['上一个月', '下一个月'],
    week: ['上一周', '下一周'],
    day: ['前一天', '后一天'],
    agenda: ['前 30 天', '后 30 天'],
  };
  const [prevLabel, nextLabel] = labels[calView];
  return `
    <div class="calendar-toolbar">
      <div class="calendar-title">${titleText}</div>
      <div class="calendar-actions">
        <div class="cal-view-switch" role="group" aria-label="日历视图切换">
          ${[['month', '月'], ['week', '周'], ['day', '日'], ['agenda', '议程']].map(([key, label]) =>
            `<button type="button" class="cal-view-btn ${calView === key ? 'active' : ''}" data-calview="${key}">${label}</button>`).join('')}
        </div>
        <button class="icon-btn" data-cal="prev" title="${prevLabel}">${ic('chevron-left')}</button>
        <button class="btn btn-text" data-cal="today">今天</button>
        <button class="icon-btn" data-cal="next" title="${nextLabel}">${ic('chevron-right')}</button>
      </div>
    </div>`;
}

function renderCalendar() {
  if (calView === 'week') renderWeekGrid();
  else if (calView === 'day') renderDayGrid();
  else if (calView === 'agenda') renderAgenda();
  else renderMonthGrid();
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
      style="top:${top}px;left:calc(${lane * 100 / laneCount}% + 1px);width:calc(${100 / laneCount}% - 3px);height:${height}px;border-left-color:${listColor(t)}"
      title="${escapeHtml(t.title)}">
      <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
      <span class="cal-chip-title"><span class="cal-chip-title-text">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span></span>
    </div>`;
  }).join('');
}

/** 日视图：全天任务 + 24 小时时间轴 + 按起止时间定位的事件块 */
function renderDayGrid() {
  const date = calAnchor;
  const today = todayStr();
  const tasks = calendarTasks().filter((t) => t.dueDate === date);
  const allDay = tasks.filter((t) => !t.dueTime);
  const timed = tasks.filter((t) => t.dueTime);
  const d = new Date(date + 'T00:00:00');
  const weekday = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()];
  let html = calToolbarHtml(`${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 · 周${weekday}`);
  html += `<div class="day-calendar">
    <div class="day-allday">
      <div class="day-allday-label">全天</div>
      <div class="day-allday-cell" data-date="${date}" title="点击新建全天任务">
        ${byStartTime([...allDay]).map((t) => calChip(t, true)).join('') || '<span class="empty-inline">无全天任务</span>'}
      </div>
    </div>
    <div class="day-timeline-wrap">
      <div class="day-gutter">${Array.from({ length: 24 }, (_, h) => `<span class="day-gutter-label" style="top:${h * WEEK_ROW_H}px">${String(h).padStart(2, '0')}:00</span>`).join('')}</div>
      <div class="day-timeline">
        ${Array.from({ length: 24 }, (_, h) => `<div class="day-hour-row"><div class="day-slot" data-date="${date}" data-hour="${h}" title="点击新建 ${String(h).padStart(2, '0')}:00 任务"></div></div>`).join('')}
        <div class="day-events">${dayEventsHtml(timed)}</div>
        ${date === today ? `<div class="day-now-line" style="top:${Math.round((new Date().getHours() * 60 + new Date().getMinutes()) / 60 * WEEK_ROW_H)}px"></div>` : ''}
      </div>
    </div>
  </div>`;
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

function dayEventsHtml(tasks) {
  const startMin = (t) => toMin(t.dueTime);
  const endMin = (t) => t.dueEndTime && toMin(t.dueEndTime) > startMin(t) ? toMin(t.dueEndTime) : startMin(t) + 60;
  const sorted = [...tasks].sort((a, b) => startMin(a) - startMin(b) || endMin(b) - endMin(a));
  const laneEnds = [];
  const placed = sorted.map((t) => {
    let lane = laneEnds.findIndex((end) => end <= startMin(t));
    if (lane === -1) { lane = laneEnds.length; laneEnds.push(0); }
    laneEnds[lane] = endMin(t);
    return { t, lane };
  });
  const laneCount = Math.max(1, laneEnds.length);
  return placed.map(({ t, lane }) => {
    const top = Math.round(startMin(t) / 60 * WEEK_ROW_H);
    const height = Math.max(Math.round((endMin(t) - startMin(t)) / 60 * WEEK_ROW_H) - 2, 22);
    return `<div class="day-event ${t.completed ? 'completed' : ''}" data-id="${t.id}" draggable="true"
      style="top:${top}px;left:calc(${lane * 100 / laneCount}% + 2px);width:calc(${100 / laneCount}% - 5px);height:${height}px;border-left-color:${listColor(t)}"
      title="${escapeHtml(t.title)}">
      <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
      <span class="day-event-main"><span class="day-event-time">${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}</span><span class="day-event-title">${escapeHtml(t.title)}</span></span>
    </div>`;
  }).join('');
}

/** 议程视图：从锚点起 30 天，按日期分组 */
function renderAgenda() {
  const start = calAnchor;
  const end = addDaysStr(start, 29);
  const tasks = calendarTasks().filter((t) => t.dueDate >= start && t.dueDate <= end);
  const byDate = new Map();
  tasks.forEach((t) => {
    if (!byDate.has(t.dueDate)) byDate.set(t.dueDate, []);
    byDate.get(t.dueDate).push(t);
  });
  byDate.forEach((arr) => byStartTime(arr));
  let html = calToolbarHtml(fmtWeekRange(start, end));
  if (!tasks.length) {
    html += `<div class="agenda-view">${emptyStateHtml('calendar', '这段时间还没有议程', '切换月份查看，或为任务设置截止日期', '新建任务', 'create')}</div>`;
  } else {
    html += '<div class="agenda-view">';
    [...byDate.entries()].sort((a, b) => a[0].localeCompare(b[0])).forEach(([date, list]) => {
      const d = new Date(date + 'T00:00:00');
      const isToday = date === todayStr();
      const label = isToday ? '今天' : date === addDaysStr(todayStr(), 1) ? '明天' : ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
      html += `<section class="agenda-day">
        <div class="agenda-date ${isToday ? 'today' : ''}"><strong>${d.getMonth() + 1}/${d.getDate()}</strong><span>${label}</span></div>
        <div class="agenda-items">
          ${list.map((t) => {
            const listInfo = listOfTask(t);
            return `<button class="agenda-item ${t.completed ? 'completed' : ''}" data-id="${t.id}" type="button">
              <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
              <span class="agenda-time">${t.dueTime || '全天'}${t.dueEndTime ? '–' + t.dueEndTime : ''}</span>
              <span class="agenda-title">${t.important ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
              ${listInfo ? `<span class="agenda-list">${listDot(t)}<span>${escapeHtml(listInfo.name)}</span></span>` : ''}
            </button>`;
          }).join('')}
          <button class="btn btn-text" data-agenda-create="${date}" type="button">${ic('plus', 'ic-sm')}添加当日任务</button>
        </div>
      </section>`;
    });
    html += '</div>';
  }
  els.taskList.innerHTML = html;
  bindCalendarEvents();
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
  // 月 / 周 / 日 / 议程切换
  els.taskList.querySelectorAll('[data-calview]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      if (b.dataset.calview === calView) return;
      calView = b.dataset.calview;
      if (calView === 'week' && calMonthKey() === todayStr().slice(0, 7)) initCalToday();
      renderAll();
    }));
  // 前后导航：月 ±1 月，周 ±7 天，日 ±1 天，议程 ±30 天
  els.taskList.querySelectorAll('[data-cal]').forEach((b) =>
    b.addEventListener('click', () => {
      if (b.dataset.cal === 'prev') {
        if (calView === 'week') calAnchor = addDaysStr(calAnchor, -7);
        else if (calView === 'day') calAnchor = addDaysStr(calAnchor, -1);
        else if (calView === 'agenda') calAnchor = addDaysStr(calAnchor, -30);
        else {
          const [y, m] = calMonthKey().split('-').map(Number);
          const nm = m === 1 ? 12 : m - 1;
          calAnchor = `${m === 1 ? y - 1 : y}-${String(nm).padStart(2, '0')}-01`;
        }
      } else if (b.dataset.cal === 'next') {
        if (calView === 'week') calAnchor = addDaysStr(calAnchor, 7);
        else if (calView === 'day') calAnchor = addDaysStr(calAnchor, 1);
        else if (calView === 'agenda') calAnchor = addDaysStr(calAnchor, 30);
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
  // 任务 chip / 日视图事件 / 议程项：点击开详情，拖拽改期/改时间
  els.taskList.querySelectorAll('.cal-chip, .day-event, .agenda-item').forEach((el) => {
    el.addEventListener('click', (e) => {
      e.stopPropagation();
      state.selectedTaskId = el.dataset.id;
      renderAll();
    });
    if (!el.classList.contains('agenda-item')) {
      el.addEventListener('dragstart', () => { dragTaskId = el.dataset.id; el.classList.add('dragging'); });
      el.addEventListener('dragend', () => { el.classList.remove('dragging'); dragTaskId = null; });
    }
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
  // 周/日视图全天格：点击新建全天任务；拖入改为全天（清除时间）
  els.taskList.querySelectorAll('.week-allday-cell, .day-allday-cell').forEach((cell) => {
    cell.addEventListener('click', () => openCreateModal(cell.dataset.date));
    cell.addEventListener('dragover', (e) => { e.preventDefault(); cell.classList.add('drag-over'); });
    cell.addEventListener('dragleave', () => cell.classList.remove('drag-over'));
    cell.addEventListener('drop', (e) => {
      e.preventDefault();
      cell.classList.remove('drag-over');
      handleCalendarDrop(cell.dataset.date, null);
    });
  });
  // 周视图小时槽：拖入改期；点击/拖选创建由 bindWeekSelect 接管
  els.taskList.querySelectorAll('.week-slot').forEach((slot) => {
    slot.addEventListener('dragover', (e) => { e.preventDefault(); slot.classList.add('drag-over'); });
    slot.addEventListener('dragleave', () => slot.classList.remove('drag-over'));
    slot.addEventListener('drop', (e) => {
      e.preventDefault();
      slot.classList.remove('drag-over');
      handleCalendarDrop(slot.dataset.date, `${String(slot.dataset.hour).padStart(2, '0')}:00`);
    });
  });
  // 日视图小时槽：点击新建 1 小时任务，拖入改期/改时间
  els.taskList.querySelectorAll('.day-slot').forEach((slot) => {
    const start = `${String(slot.dataset.hour).padStart(2, '0')}:00`;
    const end = slot.dataset.hour === '23' ? '23:59' : `${String(Number(slot.dataset.hour) + 1).padStart(2, '0')}:00`;
    slot.addEventListener('click', () => openCreateModal(slot.dataset.date, start, end));
    slot.addEventListener('dragover', (e) => { e.preventDefault(); slot.classList.add('drag-over'); });
    slot.addEventListener('dragleave', () => slot.classList.remove('drag-over'));
    slot.addEventListener('drop', (e) => {
      e.preventDefault();
      slot.classList.remove('drag-over');
      handleCalendarDrop(slot.dataset.date, start);
    });
  });
  // 议程视图快捷新建与统一空态操作
  els.taskList.querySelectorAll('[data-agenda-create]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openCreateModal(b.dataset.agendaCreate); }));
  els.taskList.querySelectorAll('[data-empty-action]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openCreateModal(); }));
  if (calView === 'week') bindWeekSelect();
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
  els.detailPriority.value = String(t.priority || 0);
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
  t.completedAt = t.completed ? new Date().toISOString().slice(0, 19) : null;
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
    important: false, priority: 0, myDayDate: null, completed: false, completedAt: null, repeatType: 'NONE',
    repeatEndType: 'never', repeatEndDate: null, repeatCount: null,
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

/* ---------------- 设置弹窗（外观 / 提醒 / 账号与同步 / API Key / 关于） ---------------- */
function openSettingsModal() {
  switchSettingsTab('appearance');
  applyTheme();
  els.apikeyName.value = '';
  closeApikeyCreatedBox();
  els.settingsModal.classList.remove('hidden');
  renderApikeyList();
}

function switchSettingsTab(tab) {
  const tabs = ['appearance', 'notifications', 'account', 'apikey', 'billing', 'about'];
  tabs.forEach((key) => {
    const nav = $(`settings-tab-${key}`);
    const panel = $(`settings-panel-${key}`);
    if (nav) nav.classList.toggle('active', key === tab);
    if (panel) panel.classList.toggle('hidden', key !== tab);
  });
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
function nextWeekDate() {
  const day = new Date(todayStr() + 'T00:00:00').getDay();
  return addDaysStr(todayStr(), (8 - day) % 7 || 7);
}

function setCreatePriority(value) {
  createPriorityValue = Number(value) || 0;
  els.createPriority.querySelectorAll('[data-priority]').forEach((b) =>
    b.classList.toggle('active', Number(b.dataset.priority) === createPriorityValue));
}

function updateCreateDateShortcuts() {
  const value = els.createDue.value;
  els.createDateShortcuts.querySelectorAll('[data-date-shortcut]').forEach((b) => {
    const key = b.dataset.dateShortcut;
    const active = key === 'today' ? value === todayStr()
      : key === 'tomorrow' ? value === addDaysStr(todayStr(), 1)
      : key === 'nextweek' ? value === nextWeekDate() : false;
    b.classList.toggle('active', active);
  });
}

function reminderBaseDate() {
  const date = els.createDue.value || todayStr();
  const time = els.createDueTime.value || '09:00';
  return new Date(`${date}T${time}:00`);
}

function formatLocalInput(d) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function applyReminderShortcut(key) {
  if (key === 'custom') { els.createReminder.focus(); return; }
  const base = reminderBaseDate();
  const offset = key === '5min' ? 5 * 60 * 1000 : key === '1hour' ? 60 * 60 * 1000 : key === '1day' ? 24 * 60 * 60 * 1000 : 0;
  els.createReminder.value = formatLocalInput(new Date(base.getTime() - offset));
  updateCreateReminderShortcuts();
  updateCreateReminderHint();
}

function updateCreateReminderShortcuts() {
  const value = els.createReminder.value;
  const base = reminderBaseDate().getTime();
  const current = value ? new Date(value).getTime() : NaN;
  const offsets = { ontime: 0, '5min': 5 * 60 * 1000, '1hour': 60 * 60 * 1000, '1day': 24 * 60 * 60 * 1000 };
  els.createReminderShortcuts.querySelectorAll('[data-reminder-shortcut]').forEach((b) => {
    const key = b.dataset.reminderShortcut;
    b.classList.toggle('active', key !== 'custom' && current === base - offsets[key]);
  });
}

function updateCreateReminderHint() {
  els.createReminderHint.textContent = els.createReminder.value
    ? `将在 ${fmtReminder(els.createReminder.value)} 提醒（本地 mock）`
    : els.createDue.value || els.createDueTime.value
      ? '可选择快捷提醒，或自定义具体时间。'
      : '选择日期和时间后，可快速设置提醒。';
}

function updateRepeatEndFields() {
  const repeating = els.createRepeat.value !== 'NONE';
  els.createRepeatEnd.classList.toggle('hidden', !repeating);
  const type = els.createRepeatEndType.value;
  els.createRepeatEndDate.classList.toggle('hidden', type !== 'date');
  els.createRepeatEndCount.classList.toggle('hidden', type !== 'count');
}

function openCreateModal(dueDate, dueTime, dueEndTime, prefill) {
  // 打开创建弹窗时收起右侧详情（一次只呈现一个面板）
  state.selectedTaskId = null;
  renderDetail();
  const lists = [...state.lists.values()];
  els.createList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${l.id}">${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  if (prefill && prefill.listId) els.createList.value = prefill.listId;
  else if (state.view.startsWith('list:')) els.createList.value = state.view.slice(5);
  els.createTitle.value = prefill ? (prefill.title || '') : '';
  els.createDue.value = dueDate || (prefill && prefill.dueDate) || '';
  els.createDueTime.value = dueTime || (prefill && prefill.dueTime) || '';
  els.createDueTimeEnd.value = dueEndTime || (prefill && prefill.dueEndTime) || '';
  els.createReminder.value = prefill && prefill.reminderAt ? prefill.reminderAt.slice(0, 16) : '';
  els.createRepeat.value = prefill && prefill.repeatType ? prefill.repeatType : 'NONE';
  els.createRepeatEndType.value = prefill && prefill.repeatEndType ? prefill.repeatEndType : 'never';
  els.createRepeatEndDate.value = prefill && prefill.repeatEndDate ? prefill.repeatEndDate : '';
  els.createRepeatEndCount.value = prefill && prefill.repeatCount ? prefill.repeatCount : 10;
  setCreatePriority(prefill && prefill.priority ? prefill.priority : 0);
  els.createImportant.checked = !!(prefill && prefill.important);
  els.createMyday.checked = prefill && prefill.myDayDate ? true : state.view === 'myday';
  els.createNotes.value = prefill && prefill.notes ? prefill.notes : '';
  createSteps = prefill && prefill.steps ? prefill.steps.slice() : [];
  els.createStepInput.value = '';
  createTags = prefill && prefill.tagIds ? prefill.tagIds.slice() : [];
  if (!prefill && state.view.startsWith('tag:')) createTags = [state.view.slice(4)];
  renderCreateSteps();
  renderCreateTags();
  updateCreateDateShortcuts();
  updateCreateReminderShortcuts();
  updateCreateReminderHint();
  updateRepeatEndFields();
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
  if (els.createDueTime.value && els.createDueTimeEnd.value && toMin(els.createDueTimeEnd.value) <= toMin(els.createDueTime.value)) {
    toast('结束时间需要晚于开始时间', 'error');
    els.createDueTimeEnd.focus();
    return;
  }
  const repeatEndType = els.createRepeat.value === 'NONE' ? 'never' : els.createRepeatEndType.value;
  const t = createTask({
    title,
    listId: els.createList.value || null,
    dueDate: els.createDue.value || null,
    dueTime: els.createDueTime.value || null,
    dueEndTime: els.createDueTimeEnd.value || null,
    reminderAt: els.createReminder.value || null,
    repeatType: els.createRepeat.value || 'NONE',
    repeatEndType,
    repeatEndDate: repeatEndType === 'date' ? (els.createRepeatEndDate.value || null) : null,
    repeatCount: repeatEndType === 'count' ? (Number(els.createRepeatEndCount.value) || null) : null,
    priority: createPriorityValue,
    important: els.createImportant.checked,
    myDayDate: els.createMyday.checked ? todayStr() : null,
    notes: els.createNotes.value || null,
    tagIds: createTags.slice(),
  });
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
  document.documentElement.setAttribute('data-font-size', state.fontSize);
  const mode = THEME_MODES.find((m) => m.key === state.themeMode) || THEME_MODES[0];
  els.btnTheme.innerHTML = ic(mode.icon);
  els.btnTheme.title = `主题：${mode.label}（点击切换：跟随系统 → 浅色 → 深色）`;
  els.settingsThemeChoices.querySelectorAll('[data-theme-mode]').forEach((b) =>
    b.classList.toggle('active', b.dataset.themeMode === state.themeMode));
  els.settingsFontChoices.querySelectorAll('[data-font-size]').forEach((b) =>
    b.classList.toggle('active', b.dataset.fontSize === state.fontSize));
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
  els.settingsSyncStatus.textContent = els.syncText.textContent;
}

function mockSync() {
  setSyncStatus('syncing');
  setTimeout(() => { syncTime = new Date(); setSyncStatus('ok'); toast('已同步（原型模拟）', 'success'); }, 700);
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

/* ---------------- 快速添加智能语法（纯本地解析，可预览 / 可取消） ----------------
 * 日期→截止日期、时间→任务时间、#标签→标签、@清单→清单、!→星标、重复词→重复规则。
 * 输入框始终保留原文；取消某个识别 chip 后，该语法会保留在任务标题中。
 */
function parseSmartDate(text) {
  if (/^\d{4}-\d{1,2}-\d{1,2}$/.test(text)) {
    const [y, m, d] = text.split('-').map(Number);
    return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
  }
  if (text === '今天') return todayStr();
  if (text === '明天') return addDaysStr(todayStr(), 1);
  if (text === '后天') return addDaysStr(todayStr(), 2);
  if (text === '大后天') return addDaysStr(todayStr(), 3);
  if (text === '下周') return nextWeekDate();
  const days = text.match(/^(\d+)\s*天后$/);
  if (days) return addDaysStr(todayStr(), Number(days[1]));
  const week = text.match(/^(下)?(?:周|星期)([一二三四五六日天])$/);
  if (week) {
    const target = '日一二三四五六'.indexOf(week[2]);
    let diff = (target - new Date(todayStr() + 'T00:00:00').getDay() + 7) % 7;
    if (diff === 0) diff = 7;
    if (week[1]) diff += 7;
    return addDaysStr(todayStr(), diff);
  }
  return null;
}

function parseSmartTime(text) {
  const colon = text.match(/(\d{1,2})[:：](\d{1,2})/);
  const point = text.match(/(\d{1,2})点(半|\d{1,2})?/);
  if (!colon && !point) return null;
  let h = Number(colon ? colon[1] : point[1]);
  let m = colon ? Number(colon[2]) : point[2] === '半' ? 30 : point[2] ? Number(point[2]) : 0;
  const hasPeriod = /上午|早上|下午|晚上/.test(text);
  // 中文待办语境里裸“3点 / 3点半”通常指下午；显式“上午 / 早上”仍按上午处理。
  if (!hasPeriod && point && h >= 1 && h <= 6) h += 12;
  if (/(下午|晚上)/.test(text) && h < 12) h += 12;
  if (/(上午|早上)/.test(text) && h === 12) h = 0;
  if (h > 23 || m > 59) return null;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

function parseSmartRepeat(text) {
  if (text === '每天') return 'DAILY';
  if (text === '工作日') return 'WEEKDAYS';
  if (text.startsWith('每周')) return 'WEEKLY';
  if (text === '每月') return 'MONTHLY';
  if (text === '每年') return 'YEARLY';
  return 'NONE';
}

function protoSmartParse(text, cancelled) {
  const raw = String(text || '');
  const patterns = [
    { type: 'tag', re: /#([^\s#]+)/g },
    { type: 'list', re: /@([^\s@]+)/g },
    { type: 'star', re: /[!！]/g },
    { type: 'repeat', re: /工作日|每天|每周[一二三四五六日天]?|每月|每年/g },
    { type: 'date', re: /大后天|后天|明天|今天|(?:下)?周[一二三四五六日天]|(?:下)?星期[一二三四五六日天]|\d+\s*天后|\d{4}-\d{1,2}-\d{1,2}|下周/g },
    { type: 'time', re: /(?:上午|早上|下午|晚上)?\s*\d{1,2}[:：]\d{1,2}|(?:上午|早上|下午|晚上)?\s*\d{1,2}点(?:半|\d{1,2}分?)?/g },
  ];
  const found = [];
  patterns.forEach((pattern, priority) => {
    let m;
    while ((m = pattern.re.exec(raw))) {
      found.push({ type: pattern.type, text: m[0], start: m.index, end: m.index + m[0].length, priority, match: m });
    }
  });
  found.sort((a, b) => a.start - b.start || a.priority - b.priority || b.end - a.end);
  const tokens = [];
  let lastEnd = -1;
  found.forEach((item) => {
    if (item.start < lastEnd) return;
    let value = null;
    let label = item.text;
    if (item.type === 'tag') { value = item.match[1]; label = `#${value}`; }
    else if (item.type === 'list') { value = item.match[1]; label = `@${value}`; }
    else if (item.type === 'star') { value = true; label = '星标'; }
    else if (item.type === 'repeat') { value = parseSmartRepeat(item.text); label = REPEAT_LABELS[value] || item.text; }
    else if (item.type === 'date') { value = parseSmartDate(item.text); label = value ? fmtDue(value) : item.text; }
    else if (item.type === 'time') { value = parseSmartTime(item.text); label = value || item.text; }
    if (item.type === 'time' && !value) return;
    const token = { id: `${item.type}:${item.start}:${item.text}`, type: item.type, text: item.text, start: item.start, end: item.end, value, label };
    tokens.push(token);
    lastEnd = item.end;
  });
  const active = tokens.filter((t) => !(cancelled && cancelled.has(t.id)));
  let title = '';
  let cursor = 0;
  active.forEach((t) => { title += raw.slice(cursor, t.start) + ' '; cursor = t.end; });
  title += raw.slice(cursor);
  title = title.replace(/\s+/g, ' ').trim();
  const first = (type) => active.find((t) => t.type === type);
  const date = first('date');
  const time = first('time');
  const list = first('list');
  const repeat = first('repeat');
  return {
    title,
    dueDate: date ? date.value : null,
    dueTime: time ? time.value : null,
    listName: list ? list.value : null,
    tagNames: active.filter((t) => t.type === 'tag').map((t) => t.value),
    important: active.some((t) => t.type === 'star'),
    repeatType: repeat ? repeat.value : 'NONE',
    tokens: active,
  };
}

function quickParse() {
  const raw = els.quickAdd.value;
  if (!quickDraft || quickDraft.raw !== raw) quickDraft = { raw, cancelled: new Set() };
  return protoSmartParse(raw, quickDraft.cancelled);
}

function renderQuickPreview() {
  const raw = els.quickAdd.value;
  if (!raw.trim()) {
    els.parsePreview.classList.add('hidden');
    els.parsePreview.innerHTML = '';
    quickDraft = null;
    return;
  }
  const p = quickParse();
  if (!p.tokens.length) {
    els.parsePreview.classList.add('hidden');
    els.parsePreview.innerHTML = '';
    return;
  }
  const icons = { date: 'calendar', time: 'clock', tag: 'hash', list: 'folder', star: 'star', repeat: 'repeat' };
  const names = { date: '日期', time: '时间', tag: '标签', list: '清单', star: '星标', repeat: '重复' };
  els.parsePreview.innerHTML = `
    <span class="parse-preview-head">${ic('sparkles', 'ic-sm')}已识别</span>
    <span class="parse-token-list">${p.tokens.map((t) => `
      <button class="parse-token" data-parse-cancel="${escapeHtml(t.id)}" type="button" title="取消${names[t.type]}识别，恢复原文">
        ${ic(icons[t.type], 'ic-sm')}${names[t.type]} · ${escapeHtml(t.label)}<span class="parse-token-cancel">${ic('x', 'ic-sm')}</span>
      </button>`).join('')}</span>
    <span class="parse-title-preview">任务标题：<strong>${escapeHtml(p.title || '（仅包含语法，请输入标题）')}</strong> · 点击 chip 可取消识别，回车创建</span>`;
  els.parsePreview.classList.remove('hidden');
  els.parsePreview.querySelectorAll('[data-parse-cancel]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.preventDefault();
      quickDraft.cancelled.add(b.dataset.parseCancel);
      renderQuickPreview();
      els.quickAdd.focus();
    }));
}

function resolveQuickTags(names) {
  const ids = state.view.startsWith('tag:') ? [state.view.slice(4)] : [];
  names.forEach((name) => {
    const hit = [...state.tags.values()].find((g) => !g.deleted && g.name === name);
    const g = hit || createTag(name);
    if (g && !ids.includes(g.id)) ids.push(g.id);
  });
  return ids;
}

function resolveQuickList(name) {
  let listId = state.view.startsWith('list:') ? state.view.slice(5) : null;
  if (name) {
    const match = [...state.lists.values()].find((l) => l.name === name);
    if (match) return match.id;
    toast(`未找到清单“${name}”，任务将归入未归类`, 'error');
    return null;
  }
  return listId;
}

function submitQuickAdd() {
  const raw = els.quickAdd.value.trim();
  if (!raw) return;
  const p = quickParse();
  if (!p.title) { toast('识别后没有任务标题，请补充内容或取消部分识别', 'error'); return; }
  createTask({
    title: p.title,
    listId: resolveQuickList(p.listName),
    dueDate: p.dueDate,
    dueTime: p.dueTime,
    repeatType: p.repeatType,
    important: p.important,
    myDayDate: state.view === 'myday' ? todayStr() : null,
    tagIds: resolveQuickTags(p.tagNames),
  });
  els.quickAdd.value = '';
  quickDraft = null;
  els.parsePreview.classList.add('hidden');
  els.parsePreview.innerHTML = '';
  renderAll();
  const bits = [
    p.dueDate ? '截止 ' + fmtDue(p.dueDate) : '',
    p.dueTime ? '时间 ' + p.dueTime : '',
    p.tagNames.length ? '标签 ' + p.tagNames.map((n) => '#' + n).join(' ') : '',
    p.listName ? '清单 ' + p.listName : '',
    p.important ? '星标' : '',
    p.repeatType !== 'NONE' ? '重复 ' + REPEAT_LABELS[p.repeatType] : '',
  ].filter(Boolean).join(' · ');
  toast(bits ? `任务已创建（识别：${bits}）` : '任务已创建（原型演示）', 'success');
}

function clearSearchFilters() {
  state.searchListId = '';
  state.searchTagId = '';
  state.searchPriority = '';
  state.searchCompleted = '';
  renderSearchFilters();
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
  els.btnEnableNotify.addEventListener('click', () => {
    state.notificationsEnabled = !state.notificationsEnabled;
    els.btnEnableNotify.textContent = state.notificationsEnabled ? '已开启' : '开启';
    toast(state.notificationsEnabled ? '任务提醒已开启（原型模拟）' : '任务提醒已关闭', state.notificationsEnabled ? 'success' : '');
  });
  els.notifySound.addEventListener('change', () => toast(`提醒声音已${els.notifySound.checked ? '开启' : '关闭'}（原型模拟）`));
  els.notifySummary.addEventListener('change', () => toast(`每日摘要已${els.notifySummary.checked ? '开启' : '关闭'}（原型模拟）`));
  els.btnTestNotify.addEventListener('click', () => toast('测试提醒：你有一条今天 15:00 的任务', 'success'));
  els.btnSync.addEventListener('click', mockSync);
  els.btnSettingsSync.addEventListener('click', mockSync);
  els.settingsAutoSync.addEventListener('change', () => toast(`自动同步已${els.settingsAutoSync.checked ? '开启' : '关闭'}（原型模拟）`));
  els.btnResetDemo.addEventListener('click', () => location.reload());

  // 搜索（回车触发）+ 清单 / 标签 / 优先级 / 完成状态筛选
  els.searchInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      const kw = els.searchInput.value.trim();
      if (kw) {
        state.searchKeyword = kw;
        state.view = 'search:' + kw;
      } else {
        state.view = 'myday';
        clearSearchFilters();
      }
      renderAll();
    }
  });
  els.searchListFilter.addEventListener('change', () => { state.searchListId = els.searchListFilter.value; renderAll(); });
  els.searchTagFilter.addEventListener('change', () => { state.searchTagId = els.searchTagFilter.value; renderAll(); });
  els.searchPriorityFilter.addEventListener('change', () => { state.searchPriority = els.searchPriorityFilter.value; renderAll(); });
  els.searchCompletedFilter.addEventListener('change', () => { state.searchCompleted = els.searchCompletedFilter.value; renderAll(); });
  els.searchFilterClear.addEventListener('click', () => { clearSearchFilters(); renderAll(); });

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
    if (t.closest('button, input, select, textarea, a, label, #toast, .task-item, .suggestion-item, .cal-chip, .week-task, .day-event, .agenda-item, .cal-cell, .week-slot, .day-slot, .week-allday-cell, .day-allday-cell, .modal-mask, .dropdown-menu, .filter-chip, .nav-item, .list-row, .folder-title, .proto-bar, .batch-bar')) return;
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

  // 快速添加：实时识别预览 + chip 取消 + 回车按剩余识别创建
  els.quickAdd.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); submitQuickAdd(); }
  });
  els.quickAdd.addEventListener('input', () => {
    quickDraft = { raw: els.quickAdd.value, cancelled: new Set() };
    renderQuickPreview();
  });
  // 详细：把当前识别结果带入完整弹窗，取消的语法仍保留在标题中
  els.btnQuickDetail.addEventListener('click', () => {
    const draft = els.quickAdd.value.trim();
    if (!draft) { openCreateModal(); return; }
    const p = quickParse();
    openCreateModal(p.dueDate, p.dueTime, null, {
      title: p.title,
      listId: p.listName ? resolveQuickList(p.listName) : (state.view.startsWith('list:') ? state.view.slice(5) : null),
      tagIds: resolveQuickTags(p.tagNames),
      important: p.important,
      repeatType: p.repeatType,
    });
    els.quickAdd.value = '';
    quickDraft = null;
    els.parsePreview.classList.add('hidden');
    els.parsePreview.innerHTML = '';
  });

  // 弹窗：新建任务
  els.createModalClose.addEventListener('click', closeCreateModal);
  els.createCancel.addEventListener('click', closeCreateModal);
  els.createConfirm.addEventListener('click', confirmCreate);
  els.createModal.addEventListener('click', (e) => { if (e.target === els.createModal) closeCreateModal(); });
  els.createTitle.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); confirmCreate(); } });
  els.createDateShortcuts.querySelectorAll('[data-date-shortcut]').forEach((b) =>
    b.addEventListener('click', () => {
      const key = b.dataset.dateShortcut;
      if (key === 'today') els.createDue.value = todayStr();
      else if (key === 'tomorrow') els.createDue.value = addDaysStr(todayStr(), 1);
      else if (key === 'nextweek') els.createDue.value = nextWeekDate();
      else { els.createDue.focus(); return; }
      updateCreateDateShortcuts();
      updateCreateReminderShortcuts();
      updateCreateReminderHint();
    }));
  els.createDue.addEventListener('change', () => {
    updateCreateDateShortcuts();
    updateCreateReminderShortcuts();
    updateCreateReminderHint();
  });
  els.createDueTime.addEventListener('change', () => {
    updateCreateReminderShortcuts();
    updateCreateReminderHint();
  });
  els.createReminderShortcuts.querySelectorAll('[data-reminder-shortcut]').forEach((b) =>
    b.addEventListener('click', () => applyReminderShortcut(b.dataset.reminderShortcut)));
  els.createReminder.addEventListener('change', () => {
    updateCreateReminderShortcuts();
    updateCreateReminderHint();
  });
  els.createRepeat.addEventListener('change', updateRepeatEndFields);
  els.createRepeatEndType.addEventListener('change', updateRepeatEndFields);
  els.createPriority.querySelectorAll('[data-priority]').forEach((b) =>
    b.addEventListener('click', () => setCreatePriority(b.dataset.priority)));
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

  // 弹窗：设置（外观 / 提醒 / 账号与同步 / API Key / 关于）
  els.btnSettings.addEventListener('click', openSettingsModal);
  els.settingsModalClose.addEventListener('click', closeSettingsModal);
  ['appearance', 'notifications', 'account', 'apikey', 'billing', 'about'].forEach((tab) =>
    $(`settings-tab-${tab}`).addEventListener('click', () => switchSettingsTab(tab)));
  els.settingsThemeChoices.querySelectorAll('[data-theme-mode]').forEach((b) =>
    b.addEventListener('click', () => {
      state.themeMode = b.dataset.themeMode;
      applyTheme();
      toast(`主题已切换为「${THEME_MODES.find((m) => m.key === state.themeMode).label}」`);
    }));
  els.settingsFontChoices.querySelectorAll('[data-font-size]').forEach((b) =>
    b.addEventListener('click', () => {
      state.fontSize = b.dataset.fontSize;
      applyTheme();
      toast(`基础字号已切换为「${b.textContent.trim()}」`);
    }));
  els.apikeyCreate.addEventListener('click', createApiKey);
  els.apikeyName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); createApiKey(); } });
  els.settingsModal.addEventListener('click', (e) => { if (e.target === els.settingsModal) closeSettingsModal(); });
  els.btnCopyKey.addEventListener('click', copyApiKey);

  // 批量操作栏与弹窗
  els.batchCancel.addEventListener('click', exitBatchMode);
  els.batchBar.querySelectorAll('[data-batch]').forEach((b) =>
    b.addEventListener('click', () => {
      const action = b.dataset.batch;
      if (action === 'complete') completeBatch();
      else if (action === 'delete') deleteBatch();
      else openBatchModal(action);
    }));
  els.batchModalClose.addEventListener('click', closeBatchModal);
  els.batchModalCancel.addEventListener('click', closeBatchModal);
  els.batchModalConfirm.addEventListener('click', confirmBatchModal);
  els.batchModal.addEventListener('click', (e) => { if (e.target === els.batchModal) closeBatchModal(); });

  // Escape 关闭所有弹窗与详情面板
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    [els.createModal, els.listModal, els.folderModal, els.settingsModal, els.tagModal, els.batchModal].forEach((m) => m.classList.add('hidden'));
    closeTagPicker();
    if (state.batchMode) {
      state.batchMode = false;
      state.selectedTaskIds.clear();
      renderAll();
      return;
    }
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
  els.detailPriority.addEventListener('change', () => {
    const t = selectedTask();
    if (t) { t.priority = Number(els.detailPriority.value); touch(t); renderAll(); }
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
