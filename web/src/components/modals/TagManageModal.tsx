import { useState } from 'react';
import { Check, Hash, Pencil, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { liveTasks, useAppStore } from '@/store/useAppStore';

/** 标签管理弹窗：新建 / 重命名（行内编辑） / 删除（软删除） */
export function TagManageModal() {
  const open = useAppStore((s) => s.tagModalOpen);
  if (!open) return null;
  return <TagManageModalInner />;
}

function TagManageModalInner() {
  const tags = useAppStore((s) => s.tags);
  const tasks = useAppStore((s) => s.tasks);
  const setTagModalOpen = useAppStore((s) => s.setTagModalOpen);
  const createTag = useAppStore((s) => s.createTag);
  const renameTag = useAppStore((s) => s.renameTag);
  const deleteTag = useAppStore((s) => s.deleteTag);

  const [newName, setNewName] = useState('');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');
  const [busy, setBusy] = useState(false);

  const visible = tags.filter((g) => !g.deleted);
  const live = liveTasks(tasks);

  async function handleCreate() {
    const name = newName.trim();
    if (!name) return;
    setBusy(true);
    try {
      const g = await createTag(name);
      if (g) setNewName('');
    } finally {
      setBusy(false);
    }
  }

  function startRename(id: string, current: string) {
    setEditingId(id);
    setEditName(current);
  }

  async function commitRename() {
    if (!editingId) return;
    const name = editName.trim();
    if (name) await renameTag(editingId, name);
    setEditingId(null);
  }

  async function handleDelete(id: string, name: string) {
    const ok = await confirmDialog({
      title: `删除标签“${name}”？`,
      description: '任务上的该标签引用会保留但不再显示。',
      danger: true,
      confirmLabel: '删除',
    });
    if (ok) await deleteTag(id);
  }

  return (
    <Dialog open onOpenChange={(o) => !o && setTagModalOpen(false)}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>管理标签</DialogTitle>
        </DialogHeader>

        <div className="flex max-h-[60vh] flex-col gap-3 overflow-y-auto px-5 py-4">
          <div className="flex flex-col gap-1">
            {visible.length === 0 ? (
              <div className="rounded-lg border border-dashed px-3 py-6 text-center text-xs text-muted-foreground">
                还没有标签，在下方新建
              </div>
            ) : (
              visible.map((g) => {
                const count = live.filter((t) => (t.tagIds || []).includes(g.id)).length;
                const editing = editingId === g.id;
                return (
                  <div
                    key={g.id}
                    className="flex items-center gap-2 rounded-lg border bg-card px-2.5 py-2 text-sm"
                  >
                    <Hash className="h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                    {editing ? (
                      <Input
                        value={editName}
                        onChange={(e) => setEditName(e.target.value)}
                        autoFocus
                        maxLength={64}
                        className="h-7 flex-1 text-sm"
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                            e.preventDefault();
                            void commitRename();
                          }
                          if (e.key === 'Escape') {
                            e.preventDefault();
                            setEditingId(null);
                          }
                        }}
                        onBlur={() => void commitRename()}
                      />
                    ) : (
                      <span className="flex-1 truncate">{g.name}</span>
                    )}
                    <span className="shrink-0 text-[11px] text-muted-foreground">{count} 个任务</span>
                    {editing ? (
                      <button type="button" title="保存" onClick={() => void commitRename()} className="rounded p-1 text-primary hover:bg-primary/10">
                        <Check className="h-3.5 w-3.5" />
                      </button>
                    ) : (
                      <button
                        type="button"
                        title="重命名"
                        aria-label={`重命名标签 ${g.name}`}
                        onClick={() => startRename(g.id, g.name)}
                        className="rounded p-1 text-muted-foreground transition hover:bg-accent hover:text-foreground"
                      >
                        <Pencil className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      title="删除"
                      aria-label={`删除标签 ${g.name}`}
                      onClick={() => void handleDelete(g.id, g.name)}
                      className="rounded p-1 text-muted-foreground transition hover:bg-destructive/10 hover:text-destructive"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                );
              })
            )}
          </div>

          <div className="grid gap-1.5 border-t pt-3">
            <span className="text-xs font-medium text-muted-foreground">新建标签</span>
            <div className="flex items-center gap-2">
              <Input
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                maxLength={64}
                placeholder="如：工作 / 紧急"
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                    e.preventDefault();
                    void handleCreate();
                  }
                }}
              />
              <Button onClick={() => void handleCreate()} disabled={busy || !newName.trim()}>
                创建
              </Button>
            </div>
          </div>
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={() => setTagModalOpen(false)}>
            完成
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
