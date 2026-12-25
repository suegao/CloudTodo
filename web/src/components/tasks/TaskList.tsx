import { useMemo } from 'react';
import {
  DndContext,
  PointerSensor,
  closestCenter,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { restrictToVerticalAxis } from '@dnd-kit/modifiers';
import { SortableContext, verticalListSortingStrategy } from '@dnd-kit/sortable';
import {
  CalendarCheck,
  CheckCircle2,
  Folder,
  Hash,
  Inbox,
  Plus,
  Search,
  Sparkles,
  Star,
  Sun,
  Trash2,
  type LucideIcon,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { EmptyState } from '@/components/common/EmptyState';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { TaskItem } from '@/components/tasks/TaskItem';
import { addDaysStr, compareSmart, fmtDue, isImportant, todayStr } from '@/lib/utils';
import {
  attachmentsOfTask,
  stepsOfTask,
  suggestionsOf,
  tasksOfView,
  useAppStore,
} from '@/store/useAppStore';
import type { Task } from '@/types/api';

const EMPTY_TIPS: Record<string, { icon: LucideIcon; title: string; desc: string; action?: 'create' | 'all' | 'clear-search'; actionLabel?: string }> = {
  myday: {
    icon: Sun,
    title: '今天还没有安排任务',
    desc: '添加一个任务，或把建议区的任务加入“我的一天”',
    action: 'create',
    actionLabel: '添加任务',
  },
  important: {
    icon: Star,
    title: '没有重要任务',
    desc: '点击任务右侧的星标，或新建一条高优先级任务',
    action: 'create',
    actionLabel: '新建任务',
  },
  planned: {
    icon: CalendarCheck,
    title: '没有已计划的任务',
    desc: '给任务设置截止日期，就会按逾期、今天、明天、本周和以后分组',
    action: 'create',
    actionLabel: '新建计划',
  },
  completed: {
    icon: CheckCircle2,
    title: '还没有完成的任务',
    desc: '勾选任务后可在这里查看，或重新打开任务',
    action: 'all',
    actionLabel: '查看所有任务',
  },
  trash: {
    icon: Trash2,
    title: '回收站是空的',
    desc: '删除的任务会先进入回收站，可随时恢复',
    action: 'all',
    actionLabel: '返回所有任务',
  },
  all: {
    icon: Inbox,
    title: '还没有任务',
    desc: '从上方快速添加，或打开详细弹窗安排日期、提醒和步骤',
    action: 'create',
    actionLabel: '添加任务',
  },
};

function completedGroupLabel(dateStr: string): string {
  const today = todayStr();
  if (dateStr === today) return '今天完成';
  if (dateStr === addDaysStr(today, -1)) return '昨天完成';
  const d = new Date((dateStr || today) + 'T00:00:00');
  if (Number.isNaN(d.getTime())) return '更早完成';
  return `${d.getMonth() + 1}月${d.getDate()}日完成`;
}

function groupCompleted(tasks: Task[]): Array<[string, Task[]]> {
  const groups = new Map<string, Task[]>();
  tasks.forEach((t) => {
    const key = (t.completedAt || t.updatedAt || '').slice(0, 10) || todayStr();
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key)!.push(t);
  });
  return [...groups.entries()].sort((a, b) => b[0].localeCompare(a[0]));
}

function plannedGroups(tasks: Task[]): Array<{ key: string; label: string; tasks: Task[] }> {
  const today = todayStr();
  const tomorrow = addDaysStr(today, 1);
  const day = new Date(today + 'T00:00:00').getDay();
  const weekEnd = addDaysStr(today, day === 0 ? 0 : 7 - day);
  const groups: Array<{ key: string; label: string; tasks: Task[] }> = [
    { key: 'overdue', label: '逾期', tasks: [] },
    { key: 'today', label: '今天', tasks: [] },
    { key: 'tomorrow', label: '明天', tasks: [] },
    { key: 'week', label: '本周', tasks: [] },
    { key: 'later', label: '以后', tasks: [] },
  ];
  tasks.forEach((t) => {
    if (!t.dueDate) return;
    const key =
      t.dueDate < today
        ? 'overdue'
        : t.dueDate === today
          ? 'today'
          : t.dueDate === tomorrow
            ? 'tomorrow'
            : t.dueDate <= weekEnd
              ? 'week'
              : 'later';
    groups.find((g) => g.key === key)?.tasks.push(t);
  });
  groups.forEach((g) =>
    g.tasks.sort(
      (a, b) =>
        (a.dueDate || '').localeCompare(b.dueDate || '') ||
        (a.dueTime || '99:99').localeCompare(b.dueTime || '99:99') ||
        compareSmart(a, b),
    ),
  );
  return groups.filter((g) => g.tasks.length > 0);
}

export function TaskList() {
  const view = useAppStore((s) => s.view);
  const tasks = useAppStore((s) => s.tasks);
  const lists = useAppStore((s) => s.lists);
  const tags = useAppStore((s) => s.tags);
  const steps = useAppStore((s) => s.steps);
  const attachments = useAppStore((s) => s.attachments);
  const search = useAppStore((s) => s.search);
  const sort = useAppStore((s) => s.sort);
  const selectedTaskId = useAppStore((s) => s.selectedTaskId);
  const batchMode = useAppStore((s) => s.batchMode);
  const selectedIds = useAppStore((s) => s.selectedIds);

  const selectTask = useAppStore((s) => s.selectTask);
  const toggleComplete = useAppStore((s) => s.toggleComplete);
  const toggleStar = useAppStore((s) => s.toggleStar);
  const toggleMyDay = useAppStore((s) => s.toggleMyDay);
  const restoreTask = useAppStore((s) => s.restoreTask);
  const permanentDeleteTask = useAppStore((s) => s.permanentDeleteTask);
  const enterBatchMode = useAppStore((s) => s.enterBatchMode);
  const toggleBatchSelect = useAppStore((s) => s.toggleBatchSelect);
  const reorderTasks = useAppStore((s) => s.reorderTasks);
  const openCreateModal = useAppStore((s) => s.openCreateModal);
  const setView = useAppStore((s) => s.setView);
  const patchSearch = useAppStore((s) => s.patchSearch);

  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
  );

  const viewTasks = useMemo(
    () => tasksOfView({ tasks, view, search, sort }),
    [tasks, view, search, sort],
  );
  const openTasks = viewTasks.filter((t) => !t.completed);
  const doneTasks = viewTasks.filter((t) => t.completed);
  const keyword = view.startsWith('search:') ? search.keyword : '';

  const dndEnabled =
    !batchMode && !['completed', 'trash', 'planned'].includes(view) && view !== 'calendar';

  const suggestions = view === 'myday' ? suggestionsOf(tasks) : [];

  async function handleDragEnd(event: DragEndEvent) {
    const { active, over } = event;
    if (!over || active.id === over.id) return;
    const ids = openTasks.map((t) => t.id);
    const from = ids.indexOf(String(active.id));
    const to = ids.indexOf(String(over.id));
    if (from < 0 || to < 0) return;
    const next = ids.slice();
    next.splice(to, 0, next.splice(from, 1)[0]);
    await reorderTasks(next);
  }

  function openCreateFromEmpty() {
    openCreateModal();
  }

  function renderRow(t: Task, draggable: boolean) {
    return (
      <TaskItem
        key={t.id}
        task={t}
        list={t.listId ? lists.find((l) => l.id === t.listId && !l.deleted) : undefined}
        tags={tags}
        steps={stepsOfTask(steps, t.id)}
        attachments={attachmentsOfTask(attachments, t.id)}
        active={selectedTaskId === t.id}
        batchMode={batchMode}
        batchSelected={selectedIds.includes(t.id)}
        keyword={keyword}
        draggable={draggable}
        onOpen={(id) => selectTask(id)}
        onToggleSelect={(id) => toggleBatchSelect(id)}
        onEnterBatch={(id) => enterBatchMode(id)}
        onToggleComplete={(id) => void toggleComplete(id)}
        onToggleStar={(id) => void toggleStar(id)}
        onRestore={(id) => void restoreTask(id)}
        onPermanentDelete={(id) => {
          void (async () => {
            const ok = await confirmDialog({
              title: '彻底删除任务？',
              description: '彻底删除后将无法恢复，确定吗？',
              danger: true,
              confirmLabel: '彻底删除',
            });
            if (ok) await permanentDeleteTask(id);
          })();
        }}
      />
    );
  }

  const listContent = (items: Task[], draggable: boolean) =>
    draggable ? (
      <DndContext
        sensors={sensors}
        collisionDetection={closestCenter}
        modifiers={[restrictToVerticalAxis]}
        onDragEnd={(e) => void handleDragEnd(e)}
      >
        <SortableContext items={items.map((t) => t.id)} strategy={verticalListSortingStrategy}>
          <div className="flex flex-col gap-1">{items.map((t) => renderRow(t, true))}</div>
        </SortableContext>
      </DndContext>
    ) : (
      <div className="flex flex-col gap-1">{items.map((t) => renderRow(t, false))}</div>
    );

  // 空状态
  if (!viewTasks.length) {
    let tip = EMPTY_TIPS[view];
    if (!tip && view.startsWith('tag:')) {
      tip = { icon: Hash, title: '这个标签还没有任务', desc: '新建任务时选择该标签，或使用 #标签 快速添加', action: 'create', actionLabel: '新建任务' };
    }
    if (!tip && view.startsWith('list:')) {
      tip = { icon: Folder, title: '这个清单还是空的', desc: '新建一条任务，开始整理这个清单', action: 'create', actionLabel: '新建任务' };
    }
    if (!tip && view.startsWith('search:')) {
      tip = { icon: Search, title: '没有找到匹配的任务', desc: '试试更短的关键词，或清除清单、标签、优先级、日期与状态筛选', action: 'clear-search', actionLabel: '清除筛选' };
    }
    if (!tip) tip = EMPTY_TIPS.all;
    return (
      <EmptyState
        icon={tip.icon}
        title={tip.title}
        description={tip.desc}
        action={
          tip.action ? (
            <Button
              variant="outline"
              onClick={() => {
                if (tip.action === 'create') openCreateFromEmpty();
                else if (tip.action === 'all') setView('all');
                else {
                  patchSearch({ keyword: '', listId: '', tagId: '', priority: '', from: '', to: '', completed: '' });
                  setView('myday');
                }
              }}
            >
              {tip.actionLabel}
            </Button>
          ) : undefined
        }
      />
    );
  }

  return (
    <div className="flex flex-col gap-3">
      {/* 我的一天：建议区 */}
      {suggestions.length > 0 && (
        <div className="rounded-xl border border-dashed bg-muted/30 p-3">
          <div className="mb-2 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
            <Sparkles className="h-3.5 w-3.5 text-primary" />
            建议（重要或今天截止的任务）
          </div>
          <div className="flex flex-col gap-0.5">
            {suggestions.slice(0, 5).map((t) => (
              <div
                key={t.id}
                className="flex items-center gap-2 rounded-md px-1.5 py-1.5 text-sm transition hover:bg-background"
              >
                <button
                  type="button"
                  data-task-trigger="true"
                  className="flex min-w-0 flex-1 items-center gap-1.5 text-left"
                  onClick={() => selectTask(t.id)}
                >
                  {isImportant(t) && <Star className="h-3.5 w-3.5 shrink-0 fill-amber-400 text-amber-400" />}
                  <span className="truncate">{t.title}</span>
                  {t.dueDate && (
                    <span className="shrink-0 rounded-full bg-muted px-1.5 py-0.5 text-[11px] text-muted-foreground">
                      {fmtDue(t.dueDate)}
                    </span>
                  )}
                </button>
                <Button
                  variant="ghost"
                  size="sm"
                  className="h-7 shrink-0 gap-1 px-2 text-xs text-primary"
                  onClick={() => void toggleMyDay(t.id)}
                >
                  <Plus className="h-3.5 w-3.5" />
                  加入
                </Button>
              </div>
            ))}
          </div>
        </div>
      )}

      {view === 'completed' ? (
        groupCompleted(doneTasks).map(([date, group]) => (
          <section key={date} className="flex flex-col gap-1">
            <div className="px-1 pb-1 pt-2 text-xs font-medium text-muted-foreground">
              {completedGroupLabel(date)} ({group.length})
            </div>
            {listContent(group, false)}
          </section>
        ))
      ) : (
        <>
          {view === 'planned' ? (
            sort === 'manual' ? (
              <section className="flex flex-col gap-1">
                <div className="px-1 pb-1 text-xs font-medium text-muted-foreground">手动排序 ({openTasks.length})</div>
                {listContent(openTasks, false)}
              </section>
            ) : (
              plannedGroups(openTasks).map((g) => (
                <section key={g.key} className="flex flex-col gap-1">
                  <div className="px-1 pb-1 pt-2 text-xs font-medium text-muted-foreground">
                    {g.label} ({g.tasks.length})
                  </div>
                  {listContent(g.tasks, false)}
                </section>
              ))
            )
          ) : (
            <section className="flex flex-col gap-1">
              {openTasks.length > 0 && listContent(openTasks, dndEnabled)}
            </section>
          )}

          {doneTasks.length > 0 && (
            <section className="mt-2 flex flex-col gap-1">
              {groupCompleted(doneTasks).map(([date, group]) => (
                <div key={date} className="flex flex-col gap-1">
                  <div className="px-1 pb-1 pt-2 text-xs font-medium text-muted-foreground">
                    {completedGroupLabel(date)} ({group.length})
                  </div>
                  {listContent(group, false)}
                </div>
              ))}
            </section>
          )}
        </>
      )}

      {/* 底部拖拽提示 */}
      {dndEnabled && openTasks.length > 1 && (
        <div className="px-1 pb-2 text-[11px] text-muted-foreground/70">
          提示：拖拽任务左侧手柄可手动排序（自动切换为「手动」排序）
        </div>
      )}
    </div>
  );
}
