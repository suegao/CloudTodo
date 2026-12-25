import { useMemo, useState } from 'react';
import { Bell, Play, Pause, Square, Volume2, VolumeX, Settings2 } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { addDaysStr, cn, fmtLocalDate, todayStr } from '@/lib/utils';
import { liveTasks, useAppStore } from '@/store/useAppStore';
import {
  focusFormatClock,
  focusFormatMinutes,
  FOCUS_MODE_LABELS,
  useFocusStore,
  type FocusMode,
} from '@/store/useFocusStore';
import { sendNotification } from '@/lib/notifications';

const MODES: FocusMode[] = ['focus', 'short', 'long'];
const RING_RADIUS = 128;
const RING_CIRC = 2 * Math.PI * RING_RADIUS;

export function FocusView() {
  const tasks = useAppStore((s) => s.tasks);
  const focusSessions = useAppStore((s) => s.focusSessions);
  const prefs = useAppStore((s) => s.prefs);

  const settings = useFocusStore((s) => s.settings);
  const timer = useFocusStore((s) => s.timer);
  const changeMode = useFocusStore((s) => s.changeMode);
  const startTimer = useFocusStore((s) => s.startTimer);
  const pauseTimer = useFocusStore((s) => s.pauseTimer);
  const resetTimer = useFocusStore((s) => s.resetTimer);
  const saveStoppedTimer = useFocusStore((s) => s.saveStoppedTimer);
  const discardTimer = useFocusStore((s) => s.discardTimer);
  const saveFocusSettings = useFocusStore((s) => s.saveFocusSettings);
  const setNoiseEnabled = useFocusStore((s) => s.setNoiseEnabled);
  const setTaskId = useFocusStore((s) => s.setTaskId);

  const [settingsOpen, setSettingsOpen] = useState(false);
  const [draftSettings, setDraftSettings] = useState({ focus: 25, short: 5, long: 15 });
  const [endOpen, setEndOpen] = useState(false);

  const openTasks = useMemo(() => liveTasks(tasks).filter((t) => !t.completed), [tasks]);
  const taskValid = !timer.taskId || openTasks.some((t) => t.id === timer.taskId);
  const selectedTaskId = taskValid ? timer.taskId : '';

  const elapsed = Math.max(0, timer.totalSeconds - timer.remainingSeconds);
  const progress = timer.totalSeconds > 0 ? 1 - timer.remainingSeconds / timer.totalSeconds : 0;

  const today = todayStr();
  const stats = useMemo(() => {
    const sessions = focusSessions.filter((s) => !s.deleted);
    const todaySessions = sessions.filter((s) => s.focusDate === today);
    const todaySeconds = todaySessions.reduce((sum, s) => sum + Number(s.actualDurationSeconds || 0), 0);
    const days = Array.from({ length: 7 }, (_, i) => addDaysStr(today, i - 6));
    const values = days.map((d) =>
      Math.round(
        sessions
          .filter((s) => s.focusDate === d)
          .reduce((sum, s) => sum + Number(s.actualDurationSeconds || 0), 0) / 60,
      ),
    );
    const max = Math.max(25, ...values);
    const recent = [...sessions]
      .sort((a, b) => (b.startedAt || '').localeCompare(a.startedAt || ''))
      .slice(0, 8);
    return {
      minutes: Math.floor(todaySeconds / 60),
      completedCount: todaySessions.filter((s) => s.status === 'COMPLETED').length,
      days,
      values,
      max,
      recent,
    };
  }, [focusSessions, today]);

  const stateLabel = timer.running
    ? '正在进行'
    : timer.remainingSeconds <= 0
      ? '已完成'
      : timer.remainingSeconds < timer.totalSeconds
        ? '已暂停'
        : '准备开始';

  const toggleLabel = timer.running
    ? '暂停'
    : timer.remainingSeconds < timer.totalSeconds && timer.remainingSeconds > 0
      ? '继续'
      : timer.remainingSeconds <= 0
        ? '再来一次'
        : timer.mode === 'focus'
          ? '开始专注'
          : '开始休息';

  const showEnd = !(!timer.running && (timer.remainingSeconds === timer.totalSeconds || timer.remainingSeconds <= 0));

  function handleToggle() {
    if (timer.running) pauseTimer();
    else startTimer();
  }

  function handleEndClick() {
    if (timer.mode !== 'focus' || elapsed < 1) {
      resetTimer();
      return;
    }
    setEndOpen(true);
  }

  function handleSaveStopped() {
    saveStoppedTimer();
    setEndOpen(false);
  }

  function handleDiscard() {
    discardTimer();
    setEndOpen(false);
  }

  function handleNoiseToggle() {
    const next = !timer.noiseEnabled;
    setNoiseEnabled(next);
    if (next && timer.mode === 'focus' && !timer.running) {
      toast('白噪音将在开始专注后播放');
    }
  }

  function openSettings() {
    setDraftSettings({ ...settings });
    setSettingsOpen(true);
  }

  function handleSaveSettings() {
    if (saveFocusSettings(draftSettings)) setSettingsOpen(false);
  }

  function handleTestDone() {
    sendNotification('专注完成', '休息一下吧，本次专注已记录。', 'focus-test', prefs.notifySound);
    toast.success('已发送测试通知（需已授权浏览器通知）');
  }

  return (
    <div className="flex h-full flex-col">
      <header className="flex flex-wrap items-center gap-3 border-b bg-background/85 px-5 py-3 backdrop-blur sm:px-7">
        <div className="flex-1">
          <h1 className="text-xl font-semibold tracking-tight">专注</h1>
          <p className="mt-0.5 text-xs text-muted-foreground">把注意力留给眼前的一件事</p>
        </div>
        <Button variant="outline" size="sm" className="gap-1.5" onClick={openSettings}>
          <Settings2 className="h-3.5 w-3.5" />
          时长设置
        </Button>
      </header>

      <div className="grid flex-1 gap-5 overflow-y-auto p-5 sm:p-7 lg:grid-cols-[minmax(0,1fr)_340px]">
        {/* 主计时卡 */}
        <div className="flex flex-col items-center rounded-2xl border bg-card p-6 shadow-sm">
          <div className="inline-flex items-center rounded-lg bg-muted p-1" role="tablist" aria-label="计时模式">
            {MODES.map((m) => (
              <button
                key={m}
                type="button"
                role="tab"
                aria-selected={timer.mode === m}
                onClick={() => changeMode(m)}
                className={cn(
                  'rounded-md px-4 py-1.5 text-sm font-medium transition',
                  timer.mode === m ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground',
                )}
              >
                {FOCUS_MODE_LABELS[m]}
              </button>
            ))}
          </div>

          {/* 进度环 */}
          <div className="relative my-6 flex h-[300px] w-[300px] items-center justify-center">
            <svg viewBox="0 0 300 300" className="absolute inset-0 -rotate-90">
              <circle cx="150" cy="150" r={RING_RADIUS} fill="none" stroke="hsl(var(--muted))" strokeWidth="10" />
              <circle
                cx="150"
                cy="150"
                r={RING_RADIUS}
                fill="none"
                stroke="hsl(var(--primary))"
                strokeWidth="10"
                strokeLinecap="round"
                strokeDasharray={RING_CIRC}
                strokeDashoffset={RING_CIRC * (1 - progress)}
                className="transition-[stroke-dashoffset] duration-300"
              />
            </svg>
            <div className="relative text-center">
              <div className="text-5xl font-semibold tabular-nums tracking-tight">{focusFormatClock(timer.remainingSeconds)}</div>
              <div className="mt-2 text-sm text-muted-foreground">{stateLabel}</div>
              <div className="mt-1 text-xs text-muted-foreground/80">
                {FOCUS_MODE_LABELS[timer.mode]} · 计划 {Math.round(timer.totalSeconds / 60)} 分钟
              </div>
            </div>
          </div>

          {/* 关联任务 */}
          <div className="mb-5 flex w-full max-w-md items-center gap-2">
            <span className="shrink-0 text-xs text-muted-foreground">关联任务</span>
            <Select
              value={selectedTaskId || '__none__'}
              onValueChange={(v) => setTaskId(v === '__none__' ? '' : v)}
              disabled={timer.mode !== 'focus'}
            >
              <SelectTrigger className="h-8 text-[13px]">
                <SelectValue placeholder="不关联任务" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="__none__">不关联任务</SelectItem>
                {openTasks.map((t) => (
                  <SelectItem key={t.id} value={t.id}>
                    {t.title}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          {/* 控制 */}
          <div className="flex items-center gap-3">
            <Button size="lg" className="min-w-[140px] gap-2" onClick={handleToggle}>
              {timer.running ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
              {toggleLabel}
            </Button>
            {showEnd && (
              <Button variant="outline" size="lg" className="gap-2" onClick={handleEndClick}>
                <Square className="h-4 w-4" />
                结束
              </Button>
            )}
          </div>

          {/* 白噪音 */}
          <button
            type="button"
            onClick={handleNoiseToggle}
            disabled={timer.mode !== 'focus'}
            aria-pressed={timer.noiseEnabled && timer.mode === 'focus'}
            className={cn(
              'mt-5 inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-xs transition disabled:opacity-50',
              timer.noiseEnabled && timer.mode === 'focus'
                ? 'border-primary/40 bg-primary/10 text-primary'
                : 'text-muted-foreground hover:border-primary/30',
            )}
          >
            {timer.noiseEnabled && timer.mode === 'focus' ? <Volume2 className="h-3.5 w-3.5" /> : <VolumeX className="h-3.5 w-3.5" />}
            白噪音
            <span className="text-[11px]">
              {timer.noiseEnabled && timer.mode === 'focus' ? (timer.running ? '播放中' : '已开启') : '关闭'}
            </span>
          </button>
        </div>

        {/* 侧栏统计 */}
        <aside className="flex flex-col gap-4">
          <div className="grid grid-cols-2 gap-3">
            <div className="rounded-xl border bg-card p-4">
              <div className="text-xs text-muted-foreground">今日专注</div>
              <div className="mt-1 text-2xl font-semibold tabular-nums">{stats.minutes} 分钟</div>
            </div>
            <div className="rounded-xl border bg-card p-4">
              <div className="text-xs text-muted-foreground">完成番茄</div>
              <div className="mt-1 text-2xl font-semibold tabular-nums">{stats.completedCount} 个</div>
            </div>
          </div>

          <div className="rounded-xl border bg-card p-4">
            <div className="mb-3 flex items-baseline justify-between">
              <span className="text-sm font-medium">近 7 天</span>
              <span className="text-[11px] text-muted-foreground">专注分钟</span>
            </div>
            <div className="flex h-40 items-end gap-2">
              {stats.days.map((date, i) => (
                <div key={date} className="flex flex-1 flex-col items-center gap-1.5" title={`${date.slice(5)}：${stats.values[i]} 分钟`}>
                  <div className="flex h-28 w-full items-end justify-center rounded-md bg-muted/50">
                    <div
                      className={cn('w-full rounded-md transition-all', date === today ? 'bg-primary' : 'bg-primary/45')}
                      style={{ height: `${Math.max(4, (stats.values[i] / stats.max) * 100)}%` }}
                    />
                  </div>
                  <span className={cn('text-[10px] tabular-nums', date === today ? 'font-medium text-primary' : 'text-muted-foreground')}>
                    {date.slice(5).replace('-', '/')}
                  </span>
                </div>
              ))}
            </div>
          </div>

          <div className="rounded-xl border bg-card p-4">
            <div className="mb-2 text-sm font-medium">最近记录</div>
            {stats.recent.length === 0 ? (
              <div className="py-6 text-center text-xs text-muted-foreground">还没有专注记录</div>
            ) : (
              <div className="flex flex-col divide-y">
                {stats.recent.map((s) => (
                  <div key={s.id} className="flex items-center justify-between gap-2 py-2 text-xs">
                    <span className="truncate font-medium">{s.taskTitle || '自由专注'}</span>
                    <span className="shrink-0 text-[11px] text-muted-foreground">
                      {fmtLocalDate(s.focusDate).slice(5)} · {focusFormatMinutes(s.actualDurationSeconds)} ·{' '}
                      {s.status === 'COMPLETED' ? '完成' : '提前结束'}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>

          <Button variant="ghost" size="sm" className="gap-1.5 self-start text-xs text-muted-foreground" onClick={handleTestDone}>
            <Bell className="h-3.5 w-3.5" />
            发送测试完成通知
          </Button>
        </aside>
      </div>

      {/* 时长设置 */}
      <Dialog open={settingsOpen} onOpenChange={setSettingsOpen}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>专注时长设置</DialogTitle>
          </DialogHeader>
          <div className="grid gap-3 px-5 py-4">
            {(
              [
                ['focus', '专注（分钟）'],
                ['short', '短休息（分钟）'],
                ['long', '长休息（分钟）'],
              ] as Array<[keyof typeof draftSettings, string]>
            ).map(([key, label]) => (
              <div key={key} className="grid gap-1.5">
                <Label htmlFor={`focus-${key}`}>{label}</Label>
                <Input
                  id={`focus-${key}`}
                  type="number"
                  min={1}
                  max={120}
                  value={draftSettings[key]}
                  onChange={(e) => setDraftSettings((s) => ({ ...s, [key]: Number(e.target.value) }))}
                />
              </div>
            ))}
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setSettingsOpen(false)}>
              取消
            </Button>
            <Button onClick={handleSaveSettings}>保存</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* 结束确认 */}
      <Dialog open={endOpen} onOpenChange={setEndOpen}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>结束本次专注？</DialogTitle>
          </DialogHeader>
          <div className="px-5 py-4 text-sm text-muted-foreground">
            已专注 <strong className="text-foreground">{focusFormatMinutes(elapsed)}</strong>。可以保存为提前结束记录，或直接丢弃。
          </div>
          <DialogFooter>
            <Button variant="ghost" className="text-destructive hover:text-destructive" onClick={handleDiscard}>
              丢弃
            </Button>
            <Button onClick={handleSaveStopped}>保存记录</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
