import { useSortable } from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import { useRef, type ReactNode } from 'react';
import {
  Bell,
  Calendar,
  CheckSquare,
  Flag,
  GripVertical,
  Hash,
  ListChecks,
  Paperclip,
  Repeat,
  RotateCcw,
  Star,
  Sun,
  Trash2,
} from 'lucide-react';
import type { Attachment, Step, Tag, Task, TodoList } from '@/types/api';
import { cn, dueClass, effectiveRepeatType, fmtDue, fmtReminder, isImportant, priorityOf, PRIORITY_LABELS, priorityName, repeatDescription, safeColor, todayStr } from '@/lib/utils';

/** 搜索关键字高亮（大小写不敏感） */
export function Highlight({ text, keyword }: { text?: string | null; keyword?: string }) {
  const raw = text == null ? '' : String(text);
  const kw = (keyword || '').trim();
  if (!kw) return <>{raw}</>;
  const escaped = kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const parts = raw.split(new RegExp(`(${escaped})`, 'gi'));
  return (
    <>
      {parts.map((part, i) =>
        i % 2 ? (
          <mark key={i} className="rounded-sm bg-amber-300/40 px-0.5 text-inherit dark:bg-amber-400/30">
            {part}
          </mark>
        ) : (
          <span key={i}>{part}</span>
        ),
      )}
    </>
  );
}

function Chip({ className, children, title }: { className?: string; children: ReactNode; title?: string }) {
  return (
    <span
      title={title}
      className={cn(
        'inline-flex items-center gap-1 rounded-full border border-border/60 bg-muted/60 px-1.5 py-0.5 text-[11px] leading-none text-muted-foreground',
        className,
      )}
    >
      {children}
    </span>
  );
}

export interface TaskRowProps {
  task: Task;
  list?: TodoList;
  tags: Tag[];
  steps: Step[];
  attachments: Attachment[];
  active: boolean;
  batchMode: boolean;
  batchSelected: boolean;
  keyword?: string;
  draggable?: boolean;
  onOpen: (id: string) => void;
  onToggleSelect: (id: string) => void;
  onEnterBatch: (id?: string) => void;
  onToggleComplete: (id: string) => void;
  onToggleStar: (id: string) => void;
  onRestore?: (id: string) => void;
  onPermanentDelete?: (id: string) => void;
}

