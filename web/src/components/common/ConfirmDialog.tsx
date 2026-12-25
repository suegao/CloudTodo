import { create } from 'zustand';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

interface ConfirmOptions {
  title: string;
  description?: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
}

interface ConfirmState {
  open: boolean;
  options: ConfirmOptions | null;
  resolver: ((ok: boolean) => void) | null;
  ask: (options: ConfirmOptions) => Promise<boolean>;
  settle: (ok: boolean) => void;
}

const useConfirmStore = create<ConfirmState>((set, get) => ({
  open: false,
  options: null,
  resolver: null,
  ask: (options) =>
    new Promise<boolean>((resolve) => {
      // 若已有未决确认框，先按取消处理避免悬挂
      const prev = get().resolver;
      if (prev) prev(false);
      set({ open: true, options, resolver: resolve });
    }),
  settle: (ok) => {
    const resolver = get().resolver;
    set({ open: false, options: null, resolver: null });
    resolver?.(ok);
  },
}));

/** 全局确认框（替代原生 window.confirm，统一 shadcn Dialog 风格） */
export function confirmDialog(options: ConfirmOptions): Promise<boolean> {
  return useConfirmStore.getState().ask(options);
}

export function ConfirmDialogHost() {
  const open = useConfirmStore((s) => s.open);
  const options = useConfirmStore((s) => s.options);
  const settle = useConfirmStore((s) => s.settle);
  if (!options) return null;
  return (
    <Dialog open={open} onOpenChange={(v) => !v && settle(false)}>
      <DialogContent className="max-w-sm">
        <DialogHeader>
          <DialogTitle>{options.title}</DialogTitle>
          {options.description && <DialogDescription>{options.description}</DialogDescription>}
        </DialogHeader>
        <DialogFooter>
          <Button variant="outline" onClick={() => settle(false)}>
            {options.cancelLabel || '取消'}
          </Button>
          <Button
            variant={options.danger ? 'destructive' : 'default'}
            onClick={() => settle(true)}
            autoFocus
          >
            {options.confirmLabel || '确定'}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
