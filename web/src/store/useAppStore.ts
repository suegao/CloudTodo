import { create } from 'zustand';
import { toast } from 'sonner';
import { api, ApiError, getToken, setToken, setUnauthorizedHandler } from '@/lib/api';
import { submitAuthPayload } from '@/lib/auth-crypto';
import { mergeServerParse } from '@/lib/quick-parse';
import { readLocal, removeLocal, writeLocal } from '@/lib/storage';
import {
  applyClientSort,
  effectiveRepeatType,
  isImportant,
  priorityName,
  priorityOf,
  repeatWeekdaysOf,
  todayStr,
  uuid,
  type SortKey,
} from '@/lib/utils';
import type {
  Attachment,
  AuthResponse,
  Entitlement,
  FocusSession,
  Folder,
  Habit,
  HabitCheckin,
  SmartParseResult,
  SyncChanges,
  Tag,
  Task,
  TodoList,
  User,
  Step,
} from '@/types/api';

/* ============================================================
 * 视图与筛选
 * 视图键：
 *   myday | important | planned | calendar | all | completed | trash
 *   list:<id> | tag:<id> | search:<kw>
 * ============================================================ */
export interface SearchFilters {
  keyword: string;
  completed: '' | 'false' | 'true';
  listId: string;
  tagId: string;
  priority: string;
  from: string;
  to: string;
}

export type FeatureKey = 'focus' | 'habits' | null;
export type ThemeMode = 'auto' | 'light' | 'dark';
export type FontSizeKey = 'small' | 'normal' | 'large';
export type SettingsTab = 'appearance' | 'notifications' | 'account' | 'apikey' | 'billing' | 'about';
export type SyncStatus = 'idle' | 'syncing' | 'ok' | 'offline';

const EMPTY_SEARCH: SearchFilters = {
  keyword: '',
  completed: '',
  listId: '',
  tagId: '',
  priority: '',
  from: '',
  to: '',
};

export function hasSearchFilters(s: SearchFilters): boolean {
  return !!(s.listId || s.tagId || s.priority !== '' || s.from || s.to || s.completed);
}

export interface CreateModalState {
  dueDate?: string | null;
  dueTime?: string | null;
  dueEndTime?: string | null;
  prefill?: {
    title?: string;
    listId?: string | null;
    tagIds?: string[];
    dueDate?: string | null;
    dueTime?: string | null;
    dueEndTime?: string | null;
    reminderAt?: string | null;
    important?: boolean;
    priority?: number | string;
    myDayDate?: string | null;
    repeatType?: string;
    repeatWeekdays?: number[] | string;
    repeatDayOfMonth?: number | null;
    repeatUntil?: string | null;
    repeatCount?: number | null;
    repeatOccurrence?: number;
    notes?: string | null;
    steps?: string[];
  };
}

export interface TaskDraft {
  title: string;
  listId?: string | null;
  tagIds?: string[];
  dueDate?: string | null;
  dueTime?: string | null;
  dueEndTime?: string | null;
  reminderAt?: string | null;
  priority?: number | string;
  important?: boolean;
  myDayDate?: string | null;
  repeatType?: string;
  repeatInterval?: number;
  repeatWeekdays?: string;
  repeatDayOfMonth?: number | null;
  repeatUntil?: string | null;
  repeatCount?: number | null;
  repeatOccurrence?: number;
  notes?: string | null;
  steps?: string[];
}

/* ---------------- 数据归并工具（LWW：updatedAt 不早于本地才覆盖） ---------------- */

function upsert<T extends { id: string; updatedAt?: string }>(arr: T[], item: T): T[] {
  const idx = arr.findIndex((x) => x.id === item.id);
  if (idx < 0) return [...arr, item];
  const old = arr[idx];
  if (old.updatedAt && item.updatedAt && old.updatedAt > item.updatedAt) return arr;
  const next = arr.slice();
  next[idx] = item;
  return next;
}

function removeById<T extends { id: string }>(arr: T[], id: string): T[] {
  return arr.filter((x) => x.id !== id);
}

function upsertMany<T extends { id: string; updatedAt?: string }>(arr: T[], items: T[] | undefined): T[] {
  if (!items || !items.length) return arr;
  let next = arr;
  for (const item of items) next = upsert(next, item);
  return next;
}

/* ---------------- 纯函数：任务更新请求体（PUT 全量覆盖语义） ---------------- */

export function taskRequestFrom(
  t: Task,
  overrides: Record<string, unknown> = {},
): Record<string, unknown> {
  const request: Record<string, unknown> = {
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
    ...overrides,
  };
  request.priority = priorityName(request.priority as number);
  request.important = request.priority === 'HIGH';
  return request;
}

/* ---------------- localStorage 偏好（沿用既有键名） ---------------- */

const initialPrefs = {
  themeMode: (['auto', 'light', 'dark'].includes(readLocal('ct_theme') || '')
    ? (readLocal('ct_theme') as ThemeMode)
    : 'auto') as ThemeMode,
  fontSize: (['small', 'normal', 'large'].includes(readLocal('ct_font_size') || '')
    ? (readLocal('ct_font_size') as FontSizeKey)
    : 'normal') as FontSizeKey,
  notifySound: readLocal('ct_notify_sound') !== 'false',
  notifySummary: readLocal('ct_notify_summary') === 'true',
  autoSync: readLocal('ct_auto_sync') !== 'false',
};

const initialSort: SortKey = (['smart', 'due', 'importance', 'alpha', 'created', 'manual'].includes(
  readLocal('ct_sort') || '',
)
  ? (readLocal('ct_sort') as SortKey)
  : 'smart') as SortKey;

/* ---------------- Store 定义 ---------------- */

interface AppState {
  // 认证
  token: string | null;
  user: User | null;
  booting: boolean;
  authScreen: 'landing' | 'auth';
  authMode: 'login' | 'register';
  authSubmitting: boolean;
  authError: string | null;

