import { useEffect, useRef, useState, type ReactNode } from 'react';
import {
  DndContext,
  PointerSensor,
  closestCenter,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { restrictToVerticalAxis } from '@dnd-kit/modifiers';
import { SortableContext, useSortable, verticalListSortingStrategy } from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import {
  Bell,
  Calendar,
  Check,
  Clock,
  Download,
  FileText,
  GripVertical,
  ListChecks,
  Paperclip,
  Plus,
  Repeat,
  RotateCcw,
  Sun,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { TagField } from '@/components/tasks/TagField';
import { getToken } from '@/lib/api';
import {
  cn,
  effectiveRepeatType,
  fmtLocalDate,
  fmtLocalDateTime,
  fmtReminder,
  fmtSize,
  isImportant,
  isWorkdayRepeat,
  priorityOf,
  repeatWeekdaysOf,
  todayStr,
} from '@/lib/utils';
import { attachmentsOfTask, stepsOfTask, useAppStore } from '@/store/useAppStore';
import { useFocusStore } from '@/store/useFocusStore';
import type { Attachment, Step } from '@/types/api';

const WEEKDAY_CHIPS: Array<{ value: number; label: string }> = [
  { value: 1, label: '一' },
  { value: 2, label: '二' },
  { value: 3, label: '三' },
  { value: 4, label: '四' },
  { value: 5, label: '五' },
  { value: 6, label: '六' },
  { value: 7, label: '日' },
];

function FieldRow({ label, icon: Icon, children }: { label: string; icon?: typeof Calendar; children: ReactNode }) {
  return (
    <div className="grid grid-cols-[88px_1fr] items-center gap-2">
      <span className="flex items-center gap-1.5 text-xs text-muted-foreground">
        {Icon && <Icon className="h-3.5 w-3.5" />}
        {label}
      </span>
      <div className="min-w-0">{children}</div>
    </div>
  );
}

function SortableStep({
  step,
  onToggle,
  onDelete,
}: {
  step: Step;
  onToggle: (id: string) => void;
  onDelete: (id: string) => void;
}) {
  const { attributes, listeners, setNodeRef, transform, transition, isDragging } = useSortable({ id: step.id });
  return (
    <div
      ref={setNodeRef}
      style={{ transform: CSS.Transform.toString(transform), transition, opacity: isDragging ? 0.5 : undefined }}
      className="group flex items-center gap-1.5 rounded-md px-1 py-1.5 transition hover:bg-accent/50"
    >
      <button
        type="button"
        {...attributes}
        {...listeners}
        aria-label="拖拽排序步骤"
        className="cursor-grab touch-none rounded p-0.5 text-muted-foreground/40 opacity-0 transition hover:text-foreground active:cursor-grabbing group-hover:opacity-100"
      >
        <GripVertical className="h-3.5 w-3.5" />
      </button>
      <button
        type="button"
        aria-label={step.completed ? '取消完成步骤' : '完成步骤'}
        onClick={() => onToggle(step.id)}
        className={cn(
          'flex h-4 w-4 shrink-0 items-center justify-center rounded border transition',
          step.completed ? 'border-primary bg-primary text-primary-foreground' : 'border-muted-foreground/45 hover:border-primary',
        )}
      >
        {step.completed && <Check className="h-3 w-3" strokeWidth={3} />}
      </button>
      <span className={cn('flex-1 break-words text-[13px]', step.completed && 'text-muted-foreground line-through')}>
        {step.title}
      </span>
      <button
        type="button"
        title="删除步骤"
        aria-label="删除步骤"
        onClick={() => onDelete(step.id)}
        className="rounded p-1 text-muted-foreground/50 opacity-0 transition hover:bg-destructive/10 hover:text-destructive group-hover:opacity-100"
      >
        <X className="h-3.5 w-3.5" />
      </button>
    </div>
  );
}

export function TaskDetailPanel() {
  const selectedTaskId = useAppStore((s) => s.selectedTaskId);
  const feature = useAppStore((s) => s.feature);
  const tasks = useAppStore((s) => s.tasks);
  const lists = useAppStore((s) => s.lists);
  const stepsAll = useAppStore((s) => s.steps);
  const attachmentsAll = useAppStore((s) => s.attachments);

  const selectTask = useAppStore((s) => s.selectTask);
  const saveTaskField = useAppStore((s) => s.saveTaskField);
  const toggleComplete = useAppStore((s) => s.toggleComplete);
  const toggleStar = useAppStore((s) => s.toggleStar);
  const toggleMyDay = useAppStore((s) => s.toggleMyDay);
  const deleteTask = useAppStore((s) => s.deleteTask);
  const addStep = useAppStore((s) => s.addStep);
  const toggleStep = useAppStore((s) => s.toggleStep);
  const deleteStep = useAppStore((s) => s.deleteStep);
  const reorderSteps = useAppStore((s) => s.reorderSteps);
  const uploadFiles = useAppStore((s) => s.uploadFiles);
  const downloadAttachment = useAppStore((s) => s.downloadAttachment);
  const deleteAttachment = useAppStore((s) => s.deleteAttachment);
  const setFeature = useAppStore((s) => s.setFeature);

  const task = selectedTaskId ? tasks.find((t) => t.id === selectedTaskId) : undefined;
  const visible = !!task && !task.deleted && !task.purged && !feature;

  const [title, setTitle] = useState('');
  const [notes, setNotes] = useState('');
  const [stepInput, setStepInput] = useState('');
  const [preview, setPreview] = useState<{ name: string; url: string } | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const panelRef = useRef<HTMLElement>(null);
  // 记录 pointerdown 起点是否位于详情面板与豁免白名单之外，防止详情内拖选到外部松手时误关
  const pointerDownOutsideRef = useRef(false);
  // 用 ref 跟踪预览弹窗状态，避免监听器因 preview 变化重注册而晚于 Radix Dialog 注册
  const previewOpenRef = useRef(false);
  previewOpenRef.current = preview != null;

  useEffect(() => {
    if (task) {
      setTitle(task.title || '');
      setNotes(task.notes || '');
    }
  }, [task?.id, task?.title, task?.notes]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    return () => {
      if (preview) URL.revokeObjectURL(preview.url);
    };
  }, [preview]);

  // 外部点击 / Escape 自动收起详情
  useEffect(() => {
    if (!visible) return;

    // 面板内、Radix Portal 浮层/Toast、任务列表/日历任务触发元素均豁免关闭
    const EXEMPT_SELECTOR = [
      '[data-radix-popper-content-wrapper]',
      '[role="dialog"]',
      '[role="alertdialog"]',
      '[role="listbox"]',
      '[role="menu"]',
      '[data-sonner-toast]',
      '[data-task-trigger]',
    ].join(', ');
    // 页面存在打开的弹窗/浮层时，点击与 Escape 优先交给它们处理
    const OPEN_OVERLAY_SELECTOR = [
      '[data-radix-popper-content-wrapper]',
      '[role="dialog"]',
      '[role="alertdialog"]',
      '[role="listbox"]',
      '[role="menu"]',
    ].join(', ');

    const isOutsideExempt = (target: Node): boolean => {
      const el = target instanceof Element ? target : target.parentElement;
      if (!el) return false;
      if (panelRef.current?.contains(el)) return false;
      if (el.closest(EXEMPT_SELECTOR)) return false;
      return true;
    };

    const hasOpenOverlay = (): boolean => {
      if (previewOpenRef.current) return true;
      return !!document.querySelector(OPEN_OVERLAY_SELECTOR);
    };

    const onPointerDown = (e: PointerEvent) => {
      // 存在打开的弹窗/浮层时，本次交互优先交给浮层处理，不触发详情收起
      if (hasOpenOverlay()) {
        pointerDownOutsideRef.current = false;
        return;
      }
      const target = e.target;
      if (!(target instanceof Node)) {
        pointerDownOutsideRef.current = false;
        return;
      }
      pointerDownOutsideRef.current = isOutsideExempt(target);
    };

    const onClick = (e: MouseEvent) => {
      const startedOutside = pointerDownOutsideRef.current;
      pointerDownOutsideRef.current = false;
      if (!startedOutside) return;
      const target = e.target;
      if (!(target instanceof Node)) return;
      // 目标已从 document 卸载（如 Radix 选项点击后浮层关闭），无法可靠判定，视为内部交互
      if (!target.isConnected || !document.contains(target)) return;
      if (!isOutsideExempt(target)) return;
      if (hasOpenOverlay()) return;
      selectTask(null);
    };

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key !== 'Escape' || e.defaultPrevented) return;
      if (hasOpenOverlay()) return;
      selectTask(null);
    };

    document.addEventListener('pointerdown', onPointerDown, true);
    document.addEventListener('click', onClick);
    // 捕获阶段监听 Escape，确保在上层 Dialog/Popover 自身关闭前先判定浮层存在
    document.addEventListener('keydown', onKeyDown, true);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown, true);
      document.removeEventListener('click', onClick);
      document.removeEventListener('keydown', onKeyDown, true);
    };
  }, [visible, selectTask]);

  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 5 } }));

  if (!task || !visible) return null;

  const taskId = task.id;
  const steps = stepsOfTask(stepsAll, taskId);
  const attachments = attachmentsOfTask(attachmentsAll, taskId);
  const visibleLists = lists.filter((l) => !l.deleted);
  const inMyDay = !!(task.myDayDate && task.myDayDate <= todayStr());
  const repeatSelection = isWorkdayRepeat(task) ? 'WEEKDAYS' : effectiveRepeatType(task);
  const weekdays = repeatWeekdaysOf(task);
  const repeatEndType = task.repeatUntil ? 'date' : task.repeatCount ? 'count' : 'never';
  const repeatOn = repeatSelection !== 'NONE';

  function save(overrides: Record<string, unknown>) {
    return saveTaskField(taskId, overrides);
  }

  function commitTitle() {
    const next = title.trim();
    if (next && next !== task!.title) void save({ title: next });
    else if (!next) setTitle(task!.title || '');
  }

  function commitNotes() {
    const next = notes || null;
    if ((task!.notes || null) !== next) void save({ notes: next });
  }

  function handleRepeatChange(value: string) {
    const repeatType = value === 'WEEKDAYS' ? 'DAILY' : value;
    const overrides: Record<string, unknown> = {
      repeatType,
      repeatInterval: 1,
      repeatWeekdays: '',
      repeatDayOfMonth: null,
    };
    if (repeatType === 'NONE') {
      overrides.repeatUntil = null;
      overrides.repeatCount = null;
    }
    if (repeatType === 'WEEKLY') {
      const existing = repeatWeekdaysOf(task);
      if (existing.length) overrides.repeatWeekdays = existing.join(',');
      else {
        const d = new Date((task!.dueDate || todayStr()) + 'T00:00:00').getDay();
        overrides.repeatWeekdays = String(d === 0 ? 7 : d);
      }
    }
    if (value === 'WEEKDAYS') overrides.repeatWeekdays = '1,2,3,4,5';
    if (repeatType === 'MONTHLY') {
      overrides.repeatDayOfMonth = task!.repeatDayOfMonth || (task!.dueDate ? Number(task!.dueDate.slice(8)) : 1);
    }
    void save(overrides);
  }

  function toggleWeekday(day: number) {
    const cur = new Set(repeatWeekdaysOf(task));
    if (cur.has(day)) cur.delete(day);
    else cur.add(day);
    void save({ repeatWeekdays: [...cur].sort((a, b) => a - b).join(',') });
  }

  function handleEndTypeChange(value: string) {
    if (value === 'never') void save({ repeatUntil: null, repeatCount: null });
    else if (value === 'date') {
      void save({
        repeatCount: null,
        repeatUntil: task!.repeatUntil || task!.dueDate || todayStr(),
      });
    } else {
      void save({ repeatUntil: null, repeatCount: task!.repeatCount || 10 });
    }
  }

  async function handleStepDragEnd(event: DragEndEvent) {
    const { active, over } = event;
    if (!over || active.id === over.id) return;
    const ids = steps.map((s) => s.id);
    const from = ids.indexOf(String(active.id));
    const to = ids.indexOf(String(over.id));
    if (from < 0 || to < 0) return;
    ids.splice(to, 0, ids.splice(from, 1)[0]);
    await reorderSteps(taskId, ids);
  }

  async function handleUpload(files: FileList | null) {
    if (!files || !files.length) return;
    await uploadFiles(taskId, [...files]);
    if (fileRef.current) fileRef.current.value = '';
  }

  async function handlePreview(a: Attachment) {
    try {
      if (a.downloadUrl) {
        window.open(a.downloadUrl, '_blank', 'noopener');
        return;
      }
      const token = getToken();
      const resp = await fetch(`/api/attachments/${encodeURIComponent(a.id)}/download`, {
        headers: token ? { Authorization: 'Bearer ' + token } : {},
      });
      if (!resp.ok) throw new Error('预览失败 ' + resp.status);
      const blob = await resp.blob();
      if (!(a.contentType || '').startsWith('image/')) {
        await downloadAttachment(a.id);
        return;
      }
      const url = URL.createObjectURL(blob);
      setPreview({ name: a.name, url });
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '预览失败');
    }
  }

  async function handleDelete() {
    const ok = await confirmDialog({
      title: '删除这个任务？',
      description: '可在回收站恢复。',
      danger: true,
      confirmLabel: '删除',
    });
    if (ok) await deleteTask(taskId);
  }

  function startFocus() {
    const focus = useFocusStore.getState();
    if (focus.timer.running) {
      toast.error('当前已有专注正在进行');
      return;
    }
    focus.setTaskId(taskId);
    focus.resetTimer('focus');
    setFeature('focus');
  }

  return (
    <aside
      ref={panelRef}
      className="flex h-full w-[370px] shrink-0 flex-col border-l bg-background animate-fade-in"
      role="region"
      aria-label="任务详情"
    >
      {/* 顶部栏 */}
      <div className="flex items-center gap-2 border-b px-4 py-2.5">
        <Button variant="ghost" size="icon-sm" onClick={() => selectTask(null)} title="关闭详情" aria-label="关闭详情">
          <X className="h-4 w-4" />
        </Button>
        <span className="text-sm font-medium text-muted-foreground">任务详情</span>
        <span className="flex-1" />
        <Button
          variant="ghost"
          size="icon-sm"
          onClick={() => void toggleStar(taskId)}
          title={isImportant(task) ? '取消重要' : '标记为重要'}
          aria-pressed={isImportant(task)}
          className={isImportant(task) ? 'text-amber-500 hover:text-amber-500' : ''}
        >
          <svg viewBox="0 0 24 24" className={cn('h-4 w-4', isImportant(task) && 'fill-current')} fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 3l2.7 5.47 6.04.88-4.37 4.26 1.03 6.02L12 16.77l-5.4 2.86 1.03-6.02L3.26 9.35l6.04-.88L12 3z" />
          </svg>
        </Button>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-4 py-4">
        {/* 标题 */}
        <input
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          onBlur={commitTitle}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              e.currentTarget.blur();
            }
          }}
          placeholder="任务标题"
          maxLength={512}
          className="w-full border-0 bg-transparent p-0 text-lg font-semibold outline-none placeholder:text-muted-foreground/60 focus:ring-0"
        />

        {/* 主操作 */}
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <Button size="sm" onClick={() => void toggleComplete(taskId)} className="gap-1.5">
            {task.completed ? <RotateCcw className="h-3.5 w-3.5" /> : <Check className="h-3.5 w-3.5" />}
            {task.completed ? '重新打开' : '标记完成'}
          </Button>
          <Button
            variant={inMyDay ? 'secondary' : 'outline'}
            size="sm"
            onClick={() => void toggleMyDay(taskId)}
            aria-pressed={inMyDay}
            className="gap-1.5"
          >
            {inMyDay ? <Sun className="h-3.5 w-3.5" /> : <Plus className="h-3.5 w-3.5" />}
            {inMyDay ? '已在我的一天' : '加入我的一天'}
          </Button>
          <Button variant="outline" size="sm" onClick={startFocus} className="gap-1.5">
            <Clock className="h-3.5 w-3.5" />
            开始专注
          </Button>
        </div>

        {/* 属性 */}
        <div className="mt-4 flex flex-col gap-2.5">
          <FieldRow label="所属清单">
            <Select
              value={task.listId || '__none__'}
              onValueChange={(v) => void save({ listId: v === '__none__' ? null : v })}
            >
              <SelectTrigger className="h-8 text-[13px]">
                <SelectValue placeholder="未归类" />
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
          </FieldRow>

          <FieldRow label="截止日期" icon={Calendar}>
            <Input
              type="date"
              value={task.dueDate || ''}
              onChange={(e) => void save({ dueDate: e.target.value || null })}
              className="h-8 text-[13px]"
            />
          </FieldRow>

          <FieldRow label="任务时间" icon={Clock}>
            <div className="flex items-center gap-1.5">
              <Input
                type="time"
                value={task.dueTime || ''}
                onChange={(e) => void save({ dueTime: e.target.value || null })}
                className="h-8 text-[13px]"
              />
              <span className="text-xs text-muted-foreground">至</span>
              <Input
                type="time"
                value={task.dueEndTime || ''}
                onChange={(e) => void save({ dueEndTime: e.target.value || null })}
                className="h-8 text-[13px]"
              />
            </div>
          </FieldRow>

          <FieldRow label="提醒时间" icon={Bell}>
            <div className="flex flex-col gap-1">
              <Input
                type="datetime-local"
                value={task.reminderAt ? task.reminderAt.slice(0, 16) : ''}
                onChange={(e) => void save({ reminderAt: e.target.value || null })}
                className="h-8 text-[13px]"
              />
              {task.reminderAt && (
                <span className="text-[11px] text-muted-foreground">将在 {fmtReminder(task.reminderAt)} 提醒</span>
              )}
            </div>
          </FieldRow>

          <FieldRow label="重复" icon={Repeat}>
            <Select value={repeatSelection} onValueChange={handleRepeatChange}>
              <SelectTrigger className="h-8 text-[13px]">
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
          </FieldRow>

          {repeatOn && (
            <div className="ml-[96px] flex flex-col gap-2 rounded-lg border bg-muted/30 p-2.5">
              {repeatSelection === 'WEEKLY' && (
                <div className="flex items-center gap-1">
                  {WEEKDAY_CHIPS.map((d) => {
                    const on = weekdays.includes(d.value);
                    return (
                      <button
                        key={d.value}
                        type="button"
                        aria-pressed={on}
                        onClick={() => toggleWeekday(d.value)}
                        className={cn(
                          'h-7 w-7 rounded-full border text-xs transition',
                          on ? 'border-primary bg-primary text-primary-foreground' : 'hover:border-primary/60',
                        )}
                      >
                        {d.label}
                      </button>
                    );
                  })}
                </div>
              )}
              {repeatSelection === 'MONTHLY' && (
                <div className="flex items-center gap-2 text-xs text-muted-foreground">
                  <span>每月</span>
                  <Input
                    type="number"
                    min={1}
                    max={31}
                    value={task.repeatDayOfMonth ?? (task.dueDate ? Number(task.dueDate.slice(8)) : 1)}
                    onChange={(e) => {
                      const v = Number(e.target.value);
                      if (v >= 1 && v <= 31) void save({ repeatDayOfMonth: v });
                    }}
                    className="h-7 w-16 text-xs"
                  />
                  <span>日</span>
                </div>
              )}
              <div className="flex flex-wrap items-center gap-1.5 text-xs">
                <Select value={repeatEndType} onValueChange={handleEndTypeChange}>
                  <SelectTrigger className="h-7 w-32 text-xs">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="never">永不结束</SelectItem>
                    <SelectItem value="date">指定结束日期</SelectItem>
                    <SelectItem value="count">重复次数</SelectItem>
                  </SelectContent>
                </Select>
                {repeatEndType === 'date' && (
                  <Input
                    type="date"
                    value={task.repeatUntil || ''}
                    onChange={(e) => void save({ repeatUntil: e.target.value || null })}
                    className="h-7 w-36 text-xs"
                  />
                )}
                {repeatEndType === 'count' && (
                  <span className="flex items-center gap-1 text-muted-foreground">
                    共
                    <Input
                      type="number"
                      min={1}
                      max={999}
                      value={task.repeatCount ?? 10}
                      onChange={(e) => {
                        const v = Number(e.target.value);
                        if (v >= 1) void save({ repeatCount: v });
                      }}
                      className="h-7 w-16 text-xs"
                    />
                    次
                  </span>
                )}
              </div>
            </div>
          )}

          <FieldRow label="优先级">
            <Select
              value={String(priorityOf(task))}
              onValueChange={(v) => {
                const priority = Number(v);
                void save({ priority, important: priority === 3 });
              }}
            >
              <SelectTrigger className="h-8 text-[13px]">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="0">无</SelectItem>
                <SelectItem value="1">低</SelectItem>
                <SelectItem value="2">中</SelectItem>
                <SelectItem value="3">高</SelectItem>
              </SelectContent>
            </Select>
          </FieldRow>

          <div className="grid grid-cols-[88px_1fr] items-start gap-2">
            <span className="pt-1 text-xs text-muted-foreground">标签</span>
            <TagField selected={task.tagIds || []} onChange={(next) => void save({ tagIds: next })} />
          </div>
        </div>

        {/* 备注 */}
        <div className="mt-5">
          <div className="mb-1.5 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
            <FileText className="h-3.5 w-3.5" />
            备注
          </div>
          <Textarea
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            onBlur={commitNotes}
            rows={4}
            placeholder="添加备注…"
            className="text-[13px]"
          />
        </div>

        {/* 步骤 */}
        <div className="mt-5">
          <div className="mb-1.5 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
            <ListChecks className="h-3.5 w-3.5" />
            步骤
            {steps.length > 0 && (
              <span className="rounded-full bg-muted px-1.5 py-0.5 text-[10px]">
                {steps.filter((s) => s.completed).length}/{steps.length}
              </span>
            )}
          </div>
          {steps.length === 0 ? (
            <div className="px-1 py-1 text-xs text-muted-foreground/70">暂无步骤</div>
          ) : (
            <DndContext sensors={sensors} collisionDetection={closestCenter} modifiers={[restrictToVerticalAxis]} onDragEnd={(e) => void handleStepDragEnd(e)}>
              <SortableContext items={steps.map((s) => s.id)} strategy={verticalListSortingStrategy}>
                <div className="flex flex-col">
                  {steps.map((s) => (
                    <SortableStep
                      key={s.id}
                      step={s}
                      onToggle={(id) => void toggleStep(id)}
                      onDelete={(id) => void deleteStep(id)}
                    />
                  ))}
                </div>
              </SortableContext>
            </DndContext>
          )}
          <Input
            value={stepInput}
            onChange={(e) => setStepInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                e.preventDefault();
                const v = stepInput.trim();
                if (v) {
                  void addStep(taskId, v);
                  setStepInput('');
                }
              }
            }}
            placeholder="添加步骤，回车创建"
            className="mt-1.5 h-8 text-[13px]"
          />
        </div>

        {/* 附件 */}
        <div className="mt-5">
          <div className="mb-1.5 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
            <Paperclip className="h-3.5 w-3.5" />
            附件
            {attachments.length > 0 && (
              <span className="rounded-full bg-muted px-1.5 py-0.5 text-[10px]">{attachments.length}</span>
            )}
          </div>
          {attachments.length === 0 ? (
            <div className="px-1 py-1 text-xs text-muted-foreground/70">暂无附件</div>
          ) : (
            <div className="flex flex-col gap-1">
              {attachments.map((a) => {
                const isImage = (a.contentType || '').startsWith('image/');
                return (
                  <div
                    key={a.id}
                    className="group flex items-center gap-2 rounded-md border bg-muted/20 px-2 py-1.5 text-xs"
                  >
                    <Paperclip className="h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                    <span className="min-w-0 flex-1 truncate" title={a.name}>
                      {a.name}
                    </span>
                    <span className="shrink-0 text-[11px] text-muted-foreground">{fmtSize(a.size)}</span>
                    <button
                      type="button"
                      title={isImage ? '大图预览' : '下载'}
                      onClick={() => void handlePreview(a)}
                      className="shrink-0 rounded p-1 text-primary transition hover:bg-primary/10"
                    >
                      {isImage ? <FileText className="h-3.5 w-3.5" /> : <Download className="h-3.5 w-3.5" />}
                    </button>
                    {isImage && (
                      <button
                        type="button"
                        title="下载"
                        onClick={() => void downloadAttachment(a.id)}
                        className="shrink-0 rounded p-1 text-muted-foreground transition hover:bg-accent hover:text-foreground"
                      >
                        <Download className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      title="删除附件"
                      onClick={() => void deleteAttachment(a.id)}
                      className="shrink-0 rounded p-1 text-muted-foreground/60 transition hover:bg-destructive/10 hover:text-destructive"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                );
              })}
            </div>
          )}
          <label className="mt-2 inline-flex cursor-pointer items-center gap-1.5 rounded-md border border-dashed px-3 py-1.5 text-xs text-muted-foreground transition hover:border-primary/50 hover:text-primary">
            <Upload className="h-3.5 w-3.5" />
            上传文件
            <input
              ref={fileRef}
              type="file"
              multiple
              className="hidden"
              onChange={(e) => void handleUpload(e.target.files)}
            />
          </label>
        </div>

        {/* 底部 */}
        <div className="mt-6 flex items-center justify-between border-t pt-3">
          <Button variant="ghost" size="sm" className="gap-1.5 text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => void handleDelete()}>
            <Trash2 className="h-3.5 w-3.5" />
            删除任务
          </Button>
          <div className="text-right text-[10px] leading-relaxed text-muted-foreground">
            创建 {fmtLocalDate(task.createdAt)}
            <br />
            更新 {fmtLocalDateTime(task.updatedAt)}
          </div>
        </div>
      </div>

      {/* 图片大图预览 */}
      <Dialog open={!!preview} onOpenChange={(o) => !o && setPreview(null)}>
        <DialogContent className="max-w-3xl">
          <DialogHeader>
            <DialogTitle className="truncate">{preview?.name}</DialogTitle>
          </DialogHeader>
          <div className="flex max-h-[70vh] items-center justify-center overflow-auto bg-muted/30 p-3">
            {preview && <img src={preview.url} alt={preview.name} className="max-h-full max-w-full object-contain" />}
          </div>
        </DialogContent>
      </Dialog>
    </aside>
  );
}
