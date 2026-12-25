import { useEffect, useMemo, useRef, useState, type CSSProperties, type PointerEvent as ReactPointerEvent, type ReactNode } from 'react';
import {
  DndContext,
  PointerSensor,
  pointerWithin,
  useDraggable,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { ChevronLeft, ChevronRight, Plus, Star } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { cn, addDaysStr, compareSmart, dateStrOf, dueClass, isImportant, safeColor, todayStr, toHHmm, toMin } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';
import type { Task } from '@/types/api';

type CalView = 'month' | 'week' | 'day' | 'agenda';

const WEEK_ROW_H = 44;
const WEEKDAY_NAMES = ['一', '二', '三', '四', '五', '六', '日'];
const WEEKDAY_FULL = ['日', '一', '二', '三', '四', '五', '六'];

// 模块级缓存：切换视图/功能后回到日历仍保留锚点日期与视图
let calAnchorCache: string | null = null;
let calViewCache: CalView = 'month';
// 拖拽刚结束时抑制随后的 click（避免放置后误触发新建/打开详情）
let lastCalendarDragEndAt = 0;

function addMonths(anchor: string, delta: number): string {
  const [y, m] = anchor.split('-').map(Number);
  let nm = m + delta;
  let ny = y;
  if (nm < 1) {
    nm = 12;
    ny -= 1;
  } else if (nm > 12) {
    nm = 1;
    ny += 1;
  }
  return `${ny}-${String(nm).padStart(2, '0')}-01`;
}

function monthKey(anchor: string): string {
  return anchor.slice(0, 7);
}

function weekStartOf(anchor: string): string {
  const d = new Date(anchor + 'T00:00:00');
  d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
  return dateStrOf(d);
}

function fmtWeekRange(a: string, b: string): string {
  const [ay, am, ad] = a.split('-').map(Number);
  const [by, bm, bd] = b.split('-').map(Number);
  if (ay === by && am === bm) return `${ay}年${am}月${ad}日 – ${bd}日`;
  if (ay === by) return `${ay}年${am}月${ad}日 – ${bm}月${bd}日`;
  return `${ay}年${am}月${ad}日 – ${by}年${bm}月${bd}日`;
}

interface PlacedTask {
  t: Task;
  lane: number;
  start: number;
  end: number;
}

function timedLayout(tasks: Task[]): { placed: PlacedTask[]; laneCount: number } {
  const startMin = (t: Task) => toMin(t.dueTime);
  const endMin = (t: Task) => (t.dueEndTime && toMin(t.dueEndTime) > startMin(t) ? toMin(t.dueEndTime) : startMin(t) + 60);
  const sorted = [...tasks].sort((a, b) => startMin(a) - startMin(b) || endMin(b) - endMin(a));
  const laneEnds: number[] = [];
  const placed = sorted.map((t) => {
    let lane = laneEnds.findIndex((end) => end <= startMin(t));
    if (lane === -1) {
      lane = laneEnds.length;
      laneEnds.push(0);
    }
    laneEnds[lane] = endMin(t);
    return { t, lane, start: startMin(t), end: endMin(t) };
  });
  return { placed, laneCount: Math.max(1, laneEnds.length) };
}

function byStartTime(arr: Task[]): Task[] {
  return [...arr].sort(
    (a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') || compareSmart(a, b),
  );
}

/* ---------------- 可拖拽日历任务 Chip ---------------- */

function DraggableChip({
  task,
  listColor,
  compact,
  timeLabel,
  onOpen,
  className,
  style,
}: {
  task: Task;
  listColor: string;
  compact?: boolean;
  timeLabel?: string;
  onOpen: (id: string) => void;
  className?: string;
  style?: CSSProperties;
}) {
  const { attributes, listeners, setNodeRef, isDragging } = useDraggable({
    id: 'task:' + task.id,
    data: { taskId: task.id },
  });
  const downPos = useRef<{ x: number; y: number } | null>(null);
  return (
    <div
      ref={setNodeRef}
      {...attributes}
      {...listeners}
      data-task-trigger="true"
      onPointerDownCapture={(e) => {
        downPos.current = { x: e.clientX, y: e.clientY };
      }}
      onClick={(e) => {
        e.stopPropagation();
        const d = downPos.current;
        // 拖拽位移后的 click 不视为点击查看（dnd-kit 在 drop 后可能仍触发 click）
        if (Date.now() - lastCalendarDragEndAt < 250) return;
        if (d && Math.hypot(e.clientX - d.x, e.clientY - d.y) > 6) return;
        onOpen(task.id);
      }}
      title={task.title}
      style={{ ...style, opacity: isDragging ? 0.4 : undefined }}
      className={cn(
        'cursor-pointer touch-none select-none rounded-md border border-border/60 bg-background/95 px-1.5 py-1 text-left shadow-sm transition hover:border-primary/40 hover:shadow',
        task.completed && 'opacity-60 line-through',
        className,
      )}
    >
      <span className="flex items-center gap-1 overflow-hidden">
        <span className="h-1.5 w-1.5 shrink-0 rounded-full" style={{ background: listColor }} />
        {timeLabel && <span className="shrink-0 text-[10px] tabular-nums text-muted-foreground">{timeLabel}</span>}
        {isImportant(task) && <Star className="h-2.5 w-2.5 shrink-0 fill-amber-400 text-amber-400" />}
        <span className={cn('truncate font-medium', compact ? 'text-[11px]' : 'text-xs')}>{task.title}</span>
      </span>
    </div>
  );
}

/* ---------------- 可放置容器 ---------------- */

function DropCell({
  id,
  onOpenCreate,
  className,
  children,
  title,
}: {
  id: string;
  onOpenCreate?: () => void;
  className?: string;
  children?: ReactNode;
  title?: string;
}) {
  const { setNodeRef, isOver } = useDroppable({ id });
  return (
    <div
      ref={setNodeRef}
      title={title}
      onClick={(e) => {
        if ((e.target as HTMLElement).closest('[data-cal-chip]')) return;
        if (Date.now() - lastCalendarDragEndAt < 250) return;
        onOpenCreate?.();
      }}
      className={cn(className, isOver && 'ring-2 ring-primary/50 ring-inset bg-primary/8')}
    >
      {children}
    </div>
  );
}

/* ---------------- 主组件 ---------------- */

export function CalendarView() {
  const tasks = useAppStore((s) => s.tasks);
  const lists = useAppStore((s) => s.lists);
  const searchCompleted = useAppStore((s) => s.search.completed);
  const selectTask = useAppStore((s) => s.selectTask);
  const openCreateModal = useAppStore((s) => s.openCreateModal);
  const saveTaskField = useAppStore((s) => s.saveTaskField);

  const [anchor, setAnchor] = useState<string>(() => calAnchorCache || todayStr());
  const [view, setView] = useState<CalView>(calViewCache);
  const [weekSel, setWeekSel] = useState<{ date: string; anchor: number; cur: number } | null>(null);

  useEffect(() => {
    calAnchorCache = anchor;
  }, [anchor]);
  useEffect(() => {
    calViewCache = view;
  }, [view]);

  // 周视图拖选：pointermove 更新当前小时，pointerup 打开创建弹窗（与旧版交互一致）
  useEffect(() => {
    if (!weekSel) return;
    const date = weekSel.date;
    const onMove = (e: PointerEvent) => {
      const col = document.querySelector(`[data-week-column="${date}"]`) as HTMLElement | null;
      if (!col) return;
      const rect = col.getBoundingClientRect();
      const hour = Math.max(0, Math.min(23, Math.floor((e.clientY - rect.top) / WEEK_ROW_H)));
      setWeekSel((prev) => (prev ? { ...prev, cur: hour } : prev));
    };
    const onUp = () => {
      const sel = weekSel;
      setWeekSel(null);
      const from = Math.min(sel.anchor, sel.cur);
      const to = Math.max(sel.anchor, sel.cur);
      const start = `${String(from).padStart(2, '0')}:00`;
      const end = to >= 23 ? '23:59' : `${String(to + 1).padStart(2, '0')}:00`;
      openCreateModal({ dueDate: sel.date, dueTime: start, dueEndTime: end });
    };
    document.addEventListener('pointermove', onMove);
    document.addEventListener('pointerup', onUp);
    return () => {
      document.removeEventListener('pointermove', onMove);
      document.removeEventListener('pointerup', onUp);
    };
  }, [weekSel, openCreateModal]);

  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }));

  const listColorOf = (task: Task) => {
    const list = task.listId ? lists.find((l) => l.id === task.listId) : undefined;
    return safeColor(list?.color);
  };

  // 日历任务：有截止日期且未删除；按完成状态下拉筛选（默认包含已完成）
  const calendarTasks = useMemo(() => {
    const base = tasks.filter((t) => !t.deleted && !t.purged && t.dueDate);
    if (searchCompleted) {
      const want = searchCompleted === 'true';
      return base.filter((t) => !!t.completed === want);
    }
    return base;
  }, [tasks, searchCompleted]);

  const today = todayStr();
  const weekStart = weekStartOf(anchor);
  const weekDays = Array.from({ length: 7 }, (_, i) => addDaysStr(weekStart, i));

  const subtitleCount = useMemo(() => {
    if (view === 'week') return calendarTasks.filter((t) => t.dueDate! >= weekStart && t.dueDate! <= weekDays[6]).length;
    if (view === 'day') return calendarTasks.filter((t) => t.dueDate === anchor).length;
    if (view === 'agenda') return calendarTasks.filter((t) => t.dueDate! >= anchor && t.dueDate! <= addDaysStr(anchor, 29)).length;
    return calendarTasks.filter((t) => (t.dueDate || '').startsWith(monthKey(anchor))).length;
  }, [view, calendarTasks, anchor, weekStart, weekDays]);

  async function handleCalendarDrop(taskId: string, dateStr: string, timeMode: string | null | undefined) {
    const t = tasks.find((x) => x.id === taskId);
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
      } else {
        newEnd = null;
      }
    }
    if (t.dueDate === dateStr && (t.dueTime || null) === newStart && (t.dueEndTime || null) === newEnd) return;
    const ok = await saveTaskField(t.id, { dueDate: dateStr, dueTime: newStart, dueEndTime: newEnd });
    if (ok) {
      const timeText = newStart ? ' ' + newStart + (newEnd ? '–' + newEnd : '') : '（全天）';
      toast.success(`已改期至 ${dateStr}${timeText}`);
    }
  }

  function handleDragEnd(event: DragEndEvent) {
    // 直接从事件读取拖拽源，避免闭包状态滞后
    const activeId = String(event.active.id);
    const taskId = activeId.startsWith('task:') ? activeId.slice(5) : null;
    lastCalendarDragEndAt = Date.now();
    const overId = event.over ? String(event.over.id) : null;
    if (!taskId || !overId) return;
    // 目标 id 约定：cell:<date> / allday:<date> / slot:<date>@<HH>:00
    if (overId.startsWith('cell:')) void handleCalendarDrop(taskId, overId.slice(5), undefined);
    else if (overId.startsWith('allday:')) void handleCalendarDrop(taskId, overId.slice(7), null);
    else if (overId.startsWith('slot:')) {
      const [date, time] = overId.slice(5).split('@');
      void handleCalendarDrop(taskId, date, time || null);
    }
  }

  const hints: Record<CalView, string> = {
    month: '点击空白格新建，拖拽任务可改期',
    week: '点击或拖选时段新建，拖拽任务可改期/改时间',
    day: '点击小时段新建，拖拽任务可改期/改时间',
    agenda: '展示未来 30 天议程，点击任务查看详情',
  };

  function shift(direction: -1 | 1) {
    if (view === 'week') setAnchor(addDaysStr(anchor, 7 * direction));
    else if (view === 'day') setAnchor(addDaysStr(anchor, direction));
    else if (view === 'agenda') setAnchor(addDaysStr(anchor, 30 * direction));
    else setAnchor(addMonths(anchor, direction));
  }

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={pointerWithin}
      onDragEnd={handleDragEnd}
    >
      {/* 工具栏 */}
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="text-base font-semibold">
          {view === 'month' && `${anchor.slice(0, 4)}年${Number(anchor.slice(5, 7))}月`}
          {view === 'week' && fmtWeekRange(weekStart, weekDays[6])}
          {view === 'day' &&
            (() => {
              const d = new Date(anchor + 'T00:00:00');
              return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 · 周${WEEKDAY_FULL[d.getDay()]}`;
            })()}
          {view === 'agenda' && fmtWeekRange(anchor, addDaysStr(anchor, 29))}
        </div>
        <div className="flex flex-wrap items-center gap-1.5">
          <div className="inline-flex items-center rounded-lg bg-muted p-0.5" role="group" aria-label="日历视图切换">
            {(
              [
                ['month', '月'],
                ['week', '周'],
                ['day', '日'],
                ['agenda', '议程'],
              ] as Array<[CalView, string]>
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                aria-pressed={view === key}
                onClick={() => {
                  setView(key);
                  if (key === 'week' && monthKey(anchor) === today.slice(0, 7)) setAnchor(todayStr());
                }}
                className={cn(
                  'rounded-md px-2.5 py-1 text-xs font-medium transition',
                  view === key ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground',
                )}
              >
                {label}
              </button>
            ))}
          </div>
          <Button variant="ghost" size="icon-sm" title={view === 'month' ? '上一个月' : '上一页'} onClick={() => shift(-1)} aria-label="上一页">
            <ChevronLeft className="h-4 w-4" />
          </Button>
          <Button variant="ghost" size="sm" className="h-8 px-2 text-xs" onClick={() => setAnchor(todayStr())}>
            今天
          </Button>
          <Button variant="ghost" size="icon-sm" title={view === 'month' ? '下一个月' : '下一页'} onClick={() => shift(1)} aria-label="下一页">
            <ChevronRight className="h-4 w-4" />
          </Button>
        </div>
      </div>
      <div className="mb-3 text-xs text-muted-foreground">
        {subtitleCount} 个任务 · {hints[view]}
      </div>

      {/* 月视图 */}
      {view === 'month' && (
        <div className="overflow-hidden rounded-xl border">
          <div className="grid grid-cols-7 border-b bg-muted/40">
            {WEEKDAY_NAMES.map((w) => (
              <div key={w} className="px-2 py-1.5 text-center text-[11px] font-medium text-muted-foreground">
                周{w}
              </div>
            ))}
          </div>
          <MonthGrid
            anchor={anchor}
            today={today}
            tasks={calendarTasks}
            listColorOf={listColorOf}
            onOpen={(id) => selectTask(id)}
            onCreate={(date) => openCreateModal({ dueDate: date })}
          />
        </div>
      )}

      {/* 周视图 */}
      {view === 'week' && (
        <div className="overflow-x-auto rounded-xl border">
          <div className="min-w-[760px]">
            <div className="flex border-b bg-muted/40">
              <div className="w-14 shrink-0" />
              {weekDays.map((d, i) => (
                <div
                  key={d}
                  className={cn(
                    'flex flex-1 items-center justify-center gap-1.5 border-l px-1 py-1.5 text-xs',
                    d === today && 'bg-primary/8 font-semibold text-primary',
                  )}
                >
                  周{WEEKDAY_NAMES[i]}
                  <span className="tabular-nums">{Number(d.slice(8))}</span>
                  {d === today && (
                    <span className="rounded-full bg-primary px-1.5 py-0.5 text-[10px] text-primary-foreground">今天</span>
                  )}
                </div>
              ))}
            </div>
            <div className="flex border-b">
              <div className="flex w-14 shrink-0 items-center justify-center text-[11px] text-muted-foreground">全天</div>
              {weekDays.map((d) => (
                <DropCell
                  key={d}
                  id={'allday:' + d}
                  title="点击新建全天任务，拖入任务改为全天"
                  onOpenCreate={() => openCreateModal({ dueDate: d, dueTime: null, dueEndTime: null })}
                  className="min-h-[46px] flex-1 border-l p-1"
                >
                  <div className="flex flex-col gap-1" data-cal-chip>
                    {byStartTime(calendarTasks.filter((t) => t.dueDate === d && !t.dueTime)).map((t) => (
                      <div key={t.id} data-cal-chip>
                        <DraggableChip task={t} listColor={listColorOf(t)} compact onOpen={(id) => selectTask(id)} />
                      </div>
                    ))}
                  </div>
                </DropCell>
              ))}
            </div>
            <div className="flex">
              <div className="w-14 shrink-0">
                {Array.from({ length: 24 }, (_, h) => (
                  <div
                    key={h}
                    className="flex h-[44px] items-start justify-end border-b pr-1.5 pt-0.5 text-[10px] tabular-nums text-muted-foreground"
                  >
                    {String(h).padStart(2, '0')}:00
                  </div>
                ))}
              </div>
              {weekDays.map((d) => (
                <WeekColumn
                  key={d}
                  date={d}
                  today={today}
                  tasks={calendarTasks.filter((t) => t.dueDate === d && t.dueTime)}
                  listColorOf={listColorOf}
                  onOpen={(id) => selectTask(id)}
                  onSelectStart={(hour) => setWeekSel({ date: d, anchor: hour, cur: hour })}
                  selection={weekSel && weekSel.date === d ? weekSel : null}
                />
              ))}
            </div>
          </div>
        </div>
      )}

      {/* 日视图 */}
      {view === 'day' && (
        <DayView
          date={anchor}
          today={today}
          tasks={calendarTasks.filter((t) => t.dueDate === anchor)}
          listColorOf={listColorOf}
          onOpen={(id) => selectTask(id)}
          onCreate={(date, time, endTime) => openCreateModal({ dueDate: date, dueTime: time, dueEndTime: endTime })}
        />
      )}

      {/* 议程视图 */}
      {view === 'agenda' && (
        <AgendaView
          start={anchor}
          today={today}
          tasks={calendarTasks.filter((t) => t.dueDate! >= anchor && t.dueDate! <= addDaysStr(anchor, 29))}
          listColorOf={listColorOf}
          onOpen={(id) => selectTask(id)}
          onCreate={(date) => openCreateModal({ dueDate: date })}
        />
      )}
    </DndContext>
  );
}

/** 周视图单列：24 个可选/可投放时段 + 定时任务块 + 当前时间线 */
function WeekColumn({
  date,
  today,
  tasks,
  listColorOf,
  onOpen,
  onSelectStart,
  selection,
}: {
  date: string;
  today: string;
  tasks: Task[];
  listColorOf: (t: Task) => string;
  onOpen: (id: string) => void;
  onSelectStart: (hour: number) => void;
  selection: { date: string; anchor: number; cur: number } | null;
}) {
  const { placed, laneCount } = timedLayout(tasks);
  const selFrom = selection ? Math.min(selection.anchor, selection.cur) : -1;
  const selTo = selection ? Math.max(selection.anchor, selection.cur) : -1;
  const now = new Date();
  return (
    <div data-week-column={date} className={cn('relative h-[1056px] flex-1 border-l', date === today && 'bg-primary/[0.025]')}>
      {Array.from({ length: 24 }, (_, h) => (
        <WeekSlot
          key={h}
          id={`slot:${date}@${String(h).padStart(2, '0')}:00`}
          active={h >= selFrom && h <= selTo}
          onPointerDown={(e) => {
            if (e.button !== 0) return;
            if ((e.target as HTMLElement).closest('[data-cal-chip]')) return;
            e.preventDefault();
            onSelectStart(h);
          }}
        />
      ))}
      {placed.map(({ t, lane, start, end }) => {
        const top = Math.round((start / 60) * WEEK_ROW_H);
        const height = Math.max(Math.round(((end - start) / 60) * WEEK_ROW_H) - 2, 24);
        return (
          <div
            key={t.id}
            className="absolute z-10"
            style={{
              top,
              left: `calc(${(lane * 100) / laneCount}% + 2px)`,
              width: `calc(${100 / laneCount}% - 4px)`,
              height,
            }}
            data-cal-chip
          >
            <DraggableChip
              task={t}
              listColor={listColorOf(t)}
              compact
              timeLabel={`${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}`}
              onOpen={onOpen}
              className="h-full overflow-hidden border-l-[3px]"
              style={{ borderLeftColor: listColorOf(t) }}
            />
          </div>
        );
      })}
      {date === today && (
        <div
          className="pointer-events-none absolute left-0 right-0 z-20 flex items-center"
          style={{ top: Math.round(((now.getHours() * 60 + now.getMinutes()) / 60) * WEEK_ROW_H) }}
        >
          <span className="h-2 w-2 rounded-full bg-red-500" />
          <span className="h-px flex-1 bg-red-500/70" />
        </div>
      )}
    </div>
  );
}

function WeekSlot({
  id,
  active,
  onPointerDown,
}: {
  id: string;
  active: boolean;
  onPointerDown: (e: ReactPointerEvent<HTMLDivElement>) => void;
}) {
  const { setNodeRef, isOver } = useDroppable({ id });
  return (
    <div
      ref={setNodeRef}
      onPointerDown={onPointerDown}
      title="按住拖选连续时段新建任务，拖入任务可改期"
      className={cn(
        'h-[44px] w-full border-b transition-colors',
        active && 'bg-primary/15',
        isOver && 'bg-primary/20',
      )}
    />
  );
}

/* ---------------- 月视图网格 ---------------- */

function MonthGrid({
  anchor,
  today,
  tasks,
  listColorOf,
  onOpen,
  onCreate,
}: {
  anchor: string;
  today: string;
  tasks: Task[];
  listColorOf: (t: Task) => string;
  onOpen: (id: string) => void;
  onCreate: (date: string) => void;
}) {
  const mk = monthKey(anchor);
  const byDate = new Map<string, Task[]>();
  tasks
    .filter((t) => (t.dueDate || '').startsWith(mk))
    .forEach((t) => {
      if (!byDate.has(t.dueDate!)) byDate.set(t.dueDate!, []);
      byDate.get(t.dueDate!)!.push(t);
    });
  byDate.forEach((arr) =>
    arr.sort((a, b) => (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') || compareSmart(a, b)),
  );

  const [y, m] = mk.split('-').map(Number);
  const first = new Date(y, m - 1, 1);
  const startOffset = (first.getDay() + 6) % 7;
  const gridStart = new Date(y, m - 1, 1 - startOffset);
  const cells = Array.from({ length: 42 }, (_, i) => {
    const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
    return dateStrOf(d);
  });

  return (
    <div className="grid grid-cols-7">
      {cells.map((dateStr) => {
        const inMonth = dateStr.startsWith(mk);
        const isToday = dateStr === today;
        const dayTasks = byDate.get(dateStr) || [];
        const weekend = [5, 6].includes((new Date(dateStr + 'T00:00:00').getDay() + 6) % 7);
        return (
          <DropCell
            key={dateStr}
            id={'cell:' + dateStr}
            onOpenCreate={() => onCreate(dateStr)}
            title="点击新建该日任务，拖入任务可改期"
            className={cn(
              'min-h-[116px] border-b border-r p-1.5 transition-colors [&:nth-child(7n)]:border-r-0',
              !inMonth && 'bg-muted/30 text-muted-foreground',
              isToday && 'bg-primary/[0.04]',
            )}
          >
            <div className="mb-1 flex items-center justify-between">
              <span
                className={cn(
                  'flex h-6 min-w-6 items-center justify-center rounded-full px-1 text-xs tabular-nums',
                  isToday ? 'bg-primary font-semibold text-primary-foreground' : weekend && inMonth ? 'text-muted-foreground' : '',
                  !inMonth && 'opacity-60',
                )}
              >
                {Number(dateStr.slice(8))}
              </span>
              {isToday && <span className="text-[10px] font-medium text-primary">今天</span>}
            </div>
            <div className="flex flex-col gap-1" data-cal-chip>
              {dayTasks.slice(0, 4).map((t) => (
                <div key={t.id} data-cal-chip>
                  <DraggableChip
                    task={t}
                    listColor={listColorOf(t)}
                    compact
                    timeLabel={t.dueTime ? `${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}` : undefined}
                    onOpen={onOpen}
                    className={cn(
                      'border-0 bg-muted/60 py-0.5 shadow-none',
                      dueClass(t.dueDate) === 'overdue' && 'bg-destructive/10',
                      dueClass(t.dueDate) === 'today' && 'bg-primary/10',
                    )}
                  />
                </div>
              ))}
              {dayTasks.length > 4 && (
                <span className="px-1 text-[10px] text-muted-foreground">+{dayTasks.length - 4} 更多</span>
              )}
            </div>
          </DropCell>
        );
      })}
    </div>
  );
}

/* ---------------- 日视图 ---------------- */

function DayView({
  date,
  today,
  tasks,
  listColorOf,
  onOpen,
  onCreate,
}: {
  date: string;
  today: string;
  tasks: Task[];
  listColorOf: (t: Task) => string;
  onOpen: (id: string) => void;
  onCreate: (date: string, time: string | null, endTime: string | null) => void;
}) {
  const allDay = tasks.filter((t) => !t.dueTime);
  const timed = tasks.filter((t) => t.dueTime);
  const { placed, laneCount } = timedLayout(timed);

  return (
    <div className="overflow-hidden rounded-xl border">
      <div className="grid grid-cols-[64px_1fr] border-b">
        <div className="flex items-center justify-center border-r bg-muted/30 text-[11px] text-muted-foreground">全天</div>
        <DropCell
          id={'allday:' + date}
          onOpenCreate={() => onCreate(date, null, null)}
          title="点击新建全天任务"
          className="min-h-[48px] p-2"
        >
          <div className="flex flex-wrap gap-1.5" data-cal-chip>
            {byStartTime(allDay).length === 0 ? (
              <span className="text-xs text-muted-foreground/70">无全天任务</span>
            ) : (
              byStartTime(allDay).map((t) => (
                <div key={t.id} data-cal-chip className="min-w-[140px]">
                  <DraggableChip task={t} listColor={listColorOf(t)} compact onOpen={onOpen} />
                </div>
              ))
            )}
          </div>
        </DropCell>
      </div>
      <div className="relative grid grid-cols-[64px_1fr]">
        <div className="border-r bg-muted/20">
          {Array.from({ length: 24 }, (_, h) => (
            <div key={h} className="flex h-[44px] items-start justify-end pr-2 pt-0.5 text-[10px] tabular-nums text-muted-foreground">
              {String(h).padStart(2, '0')}:00
            </div>
          ))}
        </div>
        <div className="relative h-[1056px]">
          {Array.from({ length: 24 }, (_, h) => {
            const start = `${String(h).padStart(2, '0')}:00`;
            const end = h === 23 ? '23:59' : `${String(h + 1).padStart(2, '0')}:00`;
            return (
              <div key={h} className="relative z-0 h-[44px] border-b">
                <DaySlot id={`slot:${date}@${start}`} onClick={() => onCreate(date, start, end)} />
              </div>
            );
          })}
          <div className="pointer-events-none absolute inset-0 z-10">
            {placed.map(({ t, lane, start, end }) => {
              const top = Math.round((start / 60) * WEEK_ROW_H);
              const height = Math.max(Math.round(((end - start) / 60) * WEEK_ROW_H) - 2, 24);
              return (
                <div
                  key={t.id}
                  className="pointer-events-auto absolute"
                  style={{
                    top,
                    left: `calc(${(lane * 100) / laneCount}% + 2px)`,
                    width: `calc(${100 / laneCount}% - 5px)`,
                    height,
                  }}
                  data-cal-chip
                >
                  <DraggableChip
                    task={t}
                    listColor={listColorOf(t)}
                    timeLabel={`${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}`}
                    onOpen={onOpen}
                    className="h-full overflow-hidden border-l-[3px]"
                    style={{ borderLeftColor: listColorOf(t) }}
                  />
                </div>
              );
            })}
          </div>
          {date === today && (
            <div
              className="pointer-events-none absolute left-0 right-0 z-20 flex items-center"
              style={{ top: Math.round(((new Date().getHours() * 60 + new Date().getMinutes()) / 60) * WEEK_ROW_H) }}
            >
              <span className="-ml-1 h-2 w-2 rounded-full bg-red-500" />
              <span className="h-px flex-1 bg-red-500/70" />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function DaySlot({ id, onClick }: { id: string; onClick: () => void }) {
  const { setNodeRef, isOver } = useDroppable({ id });
  return (
    <div
      ref={setNodeRef}
      onClick={onClick}
      title="点击新建该时段任务，拖入任务可改期"
      className={cn('absolute inset-0 transition-colors hover:bg-muted/40', isOver && 'bg-primary/15')}
    />
  );
}

/* ---------------- 议程视图 ---------------- */

function AgendaView({
  start,
  today,
  tasks,
  listColorOf,
  onOpen,
  onCreate,
}: {
  start: string;
  today: string;
  tasks: Task[];
  listColorOf: (t: Task) => string;
  onOpen: (id: string) => void;
  onCreate: (date: string) => void;
}) {
  const byDate = new Map<string, Task[]>();
  tasks.forEach((t) => {
    if (!byDate.has(t.dueDate!)) byDate.set(t.dueDate!, []);
    byDate.get(t.dueDate!)!.push(t);
  });
  byDate.forEach((arr) => byStartTime(arr));

  if (!tasks.length) {
    return (
      <div className="flex flex-col items-center gap-2 rounded-xl border border-dashed px-6 py-16 text-center">
        <div className="text-sm font-medium">这段时间还没有议程</div>
        <div className="text-xs text-muted-foreground">切换日期查看，或为任务设置截止日期</div>
        <Button variant="outline" size="sm" className="mt-1" onClick={() => onCreate(start)}>
          <Plus className="h-3.5 w-3.5" />
          新建任务
        </Button>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      {[...byDate.entries()]
        .sort((a, b) => a[0].localeCompare(b[0]))
        .map(([date, list]) => {
          const d = new Date(date + 'T00:00:00');
          const isToday = date === today;
          const label = isToday
            ? '今天'
            : date === addDaysStr(today, 1)
              ? '明天'
              : ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()];
          return (
            <section key={date} className="grid grid-cols-[64px_1fr] gap-3 rounded-xl border p-3">
              <div
                className={cn(
                  'flex flex-col items-center justify-center rounded-lg py-2 text-center',
                  isToday ? 'bg-primary text-primary-foreground' : 'bg-muted/50',
                )}
              >
                <strong className="text-sm tabular-nums">
                  {d.getMonth() + 1}/{d.getDate()}
                </strong>
                <span className="text-[11px] opacity-80">{label}</span>
              </div>
              <div className="flex flex-col gap-1">
                {list.map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    data-task-trigger="true"
                    onClick={() => onOpen(t.id)}
                    className={cn(
                      'flex items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm transition hover:bg-accent',
                      t.completed && 'opacity-60 line-through',
                    )}
                  >
                    <span className="h-2 w-2 shrink-0 rounded-full" style={{ background: listColorOf(t) }} />
                    <span className="w-20 shrink-0 text-xs tabular-nums text-muted-foreground">
                      {t.dueTime || '全天'}
                      {t.dueEndTime ? '–' + t.dueEndTime : ''}
                    </span>
                    <span className="flex min-w-0 flex-1 items-center gap-1">
                      {isImportant(t) && <Star className="h-3 w-3 shrink-0 fill-amber-400 text-amber-400" />}
                      <span className="truncate">{t.title}</span>
                    </span>
                  </button>
                ))}
                <button
                  type="button"
                  onClick={() => onCreate(date)}
                  className="mt-0.5 inline-flex items-center gap-1 self-start rounded-md px-2 py-1 text-xs text-primary transition hover:bg-primary/10"
                >
                  <Plus className="h-3.5 w-3.5" />
                  添加当日任务
                </button>
              </div>
            </section>
          );
        })}
    </div>
  );
}