  // 数据（全量内存缓存；增量同步归并）
  lists: TodoList[];
  folders: Folder[];
  tags: Tag[];
  tasks: Task[];
  steps: Step[];
  attachments: Attachment[];
  habits: Habit[];
  habitCheckins: HabitCheckin[];
  focusSessions: FocusSession[];

  // 导航与筛选
  view: string;
  feature: FeatureKey;
  sort: SortKey;
  search: SearchFilters;
  selectedTaskId: string | null;
  batchMode: boolean;
  selectedIds: string[];

  // 同步与网络
  online: boolean;
  sync: { status: SyncStatus; lastSync: string | null; syncing: boolean };

  // 偏好
  prefs: typeof initialPrefs;

  // 弹窗
  settingsOpen: boolean;
  settingsTab: SettingsTab;
  createModal: CreateModalState | null;
  listModal: { id: string | null } | null;
  folderModal: { id: string | null } | null;
  tagModalOpen: boolean;
  tagPicker: { taskId?: string; draft?: boolean } | null;
  batchModal: { action: string; ids: string[] } | null;

  // 权益缓存
  entitlement: Entitlement | null;

  /* ---- actions ---- */
  boot: () => Promise<void>;
  setAuthScreen: (screen: 'landing' | 'auth', mode?: 'login' | 'register') => void;
  setAuthMode: (mode: 'login' | 'register') => void;
  submitAuth: (email: string, password: string, displayName?: string) => Promise<boolean>;
  logout: (callApi?: boolean) => Promise<void>;

  syncNow: (showErrors?: boolean, forceFull?: boolean) => Promise<void>;
  setOnline: (online: boolean) => void;

  setView: (view: string) => void;
  setFeature: (feature: FeatureKey) => void;
  setSort: (sort: SortKey) => void;
  patchSearch: (patch: Partial<SearchFilters>) => void;
  clearSearchFilters: () => void;
  selectTask: (id: string | null) => void;
  setPrefs: (patch: Partial<typeof initialPrefs>) => void;

  openSettings: (tab?: SettingsTab) => void;
  setSettingsTab: (tab: SettingsTab) => void;
  closeSettings: () => void;
  openCreateModal: (state?: CreateModalState) => void;
  closeCreateModal: () => void;
  openListModal: (id: string | null) => void;
  closeListModal: () => void;
  openFolderModal: (id: string | null) => void;
  closeFolderModal: () => void;
  setTagModalOpen: (open: boolean) => void;
  openTagPicker: (target: { taskId?: string; draft?: boolean } | null) => void;
  setBatchModal: (state: { action: string; ids: string[] } | null) => void;
  setEntitlement: (ent: Entitlement | null) => void;

  // 任务操作
  saveTaskField: (id: string, overrides: Record<string, unknown>) => Promise<boolean>;
  toggleComplete: (id: string) => Promise<void>;
  toggleStar: (id: string) => Promise<void>;
  toggleMyDay: (id: string) => Promise<void>;
  deleteTask: (id: string) => Promise<boolean>;
  restoreTask: (id: string) => Promise<void>;
  permanentDeleteTask: (id: string) => Promise<boolean>;
  emptyTrash: () => Promise<void>;
  clearCompleted: () => Promise<void>;
  reorderTasks: (ids: string[]) => Promise<void>;
  createTaskSmart: (rawText: string, cancelled?: Set<string>) => Promise<Task | null>;
  createTask: (draft: TaskDraft) => Promise<Task | null>;
  openQuickDetail: (rawText: string, cancelled?: Set<string>) => Promise<void>;

  // 步骤 / 附件
  addStep: (taskId: string, title: string) => Promise<void>;
  toggleStep: (stepId: string) => Promise<void>;
  deleteStep: (stepId: string) => Promise<void>;
  reorderSteps: (taskId: string, orderedIds: string[]) => Promise<void>;
  uploadFiles: (taskId: string, files: File[]) => Promise<void>;
  downloadAttachment: (id: string) => Promise<void>;
  deleteAttachment: (id: string) => Promise<void>;

  // 清单 / 分组 / 标签
  createList: (input: { name: string; folderId?: string | null; color?: string | null; icon?: string | null }) => Promise<boolean>;
  updateList: (id: string, input: { name: string; folderId?: string | null; color?: string | null; icon?: string | null }) => Promise<boolean>;
  deleteList: (id: string) => Promise<void>;
  createFolder: (name: string) => Promise<boolean>;
  renameFolder: (id: string, name: string) => Promise<boolean>;
  deleteFolder: (id: string) => Promise<void>;
  createTag: (name: string) => Promise<Tag | null>;
  renameTag: (id: string, name: string) => Promise<void>;
  deleteTag: (id: string) => Promise<void>;

  // 批量
  enterBatchMode: (id?: string) => void;
  toggleBatchSelect: (id: string) => void;
  exitBatchMode: () => void;
  executeBatch: (action: string, options?: { listId?: string | null; tagIds?: string[]; priority?: number }) => Promise<boolean>;

  // 习惯
  createHabit: (input: { name: string; icon: string; color: string }) => Promise<boolean>;
  updateHabit: (id: string, input: { name: string; icon: string; color: string; archived: boolean }) => Promise<boolean>;
  toggleCheckin: (habitId: string) => Promise<void>;

  // 同步归并（供专注 outbox 等外部模块写入）
  upsertFocusSessions: (items: FocusSession[]) => void;
}

function pruneSearchFilters(search: SearchFilters, state: Pick<AppState, 'lists' | 'tags'>): SearchFilters {
  let next = search;
  if (next.listId && !state.lists.some((l) => l.id === next.listId && !l.deleted)) {
    next = { ...next, listId: '' };
  }
  if (next.tagId && !state.tags.some((g) => g.id === next.tagId && !g.deleted)) {
    next = { ...next, tagId: '' };
  }
  return next;
}

function upsertFocusSessionsState(arr: FocusSession[], items: FocusSession[] = []): FocusSession[] {
  return upsertMany(arr, items);
}

