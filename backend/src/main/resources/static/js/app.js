/* ============================================================
 * CloudTodo Web 端（原生 JS SPA）
 * 功能：账号、智能列表、优先级、完整创建表单、智能语法预览、
 *       月/周/日/议程日历、搜索筛选、批量操作、设置、任务 CRUD、
 *       步骤、附件、提醒与多端增量同步。
 * ============================================================ */
'use strict';

/* ---------------- 状态 ---------------- */
const state = {
  token: localStorage.getItem('ct_token') || null,
  user: null,
  lists: new Map(),       // id -> list
  folders: new Map(),     // id -> folder
  tags: new Map(),        // id -> tag
  tasks: new Map(),       // id -> task
  steps: new Map(),       // id -> step
  attachments: new Map(), // id -> attachment
  habits: new Map(),        // id -> habit
  habitCheckins: new Map(), // id -> habit checkin
  focusSessions: new Map(), // id -> focus session
  feature: null,            // null | focus | habits
  view: 'myday',          // myday | important | planned | calendar | all | completed | trash | list:<id> | tag:<id> | search:<kw>
  searchKeyword: '',
  searchCompleted: '',    // '' | 'false' | 'true'
  searchListId: '',
  searchTagId: '',
  searchPriority: '',
  searchFrom: '',
  searchTo: '',
  selectedTaskId: null,
  selectedTaskIds: new Set(),
  batchMode: false,
  lastSync: localStorage.getItem('ct_last_sync') || null,
  storageType: null,
  online: navigator.onLine,
  themeMode: localStorage.getItem('ct_theme') || 'auto',
  fontSize: localStorage.getItem('ct_font_size') || 'normal',
  notifySound: localStorage.getItem('ct_notify_sound') !== 'false',
  notifySummary: localStorage.getItem('ct_notify_summary') === 'true',
  autoSync: localStorage.getItem('ct_auto_sync') !== 'false',
  sort: localStorage.getItem('ct_sort') || 'smart',
  notifiedReminders: new Set(),  // 已发过浏览器通知的 taskId@reminderAt
};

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
  searchFromFilter: $('search-from-filter'), searchToFilter: $('search-to-filter'),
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
  settingsTabAccount: $('settings-tab-account'), settingsTabApikey: $('settings-tab-apikey'), settingsTabBilling: $('settings-tab-billing'), settingsTabAbout: $('settings-tab-about'),
  settingsPanelAppearance: $('settings-panel-appearance'), settingsPanelNotifications: $('settings-panel-notifications'),
  settingsPanelAccount: $('settings-panel-account'), settingsPanelApikey: $('settings-panel-apikey'), settingsPanelBilling: $('settings-panel-billing'), settingsPanelAbout: $('settings-panel-about'),
  apikeyProBanner: $('apikey-pro-banner'), btnApikeyGotoBilling: $('btn-apikey-goto-billing'),
  billingPlanName: $('billing-plan-name'), billingPlanBadge: $('billing-plan-badge'), billingPlanMeta: $('billing-plan-meta'),
  billingStorageText: $('billing-storage-text'), billingStoragePct: $('billing-storage-pct'),
  billingStorageBar: $('billing-storage-bar'), billingStorageWarn: $('billing-storage-warn'),
  billingRedeemInput: $('billing-redeem-input'), billingRedeemBtn: $('billing-redeem-btn'),
  billingProducts: $('billing-products'), billingLicenses: $('billing-licenses'),
  settingsThemeChoices: $('settings-theme-choices'), settingsFontChoices: $('settings-font-choices'),
  settingsSyncStatus: $('settings-sync-status'), settingsAutoSync: $('settings-auto-sync'), btnSettingsSync: $('btn-settings-sync'),
  btnTestNotify: $('btn-test-notify'), notifySound: $('notify-sound'), notifySummary: $('notify-summary'),
  btnTheme: $('btn-theme'),
  btnEnableNotify: $('btn-enable-notify'),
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
  createRepeatWeekdays: $('create-repeat-weekdays'), createRepeatMonthday: $('create-repeat-monthday'),
  createRepeatDayOfMonth: $('create-repeat-day-of-month'),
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
};

let authMode = 'login';
let listEditId = null;        // 正在编辑的清单 id（null = 新建）
let folderEditId = null;      // 正在编辑的分组 id（null = 新建）
let listEditIcon = '';
let listEditColor = '';
let dragTaskId = null;        // 拖拽中的任务 id
let createSteps = [];         // 创建弹窗中的草稿步骤
let createTags = [];          // 创建弹窗中的草稿标签 id
let createPriorityValue = 0;
let createWeekdays = [];
let quickDraft = null;        // { raw, cancelled:Set }，取消的识别项仍保留在标题中
let searchTimer = null;
let longPressTimer = null;
let longPressTriggered = false;
let batchAction = null;
let batchValue = null;
let batchTagValues = [];
let calAnchor = null;         // 日历锚点日期 YYYY-MM-DD
let calView = 'month';        // month | week | day | agenda
let weekSel = null;           // 周视图拖选状态 { date, anchor, cur }
const modalFocus = new WeakMap();
let tagPickerReturnFocus = null;

const SORT_LABELS = { smart: '智能', due: '截止日期', importance: '重要性', alpha: '名称', created: '创建时间', manual: '手动' };
const PRIORITY_LABELS = { 0: '无', 1: '低', 2: '中', 3: '高' };
const PRIORITY_NAMES = { NONE: 0, LOW: 1, MEDIUM: 2, HIGH: 3 };
const REPEAT_LABELS = { NONE: '不重复', DAILY: '每天', WEEKDAYS: '工作日', WEEKLY: '每周', MONTHLY: '每月', YEARLY: '每年' };
const THEME_MODES = [
  { key: 'auto', icon: 'monitor', label: '跟随系统' },
  { key: 'light', icon: 'sun', label: '浅色' },
  { key: 'dark', icon: 'moon', label: '深色' },
];
const COLORS = ['#2564cf', '#107c10', '#d13438', '#ffb900', '#8764b8', '#00b7c3', '#e86a92', '#7a7574', '#ca5010', '#038387'];

/* ---------------- 工具 ---------------- */
function escapeHtml(s) {
  if (s == null) return '';
  return String(s).replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[c]));
}

/** 所有插入 HTML 属性的动态值统一转义，避免引号或标签突破属性边界。 */
function attr(value) {
  return escapeHtml(value);
}

/** 清单颜色只接受 #rgb / #rrggbb，其他值统一回退。 */
function safeColor(value) {
  return typeof value === 'string' && /^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$/.test(value)
    ? value
    : 'var(--text-3)';
}

/** 内联 SVG 图标（精灵在 index.html，stroke/fill 由 CSS 继承 currentColor） */
function ic(name, cls = 'ic') {
  return `<svg class="${cls}"><use href="#i-${name}"></use></svg>`;
}

/** 优先级统一归一化：兼容 NONE/LOW/MEDIUM/HIGH 与 0/1/2/3。 */
function priorityOf(task) {
  const raw = task && task.priority;
  const n = typeof raw === 'string' && raw.trim() !== '' && Number.isNaN(Number(raw))
    ? (PRIORITY_NAMES[raw.toUpperCase()] ?? 0)
    : Number(raw || 0);
  const normalized = Math.max(0, Math.min(3, n || 0));
  return normalized || (task && task.important ? 3 : 0);
}

function priorityName(value) {
  const n = typeof value === 'string' && Number.isNaN(Number(value))
    ? (PRIORITY_NAMES[value.toUpperCase()] ?? 0)
    : Number(value || 0);
  return ['NONE', 'LOW', 'MEDIUM', 'HIGH'][Math.max(0, Math.min(3, n || 0))];
}

function isImportant(task) {
  return !!task && (!!task.important || priorityOf(task) === 3);
}

function priorityChip(task) {
  const p = priorityOf(task);
  if (!p) return '';
  const bars = [1, 2, 3].map((n) => `<i class="${n <= p ? '' : 'muted'}"></i>`).join('');
  return `<span class="task-chip priority-${p}">${ic('flag', 'ic-sm')}${PRIORITY_LABELS[p]}<span class="priority-bars">${bars}</span></span>`;
}

function listOfTask(task) {
  return task && task.listId ? state.lists.get(task.listId) : null;
}

function listColor(task) {
  const list = listOfTask(task);
  return safeColor(list && list.color);
}

function listDot(task) {
  return `<span class="list-dot" style="background:${listColor(task)}"></span>`;
}

function repeatWeekdaysOf(task) {
  const raw = task && task.repeatWeekdays;
  if (Array.isArray(raw)) return raw.map(Number).filter((n) => n >= 1 && n <= 7);
  return String(raw || '').split(/[,，\s]+/).map(Number).filter((n) => n >= 1 && n <= 7);
}

function effectiveRepeatType(task) {
  const type = task && task.repeatType ? task.repeatType : 'NONE';
  return type === 'WEEKDAYS' ? 'DAILY' : type;
}

function isWorkdayRepeat(task) {
  if (!task) return false;
  if (task.repeatType === 'WEEKDAYS') return true;
  const days = repeatWeekdaysOf(task);
  return task.repeatType === 'DAILY' && days.length === 5 && [1, 2, 3, 4, 5].every((d) => days.includes(d));
}

