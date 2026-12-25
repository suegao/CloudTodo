import { ArrowUpDown, Calendar, Clock, Monitor, Moon, MoveVertical, Sparkles, Star, Sun, Trash2, Type, X } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Input } from '@/components/ui/input';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { cn, SORT_LABELS, type SortKey } from '@/lib/utils';
import { useAppStore } from '@/store/useAppStore';

const SORT_ITEMS: Array<{ key: SortKey; icon: typeof Sparkles }> = [
  { key: 'smart', icon: Sparkles },
  { key: 'due', icon: Calendar },
  { key: 'importance', icon: Star },
  { key: 'alpha', icon: Type },
  { key: 'created', icon: Clock },
  { key: 'manual', icon: MoveVertical },
];

const THEME_CYCLE = [
  { key: 'auto', label: '跟随系统', icon: Monitor },
  { key: 'light', label: '浅色', icon: Sun },
  { key: 'dark', label: '深色', icon: Moon },
] as const;

export function TopBar({ title, subtitle }: { title: string; subtitle: string }) {
  const view = useAppStore((s) => s.view);
  const sort = useAppStore((s) => s.sort);
  const searchCompleted = useAppStore((s) => s.search.completed);
  const prefs = useAppStore((s) => s.prefs);
  const setSort = useAppStore((s) => s.setSort);
  const patchSearch = useAppStore((s) => s.patchSearch);
  const setPrefs = useAppStore((s) => s.setPrefs);
  const clearCompleted = useAppStore((s) => s.clearCompleted);
  const emptyTrash = useAppStore((s) => s.emptyTrash);
  const trashCount = useAppStore((s) => s.tasks.filter((t) => t.deleted && !t.purged).length);

  const themeMeta = THEME_CYCLE.find((m) => m.key === prefs.themeMode) || THEME_CYCLE[0];
  const ThemeIcon = themeMeta.icon;

  function cycleTheme() {
    const idx = THEME_CYCLE.findIndex((m) => m.key === prefs.themeMode);
    const next = THEME_CYCLE[(idx + 1) % THEME_CYCLE.length];
    setPrefs({ themeMode: next.key });
    toast(`主题已切换为「${next.label}」`);
  }

  async function handleClearCompleted() {
    const ok = await confirmDialog({
      title: '清除已完成任务？',
      description: '确定清除所有已完成任务吗？（会进入回收站）',
      confirmLabel: '清除',
      danger: true,
    });
    if (ok) await clearCompleted();
  }

  const chips: Array<{ value: '' | 'false' | 'true'; label: string }> = [
    { value: '', label: '全部' },
    { value: 'false', label: '未完成' },
    { value: 'true', label: '已完成' },
  ];

  return (
    <header className="flex flex-wrap items-center gap-x-4 gap-y-2 border-b bg-background/85 px-5 py-3 backdrop-blur sm:px-7">
      <div className="min-w-0 flex-1">
        <h1 className="truncate text-xl font-semibold tracking-tight">{title}</h1>
        <p className="mt-0.5 truncate text-xs text-muted-foreground">{subtitle}</p>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {/* 排序 */}
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button variant="outline" size="sm" className="gap-1.5">
              <ArrowUpDown className="h-3.5 w-3.5" />
              <span className="text-xs">{SORT_LABELS[sort] || '智能'}</span>
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" className="w-44">
            <DropdownMenuLabel>排序方式</DropdownMenuLabel>
            <DropdownMenuRadioGroup value={sort} onValueChange={(v) => setSort(v as SortKey)}>
              {SORT_ITEMS.map(({ key, icon: Icon }) => (
                <DropdownMenuRadioItem key={key} value={key}>
                  <Icon className="h-4 w-4 text-muted-foreground" />
                  {SORT_LABELS[key]}
                </DropdownMenuRadioItem>
              ))}
            </DropdownMenuRadioGroup>
          </DropdownMenuContent>
        </DropdownMenu>

        {/* 完成状态筛选 */}
        <div className="inline-flex items-center rounded-lg bg-muted p-0.5" role="group" aria-label="完成状态筛选">
          {chips.map((c) => (
            <button
              key={c.value || 'all'}
              type="button"
              aria-pressed={searchCompleted === c.value}
              onClick={() => patchSearch({ completed: c.value })}
              className={cn(
                'rounded-md px-2.5 py-1 text-xs font-medium transition',
                searchCompleted === c.value
                  ? 'bg-background text-foreground shadow-sm'
                  : 'text-muted-foreground hover:text-foreground',
              )}
            >
              {c.label}
            </button>
          ))}
        </div>

        <Button
          variant="ghost"
          size="icon"
          onClick={cycleTheme}
          title={`主题：${themeMeta.label}（点击切换：跟随系统 → 浅色 → 深色）`}
          aria-label="切换主题"
        >
          <ThemeIcon className="h-4 w-4" />
        </Button>

        {view === 'completed' && (
          <Button variant="ghost" size="sm" className="text-destructive hover:text-destructive" onClick={() => void handleClearCompleted()}>
            <Trash2 className="h-3.5 w-3.5" />
            清除已完成
          </Button>
        )}

        {view === 'trash' && trashCount > 0 && (
          <Button
            variant="ghost"
            size="sm"
            className="text-destructive hover:text-destructive"
            onClick={() => {
              void (async () => {
                const ok = await confirmDialog({
                  title: '清空回收站？',
                  description: `将彻底删除 ${trashCount} 个任务及其步骤、附件，且无法恢复。`,
                  confirmLabel: '清空',
                  danger: true,
                });
                if (ok) await emptyTrash();
              })();
            }}
          >
            <Trash2 className="h-3.5 w-3.5" />
            清空回收站
          </Button>
        )}
      </div>
    </header>
  );
}