export const useAppStore = create<AppState>((set, get) => ({
  token: getToken(),
  user: null,
  booting: true,
  authScreen: 'landing',
  authMode: 'login',
  authSubmitting: false,
  authError: null,

  lists: [],
  folders: [],
  tags: [],
  tasks: [],
  steps: [],
  attachments: [],
  habits: [],
  habitCheckins: [],
  focusSessions: [],

  view: 'myday',
  feature: null,
  sort: initialSort,
  search: EMPTY_SEARCH,
  selectedTaskId: null,
  batchMode: false,
  selectedIds: [],

  online: typeof navigator !== 'undefined' ? navigator.onLine : true,
  sync: { status: 'idle', lastSync: readLocal('ct_last_sync'), syncing: false },

  prefs: { ...initialPrefs },

  settingsOpen: false,
  settingsTab: 'appearance',
  createModal: null,
  listModal: null,
  folderModal: null,
  tagModalOpen: false,
  tagPicker: null,
  batchModal: null,

  entitlement: null,

  /* ---------------- 认证 ---------------- */

  boot: async () => {
    const token = getToken();
    if (!token) {
      set({ booting: false, token: null, authScreen: 'landing' });
      return;
    }
    try {
      const user = await api<User>('/api/auth/me');
      set({ user, token, booting: false });
      await get().syncNow(true, true);
    } catch {
      // token 失效等同未登录：清理本地状态回到介绍页
      setToken(null);
      set({ user: null, token: null, booting: false, authScreen: 'landing' });
    }
  },

  setAuthScreen: (authScreen, mode) =>
    set(() => ({
      authScreen,
      authMode: mode || get().authMode,
      authError: null,
    })),

  setAuthMode: (authMode) => set({ authMode, authError: null }),

  submitAuth: async (email, password, displayName) => {
    const mode = get().authMode;
    const path = mode === 'register' ? '/api/auth/register' : '/api/auth/login';
    set({ authSubmitting: true, authError: null });
    try {
      const payload =
        mode === 'register'
          ? { email, password, displayName: displayName?.trim() || email.split('@')[0] }
          : { email, password };
      // 高危：启用加密时提交信封；未启用（crypto-key 404）自动回落明文
      const body = await submitAuthPayload(path, payload);
      const data = await api<AuthResponse>(path, {
        method: 'POST',
        body,
        skipAuthRedirect: true,
      });
      setToken(data.token);
      set({ token: data.token, user: data.user, authSubmitting: false, authError: null, authScreen: 'landing' });
      toast.success(mode === 'register' ? '注册成功，欢迎使用枫哥待办！' : '登录成功');
      await get().syncNow(true, true);
      return true;
    } catch (e) {
      const message = e instanceof Error ? e.message : '登录失败，请稍后重试';
      set({ authSubmitting: false, authError: message });
      return false;
    }
  },

  logout: async (callApi = false) => {
    if (callApi) {
      // 服务端无状态 JWT，无需注销接口；保留参数以对齐旧调用语义
    }
    setToken(null);
    removeLocal('ct_last_sync');
    set({
      token: null,
      user: null,
      authScreen: 'landing',
      lists: [],
      folders: [],
      tags: [],
      tasks: [],
      steps: [],
      attachments: [],
      habits: [],
      habitCheckins: [],
      focusSessions: [],
      view: 'myday',
      feature: null,
      search: EMPTY_SEARCH,
      selectedTaskId: null,
      batchMode: false,
      selectedIds: [],
      sync: { status: 'idle', lastSync: null, syncing: false },
      entitlement: null,
      createModal: null,
      listModal: null,
      folderModal: null,
      tagModalOpen: false,
      tagPicker: null,
      batchModal: null,
      settingsOpen: false,
    });
  },

  /* ---------------- 同步 ---------------- */

  syncNow: async (showErrors = false, forceFull = false) => {
    const st = get();
    if (!st.token) return;
    if (!st.online) {
      set({ sync: { ...st.sync, status: 'offline' } });
      return;
    }
    set({ sync: { ...st.sync, status: 'syncing', syncing: true } });
    try {
      const since = !forceFull && st.sync.lastSync ? encodeURIComponent(st.sync.lastSync) : 'epoch';
      const data = await api<SyncChanges>('/api/sync/changes?since=' + since);
      const cur = get();
      const next = applySyncData(cur, data);
      const lastSync = data.serverTime || cur.sync.lastSync;
      if (lastSync) writeLocal('ct_last_sync', lastSync);
      set({
        ...next,
        sync: { status: 'ok', lastSync: lastSync || null, syncing: false },
      });
    } catch (e) {
      set({ sync: { ...get().sync, status: 'offline', syncing: false } });
      if (showErrors) toast.error('同步失败: ' + (e instanceof Error ? e.message : '未知错误'));
    }
  },

  setOnline: (online) => set({ online }),

  /* ---------------- 导航 ---------------- */

  setView: (view) =>
    set({
      view,
      feature: null,
      selectedTaskId: null,
      batchMode: false,
      selectedIds: [],
      batchModal: null,
    }),

  setFeature: (feature) =>
    set({
      feature,
      selectedTaskId: null,
      batchMode: false,
      selectedIds: [],
      batchModal: null,
    }),

  setSort: (sort) => {
    writeLocal('ct_sort', sort);
    set({ sort });
  },

  patchSearch: (patch) => set({ search: { ...get().search, ...patch } }),

  clearSearchFilters: () => set({ search: { ...EMPTY_SEARCH } }),

  selectTask: (selectedTaskId) => set({ selectedTaskId }),

  setPrefs: (patch) => {
    const prefs = { ...get().prefs, ...patch };
    if (patch.themeMode !== undefined) writeLocal('ct_theme', patch.themeMode);
    if (patch.fontSize !== undefined) writeLocal('ct_font_size', patch.fontSize);
    if (patch.notifySound !== undefined) writeLocal('ct_notify_sound', String(patch.notifySound));
    if (patch.notifySummary !== undefined) writeLocal('ct_notify_summary', String(patch.notifySummary));
    if (patch.autoSync !== undefined) writeLocal('ct_auto_sync', String(patch.autoSync));
    set({ prefs });
  },

  /* ---------------- 弹窗 ---------------- */

  openSettings: (tab) => set({ settingsOpen: true, settingsTab: tab || 'appearance' }),
  setSettingsTab: (settingsTab) => set({ settingsTab }),
  closeSettings: () => set({ settingsOpen: false }),
  openCreateModal: (state) => set({ createModal: state || {}, selectedTaskId: null }),
  closeCreateModal: () => set({ createModal: null }),
  openListModal: (id) => set({ listModal: { id } }),
  closeListModal: () => set({ listModal: null }),
  openFolderModal: (id) => set({ folderModal: { id } }),
  closeFolderModal: () => set({ folderModal: null }),
  setTagModalOpen: (tagModalOpen) => set({ tagModalOpen }),
  openTagPicker: (tagPicker) => set({ tagPicker }),
  setBatchModal: (batchModal) => set({ batchModal }),
  setEntitlement: (entitlement) => set({ entitlement }),

  /* ---------------- 任务操作 ---------------- */

  saveTaskField: async (id, overrides) => {
    const t = get().tasks.find((x) => x.id === id);
    if (!t) return false;
    try {
      await api('/api/tasks/' + encodeURIComponent(id), {
        method: 'PUT',
        body: taskRequestFrom(t, overrides),
      });
      await get().syncNow();
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '保存失败');
      return false;
    }
  },

  toggleComplete: async (id) => {
    const t = get().tasks.find((x) => x.id === id);
    if (!t) return;
    try {
      await api(`/api/tasks/${encodeURIComponent(id)}/${t.completed ? 'reopen' : 'complete'}`, {
        method: 'POST',
      });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '操作失败');
    }
  },

  toggleStar: async (id) => {
    const t = get().tasks.find((x) => x.id === id);
    if (!t) return;
    const next = !isImportant(t);
    await get().saveTaskField(id, { important: next, priority: next ? 3 : 0 });
  },

  toggleMyDay: async (id) => {
    const t = get().tasks.find((x) => x.id === id);
    if (!t) return;
    try {
      if (t.myDayDate) {
        await api(`/api/tasks/${encodeURIComponent(id)}/my-day`, { method: 'DELETE' });
      } else {
        await api(`/api/tasks/${encodeURIComponent(id)}/my-day`, { method: 'POST' });
      }
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '操作失败');
    }
  },

  deleteTask: async (id) => {
    try {
      await api('/api/tasks/' + encodeURIComponent(id), { method: 'DELETE' });
      set({ selectedTaskId: get().selectedTaskId === id ? null : get().selectedTaskId });
      await get().syncNow();
      toast.success('已移入回收站');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除失败');
      return false;
    }
  },

  restoreTask: async (id) => {
    try {
      await api(`/api/tasks/${encodeURIComponent(id)}/restore`, { method: 'POST' });
      await get().syncNow();
      toast.success('任务已恢复');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '恢复失败');
    }
  },

  permanentDeleteTask: async (id) => {
    try {
      await api(`/api/tasks/${encodeURIComponent(id)}/permanent`, { method: 'DELETE' });
      set({ selectedTaskId: get().selectedTaskId === id ? null : get().selectedTaskId });
      await get().syncNow();
      toast.success('已彻底删除');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除失败');
      return false;
    }
  },

  emptyTrash: async () => {
    const ids = get()
      .tasks.filter((t) => t.deleted && !t.purged)
      .map((t) => t.id);
    if (!ids.length) return;
    try {
      for (const id of ids) {
        await api(`/api/tasks/${encodeURIComponent(id)}/permanent`, { method: 'DELETE' });
      }
      set({ selectedTaskId: null });
      await get().syncNow();
      toast.success(`已清空回收站（${ids.length} 个任务）`);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '清空回收站失败');
      await get().syncNow();
    }
  },

  clearCompleted: async () => {
    try {
      const r = await api<{ deleted: number }>('/api/tasks/completed', { method: 'DELETE' });
      toast.success(`已清除 ${r?.deleted ?? 0} 个任务`);
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '清除失败');
    }
  },

  reorderTasks: async (ids) => {
    const cur = get();
    try {
      await api('/api/tasks/reorder', { method: 'PUT', body: ids });
      if (cur.sort !== 'manual') {
        writeLocal('ct_sort', 'manual');
        set({ sort: 'manual' });
      }
      // 乐观更新本地 sortOrder，避免等待同步产生视觉跳动
      const orderMap = new Map(ids.map((id, i) => [id, (i + 1) * 10]));
      set({
        tasks: get().tasks.map((t) => (orderMap.has(t.id) ? { ...t, sortOrder: orderMap.get(t.id) } : t)),
      });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '排序保存失败');
    }
  },

  createTaskSmart: async (rawText, cancelled) => {
    const raw = String(rawText || '');
    if (!raw.trim()) return null;
    try {
      // 优先服务端解析（与后端 SmartParseUtil 一致），失败回退本地预览解析
      let p: SmartParseResult | null = null;
      try {
        p = await api<SmartParseResult>('/api/tasks/parse-smart', {
          method: 'POST',
          body: { text: raw },
        });
      } catch {
        p = null;
      }
      const parsed = mergeServerParse(raw, p, cancelled || new Set());
      if (!parsed.title) {
        toast.error('识别后没有任务标题，请补充内容或取消部分识别');
        return null;
      }
      const st = get();
      // 清单解析：显式 @清单 优先，否则沿用当前清单视图
      let listId: string | null = st.view.startsWith('list:') ? st.view.slice(5) : null;
      if (parsed.listName) {
        const match = st.lists.find((l) => !l.deleted && l.name === parsed.listName);
        if (match) listId = match.id;
        else {
          toast.error(`未找到清单“${parsed.listName}”，任务将归入未归类`);
          listId = null;
        }
      }
      const tagIds: string[] = st.view.startsWith('tag:') ? [st.view.slice(4)] : [];
      for (const name of parsed.tagNames || []) {
        let tag = get().tags.find((g) => !g.deleted && g.name === name);
        if (!tag) tag = (await get().createTag(name)) || undefined;
        if (tag && !tagIds.includes(tag.id)) tagIds.push(tag.id);
      }
      const body: TaskDraft = {
        title: parsed.title,
        listId,
        tagIds,
        dueDate: parsed.dueDate || null,
        dueTime: parsed.dueTime || null,
        reminderAt: parsed.reminderAt || null,
        priority: priorityName(Number(parsed.priority || 0)),
        important: !!parsed.important || Number(parsed.priority || 0) === 3,
        myDayDate: parsed.myDay || get().view === 'myday' ? todayStr() : null,
        repeatType: parsed.repeatType === 'WEEKDAYS' ? 'DAILY' : parsed.repeatType || 'NONE',
        repeatInterval: parsed.repeatInterval || 1,
        repeatWeekdays: (Array.isArray(parsed.repeatWeekdays)
          ? parsed.repeatWeekdays
          : String(parsed.repeatWeekdays || '')
              .split(/[,，\s]+/)
              .map(Number)
              .filter((n) => n >= 1 && n <= 7)
        ).join(','),
        repeatDayOfMonth: parsed.repeatDayOfMonth || null,
        repeatUntil: parsed.repeatUntil || null,
        repeatCount: parsed.repeatCount || null,
        repeatOccurrence: parsed.repeatOccurrence || 1,
      };
      const created = await api<Task>('/api/tasks', { method: 'POST', body });
      await get().syncNow();
      if (created?.id) set({ selectedTaskId: created.id });
      const parts: string[] = [];
      if (parsed.dueDate) parts.push(`截止 ${parsed.dueDate}`);
      if (parsed.dueTime) parts.push(`时间 ${parsed.dueTime}`);
      if (parsed.important || parsed.priority) parts.push('重要/高优先级');
      if (parsed.repeatType && parsed.repeatType !== 'NONE') parts.push('重复');
      if (parsed.myDay) parts.push('我的一天');
      if (parsed.listName) parts.push(`清单 ${parsed.listName}`);
      const tagNames = parsed.tagNames || [];
      if (tagNames.length) parts.push('标签 ' + tagNames.map((n) => '#' + n).join(' '));
      if (parts.length) toast.success('已识别: ' + parts.join(' · '));
      return created;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '创建任务失败');
      return null;
    }
  },

  createTask: async (draft) => {
    try {
      const priority = Number(draft.priority || 0);
      const body = {
        ...draft,
        // 后端 Priority 枚举按名称反序列化（NONE/LOW/MEDIUM/HIGH）；important 由 priority 派生
        priority: priorityName(priority),
        important: priority === 3 || !!draft.important,
      };
      const created = await api<Task>('/api/tasks', { method: 'POST', body });
      for (const title of draft.steps || []) {
        const trimmed = title.trim();
        if (trimmed) {
          await api(`/api/tasks/${encodeURIComponent(created.id)}/steps`, {
            method: 'POST',
            body: { title: trimmed },
          });
        }
      }
      await get().syncNow();
      toast.success('任务已创建');
      return created;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '创建任务失败');
      return null;
    }
  },

  openQuickDetail: async (rawText, cancelled) => {
    const raw = rawText.trim();
    if (!raw) {
      get().openCreateModal();
      return;
    }
    let p: SmartParseResult | null = null;
    try {
      p = await api<SmartParseResult>('/api/tasks/parse-smart', { method: 'POST', body: { text: raw } });
    } catch {
      p = null;
    }
    const parsed = mergeServerParse(raw, p, cancelled || new Set());
    if (!parsed.title) {
      toast.error('识别后没有任务标题，请补充内容或取消部分识别');
      return;
    }
    const st = get();
    let listId: string | null = st.view.startsWith('list:') ? st.view.slice(5) : null;
    if (parsed.listName) {
      const match = st.lists.find((l) => !l.deleted && l.name === parsed.listName);
      if (match) listId = match.id;
      else toast.error(`未找到清单“${parsed.listName}”，任务将归入未归类`);
    }
    const tagIds: string[] = st.view.startsWith('tag:') ? [st.view.slice(4)] : [];
    for (const name of parsed.tagNames || []) {
      let tag = get().tags.find((g) => !g.deleted && g.name === name);
      if (!tag) tag = (await get().createTag(name)) || undefined;
      if (tag && !tagIds.includes(tag.id)) tagIds.push(tag.id);
    }
    get().openCreateModal({
      prefill: {
        title: parsed.title,
        listId,
        tagIds,
        dueDate: parsed.dueDate || null,
        dueTime: parsed.dueTime || null,
        reminderAt: parsed.reminderAt || null,
        important: parsed.important,
        priority: parsed.priority,
        myDayDate: parsed.myDay ? todayStr() : null,
        repeatType: parsed.repeatType,
        repeatWeekdays: parsed.repeatWeekdays,
        repeatDayOfMonth: parsed.repeatDayOfMonth,
        repeatUntil: parsed.repeatUntil,
        repeatCount: parsed.repeatCount,
        repeatOccurrence: parsed.repeatOccurrence,
      },
    });
  },

  /* ---------------- 步骤 ---------------- */

  addStep: async (taskId, title) => {
    const trimmed = (title || '').trim();
    if (!trimmed) return;
    try {
      await api(`/api/tasks/${encodeURIComponent(taskId)}/steps`, {
        method: 'POST',
        body: { title: trimmed },
      });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '添加步骤失败');
    }
  },

  toggleStep: async (stepId) => {
    const s = get().steps.find((x) => x.id === stepId);
    if (!s) return;
    try {
      await api('/api/steps/' + encodeURIComponent(stepId), {
        method: 'PUT',
        body: { title: s.title, completed: !s.completed, sortOrder: s.sortOrder },
      });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '更新步骤失败');
    }
  },

  deleteStep: async (stepId) => {
    try {
      await api('/api/steps/' + encodeURIComponent(stepId), { method: 'DELETE' });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除步骤失败');
    }
  },

  reorderSteps: async (_taskId, orderedIds) => {
    try {
      const steps = get().steps;
      // 按新顺序写入 sortOrder（间隔 10），逐条 PUT 全量字段
      for (let i = 0; i < orderedIds.length; i += 1) {
        const s = steps.find((x) => x.id === orderedIds[i]);
        if (!s) continue;
        await api('/api/steps/' + encodeURIComponent(s.id), {
          method: 'PUT',
          body: { title: s.title, completed: s.completed, sortOrder: (i + 1) * 10 },
        });
      }
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '步骤排序失败');
    }
  },

  /* ---------------- 附件 ---------------- */

  uploadFiles: async (taskId, files) => {
    let okCount = 0;
    for (const file of files) {
      try {
        const fd = new FormData();
        fd.append('file', file);
        await api(`/api/tasks/${encodeURIComponent(taskId)}/attachments`, {
          method: 'POST',
          body: fd,
        });
        okCount += 1;
      } catch (e) {
        if (e instanceof ApiError && e.code === 'STORAGE_QUOTA_EXCEEDED') {
          toast.error(`存储空间已满: ${e.message}`, {
            description: '可删除旧附件，或前往「设置 → 会员与存储」扩容',
            action: { label: '去扩容', onClick: () => get().openSettings('billing') },
          });
        } else {
          toast.error(`上传 ${file.name} 失败: ${e instanceof Error ? e.message : '未知错误'}`);
        }
      }
    }
    await get().syncNow();
    if (okCount > 0) toast.success('附件上传完成');
  },

  downloadAttachment: async (id) => {
    const a = get().attachments.find((x) => x.id === id);
    if (!a) return;
    try {
      if (a.downloadUrl) {
        window.open(a.downloadUrl, '_blank', 'noopener');
        return;
      }
      const token = get().token;
      const resp = await fetch(`/api/attachments/${encodeURIComponent(id)}/download`, {
        headers: token ? { Authorization: 'Bearer ' + token } : {},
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
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '下载失败');
    }
  },

  deleteAttachment: async (id) => {
    try {
      await api('/api/attachments/' + encodeURIComponent(id), { method: 'DELETE' });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除附件失败');
    }
  },

  /* ---------------- 清单 / 分组 / 标签 ---------------- */

  createList: async (input) => {
    const name = (input.name || '').trim();
    if (!name) return false;
    try {
      await api('/api/lists', {
        method: 'POST',
        body: {
          name,
          folderId: input.folderId || null,
          color: input.color || null,
          icon: input.icon || null,
        },
      });
      await get().syncNow();
      toast.success('清单已创建');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '创建清单失败');
      return false;
    }
  },

  updateList: async (id, input) => {
    const name = (input.name || '').trim();
    if (!name) return false;
    try {
      await api('/api/lists/' + encodeURIComponent(id), {
        method: 'PUT',
        body: {
          name,
          folderId: input.folderId || null,
          color: input.color || null,
          icon: input.icon || null,
        },
      });
      await get().syncNow();
      toast.success('清单已保存');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '保存清单失败');
      return false;
    }
  },

  deleteList: async (id) => {
    try {
      await api('/api/lists/' + encodeURIComponent(id), { method: 'DELETE' });
      if (get().view === 'list:' + id) set({ view: 'all' });
      await get().syncNow();
      toast.success('清单已删除，任务已变为未归类');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除清单失败');
    }
  },

  createFolder: async (name) => {
    const trimmed = (name || '').trim();
    if (!trimmed) return false;
    try {
      await api('/api/folders', { method: 'POST', body: { name: trimmed } });
      await get().syncNow();
      toast.success('分组已创建');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '创建分组失败');
      return false;
    }
  },

  renameFolder: async (id, name) => {
    const trimmed = (name || '').trim();
    if (!trimmed) return false;
    try {
      await api('/api/folders/' + encodeURIComponent(id), { method: 'PUT', body: { name: trimmed } });
      await get().syncNow();
      toast.success('分组已重命名');
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '重命名分组失败');
      return false;
    }
  },

  deleteFolder: async (id) => {
    try {
      await api('/api/folders/' + encodeURIComponent(id), { method: 'DELETE' });
      await get().syncNow();
      toast.success('分组已删除，组内清单变为未分组');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除分组失败');
    }
  },

  createTag: async (name) => {
    const trimmed = (name || '').trim();
    if (!trimmed) return null;
    const dup = get().tags.find((g) => !g.deleted && g.name === trimmed);
    if (dup) {
      toast.error(`标签“${trimmed}”已存在`);
      return null;
    }
    try {
      const g = await api<Tag>('/api/tags', { method: 'POST', body: { name: trimmed } });
      await get().syncNow();
      toast.success(`标签「${trimmed}」已创建`);
      return g;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '创建标签失败');
      return null;
    }
  },

  renameTag: async (id, name) => {
    const trimmed = (name || '').trim();
    if (!trimmed) return;
    try {
      await api('/api/tags/' + encodeURIComponent(id), { method: 'PUT', body: { name: trimmed } });
      await get().syncNow();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '重命名标签失败');
    }
  },

  deleteTag: async (id) => {
    const g = get().tags.find((x) => x.id === id);
    if (!g) return;
    try {
      await api('/api/tags/' + encodeURIComponent(id), { method: 'DELETE' });
      if (get().view === 'tag:' + id) set({ view: 'all' });
      await get().syncNow();
      toast.success(`标签「${g.name}」已删除`);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '删除标签失败');
    }
  },

  /* ---------------- 批量 ---------------- */

  enterBatchMode: (id) => {
    if (get().view === 'trash') {
      toast.error('回收站暂不支持批量操作，请使用单条恢复或彻底删除');
      return;
    }
    set({ batchMode: true, selectedTaskId: null, selectedIds: id ? [id] : [] });
  },

  toggleBatchSelect: (id) => {
    const selected = get().selectedIds;
    set({
      selectedIds: selected.includes(id) ? selected.filter((x) => x !== id) : [...selected, id],
    });
  },

  exitBatchMode: () => set({ batchMode: false, selectedIds: [], batchModal: null }),

  executeBatch: async (action, options = {}) => {
    const st = get();
    const selected = st.selectedIds
      .map((id) => st.tasks.find((t) => t.id === id))
      .filter((t): t is Task => !!t && !t.deleted && !t.purged);
    if (!selected.length) return false;
    if (!st.online) {
      toast.error('离线状态无法执行批量操作，请联网后重试');
      return false;
    }
    const ids = selected.map((t) => t.id);
    const body: Record<string, unknown> = { ids, action, ...options };
    if (action === 'SET_PRIORITY') body.priority = priorityName(options.priority ?? 0);
    try {
      let count: number | null = null;
      try {
        const res = await api<{ ok: boolean; count: number }>('/api/tasks/batch', {
          method: 'POST',
          body,
        });
        count = Number.isFinite(res?.count) ? res.count : null;
      } catch (e) {
        // 旧服务端未提供批量接口时回退到逐条操作
        if (!(e instanceof ApiError) || (e.status !== 404 && e.status !== 405)) throw e;
        count = 0;
        for (const t of selected) {
          if (action === 'COMPLETE') {
            if (!t.completed) await api(`/api/tasks/${t.id}/complete`, { method: 'POST' });
          } else if (action === 'REOPEN') {
            if (t.completed) await api(`/api/tasks/${t.id}/reopen`, { method: 'POST' });
          } else if (action === 'DELETE') {
            await api('/api/tasks/' + t.id, { method: 'DELETE' });
          } else {
            const overrides: Record<string, unknown> = {};
            if (action === 'MOVE') overrides.listId = options.listId || null;
            if (action === 'ADD_TAG') {
              overrides.tagIds = [...new Set((t.tagIds || []).concat(options.tagIds || []))];
            }
            if (action === 'REMOVE_TAG') {
              overrides.tagIds = (t.tagIds || []).filter((x) => !(options.tagIds || []).includes(x));
            }
            if (action === 'SET_PRIORITY') {
              overrides.priority = Number(options.priority || 0);
              overrides.important = overrides.priority === 3;
            }
            await api('/api/tasks/' + t.id, { method: 'PUT', body: taskRequestFrom(t, overrides) });
          }
          count += 1;
        }
      }
      await get().syncNow();
      if (count === null) toast('批量操作已提交，请同步后查看结果');
      else toast[count > 0 ? 'success' : 'message'](`已更新 ${count} 个任务`);
      set({ batchMode: false, selectedIds: [], batchModal: null });
      return true;
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '批量操作失败');
      return false;
    }
  },

  /* ---------------- 习惯 ---------------- */

  createHabit: async (input) => {
    const name = input.name.trim();
    if (!name) {
      toast.error('请输入习惯名称');
      return false;
    }
    try {
      // 客户端生成 UUID 主键，便于离线与多端一致
      await api('/api/habits', {
        method: 'POST',
        body: { id: uuid(), name, icon: input.icon, color: input.color },
      });
      await get().syncNow();
      toast.success('习惯已保存');
      return true;
    } catch (e) {
      toast.error('保存习惯失败: ' + (e instanceof Error ? e.message : '未知错误'));
      return false;
    }
  },

  updateHabit: async (id, input) => {
    const name = input.name.trim();
    if (!name) {
      toast.error('请输入习惯名称');
      return false;
    }
    try {
      await api('/api/habits/' + encodeURIComponent(id), {
        method: 'PUT',
        body: { name, icon: input.icon, color: input.color, archived: input.archived },
      });
      await get().syncNow();
      toast.success('习惯已保存');
      return true;
    } catch (e) {
      toast.error('保存习惯失败: ' + (e instanceof Error ? e.message : '未知错误'));
      return false;
    }
  },

  toggleCheckin: async (habitId) => {
    const habit = get().habits.find((h) => h.id === habitId);
    if (!habit || habit.archived) return;
    const today = todayStr();
    const checked = get().habitCheckins.some(
      (c) => !c.deleted && c.habitId === habitId && c.checkinDate === today && c.completed,
    );
    try {
      const saved = await api<HabitCheckin>(
        `/api/habits/${encodeURIComponent(habitId)}/checkins/${today}`,
        { method: 'PUT', body: { completed: !checked } },
      );
      set({ habitCheckins: upsert(get().habitCheckins, saved) });
    } catch (e) {
      toast.error('打卡失败: ' + (e instanceof Error ? e.message : '未知错误'));
    }
  },

  upsertFocusSessions: (items) => set({ focusSessions: upsertFocusSessionsState(get().focusSessions, items) }),
}));

