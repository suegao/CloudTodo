/**
 * 番茄钟状态（对应旧版 focus-habits.js 的 timer / settings / outbox）。
 * - 活动计时器与 outbox 持久化在 localStorage（ct_focus_timer_v1 / ct_focus_settings_v1 / ct_focus_outbox_v1）
 * - 使用绝对结束时间 endAt 计算剩余秒数，刷新/切后台后不漂移
 * - 已结束记录通过 /api/focus/sessions 入库（失败进 outbox 重试；409 表示已存在则丢弃）
 */
import { create } from 'zustand';
import { toast } from 'sonner';
import { api, ApiError } from '@/lib/api';
import { readLocal, writeLocal } from '@/lib/storage';
import { todayStr, uuid } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';
import type { FocusSession } from '@/types/api';

export type FocusMode = 'focus' | 'short' | 'long';

export interface FocusSettings {
  focus: number;
  short: number;
  long: number;
}

export interface FocusTimer {
  mode: FocusMode;
  totalSeconds: number;
  remainingSeconds: number;
  running: boolean;
  endAt: number | null;
  startedAt: string | null;
  taskId: string;
  noiseEnabled: boolean;
}

const TIMER_KEY = 'ct_focus_timer_v1';
const SETTINGS_KEY = 'ct_focus_settings_v1';
const OUTBOX_KEY = 'ct_focus_outbox_v1';

export const FOCUS_MODE_LABELS: Record<FocusMode, string> = { focus: '专注', short: '短休息', long: '长休息' };

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = readLocal(key);
    if (!raw) return fallback;
    const parsed = JSON.parse(raw);
    return parsed == null ? fallback : (parsed as T);
  } catch {
    return fallback;
  }
}

function writeJson(key: string, value: unknown) {
  try {
    writeLocal(key, JSON.stringify(value));
  } catch {
    /* 存储不可用时仅保留内存态 */
  }
}

const storedSettings = readJson<Partial<FocusSettings>>(SETTINGS_KEY, {});
const settings: FocusSettings = {
  focus: Number(storedSettings.focus) || 25,
  short: Number(storedSettings.short) || 5,
  long: Number(storedSettings.long) || 15,
};

function durationFor(mode: FocusMode): number {
  return Math.max(1, Math.min(120, Number(settings[mode]) || 1)) * 60;
}

const defaultTimer: FocusTimer = {
  mode: 'focus',
  totalSeconds: settings.focus * 60,
  remainingSeconds: settings.focus * 60,
  running: false,
  endAt: null,
  startedAt: null,
  taskId: '',
  noiseEnabled: false,
};

function loadTimer(): FocusTimer {
  const t = { ...defaultTimer, ...readJson<Partial<FocusTimer>>(TIMER_KEY, {}) };
  if (!FOCUS_MODE_LABELS[t.mode]) t.mode = 'focus';
  if (!Number.isFinite(t.totalSeconds) || t.totalSeconds <= 0) t.totalSeconds = durationFor(t.mode);
  if (!Number.isFinite(t.remainingSeconds) || t.remainingSeconds < 0 || t.remainingSeconds > t.totalSeconds) {
    t.remainingSeconds = t.totalSeconds;
  }
  return t;
}

function loadOutbox(): FocusSession[] {
  const arr = readJson<FocusSession[]>(OUTBOX_KEY, []);
  return Array.isArray(arr) ? arr : [];
}

function saveOutbox(outbox: FocusSession[]) {
  writeJson(OUTBOX_KEY, outbox);
}

/* ---------------- 音频与计时器实例（模块级，跨视图常驻） ---------------- */

let ticker: ReturnType<typeof setInterval> | null = null;
let flushing = false;
let audioContext: AudioContext | null = null;
let noiseSource: AudioBufferSourceNode | null = null;
let noiseGain: GainNode | null = null;

