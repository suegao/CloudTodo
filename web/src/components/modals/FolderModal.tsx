import { useState } from 'react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { useAppStore } from '@/store/useAppStore';

/** 分组新建 / 重命名弹窗 */
export function FolderModal() {
  const folderModal = useAppStore((s) => s.folderModal);
  if (!folderModal) return null;
  return <FolderModalInner id={folderModal.id} />;
}

function FolderModalInner({ id }: { id: string | null }) {
  const folders = useAppStore((s) => s.folders);
  const closeFolderModal = useAppStore((s) => s.closeFolderModal);
  const createFolder = useAppStore((s) => s.createFolder);
  const renameFolder = useAppStore((s) => s.renameFolder);

  const existing = id ? folders.find((f) => f.id === id) : undefined;
  const [name, setName] = useState(existing?.name || '');
  const [busy, setBusy] = useState(false);

  async function handleSave() {
    const trimmed = name.trim();
    if (!trimmed) {
      toast.error('请填写分组名称');
      return;
    }
    setBusy(true);
    try {
      const ok = id ? await renameFolder(id, trimmed) : await createFolder(trimmed);
      if (ok) closeFolderModal();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog open onOpenChange={(o) => !o && closeFolderModal()}>
      <DialogContent className="max-w-sm">
        <DialogHeader>
          <DialogTitle>{existing ? '重命名分组' : '新建分组'}</DialogTitle>
        </DialogHeader>
        <div className="grid gap-1.5 px-5 py-4">
          <span className="text-xs font-medium text-muted-foreground">分组名称</span>
          <Input
            value={name}
            onChange={(e) => setName(e.target.value)}
            maxLength={128}
            placeholder="如：工作 / 个人"
            autoFocus
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                e.preventDefault();
                void handleSave();
              }
            }}
          />
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={closeFolderModal}>
            取消
          </Button>
          <Button onClick={() => void handleSave()} disabled={busy}>
            {existing ? '保存' : '创建'}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