/* ---------------- 同步数据归并（store 外纯函数，避免依赖顺序问题） ---------------- */

interface SyncTarget {
  lists: TodoList[];
  folders: Folder[];
  tags: Tag[];
  tasks: Task[];
  steps: Step[];
  attachments: Attachment[];
  habits: Habit[];
  habitCheckins: HabitCheckin[];
  focusSessions: FocusSession[];
  search: SearchFilters;
}

export function applySyncData(state: SyncTarget, data: SyncChanges): Partial<SyncTarget> {
  let lists = upsertMany(state.lists, data.lists);
  let folders = upsertMany(state.folders, data.folders);
  let tags = state.tags;
  for (const g of data.tags || []) {
    tags = g.deleted ? removeById(tags, g.id) : upsert(tags, g);
  }
  let tasks = state.tasks;
  let steps = state.steps;
  for (const t of data.tasks || []) {
    tasks = upsert(tasks, t);
    for (const s of t.steps || []) {
      steps = s.deleted ? removeById(steps, s.id) : upsert(steps, s);
    }
  }
  for (const s of data.steps || []) {
    steps = s.deleted ? removeById(steps, s.id) : upsert(steps, s);
  }
  let attachments = state.attachments;
  for (const a of data.attachments || []) {
    attachments = a.deleted ? removeById(attachments, a.id) : upsert(attachments, a);
  }
  const habits = upsertMany(state.habits, data.habits);
  const habitCheckins = upsertMany(state.habitCheckins, data.habitCheckins);
  const focusSessions = upsertMany(state.focusSessions, data.focusSessions as FocusSession[] | undefined);
  const search = pruneSearchFilters(state.search, { lists, tags });
  return { lists, folders, tags, tasks, steps, attachments, habits, habitCheckins, focusSessions, search };
}

