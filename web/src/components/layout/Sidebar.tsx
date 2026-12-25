import { useEffect, useRef, useState } from 'react';
import {
  CalendarCheck,
  CalendarDays,
  CheckCircle2,
  ChevronDown,
  Folder,
  FolderPlus,
  Hash,
  Inbox,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  Settings,
  Star,
  Sun,
  Timer,
  Trash2,
  X,
  CircleCheckBig,
  type LucideIcon,
} from 'lucide-react';
import { Input } from '@/components/ui/input';
import { ScrollArea } from '@/components/ui/scroll-area';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { cn, fmtTime } from '@/lib/utils';
import {
  countsOf,
  hasSearchFilters,
  liveTasks,
  useAppStore,
} from '@/store/useAppStore';

function NavItem({
  view,
  icon: Icon,
  label,
  count,
  activeView,
  onSelect,
}: {
  view: string;
  icon: LucideIcon;
  label: string;
  count?: number;
  activeView: string;
  onSelect: (view: string) => void;
}) {
  const active = activeView === view;
  return (
    <button
      type="button"
      onClick={() => onSelect(view)}
      aria-current={active ? 'page' : undefined}
      className={cn(
        'group flex w-full items-center gap-2.5 rounded-md px-2.5 py-1.5 text-left text-[13px] transition-colors',
        active
          ? 'bg-accent font-medium text-accent-foreground'
          : 'text-sidebar-foreground/80 hover:bg-accent/60 hover:text-foreground',
      )}
    >
      <Icon className="h-4 w-4 shrink-0" />
      <span className="flex-1 truncate">{label}</span>
      {count ? (
        <span className="rounded-full px-1.5 text-[11px] tabular-nums text-muted-foreground">{count}</span>
      ) : null}
    </button>
  );
}