function repeatDescription(task) {
  const type = effectiveRepeatType(task);
  if (type === 'NONE') return '';
  let label = isWorkdayRepeat(task) ? '工作日' : REPEAT_LABELS[type] || '重复';
  if (type === 'WEEKLY') {
    const days = repeatWeekdaysOf(task);
    if (days.length) label += ' ' + days.map((d) => '一二三四五六日'[d - 1]).join('、');
  }
  if (type === 'MONTHLY' && task.repeatDayOfMonth) label += ` ${task.repeatDayOfMonth} 日`;
  if (task.repeatUntil) label += `，至 ${task.repeatUntil}`;
  else if (task.repeatCount) label += `，共 ${task.repeatCount} 次`;
  return label;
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

function fmtTime(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function nextWeekDate() {
  const day = new Date(todayStr() + 'T00:00:00').getDay();
  return addDaysStr(todayStr(), (8 - day) % 7 || 7);
}

function formatLocalInput(d) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function escapeRegExp(s) {
  return String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function highlightText(text) {
  const raw = text == null ? '' : String(text);
  const kw = state.view.startsWith('search:') ? state.searchKeyword.trim() : '';
  if (!kw) return escapeHtml(raw);
  const re = new RegExp(`(${escapeRegExp(kw)})`, 'gi');
  return raw.split(re).map((part, i) => i % 2 ? `<mark>${escapeHtml(part)}</mark>` : escapeHtml(part)).join('');
}

function emptyStateHtml(icon, title, sub, actionLabel, action) {
  return `<div class="empty-state">
    <span class="empty-state-icon">${ic(icon, 'ic-xl')}</span>
    <div class="empty-state-title">${escapeHtml(title)}</div>
    <div class="empty-state-sub">${escapeHtml(sub)}</div>
    ${actionLabel ? `<button class="btn btn-outline" data-empty-action="${attr(action)}" type="button">${escapeHtml(actionLabel)}</button>` : ''}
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
  const day = new Date(today + 'T00:00:00').getDay();
  const weekEnd = addDaysStr(today, day === 0 ? 0 : 7 - day);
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
    const group = groups.find((g) => g.key === key);
    if (group) group.tasks.push(t);
  });
  groups.forEach((g) => g.tasks.sort((a, b) =>
    (a.dueDate || '').localeCompare(b.dueDate || '') ||
    (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') ||
    compareSmart(a, b)));
  return groups.filter((g) => g.tasks.length);
}

let toastTimer = null;
function toast(msg, type = '') {
  els.toast.textContent = msg;
  els.toast.className = 'toast ' + type;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.add('hidden'), 2600);
}

/** 弹窗统一管理初始焦点与关闭后的焦点恢复。 */
function showModal(modal, initialFocus) {
  if (!modal || !modal.classList.contains('hidden')) return;
  modalFocus.set(modal, document.activeElement);
  modal.classList.remove('hidden');
  const target = initialFocus || modal.querySelector('input, select, textarea, button');
  setTimeout(() => { if (target && target.focus) target.focus(); }, 0);
}

function hideModal(modal) {
  if (!modal || modal.classList.contains('hidden')) return;
  modal.classList.add('hidden');
  const previous = modalFocus.get(modal);
  modalFocus.delete(modal);
  if (previous && previous.focus) previous.focus();
}

function visibleModal() {
  return [els.createModal, els.listModal, els.folderModal, els.settingsModal, els.tagModal, els.batchModal,
    $('focus-settings-modal'), $('focus-end-modal'), $('habit-modal')]
    .find((modal) => modal && !modal.classList.contains('hidden'));
}

/* ---------------- API ---------------- */
async function api(path, opts = {}) {
  const headers = Object.assign({}, opts.headers || {});
  if (state.token) headers['Authorization'] = 'Bearer ' + state.token;
  if (opts.body && !(opts.body instanceof FormData)) headers['Content-Type'] = 'application/json';
  const resp = await fetch(path, Object.assign({}, opts, { headers }));
  // 登录/注册的 401 是凭据校验失败，保留后端错误信息交由表单展示；其余 401 才清除登录态
  if (resp.status === 401 && path !== '/api/auth/login' && path !== '/api/auth/register') {
    logout(false);
    showAuthView();
    throw new Error('登录已过期，请重新登录');
  }
  if (resp.status === 204) return null;
  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) {
    const err = new Error(data.message || ('请求失败 ' + resp.status));
    err.status = resp.status;
    err.code = data.code || null;
    throw err;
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
  (data.folders || []).forEach((f) => upsert(state.folders, f));
  (data.tags || []).forEach((g) => {
    if (g.deleted) state.tags.delete(g.id);
    else upsert(state.tags, g);
  });
  (data.tasks || []).forEach((t) => {
    upsert(state.tasks, t);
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
  (data.habits || []).forEach((h) => upsert(state.habits, h));
  (data.habitCheckins || []).forEach((c) => upsert(state.habitCheckins, c));
  (data.focusSessions || []).forEach((s) => upsert(state.focusSessions, s));
  pruneSearchFilters();
}

function setSyncStatus(status) {
  els.syncDot.className = 'sync-dot ' + (status === 'ok' ? 'ok' : status === 'syncing' ? 'syncing' : status === 'offline' ? 'offline' : '');
  els.syncText.textContent =
    status === 'syncing' ? '同步中…' :
    status === 'offline' ? '离线（等待网络）' :
    status === 'ok' ? `已同步 ${fmtTime(state.lastSync)}` : '等待同步…';
  if (els.settingsSyncStatus) els.settingsSyncStatus.textContent = els.syncText.textContent;
}

function applyTaskDtos(tasks) {
  (tasks || []).forEach((t) => {
    upsert(state.tasks, t);
    (t.steps || []).forEach((s) => {
      if (s.deleted) state.steps.delete(s.id);
      else upsert(state.steps, s);
    });
  });
}

async function syncNow(showErrors = false, forceFull = false) {
  if (!state.online) { setSyncStatus('offline'); return; }
  setSyncStatus('syncing');
  try {
    // 页面刷新后内存缓存已清空，首次同步必须全量拉取
    const since = (!forceFull && state.lastSync) ? encodeURIComponent(state.lastSync) : 'epoch';
    const data = await api('/api/sync/changes?since=' + since);
    applySync(data);
    state.lastSync = data.serverTime;
    localStorage.setItem('ct_last_sync', data.serverTime);
    setSyncStatus('ok');
    renderAll();
    maybeSendDailySummary();
  } catch (e) {
    setSyncStatus('offline');
    if (showErrors) toast('同步失败: ' + e.message, 'error');
  }
}

/* ---------------- 本地查询 ---------------- */
function liveTasks() {
  return [...state.tasks.values()].filter((t) => !t.deleted && !t.purged);
}

function matchesSearch(task) {
  const kw = state.searchKeyword.trim().toLowerCase();
  if (kw && !`${task.title || ''}\n${task.notes || ''}`.toLowerCase().includes(kw)) return false;
  if (state.searchListId && task.listId !== state.searchListId) return false;
  if (state.searchTagId && !(task.tagIds || []).includes(state.searchTagId)) return false;
  if (state.searchPriority !== '' && priorityOf(task) !== Number(state.searchPriority)) return false;
  if (state.searchFrom && (!task.dueDate || task.dueDate < state.searchFrom)) return false;
  if (state.searchTo && (!task.dueDate || task.dueDate > state.searchTo)) return false;
  return true;
}

function tasksOfView() {
  const today = todayStr();
  let tasks;
  const view = state.view;
  if (view === 'trash') {
    tasks = [...state.tasks.values()].filter((t) => t.deleted && !t.purged);
  } else if (view === 'myday') {
    tasks = liveTasks().filter((t) =>
      (t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today));
  } else if (view === 'important') {
    tasks = liveTasks().filter((t) => isImportant(t));
  } else if (view === 'planned') {
    tasks = liveTasks().filter((t) => t.dueDate);
  } else if (view === 'all') {
    tasks = liveTasks();
  } else if (view === 'completed') {
    tasks = liveTasks().filter((t) => t.completed);
  } else if (view.startsWith('list:')) {
    const id = view.slice(5);
    tasks = liveTasks().filter((t) => t.listId === id);
  } else if (view.startsWith('tag:')) {
    const id = view.slice(4);
    tasks = liveTasks().filter((t) => (t.tagIds || []).includes(id));
  } else if (view.startsWith('search:')) {
    tasks = liveTasks().filter(matchesSearch);
  } else {
    tasks = liveTasks();
  }
  if (state.searchCompleted && view !== 'trash') {
    const want = state.searchCompleted === 'true';
    tasks = tasks.filter((t) => !!t.completed === want);
  }
  return applyClientSort(tasks);
}

function isMyDayOrDue(task, today = todayStr()) {
  return !!task && ((task.myDayDate && task.myDayDate === today) ||
    (task.dueDate && task.dueDate <= today));
}

function compareSmart(a, b) {
  const today = todayStr();
  return Number(!!a.completed) - Number(!!b.completed) ||
    Number(!isMyDayOrDue(a, today)) - Number(!isMyDayOrDue(b, today)) ||
    priorityOf(b) - priorityOf(a) ||
    (a.dueDate || '9999-12-31').localeCompare(b.dueDate || '9999-12-31') ||
    (a.createdAt || '').localeCompare(b.createdAt || '') ||
    (a.id || '').localeCompare(b.id || '');
}

/** 客户端二次排序，与接口排序语义保持一致并补足稳定的优先级比较。 */
function applyClientSort(tasks) {
  const arr = [...tasks];
  const s = state.sort;
  if (s === 'due') arr.sort((a, b) =>
    (a.dueDate || '9999-12-31').localeCompare(b.dueDate || '9999-12-31') ||
    (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') || compareSmart(a, b));
  else if (s === 'importance') arr.sort((a, b) =>
    priorityOf(b) - priorityOf(a) || Number(!!b.important) - Number(!!a.important) || compareSmart(a, b));
  else if (s === 'alpha') arr.sort((a, b) => (a.title || '').localeCompare(b.title || '', 'zh'));
  else if (s === 'created') arr.sort((a, b) => (a.createdAt || '').localeCompare(b.createdAt || ''));
  else if (s === 'manual') arr.sort((a, b) =>
    (Number.isFinite(a.sortOrder) ? a.sortOrder : 1e9) - (Number.isFinite(b.sortOrder) ? b.sortOrder : 1e9) ||
    (a.createdAt || '').localeCompare(b.createdAt || ''));
  else arr.sort(compareSmart);
  return arr;
}

function suggestions() {
  const today = todayStr();
  return liveTasks().filter((t) => !t.completed &&
    (!t.myDayDate || t.myDayDate > today) &&
    (isImportant(t) || (t.dueDate && t.dueDate <= today)));
}

function stepsOfTask(taskId) {
  return [...state.steps.values()].filter((s) => s.taskId === taskId && !s.deleted);
}

function attachmentsOfTask(taskId) {
  return [...state.attachments.values()].filter((a) => a.taskId === taskId && !a.deleted);
}

function counts() {
  const today = todayStr();
  const tasks = liveTasks();
  return {
    myday: tasks.filter((t) => !t.completed &&
      ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today))).length,
    important: tasks.filter((t) => !t.completed && isImportant(t)).length,
    completed: tasks.filter((t) => t.completed).length,
    trash: [...state.tasks.values()].filter((t) => t.deleted && !t.purged).length,
  };
}

/* ---------------- 渲染 ---------------- */
function renderAll() {
  renderSidebar();
  renderMain();
  renderDetail();
  renderBatchBar();
  scheduleReminderCheck();
  if (window.renderFeatureState) window.renderFeatureState();
}

function setView(view) {
  clearTimeout(searchTimer);
  searchTimer = null;
  state.view = view;
  state.feature = null;
  state.selectedTaskId = null;
  state.batchMode = false;
  state.selectedTaskIds.clear();
  closeBatchModal();
  renderAll();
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
  const navItem = (v, n) => `<button class="nav-item ${state.view === v ? 'active' : ''}" data-view="${attr(v)}" ${state.view === v ? 'aria-current="page"' : ''}>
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
    b.addEventListener('click', () => setView(b.dataset.view)));

  // 底部：已完成 / 回收站
  els.smartNavBottom.innerHTML = navItem('completed', c.completed) + navItem('trash', c.trash);
  els.smartNavBottom.querySelectorAll('.nav-item').forEach((b) =>
    b.addEventListener('click', () => setView(b.dataset.view)));

  // 清单：按分组渲染 + 未分组
  const folders = [...state.folders.values()].filter((f) => !f.deleted)
    .sort((a, b) => (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9) || (a.createdAt || '').localeCompare(b.createdAt || ''));
  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  let html = '';
  const renderList = (l) => {
    const n = liveTasks().filter((t) => t.listId === l.id && !t.completed).length;
    return `<div class="list-row ${state.view === 'list:' + l.id ? 'active' : ''}" data-view="${attr('list:' + l.id)}">
      <button class="nav-item list-nav-item" data-view="${attr('list:' + l.id)}" ${state.view === 'list:' + l.id ? 'aria-current="page"' : ''}>
        <span class="nav-icon list-icon">${escapeHtml(l.icon || '📄')}</span><span class="list-name">${escapeHtml(l.name)}</span>
        ${n ? `<span class="nav-count">${n}</span>` : ''}
      </button>
      <button class="icon-btn list-edit-btn" data-list-edit="${attr(l.id)}" title="编辑清单">${ic('pencil', 'ic-sm')}</button>
    </div>`;
  };
  folders.forEach((f) => {
    const folderLists = lists.filter((l) => l.folderId === f.id);
    html += `<div class="folder-group">
      <div class="folder-title" data-folder="${attr(f.id)}">
        <span class="folder-toggle">${ic('chevron-down', 'ic-sm')}</span><span>${escapeHtml(f.name)}</span>
        <span class="folder-actions">
          <button class="icon-btn" data-folder-rename="${attr(f.id)}" title="重命名分组">${ic('pencil', 'ic-sm')}</button>
          <button class="icon-btn" data-folder-delete="${attr(f.id)}" title="删除分组">${ic('x', 'ic-sm')}</button>
        </span>
      </div>
      <nav class="sidebar-nav folder-lists">${folderLists.map(renderList).join('') || '<div class="folder-empty">空分组</div>'}</nav>
    </div>`;
  });
  const ungrouped = lists.filter((l) => !l.folderId || !state.folders.has(l.folderId) || state.folders.get(l.folderId)?.deleted);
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
    b.addEventListener('click', (e) => { e.stopPropagation(); setView(b.dataset.view); }));
  els.folderNav.querySelectorAll('[data-list-edit]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openListModal(b.dataset.listEdit); }));
  els.folderNav.querySelectorAll('[data-folder-rename]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); openFolderModal(b.dataset.folderRename); }));
  els.folderNav.querySelectorAll('[data-folder-delete]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); deleteFolder(b.dataset.folderDelete); }));
  els.folderNav.querySelectorAll('.folder-title[data-folder]').forEach((el) =>
    el.addEventListener('click', () => {
      const group = el.closest('.folder-group');
      group.classList.toggle('collapsed');
    }));

  // 标签分区：# 字形 + 名称 + 未完成任务数（与清单计数同口径）
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagNav.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => !t.completed && (t.tagIds || []).includes(g.id)).length;
    return `<button class="nav-item tag-nav-item ${state.view === 'tag:' + g.id ? 'active' : ''}" data-view="${attr('tag:' + g.id)}" ${state.view === 'tag:' + g.id ? 'aria-current="page"' : ''}>
      <span class="nav-icon">${ic('hash')}</span><span class="tag-nav-name">${escapeHtml(g.name)}</span>
      ${n ? `<span class="nav-count">${n}</span>` : ''}
    </button>`;
  }).join('') || '<div class="sidebar-empty">暂无标签，点击铅笔新建</div>';
  els.tagNav.querySelectorAll('[data-view]').forEach((b) =>
    b.addEventListener('click', (e) => { e.stopPropagation(); setView(b.dataset.view); }));

  // 侧边栏用户行仅显示姓名；邮箱等完整信息在设置弹窗「用户信息」面板
  els.userName.textContent = state.user ? state.user.displayName : '';
  els.userAvatar.textContent = state.user
    ? ((state.user.displayName || '·').trim().charAt(0).toUpperCase() || '·')
    : '·';
  els.settingsUserName.textContent = state.user ? state.user.displayName : '—';
  els.settingsUserEmail.textContent = state.user ? state.user.email : '—';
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
  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.searchListFilter.innerHTML = '<option value="">全部清单</option>' +
    lists.map((l) => `<option value="${attr(l.id)}">${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  els.searchTagFilter.innerHTML = '<option value="">全部标签</option>' +
    tags.map((g) => `<option value="${attr(g.id)}"># ${escapeHtml(g.name)}</option>`).join('');
  els.searchListFilter.value = state.searchListId;
  els.searchTagFilter.value = state.searchTagId;
  els.searchPriorityFilter.value = state.searchPriority;
  els.searchCompletedFilter.value = state.searchCompleted;
  els.searchFromFilter.value = state.searchFrom;
  els.searchToFilter.value = state.searchTo;
}

function updateSortUi() {
  els.btnSortLabel.textContent = SORT_LABELS[state.sort] || '智能';
  els.sortMenu.querySelectorAll('[data-sort]').forEach((b) => {
    const active = b.dataset.sort === state.sort;
    b.classList.toggle('active', active);
    b.setAttribute('aria-checked', String(active));
  });
}

function renderMain() {
  els.viewTitle.textContent = viewTitleText();
  renderSearchFilters();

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
    updateSortUi();
    els.filterChips.querySelectorAll('.filter-chip').forEach((chip) => {
      const active = chip.dataset.completed === state.searchCompleted;
      chip.classList.toggle('active', active);
      chip.setAttribute('aria-pressed', String(active));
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
  updateSortUi();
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
          <div class="suggestion-item" data-id="${attr(t.id)}">
            <span class="suggestion-title">${isImportant(t) ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
            ${t.dueDate ? `<span class="task-chip ${dueClass(t.dueDate)}">${fmtDue(t.dueDate)}</span>` : ''}
            <button class="btn btn-text suggestion-add" data-add-myday="${attr(t.id)}">${ic('plus', 'ic-sm')}加入</button>
          </div>`).join('')}
      </div>`;
    }
  }

  if (!tasks.length) {
    const tips = {
      myday: ['sun', '今天还没有安排任务', '添加一个任务，或把建议区的任务加入“我的一天”', '添加任务', 'create'],
      important: ['star', '没有重要任务', '点击任务右侧的星标，或新建一条高优先级任务', '新建任务', 'create'],
      planned: ['calendar-check', '没有已计划的任务', '给任务设置截止日期，就会按逾期、今天、明天、本周和以后分组', '新建计划', 'create'],
      completed: ['check-circle', '还没有完成的任务', '勾选任务后可在批量栏完成或重新打开任务', '查看所有任务', 'all'],
      trash: ['trash', '回收站是空的', '删除的任务会先进入回收站，可随时恢复', '返回所有任务', 'all'],
      all: ['inbox', '还没有任务', '从上方快速添加，或打开详细弹窗安排日期、提醒和步骤', '添加任务', 'create'],
    };
    let tip = tips[state.view];
    if (!tip && state.view.startsWith('tag:')) tip = ['hash', '这个标签还没有任务', '新建任务时选择该标签，或使用 #标签 快速添加', '新建任务', 'create'];
    if (!tip && state.view.startsWith('list:')) tip = ['folder', '这个清单还是空的', '新建一条任务，开始整理这个清单', '新建任务', 'create'];
    if (!tip && state.view.startsWith('search:')) tip = ['search', '没有找到匹配的任务', '试试更短的关键词，或清除清单、标签、优先级、日期与状态筛选', '清除筛选', 'clear-search'];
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
    if (t.myDayDate && t.myDayDate <= today) chips.push(`<span class="task-chip myday">${ic('sun', 'ic-sm')}我的一天</span>`);
    if (t.dueDate) chips.push(`<span class="task-chip ${dueClass(t.dueDate)}">${ic('calendar', 'ic-sm')}${fmtDue(t.dueDate)}${t.dueTime ? ' ' + t.dueTime + (t.dueEndTime ? '–' + t.dueEndTime : '') : ''}</span>`);
    if (list) chips.push(`<span class="task-chip list-chip">${listDot(t)}<span>${highlightText(list.name)}</span></span>`);
    (t.tagIds || []).forEach((gid) => {
      const g = state.tags.get(gid);
      if (g && !g.deleted) chips.push(`<span class="task-chip tag">${ic('hash', 'ic-hash')}${highlightText(g.name)}</span>`);
    });
    const priority = priorityChip(t);
    if (priority) chips.push(priority);
    if (t.reminderAt) chips.push(`<span class="task-chip">${ic('bell', 'ic-sm')}${fmtReminder(t.reminderAt)}</span>`);
    const repeatLabel = repeatDescription(t);
    if (repeatLabel) chips.push(`<span class="task-chip">${ic('repeat', 'ic-sm')}${escapeHtml(repeatLabel)}</span>`);
    if (steps.length) chips.push(`<span class="task-chip steps">${ic('list-checks', 'ic-sm')}${doneSteps}/${steps.length}</span>`);
    if (atts.length) chips.push(`<span class="task-chip steps">${ic('paperclip', 'ic-sm')}${atts.length}</span>`);
    if (t.deleted) chips.push('<span class="task-chip deleted-chip">已删除</span>');
    const draggable = (!state.batchMode && !t.completed && state.view !== 'trash' && state.view !== 'completed') ? 'draggable="true"' : '';
    const batchSelected = state.selectedTaskIds.has(t.id);
    const showNotes = state.view.startsWith('search:') && t.notes;
    return `<div class="task-item ${t.completed ? 'completed' : ''} ${state.selectedTaskId === t.id ? 'selected' : ''} ${state.batchMode ? 'batch-mode' : ''} ${batchSelected ? 'batch-selected' : ''}" data-id="${attr(t.id)}" ${draggable}>
      <button class="task-check" data-act="select" title="${state.batchMode ? '选择/取消选择' : '点击进入批量模式'}" aria-label="${state.batchMode ? '选择任务' : '进入批量模式'}" aria-pressed="${batchSelected}"></button>
      <div class="task-main">
        <div class="task-title" title="${escapeHtml(t.title)}">${highlightText(t.title)}</div>
        ${showNotes ? `<div class="task-notes" title="${escapeHtml(t.notes)}">${highlightText(t.notes)}</div>` : ''}
        ${chips.length ? `<div class="task-meta">${chips.join('')}</div>` : ''}
      </div>
      ${t.deleted ? `<div class="task-actions">
          <button class="btn btn-text" data-act="restore" title="恢复任务">${ic('rotate-ccw', 'ic-sm')}恢复</button>
          <button class="btn btn-text danger-text" data-act="permanent" title="彻底删除">${ic('trash', 'ic-sm')}彻底删除</button>
        </div>` :
      `<div class="task-actions">
        <button class="star-btn ${isImportant(t) ? 'active' : ''}" data-act="star" title="重要（高优先级）" aria-pressed="${isImportant(t)}">${ic('star')}</button>
      </div>`}
    </div>`;
  };

  const doneHtml = () => groupCompleted(done).map(([date, list]) =>
    `<div class="task-group-title">${completedGroupLabel(date)} (${list.length})</div>${list.map(row).join('')}`).join('');

  if (state.view === 'completed') {
    html += doneHtml();
  } else {
    if (state.view === 'planned') {
      if (state.sort === 'manual') {
        html += `<div class="task-group-title">手动排序 (${open.length})</div>${open.map(row).join('')}`;
      } else {
        plannedGroups(open).forEach((g) => {
          html += `<div class="task-group-title">${g.label} (${g.tasks.length})</div>${g.tasks.map(row).join('')}`;
        });
      }
    } else {
      html += open.map(row).join('');
    }
    if (done.length) html += doneHtml();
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
      else if (action === 'all') setView('all');
      else if (action === 'clear-search') { clearSearchFilters(); renderAll(); }
    }));
}

/* ---------------- 批量模式 ---------------- */
function enterBatchMode(id) {
  if (state.view === 'trash') {
    toast('回收站暂不支持批量操作，请使用单条恢复或彻底删除', 'error');
    return;
  }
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
  const disabled = state.view === 'trash';
  if (disabled) state.batchMode = false;
  els.batchBar.classList.toggle('hidden', !state.batchMode || disabled);
  const n = state.selectedTaskIds.size;
  els.batchCount.textContent = `已选 ${n} 项`;
  els.batchBar.querySelectorAll('[data-batch]').forEach((b) => { b.disabled = disabled || n === 0; });
}

function batchSelectedTasks() {
  return [...state.selectedTaskIds].map((id) => state.tasks.get(id)).filter((t) => t && !t.deleted && !t.purged);
}

async function legacyBatchAction(action, tasks, options) {
  for (const t of tasks) {
    if (action === 'COMPLETE') {
      if (!t.completed) await api(`/api/tasks/${t.id}/complete`, { method: 'POST' });
    } else if (action === 'REOPEN') {
      if (t.completed) await api(`/api/tasks/${t.id}/reopen`, { method: 'POST' });
    } else if (action === 'DELETE') {
      await api('/api/tasks/' + t.id, { method: 'DELETE' });
    } else {
      const overrides = {};
      if (action === 'MOVE') overrides.listId = options.listId || null;
      if (action === 'ADD_TAG') overrides.tagIds = [...new Set((t.tagIds || []).concat(options.tagIds || []))];
      if (action === 'REMOVE_TAG') overrides.tagIds = (t.tagIds || []).filter((id) => !(options.tagIds || []).includes(id));
      if (action === 'SET_PRIORITY') {
        overrides.priority = Number(options.priority || 0);
        overrides.important = overrides.priority === 3;
      }
      await api('/api/tasks/' + t.id, { method: 'PUT', body: JSON.stringify(taskRequestFrom(t, overrides)) });
    }
  }
  return tasks.length;
}

async function executeBatch(action, options = {}) {
  const tasks = batchSelectedTasks();
  if (!tasks.length) return false;
  if (!state.online) {
    toast('离线状态无法执行批量操作，请联网后重试', 'error');
    return false;
  }
  const ids = tasks.map((t) => t.id);
  const body = Object.assign({ ids, action }, options);
  if (action === 'SET_PRIORITY') body.priority = priorityName(options.priority);
  try {
    let result = null;
    try {
      result = await api('/api/tasks/batch', { method: 'POST', body: JSON.stringify(body) });
    } catch (e) {
      // 旧服务端尚未提供批量接口时回退到逐条操作；在线仍优先使用批量接口。
      if (e.status !== 404 && e.status !== 405) throw e;
      result = { count: await legacyBatchAction(action, tasks, options) };
    }
    await syncNow();
    const count = result && Number.isFinite(result.count) ? result.count : null;
    if (count === null) toast('批量操作已提交，请同步后查看结果');
    else toast(`已更新 ${count} 个任务`, count > 0 ? 'success' : '');
    exitBatchMode();
    return true;
  } catch (e) {
    toast(e.message, 'error');
    return false;
  }
}

function openBatchModal(action) {
  const tasks = batchSelectedTasks();
  if (!tasks.length) return;
  action = ({ move: 'MOVE', tag: 'ADD_TAG', 'remove-tag': 'REMOVE_TAG', priority: 'SET_PRIORITY' })[action] || action;
  batchAction = action;
  batchValue = null;
  batchTagValues = [];
  if (action === 'MOVE') {
    els.batchModalTitle.textContent = `移动 ${tasks.length} 个任务`;
    const lists = [...state.lists.values()].filter((l) => !l.deleted);
    els.batchModalBody.innerHTML = `<div class="batch-option-list">
      <button class="batch-option" data-batch-value="" type="button" aria-pressed="false">${ic('inbox', 'ic-sm')}未归类</button>
      ${lists.map((l) => `<button class="batch-option" data-batch-value="${attr(l.id)}" type="button" aria-pressed="false">${listDot({ listId: l.id })}<span>${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</span></button>`).join('')}
    </div>`;
    els.batchModalConfirm.textContent = '移动';
  } else if (action === 'SET_PRIORITY') {
    els.batchModalTitle.textContent = `设置优先级（${tasks.length} 个任务）`;
    els.batchModalBody.innerHTML = `<div class="batch-option-list">
      ${[0, 1, 2, 3].map((p) => `<button class="batch-option" data-batch-value="${attr(p)}" type="button" aria-pressed="false">${ic('flag', 'ic-sm')}<span>${PRIORITY_LABELS[p]}</span></button>`).join('')}
    </div>`;
    els.batchModalConfirm.textContent = '应用';
  } else {
    const remove = action === 'REMOVE_TAG';
    const tagIds = remove ? [...new Set(tasks.flatMap((t) => t.tagIds || []))] : [...state.tags.values()].filter((g) => !g.deleted).map((g) => g.id);
    const tags = tagIds.map((id) => state.tags.get(id)).filter((g) => g && !g.deleted);
    els.batchModalTitle.textContent = `${remove ? '移除' : '添加'}标签（${tasks.length} 个任务）`;
    els.batchModalBody.innerHTML = tags.length
      ? `<div class="batch-tag-grid">${tags.map((g) => `<button class="batch-tag-option" data-batch-tag="${attr(g.id)}" type="button" aria-pressed="false"># ${escapeHtml(g.name)}</button>`).join('')}</div><div class="settings-note">可多选；${remove ? '确认后从所选任务移除这些标签。' : '确认后为所选任务追加标签，不移除已有标签。'}</div>`
      : '<div class="settings-note">没有可操作的标签，请先在侧边栏标签管理中新建。</div>';
    els.batchModalConfirm.textContent = remove ? '移除' : '添加';
  }
  els.batchModalBody.querySelectorAll('[data-batch-value]').forEach((b) =>
    b.addEventListener('click', () => {
      batchValue = b.dataset.batchValue;
      els.batchModalBody.querySelectorAll('[data-batch-value]').forEach((x) => {
        const active = x === b;
        x.classList.toggle('active', active);
        x.setAttribute('aria-pressed', String(active));
      });
    }));
  els.batchModalBody.querySelectorAll('[data-batch-tag]').forEach((b) =>
    b.addEventListener('click', () => {
      const id = b.dataset.batchTag;
      const i = batchTagValues.indexOf(id);
      if (i >= 0) batchTagValues.splice(i, 1);
      else batchTagValues.push(id);
      b.classList.toggle('active', batchTagValues.includes(id));
      b.setAttribute('aria-pressed', String(batchTagValues.includes(id)));
    }));
  showModal(els.batchModal, els.batchModalBody.querySelector('button'));
}

function closeBatchModal() {
  hideModal(els.batchModal);
  batchAction = null;
  batchValue = null;
  batchTagValues = [];
}

async function confirmBatchModal() {
  if (batchAction === 'MOVE') {
    if (batchValue === null) { toast('请选择目标清单', 'error'); return; }
    await executeBatch('MOVE', { listId: batchValue || null });
  } else if (batchAction === 'SET_PRIORITY') {
    if (batchValue === null) { toast('请选择优先级', 'error'); return; }
    await executeBatch('SET_PRIORITY', { priority: Number(batchValue) });
  } else if (batchAction === 'ADD_TAG' || batchAction === 'REMOVE_TAG') {
    if (!batchTagValues.length) { toast('请至少选择一个标签', 'error'); return; }
    await executeBatch(batchAction, { tagIds: batchTagValues.slice() });
  }
}

/** 拖拽放置：自动切到手动排序并持久化当前可见顺序。 */
async function handleDrop(targetId) {
  if (!dragTaskId || dragTaskId === targetId) return;
  const tasks = tasksOfView().filter((t) => !t.completed);
  const ids = tasks.map((t) => t.id);
  const from = ids.indexOf(dragTaskId);
  const to = ids.indexOf(targetId);
  if (from < 0 || to < 0) return;
  ids.splice(to, 0, ids.splice(from, 1)[0]);
  if (state.sort !== 'manual') {
    state.sort = 'manual';
    localStorage.setItem('ct_sort', state.sort);
  }
  try {
    await api('/api/tasks/reorder', { method: 'PUT', body: JSON.stringify(ids) });
    ids.forEach((id, i) => {
      const t = state.tasks.get(id);
      if (t) t.sortOrder = (i + 1) * 10;
    });
    renderAll();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 日历视图（月 / 周 / 日 / 议程） ---------------- */
function initCalToday() { calAnchor = todayStr(); }

function dateStrOf(d) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function calMonthKey() { return calAnchor.slice(0, 7); }

function calWeekStart() {
  const d = new Date(calAnchor + 'T00:00:00');
  d.setDate(d.getDate() - (d.getDay() + 6) % 7);
  return dateStrOf(d);
}

function fmtWeekRange(a, b) {
  const [ay, am, ad] = a.split('-').map(Number);
  const [by, bm, bd] = b.split('-').map(Number);
  if (ay === by && am === bm) return `${ay}年${am}月${ad}日 – ${bd}日`;
  if (ay === by) return `${ay}年${am}月${ad}日 – ${bm}月${bd}日`;
  return `${ay}年${am}月${ad}日 – ${by}年${bm}月${bd}日`;
}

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
  return `<div class="${cls}${compact ? ' compact' : ''}" data-id="${attr(t.id)}" draggable="true" title="${escapeHtml(t.title)}">
    <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
    ${time ? `<span class="cal-chip-time">${time}</span>` : ''}
    <span class="cal-chip-title"><span class="cal-chip-title-text">${isImportant(t) ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span></span>
  </div>`;
}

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
            `<button type="button" class="cal-view-btn ${calView === key ? 'active' : ''}" data-calview="${attr(key)}" aria-pressed="${calView === key}">${label}</button>`).join('')}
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
  const monthTasks = calendarTasks().filter((t) => (t.dueDate || '').startsWith(monthKey));
  const byDate = new Map();
  monthTasks.forEach((t) => {
    if (!byDate.has(t.dueDate)) byDate.set(t.dueDate, []);
    byDate.get(t.dueDate).push(t);
  });
  byDate.forEach((arr) => arr.sort((a, b) =>
    (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') || compareSmart(a, b)));

  const [y, m] = monthKey.split('-').map(Number);
  const first = new Date(y, m - 1, 1);
  const startOffset = (first.getDay() + 6) % 7;
  const gridStart = new Date(y, m - 1, 1 - startOffset);
  const cellDate = (i) => {
    const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
    return dateStrOf(d);
  };

  let html = calToolbarHtml(`${y}年${m}月`);
  html += `<div class="calendar-grid">
    ${['一', '二', '三', '四', '五', '六', '日'].map((w) => `<div class="cal-weekday">${w}</div>`).join('')}`;
  for (let i = 0; i < 42; i++) {
    const dateStr = cellDate(i);
    const inMonth = dateStr.startsWith(monthKey);
    const isToday = dateStr === today;
    const dayTasks = byDate.get(dateStr) || [];
    html += `<div class="cal-cell ${inMonth ? '' : 'other-month'} ${isToday ? 'today' : ''}" data-date="${attr(dateStr)}" title="点击新建该日任务，拖入任务可改期">
      <div class="cal-day-num">${Number(dateStr.slice(8))}${isToday ? '<span class="cal-today-tag">今天</span>' : ''}</div>
      <div class="cal-day-tasks">${dayTasks.map((t) => calChip(t)).join('')}</div>
    </div>`;
  }
  html += '</div>';
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

const WEEK_ROW_H = 43;
const toMin = (s) => { const [h, m] = String(s || '00:00').split(':').map(Number); return h * 60 + m; };
const toHHmm = (min) => `${String(Math.min(Math.floor(min / 60), 23)).padStart(2, '0')}:${String(Math.min(min % 60, 59)).padStart(2, '0')}`;
const byStartTime = (arr) => arr.sort((a, b) =>
  (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') || compareSmart(a, b));

function renderWeekGrid() {
  const today = todayStr();
  const ws = calWeekStart();
  const days = Array.from({ length: 7 }, (_, i) => addDaysStr(ws, i));
  const weekTasks = calendarTasks().filter((t) => t.dueDate >= ws && t.dueDate <= days[6]);
  const allDay = new Map();
  const timed = new Map();
  weekTasks.forEach((t) => {
    const map = t.dueTime ? timed : allDay;
    if (!map.has(t.dueDate)) map.set(t.dueDate, []);
    map.get(t.dueDate).push(t);
  });

  const names = ['一', '二', '三', '四', '五', '六', '日'];
  let html = calToolbarHtml(fmtWeekRange(ws, days[6]));
  html += `<div class="week-grid">
    <div class="week-corner"></div>
    ${days.map((d, i) => `<div class="week-day-head ${d === today ? 'today' : ''}">${names[i]}<span class="week-day-num">${Number(d.slice(8))}</span>${d === today ? '<span class="cal-today-tag">今天</span>' : ''}</div>`).join('')}
    <div class="week-allday-label">全天</div>
    ${days.map((d) => `<div class="week-allday-cell" data-date="${attr(d)}" title="点击新建全天任务，拖入任务改为全天">${byStartTime(allDay.get(d) || []).map((t) => calChip(t, true)).join('')}</div>`).join('')}
    <div class="week-hours"><div class="week-rows">`;
  for (let h = 0; h < 24; h++) {
    html += `<div class="week-row" data-hour="${attr(h)}"><div class="week-gutter">${String(h).padStart(2, '0')}</div>
      ${days.map((d) => `<div class="week-slot" data-date="${attr(d)}" data-hour="${attr(h)}" title="按住拖选连续时段新建任务，拖入任务可改期"></div>`).join('')}</div>`;
  }
  html += `</div><div class="week-cols"><div class="week-col-spacer"></div>
    ${days.map((d) => `<div class="week-col" data-date="${attr(d)}">${weekDayChipsHtml(timed.get(d) || [])}</div>`).join('')}`;
  if (days.includes(today)) {
    const now = new Date();
    const top = Math.round((now.getHours() * 60 + now.getMinutes()) / 60 * WEEK_ROW_H);
    html += `<div class="now-line" style="top:${top}px"><span class="now-dot"></span></div>`;
  }
  html += '</div></div>';
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

function timedLayout(tasks) {
  const startMin = (t) => toMin(t.dueTime);
  const endMin = (t) => t.dueEndTime && toMin(t.dueEndTime) > startMin(t) ? toMin(t.dueEndTime) : startMin(t) + 60;
  const sorted = [...tasks].sort((a, b) => startMin(a) - startMin(b) || endMin(b) - endMin(a));
  const laneEnds = [];
  const placed = sorted.map((t) => {
    let lane = laneEnds.findIndex((end) => end <= startMin(t));
    if (lane === -1) { lane = laneEnds.length; laneEnds.push(0); }
    laneEnds[lane] = endMin(t);
    return { t, lane, start: startMin(t), end: endMin(t) };
  });
  return { placed, laneCount: Math.max(1, laneEnds.length) };
}

function weekDayChipsHtml(tasks) {
  const { placed, laneCount } = timedLayout(tasks);
  return placed.map(({ t, lane, start, end }) => {
    const top = Math.round(start / 60 * WEEK_ROW_H);
    const height = Math.max(Math.round((end - start) / 60 * WEEK_ROW_H) - 2, 18);
    const cls = t.completed ? 'cal-chip completed' : `cal-chip ${dueClass(t.dueDate)}`;
    return `<div class="${cls} compact week-task" data-id="${attr(t.id)}" draggable="true"
      style="top:${top}px;left:calc(${lane * 100 / laneCount}% + 1px);width:calc(${100 / laneCount}% - 3px);height:${height}px;border-left-color:${listColor(t)}"
      title="${escapeHtml(t.title)}"><span class="cal-chip-dot" style="background:${listColor(t)}"></span>
      <span class="cal-chip-title"><span class="cal-chip-title-text">${isImportant(t) ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span></span></div>`;
  }).join('');
}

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
    <div class="day-allday"><div class="day-allday-label">全天</div>
      <div class="day-allday-cell" data-date="${attr(date)}" title="点击新建全天任务">${byStartTime([...allDay]).map((t) => calChip(t, true)).join('') || '<span class="empty-inline">无全天任务</span>'}</div>
    </div>
    <div class="day-timeline-wrap">
      <div class="day-gutter">${Array.from({ length: 24 }, (_, h) => `<span class="day-gutter-label" style="top:${h * WEEK_ROW_H}px">${String(h).padStart(2, '0')}:00</span>`).join('')}</div>
      <div class="day-timeline">
        ${Array.from({ length: 24 }, (_, h) => `<div class="day-hour-row"><div class="day-slot" data-date="${attr(date)}" data-hour="${attr(h)}" title="点击新建 ${String(h).padStart(2, '0')}:00 任务"></div></div>`).join('')}
        <div class="day-events">${dayEventsHtml(timed)}</div>
        ${date === today ? `<div class="day-now-line" style="top:${Math.round((new Date().getHours() * 60 + new Date().getMinutes()) / 60 * WEEK_ROW_H)}px"></div>` : ''}
      </div>
    </div>
  </div>`;
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

function dayEventsHtml(tasks) {
  const { placed, laneCount } = timedLayout(tasks);
  return placed.map(({ t, lane, start, end }) => {
    const top = Math.round(start / 60 * WEEK_ROW_H);
    const height = Math.max(Math.round((end - start) / 60 * WEEK_ROW_H) - 2, 22);
    return `<div class="day-event ${t.completed ? 'completed' : ''}" data-id="${attr(t.id)}" draggable="true"
      style="top:${top}px;left:calc(${lane * 100 / laneCount}% + 2px);width:calc(${100 / laneCount}% - 5px);height:${height}px;border-left-color:${listColor(t)}"
      title="${escapeHtml(t.title)}"><span class="cal-chip-dot" style="background:${listColor(t)}"></span>
      <span class="day-event-main"><span class="day-event-time">${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}</span><span class="day-event-title">${escapeHtml(t.title)}</span></span></div>`;
  }).join('');
}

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
            return `<button class="agenda-item ${t.completed ? 'completed' : ''}" data-id="${attr(t.id)}" type="button">
              <span class="cal-chip-dot" style="background:${listColor(t)}"></span>
              <span class="agenda-time">${t.dueTime || '全天'}${t.dueEndTime ? '–' + t.dueEndTime : ''}</span>
              <span class="agenda-title">${isImportant(t) ? ic('star', 'ic-sm') : ''}${escapeHtml(t.title)}</span>
              ${listInfo ? `<span class="agenda-list">${listDot(t)}<span>${escapeHtml(listInfo.name)}</span></span>` : ''}
            </button>`;
          }).join('')}
          <button class="btn btn-text" data-agenda-create="${attr(date)}" type="button">${ic('plus', 'ic-sm')}添加当日任务</button>
        </div>
      </section>`;
    });
    html += '</div>';
  }
  els.taskList.innerHTML = html;
  bindCalendarEvents();
}

function bindWeekSelect() {
  els.taskList.querySelectorAll('.week-slot').forEach((slot) => {
    slot.addEventListener('mousedown', (e) => {
      if (e.button !== 0) return;
      e.preventDefault();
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
  els.taskList.querySelectorAll('[data-calview]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      if (b.dataset.calview === calView) return;
      calView = b.dataset.calview;
      if (calView === 'week' && calMonthKey() === todayStr().slice(0, 7)) initCalToday();
      renderAll();
    }));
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
      } else initCalToday();
      renderAll();
    }));

  els.taskList.querySelectorAll('.cal-chip, .day-event, .agenda-item[data-id]').forEach((el) => {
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
  els.taskList.querySelectorAll('.week-slot').forEach((slot) => {
    slot.addEventListener('dragover', (e) => { e.preventDefault(); slot.classList.add('drag-over'); });
    slot.addEventListener('dragleave', () => slot.classList.remove('drag-over'));
    slot.addEventListener('drop', (e) => {
      e.preventDefault();
      slot.classList.remove('drag-over');
      handleCalendarDrop(slot.dataset.date, `${String(slot.dataset.hour).padStart(2, '0')}:00`);
    });
  });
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
  els.taskList.querySelectorAll('[data-agenda-create]').forEach((b) =>
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      openCreateModal(b.dataset.agendaCreate);
    }));
  bindWeekSelect();
}

function handleCalendarDrop(dateStr, timeMode) {
  if (!dragTaskId) return;
  const t = state.tasks.get(dragTaskId);
  dragTaskId = null;
  if (!t || t.purged) return;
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
    } else newEnd = null;
  }
  if (t.dueDate === dateStr && (t.dueTime || null) === newStart && (t.dueEndTime || null) === newEnd) return;
  saveTaskField(t.id, { dueDate: dateStr, dueTime: newStart, dueEndTime: newEnd }).then((ok) => {
    if (ok) toast(`已改期至 ${fmtDue(dateStr)}${newStart ? ' ' + newStart + (newEnd ? '–' + newEnd : '') : '（全天）'}`, 'success');
  });
}