/** 注册 401 回调：自动退出并回到介绍页（与旧版一致） */
setUnauthorizedHandler(() => {
  const st = useAppStore.getState();
  void st.logout(false);
  toast.error('登录已过期，请重新登录');
});

/* ---------------- 选择器（视图 → 任务） ---------------- */

export function matchesSearch(task: Task, s: SearchFilters): boolean {
  const kw = s.keyword.trim().toLowerCase();
  if (kw && !`${task.title || ''}\n${task.notes || ''}`.toLowerCase().includes(kw)) return false;
  if (s.listId && task.listId !== s.listId) return false;
  if (s.tagId && !(task.tagIds || []).includes(s.tagId)) return false;
  if (s.priority !== '' && priorityOf(task) !== Number(s.priority)) return false;
  if (s.from && (!task.dueDate || task.dueDate < s.from)) return false;
  if (s.to && (!task.dueDate || task.dueDate > s.to)) return false;
  return true;
}

export function isMyDayOrDue(task: Task, today = todayStr()): boolean {
  return !!(
    task &&
    ((task.myDayDate && task.myDayDate <= today) || (task.dueDate && task.dueDate <= today))
  );
}

export function stepsOfTask(steps: Step[], taskId: string): Step[] {
  return steps
    .filter((s) => s.taskId === taskId && !s.deleted)
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
}