/** 搜索与多维筛选（仅搜索视图展示）：清单 / 标签 / 优先级 / 日期范围 / 完成状态 */
export function SearchFilterBar() {
  const view = useAppStore((s) => s.view);
  const search = useAppStore((s) => s.search);
  const lists = useAppStore((s) => s.lists);
  const tags = useAppStore((s) => s.tags);
  const setView = useAppStore((s) => s.setView);
  const patchSearch = useAppStore((s) => s.patchSearch);

  if (!view.startsWith('search:')) return null;

  const visibleLists = lists.filter((l) => !l.deleted);
  const visibleTags = tags.filter((g) => !g.deleted);

  function patch(p: Partial<typeof search>) {
    if (p.from !== undefined || p.to !== undefined) {
      const from = p.from !== undefined ? p.from : search.from;
      const to = p.to !== undefined ? p.to : search.to;
      if (from && to && from > to) {
        toast.error('开始日期不能晚于结束日期');
        return;
      }
    }
    patchSearch(p);
  }

  function clearAll() {
    patchSearch({ keyword: '', listId: '', tagId: '', priority: '', from: '', to: '', completed: '' });
    setView('myday');
  }

  const hasAny = !!(search.listId || search.tagId || search.priority !== '' || search.from || search.to || search.completed);

  return (
    <div
      className="flex flex-wrap items-end gap-3 border-b bg-muted/30 px-5 py-3 sm:px-7"
      role="region"
      aria-label="搜索筛选"
    >
      <span className="pb-2 text-xs font-medium text-muted-foreground">筛选</span>

      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>清单</span>
        <Select value={search.listId || '__all__'} onValueChange={(v) => patch({ listId: v === '__all__' ? '' : v })}>
          <SelectTrigger className="h-8 w-36 text-xs">
            <SelectValue placeholder="全部清单" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="__all__">全部清单</SelectItem>
            {visibleLists.map((l) => (
              <SelectItem key={l.id} value={l.id}>
                {l.icon || '📄'} {l.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </label>

      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>标签</span>
        <Select value={search.tagId || '__all__'} onValueChange={(v) => patch({ tagId: v === '__all__' ? '' : v })}>
          <SelectTrigger className="h-8 w-32 text-xs">
            <SelectValue placeholder="全部标签" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="__all__">全部标签</SelectItem>
            {visibleTags.map((g) => (
              <SelectItem key={g.id} value={g.id}>
                # {g.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </label>

      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>优先级</span>
        <Select value={search.priority || '__all__'} onValueChange={(v) => patch({ priority: v === '__all__' ? '' : v })}>
          <SelectTrigger className="h-8 w-28 text-xs">
            <SelectValue placeholder="全部优先级" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="__all__">全部优先级</SelectItem>
            <SelectItem value="0">无</SelectItem>
            <SelectItem value="1">低</SelectItem>
            <SelectItem value="2">中</SelectItem>
            <SelectItem value="3">高</SelectItem>
          </SelectContent>
        </Select>
      </label>

      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>开始日期</span>
        <Input type="date" value={search.from} onChange={(e) => patch({ from: e.target.value })} className="h-8 w-36 text-xs" />
      </label>
      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>结束日期</span>
        <Input type="date" value={search.to} onChange={(e) => patch({ to: e.target.value })} className="h-8 w-36 text-xs" />
      </label>

      <label className="flex flex-col gap-1 text-[11px] text-muted-foreground">
        <span>状态</span>
        <Select
          value={search.completed || '__all__'}
          onValueChange={(v) => patch({ completed: (v === '__all__' ? '' : v) as '' | 'false' | 'true' })}
        >
          <SelectTrigger className="h-8 w-28 text-xs">
            <SelectValue placeholder="全部状态" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="__all__">全部状态</SelectItem>
            <SelectItem value="false">未完成</SelectItem>
            <SelectItem value="true">已完成</SelectItem>
          </SelectContent>
        </Select>
      </label>

      <Button variant="ghost" size="sm" onClick={clearAll} disabled={!hasAny && !search.keyword} className="h-8">
        <X className="h-3.5 w-3.5" />
        {hasAny ? '清除筛选' : '返回我的一天'}
      </Button>
    </div>
  );
}
