import { useMemo, useState } from 'react';
import {
  Check,
  Flag,
  Hash,
  Move,
  RotateCcw,
  Trash2,
  X,
  XCircle,
} from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { cn, safeColor } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';

/** 底部批量操作栏（批量模式下固定显示） */
export function BatchBar() {
  const batchMode = useAppStore((s) => s.batchMode);
  const view = useAppStore((s) => s.view);
  const selectedIds = useAppStore((s) => s.selectedIds);
  const exitBatchMode = useAppStore((s) => s.exitBatchMode);
  const executeBatch = useAppStore((s) => s.executeBatch);
  const setBatchModal = useAppStore((s) => s.setBatchModal);

  if (!batchMode || view === 'trash') return null;
  const n = selectedIds.length;
  const disabled = n === 0;

  async function handleDelete() {
    const ok = await confirmDialog({
      title: `删除选中的 ${n} 个任务？`,
      description: '可在回收站恢复。',
      danger: true,
      confirmLabel: '删除',
    });
    if (ok) await executeBatch('DELETE');
  }

  const actions: Array<{ key: string; label: string; icon: typeof Check; onClick: () => void; danger?: boolean }> = [
    { key: 'complete', label: '完成', icon: Check, onClick: () => void executeBatch('COMPLETE') },
    { key: 'reopen', label: '重开', icon: RotateCcw, onClick: () => void executeBatch('REOPEN') },
    { key: 'move', label: '移动', icon: Move, onClick: () => setBatchModal({ action: 'MOVE', ids: selectedIds }) },
    { key: 'tag', label: '加标签', icon: Hash, onClick: () => setBatchModal({ action: 'ADD_TAG', ids: selectedIds }) },
    { key: 'remove-tag', label: '移除标签', icon: XCircle, onClick: () => setBatchModal({ action: 'REMOVE_TAG', ids: selectedIds }) },
    { key: 'priority', label: '优先级', icon: Flag, onClick: () => setBatchModal({ action: 'SET_PRIORITY', ids: selectedIds }) },
  ];

  return (
    <div
      className="fixed bottom-4 left-1/2 z-40 flex max-w-[calc(100vw-1.5rem)] -translate-x-1/2 flex-wrap items-center gap-1 rounded-xl border bg-background/95 px-2.5 py-2 shadow-2xl backdrop-blur animate-fade-in"
      role="toolbar"
      aria-label="批量操作"
    >
      <Button variant="ghost" size="icon-sm" onClick={exitBatchMode} title="退出批量模式" aria-label="退出批量模式">
        <X className="h-4 w-4" />
      </Button>
      <span className="px-1.5 text-xs font-medium tabular-nums">已选 {n} 项</span>
      <span className="mx-0.5 h-5 w-px bg-border" />
      {actions.map(({ key, label, icon: Icon, onClick }) => (
        <Button key={key} variant="ghost" size="sm" className="h-8 gap-1 px-2 text-xs" disabled={disabled} onClick={onClick}>
          <Icon className="h-3.5 w-3.5" />
          {label}
        </Button>
      ))}
      <Button
        variant="ghost"
        size="sm"
        className="h-8 gap-1 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
        disabled={disabled}
        onClick={() => void handleDelete()}
      >
        <Trash2 className="h-3.5 w-3.5" />
        删除
      </Button>
    </div>
  );
}

const ACTION_TITLES: Record<string, string> = {
  MOVE: '移动任务',
  ADD_TAG: '添加标签',
  REMOVE_TAG: '移除标签',
  SET_PRIORITY: '设置优先级',
};

/** 批量操作弹窗：移动 / 加标签 / 移除标签 / 设置优先级 */
export function BatchModal() {
  const batchModal = useAppStore((s) => s.batchModal);
  if (!batchModal) return null;
  return <BatchModalInner key={batchModal.action + batchModal.ids.join(',')} action={batchModal.action} />;
}