export function attachmentsOfTask(attachments: Attachment[], taskId: string): Attachment[] {
  return attachments.filter((a) => a.taskId === taskId && !a.deleted);
}

export function liveTasks(tasks: Task[]): Task[] {
  return tasks.filter((t) => !t.deleted && !t.purged);
}

export function tasksOfView(
  state: Pick<AppState, 'tasks' | 'view' | 'search' | 'sort'>,
): Task[] {
  const { tasks, view, search, sort } = state;
  const today = todayStr();
  let result: Task[];
  if (view === 'trash') {
    result = tasks.filter((t) => t.deleted && !t.purged);
  } else if (view === 'myday') {
    result = liveTasks(tasks).filter(
      (t) => (t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today),
    );
  } else if (view === 'important') {
    result = liveTasks(tasks).filter((t) => isImportant(t));
  } else if (view === 'planned') {
    result = liveTasks(tasks).filter((t) => t.dueDate);
  } else if (view === 'all') {
    result = liveTasks(tasks);
  } else if (view === 'completed') {
    result = liveTasks(tasks).filter((t) => t.completed);
  } else if (view.startsWith('list:')) {
    const id = view.slice(5);
    result = liveTasks(tasks).filter((t) => t.listId === id);
  } else if (view.startsWith('tag:')) {
    const id = view.slice(4);
    result = liveTasks(tasks).filter((t) => (t.tagIds || []).includes(id));
  } else if (view.startsWith('search:')) {
    result = liveTasks(tasks).filter((t) => matchesSearch(t, search));
  } else {
    result = liveTasks(tasks);
  }
  if (search.completed && view !== 'trash') {
    const want = search.completed === 'true';
    result = result.filter((t) => !!t.completed === want);
  }
  return applyClientSort(result, sort);
}

