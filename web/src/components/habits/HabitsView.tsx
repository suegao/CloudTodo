import { useMemo, useState } from 'react';
import { CheckSquare, Plus, SquarePen } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Checkbox } from '@/components/ui/checkbox';
import { cn, addDaysStr, safeColor, todayStr } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';
import type { Habit, HabitCheckin } from '@/types/api';

const HABIT_ICONS = ['📚', '💧', '🏃', '🧘', '✍️', '🌱', '🛌', '🎧', '🥗', '🧹'];
const HABIT_COLORS = ['#3b6fd4', '#107c10', '#d13438', '#ffb900', '#8764b8', '#00b7c3', '#e86a92'];

function isChecked(checkins: HabitCheckin[], habitId: string, date: string): boolean {
  return checkins.some((c) => !c.deleted && c.habitId === habitId && c.checkinDate === date && c.completed);
}

function streakOf(checkins: HabitCheckin[], habitId: string): number {
  const today = todayStr();
  let cursor = isChecked(checkins, habitId, today) ? today : addDaysStr(today, -1);
  let count = 0;
  while (isChecked(checkins, habitId, cursor)) {
    count += 1;
    cursor = addDaysStr(cursor, -1);
  }
  return count;
}

interface HabitModalState {
  id: string | null;
  name: string;
  icon: string;
  color: string;
  archived: boolean;
}

