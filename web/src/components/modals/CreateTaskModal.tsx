import { useMemo, useState, type ReactNode } from 'react';
import { Bell, Calendar, Flag, ListChecks, Plus, Repeat, Star, Sun, X } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Checkbox } from '@/components/ui/checkbox';
import { TagField } from '@/components/tasks/TagField';
import {
  addDaysStr,
  cn,
  fmtReminder,
  formatLocalInput,
  isWorkdayRepeat,
  nextWeekDate,
  repeatWeekdaysOf,
  todayStr,
  toMin,
} from '@/lib/utils';
import { useAppStore, type CreateModalState, type TaskDraft } from '@/store/useAppStore';

const WEEKDAYS = [
  { value: 1, label: '一' },
  { value: 2, label: '二' },
  { value: 3, label: '三' },
  { value: 4, label: '四' },
  { value: 5, label: '五' },
  { value: 6, label: '六' },
  { value: 7, label: '日' },
];

const PRIORITIES = [
  { value: 0, label: '无' },
  { value: 1, label: '低' },
  { value: 2, label: '中' },
  { value: 3, label: '高' },
];

function ShortcutChip({
  active,
  onClick,
  children,
}: {
  active?: boolean;
  onClick: () => void;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={!!active}
      className={cn(
        'rounded-full border px-2.5 py-1 text-xs transition',
        active ? 'border-primary bg-primary/10 font-medium text-primary' : 'text-muted-foreground hover:border-primary/40 hover:text-foreground',
      )}
    >
      {children}
    </button>
  );
}

export function CreateTaskModal() {
  const state = useAppStore((s) => s.createModal);
  if (!state) return null;
  return <CreateTaskModalInner state={state} />;
}