export function suggestionsOf(tasks: Task[]): Task[] {
  const today = todayStr();
  return liveTasks(tasks).filter(
    (t) =>
      !t.completed &&
      (!t.myDayDate || t.myDayDate > today) &&
      (isImportant(t) || (t.dueDate && t.dueDate <= today)),
  );
}

export function countsOf(state: Pick<AppState, 'tasks'>): {
  myday: number;
  important: number;
  completed: number;
  trash: number;
} {
  const today = todayStr();
  const tasks = liveTasks(state.tasks);
  return {
    myday: tasks.filter(
      (t) =>
        !t.completed &&
        ((t.myDayDate && t.myDayDate <= today) || (t.dueDate && t.dueDate <= today)),
    ).length,
    important: tasks.filter((t) => !t.completed && isImportant(t)).length,
    completed: tasks.filter((t) => t.completed).length,
    trash: state.tasks.filter((t) => t.deleted && !t.purged).length,
  };
}

/** 我的一天视图模板（供 TaskList 复用） */
export function viewTitleText(
  view: string,
  lists: TodoList[],
  tags: Tag[],
  search: SearchFilters,
): string {
  const titles: Record<string, string> = {
    myday: '我的一天',
    important: '重要',
    planned: '已计划',
    calendar: '日历',
    all: '所有任务',
    completed: '已完成',
    trash: '回收站',
  };
  if (view.startsWith('list:')) {
    const l = lists.find((x) => x.id === view.slice(5));
    return l ? `${l.icon || '📄'} ${l.name}` : '清单';
  }
  if (view.startsWith('tag:')) {
    const g = tags.find((x) => x.id === view.slice(4));
    return g ? `# ${g.name}` : '标签';
  }
  if (view.startsWith('search:')) return search.keyword ? `搜索: ${search.keyword}` : '搜索与筛选';
  return titles[view] || '任务';
}
