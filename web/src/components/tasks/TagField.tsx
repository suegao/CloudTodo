import { useState } from 'react';
import { Check, Hash, Plus, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover';
import { cn } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';

interface TagFieldProps {
  selected: string[];
  onChange: (next: string[]) => void;
  /** 紧凑模式（弹窗内使用） */
  compact?: boolean;
}

/** 标签选择器：勾选已有标签 / 移除 / 浮层内新建并自动勾选（与旧版 #tag-picker 对齐） */
export function TagField({ selected, onChange, compact }: TagFieldProps) {
  const tags = useAppStore((s) => s.tags);
  const createTag = useAppStore((s) => s.createTag);
  const [open, setOpen] = useState(false);
  const [newName, setNewName] = useState('');

  const visible = tags.filter((g) => !g.deleted);
  const selectedVisible = selected
    .map((id) => tags.find((g) => g.id === id && !g.deleted))
    .filter((g): g is NonNullable<typeof g> => !!g);

  function toggle(id: string) {
    onChange(selected.includes(id) ? selected.filter((x) => x !== id) : [...selected, id]);
  }

  async function handleCreate() {
    const name = newName.trim();
    if (!name) return;
    const tag = await createTag(name);
    if (!tag) return;
    setNewName('');
    if (!selected.includes(tag.id)) onChange([...selected, tag.id]);
  }

  return (
    <div className="flex flex-wrap items-center gap-1.5">
      {selectedVisible.length === 0 ? (
        <span className="text-xs text-muted-foreground">暂无标签</span>
      ) : (
        selectedVisible.map((g) => (
          <span
            key={g.id}
            className="inline-flex items-center gap-1 rounded-full border border-primary/25 bg-primary/8 px-2 py-0.5 text-xs text-primary"
          >
            <Hash className="h-3 w-3" />
            {g.name}
            <button
              type="button"
              title="移除标签"
              aria-label={`移除标签 ${g.name}`}
              onClick={() => toggle(g.id)}
              className="rounded-full p-0.5 transition hover:bg-primary/15"
            >
              <X className="h-3 w-3" />
            </button>
          </span>
        ))
      )}
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger asChild>
          <Button
            type="button"
            variant="outline"
            size="sm"
            className={cn('h-7 gap-1 px-2 text-xs', compact && 'h-6')}
          >
            <Plus className="h-3 w-3" />
            添加标签
          </Button>
        </PopoverTrigger>
        <PopoverContent className="w-64 p-2" align="start">
          <div className="mb-1.5 px-1 text-xs font-medium text-muted-foreground">选择标签</div>
          <div className="flex max-h-56 flex-col gap-0.5 overflow-y-auto">
            {visible.length === 0 ? (
              <div className="px-1 py-2 text-xs text-muted-foreground">还没有标签，先在下方新建</div>
            ) : (
              visible.map((g) => {
                const on = selected.includes(g.id);
                return (
                  <button
                    key={g.id}
                    type="button"
                    aria-pressed={on}
                    onClick={() => toggle(g.id)}
                    className={cn(
                      'flex items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm transition hover:bg-accent',
                      on && 'bg-accent/70 font-medium',
                    )}
                  >
                    <span
                      className={cn(
                        'flex h-4 w-4 items-center justify-center rounded border',
                        on ? 'border-primary bg-primary text-primary-foreground' : 'border-input',
                      )}
                    >
                      {on && <Check className="h-3 w-3" strokeWidth={3} />}
                    </span>
                    <span className="truncate">{g.name}</span>
                  </button>
                );
              })
            )}
          </div>
          <div className="mt-2 flex items-center gap-1.5 border-t pt-2">
            <Input
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault();
                  void handleCreate();
                }
              }}
              maxLength={64}
              placeholder="新建标签，回车确认"
              className="h-8 text-xs"
            />
            <Button type="button" size="sm" className="h-8 shrink-0 px-2.5" onClick={() => void handleCreate()}>
              新建
            </Button>
          </div>
        </PopoverContent>
      </Popover>
    </div>
  );
}