function CreateTaskModalInner({ state }: { state: CreateModalState }) {
  const lists = useAppStore((s) => s.lists);
  const view = useAppStore((s) => s.view);
  const closeCreateModal = useAppStore((s) => s.closeCreateModal);
  const createTask = useAppStore((s) => s.createTask);

  const prefill = state.prefill;
  const today = todayStr();
  const visibleLists = lists.filter((l) => !l.deleted);

  const [title, setTitle] = useState(prefill?.title || '');
  const [listId, setListId] = useState<string>(() => {
    if (prefill?.listId) return prefill.listId;
    if (view.startsWith('list:')) return view.slice(5);
    return '__none__';
  });
  const [tagIds, setTagIds] = useState<string[]>(() => {
    if (prefill?.tagIds) return prefill.tagIds;
    if (view.startsWith('tag:')) return [view.slice(4)];
    return [];
  });
  const [dueDate, setDueDate] = useState(prefill?.dueDate || state.dueDate || '');
  const [dueTime, setDueTime] = useState(state.dueTime || prefill?.dueTime || '');
  const [dueEndTime, setDueEndTime] = useState(state.dueEndTime || prefill?.dueEndTime || '');
  const [reminderAt, setReminderAt] = useState(prefill?.reminderAt ? prefill.reminderAt.slice(0, 16) : '');
  const [repeat, setRepeat] = useState(() => {
    if (prefill && isWorkdayRepeat(prefill)) return 'WEEKDAYS';
    return prefill?.repeatType && prefill.repeatType !== 'NONE' ? prefill.repeatType : 'NONE';
  });
  const [weekdays, setWeekdays] = useState<number[]>(() => {
    const pref = prefill ? repeatWeekdaysOf(prefill) : [];
    if (pref.length) return pref;
    const initialRepeat = prefill && isWorkdayRepeat(prefill) ? 'WEEKDAYS' : prefill?.repeatType || 'NONE';
    if (initialRepeat === 'WEEKDAYS') return [1, 2, 3, 4, 5];
    if (initialRepeat === 'WEEKLY') {
      const day = new Date((prefill?.dueDate || state.dueDate || todayStr()) + 'T00:00:00').getDay();
      return [day === 0 ? 7 : day];
    }
    return [];
  });
  const [dayOfMonth, setDayOfMonth] = useState<number>(() => {
    if (prefill?.repeatDayOfMonth) return prefill.repeatDayOfMonth;
    const d = prefill?.dueDate || state.dueDate || '';
    return d ? Number(d.slice(8)) : 1;
  });
  const [endType, setEndType] = useState<'never' | 'date' | 'count'>(() =>
    prefill?.repeatUntil ? 'date' : prefill?.repeatCount ? 'count' : 'never',
  );
  const [endDate, setEndDate] = useState(prefill?.repeatUntil || '');
  const [endCount, setEndCount] = useState(prefill?.repeatCount || 10);
  const [priority, setPriority] = useState<number>(() => {
    if (prefill?.priority != null) return Number(prefill.priority);
    return prefill?.important ? 3 : 0;
  });
  const [myDay, setMyDay] = useState<boolean>(() => (prefill?.myDayDate ? true : view === 'myday'));
  const [notes, setNotes] = useState(prefill?.notes || '');
  const [steps, setSteps] = useState<string[]>(() => prefill?.steps || []);
  const [stepInput, setStepInput] = useState('');
  const [busy, setBusy] = useState(false);

  const reminderBase = useMemo(() => {
    const date = dueDate || today;
    const time = dueTime || '09:00';
    return new Date(`${date}T${time}:00`).getTime();
  }, [dueDate, dueTime, today]);

  const reminderOffsets: Record<string, number> = {
    ontime: 0,
    '5min': 5 * 60 * 1000,
    '1hour': 60 * 60 * 1000,
    '1day': 24 * 60 * 60 * 1000,
  };
  const reminderTime = reminderAt ? new Date(reminderAt).getTime() : NaN;

  function applyReminder(key: string) {
    if (key === 'custom') return;
    setReminderAt(formatLocalInput(new Date(reminderBase - reminderOffsets[key])));
  }

  const reminderHint = reminderAt
    ? `将在 ${fmtReminder(reminderAt)} 提醒`
    : dueDate || dueTime
      ? '可选择快捷提醒，或自定义具体时间。'
      : '选择日期和时间后，可快速设置提醒。';

  function handleRepeatChange(value: string) {
    setRepeat(value);
    if (value === 'WEEKDAYS') setWeekdays([1, 2, 3, 4, 5]);
    if (value === 'WEEKLY' && weekdays.length === 0) {
      const day = new Date((dueDate || today) + 'T00:00:00').getDay();
      setWeekdays([day === 0 ? 7 : day]);
    }
    if (value === 'MONTHLY' && (!dayOfMonth || dayOfMonth < 1)) {
      setDayOfMonth(dueDate ? Number(dueDate.slice(8)) : 1);
    }
  }

  function toggleWeekday(day: number) {
    setWeekdays((prev) => (prev.includes(day) ? prev.filter((d) => d !== day) : [...prev, day].sort((a, b) => a - b)));
  }

  function addStepDraft() {
    const v = stepInput.trim();
    if (!v) return;
    setSteps((prev) => [...prev, v]);
    setStepInput('');
  }

  async function handleSubmit() {
    if (busy) return;
    if (!title.trim()) {
      toast.error('请填写任务标题');
      return;
    }
    if (dueTime && dueEndTime && toMin(dueEndTime) <= toMin(dueTime)) {
      toast.error('结束时间需要晚于开始时间');
      return;
    }
    const repeatType = repeat === 'WEEKDAYS' ? 'DAILY' : repeat;
    if (repeatType === 'WEEKLY' && weekdays.length === 0) {
      toast.error('请至少选择一个重复星期');
      return;
    }
    if (repeatType === 'MONTHLY' && (!dayOfMonth || dayOfMonth < 1 || dayOfMonth > 31)) {
      toast.error('每月日期需要在 1 到 31 之间');
      return;
    }
    const effectiveEndType = repeatType === 'NONE' ? 'never' : endType;
    if (effectiveEndType === 'date' && !endDate) {
      toast.error('请选择重复结束日期');
      return;
    }
    if (effectiveEndType === 'date' && dueDate && endDate < dueDate) {
      toast.error('重复结束日期不能早于任务日期');
      return;
    }
    if (effectiveEndType === 'count' && (!endCount || endCount < 1)) {
      toast.error('重复次数至少为 1');
      return;
    }

    const draft: TaskDraft = {
      title: title.trim(),
      listId: listId === '__none__' ? null : listId,
      dueDate: dueDate || null,
      dueTime: dueTime || null,
      dueEndTime: dueEndTime || null,
      reminderAt: reminderAt || null,
      priority,
      important: priority === 3,
      myDayDate: myDay ? today : null,
      repeatType,
      repeatInterval: 1,
      repeatWeekdays: repeat === 'WEEKLY' ? weekdays.slice().sort((a, b) => a - b).join(',') : repeat === 'WEEKDAYS' ? '1,2,3,4,5' : '',
      repeatDayOfMonth: repeatType === 'MONTHLY' ? dayOfMonth : null,
      repeatUntil: effectiveEndType === 'date' ? endDate : null,
      repeatCount: effectiveEndType === 'count' ? endCount : null,
      repeatOccurrence: 1,
      notes: notes || null,
      tagIds: tagIds.slice(),
      steps,
    };
    setBusy(true);
    try {
      const created = await createTask(draft);
      if (created) closeCreateModal();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog open onOpenChange={(o) => !o && closeCreateModal()}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>新建任务</DialogTitle>
        </DialogHeader>

        <div className="flex max-h-[72vh] flex-col gap-4 overflow-y-auto px-5 py-4">
          {/* 标题 */}
          <div className="grid gap-1.5">
            <label className="text-xs font-medium text-muted-foreground" htmlFor="create-title">
              任务标题
            </label>
            <Input
              id="create-title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="准备做什么？"
              maxLength={512}
              autoFocus
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                  e.preventDefault();
                  void handleSubmit();
                }
              }}
            />
          </div>

          {/* 清单 + 标签 */}
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="grid gap-1.5">
              <span className="text-xs font-medium text-muted-foreground">所属清单</span>
              <Select value={listId} onValueChange={setListId}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__none__">未归类</SelectItem>
                  {visibleLists.map((l) => (
                    <SelectItem key={l.id} value={l.id}>
                      {l.icon || '📄'} {l.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="grid gap-1.5">
              <span className="text-xs font-medium text-muted-foreground">标签</span>
              <TagField selected={tagIds} onChange={setTagIds} compact />
            </div>
          </div>

          {/* 日期 */}
          <div className="grid gap-2">
            <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Calendar className="h-3.5 w-3.5" />
              日期
            </span>
            <div className="flex flex-wrap gap-1.5">
              <ShortcutChip active={dueDate === today} onClick={() => setDueDate(today)}>
                今天
              </ShortcutChip>
              <ShortcutChip active={dueDate === addDaysStr(today, 1)} onClick={() => setDueDate(addDaysStr(today, 1))}>
                明天
              </ShortcutChip>
              <ShortcutChip active={dueDate === nextWeekDate()} onClick={() => setDueDate(nextWeekDate())}>
                下周
              </ShortcutChip>
              <ShortcutChip onClick={() => undefined}>自选</ShortcutChip>
            </div>
            <Input type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} aria-label="截止日期" />
          </div>

          {/* 开始 / 结束时间 */}
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="grid gap-1.5">
              <span className="text-xs font-medium text-muted-foreground">开始时间</span>
              <Input type="time" value={dueTime} onChange={(e) => setDueTime(e.target.value)} aria-label="开始时间" />
            </div>
            <div className="grid gap-1.5">
              <span className="text-xs font-medium text-muted-foreground">结束时间</span>
              <Input type="time" value={dueEndTime} onChange={(e) => setDueEndTime(e.target.value)} aria-label="结束时间" />
            </div>
          </div>

          {/* 提醒 */}
          <div className="grid gap-2">
            <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Bell className="h-3.5 w-3.5" />
              提醒
            </span>
            <div className="flex flex-wrap gap-1.5">
              {[
                ['ontime', '准时'],
                ['5min', '提前 5 分钟'],
                ['1hour', '提前 1 小时'],
                ['1day', '提前 1 天'],
              ].map(([key, label]) => (
                <ShortcutChip key={key} active={reminderTime === reminderBase - reminderOffsets[key]} onClick={() => applyReminder(key)}>
                  {label}
                </ShortcutChip>
              ))}
              <ShortcutChip onClick={() => undefined}>自定义</ShortcutChip>
            </div>
            <Input
              type="datetime-local"
              value={reminderAt}
              onChange={(e) => setReminderAt(e.target.value)}
              aria-label="提醒时间"
            />
            <span className="text-[11px] text-muted-foreground">{reminderHint}</span>
          </div>

          {/* 重复 */}
          <div className="grid gap-2">
            <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Repeat className="h-3.5 w-3.5" />
              重复
            </span>
            <Select value={repeat} onValueChange={handleRepeatChange}>
              <SelectTrigger aria-label="重复">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="NONE">不重复</SelectItem>
                <SelectItem value="DAILY">每天</SelectItem>
                <SelectItem value="WEEKDAYS">工作日</SelectItem>
                <SelectItem value="WEEKLY">每周</SelectItem>
                <SelectItem value="MONTHLY">每月</SelectItem>
                <SelectItem value="YEARLY">每年</SelectItem>
              </SelectContent>
            </Select>

            {repeat === 'WEEKLY' && (
              <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="重复星期">
                {WEEKDAYS.map((d) => {
                  const on = weekdays.includes(d.value);
                  return (
                    <button
                      key={d.value}
                      type="button"
                      aria-pressed={on}
                      onClick={() => toggleWeekday(d.value)}
                      className={cn(
                        'h-8 w-8 rounded-full border text-xs transition',
                        on ? 'border-primary bg-primary text-primary-foreground' : 'hover:border-primary/40',
                      )}
                    >
                      {d.label}
                    </button>
                  );
                })}
              </div>
            )}

            {repeat === 'MONTHLY' && (
              <label className="flex items-center gap-2 text-xs text-muted-foreground">
                <span>每月几号</span>
                <Input
                  type="number"
                  min={1}
                  max={31}
                  value={dayOfMonth}
                  onChange={(e) => setDayOfMonth(Number(e.target.value))}
                  className="h-8 w-20 text-xs"
                />
              </label>
            )}

            {repeat !== 'NONE' && (
              <div className="flex flex-wrap items-center gap-2 rounded-lg border bg-muted/30 p-2.5">
                <Select value={endType} onValueChange={(v) => setEndType(v as 'never' | 'date' | 'count')}>
                  <SelectTrigger className="h-8 w-36 text-xs" aria-label="重复结束条件">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="never">永不结束</SelectItem>
                    <SelectItem value="date">指定结束日期</SelectItem>
                    <SelectItem value="count">重复次数</SelectItem>
                  </SelectContent>
                </Select>
                {endType === 'date' && (
                  <Input
                    type="date"
                    value={endDate}
                    onChange={(e) => setEndDate(e.target.value)}
                    aria-label="重复结束日期"
                    className="h-8 w-40 text-xs"
                  />
                )}
                {endType === 'count' && (
                  <Input
                    type="number"
                    min={1}
                    max={999}
                    value={endCount}
                    onChange={(e) => setEndCount(Number(e.target.value))}
                    aria-label="重复次数"
                    className="h-8 w-24 text-xs"
                  />
                )}
              </div>
            )}
          </div>

          {/* 优先级 */}
          <div className="grid gap-1.5">
            <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Flag className="h-3.5 w-3.5" />
              优先级
            </span>
            <div className="inline-flex w-fit items-center rounded-lg bg-muted p-0.5" role="group" aria-label="优先级">
              {PRIORITIES.map((p) => (
                <button
                  key={p.value}
                  type="button"
                  aria-pressed={priority === p.value}
                  onClick={() => setPriority(p.value)}
                  className={cn(
                    'rounded-md px-3 py-1 text-xs font-medium transition',
                    priority === p.value ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground',
                  )}
                >
                  {p.label}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-5">
            <label className="flex cursor-pointer items-center gap-2 text-sm">
              <Checkbox checked={priority === 3} onCheckedChange={(v) => setPriority(v ? 3 : priority === 3 ? 0 : priority)} />
              <span className="flex items-center gap-1">
                <Star className="h-3.5 w-3.5 text-amber-500" />
                重要（高优先级）
              </span>
            </label>
            <label className="flex cursor-pointer items-center gap-2 text-sm">
              <Checkbox checked={myDay} onCheckedChange={(v) => setMyDay(!!v)} />
              <span className="flex items-center gap-1">
                <Sun className="h-3.5 w-3.5 text-amber-500" />
                加入我的一天
              </span>
            </label>
          </div>

          {/* 备注 */}
          <div className="grid gap-1.5">
            <span className="text-xs font-medium text-muted-foreground">备注</span>
            <Textarea value={notes} onChange={(e) => setNotes(e.target.value)} rows={3} placeholder="补充说明（可选）" />
          </div>

          {/* 步骤 */}
          <div className="grid gap-1.5">
            <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <ListChecks className="h-3.5 w-3.5" />
              步骤（可选，回车添加）
            </span>
            {steps.length > 0 && (
              <div className="flex flex-col gap-1">
                {steps.map((s, i) => (
                  <div key={`${s}-${i}`} className="flex items-center gap-2 rounded-md bg-muted/40 px-2 py-1.5 text-sm">
                    <span className="flex-1 break-words">{s}</span>
                    <button
                      type="button"
                      title="删除步骤"
                      onClick={() => setSteps((prev) => prev.filter((_, idx) => idx !== i))}
                      className="rounded p-0.5 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}
            <Input
              value={stepInput}
              onChange={(e) => setStepInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                  e.preventDefault();
                  addStepDraft();
                }
              }}
              placeholder="添加步骤，回车添加"
            />
          </div>
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={closeCreateModal}>
            取消
          </Button>
          <Button onClick={() => void handleSubmit()} disabled={busy}>
            <Plus className="h-4 w-4" />
            创建任务
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