export function Sidebar({ onNavigate }: { onNavigate?: () => void }) {
  const view = useAppStore((s) => s.view);
  const feature = useAppStore((s) => s.feature);
  const lists = useAppStore((s) => s.lists);
  const folders = useAppStore((s) => s.folders);
  const tags = useAppStore((s) => s.tags);
  const tasks = useAppStore((s) => s.tasks);
  const user = useAppStore((s) => s.user);
  const sync = useAppStore((s) => s.sync);
  const search = useAppStore((s) => s.search);
  const setView = useAppStore((s) => s.setView);
  const setFeature = useAppStore((s) => s.setFeature);
  const patchSearch = useAppStore((s) => s.patchSearch);
  const syncNow = useAppStore((s) => s.syncNow);
  const openSettings = useAppStore((s) => s.openSettings);
  const openListModal = useAppStore((s) => s.openListModal);
  const openFolderModal = useAppStore((s) => s.openFolderModal);
  const setTagModalOpen = useAppStore((s) => s.setTagModalOpen);
  const deleteFolder = useAppStore((s) => s.deleteFolder);

  const [keyword, setKeyword] = useState(search.keyword);
  const [collapsedFolders, setCollapsedFolders] = useState<Record<string, boolean>>({});
  const [tagsCollapsed, setTagsCollapsed] = useState(false);
  const searchTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  // store 关键字被外部清空时同步输入框
  useEffect(() => {
    if (search.keyword !== keyword && !view.startsWith('search:')) setKeyword(search.keyword);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search.keyword]);

  const counts = countsOf({ tasks });
  const live = liveTasks(tasks);
  const visibleFolders = folders
    .filter((f) => !f.deleted)
    .sort(
      (a, b) =>
        (a.sortOrder ?? 1e9) - (b.sortOrder ?? 1e9) ||
        (a.createdAt || '').localeCompare(b.createdAt || ''),
    );
  const visibleLists = lists.filter((l) => !l.deleted);
  const visibleTags = tags.filter((g) => !g.deleted);
  const ungrouped = visibleLists.filter(
    (l) => !l.folderId || !visibleFolders.some((f) => f.id === l.folderId),
  );

  function go(nextView: string) {
    clearTimeout(searchTimer.current || undefined);
    setView(nextView);
    onNavigate?.();
    if (nextView === 'calendar') {
      // 保留现有排序偏好，不强改
    }
  }

  function runSearch(kwValue?: string) {
    const kw = (kwValue ?? keyword).trim();
    patchSearch({ keyword: kw });
    if (!kw && !hasSearchFilters(search)) {
      go('myday');
      return;
    }
    setView('search:' + kw);
    onNavigate?.();
  }

  function handleInput(value: string) {
    setKeyword(value);
    clearTimeout(searchTimer.current || undefined);
    searchTimer.current = setTimeout(() => {
      const kw = value.trim();
      if (!kw && !hasSearchFilters(useAppStore.getState().search)) return;
      patchSearch({ keyword: kw });
      setView('search:' + kw);
    }, 350);
  }

  async function handleDeleteFolder(id: string, name: string) {
    const ok = await confirmDialog({
      title: `删除分组“${name}”？`,
      description: '组内清单将变为未分组，不会删除清单与任务。',
      danger: true,
      confirmLabel: '删除',
    });
    if (ok) await deleteFolder(id);
  }

  const syncDotClass =
    sync.status === 'ok'
      ? 'bg-emerald-500'
      : sync.status === 'syncing'
        ? 'bg-primary animate-pulse'
        : sync.status === 'offline'
          ? 'bg-amber-500'
          : 'bg-muted-foreground/40';
  const syncText =
    sync.status === 'syncing'
      ? '同步中…'
      : sync.status === 'offline'
        ? '离线（等待网络）'
        : sync.status === 'ok'
          ? `已同步 ${fmtTime(sync.lastSync)}`
          : '等待同步…';

  return (
    <aside className="flex h-full w-[268px] shrink-0 flex-col border-r bg-sidebar text-sidebar-foreground">
      {/* 品牌 */}
      <div className="flex h-14 items-center gap-2 px-4 text-[15px] font-semibold">
        <span className="text-xl leading-none">🍁</span>
        <span>枫哥待办</span>
      </div>

      {/* 搜索 */}
      <div className="px-3 pb-2">
        <div className="relative">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-foreground" />
          <Input
            type="search"
            value={keyword}
            onChange={(e) => handleInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                clearTimeout(searchTimer.current || undefined);
                runSearch();
              }
              if (e.key === 'Escape') e.currentTarget.blur();
            }}
            placeholder="搜索标题和备注（回车）"
            aria-label="搜索任务标题和备注"
            className="h-8 bg-background/70 pl-8 text-[13px]"
          />
        </div>
      </div>

      <ScrollArea className="min-h-0 flex-1">
        <div className="flex flex-col gap-4 px-2 pb-3">
          {/* 智能列表 */}
          <nav className="flex flex-col gap-0.5" aria-label="智能列表">
            <NavItem view="myday" icon={Sun} label="我的一天" count={counts.myday} activeView={feature ? '' : view} onSelect={go} />
            <NavItem view="important" icon={Star} label="重要" count={counts.important} activeView={feature ? '' : view} onSelect={go} />
            <NavItem view="planned" icon={CalendarCheck} label="已计划" activeView={feature ? '' : view} onSelect={go} />
            <NavItem view="all" icon={Inbox} label="所有任务" activeView={feature ? '' : view} onSelect={go} />
            <div className="my-1.5 h-px bg-border/70" />
            <NavItem view="calendar" icon={CalendarDays} label="日历" activeView={feature ? '' : view} onSelect={go} />
          </nav>

          {/* 效率 */}
          <div>
            <div className="mb-1 px-2.5 text-[11px] font-medium uppercase tracking-wide text-muted-foreground">
              效率
            </div>
            <nav className="flex flex-col gap-0.5" aria-label="效率">
              {[
                { key: 'focus' as const, icon: Timer, label: '专注' },
                { key: 'habits' as const, icon: CircleCheckBig, label: '习惯' },
              ].map(({ key, icon: Icon, label }) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => {
                    setFeature(feature === key ? null : key);
                    onNavigate?.();
                  }}
                  aria-current={feature === key ? 'page' : undefined}
                  className={cn(
                    'flex w-full items-center gap-2.5 rounded-md px-2.5 py-1.5 text-left text-[13px] transition-colors',
                    feature === key
                      ? 'bg-accent font-medium text-accent-foreground'
                      : 'text-sidebar-foreground/80 hover:bg-accent/60 hover:text-foreground',
                  )}
                >
                  <Icon className="h-4 w-4" />
                  <span>{label}</span>
                </button>
              ))}
            </nav>
          </div>

          {/* 清单 */}
          <div>
            <div className="mb-1 flex items-center justify-between px-2.5">
              <span className="text-[11px] font-medium uppercase tracking-wide text-muted-foreground">清单</span>
              <span className="flex items-center gap-0.5">
                <button
                  type="button"
                  title="新建分组"
                  aria-label="新建分组"
                  onClick={() => openFolderModal(null)}
                  className="rounded p-1 text-muted-foreground transition hover:bg-accent hover:text-foreground"
                >
                  <FolderPlus className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  title="新建清单"
                  aria-label="新建清单"
                  onClick={() => openListModal(null)}
                  className="rounded p-1 text-muted-foreground transition hover:bg-accent hover:text-foreground"
                >
                  <Plus className="h-3.5 w-3.5" />
                </button>
              </span>
            </div>

            {visibleFolders.map((f) => {
              const folderLists = visibleLists.filter((l) => l.folderId === f.id);
              const collapsed = !!collapsedFolders[f.id];
              return (
                <div key={f.id} className="mb-1">
                  <div className="group flex items-center rounded-md px-1.5 py-1 text-[12px] font-medium text-muted-foreground">
                    <button
                      type="button"
                      className="flex flex-1 items-center gap-1.5 text-left hover:text-foreground"
                      onClick={() => setCollapsedFolders((s) => ({ ...s, [f.id]: !s[f.id] }))}
                      title="折叠/展开分组"
                    >
                      <ChevronDown className={cn('h-3.5 w-3.5 transition-transform', collapsed && '-rotate-90')} />
                      <Folder className="h-3.5 w-3.5" />
                      <span className="truncate">{f.name}</span>
                    </button>
                    <button
                      type="button"
                      title="重命名分组"
                      aria-label="重命名分组"
                      onClick={() => openFolderModal(f.id)}
                      className="rounded p-0.5 opacity-0 transition hover:bg-accent hover:text-foreground group-hover:opacity-100 focus:opacity-100"
                    >
                      <Pencil className="h-3 w-3" />
                    </button>
                    <button
                      type="button"
                      title="删除分组"
                      aria-label="删除分组"
                      onClick={() => void handleDeleteFolder(f.id, f.name)}
                      className="rounded p-0.5 opacity-0 transition hover:bg-accent hover:text-destructive group-hover:opacity-100 focus:opacity-100"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  </div>
                  {!collapsed && (
                    <div className="flex flex-col gap-0.5 pl-2">
                      {folderLists.length === 0 ? (
                        <div className="px-2.5 py-1 text-[11px] text-muted-foreground/70">空分组</div>
                      ) : (
                        folderLists.map((l) => renderListRow(l))
                      )}
                    </div>
                  )}
                </div>
              );
            })}

            {ungrouped.length > 0 && (
              <div className="mb-1">
                {visibleFolders.length > 0 && (
                  <div className="flex items-center gap-1.5 px-2.5 py-1 text-[12px] font-medium text-muted-foreground">
                    <ChevronDown className="h-3.5 w-3.5" />
                    未分组
                  </div>
                )}
                <div className="flex flex-col gap-0.5">
                  {ungrouped.map((l) => renderListRow(l))}
                </div>
              </div>
            )}

            {visibleLists.length === 0 && (
              <div className="px-2.5 py-1.5 text-[12px] text-muted-foreground/80">暂无清单，点击 ＋ 新建</div>
            )}
          </div>

          {/* 标签 */}
          <div>
            <div className="mb-1 flex items-center justify-between px-2.5">
              <button
                type="button"
                className="flex items-center gap-1 text-[11px] font-medium uppercase tracking-wide text-muted-foreground hover:text-foreground"
                onClick={() => setTagsCollapsed((v) => !v)}
                aria-expanded={!tagsCollapsed}
              >
                <ChevronDown className={cn('h-3.5 w-3.5 transition-transform', tagsCollapsed && '-rotate-90')} />
                标签
              </button>
              <button
                type="button"
                title="管理标签"
                aria-label="管理标签"
                onClick={() => setTagModalOpen(true)}
                className="rounded p-1 text-muted-foreground transition hover:bg-accent hover:text-foreground"
              >
                <Pencil className="h-3.5 w-3.5" />
              </button>
            </div>
            {!tagsCollapsed && (
              <nav className="flex flex-col gap-0.5" aria-label="标签">
                {visibleTags.length === 0 ? (
                  <div className="px-2.5 py-1 text-[12px] text-muted-foreground/80">暂无标签，点击铅笔新建</div>
                ) : (
                  visibleTags.map((g) => {
                    const n = live.filter((t) => !t.completed && (t.tagIds || []).includes(g.id)).length;
                    return (
                      <NavItem
                        key={g.id}
                        view={'tag:' + g.id}
                        icon={Hash}
                        label={g.name}
                        count={n}
                        activeView={feature ? '' : view}
                        onSelect={go}
                      />
                    );
                  })
                )}
              </nav>
            )}
          </div>
        </div>
      </ScrollArea>

      {/* 底部：已完成 / 回收站 */}
      <nav className="flex flex-col gap-0.5 border-t px-2 py-2" aria-label="归档">
        <NavItem view="completed" icon={CheckCircle2} label="已完成" count={counts.completed} activeView={feature ? '' : view} onSelect={go} />
        <NavItem view="trash" icon={Trash2} label="回收站" count={counts.trash} activeView={feature ? '' : view} onSelect={go} />
      </nav>

      {/* 底部：同步状态 + 用户 */}
      <div className="border-t px-3 py-2.5">
        <div className="mb-2 flex items-center gap-2 text-[11px] text-muted-foreground">
          <span className={cn('h-2 w-2 shrink-0 rounded-full', syncDotClass)} />
          <span className="flex-1 truncate">{syncText}</span>
          <button
            type="button"
            title="立即同步"
            aria-label="立即同步"
            disabled={sync.syncing}
            onClick={() => void syncNow(true)}
            className="rounded p-1 transition hover:bg-accent hover:text-foreground disabled:opacity-50"
          >
            <RefreshCw className={cn('h-3.5 w-3.5', sync.syncing && 'animate-spin')} />
          </button>
        </div>
        <div className="flex items-center gap-2">
          <span className="flex h-8 w-8 items-center justify-center rounded-full bg-primary/12 text-sm font-semibold text-primary">
            {(user?.displayName || '·').trim().charAt(0).toUpperCase() || '·'}
          </span>
          <span className="flex-1 truncate text-[13px] font-medium">{user?.displayName || ''}</span>
          <button
            type="button"
            title="设置"
            aria-label="设置"
            onClick={() => openSettings('appearance')}
            className="rounded-md p-1.5 text-muted-foreground transition hover:bg-accent hover:text-foreground"
          >
            <Settings className="h-4 w-4" />
          </button>
        </div>
      </div>
    </aside>
  );

  function renderListRow(l: (typeof visibleLists)[number]) {
    const active = !feature && view === 'list:' + l.id;
    const n = live.filter((t) => t.listId === l.id && !t.completed).length;
    return (
      <div
        key={l.id}
        className={cn(
          'group flex items-center gap-0.5 rounded-md pr-1 transition-colors',
          active ? 'bg-accent text-accent-foreground' : 'hover:bg-accent/60',
        )}
      >
        <button
          type="button"
          onClick={() => go('list:' + l.id)}
          aria-current={active ? 'page' : undefined}
          className="flex min-w-0 flex-1 items-center gap-2 px-2.5 py-1.5 text-left text-[13px]"
        >
          <span className="w-4 shrink-0 text-center text-sm leading-none">{l.icon || '📋'}</span>
          <span className={cn('flex-1 truncate', active && 'font-medium')}>{l.name}</span>
          {n ? <span className="text-[11px] tabular-nums text-muted-foreground">{n}</span> : null}
        </button>
        <button
          type="button"
          title="编辑清单"
          aria-label={`编辑清单 ${l.name}`}
          onClick={(e) => {
            e.stopPropagation();
            openListModal(l.id);
          }}
          className="rounded p-1 text-muted-foreground opacity-0 transition hover:bg-background/60 hover:text-foreground group-hover:opacity-100 focus:opacity-100"
        >
          <Pencil className="h-3.5 w-3.5" />
        </button>
      </div>
    );
  }
}