function BatchModalInner({ action }: { action: string }) {
  const setBatchModal = useAppStore((s) => s.setBatchModal);
  const selectedIds = useAppStore((s) => s.selectedIds);
  const tasks = useAppStore((s) => s.tasks);
  const lists = useAppStore((s) => s.lists);
  const tags = useAppStore((s) => s.tags);
  const executeBatch = useAppStore((s) => s.executeBatch);

  const [value, setValue] = useState<string | null>(null);
  const [tagValues, setTagValues] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);

  const count = selectedIds.length;
  const visibleLists = lists.filter((l) => !l.deleted);
  const visibleTags = tags.filter((g) => !g.deleted);

  const tagOptions = useMemo(() => {
    if (action === 'REMOVE_TAG') {
      const used = new Set<string>();
      selectedIds
        .map((id) => tasks.find((t) => t.id === id))
        .filter((t): t is NonNullable<typeof t> => !!t)
        .forEach((t) => (t.tagIds || []).forEach((id) => used.add(id)));
      return visibleTags.filter((g) => used.has(g.id));
    }
    return visibleTags;
  }, [action, selectedIds, tasks, visibleTags]);

  async function confirm() {
    if (busy) return;
    if (action === 'MOVE') {
      if (value === null) {
        toast.error('请选择目标清单');
        return;
      }
      setBusy(true);
      try {
        await executeBatch('MOVE', { listId: value || null });
      } finally {
        setBusy(false);
      }
    } else if (action === 'SET_PRIORITY') {
      if (value === null) {
        toast.error('请选择优先级');
        return;
      }
      setBusy(true);
      try {
        await executeBatch('SET_PRIORITY', { priority: Number(value) });
      } finally {
        setBusy(false);
      }
    } else if (action === 'ADD_TAG' || action === 'REMOVE_TAG') {
      if (!tagValues.length) {
        toast.error('请至少选择一个标签');
        return;
      }
      setBusy(true);
      try {
        await executeBatch(action, { tagIds: tagValues.slice() });
      } finally {
        setBusy(false);
      }
    }
  }

  const optionClass = (active: boolean) =>
    cn(
      'flex w-full items-center gap-2 rounded-lg border px-3 py-2 text-left text-sm transition',
      active ? 'border-primary bg-primary/8 font-medium text-primary' : 'hover:border-primary/40',
    );

  return (
    <Dialog open onOpenChange={(o) => !o && setBatchModal(null)}>
      <DialogContent className="max-w-sm">
        <DialogHeader>
          <DialogTitle>
            {ACTION_TITLES[action] || '批量操作'}（{count} 个任务）
          </DialogTitle>
        </DialogHeader>

        <div className="flex max-h-[55vh] flex-col gap-1.5 overflow-y-auto px-5 py-4">
          {action === 'MOVE' && (
            <>
              <button type="button" aria-pressed={value === ''} onClick={() => setValue('')} className={optionClass(value === '')}>
                <Hash className="h-3.5 w-3.5 opacity-0" />
                未归类
              </button>
              {visibleLists.map((l) => (
                <button
                  key={l.id}
                  type="button"
                  aria-pressed={value === l.id}
                  onClick={() => setValue(l.id)}
                  className={optionClass(value === l.id)}
                >
                  <span className="h-2 w-2 rounded-full" style={{ background: safeColor(l.color) }} />
                  {l.icon || '📄'} {l.name}
                </button>
              ))}
            </>
          )}

          {action === 'SET_PRIORITY' &&
            [
              { v: '0', label: '无' },
              { v: '1', label: '低' },
              { v: '2', label: '中' },
              { v: '3', label: '高' },
            ].map((p) => (
              <button key={p.v} type="button" aria-pressed={value === p.v} onClick={() => setValue(p.v)} className={optionClass(value === p.v)}>
                <Flag className="h-3.5 w-3.5" />
                {p.label}
              </button>
            ))}

          {(action === 'ADD_TAG' || action === 'REMOVE_TAG') && (
            <>
              {tagOptions.length === 0 ? (
                <div className="rounded-lg border border-dashed px-3 py-5 text-center text-xs text-muted-foreground">
                  没有可操作的标签，请先在侧边栏标签管理中新建。
                </div>
              ) : (
                <div className="flex flex-wrap gap-1.5">
                  {tagOptions.map((g) => {
                    const on = tagValues.includes(g.id);
                    return (
                      <button
                        key={g.id}
                        type="button"
                        aria-pressed={on}
                        onClick={() =>
                          setTagValues((prev) => (prev.includes(g.id) ? prev.filter((x) => x !== g.id) : [...prev, g.id]))
                        }
                        className={cn(
                          'rounded-full border px-2.5 py-1 text-xs transition',
                          on ? 'border-primary bg-primary/10 font-medium text-primary' : 'hover:border-primary/40',
                        )}
                      >
                        # {g.name}
                      </button>
                    );
                  })}
                </div>
              )}
              <p className="text-[11px] text-muted-foreground">
                可多选；{action === 'REMOVE_TAG' ? '确认后从所选任务移除这些标签。' : '确认后为所选任务追加标签，不移除已有标签。'}
              </p>
            </>
          )}
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={() => setBatchModal(null)}>
            取消
          </Button>
          <Button onClick={() => void confirm()} disabled={busy}>
            {action === 'MOVE' ? '移动' : action === 'SET_PRIORITY' ? '应用' : action === 'REMOVE_TAG' ? '移除' : '添加'}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