/* ---------------- 详情面板 ---------------- */
function selectedTask() {
  return state.selectedTaskId ? state.tasks.get(state.selectedTaskId) : null;
}

function renderDetail() {
  const t = selectedTask();
  if (!t || t.deleted || t.purged) { els.detailPanel.classList.add('hidden'); return; }
  els.detailPanel.classList.remove('hidden');

  els.detailStar.classList.toggle('active', isImportant(t));
  els.detailStar.setAttribute('aria-pressed', String(isImportant(t)));
  els.detailTitle.value = t.title || '';
  els.detailComplete.innerHTML = t.completed
    ? `${ic('rotate-ccw', 'ic-sm')}重新打开`
    : `${ic('check', 'ic-sm')}标记完成`;
  const inMyDay = t.myDayDate && t.myDayDate <= todayStr();
  els.detailMyday.innerHTML = inMyDay
    ? `${ic('sun', 'ic-sm')}已在我的一天`
    : `${ic('plus', 'ic-sm')}加入我的一天`;
  els.detailMyday.classList.toggle('active', !!inMyDay);
  els.detailMyday.setAttribute('aria-pressed', String(!!inMyDay));

  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  els.detailList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${attr(l.id)}" ${t.listId === l.id ? 'selected' : ''}>${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  els.detailDue.value = t.dueDate || '';
  els.detailDueTime.value = t.dueTime || '';
  els.detailDueTimeEnd.value = t.dueEndTime || '';
  els.detailReminder.value = t.reminderAt ? t.reminderAt.slice(0, 16) : '';
  els.detailRepeat.value = isWorkdayRepeat(t) ? 'WEEKDAYS' : effectiveRepeatType(t);
  els.detailPriority.value = String(priorityOf(t));
  els.detailNotes.value = t.notes || '';

  const steps = stepsOfTask(t.id).sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  els.detailSteps.innerHTML = steps.map((s) => `
    <div class="step-item ${s.completed ? 'done' : ''}" data-id="${attr(s.id)}">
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
    <div class="attachment-item" data-id="${attr(a.id)}">
      <span class="att-icon">${ic('paperclip', 'ic-sm')}</span>
      <span class="att-name">${escapeHtml(a.name)}</span>
      <span class="att-size">${fmtSize(a.size)}</span>
      <a href="#" data-act="download">${ic('download', 'ic-sm')}下载</a>
      <button class="att-del" data-act="del" title="删除">${ic('x', 'ic-sm')}</button>
    </div>`).join('') || '<div class="empty-inline">暂无附件</div>';
  els.detailAttachments.querySelectorAll('.attachment-item').forEach((el) => {
    const id = el.dataset.id;
    el.querySelector('[data-act="download"]').addEventListener('click', (e) => { e.preventDefault(); downloadAttachment(id); });
    el.querySelector('[data-act="del"]').addEventListener('click', () => deleteAttachment(id));
  });

  renderDetailTags(t);

  els.detailMeta.innerHTML = `创建 ${fmtLocalDate(t.createdAt)}<br>更新 ${fmtLocalDateTime(t.updatedAt)}`;
}

