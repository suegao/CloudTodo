/**
 * 浏览器任务提醒：定时轮询 + 系统通知 + 提示音（与旧版 app.js 行为一致）。
 * 提醒仅在本页面打开时检查；浏览器通知需要先授予权限。
 */
import type { Task } from '@/types/api';
import { todayStr } from '@/lib/utils';

export function notificationsSupported(): boolean {
  return typeof window !== 'undefined' && 'Notification' in window;
}

export function notificationPermission(): NotificationPermission | 'unsupported' {
  if (!notificationsSupported()) return 'unsupported';
  return Notification.permission;
}

export async function requestNotificationPermission(): Promise<NotificationPermission | 'unsupported'> {
  if (!notificationsSupported()) return 'unsupported';
  try {
    return await Notification.requestPermission();
  } catch {
    return Notification.permission;
  }
}

/** 用 WebAudio 播放短促提示音；浏览器限制自动播放时静默忽略 */
export function playNotificationSound(enabled: boolean) {
  if (!enabled) return;
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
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
  } catch {
    /* 忽略自动播放限制 */
  }
}

export function sendNotification(title: string, body: string, tag?: string, sound = true): boolean {
  if (!notificationsSupported() || Notification.permission !== 'granted') return false;
  try {
    new Notification(title, { body, tag });
    playNotificationSound(sound);
    return true;
  } catch {
    return false;
  }
}

/**
 * 检查到期提醒：遍历未完成未删除任务，reminderAt 到点后仅通知一次（taskId@reminderAt 去重）。
 * 返回新增的通知 key 集合。
 */
export function checkReminders(
  tasks: Iterable<Task>,
  notified: Set<string>,
  soundEnabled: boolean,
): string[] {
  if (!notificationsSupported() || Notification.permission !== 'granted') return [];
  const fired: string[] = [];
  const now = Date.now();
  for (const t of tasks) {
    if (!t.reminderAt || t.completed || t.deleted || t.purged) continue;
    const key = t.id + '@' + t.reminderAt;
    if (notified.has(key)) continue;
    const when = new Date(t.reminderAt.length <= 10 ? t.reminderAt + 'T00:00:00' : t.reminderAt).getTime();
    if (Number.isNaN(when)) continue;
    if (when <= now) {
      notified.add(key);
      fired.push(key);
      sendNotification(
        '任务提醒: ' + t.title,
        t.notes ? t.notes.slice(0, 80) : '来自枫哥待办的任务提醒',
        key,
        soundEnabled,
      );
    }
  }
  return fired;
}

/** 每日待办摘要：当天只发一次（ct_summary_date 记录已发送日期） */
export function maybeSendDailySummary(
  tasks: Iterable<Task>,
  summaryEnabled: boolean,
  soundEnabled: boolean,
) {
  if (!summaryEnabled || !notificationsSupported() || Notification.permission !== 'granted') return;
  const today = todayStr();
  try {
    if (localStorage.getItem('ct_summary_date') === today) return;
  } catch {
    return;
  }
  let count = 0;
  for (const t of tasks) {
    if (!t.completed && !t.deleted && !t.purged && t.dueDate === today) count += 1;
  }
  if (!count) return;
  try {
    localStorage.setItem('ct_summary_date', today);
  } catch {
    /* 忽略存储失败 */
  }
  sendNotification('今日待办摘要', `今天有 ${count} 个未完成任务`, 'daily-summary-' + today, soundEnabled);
}

export async function testNotification(soundEnabled: boolean): Promise<'ok' | 'denied' | 'unsupported'> {
  if (!notificationsSupported()) return 'unsupported';
  let perm = Notification.permission;
  if (perm === 'default') perm = await Notification.requestPermission();
  if (perm !== 'granted') return 'denied';
  sendNotification('枫哥待办测试提醒', '通知已正常工作，任务到期时会在这里提醒你。', 'test-' + Date.now(), soundEnabled);
  return 'ok';
}
