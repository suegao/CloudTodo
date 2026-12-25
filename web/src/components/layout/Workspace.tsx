import { useEffect, useRef, useState } from 'react';
import { Menu } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Sidebar } from '@/components/layout/Sidebar';
import { SearchFilterBar, TopBar } from '@/components/layout/TopBar';
import { QuickAdd } from '@/components/tasks/QuickAdd';
import { TaskList } from '@/components/tasks/TaskList';
import { TaskDetailPanel } from '@/components/tasks/TaskDetailPanel';
import { CalendarView } from '@/components/calendar/CalendarView';
import { FocusView } from '@/components/focus/FocusView';
import { HabitsView } from '@/components/habits/HabitsView';
import { CreateTaskModal } from '@/components/modals/CreateTaskModal';
import { ListModal } from '@/components/modals/ListModal';
import { FolderModal } from '@/components/modals/FolderModal';
import { TagManageModal } from '@/components/modals/TagManageModal';
import { SettingsModal } from '@/components/modals/SettingsModal';
import { BatchBar, BatchModal } from '@/components/modals/BatchBar';
import { ConfirmDialogHost } from '@/components/common/ConfirmDialog';
import {
  checkReminders,
  maybeSendDailySummary,
} from '@/lib/notifications';
import { todayStr } from '@/lib/utils';
import { tasksOfView, useAppStore, viewTitleText } from '@/store/useAppStore';
import { useFocusStore } from '@/store/useFocusStore';

/** 登录后的主工作区：侧边栏 + 主内容 + 右栏详情 + 全局弹窗与同步/提醒守护 */
export function Workspace() {
  const view = useAppStore((s) => s.view);
  const feature = useAppStore((s) => s.feature);
  const tasks = useAppStore((s) => s.tasks);
  const lists = useAppStore((s) => s.lists);
  const tags = useAppStore((s) => s.tags);
  const search = useAppStore((s) => s.search);
  const sort = useAppStore((s) => s.sort);
  const selectedTaskId = useAppStore((s) => s.selectedTaskId);
  const prefs = useAppStore((s) => s.prefs);
  const online = useAppStore((s) => s.online);
  const user = useAppStore((s) => s.user);

  const [sidebarOpen, setSidebarOpen] = useState(false);
  const notifiedRef = useRef<Set<string>>(new Set());

  const selectedTask = selectedTaskId ? tasks.find((t) => t.id === selectedTaskId) : undefined;
  const showDetail = !!selectedTask && !selectedTask.deleted && !selectedTask.purged && !feature;

  // 网络状态监听
  useEffect(() => {
    const onOnline = () => {
      useAppStore.getState().setOnline(true);
      if (useAppStore.getState().prefs.autoSync) void useAppStore.getState().syncNow();
      void useFocusStore.getState().flushOutbox();
    };
    const onOffline = () => {
      useAppStore.getState().setOnline(false);
      useAppStore.setState((s) => ({ sync: { ...s.sync, status: 'offline' } }));
    };
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  // 定期增量同步（30s）
  useEffect(() => {
    const timer = setInterval(() => {
      const st = useAppStore.getState();
      if (st.token && st.online && st.prefs.autoSync) void st.syncNow();
    }, 30000);
    return () => clearInterval(timer);
  }, []);

  // 番茄钟与 outbox 初始化（首次挂载）
  useEffect(() => {
    useFocusStore.getState().init();
  }, []);

  // 退出登录时清理专注状态（与旧版 cloudtodo:logout 行为一致）
  useEffect(() => {
    if (!user) {
      useFocusStore.getState().resetAll();
    }
  }, [user]);

  // 浏览器任务提醒 + 每日摘要（30s 轮询）
  useEffect(() => {
    const run = () => {
      const st = useAppStore.getState();
      const sound = st.prefs.notifySound;
      checkReminders(st.tasks, notifiedRef.current, sound);
      maybeSendDailySummary(st.tasks, st.prefs.notifySummary, sound);
    };
    run();
    const timer = setInterval(run, 30000);
    return () => clearInterval(timer);
  }, [prefs.notifySummary, prefs.notifySound]);

  // 标题与副标题
  let title = viewTitleText(view, lists, tags, search);
  let subtitle = '';
  if (feature === 'focus') {
    title = '专注';
    subtitle = '把注意力留给眼前的一件事';
  } else if (feature === 'habits') {
    title = '习惯';
    subtitle = '每天一点，持续发生';
  } else if (view === 'calendar') {
    subtitle = '月 / 周 / 日 / 议程视图 · 支持拖拽任务改期';
  } else {
    const viewTasks = tasksOfView({ tasks, view, search, sort });
    const open = viewTasks.filter((t) => !t.completed).length;
    const done = viewTasks.filter((t) => t.completed).length;
    if (view.startsWith('search:')) {
      subtitle = `找到 ${viewTasks.length} 个任务 · ${open} 个未完成`;
    } else {
      subtitle = `${open} 个未完成` + (done ? ` · ${done} 个已完成` : '') + (view === 'myday' ? ` · ${todayStr()}` : '');
    }
  }

  return (
    <div className="flex h-screen w-full overflow-hidden bg-background">
      {/* 侧边栏（移动端为抽屉） */}
      <div
        className={`fixed inset-y-0 left-0 z-50 transition-transform md:static md:z-auto md:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <Sidebar onNavigate={() => setSidebarOpen(false)} />
      </div>
      {sidebarOpen && (
        <button
          type="button"
          aria-label="关闭侧边栏"
          onClick={() => setSidebarOpen(false)}
          className="fixed inset-0 z-40 bg-black/40 md:hidden"
        />
      )}

      {/* 主内容 */}
      <div className="flex min-w-0 flex-1 flex-col">
        {feature === 'focus' ? (
          <FocusView />
        ) : feature === 'habits' ? (
          <HabitsView />
        ) : (
          <>
            {/* 移动端顶部菜单 */}
            <div className="flex items-center gap-2 border-b px-3 py-2 md:hidden">
              <Button variant="ghost" size="icon-sm" onClick={() => setSidebarOpen(true)} aria-label="打开侧边栏">
                <Menu className="h-4 w-4" />
              </Button>
              <span className="text-sm font-semibold">🍁 枫哥待办</span>
            </div>

            <TopBar title={title} subtitle={subtitle} />
            <SearchFilterBar />

            {view === 'calendar' ? (
              <main className="min-h-0 flex-1 overflow-y-auto px-5 py-4 sm:px-7">
                <CalendarView />
              </main>
            ) : (
              <>
                <QuickAdd />
                <main className="min-h-0 flex-1 overflow-y-auto px-5 pb-10 pt-4 sm:px-7">
                  <TaskList />
                </main>
              </>
            )}
          </>
        )}
      </div>

      {/* 右栏任务详情 */}
      {showDetail && <TaskDetailPanel />}

      {/* 全局浮层与弹窗 */}
      <BatchBar />
      <CreateTaskModal />
      <ListModal />
      <FolderModal />
      <TagManageModal />
      <BatchModal />
      <SettingsModal />
      <ConfirmDialogHost />

      {/* 离线状态提示条 */}
      {!online && (
        <div className="pointer-events-none fixed bottom-3 left-1/2 z-30 -translate-x-1/2 rounded-full border border-amber-500/40 bg-amber-500/10 px-3 py-1 text-xs text-amber-700 backdrop-blur dark:text-amber-300">
          离线中 · 网络恢复后将自动同步
        </div>
      )}
    </div>
  );
}