/* ---------------- 任务操作 ---------------- */
function taskRequestFrom(t, overrides = {}) {
  const request = Object.assign({
    listId: t.listId || null,
    title: t.title,
    notes: t.notes || null,
    dueDate: t.dueDate || null,
    dueTime: t.dueTime || null,
    dueEndTime: t.dueEndTime || null,
    reminderAt: t.reminderAt || null,
    priority: priorityOf(t),
    important: isImportant(t),
    myDayDate: t.myDayDate || null,
    completed: !!t.completed,
    repeatType: effectiveRepeatType(t),
    repeatInterval: t.repeatInterval || 1,
    repeatWeekdays: repeatWeekdaysOf(t).join(','),
    repeatDayOfMonth: t.repeatDayOfMonth || null,
    repeatUntil: t.repeatUntil || null,
    repeatCount: t.repeatCount || null,
    repeatOccurrence: t.repeatOccurrence != null ? t.repeatOccurrence : 1,
    sortOrder: t.sortOrder != null ? t.sortOrder : null,
    tagIds: t.tagIds || [],
    steps: null,
  }, overrides);
  request.priority = priorityName(request.priority);
  request.important = request.priority === 'HIGH';
  return request;
}

function shouldDefaultMyDay() {
  return state.view === 'myday';
}

/* ---------------- 智能语法：实时预览 + 服务端解析兼容 ---------------- */
function weekdayValue(value) {
  const map = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 7, 天: 7, 7: 7 };
  return map[String(value)] || null;
}

function inferDueDateForTime(time) {
  if (!time) return null;
  const today = todayStr();
  const now = new Date();
  const candidate = new Date(`${today}T${time}:00`);
  return candidate.getTime() < now.getTime() ? addDaysStr(today, 1) : today;
}

function parseSmartDate(text) {
  if (/^\d{4}-\d{1,2}-\d{1,2}$/.test(text)) {
    const [y, m, d] = text.split('-').map(Number);
    return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
  }
  if (text === '今天' || text === '今日') return todayStr();
  if (text === '明天' || text === '明日') return addDaysStr(todayStr(), 1);
  if (text === '后天') return addDaysStr(todayStr(), 2);
  if (text === '大后天') return addDaysStr(todayStr(), 3);
  if (text === '下周') return nextWeekDate();
  const days = text.match(/^(\d+)\s*天[后之過过]$/);
  if (days) return addDaysStr(todayStr(), Number(days[1]));
  const monthDay = text.match(/^(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]$/);
  const slash = text.match(/^(\d{1,2})[/\-](\d{1,2})$/);
  if (monthDay || slash) {
    const m = Number((monthDay || slash)[1]);
    const d = Number((monthDay || slash)[2]);
    const today = todayStr();
    let candidate = `${today.slice(0, 4)}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
    const probe = new Date(candidate + 'T00:00:00');
    if (isNaN(probe) || probe.getMonth() + 1 !== m || probe.getDate() !== d) return null;
    if (candidate < today) candidate = String(Number(today.slice(0, 4)) + 1) + candidate.slice(4);
    return candidate;
  }
  const week = text.match(/^(下)?(?:个)?(?:周|星期)([一二三四五六日天7])$/);
  if (week) {
    const target = weekdayValue(week[2]);
    if (!target) return null;
    let diff = (target - new Date(todayStr() + 'T00:00:00').getDay() + 7) % 7;
    if (diff === 0) diff = 7;
    if (week[1]) diff += 7;
    return addDaysStr(todayStr(), diff);
  }
  return null;
}

function parseSmartTime(text) {
  const colon = text.match(/(\d{1,2})[:：](\d{1,2})/);
  const point = text.match(/(\d{1,2})\s*[点點时時]\s*(半|\d{1,2})?/);
  if (!colon && !point) return null;
  let h = Number(colon ? colon[1] : point[1]);
  let m = colon ? Number(colon[2]) : point[2] === '半' ? 30 : point[2] ? Number(point[2]) : 0;
  const hasPeriod = /上午|早上|中午|下午|晚上|傍晚/.test(text);
  // 中文待办语境里裸“3点 / 3点半”通常指下午；显式上午/早上仍按上午处理。
  if (!hasPeriod && point && h >= 1 && h <= 6) h += 12;
  if (/(下午|晚上|傍晚)/.test(text) && h < 12) h += 12;
  if (/(上午|早上)/.test(text) && h === 12) h = 0;
  if (h > 23 || m > 59) return null;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

function parseSmartRepeat(text) {
  if (text === '工作日') return { repeatType: 'DAILY', repeatWeekdays: [1, 2, 3, 4, 5] };
  if (text === '每天' || text === '每日') return { repeatType: 'DAILY' };
  const week = text.match(/^每(?:个)?(?:周|星期)([一二三四五六日天7])?$/);
  if (week) {
    const days = week[1] ? [weekdayValue(week[1])].filter(Boolean) : [];
    return { repeatType: 'WEEKLY', repeatWeekdays: days };
  }
  const month = text.match(/^每(?:个)?月(\d{1,2})\s*[号日]?$/);
  if (month) return { repeatType: 'MONTHLY', repeatDayOfMonth: Number(month[1]) };
  if (text === '每月' || text === '每个月') return { repeatType: 'MONTHLY' };
  if (text === '每年') return { repeatType: 'YEARLY' };
  return { repeatType: 'NONE' };
}

function tokenKey(token) {
  return `${token.type}:${token.start}:${token.end}`;
}

function titleFromTokens(raw, tokens) {
  let title = '';
  let cursor = 0;
  [...tokens].sort((a, b) => a.start - b.start).forEach((t) => {
    if (t.start < cursor) return;
    title += raw.slice(cursor, t.start) + ' ';
    cursor = t.end;
  });
  title += raw.slice(cursor);
  return title.replace(/\s+/g, ' ').replace(/^[,，。.、;；:：\-\s]+/, '').replace(/[,，。.、;；:：\-\s]+$/, '').trim();
}

function parseSmartText(input, cancelled) {
  const raw = String(input || '');
  const patterns = [
    { type: 'tag', re: /#([^\s#]+)/g },
    { type: 'list', re: /@([^\s@]+)/g },
    { type: 'star', re: /[!！]/g },
    { type: 'myday', re: /我的一天/g },
    { type: 'repeat', re: /工作日|每天|每日|每(?:个)?(?:周|星期)[一二三四五六日天7]?|每(?:个)?月\d{1,2}\s*[号日]?|每月|每个月|每年/g },
    { type: 'date', re: /大后天|后天|明天|明日|今天|今日|(?:下)?(?:个)?周[一二三四五六日天7]|(?:下)?(?:个)?星期[一二三四五六日天7]|\d+\s*天[后之過过]|\d{4}-\d{1,2}-\d{1,2}|\d{1,2}\s*月\s*\d{1,2}\s*[日号]|(?<![\d/])\d{1,2}[/\-]\d{1,2}(?![\d/])|下周/g },
    { type: 'time', re: /(?:上午|早上|中午|下午|晚上|傍晚)?\s*\d{1,2}[:：]\d{1,2}|(?:上午|早上|中午|下午|晚上|傍晚)?\s*\d{1,2}\s*[点點时時]\s*(?:半|\d{1,2})?\s*分?/g },
  ];
  const found = [];
  patterns.forEach((pattern, priority) => {
    let m;
    while ((m = pattern.re.exec(raw))) {
      found.push({ type: pattern.type, raw: m[0], start: m.index, end: m.index + m[0].length, priority, match: m });
    }
  });
  found.sort((a, b) => a.start - b.start || a.priority - b.priority || b.end - a.end);
  const tokens = [];
  let lastEnd = -1;
  found.forEach((item) => {
    if (item.start < lastEnd) return;
    let value = null;
    let label = item.raw;
    if (item.type === 'tag') { value = item.match[1]; label = `#${value}`; }
    else if (item.type === 'list') { value = item.match[1]; label = `@${value}`; }
    else if (item.type === 'star') { value = true; label = '重要'; }
    else if (item.type === 'myday') { value = true; label = '我的一天'; }
    else if (item.type === 'repeat') {
      value = parseSmartRepeat(item.raw);
      label = value.repeatType === 'WEEKLY' && value.repeatWeekdays.length
        ? `每周${'一二三四五六日'[value.repeatWeekdays[0] - 1]}`
        : value.repeatType === 'DAILY' && value.repeatWeekdays.length === 5 ? '工作日' : REPEAT_LABELS[value.repeatType] || item.raw;
    } else if (item.type === 'date') { value = parseSmartDate(item.raw); label = value ? fmtDue(value) : item.raw; }
    else if (item.type === 'time') { value = parseSmartTime(item.raw); label = value || item.raw; }
    if (item.type === 'time' && !value) return;
    const token = { id: tokenKey(item), type: item.type, raw: item.raw, start: item.start, end: item.end, value, label };
    tokens.push(token);
    lastEnd = item.end;
  });
  const active = tokens.filter((t) => !(cancelled && cancelled.has(tokenKey(t))));
  const first = (type) => active.find((t) => t.type === type);
  const date = first('date');
  const time = first('time');
  const list = first('list');
  const repeat = first('repeat');
  const repeatValue = repeat ? repeat.value : { repeatType: 'NONE' };
  return {
    title: titleFromTokens(raw, active),
    dueDate: date ? date.value : null,
    dueTime: time ? time.value : null,
    reminderAt: null,
    listName: list ? list.value : null,
    tagNames: active.filter((t) => t.type === 'tag').map((t) => t.value),
    important: active.some((t) => t.type === 'star'),
    priority: active.some((t) => t.type === 'star') ? 3 : 0,
    myDay: active.some((t) => t.type === 'myday'),
    repeatType: repeatValue.repeatType || 'NONE',
    repeatInterval: 1,
    repeatWeekdays: repeatValue.repeatWeekdays || [],
    repeatDayOfMonth: repeatValue.repeatDayOfMonth || null,
    repeatUntil: null,
    repeatCount: null,
    repeatOccurrence: 1,
    tokens: active,
    allTokens: tokens,
  };
}

function reconcileQuickDraft(raw) {
  const previous = quickDraft;
  const parsed = parseSmartText(raw, new Set());
  if (!previous) {
    quickDraft = { raw, cancelled: new Set() };
    return;
  }
  const cancelled = new Set();
  previous.cancelled.forEach((oldKey) => {
    const [type, start, end] = oldKey.split(':');
    const oldRaw = previous.raw.slice(Number(start), Number(end));
    const candidates = parsed.allTokens.filter((t) => t.type === type && t.raw === oldRaw);
    const match = candidates.find((t) => t.start === Number(start)) || candidates[0];
    if (match) cancelled.add(tokenKey(match));
  });
  quickDraft = { raw, cancelled };
}

