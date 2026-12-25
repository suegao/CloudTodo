/**
 * 快速添加智能语法解析（客户端实时预览）：
 * 支持 今天/明天/后天/N天后、周几/下周几、M月D日、MM/DD、HH:mm / N点 / 下午3点、
 * 每天/每周/每月/每年/工作日、! 重要、我的一天、#标签、@清单。
 * 解析结果供 Chip 预览与「取消单项识别」使用，创建任务时与服务端 /api/tasks/parse-smart 对齐。
 */
import type { SmartParseResult, SmartToken } from '@/types/api';
import { addDaysStr, fmtDue, nextWeekDate, REPEAT_LABELS, todayStr } from '@/lib/utils';

export type TokenType = 'tag' | 'list' | 'star' | 'myday' | 'repeat' | 'date' | 'time';

export interface ParsedToken {
  id: string;
  type: TokenType;
  raw: string;
  start: number;
  end: number;
  label: string;
  value: unknown;
}

export interface LocalParseResult {
  title: string;
  dueDate: string | null;
  dueTime: string | null;
  listName: string | null;
  tagNames: string[];
  important: boolean;
  priority: number;
  myDay: boolean;
  repeatType: string;
  repeatInterval: number;
  repeatWeekdays: number[];
  repeatDayOfMonth: number | null;
  tokens: ParsedToken[];
  allTokens: ParsedToken[];
}

export const TOKEN_ICON_LABELS: Record<TokenType, { icon: string; name: string }> = {
  date: { icon: 'calendar', name: '日期' },
  time: { icon: 'clock', name: '时间' },
  tag: { icon: 'hash', name: '标签' },
  list: { icon: 'folder', name: '清单' },
  star: { icon: 'star', name: '重要' },
  repeat: { icon: 'repeat', name: '重复' },
  myday: { icon: 'sun', name: '我的一天' },
};

function weekdayValue(value: string): number | null {
  const map: Record<string, number> = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 7, 天: 7, '7': 7 };
  return map[String(value)] ?? null;
}

/** 只有时间没有日期时：当天该时间已过则顺延到明天 */
export function inferDueDateForTime(time: string | null): string | null {
  if (!time) return null;
  const today = todayStr();
  const candidate = new Date(`${today}T${time}:00`);
  return candidate.getTime() < Date.now() ? addDaysStr(today, 1) : today;
}