export function HabitsView() {
  const habits = useAppStore((s) => s.habits);
  const habitCheckins = useAppStore((s) => s.habitCheckins);
  const createHabit = useAppStore((s) => s.createHabit);
  const updateHabit = useAppStore((s) => s.updateHabit);
  const toggleCheckin = useAppStore((s) => s.toggleCheckin);

  const [modal, setModal] = useState<HabitModalState | null>(null);
  const [saving, setSaving] = useState(false);

  const visible = habits.filter((h) => !h.deleted);
  const active = visible.filter((h) => !h.archived);
  const archived = visible.filter((h) => h.archived);

  const today = todayStr();
  const [year, month] = today.split('-').map(Number);

  const monthInfo = useMemo(() => {
    const first = new Date(year, month - 1, 1);
    const mondayIndex = (first.getDay() + 6) % 7;
    const daysInMonth = new Date(year, month, 0).getDate();
    const checkedDates = new Set(
      habitCheckins.filter((c) => !c.deleted && c.completed).map((c) => c.checkinDate),
    );
    const monthDates = Array.from(
      { length: daysInMonth },
      (_, i) => `${year}-${String(month).padStart(2, '0')}-${String(i + 1).padStart(2, '0')}`,
    );
    return {
      mondayIndex,
      checkedDates,
      monthDates,
      count: monthDates.filter((d) => checkedDates.has(d)).length,
    };
  }, [year, month, habitCheckins]);

  function openCreate() {
    setModal({ id: null, name: '', icon: HABIT_ICONS[0], color: HABIT_COLORS[0], archived: false });
  }

  function openEdit(h: Habit) {
    setModal({
      id: h.id,
      name: h.name,
      icon: h.icon || HABIT_ICONS[0],
      color: h.color || HABIT_COLORS[0],
      archived: !!h.archived,
    });
  }

  async function handleSave() {
    if (!modal || saving) return;
    if (!modal.name.trim()) {
      return;
    }
    setSaving(true);
    try {
      const ok = modal.id
        ? await updateHabit(modal.id, {
            name: modal.name,
            icon: modal.icon,
            color: modal.color,
            archived: modal.archived,
          })
        : await createHabit({ name: modal.name, icon: modal.icon, color: modal.color });
      if (ok) setModal(null);
    } finally {
      setSaving(false);
    }
  }

  function renderHabit(h: Habit, isArchived: boolean) {
    const done = isChecked(habitCheckins, h.id, today);
    const streak = streakOf(habitCheckins, h.id);
    const color = safeColor(h.color, '#3b6fd4');
    return (
      <div
        key={h.id}
        className={cn(
          'group flex items-center gap-3 rounded-xl border bg-card px-3 py-2.5 transition hover:border-primary/30',
          done && 'border-primary/30 bg-primary/[0.04]',
          isArchived && 'opacity-70',
        )}
      >
        <button
          type="button"
          role="checkbox"
          aria-checked={done}
          aria-label={done ? '取消打卡' : '打卡'}
          disabled={!!h.archived}
          onClick={() => void toggleCheckin(h.id)}
          className={cn(
            'flex h-7 w-7 shrink-0 items-center justify-center rounded-full border-2 text-sm transition',
            done
              ? 'border-primary bg-primary text-primary-foreground'
              : 'border-muted-foreground/40 hover:border-primary hover:bg-primary/10',
            h.archived && 'cursor-not-allowed opacity-60',
          )}
        >
          {done ? '✓' : ''}
        </button>
        <span
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-lg"
          style={{ background: `${color}18` }}
        >
          {h.icon || '🌱'}
        </span>
        <div className="min-w-0 flex-1">
          <div className="truncate text-sm font-medium">{h.name}</div>
          <div className="text-xs text-muted-foreground">
            {streak ? `连续 ${streak} 天` : done ? '今天已打卡' : '今天还未打卡'}
          </div>
        </div>
        <Button variant="ghost" size="icon-sm" title="编辑习惯" aria-label={`编辑习惯 ${h.name}`} onClick={() => openEdit(h)}>
          <SquarePen className="h-3.5 w-3.5" />
        </Button>
      </div>
    );
  }

  return (
    <div className="flex h-full flex-col">
      <header className="flex flex-wrap items-center gap-3 border-b bg-background/85 px-5 py-3 backdrop-blur sm:px-7">
        <div className="flex-1">
          <h1 className="text-xl font-semibold tracking-tight">习惯</h1>
          <p className="mt-0.5 text-xs text-muted-foreground">
            今天完成 {active.filter((h) => isChecked(habitCheckins, h.id, today)).length} / {active.length}
          </p>
        </div>
        <Button size="sm" className="gap-1.5" onClick={openCreate}>
          <Plus className="h-3.5 w-3.5" />
          新建习惯
        </Button>
      </header>

      <div className="grid flex-1 gap-5 overflow-y-auto p-5 sm:p-7 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="flex flex-col gap-2.5">
          {active.length === 0 ? (
            <div className="flex flex-col items-center gap-2 rounded-xl border border-dashed px-6 py-14 text-center">
              <CheckSquare className="h-8 w-8 text-muted-foreground/60" />
              <div className="text-sm font-medium">还没有习惯</div>
              <div className="text-xs text-muted-foreground">先创建一个小小的开始。</div>
              <Button variant="outline" size="sm" className="mt-1 gap-1.5" onClick={openCreate}>
                <Plus className="h-3.5 w-3.5" />
                新建习惯
              </Button>
            </div>
          ) : (
            active.map((h) => renderHabit(h, false))
          )}

          {archived.length > 0 && (
            <div className="mt-4">
              <div className="mb-2 px-1 text-xs font-medium text-muted-foreground">已归档</div>
              <div className="flex flex-col gap-2">{archived.map((h) => renderHabit(h, true))}</div>
            </div>
          )}
        </div>

        <aside className="flex flex-col gap-4">
          <div className="rounded-xl border bg-card p-4">
            <div className="mb-3 flex items-center justify-between">
              <span className="text-sm font-medium">本月完成</span>
              <strong className="text-sm tabular-nums">{monthInfo.count} 天</strong>
            </div>
            <div className="mb-1.5 grid grid-cols-7 gap-1 text-center text-[11px] text-muted-foreground">
              {['一', '二', '三', '四', '五', '六', '日'].map((w) => (
                <span key={w}>{w}</span>
              ))}
            </div>
            <div className="grid grid-cols-7 gap-1">
              {Array.from({ length: monthInfo.mondayIndex }, (_, i) => (
                <span key={`pad-${i}`} className="aspect-square" />
              ))}
              {monthInfo.monthDates.map((date) => {
                const done = monthInfo.checkedDates.has(date);
                const isToday = date === today;
                return (
                  <span
                    key={date}
                    title={date}
                    className={cn(
                      'flex aspect-square items-center justify-center rounded-md text-[11px] tabular-nums transition',
                      done ? 'bg-primary text-primary-foreground' : 'bg-muted/60 text-muted-foreground',
                      isToday && 'ring-2 ring-primary/50 ring-offset-1 ring-offset-background',
                    )}
                  >
                    {Number(date.slice(-2))}
                  </span>
                );
              })}
            </div>
            <div className="mt-3 flex items-center gap-4 text-[11px] text-muted-foreground">
              <span className="inline-flex items-center gap-1">
                <i className="block h-2.5 w-2.5 rounded-sm bg-primary" />
                已打卡
              </span>
              <span className="inline-flex items-center gap-1">
                <i className="block h-2.5 w-2.5 rounded-sm bg-muted" />
                未打卡
              </span>
            </div>
          </div>

          <div className="rounded-xl border border-dashed bg-muted/30 p-3 text-xs leading-relaxed text-muted-foreground">
            连续天数按今天（未打卡则从昨天）向前计算，断一天即重新开始。
          </div>
        </aside>
      </div>

      {/* 习惯编辑弹窗 */}
      <Dialog open={!!modal} onOpenChange={(o) => !o && setModal(null)}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>{modal?.id ? '编辑习惯' : '新建习惯'}</DialogTitle>
          </DialogHeader>
          {modal && (
            <div className="flex flex-col gap-4 px-5 py-4">
              <div className="grid gap-1.5">
                <Label htmlFor="habit-name">习惯名称</Label>
                <Input
                  id="habit-name"
                  value={modal.name}
                  maxLength={128}
                  placeholder="如：阅读 20 分钟"
                  onChange={(e) => setModal((m) => (m ? { ...m, name: e.target.value } : m))}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      e.preventDefault();
                      void handleSave();
                    }
                  }}
                />
              </div>
              <div className="grid gap-1.5">
                <Label>图标</Label>
                <div className="flex flex-wrap gap-1.5">
                  {HABIT_ICONS.map((icon) => (
                    <button
                      key={icon}
                      type="button"
                      aria-pressed={modal.icon === icon}
                      onClick={() => setModal((m) => (m ? { ...m, icon } : m))}
                      className={cn(
                        'flex h-9 w-9 items-center justify-center rounded-lg border text-lg transition',
                        modal.icon === icon ? 'border-primary bg-primary/10' : 'hover:border-primary/40',
                      )}
                    >
                      {icon}
                    </button>
                  ))}
                </div>
              </div>
              <div className="grid gap-1.5">
                <Label>主题色</Label>
                <div className="flex flex-wrap gap-2">
                  {HABIT_COLORS.map((c) => (
                    <button
                      key={c}
                      type="button"
                      title={c}
                      aria-pressed={modal.color === c}
                      onClick={() => setModal((m) => (m ? { ...m, color: c } : m))}
                      style={{ background: c }}
                      className={cn(
                        'h-7 w-7 rounded-full transition',
                        modal.color === c ? 'ring-2 ring-offset-2 ring-offset-background ring-primary' : 'opacity-80 hover:opacity-100',
                      )}
                    />
                  ))}
                </div>
              </div>
              {modal.id && (
                <label className="flex cursor-pointer items-center gap-2 text-sm">
                  <Checkbox
                    checked={modal.archived}
                    onCheckedChange={(v) => setModal((m) => (m ? { ...m, archived: !!v } : m))}
                  />
                  已归档（归档后不再显示在今日列表，可随时恢复）
                </label>
              )}
            </div>
          )}
          <DialogFooter>
            <Button variant="outline" onClick={() => setModal(null)}>
              取消
            </Button>
            <Button onClick={() => void handleSave()} disabled={saving || !modal?.name.trim()}>
              保存
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