function quickParse() {
  const raw = els.quickAdd.value;
  if (!quickDraft || quickDraft.raw !== raw) reconcileQuickDraft(raw);
  return parseSmartText(raw, quickDraft.cancelled);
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
  const icons = { date: 'calendar', time: 'clock', tag: 'hash', list: 'folder', star: 'star', repeat: 'repeat', myday: 'sun' };
  const names = { date: '日期', time: '时间', tag: '标签', list: '清单', star: '重要', repeat: '重复', myday: '我的一天' };
  els.parsePreview.innerHTML = `
    <span class="parse-preview-head">${ic('sparkles', 'ic-sm')}已识别</span>
    <span class="parse-token-list">${p.tokens.map((t) => `
      <button class="parse-token" data-parse-cancel="${escapeHtml(tokenKey(t))}" type="button" title="取消${names[t.type] || '语法'}识别，恢复原文">
        ${ic(icons[t.type] || 'sparkles', 'ic-sm')}${names[t.type] || '语法'} · ${escapeHtml(t.label || t.raw)}<span class="parse-token-cancel">${ic('x', 'ic-sm')}</span>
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

function normalizeServerTokens(tokens) {
  const aliases = { dueDate: 'date', dueTime: 'time', important: 'star', star: 'star', listName: 'list', tagName: 'tag', myDay: 'myday' };
  return tokens.map((t) => {
    const type = aliases[t.type] || t.type;
    const start = Number.isFinite(Number(t.start)) ? Number(t.start) : 0;
    const end = Number.isFinite(Number(t.end)) ? Number(t.end) : start + String(t.raw || '').length;
    return Object.assign({}, t, { type, start, end, id: tokenKey({ type, start, end }) });
  });
}

function parsedFromServer(raw, parsed, cancelled) {
  if (!Array.isArray(parsed.tokens)) {
    const local = parseSmartText(raw, cancelled);
    const merged = Object.assign({}, parsed, local, {
      // 本地解析确保裸“3点”等规则与预览一致，同时保留旧接口特有的提醒字段。
      reminderAt: parsed.reminderAt || null,
      tokens: local.tokens,
      allTokens: local.allTokens,
    });
    const cancelledTypes = new Set(local.allTokens.filter((t) => cancelled.has(tokenKey(t))).map((t) => t.type));
    if (!merged.dueDate && !cancelledTypes.has('date')) {
      if (local.dueTime) merged.dueDate = inferDueDateForTime(local.dueTime);
      else if (local.repeatType && local.repeatType !== 'NONE' && !cancelledTypes.has('repeat')) merged.dueDate = parsed.dueDate || null;
    }
    return merged;
  }
  const allTokens = normalizeServerTokens(parsed.tokens);
  const cancelledSpans = allTokens.filter((t) => cancelled.has(tokenKey(t)));
  const isCancelled = (token) => cancelled.has(tokenKey(token)) || cancelledSpans.some((span) =>
    token.start < span.end && token.end > span.start);
  const active = allTokens.filter((t) => !isCancelled(t));
  const first = (type) => active.find((t) => t.type === type);
  const valueOf = (token) => token && typeof token.value === 'object' ? token.value : null;
  const dateToken = first('date');
  const timeToken = first('time');
  const repeatToken = first('repeat');
  const repeatValue = valueOf(repeatToken) || {};
  const listToken = first('list');
  const listValue = valueOf(listToken);
  const tagTokens = active.filter((t) => t.type === 'tag');
  const cancelledTypes = new Set(allTokens.filter(isCancelled).map((t) => t.type));
  const timeValue = timeToken ? (valueOf(timeToken)?.dueTime || valueOf(timeToken)?.value || timeToken.value) : null;
  const rawRepeatType = repeatToken ? (repeatValue.repeatType || repeatToken.value || 'NONE') : 'NONE';
  const repeatType = rawRepeatType === 'WEEKDAYS' ? 'DAILY' : rawRepeatType;
  let dueDate = dateToken ? (valueOf(dateToken)?.dueDate || valueOf(dateToken)?.value || dateToken.value) : null;
  if (!dueDate && repeatToken && !cancelledTypes.has('repeat') && !cancelledTypes.has('date')) dueDate = parsed.dueDate || null;
  if (!dueDate && timeValue) dueDate = inferDueDateForTime(timeValue);
  const repeatWeekdays = repeatToken
    ? (Array.isArray(repeatValue.repeatWeekdays) ? repeatValue.repeatWeekdays : String(repeatValue.repeatWeekdays || '').split(/[,，\s]+/).map(Number).filter((n) => n >= 1 && n <= 7))
    : [];
  const hasStarTokens = allTokens.some((t) => t.type === 'star');
  const hasMyDayTokens = allTokens.some((t) => t.type === 'myday');
  return {
    title: titleFromTokens(raw, active),
    dueDate,
    dueTime: timeValue || null,
    reminderAt: first('reminder') ? first('reminder').value : (parsed.reminderAt || null),
    listName: listToken ? (listValue?.name || listValue?.listName || listToken.value) : (cancelledTypes.has('list') ? null : parsed.listName || null),
    tagNames: tagTokens.length ? tagTokens.map((t) => valueOf(t)?.name || t.value) : (cancelledTypes.has('tag') ? [] : (parsed.tagNames || [])),
    important: active.some((t) => t.type === 'star') || (!hasStarTokens && !cancelledTypes.has('star') && !!parsed.important),
    priority: first('priority') ? priorityOf({ priority: valueOf(first('priority'))?.value || first('priority').value }) : (active.some((t) => t.type === 'star') ? 3 : 0),
    myDay: active.some((t) => t.type === 'myday') || (!hasMyDayTokens && !cancelledTypes.has('myday') && !!parsed.myDay),
    repeatType: repeatToken ? repeatType : 'NONE',
    repeatInterval: repeatValue.repeatInterval || parsed.repeatInterval || 1,
    repeatWeekdays: repeatType === 'WEEKLY' || (repeatType === 'DAILY' && repeatWeekdays.length) ? repeatWeekdays : [],
    repeatDayOfMonth: repeatType === 'MONTHLY' ? (repeatValue.repeatDayOfMonth || parsed.repeatDayOfMonth || null) : null,
    repeatUntil: repeatToken ? (repeatValue.repeatUntil || parsed.repeatUntil || null) : null,
    repeatCount: repeatToken ? (repeatValue.repeatCount || parsed.repeatCount || null) : null,
    repeatOccurrence: repeatToken ? (repeatValue.repeatOccurrence || parsed.repeatOccurrence || 1) : 1,
    tokens: active,
    allTokens,
  };
}

async function parseSmartRequest(raw) {
  const parsed = await api('/api/tasks/parse-smart', { method: 'POST', body: JSON.stringify({ text: raw }) });
  return parsedFromServer(raw, parsed, quickDraft ? quickDraft.cancelled : new Set());
}

async function resolveQuickList(name) {
  let listId = state.view.startsWith('list:') ? state.view.slice(5) : null;
  if (name) {
    const match = [...state.lists.values()].find((l) => !l.deleted && l.name === name);
    if (match) listId = match.id;
    else {
      toast(`未找到清单“${name}”，任务将归入未归类`, 'error');
      listId = null;
    }
  }
  return listId;
}

async function resolveQuickTags(names) {
  const ids = state.view.startsWith('tag:') ? [state.view.slice(4)] : [];
  for (const name of names || []) {
    let tag = [...state.tags.values()].find((g) => !g.deleted && g.name === name);
    if (!tag) tag = await createTag(name);
    if (tag && !ids.includes(tag.id)) ids.push(tag.id);
  }
  return ids;
}

async function createTaskSmart(rawText) {
  const raw = String(rawText || '');
  if (!raw.trim()) return null;
  try {
    const p = await parseSmartRequest(raw);
    if (!p.title) { toast('识别后没有任务标题，请补充内容或取消部分识别', 'error'); return null; }
    const listId = await resolveQuickList(p.listName);
    const tagIds = await resolveQuickTags(p.tagNames);
    const body = {
      title: p.title,
      listId,
      tagIds,
      dueDate: p.dueDate,
      dueTime: p.dueTime,
      reminderAt: p.reminderAt || null,
      priority: priorityName(p.priority || 0),
      important: !!p.important || Number(p.priority || 0) === 3,
      myDayDate: p.myDay || shouldDefaultMyDay() ? todayStr() : null,
      repeatType: p.repeatType === 'WEEKDAYS' ? 'DAILY' : (p.repeatType || 'NONE'),
      repeatInterval: p.repeatInterval || 1,
      repeatWeekdays: (p.repeatWeekdays || []).join(','),
      repeatDayOfMonth: p.repeatDayOfMonth || null,
      repeatUntil: p.repeatUntil || null,
      repeatCount: p.repeatCount || null,
      repeatOccurrence: p.repeatOccurrence || 1,
    };
    const created = await api('/api/tasks', { method: 'POST', body: JSON.stringify(body) });
    await syncNow();
    if (created && created.id) {
      state.selectedTaskId = created.id;
      renderAll();
    }
    const parts = [];
    if (p.dueDate) parts.push(`截止 ${fmtDue(p.dueDate)}`);
    if (p.dueTime) parts.push(`时间 ${p.dueTime}`);
    if (p.reminderAt) parts.push(`提醒 ${p.reminderAt.replace('T', ' ')}`);
    if (p.important || p.priority) parts.push('重要/高优先级');
    if (p.repeatType && p.repeatType !== 'NONE') parts.push(`重复 ${REPEAT_LABELS[p.repeatType] || p.repeatType}`);
    if (p.myDay) parts.push('我的一天');
    if (p.listName) parts.push(`清单 ${p.listName}`);
    if ((p.tagNames || []).length) parts.push('标签 ' + p.tagNames.map((n) => '#' + n).join(' '));
    if (parts.length) toast('已识别: ' + parts.join(' · '), 'success');
    return created;
  } catch (e) { toast(e.message, 'error'); return null; }
}

async function submitQuickAdd() {
  const raw = els.quickAdd.value;
  if (!raw.trim()) return;
  const p = quickParse();
  if (!p.title) { toast('识别后没有任务标题，请补充内容或取消部分识别', 'error'); return; }
  const created = await createTaskSmart(raw);
  if (created) {
    els.quickAdd.value = '';
    quickDraft = null;
    els.parsePreview.classList.add('hidden');
    els.parsePreview.innerHTML = '';
  }
}

async function openQuickDetail() {
  const raw = els.quickAdd.value;
  if (!raw.trim()) { openCreateModal(); return; }
  const p = await parseSmartRequest(raw);
  if (!p.title) { toast('识别后没有任务标题，请补充内容或取消部分识别', 'error'); return; }
  const listId = await resolveQuickList(p.listName);
  const tagIds = await resolveQuickTags(p.tagNames);
  openCreateModal(p.dueDate, p.dueTime, null, {
    title: p.title,
    listId,
    tagIds,
    reminderAt: p.reminderAt,
    important: p.important,
    priority: p.priority,
    myDayDate: p.myDay ? todayStr() : null,
    repeatType: p.repeatType,
    repeatWeekdays: p.repeatWeekdays,
    repeatDayOfMonth: p.repeatDayOfMonth,
    repeatUntil: p.repeatUntil,
    repeatCount: p.repeatCount,
    repeatOccurrence: p.repeatOccurrence,
  });
  els.quickAdd.value = '';
  quickDraft = null;
  els.parsePreview.classList.add('hidden');
  els.parsePreview.innerHTML = '';
}

async function saveTaskField(id, overrides) {
  const t = state.tasks.get(id);
  if (!t) return false;
  try {
    await api('/api/tasks/' + id, { method: 'PUT', body: JSON.stringify(taskRequestFrom(t, overrides)) });
    await syncNow();
    return true;
  } catch (e) {
    toast(e.message, 'error');
    return false;
  }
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
  const next = !isImportant(t);
  await saveTaskField(id, { important: next, priority: next ? 3 : 0 });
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
  if (!confirm('确定删除这个任务吗？可在回收站恢复。')) return;
  try {
    await api('/api/tasks/' + id, { method: 'DELETE' });
    state.selectedTaskId = null;
    await syncNow();
    toast('已移入回收站', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

async function restoreTask(id) {
  try {
    await api('/api/tasks/' + id + '/restore', { method: 'POST' });
    await syncNow();
    toast('任务已恢复', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

async function permanentDeleteTask(id) {
  if (!confirm('彻底删除后将无法恢复，确定吗？')) return;
  try {
    await api('/api/tasks/' + id + '/permanent', { method: 'DELETE' });
    if (state.selectedTaskId === id) state.selectedTaskId = null;
    await syncNow();
    toast('已彻底删除', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

async function clearCompleted() {
  if (!confirm('确定清除所有已完成任务吗？（会进入回收站）')) return;
  try {
    const r = await api('/api/tasks/completed', { method: 'DELETE' });
    toast(`已清除 ${r.deleted} 个任务`, 'success');
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 步骤 ---------------- */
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

/* ---------------- 附件 ---------------- */
async function uploadFiles(taskId, files) {
  for (const file of files) {
    try {
      const fd = new FormData();
      fd.append('file', file);
      await api(`/api/tasks/${taskId}/attachments`, { method: 'POST', body: fd });
    } catch (e) {
      if (e.code === 'STORAGE_QUOTA_EXCEEDED') {
        toast(`存储空间已满: ${e.message}（可删除旧附件或前往设置-会员与存储扩容）`, 'error');
      } else {
        toast(`上传 ${file.name} 失败: ${e.message}`, 'error');
      }
    }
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

/* ---------------- 清单 / 分组 ---------------- */
async function createList(name, folderId, color, icon) {
  name = (name || '').trim();
  if (!name) return;
  try {
    await api('/api/lists', {
      method: 'POST',
      body: JSON.stringify({ name, folderId: folderId || null, color: color || null, icon: icon || null }),
    });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function updateList(id, name, folderId, color, icon) {
  try {
    await api('/api/lists/' + id, {
      method: 'PUT',
      body: JSON.stringify({ name, folderId: folderId || null, color: color || null, icon: icon || null }),
    });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteList(id) {
  const l = state.lists.get(id);
  if (!confirm(`确定删除清单“${l ? l.name : ''}”吗？清单内的任务会变为未归类。`)) return;
  try {
    await api('/api/lists/' + id, { method: 'DELETE' });
    if (state.view === 'list:' + id) {
      clearTimeout(searchTimer);
      state.view = 'all';
    }
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function createFolder(name) {
  name = (name || '').trim();
  if (!name) return;
  try {
    await api('/api/folders', { method: 'POST', body: JSON.stringify({ name }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function renameFolder(id, name) {
  name = (name || '').trim();
  if (!name) return;
  try {
    await api('/api/folders/' + id, { method: 'PUT', body: JSON.stringify({ name }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

async function deleteFolder(id) {
  const f = state.folders.get(id);
  if (!confirm(`确定删除分组“${f ? f.name : ''}”吗？组内清单将变为未分组（不会删除清单）。`)) return;
  try {
    await api('/api/folders/' + id, { method: 'DELETE' });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 标签 ---------------- */

/** 任务的标签 chips（详情面板 / 新建任务弹窗共用） */
function tagChipsHtml(tagIds) {
  const ids = tagIds || [];
  if (!ids.length) return '';
  return ids.map((gid) => {
    const g = state.tags.get(gid);
    if (!g || g.deleted) return '';
    return `<span class="tag-chip" data-tag="${attr(g.id)}">${ic('hash', 'ic-hash')}${escapeHtml(g.name)}
      <button class="tag-chip-remove" data-tag-remove="${attr(g.id)}" title="移除标签">${ic('x', 'ic-sm')}</button>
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
let tagPickerTarget = null;   // { taskId } 或 { draft: true }（对应全局 createTags）
function openTagPicker(target) {
  if (els.tagPicker.classList.contains('hidden')) tagPickerReturnFocus = document.activeElement;
  tagPickerTarget = target;
  const selected = target.taskId
    ? ((state.tasks.get(target.taskId) || {}).tagIds || [])
    : createTags;
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagPickerList.innerHTML = tags.map((g) => `
    <button class="tag-picker-item ${selected.includes(g.id) ? 'on' : ''}" data-pick="${attr(g.id)}" type="button" aria-pressed="${selected.includes(g.id)}">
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
  setTimeout(() => els.tagPickerNew.focus(), 0);
}

function closeTagPicker() {
  if (els.tagPicker.classList.contains('hidden')) return;
  els.tagPicker.classList.add('hidden');
  tagPickerTarget = null;
  if (tagPickerReturnFocus && tagPickerReturnFocus.focus) tagPickerReturnFocus.focus();
  tagPickerReturnFocus = null;
}

/** 浮层内勾选/取消勾选标签（任务侧即时写回服务端） */
async function toggleTagInPicker(tagId) {
  if (!tagPickerTarget) return;
  if (tagPickerTarget.taskId) {
    const t = state.tasks.get(tagPickerTarget.taskId);
    if (!t) return;
    const cur = (t.tagIds || []).slice();
    const i = cur.indexOf(tagId);
    if (i >= 0) cur.splice(i, 1);
    else cur.push(tagId);
    await saveTaskField(t.id, { tagIds: cur });
  } else {
    const i = createTags.indexOf(tagId);
    if (i >= 0) createTags.splice(i, 1);
    else createTags.push(tagId);
    renderCreateTags();
  }
  const box = [...els.tagPickerList.querySelectorAll('[data-pick]')].find((el) => el.dataset.pick === tagId);
  if (box) {
    box.classList.toggle('on');
    box.setAttribute('aria-pressed', String(box.classList.contains('on')));
  }
}

/** 浮层内新建标签并立即勾选 */
async function createTagFromPicker() {
  const name = (els.tagPickerNew.value || '').trim();
  if (!name) return;
  const g = await createTag(name);
  if (!g) return;
  els.tagPickerNew.value = '';
  if (tagPickerTarget) {
    if (tagPickerTarget.taskId) {
      const t = state.tasks.get(tagPickerTarget.taskId);
      if (t) {
        await saveTaskField(t.id, { tagIds: (t.tagIds || []).concat([g.id]) });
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
async function removeTagFromTask(taskId, tagId) {
  const t = state.tasks.get(taskId);
  if (!t) return;
  await saveTaskField(taskId, { tagIds: (t.tagIds || []).filter((x) => x !== tagId) });
}

/** 新建标签（同名返回 null 并提示，与服务端唯一约束一致） */
async function createTag(name) {
  name = (name || '').trim();
  if (!name) return null;
  const dup = [...state.tags.values()].find((g) => !g.deleted && g.name === name);
  if (dup) { toast(`标签“${name}”已存在`, 'error'); return null; }
  try {
    const g = await api('/api/tags', { method: 'POST', body: JSON.stringify({ name }) });
    await syncNow();
    toast(`标签「${name}」已创建`, 'success');
    return g;
  } catch (e) { toast(e.message, 'error'); return null; }
}

/** 重命名标签 */
async function renameTag(id, name) {
  name = (name || '').trim();
  if (!name) return;
  try {
    await api('/api/tags/' + id, { method: 'PUT', body: JSON.stringify({ name }) });
    await syncNow();
  } catch (e) { toast(e.message, 'error'); }
}

/** 删除标签（软删除：任务上的引用保留，UI 隐藏该标签） */
async function deleteTag(id) {
  const g = state.tags.get(id);
  if (!g) return;
  if (!confirm(`确定删除标签“${g.name}”吗？任务上的该标签引用会保留但不再显示。`)) return;
  try {
    await api('/api/tags/' + id, { method: 'DELETE' });
    if (state.view === 'tag:' + id) {
      clearTimeout(searchTimer);
      state.view = 'all';
    }
    await syncNow();
    toast(`标签「${g.name}」已删除`);
  } catch (e) { toast(e.message, 'error'); }
}

/** 管理标签弹窗 */
function openTagModal() {
  renderTagManageList();
  els.tagNewName.value = '';
  showModal(els.tagModal, els.tagNewName);
}

function closeTagModal() {
  hideModal(els.tagModal);
}

function renderTagManageList() {
  const tags = [...state.tags.values()].filter((g) => !g.deleted);
  els.tagManageList.innerHTML = tags.map((g) => {
    const n = liveTasks().filter((t) => (t.tagIds || []).includes(g.id)).length;
    return `<div class="tag-manage-row" data-row="${attr(g.id)}">
      <span class="nav-icon">${ic('hash')}</span>
      <span class="tag-manage-name" data-name="${attr(g.id)}">${escapeHtml(g.name)}</span>
      <span class="tag-manage-count">${n} 个任务</span>
      <button class="icon-btn icon-btn-sm" data-tag-rename="${attr(g.id)}" title="重命名">${ic('pencil', 'ic-sm')}</button>
      <button class="icon-btn icon-btn-sm" data-tag-delete="${attr(g.id)}" title="删除">${ic('x', 'ic-sm')}</button>
    </div>`;
  }).join('') || '<div class="sidebar-empty">还没有标签，在下方新建</div>';

  els.tagManageList.querySelectorAll('[data-tag-rename]').forEach((b) =>
    b.addEventListener('click', () => startRenameTag(b.dataset.tagRename)));
  els.tagManageList.querySelectorAll('[data-tag-delete]').forEach((b) =>
    b.addEventListener('click', () => deleteTag(b.dataset.tagDelete)));
}

/** 进入重命名态（行内输入框，回车保存 / Esc 取消） */
function startRenameTag(id) {
  const row = [...els.tagManageList.querySelectorAll('[data-row]')].find((el) => el.dataset.row === id);
  const g = state.tags.get(id);
  if (!row || !g) return;
  const nameEl = [...row.querySelectorAll('[data-name]')].find((el) => el.dataset.name === id);
  const input = document.createElement('input');
  input.className = 'tag-manage-rename';
  input.value = g.name;
  input.maxLength = 64;
  nameEl.replaceWith(input);
  input.focus();
  input.select();
  const commit = async () => { await renameTag(id, input.value); renderTagManageList(); };
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); commit(); }
    if (e.key === 'Escape') { e.preventDefault(); renderTagManageList(); }
  });
  input.addEventListener('blur', commit);
}

/** 管理标签弹窗底部的新建 */
async function confirmNewTag() {
  const name = (els.tagNewName.value || '').trim();
  if (!name) { els.tagNewName.focus(); return; }
  const g = await createTag(name);
  if (!g) return;
  els.tagNewName.value = '';
  renderTagManageList();
  renderAll();
}

/* ---------------- 搜索与筛选 ---------------- */
function pruneSearchFilters() {
  if (state.searchListId) {
    const list = state.lists.get(state.searchListId);
    if (!list || list.deleted) state.searchListId = '';
  }
  if (state.searchTagId) {
    const tag = state.tags.get(state.searchTagId);
    if (!tag || tag.deleted) state.searchTagId = '';
  }
}

function hasSearchFilters() {
  return !!(state.searchListId || state.searchTagId || state.searchPriority !== '' ||
    state.searchFrom || state.searchTo || state.searchCompleted);
}

function clearSearchFilters() {
  state.searchListId = '';
  state.searchTagId = '';
  state.searchPriority = '';
  state.searchFrom = '';
  state.searchTo = '';
  state.searchCompleted = '';
  renderSearchFilters();
}

function searchQueryString() {
  const params = new URLSearchParams();
  if (state.searchKeyword.trim()) params.set('q', state.searchKeyword.trim());
  if (state.searchListId) params.set('listId', state.searchListId);
  if (state.searchTagId) params.set('tagId', state.searchTagId);
  if (state.searchPriority !== '') params.set('priority', priorityName(state.searchPriority));
  if (state.searchFrom) params.set('from', state.searchFrom);
  if (state.searchTo) params.set('to', state.searchTo);
  if (state.searchCompleted) params.set('completed', state.searchCompleted);
  params.set('sort', state.sort);
  return params.toString();
}

async function refreshSearchResults() {
  if (!state.online || !state.view.startsWith('search:')) return;
  try {
    const result = await api('/api/tasks?' + searchQueryString());
    if (Array.isArray(result)) applyTaskDtos(result);
    renderAll();
  } catch (e) {
    // 搜索保留本地缓存结果；旧服务端不支持新筛选参数时也不影响离线体验。
    if (e.status !== 400 && e.status !== 404 && state.online) console.warn('搜索接口不可用，使用本地结果', e);
  }
}

function performSearch() {
  clearTimeout(searchTimer);
  const kw = els.searchInput.value.trim();
  if (!kw && !hasSearchFilters()) {
    clearSearchFilters();
    setView('myday');
    return;
  }
  if (state.searchFrom && state.searchTo && state.searchFrom > state.searchTo) {
    toast('开始日期不能晚于结束日期', 'error');
    return;
  }
  state.searchKeyword = kw;
  state.view = 'search:' + kw;
  state.feature = null;
  state.selectedTaskId = null;
  state.batchMode = false;
  state.selectedTaskIds.clear();
  closeBatchModal();
  renderAll();
  refreshSearchResults();
}

function scheduleSearch() {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(performSearch, 350);
}

/* ---------------- 清单编辑弹窗 ---------------- */
function openListModal(listId) {
  listEditId = listId || null;
  const l = listId ? state.lists.get(listId) : null;
  els.listModalTitle.textContent = l ? '编辑清单' : '新建清单';
  els.listEditName.value = l ? l.name : '';
  // 分组下拉
  const folders = [...state.folders.values()].filter((f) => !f.deleted);
  els.listEditFolder.innerHTML = '<option value="">未分组</option>' +
    folders.map((f) => `<option value="${attr(f.id)}" ${l && l.folderId === f.id ? 'selected' : ''}>${escapeHtml(f.name)}</option>`).join('');
  listEditIcon = l && l.icon ? l.icon : '📋';
  listEditColor = l && l.color ? safeColor(l.color) : COLORS[0];
  renderEmojiPicker();
  renderColorPicker();
  showModal(els.listModal, els.listEditName);
}

let emojiCategoryIndex = 0;

function renderEmojiPicker() {
  const cats = (typeof EMOJI_CATEGORIES !== 'undefined') ? EMOJI_CATEGORIES : [{ name: '常用', icons: ['📋'] }];
  if (emojiCategoryIndex >= cats.length) emojiCategoryIndex = 0;
  const cat = cats[emojiCategoryIndex];
  const tabs = cats.map((c, i) =>
    `<button type="button" class="emoji-tab ${i === emojiCategoryIndex ? 'active' : ''}" data-cat="${attr(i)}" aria-pressed="${i === emojiCategoryIndex}">${c.name}</button>`).join('');
  const icons = cat.icons.map((e) =>
    `<button type="button" class="emoji-btn ${e === listEditIcon ? 'active' : ''}" data-emoji="${attr(e)}" aria-pressed="${e === listEditIcon}">${escapeHtml(e)}</button>`).join('');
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
    `<button type="button" class="color-btn ${c === listEditColor ? 'active' : ''}" data-color="${attr(c)}" style="background:${c}" aria-pressed="${c === listEditColor}"></button>`).join('');
  els.colorPicker.querySelectorAll('[data-color]').forEach((b) =>
    b.addEventListener('click', () => {
      listEditColor = b.dataset.color;
      renderColorPicker();
    }));
}

async function confirmListEdit() {
  const name = els.listEditName.value.trim();
  if (!name) { toast('请填写清单名称', 'error'); return; }
  const folderId = els.listEditFolder.value || null;
  if (listEditId) {
    await updateList(listEditId, name, folderId, listEditColor, listEditIcon);
  } else {
    await createList(name, folderId, listEditColor, listEditIcon);
  }
  hideModal(els.listModal);
}

/* ---------------- 分组弹窗 ---------------- */
function openFolderModal(folderId) {
  folderEditId = folderId || null;
  const f = folderId ? state.folders.get(folderId) : null;
  els.folderModalTitle.textContent = f ? '重命名分组' : '新建分组';
  els.folderConfirm.textContent = f ? '保存' : '创建';
  els.folderName.value = f ? f.name : '';
  showModal(els.folderModal, els.folderName);
}

async function confirmFolder() {
  const name = els.folderName.value.trim();
  if (!name) { toast('请填写分组名称', 'error'); return; }
  if (folderEditId) await renameFolder(folderEditId, name);
  else await createFolder(name);
  hideModal(els.folderModal);
}

/* ---------------- 设置弹窗（外观 / 提醒 / 账号与同步 / API Key / 关于） ---------------- */
async function openSettingsModal() {
  switchSettingsTab('appearance');
  els.apikeyName.value = '';
  els.settingsAutoSync.checked = state.autoSync;
  els.notifySound.checked = state.notifySound;
  els.notifySummary.checked = state.notifySummary;
  closeApikeyCreatedBox();
  showModal(els.settingsModal, els.settingsTabAppearance);
  updateNotifyButton();
  await Promise.all([refreshApikeyList(), refreshBillingInfo()]);
}

function switchSettingsTab(tab) {
  ['appearance', 'notifications', 'account', 'apikey', 'billing', 'about'].forEach((key) => {
    const active = key === tab;
    const tabEl = $(`settings-tab-${key}`);
    const panelEl = $(`settings-panel-${key}`);
    if (tabEl) {
      tabEl.classList.toggle('active', active);
      tabEl.setAttribute('aria-pressed', String(active));
      tabEl.setAttribute('aria-selected', String(active));
    }
    if (panelEl) panelEl.classList.toggle('hidden', !active);
  });
  if (tab === 'account' && els.settingsSyncStatus) els.settingsSyncStatus.textContent = els.syncText.textContent;
  if (tab === 'notifications') updateNotifyButton();
  if (tab === 'billing' || tab === 'apikey') refreshBillingInfo();
}

function closeSettingsModal() {
  hideModal(els.settingsModal);
  closeApikeyCreatedBox();
}

function closeApikeyCreatedBox() {
  els.apikeyCreatedBox.classList.add('hidden');
  els.apikeyCreatedValue.textContent = '';
}

async function refreshApikeyList() {
  try {
    renderApikeyList(await api('/api/keys'));
  } catch (e) { toast(e.message, 'error'); }
}

function renderApikeyList(keys) {
  if (!keys.length) {
    els.apikeyList.innerHTML = '<div class="apikey-empty">还没有 API Key，创建一个供 MCP 客户端接入使用。</div>';
    return;
  }
  els.apikeyList.innerHTML = keys.map((k) => `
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

async function createApiKey() {
  const name = els.apikeyName.value.trim();
  if (!name) { toast('请填写名称', 'error'); els.apikeyName.focus(); return; }
  try {
    const created = await api('/api/keys', { method: 'POST', body: JSON.stringify({ name }) });
    els.apikeyName.value = '';
    // 完整 key 仅此一次展示
    els.apikeyCreatedName.textContent = created.name;
    els.apikeyCreatedValue.textContent = created.key;
    els.apikeyCreatedBox.classList.remove('hidden');
    await refreshApikeyList();
    toast('Key 已创建，请立即复制保存', 'success');
  } catch (e) {
    if (e.code === 'PRO_REQUIRED') {
      toast('创建 API Key 需要开通 Pro 永久买断版', 'error');
      updateApikeyProGate(false);
    } else {
      toast(e.message, 'error');
    }
  }
}

let billingState = { entitlement: null, products: [] };

function fmtQuotaBytes(bytes) {
  if (bytes == null || !Number.isFinite(Number(bytes))) return '不限';
  const n = Number(bytes);
  if (n >= Number.MAX_SAFE_INTEGER / 2) return '不限';
  if (n >= 1024 * 1024 * 1024) return (n / 1024 / 1024 / 1024).toFixed(2).replace(/\.00$/, '') + ' GB';
  return fmtSize(n);
}

function fmtPriceYuan(cents) {
  return '¥' + ((Number(cents) || 0) / 100).toFixed(2).replace(/\.00$/, '');
}

async function refreshBillingInfo() {
  if (!state.token || !els.billingPlanName) return;
  try {
    const [entitlement, products] = await Promise.all([
      api('/api/billing/entitlement'),
      api('/api/billing/products'),
    ]);
    billingState = { entitlement, products: Array.isArray(products) ? products : [] };
    renderBillingPanel();
  } catch (e) {
    if (els.billingPlanMeta) els.billingPlanMeta.textContent = '加载权益信息失败: ' + e.message;
  }
}

function updateApikeyProGate(hasPro) {
  if (els.apikeyProBanner) els.apikeyProBanner.classList.toggle('hidden', !!hasPro);
  if (els.apikeyCreate) els.apikeyCreate.disabled = !hasPro;
  if (els.apikeyName) els.apikeyName.disabled = !hasPro;
}

function renderBillingPanel() {
  const ent = billingState.entitlement;
  if (!ent) return;
  const hasPro = !!ent.proLifetime;
  updateApikeyProGate(hasPro);

  els.billingPlanName.textContent = hasPro ? 'CloudTodo Pro 永久买断版' : '免费版';
  els.billingPlanBadge.textContent = hasPro ? 'Pro 永久有效' : (ent.deployMode === 'self-hosted' ? '自部署未激活' : '免费版');
  els.billingPlanBadge.classList.toggle('is-pro', hasPro);
  const metaParts = [];
  if (hasPro && ent.proActivatedAt) metaParts.push('激活于 ' + fmtLocalDate(ent.proActivatedAt));
  if (ent.cloudActive && ent.cloudExpireAt) metaParts.push('官方云扩容有效至 ' + fmtLocalDate(ent.cloudExpireAt));
  else metaParts.push('云存储按系统基础配额生效');
  els.billingPlanMeta.textContent = metaParts.join(' · ');

  const used = Number(ent.storageUsedBytes || 0);
  const quota = Number(ent.storageQuotaBytes || 0);
  if (!ent.storageQuotaEnforced) {
    els.billingStorageText.textContent = `${fmtQuotaBytes(used)} / 不限（自部署模式）`;
    els.billingStoragePct.textContent = '无限制';
    els.billingStorageBar.style.width = '0%';
    els.billingStorageBar.classList.remove('is-exceeded');
    els.billingStorageWarn.classList.add('hidden');
  } else {
    const pct = quota > 0 ? Math.min(100, Math.round((used / quota) * 100)) : 0;
    els.billingStorageText.textContent = `${fmtQuotaBytes(used)} / ${fmtQuotaBytes(quota)}`;
    els.billingStoragePct.textContent = `${pct}%`;
    els.billingStorageBar.style.width = `${pct}%`;
    els.billingStorageBar.classList.toggle('is-exceeded', !!ent.storageExceeded);
    els.billingStorageWarn.classList.toggle('hidden', !ent.storageExceeded);
  }

  const products = billingState.products || [];
  if (!products.length) {
    els.billingProducts.innerHTML = '<div class="apikey-empty">暂无在售方案</div>';
  } else {
    els.billingProducts.innerHTML = products.map((p) => {
      const tag = p.productType === 'LICENSE' ? '永久买断' : `${p.durationDays || 365} 天扩容`;
      const btnLabel = ent.vibepayEnabled ? 'VibePay 购买' : '支付维护中';
      const btnDisabled = ent.vibepayEnabled ? '' : ' disabled';
      return `<div class="billing-product-item">
        <div class="billing-product-main">
          <div class="billing-product-title">${escapeHtml(p.name)} <span class="billing-mini-tag">${escapeHtml(tag)}</span></div>
          <div class="billing-muted">${escapeHtml(p.description || '')}</div>
        </div>
        <div class="billing-product-side">
          <strong class="billing-price">${fmtPriceYuan(p.priceCents)}</strong>
          <button class="btn btn-primary" type="button" data-buy-product="${attr(p.id)}"${btnDisabled}>${btnLabel}</button>
        </div>
      </div>`;
    }).join('');
    els.billingProducts.querySelectorAll('[data-buy-product]').forEach((b) =>
      b.addEventListener('click', () => createBillingOrder(b.dataset.buyProduct)));
  }

  const licenses = ent.licenses || [];
  if (!licenses.length) {
    els.billingLicenses.innerHTML = '<div class="apikey-empty">开通 Pro 永久买断版后，此处将展示您的自部署 License Key。</div>';
  } else {
    els.billingLicenses.innerHTML = licenses.map((l) => {
      const statusText = l.licenseStatus === 'ACTIVE' ? '有效' : '已吊销';
      return `<div class="billing-license-item">
        <div class="apikey-item-main">
          <code class="billing-license-key">${escapeHtml(l.licenseKey)}</code>
          <div class="apikey-item-meta">${escapeHtml(statusText)}${l.boundInstanceId ? ' · 已绑定 ' + escapeHtml(l.boundInstanceId) : ' · 未绑定实例'}</div>
        </div>
        <button class="btn btn-outline" type="button" data-copy-license="${attr(l.licenseKey)}">复制</button>
      </div>`;
    }).join('');
    els.billingLicenses.querySelectorAll('[data-copy-license]').forEach((b) =>
      b.addEventListener('click', () => copyTextValue(b.dataset.copyLicense)));
  }
}

async function redeemCode() {
  const code = (els.billingRedeemInput.value || '').trim();
  if (!code) { toast('请输入兑换码', 'error'); els.billingRedeemInput.focus(); return; }
  els.billingRedeemBtn.disabled = true;
  try {
    const res = await api('/api/billing/redeem', { method: 'POST', body: JSON.stringify({ code }) });
    els.billingRedeemInput.value = '';
    if (res && res.entitlement) {
      billingState.entitlement = res.entitlement;
      renderBillingPanel();
    } else {
      await refreshBillingInfo();
    }
    toast('兑换成功，权益已生效', 'success');
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    els.billingRedeemBtn.disabled = false;
  }
}

async function createBillingOrder(productId) {
  try {
    const res = await api('/api/billing/orders', {
      method: 'POST',
      body: JSON.stringify({ productId, channel: 'VIBEPAY' }),
    });
    if (res && res.payUrl) {
      window.open(res.payUrl, '_blank', 'noopener');
      toast('已创建订单，请在新页面完成付款', 'success');
    } else {
      toast('订单已创建: ' + (res && res.order ? res.order.orderNo : ''), 'success');
    }
  } catch (e) {
    toast(e.message, 'error');
  }
}

async function copyTextValue(text) {
  if (!text) return;
  try {
    if (!navigator.clipboard || !navigator.clipboard.writeText) throw new Error('no clipboard api');
    await navigator.clipboard.writeText(text);
    toast('已复制到剪贴板', 'success');
  } catch (e) {
    toast('复制失败，请手动选中复制', 'error');
  }
}

async function revokeApiKey(id) {
  if (!confirm('确定吊销这个 Key？使用它的 MCP 客户端将立即失去访问权限。')) return;
  try {
    await api('/api/keys/' + encodeURIComponent(id), { method: 'DELETE' });
    await refreshApikeyList();
    toast('已吊销', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

async function copyApiKey() {
  const key = els.apikeyCreatedValue.textContent;
  if (!key) return;
  try {
    if (!navigator.clipboard || !navigator.clipboard.writeText) throw new Error('no clipboard api');
    await navigator.clipboard.writeText(key);
  } catch (e) {
    // 回退：选中文本后 execCommand 复制（无剪贴板权限的环境）
    try {
      const range = document.createRange();
      range.selectNodeContents(els.apikeyCreatedValue);
      const sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(range);
      if (!document.execCommand('copy')) throw new Error('execCommand 失败');
      sel.removeAllRanges();
    } catch (e2) {
      toast('复制失败，请手动选择复制', 'error');
      return;
    }
  }
  toast('已复制到剪贴板', 'success');
}

/* ---------------- 详细创建弹窗 ---------------- */
function setCreatePriority(value) {
  createPriorityValue = Number(value) || 0;
  els.createPriority.querySelectorAll('[data-priority]').forEach((b) => {
    const active = Number(b.dataset.priority) === createPriorityValue;
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
  if (createPriorityValue === 3) els.createImportant.checked = true;
  else if (els.createImportant.checked) els.createImportant.checked = false;
}

function updateCreateDateShortcuts() {
  const value = els.createDue.value;
  els.createDateShortcuts.querySelectorAll('[data-date-shortcut]').forEach((b) => {
    const key = b.dataset.dateShortcut;
    const active = key === 'today' ? value === todayStr()
      : key === 'tomorrow' ? value === addDaysStr(todayStr(), 1)
      : key === 'nextweek' ? value === nextWeekDate() : false;
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
}

function reminderBaseDate() {
  const date = els.createDue.value || todayStr();
  const time = els.createDueTime.value || '09:00';
  return new Date(`${date}T${time}:00`);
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
    const active = key !== 'custom' && current === base - offsets[key];
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
}

function updateCreateReminderHint() {
  els.createReminderHint.textContent = els.createReminder.value
    ? `将在 ${fmtReminder(els.createReminder.value)} 提醒`
    : els.createDue.value || els.createDueTime.value
      ? '可选择快捷提醒，或自定义具体时间。'
      : '选择日期和时间后，可快速设置提醒。';
}

function renderCreateWeekdays() {
  els.createRepeatWeekdays.querySelectorAll('[data-weekday]').forEach((b) => {
    const active = createWeekdays.includes(Number(b.dataset.weekday));
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
}

function updateRepeatEndFields() {
  const repeat = els.createRepeat.value;
  const repeating = repeat !== 'NONE';
  els.createRepeatEnd.classList.toggle('hidden', !repeating);
  els.createRepeatWeekdays.classList.toggle('hidden', repeat !== 'WEEKLY');
  els.createRepeatMonthday.classList.toggle('hidden', repeat !== 'MONTHLY');
  const type = els.createRepeatEndType.value;
  els.createRepeatEndDate.classList.toggle('hidden', type !== 'date');
  els.createRepeatEndCount.classList.toggle('hidden', type !== 'count');
  renderCreateWeekdays();
}

function openCreateModal(dueDate, dueTime, dueEndTime, prefill) {
  state.selectedTaskId = null;
  renderDetail();
  const lists = [...state.lists.values()].filter((l) => !l.deleted);
  els.createList.innerHTML = '<option value="">未归类</option>' +
    lists.map((l) => `<option value="${attr(l.id)}">${escapeHtml(l.icon || '📄')} ${escapeHtml(l.name)}</option>`).join('');
  if (prefill && prefill.listId) els.createList.value = prefill.listId;
  else if (state.view.startsWith('list:')) els.createList.value = state.view.slice(5);
  els.createTitle.value = prefill ? (prefill.title || '') : '';
  els.createDue.value = dueDate || (prefill && prefill.dueDate) || '';
  els.createDueTime.value = dueTime || (prefill && prefill.dueTime) || '';
  els.createDueTimeEnd.value = dueEndTime || (prefill && prefill.dueEndTime) || '';
  els.createReminder.value = prefill && prefill.reminderAt ? prefill.reminderAt.slice(0, 16) : '';
  els.createRepeat.value = prefill && prefill.repeatType ? prefill.repeatType : 'NONE';
  els.createRepeatEndType.value = prefill && prefill.repeatUntil ? 'date' : prefill && prefill.repeatCount ? 'count' : 'never';
  els.createRepeatEndDate.value = prefill && prefill.repeatUntil ? prefill.repeatUntil : '';
  els.createRepeatEndCount.value = prefill && prefill.repeatCount ? prefill.repeatCount : 10;
  const prefDays = prefill && prefill.repeatWeekdays;
  createWeekdays = Array.isArray(prefDays) ? prefDays.map(Number) : String(prefDays || '').split(/[,，\s]+/).map(Number).filter(Boolean);
  if (prefill && isWorkdayRepeat(prefill)) els.createRepeat.value = 'WEEKDAYS';
  if (!createWeekdays.length && els.createRepeat.value === 'WEEKDAYS') createWeekdays = [1, 2, 3, 4, 5];
  if (!createWeekdays.length && els.createRepeat.value === 'WEEKLY') {
    const base = new Date((els.createDue.value || todayStr()) + 'T00:00:00').getDay();
    createWeekdays = [base === 0 ? 7 : base];
  }
  els.createRepeatDayOfMonth.value = prefill && prefill.repeatDayOfMonth
    ? prefill.repeatDayOfMonth
    : els.createDue.value ? Number(els.createDue.value.slice(8)) : 1;
  const initialPriority = prefill ? (prefill.priority != null ? priorityOf(prefill) : (prefill.important ? 3 : 0)) : 0;
  setCreatePriority(initialPriority);
  els.createImportant.checked = initialPriority === 3;
  els.createMyday.checked = prefill && prefill.myDayDate ? true : shouldDefaultMyDay();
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
  showModal(els.createModal, els.createTitle);
}

function renderCreateTags() {
  els.createTags.innerHTML = tagChipsHtml(createTags) || '<span class="sidebar-empty">暂无标签</span>';
  els.createTags.querySelectorAll('[data-tag-remove]').forEach((b) =>
    b.addEventListener('click', () => {
      createTags = createTags.filter((x) => x !== b.dataset.tagRemove);
      renderCreateTags();
    }));
}

function renderCreateSteps() {
  els.createSteps.innerHTML = createSteps.map((s, i) => `
    <div class="step-item"><span class="step-title">${escapeHtml(s)}</span>
      <button class="step-del" data-create-step-del="${attr(i)}" title="删除步骤">${ic('x', 'ic-sm')}</button></div>`).join('') || '<div class="empty-inline">暂无步骤</div>';
  els.createSteps.querySelectorAll('[data-create-step-del]').forEach((b) =>
    b.addEventListener('click', () => {
      createSteps.splice(+b.dataset.createStepDel, 1);
      renderCreateSteps();
    }));
}

function closeCreateModal() { hideModal(els.createModal); }

async function confirmCreate() {
  const title = els.createTitle.value.trim();
  if (!title) { toast('请填写任务标题', 'error'); els.createTitle.focus(); return; }
  if (els.createDueTime.value && els.createDueTimeEnd.value && toMin(els.createDueTimeEnd.value) <= toMin(els.createDueTime.value)) {
    toast('结束时间需要晚于开始时间', 'error');
    els.createDueTimeEnd.focus();
    return;
  }
  const repeatSelection = els.createRepeat.value || 'NONE';
  const repeatType = repeatSelection === 'WEEKDAYS' ? 'DAILY' : repeatSelection;
  if (repeatType === 'WEEKLY' && !createWeekdays.length) {
    toast('请至少选择一个重复星期', 'error');
    return;
  }
  const repeatDayOfMonth = Number(els.createRepeatDayOfMonth.value);
  if (repeatType === 'MONTHLY' && (!repeatDayOfMonth || repeatDayOfMonth < 1 || repeatDayOfMonth > 31)) {
    toast('每月日期需要在 1 到 31 之间', 'error');
    els.createRepeatDayOfMonth.focus();
    return;
  }
  const repeatEndType = repeatType === 'NONE' ? 'never' : els.createRepeatEndType.value;
  if (repeatEndType === 'date' && !els.createRepeatEndDate.value) {
    toast('请选择重复结束日期', 'error');
    els.createRepeatEndDate.focus();
    return;
  }
  if (repeatEndType === 'date' && els.createDue.value && els.createRepeatEndDate.value < els.createDue.value) {
    toast('重复结束日期不能早于任务日期', 'error');
    els.createRepeatEndDate.focus();
    return;
  }
  const repeatCount = repeatEndType === 'count' ? Number(els.createRepeatEndCount.value) : null;
  if (repeatEndType === 'count' && (!repeatCount || repeatCount < 1)) {
    toast('重复次数至少为 1', 'error');
    els.createRepeatEndCount.focus();
    return;
  }
  try {
    const created = await api('/api/tasks', {
      method: 'POST',
      body: JSON.stringify({
        title,
        listId: els.createList.value || null,
        dueDate: els.createDue.value || null,
        dueTime: els.createDueTime.value || null,
        dueEndTime: els.createDueTimeEnd.value || null,
        reminderAt: els.createReminder.value || null,
        priority: priorityName(createPriorityValue),
        important: createPriorityValue === 3,
        myDayDate: els.createMyday.checked ? todayStr() : null,
        repeatType,
        repeatInterval: 1,
        repeatWeekdays: repeatSelection === 'WEEKLY' ? createWeekdays.slice().sort((a, b) => a - b).join(',') : repeatSelection === 'WEEKDAYS' ? '1,2,3,4,5' : '',
        repeatDayOfMonth: repeatType === 'MONTHLY' ? repeatDayOfMonth : null,
        repeatUntil: repeatEndType === 'date' ? els.createRepeatEndDate.value : null,
        repeatCount,
        repeatOccurrence: 1,
        notes: els.createNotes.value || null,
        tagIds: createTags.slice(),
      }),
    });
    for ( const stepTitle of createSteps) await addStep(created.id, stepTitle);
    createSteps = [];
    createTags = [];
    closeCreateModal();
    await syncNow();
    toast('任务已创建', 'success');
  } catch (e) { toast(e.message, 'error'); }
}

/* ---------------- 浏览器任务提醒 ------------ */
function notificationsSupported() {
  return 'Notification' in window;
}

function updateNotifyButton() {
  if (!notificationsSupported()) {
    els.btnEnableNotify.textContent = '浏览器不支持';
    els.btnEnableNotify.disabled = true;
    return;
  }
  els.btnEnableNotify.disabled = false;
  if (Notification.permission === 'granted') {
    els.btnEnableNotify.textContent = '已开启';
    els.btnEnableNotify.disabled = true;
  } else if (Notification.permission === 'denied') {
    els.btnEnableNotify.textContent = '已被浏览器阻止';
    els.btnEnableNotify.disabled = true;
  } else {
    els.btnEnableNotify.textContent = '开启';
  }
}

async function enableNotifications() {
  if (!notificationsSupported()) return;
  try {
    const perm = await Notification.requestPermission();
    if (perm === 'granted') {
      toast('任务提醒通知已开启', 'success');
      updateNotifyButton();
      checkReminders();
      maybeSendDailySummary();
    } else {
      toast('通知权限被拒绝', 'error');
      updateNotifyButton();
    }
  } catch (e) { toast('无法申请通知权限', 'error'); }
}

function playNotificationSound() {
  if (!state.notifySound) return;
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.value = 880;
    gain.gain.setValueAtTime(0.08, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.35);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.35);
    osc.onended = () => ctx.close();
  } catch (e) { /* 浏览器可能限制自动播放，忽略即可 */ }
}

function sendNotification(title, body, tag) {
  if (!notificationsSupported() || Notification.permission !== 'granted') return false;
  try {
    new Notification(title, { body, tag });
    playNotificationSound();
    return true;
  } catch (e) { return false; }
}

function checkReminders() {
  if (!notificationsSupported() || Notification.permission !== 'granted') return;
  const now = Date.now();
  [...state.tasks.values()].forEach((t) => {
    if (!t.reminderAt || t.completed || t.deleted || t.purged) return;
    const key = t.id + '@' + t.reminderAt;
    if (state.notifiedReminders.has(key)) return;
    const when = new Date(t.reminderAt.length <= 10 ? t.reminderAt + 'T00:00:00' : t.reminderAt).getTime();
    if (when <= now) {
      state.notifiedReminders.add(key);
      sendNotification('任务提醒: ' + t.title, t.notes ? t.notes.slice(0, 80) : '来自枫哥待办的任务提醒', key);
    }
  });
  maybeSendDailySummary();
}

function maybeSendDailySummary() {
  if (!state.notifySummary || !notificationsSupported() || Notification.permission !== 'granted') return;
  const today = todayStr();
  if (localStorage.getItem('ct_summary_date') === today) return;
  const count = liveTasks().filter((t) => !t.completed && t.dueDate === today).length;
  if (!count) return;
  localStorage.setItem('ct_summary_date', today);
  sendNotification('今日待办摘要', `今天有 ${count} 个未完成任务`, 'daily-summary-' + today);
}

async function testNotification() {
  if (!notificationsSupported()) { toast('当前浏览器不支持通知', 'error'); return; }
  let perm = Notification.permission;
  if (perm === 'default') perm = await Notification.requestPermission();
  if (perm !== 'granted') { toast('请先允许浏览器通知', 'error'); updateNotifyButton(); return; }
  sendNotification('枫哥待办测试提醒', '通知已正常工作，任务到期时会在这里提醒你。', 'test-' + Date.now());
  toast('测试提醒已发送', 'success');
  updateNotifyButton();
}

let reminderTimer = null;
function scheduleReminderCheck() {
  if (reminderTimer) return;
  reminderTimer = setInterval(checkReminders, 30000);
  checkReminders();
}

/* ---------------- 主题与字号 ---------------- */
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
  if (!['small', 'normal', 'large'].includes(state.fontSize)) state.fontSize = 'normal';
  document.documentElement.setAttribute('data-font-size', state.fontSize);
  const mode = THEME_MODES.find((m) => m.key === state.themeMode) || THEME_MODES[0];
  els.btnTheme.innerHTML = ic(mode.icon);
  els.btnTheme.title = `主题：${mode.label}（点击切换：跟随系统 → 浅色 → 深色）`;
  els.settingsThemeChoices.querySelectorAll('[data-theme-mode]').forEach((b) => {
    const active = b.dataset.themeMode === state.themeMode;
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
  els.settingsFontChoices.querySelectorAll('[data-font-size]').forEach((b) => {
    const active = b.dataset.fontSize === state.fontSize;
    b.classList.toggle('active', active);
    b.setAttribute('aria-pressed', String(active));
  });
}

function setThemeMode(mode) {
  state.themeMode = mode;
  localStorage.setItem('ct_theme', mode);
  applyTheme();
}

function setFontSize(size) {
  state.fontSize = size;
  localStorage.setItem('ct_font_size', size);
  applyTheme();
}

function cycleTheme() {
  const idx = THEME_MODES.findIndex((m) => m.key === state.themeMode);
  const next = THEME_MODES[(idx + 1) % THEME_MODES.length];
  setThemeMode(next.key);
  toast(`主题已切换为「${next.label}」`);
}

// 跟随系统时，监听系统主题变化
if (window.matchMedia) {
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
    if (state.themeMode === 'auto') applyTheme();
  });
}

/* ---------------- 认证 ---------------- */
function bytesToBase64(bytes) {
  let binary = '';
  bytes.forEach((byte) => { binary += String.fromCharCode(byte); });
  return btoa(binary);
}

function base64ToBytes(value) {
  return Uint8Array.from(atob(value), (char) => char.charCodeAt(0));
}

function pemToBytes(pem) {
  const body = pem.replace(/-----BEGIN PUBLIC KEY-----|-----END PUBLIC KEY-----|\s/g, '');
  return base64ToBytes(body);
}

async function sha256Fingerprint(bytes) {
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return 'SHA-256:' + Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, '0')).join('');
}

async function getAuthCryptoKey() {
  const resp = await fetch('/api/auth/crypto-key', { cache: 'no-store' });
  if (resp.status === 404) return null;
  if (!resp.ok) throw new Error('获取登录加密公钥失败');
  const key = await resp.json();
  const fingerprint = await sha256Fingerprint(pemToBytes(key.publicKey));
  if (fingerprint !== key.publicKeyFingerprint) throw new Error('登录加密公钥指纹校验失败');
  // 首次信任并固定指纹，防止后续公钥被替换；HTTPS 上线后应由构建配置固定指纹。
  const trustedKey = 'ct_auth_key_fingerprint';
  const previous = localStorage.getItem(trustedKey);
  if (previous && previous !== fingerprint) throw new Error('登录加密公钥已变化，请重新部署客户端');
  localStorage.setItem(trustedKey, fingerprint);
  key.fingerprint = fingerprint;
  return key;
}

async function encryptAuthPayload(path, payload, key) {
  const requestId = crypto.randomUUID();
  const timestamp = new Date().toISOString();
  const aad = JSON.stringify({ keyId: key.keyId, requestId, timestamp, path });
  const aesKey = crypto.getRandomValues(new Uint8Array(32));
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const algorithmKey = await crypto.subtle.importKey('raw', aesKey, 'AES-GCM', false, ['encrypt']);
  const encrypted = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv, additionalData: new TextEncoder().encode(aad), tagLength: 128 },
    algorithmKey,
    new TextEncoder().encode(JSON.stringify(payload))
  );
  const rsaKey = await crypto.subtle.importKey(
    'spki', pemToBytes(key.publicKey),
    { name: 'RSA-OAEP', hash: 'SHA-256' }, false, ['encrypt']
  );
  const encryptedKey = await crypto.subtle.encrypt({ name: 'RSA-OAEP' }, rsaKey, aesKey);
  const ciphertext = encrypted.slice(0, -16);
  const authTag = encrypted.slice(-16);
  return {
    version: 1,
    keyId: key.keyId,
    algorithm: 'AES-256-GCM+RSA-OAEP-256',
    requestId,
    timestamp,
    path,
    iv: bytesToBase64(iv),
    encryptedKey: bytesToBase64(new Uint8Array(encryptedKey)),
    ciphertext: bytesToBase64(new Uint8Array(ciphertext)),
    authTag: bytesToBase64(new Uint8Array(authTag))
  };
}

async function submitAuthPayload(path, payload) {
  const key = await getAuthCryptoKey();
  return key ? encryptAuthPayload(path, payload, key) : payload;
}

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
    const payload = authMode === 'register'
      ? { email, password, displayName: els.inputDisplayname.value.trim() || email.split('@')[0] }
      : { email, password };
    const path = authMode === 'register' ? '/api/auth/register' : '/api/auth/login';
    const body = await submitAuthPayload(path, payload);
    els.inputPassword.value = '';
    data = await api(path, { method: 'POST', body: JSON.stringify(body) });
    state.token = data.token;
    localStorage.setItem('ct_token', data.token);
    state.user = data.user;
    toast(authMode === 'register' ? '注册成功，欢迎使用枫哥待办！' : '登录成功', 'success');
    await initApp();
  } catch (err) {
    els.authError.textContent = err.message;
  }
}

function logout(callApi = true) {
  state.token = null;
  state.user = null;
  state.lastSync = null;
  state.selectedTaskId = null;
  state.selectedTaskIds.clear();
  state.batchMode = false;
  localStorage.removeItem('ct_token');
  localStorage.removeItem('ct_last_sync');
  state.tasks.clear(); state.lists.clear(); state.tags.clear(); state.steps.clear(); state.attachments.clear(); state.folders.clear();
  state.habits.clear(); state.habitCheckins.clear(); state.focusSessions.clear(); state.feature = null;
  document.dispatchEvent(new CustomEvent('cloudtodo:logout'));
  closeBatchModal();
  closeTagPicker();
  els.detailPanel.classList.add('hidden');
  if (callApi) location.reload();
}

/* ---------------- 视图切换（介绍页 / 登录 / 主界面） ---------------- */
function showLanding() {
  els.authView.classList.add('hidden');
  els.appView.classList.add('hidden');
  els.landingView.classList.remove('hidden');
}

function showAuthView() {
  els.landingView.classList.add('hidden');
  els.appView.classList.add('hidden');
  els.authView.classList.remove('hidden');
}

/* ---------------- 初始化 ---------------- */
async function initApp() {
  els.landingView.classList.add('hidden');
  els.authView.classList.add('hidden');
  els.appView.classList.remove('hidden');
  try {
    state.user = await api('/api/auth/me');
  } catch (e) { return; }
  await syncNow(true, true); // 首次加载全量同步
}

function bindEvents() {
  els.tabLogin.addEventListener('click', () => setAuthMode('login'));
  els.tabRegister.addEventListener('click', () => setAuthMode('register'));
  els.authForm.addEventListener('submit', submitAuth);
  els.btnLandingLogin.addEventListener('click', () => { setAuthMode('login'); showAuthView(); });
  els.btnLandingLoginHero.addEventListener('click', () => { setAuthMode('login'); showAuthView(); });
  els.btnLandingRegister.addEventListener('click', () => { setAuthMode('register'); showAuthView(); });
  els.btnLandingCta.addEventListener('click', () => { setAuthMode('register'); showAuthView(); });
  els.btnLogout.addEventListener('click', () => logout(true));
  els.btnSync.addEventListener('click', () => syncNow(true));
  els.btnSettingsSync.addEventListener('click', () => syncNow(true));
  els.btnNewList.addEventListener('click', () => openListModal(null));
  els.btnNewFolder.addEventListener('click', () => openFolderModal(null));

  // 标签
  els.tagSectionToggle.addEventListener('click', () => {
    const collapsed = els.tagSection.classList.toggle('collapsed');
    els.tagSectionToggle.setAttribute('aria-expanded', String(!collapsed));
  });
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
  document.addEventListener('click', (e) => {
    if (els.tagPicker.classList.contains('hidden')) return;
    if (els.tagPicker.contains(e.target)) return;
    if (e.target === els.detailTagAdd || e.target === els.createTagAdd) return;
    if (e.target.closest && e.target.closest('.tag-add-btn')) return;
    closeTagPicker();
  });
  els.btnClearCompleted.addEventListener('click', clearCompleted);

  // 周视图拖选时段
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

  // 搜索与筛选
  els.searchInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); performSearch(); }
    if (e.key === 'Escape') { e.preventDefault(); els.searchInput.blur(); }
  });
  els.searchInput.addEventListener('input', scheduleSearch);
  const onSearchFilter = () => {
    if (state.searchFrom && state.searchTo && state.searchFrom > state.searchTo) {
      toast('开始日期不能晚于结束日期', 'error');
      return;
    }
    renderAll();
    refreshSearchResults();
  };
  els.searchListFilter.addEventListener('change', () => { state.searchListId = els.searchListFilter.value; onSearchFilter(); });
  els.searchTagFilter.addEventListener('change', () => { state.searchTagId = els.searchTagFilter.value; onSearchFilter(); });
  els.searchPriorityFilter.addEventListener('change', () => { state.searchPriority = els.searchPriorityFilter.value; onSearchFilter(); });
  els.searchFromFilter.addEventListener('change', () => { state.searchFrom = els.searchFromFilter.value; onSearchFilter(); });
  els.searchToFilter.addEventListener('change', () => { state.searchTo = els.searchToFilter.value; onSearchFilter(); });
  els.searchCompletedFilter.addEventListener('change', () => { state.searchCompleted = els.searchCompletedFilter.value; onSearchFilter(); });
  els.searchFilterClear.addEventListener('click', () => { clearSearchFilters(); renderAll(); refreshSearchResults(); });

  els.filterChips.querySelectorAll('.filter-chip').forEach((chip) =>
    chip.addEventListener('click', () => {
      state.searchCompleted = chip.dataset.completed;
      renderAll();
      if (state.view.startsWith('search:')) refreshSearchResults();
    }));

  // 排序
  els.btnSort.addEventListener('click', (e) => {
    e.stopPropagation();
    const open = els.sortMenu.classList.toggle('hidden') === false;
    els.btnSort.setAttribute('aria-expanded', String(open));
  });
  els.sortMenu.querySelectorAll('[data-sort]').forEach((b) =>
    b.addEventListener('click', () => {
      state.sort = b.dataset.sort;
      localStorage.setItem('ct_sort', state.sort);
      els.sortMenu.classList.add('hidden');
      els.btnSort.setAttribute('aria-expanded', 'false');
      renderAll();
      if (state.view.startsWith('search:')) refreshSearchResults();
    }));
  document.addEventListener('click', () => {
    els.sortMenu.classList.add('hidden');
    els.btnSort.setAttribute('aria-expanded', 'false');
  });

  // 点击空白处隐藏详情
  document.addEventListener('click', (e) => {
    if (!state.selectedTaskId) return;
    const t = e.target;
    if (!t || !t.closest) return;
    if (t.closest('#detail-panel')) return;
    if (t.closest('button, input, select, textarea, a, label, #toast, .task-item, .suggestion-item, .cal-chip, .week-task, .day-event, .agenda-item, .cal-cell, .week-slot, .day-slot, .week-allday-cell, .day-allday-cell, .modal-mask, .dropdown-menu, .filter-chip, .nav-item, .list-row, .folder-title, .batch-bar, .search-filters')) return;
    state.selectedTaskId = null;
    renderAll();
  });

  // 智能添加
  els.quickAdd.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.isComposing) { e.preventDefault(); submitQuickAdd(); }
  });
  els.quickAdd.addEventListener('input', () => {
    reconcileQuickDraft(els.quickAdd.value);
    renderQuickPreview();
  });
  els.btnQuickDetail.addEventListener('click', () => openQuickDetail().catch((e) => toast(e.message, 'error')));

  // 新建任务
  els.createModalClose.addEventListener('click', closeCreateModal);
  els.createCancel.addEventListener('click', closeCreateModal);
  els.createConfirm.addEventListener('click', confirmCreate);
  els.createModal.addEventListener('click', (e) => { if (e.target === els.createModal) closeCreateModal(); });
  els.createTitle.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.isComposing) { e.preventDefault(); confirmCreate(); }
  });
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
  els.createRepeatWeekdays.querySelectorAll('[data-weekday]').forEach((b) =>
    b.addEventListener('click', () => {
      const day = Number(b.dataset.weekday);
      const i = createWeekdays.indexOf(day);
      if (i >= 0) createWeekdays.splice(i, 1);
      else createWeekdays.push(day);
      renderCreateWeekdays();
    }));
  els.createPriority.querySelectorAll('[data-priority]').forEach((b) =>
    b.addEventListener('click', () => setCreatePriority(b.dataset.priority)));
  els.createImportant.addEventListener('change', () => {
    if (els.createImportant.checked) setCreatePriority(3);
    else if (createPriorityValue === 3) setCreatePriority(0);
  });
  els.createStepInput.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    const v = els.createStepInput.value.trim();
    if (!v) return;
    createSteps.push(v);
    els.createStepInput.value = '';
    renderCreateSteps();
  });

  // 清单与分组
  els.listModalClose.addEventListener('click', () => hideModal(els.listModal));
  els.listEditCancel.addEventListener('click', () => hideModal(els.listModal));
  els.listEditConfirm.addEventListener('click', confirmListEdit);
  els.listModal.addEventListener('click', (e) => { if (e.target === els.listModal) hideModal(els.listModal); });
  els.folderModalClose.addEventListener('click', () => hideModal(els.folderModal));
  els.folderCancel.addEventListener('click', () => hideModal(els.folderModal));
  els.folderConfirm.addEventListener('click', confirmFolder);
  els.folderName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); confirmFolder(); } });
  els.folderModal.addEventListener('click', (e) => { if (e.target === els.folderModal) hideModal(els.folderModal); });

  // 设置
  els.btnSettings.addEventListener('click', openSettingsModal);
  els.settingsModalClose.addEventListener('click', closeSettingsModal);
  ['appearance', 'notifications', 'account', 'apikey', 'billing', 'about'].forEach((tab) =>
    $(`settings-tab-${tab}`).addEventListener('click', () => switchSettingsTab(tab)));
  if (els.btnApikeyGotoBilling) els.btnApikeyGotoBilling.addEventListener('click', () => switchSettingsTab('billing'));
  if (els.billingRedeemBtn) els.billingRedeemBtn.addEventListener('click', redeemCode);
  if (els.billingRedeemInput) els.billingRedeemInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); redeemCode(); }
  });
  els.settingsThemeChoices.querySelectorAll('[data-theme-mode]').forEach((b) =>
    b.addEventListener('click', () => {
      setThemeMode(b.dataset.themeMode);
      toast(`主题已切换为「${THEME_MODES.find((m) => m.key === state.themeMode).label}」`);
    }));
  els.settingsFontChoices.querySelectorAll('[data-font-size]').forEach((b) =>
    b.addEventListener('click', () => {
      setFontSize(b.dataset.fontSize);
      toast(`基础字号已切换为「${b.textContent.trim()}」`);
    }));
  els.settingsAutoSync.addEventListener('change', () => {
    state.autoSync = els.settingsAutoSync.checked;
    localStorage.setItem('ct_auto_sync', String(state.autoSync));
    toast(`自动同步已${state.autoSync ? '开启' : '关闭'}`);
  });
  els.notifySound.addEventListener('change', () => {
    state.notifySound = els.notifySound.checked;
    localStorage.setItem('ct_notify_sound', String(state.notifySound));
  });
  els.notifySummary.addEventListener('change', () => {
    state.notifySummary = els.notifySummary.checked;
    localStorage.setItem('ct_notify_summary', String(state.notifySummary));
    if (state.notifySummary) maybeSendDailySummary();
  });
  els.btnTestNotify.addEventListener('click', testNotification);
  els.apikeyCreate.addEventListener('click', createApiKey);
  els.apikeyName.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); createApiKey(); } });
  els.settingsModal.addEventListener('click', (e) => { if (e.target === els.settingsModal) closeSettingsModal(); });
  els.btnCopyKey.addEventListener('click', copyApiKey);

  // 批量操作
  els.batchCancel.addEventListener('click', exitBatchMode);
  els.batchBar.querySelectorAll('[data-batch]').forEach((b) =>
    b.addEventListener('click', async () => {
      const action = b.dataset.batch;
      if (action === 'complete') await executeBatch('COMPLETE');
      else if (action === 'reopen') await executeBatch('REOPEN');
      else if (action === 'delete') {
        if (confirm(`确定删除选中的 ${state.selectedTaskIds.size} 个任务吗？可在回收站恢复。`)) await executeBatch('DELETE');
      } else openBatchModal(action);
    }));
  els.batchModalClose.addEventListener('click', closeBatchModal);
  els.batchModalCancel.addEventListener('click', closeBatchModal);
  els.batchModalConfirm.addEventListener('click', confirmBatchModal);
  els.batchModal.addEventListener('click', (e) => { if (e.target === els.batchModal) closeBatchModal(); });

  // Escape / 弹窗焦点循环
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Tab') {
      const modal = visibleModal();
      if (!modal) return;
      const dialog = modal.querySelector('[role="dialog"]') || modal;
      const focusable = [...dialog.querySelectorAll('button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])')]
        .filter((el) => el.offsetParent !== null);
      if (!focusable.length) { e.preventDefault(); dialog.focus(); return; }
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      return;
    }
    if (e.key !== 'Escape') return;
    [els.createModal, els.listModal, els.folderModal, els.settingsModal, els.tagModal, els.batchModal,
      $('focus-settings-modal'), $('focus-end-modal'), $('habit-modal')].forEach(hideModal);
    els.sortMenu.classList.add('hidden');
    els.btnSort.setAttribute('aria-expanded', 'false');
    closeTagPicker();
    if (state.batchMode) { exitBatchMode(); return; }
    if (state.selectedTaskId) { state.selectedTaskId = null; renderAll(); }
  });

  els.btnTheme.addEventListener('click', cycleTheme);
  els.btnEnableNotify.addEventListener('click', enableNotifications);

  // 详情编辑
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
    if (t && els.detailTitle.value.trim() && els.detailTitle.value.trim() !== t.title) saveTaskField(t.id, { title: els.detailTitle.value.trim() });
  });
  els.detailNotes.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { notes: els.detailNotes.value || null });
  });
  els.detailList.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { listId: els.detailList.value || null });
  });
  els.detailDue.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { dueDate: els.detailDue.value || null });
  });
  els.detailDueTime.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { dueTime: els.detailDueTime.value || null });
  });
  els.detailDueTimeEnd.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { dueEndTime: els.detailDueTimeEnd.value || null });
  });
  els.detailReminder.addEventListener('change', () => {
    const t = selectedTask();
    if (t) saveTaskField(t.id, { reminderAt: els.detailReminder.value || null });
  });
  els.detailRepeat.addEventListener('change', () => {
    const t = selectedTask();
    if (!t) return;
    const repeatSelection = els.detailRepeat.value;
    const repeatType = repeatSelection === 'WEEKDAYS' ? 'DAILY' : repeatSelection;
    const overrides = {
      repeatType,
      repeatInterval: 1,
      repeatWeekdays: '',
      repeatDayOfMonth: null,
    };
    if (repeatType === 'NONE') Object.assign(overrides, { repeatUntil: null, repeatCount: null });
    if (repeatType === 'WEEKLY') {
      const existing = repeatWeekdaysOf(t);
      if (existing.length) overrides.repeatWeekdays = existing.join(',');
      else {
        const d = new Date((t.dueDate || todayStr()) + 'T00:00:00').getDay();
        overrides.repeatWeekdays = String(d === 0 ? 7 : d);
      }
    }
    if (repeatSelection === 'WEEKDAYS') overrides.repeatWeekdays = '1,2,3,4,5';
    if (repeatType === 'MONTHLY') overrides.repeatDayOfMonth = t.repeatDayOfMonth || (t.dueDate ? Number(t.dueDate.slice(8)) : 1);
    saveTaskField(t.id, overrides);
  });
  els.detailPriority.addEventListener('change', () => {
    const t = selectedTask();
    if (!t) return;
    const priority = Number(els.detailPriority.value);
    saveTaskField(t.id, { priority, important: priority === 3 });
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

  // 网络状态
  window.addEventListener('online', () => {
    state.online = true;
    if (state.autoSync) syncNow();
    else setSyncStatus('ok');
  });
  window.addEventListener('offline', () => { state.online = false; setSyncStatus('offline'); });
}

/* ---------------- 启动 ---------------- */
(function start() {
  applyTheme();
  updateNotifyButton();
  bindEvents();
  setAuthMode('login');
  if (state.token) {
    initApp().catch(() => {
      showLanding(); // token 失效等同未登录，回到介绍页
    });
  } else {
    showLanding(); // 未登录默认展示应用介绍页
  }
  // 定期增量同步
  setInterval(() => {
    if (state.token && state.online && state.autoSync) syncNow();
  }, 30000);
})();