export function TaskItem({
  task: t,
  list,
  tags,
  steps,
  attachments,
  active,
  batchMode,
  batchSelected,
  keyword,
  draggable,
  onOpen,
  onToggleSelect,
  onEnterBatch,
  onToggleComplete,
  onToggleStar,
  onRestore,
  onPermanentDelete,
}: TaskRowProps) {
  const sortable = useSortable({ id: t.id, disabled: !draggable });
  const { attributes, listeners, setNodeRef, transform, transition, isDragging } = sortable;
  // 长按（550ms）进入批量模式（与旧版一致，触屏设备也可用）
  const longPressTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const longPressFired = useRef(false);
  const clearLongPress = () => {
    if (longPressTimer.current) {
      clearTimeout(longPressTimer.current);
      longPressTimer.current = null;
    }
  };
  const today = todayStr();
  const doneSteps = steps.filter((s) => s.completed).length;
  const p = priorityOf(t);
  const myDay = !!(t.myDayDate && t.myDayDate <= today);
  const dueCls = dueClass(t.dueDate);
  const repeatLabel = repeatDescription(t);
  const tagObjs = (t.tagIds || []).map((id) => tags.find((g) => g.id === id && !g.deleted)).filter((g): g is Tag => !!g);

  const style = draggable
    ? {
        transform: CSS.Transform.toString(transform),
        transition,
        opacity: isDragging ? 0.5 : undefined,
        zIndex: isDragging ? 20 : undefined,
      }
    : undefined;

  return (
    <div
      ref={draggable ? setNodeRef : undefined}
      style={style}
      data-id={t.id}
      data-task-trigger="true"
      onClick={(e) => {
        e.stopPropagation();
        if (longPressFired.current) {
          longPressFired.current = false;
          return;
        }
        if (batchMode) onToggleSelect(t.id);
        else onOpen(t.id);
      }}
      onPointerDown={(e) => {
        if (batchMode || e.button !== 0 || t.deleted) return;
        if ((e.target as HTMLElement).closest('button, a, input, select, textarea')) return;
        clearLongPress();
        longPressTimer.current = setTimeout(() => {
          longPressFired.current = true;
          onEnterBatch(t.id);
          if (typeof navigator !== 'undefined' && navigator.vibrate) navigator.vibrate(20);
          setTimeout(() => {
            longPressFired.current = false;
          }, 800);
        }, 550);
      }}
      onPointerUp={clearLongPress}
      onPointerLeave={clearLongPress}
      onPointerCancel={clearLongPress}
      className={cn(
        'group relative flex items-start gap-2.5 rounded-lg border border-transparent bg-card px-2.5 py-2 transition-colors',
        'hover:border-border hover:bg-accent/40',
        active && !batchMode && 'border-primary/35 bg-accent/60',
        batchMode && 'cursor-pointer',
        batchSelected && 'border-primary/50 bg-primary/8',
        t.completed && 'opacity-70',
        isDragging && 'shadow-lg',
      )}
    >
      {draggable && !batchMode && (
        <button
          type="button"
          aria-label="拖拽排序"
          title="拖拽调整顺序（自动切换为手动排序）"
          {...attributes}
          {...listeners}
          onClick={(e) => e.stopPropagation()}
          className="mt-0.5 -ml-1 cursor-grab touch-none rounded p-0.5 text-muted-foreground/50 opacity-0 transition hover:text-foreground active:cursor-grabbing group-hover:opacity-100"
        >
          <GripVertical className="h-4 w-4" />
        </button>
      )}

      {/* 勾选 / 批量选择 */}
      {t.deleted ? (
        <span className="mt-0.5 flex h-4 w-4 items-center justify-center text-muted-foreground">
          <Trash2 className="h-3.5 w-3.5" />
        </span>
      ) : (
        <button
          type="button"
          role="checkbox"
          aria-checked={batchMode ? batchSelected : !!t.completed}
          aria-label={batchMode ? '选择任务' : t.completed ? '重新打开任务' : '完成任务'}
          title={batchMode ? '选择/取消选择' : t.completed ? '重新打开' : '标记完成'}
          onClick={(e) => {
            e.stopPropagation();
            if (batchMode) onToggleSelect(t.id);
            else onToggleComplete(t.id);
          }}
          className={cn(
            'mt-0.5 flex h-[18px] w-[18px] shrink-0 items-center justify-center rounded-full border-2 transition',
            batchMode
              ? batchSelected
                ? 'border-primary bg-primary text-primary-foreground'
                : 'border-muted-foreground/50 hover:border-primary'
              : t.completed
                ? 'border-primary bg-primary text-primary-foreground'
                : 'border-muted-foreground/45 hover:border-primary hover:bg-primary/10',
          )}
        >
          {(batchMode ? batchSelected : t.completed) && (
            <svg viewBox="0 0 12 12" className="h-3 w-3" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
              <path d="M2.5 6.5l2.2 2.2 4.8-5" />
            </svg>
          )}
        </button>
      )}

      <div className="min-w-0 flex-1">
        <div className={cn('break-words text-[13.5px] leading-snug', t.completed && 'text-muted-foreground line-through')}>
          <Highlight text={t.title} keyword={keyword} />
        </div>
        {keyword && t.notes && (
          <div className="mt-0.5 line-clamp-2 text-xs text-muted-foreground">
            <Highlight text={t.notes} keyword={keyword} />
          </div>
        )}
        <div className="mt-1 flex flex-wrap items-center gap-1">
          {myDay && (
            <Chip className="border-amber-500/25 bg-amber-500/10 text-amber-600 dark:text-amber-400">
              <Sun className="h-3 w-3" />
              我的一天
            </Chip>
          )}
          {t.dueDate && (
            <Chip
              className={cn(
                dueCls === 'overdue' && 'border-destructive/30 bg-destructive/10 text-destructive',
                dueCls === 'today' && 'border-primary/30 bg-primary/10 text-primary',
              )}
              title="截止日期"
            >
              <Calendar className="h-3 w-3" />
              {fmtDue(t.dueDate)}
              {t.dueTime ? ` ${t.dueTime}${t.dueEndTime ? '–' + t.dueEndTime : ''}` : ''}
            </Chip>
          )}
          {list && (
            <Chip title={list.name}>
              <span
                className="h-2 w-2 rounded-full"
                style={{ background: safeColor(list.color) }}
              />
              <Highlight text={list.name} keyword={keyword} />
            </Chip>
          )}
          {tagObjs.map((g) => (
            <Chip key={g.id} className="border-primary/20 bg-primary/6 text-primary/90">
              <Hash className="h-2.5 w-2.5" />
              <Highlight text={g.name} keyword={keyword} />
            </Chip>
          ))}
          {p > 0 && (
            <Chip
              className={cn(
                p === 3 && 'border-destructive/30 bg-destructive/8 text-destructive',
                p === 2 && 'border-amber-500/30 bg-amber-500/8 text-amber-600 dark:text-amber-400',
              )}
              title={`优先级：${PRIORITY_LABELS[p]}`}
            >
              <Flag className="h-2.5 w-2.5" />
              {PRIORITY_LABELS[p]}
              <span className="ml-0.5 inline-flex items-end gap-[1px]">
                {[1, 2, 3].map((n) => (
                  <i
                    key={n}
                    className={cn('block w-[2px] rounded-sm', n <= p ? 'bg-current' : 'bg-current/25')}
                    style={{ height: 3 + n * 2 }}
                  />
                ))}
              </span>
            </Chip>
          )}
          {t.reminderAt && (
            <Chip>
              <Bell className="h-3 w-3" />
              {fmtReminder(t.reminderAt)}
            </Chip>
          )}
          {repeatLabel && (
            <Chip>
              <Repeat className="h-3 w-3" />
              {repeatLabel}
            </Chip>
          )}
          {steps.length > 0 && (
            <Chip>
              <ListChecks className="h-3 w-3" />
              {doneSteps}/{steps.length}
            </Chip>
          )}
          {attachments.length > 0 && (
            <Chip>
              <Paperclip className="h-3 w-3" />
              {attachments.length}
            </Chip>
          )}
          {t.deleted && <Chip className="border-destructive/30 bg-destructive/10 text-destructive">已删除</Chip>}
        </div>
      </div>

      {/* 行操作 */}
      {t.deleted ? (
        <div className="flex shrink-0 items-center gap-1 self-center">
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onRestore?.(t.id);
            }}
            className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs text-primary transition hover:bg-primary/10"
            title="恢复任务"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            恢复
          </button>
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onPermanentDelete?.(t.id);
            }}
            className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs text-destructive transition hover:bg-destructive/10"
            title="彻底删除"
          >
            <Trash2 className="h-3.5 w-3.5" />
            彻底删除
          </button>
        </div>
      ) : (
        <div className="flex shrink-0 items-center gap-0.5 self-center">
          {!batchMode && (
            <button
              type="button"
              title="批量选择"
              aria-label="进入批量模式并选择此任务"
              onClick={(e) => {
                e.stopPropagation();
                onEnterBatch(t.id);
              }}
              className="rounded-md p-1 text-muted-foreground opacity-0 transition hover:bg-background hover:text-foreground group-hover:opacity-100 focus:opacity-100"
            >
              <CheckSquare className="h-3.5 w-3.5" />
            </button>
          )}
          <button
            type="button"
            title={isImportant(t) ? '取消重要' : '标记为重要（高优先级）'}
            aria-pressed={isImportant(t)}
            aria-label="重要"
            onClick={(e) => {
              e.stopPropagation();
              onToggleStar(t.id);
            }}
            className={cn(
              'rounded-md p-1 transition hover:bg-background',
              isImportant(t) ? 'text-amber-500' : 'text-muted-foreground/50 hover:text-amber-500',
            )}
          >
            <Star className={cn('h-4 w-4', isImportant(t) && 'fill-current')} />
          </button>
        </div>
      )}
    </div>
  );
}

/** 供列表分组与详情调用的派生工具 */
export function taskPriorityLabel(task: Task): string {
  return PRIORITY_LABELS[priorityOf(task)];
}

export function taskRepeatType(task: Task): string {
  return effectiveRepeatType(task);
}

export function taskPriorityName(task: Task) {
  return priorityName(priorityOf(task));
}
