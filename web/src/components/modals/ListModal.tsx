import { useState } from 'react';
import { Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { EMOJI_CATEGORIES, EMOJI_ICON_VERSION } from '@/lib/emoji-data';
import { cn, LIST_COLORS, safeColor } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';

/** 清单编辑弹窗：名称 / 分组 / Emoji 图标 / 主题色（新建与编辑共用） */
export function ListModal() {
  const listModal = useAppStore((s) => s.listModal);
  if (!listModal) return null;
  return <ListModalInner id={listModal.id} />;
}

function ListModalInner({ id }: { id: string | null }) {
  const lists = useAppStore((s) => s.lists);
  const folders = useAppStore((s) => s.folders);
  const closeListModal = useAppStore((s) => s.closeListModal);
  const createList = useAppStore((s) => s.createList);
  const updateList = useAppStore((s) => s.updateList);
  const deleteList = useAppStore((s) => s.deleteList);

  const existing = id ? lists.find((l) => l.id === id) : undefined;
  const visibleFolders = folders.filter((f) => !f.deleted);

  const [name, setName] = useState(existing?.name || '');
  const [folderId, setFolderId] = useState(existing?.folderId || '__none__');
  const [icon, setIcon] = useState(existing?.icon || '📋');
  const [color, setColor] = useState(safeColor(existing?.color, LIST_COLORS[0]));
  const [catIndex, setCatIndex] = useState(0);
  const [busy, setBusy] = useState(false);

  const cat = EMOJI_CATEGORIES[catIndex] || EMOJI_CATEGORIES[0];

  async function handleSave() {
    const trimmed = name.trim();
    if (!trimmed) {
      toast.error('请填写清单名称');
      return;
    }
    setBusy(true);
    try {
      const payload = {
        name: trimmed,
        folderId: folderId === '__none__' ? null : folderId,
        color,
        icon: icon || null,
      };
      const ok = id ? await updateList(id, payload) : await createList(payload);
      if (ok) closeListModal();
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!id || !existing) return;
    const ok = await confirmDialog({
      title: `删除清单“${existing.name}”？`,
      description: '清单内的任务会变为未归类，不会被删除。',
      danger: true,
      confirmLabel: '删除',
    });
    if (!ok) return;
    closeListModal();
    await deleteList(id);
  }

  return (
    <Dialog open onOpenChange={(o) => !o && closeListModal()}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{existing ? '编辑清单' : '新建清单'}</DialogTitle>
        </DialogHeader>

        <div className="flex max-h-[70vh] flex-col gap-4 overflow-y-auto px-5 py-4">
          <div className="grid gap-1.5">
            <span className="text-xs font-medium text-muted-foreground">清单名称</span>
            <Input
              value={name}
              onChange={(e) => setName(e.target.value)}
              maxLength={128}
              autoFocus
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                  e.preventDefault();
                  void handleSave();
                }
              }}
            />
          </div>

          <div className="grid gap-1.5">
            <span className="text-xs font-medium text-muted-foreground">所属分组</span>
            <Select value={folderId} onValueChange={setFolderId}>
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="__none__">未分组</SelectItem>
                {visibleFolders.map((f) => (
                  <SelectItem key={f.id} value={f.id}>
                    {f.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <div className="grid gap-1.5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-medium text-muted-foreground">图标（Emoji）</span>
              <span className="text-[10px] text-muted-foreground/70">{EMOJI_ICON_VERSION}</span>
            </div>
            {/* 分类 */}
            <div className="flex flex-wrap gap-1">
              {EMOJI_CATEGORIES.map((c, i) => (
                <button
                  key={c.name}
                  type="button"
                  aria-pressed={i === catIndex}
                  onClick={() => setCatIndex(i)}
                  className={cn(
                    'rounded-md px-2 py-1 text-xs transition',
                    i === catIndex ? 'bg-primary/10 font-medium text-primary' : 'text-muted-foreground hover:bg-accent',
                  )}
                >
                  {c.name}
                </button>
              ))}
            </div>
            <div className="grid max-h-44 grid-cols-8 gap-1 overflow-y-auto rounded-lg border bg-muted/20 p-1.5">
              {cat.icons.map((e) => (
                <button
                  key={e}
                  type="button"
                  aria-pressed={e === icon}
                  onClick={() => setIcon(e)}
                  className={cn(
                    'flex h-8 items-center justify-center rounded-md text-lg transition hover:bg-accent',
                    e === icon && 'bg-primary/15 ring-1 ring-primary',
                  )}
                >
                  {e}
                </button>
              ))}
            </div>
          </div>

          <div className="grid gap-1.5">
            <span className="text-xs font-medium text-muted-foreground">主题色</span>
            <div className="flex flex-wrap gap-2">
              {LIST_COLORS.map((c) => (
                <button
                  key={c}
                  type="button"
                  title={c}
                  aria-pressed={color === c}
                  onClick={() => setColor(c)}
                  style={{ background: c }}
                  className={cn(
                    'h-7 w-7 rounded-full transition',
                    color === c ? 'ring-2 ring-primary ring-offset-2 ring-offset-background' : 'opacity-80 hover:opacity-100',
                  )}
                />
              ))}
            </div>
          </div>
        </div>

        <DialogFooter className="sm:justify-between">
          {existing ? (
            <Button variant="ghost" className="gap-1.5 text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => void handleDelete()}>
              <Trash2 className="h-3.5 w-3.5" />
              删除清单
            </Button>
          ) : (
            <span />
          )}
          <div className="flex gap-2">
            <Button variant="outline" onClick={closeListModal}>
              取消
            </Button>
            <Button onClick={() => void handleSave()} disabled={busy}>
              保存
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
