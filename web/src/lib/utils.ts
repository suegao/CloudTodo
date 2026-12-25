import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';
import type { Priority, Task } from '@/types/api';

/** shadcn/ui 标准 className 合并工具 */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

/* ---------------- 日期工具（与旧版 app.js 语义一致） ---------------- */

export function todayStr(d: Date = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

export function addDaysStr(dateStr: string, n: number): string {
  const d = new Date(dateStr + 'T00:00:00');
  d.setDate(d.getDate() + n);
  return todayStr(d);
}

export function dateStrOf(d: Date): string {
  return todayStr(d);
}

export function fmtDue(d?: string | null): string {
  if (!d) return '';
  const today = todayStr();
  if (d === today) return '今天';
  if (d === addDaysStr(today, 1)) return '明天';
  if (d === addDaysStr(today, -1)) return '昨天';
  if (d < today) return '已逾期 ' + d.slice(5);
  return `${Number(d.slice(5, 7))}月${Number(d.slice(8, 10))}日`;
}

export function dueClass(d?: string | null): 'overdue' | 'today' | '' {
  if (!d) return '';
  const today = todayStr();
  if (d < today) return 'overdue';
  if (d === today) return 'today';
  return '';
}

export function fmtReminder(r?: string | null): string {
  if (!r) return '';
  const d = new Date(r.length <= 10 ? r + 'T00:00:00' : r);
  if (Number.isNaN(d.getTime())) return r.replace('T', ' ');
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(
    d.getMinutes(),
  ).padStart(2, '0')}`;
}

export function fmtLocalDate(iso?: string | null): string {
  if (!iso) return '-';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso).slice(0, 10);
  return todayStr(d);
}

export function fmtLocalDateTime(iso?: string | null): string {
  if (!iso) return '-';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso).slice(0, 16).replace('T', ' ');
  return `${todayStr(d)} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export function fmtTime(iso?: string | null): string {
  if (!iso) return '';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '';
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export function fmtSize(bytes: number): string {
  const n = Number(bytes) || 0;
  if (n < 1024) return n + ' B';
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB';
  return (n / 1024 / 1024).toFixed(1) + ' MB';
}

/** 配额展示：不限（自部署）时不显示具体数字 */
export function fmtQuotaBytes(bytes?: number | null): string {
  if (bytes == null || !Number.isFinite(Number(bytes))) return '不限';
  const n = Number(bytes);
  if (n >= Number.MAX_SAFE_INTEGER / 2) return '不限';
  if (n >= 1024 * 1024 * 1024) return (n / 1024 / 1024 / 1024).toFixed(2).replace(/\.00$/, '') + ' GB';
  return fmtSize(n);
}

export function fmtPriceYuan(cents?: number | null): string {
  return '¥' + ((Number(cents) || 0) / 100).toFixed(2).replace(/\.00$/, '');
}

export function nextWeekDate(): string {
  const day = new Date(todayStr() + 'T00:00:00').getDay();
  return addDaysStr(todayStr(), (8 - day) % 7 || 7);
}

/** datetime-local 输入框所需的本地时间字符串 */
export function formatLocalInput(d: Date): string {
  return `${todayStr(d)}T${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export function toMin(s?: string | null): number {
  const [h, m] = String(s || '00:00').split(':').map(Number);
  return (h || 0) * 60 + (m || 0);
}

export function toHHmm(min: number): string {
  return `${String(Math.min(Math.floor(min / 60), 23)).padStart(2, '0')}:${String(Math.min(min % 60, 59)).padStart(2, '0')}`;
}

/* ---------------- 优先级 / 重复 / 颜色 ---------------- */

const PRIORITY_NAMES: Record<string, number> = { NONE: 0, LOW: 1, MEDIUM: 2, HIGH: 3 };
export const PRIORITY_LABELS: Record<number, string> = { 0: '无', 1: '低', 2: '中', 3: '高' };
export const PRIORITY_BY_INDEX: Priority[] = ['NONE', 'LOW', 'MEDIUM', 'HIGH'];
export const REPEAT_LABELS: Record<string, string> = {
  NONE: '不重复',
  DAILY: '每天',
  WEEKDAYS: '工作日',
  WEEKLY: '每周',
  MONTHLY: '每月',
  YEARLY: '每年',
};

/** 优先级统一归一化：兼容 NONE/LOW/MEDIUM/HIGH 与 0/1/2/3，并回退 important */
export function priorityOf(task?: Partial<Task> | null): number {
  if (!task) return 0;
  const raw = task.priority;
  const n =
    typeof raw === 'string' && raw.trim() !== '' && Number.isNaN(Number(raw))
      ? (PRIORITY_NAMES[raw.toUpperCase()] ?? 0)
      : Number(raw || 0);
  const normalized = Math.max(0, Math.min(3, n || 0));
  return normalized || (task.important ? 3 : 0);
}

export function priorityName(value: number | string): Priority {
  const n =
    typeof value === 'string' && Number.isNaN(Number(value))
      ? (PRIORITY_NAMES[value.toUpperCase()] ?? 0)
      : Number(value || 0);
  return PRIORITY_BY_INDEX[Math.max(0, Math.min(3, n || 0))];
}

export function isImportant(task?: Partial<Task> | null): boolean {
  return !!task && (!!task.important || priorityOf(task) === 3);
}

export function repeatWeekdaysOf(task?: RepeatLike | null): number[] {
  const raw = task?.repeatWeekdays;
  if (Array.isArray(raw)) return raw.map(Number).filter((n) => n >= 1 && n <= 7);
  return String(raw || '')
    .split(/[,，\s]+/)
    .map(Number)
    .filter((n) => n >= 1 && n <= 7);
}

export interface RepeatLike {
  repeatType?: string | null;
  repeatWeekdays?: string | string[] | number[] | null;
}

export function effectiveRepeatType(task?: RepeatLike | null): string {
  const type = task?.repeatType ? String(task.repeatType) : 'NONE';
  return type === 'WEEKDAYS' ? 'DAILY' : type;
}

export function isWorkdayRepeat(task?: RepeatLike | null): boolean {
  if (!task) return false;
  if (String(task.repeatType) === 'WEEKDAYS') return true;
  const days = repeatWeekdaysOf(task);
  return (
    effectiveRepeatType(task) === 'DAILY' &&
    days.length === 5 &&
    [1, 2, 3, 4, 5].every((d) => days.includes(d))
  );
}

export function repeatDescription(task?: Partial<Task> | null): string {
  if (!task) return '';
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

export const LIST_COLORS = [
  '#2564cf',
  '#107c10',
  '#d13438',
  '#ffb900',
  '#8764b8',
  '#00b7c3',
  '#e86a92',
  '#7a7574',
  '#ca5010',
  '#038387',
];

/** 清单颜色只接受 #rgb / #rrggbb，其他值统一回退 */
export function safeColor(value?: string | null, fallback = 'hsl(var(--muted-foreground) / 0.5)'): string {
  return typeof value === 'string' && /^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$/.test(value) ? value : fallback;
}

/** 任务排序：智能（与后端 / 旧客户端一致） */
export function compareSmart(a: Task, b: Task): number {
  const today = todayStr();
  const myDayOrDue = (t: Task) =>
    (t.myDayDate && t.myDayDate === today) || (t.dueDate && t.dueDate <= today);
  return (
    Number(!!a.completed) - Number(!!b.completed) ||
    Number(!myDayOrDue(a)) - Number(!myDayOrDue(b)) ||
    priorityOf(b) - priorityOf(a) ||
    (a.dueDate || '9999-12-31').localeCompare(b.dueDate || '9999-12-31') ||
    (a.createdAt || '').localeCompare(b.createdAt || '') ||
    (a.id || '').localeCompare(b.id || '')
  );
}

export type SortKey = 'smart' | 'due' | 'importance' | 'alpha' | 'created' | 'manual';

export const SORT_LABELS: Record<SortKey, string> = {
  smart: '智能',
  due: '截止日期',
  importance: '重要性',
  alpha: '名称',
  created: '创建时间',
  manual: '手动',
};

/** 客户端二次排序，与接口排序语义保持一致 */
export function applyClientSort(tasks: Task[], sort: SortKey): Task[] {
  const arr = [...tasks];
  if (sort === 'due') {
    arr.sort(
      (a, b) =>
        (a.dueDate || '9999-12-31').localeCompare(b.dueDate || '9999-12-31') ||
        (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') ||
        compareSmart(a, b),
    );
  } else if (sort === 'importance') {
    arr.sort(
      (a, b) =>
        priorityOf(b) - priorityOf(a) ||
        Number(!!b.important) - Number(!!a.important) ||
        compareSmart(a, b),
    );
  } else if (sort === 'alpha') {
    arr.sort((a, b) => (a.title || '').localeCompare(b.title || '', 'zh'));
  } else if (sort === 'created') {
    arr.sort((a, b) => (a.createdAt || '').localeCompare(b.createdAt || ''));
  } else if (sort === 'manual') {
    arr.sort(
      (a, b) =>
        (Number.isFinite(Number(a.sortOrder)) ? Number(a.sortOrder) : 1e9) -
          (Number.isFinite(Number(b.sortOrder)) ? Number(b.sortOrder) : 1e9) ||
        (a.createdAt || '').localeCompare(b.createdAt || ''),
    );
  } else {
    arr.sort(compareSmart);
  }
  return arr;
}

/** 简易 UUID（浏览器不支持 crypto.randomUUID 时回退） */
export function uuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}