export function parseSmartDate(text: string): string | null {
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
    const m = Number((monthDay || slash)![1]);
    const d = Number((monthDay || slash)![2]);
    const today = todayStr();
    let candidate = `${today.slice(0, 4)}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
    const probe = new Date(candidate + 'T00:00:00');
    if (Number.isNaN(probe.getTime()) || probe.getMonth() + 1 !== m || probe.getDate() !== d) return null;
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

export function parseSmartTime(text: string): string | null {
  const colon = text.match(/(\d{1,2})[:：](\d{1,2})/);
  const point = text.match(/(\d{1,2})\s*[点點时時]\s*(半|\d{1,2})?/);
  if (!colon && !point) return null;
  let h = Number(colon ? colon[1] : point![1]);
  let m = colon ? Number(colon[2]) : point![2] === '半' ? 30 : point![2] ? Number(point![2]) : 0;
  const hasPeriod = /上午|早上|中午|下午|晚上|傍晚/.test(text);
  // 中文待办语境里裸“3点 / 3点半”通常指下午；显式上午/早上仍按上午处理。
  if (!hasPeriod && point && h >= 1 && h <= 6) h += 12;
  if (/(下午|晚上|傍晚)/.test(text) && h < 12) h += 12;
  if (/(上午|早上)/.test(text) && h === 12) h = 0;
  if (h > 23 || m > 59) return null;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export function parseSmartRepeat(text: string): { repeatType: string; repeatWeekdays?: number[]; repeatDayOfMonth?: number | null } {
  if (text === '工作日') return { repeatType: 'DAILY', repeatWeekdays: [1, 2, 3, 4, 5] };
  if (text === '每天' || text === '每日') return { repeatType: 'DAILY' };
  const week = text.match(/^每(?:个)?(?:周|星期)([一二三四五六日天7])?$/);
  if (week) {
    const days = week[1] ? [weekdayValue(week[1])].filter((n): n is number => !!n) : [];
    return { repeatType: 'WEEKLY', repeatWeekdays: days };
  }
  const month = text.match(/^每(?:个)?月(\d{1,2})\s*[号日]?$/);
  if (month) return { repeatType: 'MONTHLY', repeatDayOfMonth: Number(month[1]) };
  if (text === '每月' || text === '每个月') return { repeatType: 'MONTHLY' };
  if (text === '每年') return { repeatType: 'YEARLY' };
  return { repeatType: 'NONE' };
}

export function tokenKey(token: { type: string; start: number; end: number }): string {
  return `${token.type}:${token.start}:${token.end}`;
}

export function titleFromTokens(raw: string, tokens: ParsedToken[]): string {
  let title = '';
  let cursor = 0;
  [...tokens]
    .sort((a, b) => a.start - b.start)
    .forEach((t) => {
      if (t.start < cursor) return;
      title += raw.slice(cursor, t.start) + ' ';
      cursor = t.end;
    });
  title += raw.slice(cursor);
  return title
    .replace(/\s+/g, ' ')
    .replace(/^[,，。.、;；:：\-\s]+/, '')
    .replace(/[,，。.、;；:：\-\s]+$/, '')
    .trim();
}

interface RawMatch {
  type: TokenType;
  raw: string;
  start: number;
  end: number;
  priority: number;
  match: RegExpExecArray;
}

/** 解析文本为 token 与结构化字段；cancelled 中的 tokenKey 视为未识别（原文保留在标题里） */
export function parseSmartText(input: string, cancelled?: Set<string>): LocalParseResult {
  const raw = String(input || '');
  const patterns: Array<{ type: TokenType; re: RegExp }> = [
    { type: 'tag', re: /#([^\s#]+)/g },
    { type: 'list', re: /@([^\s@]+)/g },
    { type: 'star', re: /[!！]/g },
    { type: 'myday', re: /我的一天/g },
    {
      type: 'repeat',
      re: /工作日|每天|每日|每(?:个)?(?:周|星期)[一二三四五六日天7]?|每(?:个)?月\d{1,2}\s*[号日]?|每月|每个月|每年/g,
    },
    {
      type: 'date',
      re: /大后天|后天|明天|明日|今天|今日|(?:下)?(?:个)?周[一二三四五六日天7]|(?:下)?(?:个)?星期[一二三四五六日天7]|\d+\s*天[后之過过]|\d{4}-\d{1,2}-\d{1,2}|\d{1,2}\s*月\s*\d{1,2}\s*[日号]|(?<![\d/])\d{1,2}[/\-]\d{1,2}(?![\d/])|下周/g,
    },
    {
      type: 'time',
      re: /(?:上午|早上|中午|下午|晚上|傍晚)?\s*\d{1,2}[:：]\d{1,2}|(?:上午|早上|中午|下午|晚上|傍晚)?\s*\d{1,2}\s*[点點时時]\s*(?:半|\d{1,2})?\s*分?/g,
    },
  ];

  const found: RawMatch[] = [];
  patterns.forEach((pattern, priority) => {
    let m: RegExpExecArray | null;
    pattern.re.lastIndex = 0;
    while ((m = pattern.re.exec(raw)) !== null) {
      if (m[0].length === 0) {
        pattern.re.lastIndex += 1;
        continue;
      }
      found.push({ type: pattern.type, raw: m[0], start: m.index, end: m.index + m[0].length, priority, match: m });
    }
  });
  found.sort((a, b) => a.start - b.start || a.priority - b.priority || b.end - a.end);

  const tokens: ParsedToken[] = [];
  let lastEnd = -1;
  found.forEach((item) => {
    if (item.start < lastEnd) return;
    let value: unknown = null;
    let label = item.raw;
    if (item.type === 'tag') {
      value = item.match[1];
      label = `#${value}`;
    } else if (item.type === 'list') {
      value = item.match[1];
      label = `@${value}`;
    } else if (item.type === 'star') {
      value = true;
      label = '重要';
    } else if (item.type === 'myday') {
      value = true;
      label = '我的一天';
    } else if (item.type === 'repeat') {
      value = parseSmartRepeat(item.raw);
      const v = value as { repeatType: string; repeatWeekdays?: number[] };
      label =
        v.repeatType === 'WEEKLY' && v.repeatWeekdays && v.repeatWeekdays.length
          ? `每周${'一二三四五六日'[v.repeatWeekdays[0] - 1]}`
          : v.repeatType === 'DAILY' && v.repeatWeekdays && v.repeatWeekdays.length === 5
            ? '工作日'
            : REPEAT_LABELS[v.repeatType] || item.raw;
    } else if (item.type === 'date') {
      value = parseSmartDate(item.raw);
      label = value ? fmtDue(String(value)) : item.raw;
    } else if (item.type === 'time') {
      value = parseSmartTime(item.raw);
      label = (value as string) || item.raw;
    }
    if (item.type === 'time' && !value) return;
    tokens.push({
      id: tokenKey(item),
      type: item.type,
      raw: item.raw,
      start: item.start,
      end: item.end,
      value,
      label,
    });
    lastEnd = item.end;
  });

  const isCancelled = (t: ParsedToken) => !!cancelled && cancelled.has(tokenKey(t));
  const active = tokens.filter((t) => !isCancelled(t));
  const first = (type: TokenType) => active.find((t) => t.type === type);
  const date = first('date');
  const time = first('time');
  const list = first('list');
  const repeat = first('repeat');
  const repeatValue = (repeat?.value as { repeatType: string; repeatWeekdays?: number[]; repeatDayOfMonth?: number | null }) || {
    repeatType: 'NONE',
  };

  return {
    title: titleFromTokens(raw, active),
    dueDate: date ? (date.value as string) : null,
    dueTime: time ? (time.value as string) : null,
    listName: list ? (list.value as string) : null,
    tagNames: active.filter((t) => t.type === 'tag').map((t) => t.value as string),
    important: active.some((t) => t.type === 'star'),
    priority: active.some((t) => t.type === 'star') ? 3 : 0,
    myDay: active.some((t) => t.type === 'myday'),
    repeatType: repeatValue.repeatType || 'NONE',
    repeatInterval: 1,
    repeatWeekdays: repeatValue.repeatWeekdays || [],
    repeatDayOfMonth: repeatValue.repeatDayOfMonth || null,
    tokens: active,
    allTokens: tokens,
  };
}