function startNoise() {
  if (noiseSource) return;
  const AudioCtx =
    window.AudioContext ||
    (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return;
  try {
    audioContext = audioContext || new AudioCtx();
    if (audioContext.state === 'suspended') void audioContext.resume();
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
  } catch {
    /* 浏览器限制音频自动播放 */
  }
}

function stopNoise() {
  if (noiseSource) {
    try {
      noiseSource.stop();
    } catch {
      /* 已停止 */
    }
    noiseSource.disconnect();
    noiseSource = null;
  }
  if (noiseGain) {
    noiseGain.disconnect();
    noiseGain = null;
  }
}

function syncNoise(timer: FocusTimer) {
  const shouldPlay = timer.running && timer.mode === 'focus' && timer.noiseEnabled;
  if (shouldPlay) startNoise();
  else stopNoise();
}

function taskSnapshot(taskId: string): string {
  const task = taskId ? useAppStore.getState().tasks.find((t) => t.id === taskId) : undefined;
  return task ? task.title : '自由专注';
}

interface FocusState {
  settings: FocusSettings;
  timer: FocusTimer;
  outbox: FocusSession[];
  /** 计时器每 250ms 触发一次刷新；界面对 timer 变更自动重渲染 */
  setTimer: (patch: Partial<FocusTimer>) => void;
  resetTimer: (mode?: FocusMode) => void;
  changeMode: (mode: FocusMode) => void;
  startTimer: () => void;
  pauseTimer: () => void;
  requestEndTimer: () => void;
  saveStoppedTimer: () => void;
  discardTimer: () => void;
  completeTimer: () => void;
  saveFocusSettings: (values: FocusSettings) => boolean;
  setNoiseEnabled: (enabled: boolean) => void;
  setTaskId: (taskId: string) => void;
  flushOutbox: () => Promise<void>;
  resetAll: () => void;
  init: () => void;
}

function saveTimer(timer: FocusTimer) {
  writeJson(TIMER_KEY, timer);
}

export const useFocusStore = create<FocusState>((set, get) => ({
  settings: { ...settings },
  timer: loadTimer(),
  outbox: loadOutbox(),

  setTimer: (patch) => {
    const timer = { ...get().timer, ...patch };
    saveTimer(timer);
    set({ timer });
  },

  resetTimer: (mode) => {
    const nextMode = mode || get().timer.mode;
    const timer: FocusTimer = {
      ...get().timer,
      mode: nextMode,
      totalSeconds: durationFor(nextMode),
      remainingSeconds: durationFor(nextMode),
      running: false,
      endAt: null,
      startedAt: null,
      noiseEnabled: nextMode === 'focus' ? get().timer.noiseEnabled : false,
    };
    stopNoise();
    saveTimer(timer);
    set({ timer });
  },

  changeMode: (mode) => {
    if (get().timer.running) {
      toast.error('请先暂停或结束当前计时');
      return;
    }
    get().resetTimer(mode);
  },

  startTimer: () => {
    const cur = get().timer;
    if (cur.running) return;
    let timer = { ...cur };
    if (timer.remainingSeconds <= 0) {
      timer = {
        ...timer,
        remainingSeconds: durationFor(timer.mode),
        totalSeconds: durationFor(timer.mode),
        startedAt: null,
      };
    }
    if (!timer.startedAt) timer.startedAt = new Date().toISOString();
    timer.running = true;
    timer.endAt = Date.now() + timer.remainingSeconds * 1000;
    saveTimer(timer);
    set({ timer });
    syncNoise(timer);
    ensureTicker();
  },

  pauseTimer: () => {
    const cur = get().timer;
    if (!cur.running || !cur.endAt) return;
    const timer: FocusTimer = {
      ...cur,
      remainingSeconds: Math.max(0, Math.ceil((cur.endAt - Date.now()) / 1000)),
      running: false,
      endAt: null,
    };
    stopNoise();
    saveTimer(timer);
    set({ timer });
  },

  requestEndTimer: () => {
    const t = get().timer;
    const elapsed = Math.max(0, t.totalSeconds - t.remainingSeconds);
    if (!t.running && (t.remainingSeconds === t.totalSeconds || t.remainingSeconds <= 0)) return;
    if (t.mode !== 'focus' || elapsed < 1) {
      get().resetTimer();
      return;
    }
    // 由 UI 层弹确认框（保存为 STOPPED / 丢弃）
  },

  saveStoppedTimer: () => {
    addFocusSession('STOPPED');
    get().resetTimer();
    toast.success('已保存提前结束记录');
  },

  discardTimer: () => {
    get().resetTimer();
    toast('已丢弃本次专注');
  },

  completeTimer: () => {
    const cur = get().timer;
    if (!cur.running) return;
    stopNoise();
    const timer: FocusTimer = { ...cur, running: false, remainingSeconds: 0, endAt: null };
    saveTimer(timer);
    set({ timer });
    if (cur.mode === 'focus') {
      addFocusSession('COMPLETED');
      toast.success('专注完成，已保存记录');
      try {
        if ('Notification' in window && Notification.permission === 'granted') {
          new Notification('专注完成', { body: '休息一下吧，本次专注已记录。' });
        }
      } catch {
        /* 浏览器可能限制通知 */
      }
    } else {
      toast.success('休息结束');
    }
  },

  saveFocusSettings: (values) => {
    if (
      !values ||
      [values.focus, values.short, values.long].some((v) => !Number.isFinite(v) || v < 1 || v > 120)
    ) {
      toast.error('时长需在 1–120 分钟之间');
      return false;
    }
    Object.assign(settings, {
      focus: values.focus,
      short: values.short,
      long: values.long,
    });
    writeJson(SETTINGS_KEY, settings);
    set({ settings: { ...settings } });
    if (!get().timer.running) get().resetTimer(get().timer.mode);
    toast.success('时长设置已保存');
    return true;
  },

  setNoiseEnabled: (enabled) => {
    const timer = { ...get().timer, noiseEnabled: enabled };
    saveTimer(timer);
    set({ timer });
    syncNoise(timer);
  },

  setTaskId: (taskId) => {
    const timer = { ...get().timer, taskId };
    saveTimer(timer);
    set({ timer });
  },

  flushOutbox: async () => {
    const st = useAppStore.getState();
    if (flushing || !st.online || !st.token || !get().outbox.length) return;
    flushing = true;
    try {
      while (get().outbox.length) {
        const payload = get().outbox[0];
        try {
          const saved = await api<FocusSession>('/api/focus/sessions', { method: 'POST', body: payload });
          useAppStore.getState().upsertFocusSessions([saved]);
          const rest = get().outbox.slice(1);
          saveOutbox(rest);
          set({ outbox: rest });
        } catch (e) {
          if (e instanceof ApiError && e.status === 409) {
            // 已存在（重试幂等）：丢弃该条并做一次全量同步
            const rest = get().outbox.slice(1);
            saveOutbox(rest);
            set({ outbox: rest });
            await useAppStore.getState().syncNow(true, true);
          } else {
            break;
          }
        }
      }
    } finally {
      flushing = false;
    }
  },

  resetAll: () => {
    stopNoise();
    const timer = { ...defaultTimer };
    saveTimer(timer);
    saveOutbox([]);
    set({ timer, outbox: [] });
  },

  init: () => {
    const outbox = get().outbox;
    if (outbox.length) {
      useAppStore.getState().upsertFocusSessions(
        outbox.map((p) => ({ ...p, taskTitle: taskSnapshot(p.taskId || ''), local: true })),
      );
    }
    const t = get().timer;
    if (t.running && t.endAt) {
      const remaining = Math.max(0, Math.ceil((t.endAt - Date.now()) / 1000));
      if (remaining <= 0) {
        get().completeTimer();
      } else {
        const timer = { ...t, remainingSeconds: remaining, noiseEnabled: false };
        saveTimer(timer);
        set({ timer });
        ensureTicker();
      }
    }
    void get().flushOutbox();
  },
}));

function ensureTicker() {
  if (ticker) return;
  ticker = setInterval(() => {
    const st = useFocusStore.getState();
    const timer = st.timer;
    if (!timer.running || !timer.endAt) return;
    const remaining = Math.max(0, Math.ceil((timer.endAt - Date.now()) / 1000));
    if (remaining <= 0) {
      st.completeTimer();
    } else if (remaining !== timer.remainingSeconds) {
      const next = { ...timer, remainingSeconds: remaining };
      saveTimer(next);
      useFocusStore.setState({ timer: next });
    }
  }, 250);
}

function addFocusSession(status: FocusSession['status']) {
  const timer = useFocusStore.getState().timer;
  const actual = status === 'COMPLETED' ? timer.totalSeconds : Math.max(0, timer.totalSeconds - timer.remainingSeconds);
  if (actual < 1) return;
  const startedAt = timer.startedAt || new Date(Date.now() - actual * 1000).toISOString();
  const startDate = new Date(startedAt);
  const focusDate = `${startDate.getFullYear()}-${String(startDate.getMonth() + 1).padStart(2, '0')}-${String(
    startDate.getDate(),
  ).padStart(2, '0')}`;
  const payload: FocusSession = {
    id: uuid(),
    taskId: timer.taskId || null,
    focusDate,
    startedAt,
    endedAt: new Date().toISOString(),
    plannedDurationSeconds: timer.totalSeconds,
    actualDurationSeconds: actual,
    status,
  };
  const outbox = [...useFocusStore.getState().outbox, payload];
  saveOutbox(outbox);
  useFocusStore.setState({ outbox });
  useAppStore.getState().upsertFocusSessions([
    { ...payload, taskTitle: taskSnapshot(payload.taskId || ''), local: true },
  ]);
  void useFocusStore.getState().flushOutbox();
}

export function focusFormatClock(seconds: number): string {
  const safe = Math.max(0, Math.ceil(seconds));
  return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`;
}

export function focusFormatMinutes(seconds: number): string {
  const mins = Math.floor(seconds / 60);
  return mins > 0 ? `${mins} 分钟` : '不足 1 分钟';
}

export function focusToday(): string {
  return todayStr();
}