/**
 * 取消/恢复单个识别项：草稿按 tokenKey 记录取消项，文本编辑后按「类型 + 原文」重新定位，
 * 保证用户继续输入时已取消的识别项不回弹（与旧版 reconcileQuickDraft 一致）。
 */
export function reconcileCancelled(
  previous: { raw: string; cancelled: Set<string> } | null,
  raw: string,
): Set<string> {
  const parsed = parseSmartText(raw);
  if (!previous) return new Set();
  const cancelled = new Set<string>();
  previous.cancelled.forEach((oldKey) => {
    const [type, startStr, endStr] = oldKey.split(':');
    const start = Number(startStr);
    const oldRaw = previous.raw.slice(Number(startStr), Number(endStr));
    const candidates = parsed.allTokens.filter((t) => t.type === type && t.raw === oldRaw);
    const match = candidates.find((t) => t.start === start) || candidates[0];
    if (match) cancelled.add(tokenKey(match));
  });
  return cancelled;
}

/**
 * 合并服务端 /api/tasks/parse-smart 结果与本地预览解析（取消项以本地 token 为准）。
 * 服务端提供额外字段（reminderAt / dueDate 推断）时优先保留，最终结构对齐创建任务入参。
 */
export function mergeServerParse(
  raw: string,
  server: SmartParseResult | null,
  cancelled: Set<string>,
): SmartParseResult {
  const local = parseSmartText(raw, cancelled);
  const cancelledTypes = new Set(local.allTokens.filter((t) => cancelled.has(tokenKey(t))).map((t) => t.type));
  const hasType = (type: TokenType) => local.allTokens.some((t) => t.type === type);
  const hasActive = (type: TokenType) => local.tokens.some((t) => t.type === type);

  let dueDate = local.dueDate;
  if (!dueDate && !hasActive('date') && !cancelledTypes.has('date') && server?.dueDate) dueDate = server.dueDate;
  if (!dueDate && local.dueTime && !hasActive('date')) dueDate = inferDueDateForTime(local.dueTime);
  if (!dueDate && local.repeatType !== 'NONE' && !cancelledTypes.has('repeat') && !cancelledTypes.has('date') && server?.dueDate) {
    dueDate = server.dueDate;
  }

  let dueTime = local.dueTime;
  if (!dueTime && !hasType('time') && server?.dueTime) dueTime = server.dueTime;

  const listName = hasActive('list')
    ? local.listName
    : cancelledTypes.has('list')
      ? null
      : (server?.listName ?? null);

  const tagNames = hasType('tag')
    ? local.tagNames
    : cancelledTypes.has('tag')
      ? []
      : (server?.tagNames ?? []);

  const starCancelled = cancelledTypes.has('star');
  const important = local.important || (!hasType('star') && !starCancelled && !!server?.important);
  const priority = local.important
    ? 3
    : !hasType('star') && !starCancelled && server?.priority
      ? Number(server.priority)
      : 0;

  const myDayCancelled = cancelledTypes.has('myday');
  const myDay = local.myDay || (!hasType('myday') && !myDayCancelled && !!server?.myDay);

  const repeatCancelled = cancelledTypes.has('repeat');
  const serverRepeatType = server?.repeatType === 'WEEKDAYS' ? 'DAILY' : server?.repeatType || 'NONE';
  const repeatType = local.repeatType !== 'NONE' ? local.repeatType : repeatCancelled ? 'NONE' : serverRepeatType;
  const serverWeekdays = Array.isArray(server?.repeatWeekdays)
    ? (server!.repeatWeekdays as number[]).map(Number).filter((n) => n >= 1 && n <= 7)
    : String(server?.repeatWeekdays || '')
        .split(/[,，\s]+/)
        .map(Number)
        .filter((n) => n >= 1 && n <= 7);
  const repeatWeekdays =
    repeatType === 'WEEKLY' || (repeatType === 'DAILY' && local.repeatWeekdays.length)
      ? local.repeatWeekdays.length
        ? local.repeatWeekdays
        : serverWeekdays
      : [];

  return {
    title: local.title,
    dueDate,
    dueTime,
    reminderAt: server?.reminderAt ?? null,
    important,
    priority,
    myDay,
    repeatType,
    repeatInterval: local.repeatInterval || Number(server?.repeatInterval || 1),
    repeatWeekdays,
    repeatDayOfMonth:
      repeatType === 'MONTHLY' ? (local.repeatDayOfMonth ?? server?.repeatDayOfMonth ?? null) : null,
    repeatUntil: repeatType !== 'NONE' && !repeatCancelled ? (server?.repeatUntil ?? null) : null,
    repeatCount: repeatType !== 'NONE' && !repeatCancelled ? (server?.repeatCount ?? null) : null,
    repeatOccurrence: 1,
    listName,
    tagNames,
    tokens: local.tokens as unknown as SmartToken[],
  };
}
