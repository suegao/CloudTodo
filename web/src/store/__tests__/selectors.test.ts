import { describe, expect, it } from 'vitest';
import { applySyncData, countsOf, liveTasks, matchesSearch, suggestionsOf, tasksOfView, type SearchFilters } from '@/store/useAppStore';
import type { Task, TodoList } from '@/types/api';
import { addDaysStr, todayStr } from '@/lib/utils';

const EMPTY_SEARCH: SearchFilters = {
  keyword: '',
  completed: '',
  listId: '',
  tagId: '',
  priority: '',
  from: '',
  to: '',
};

function task(overrides: Partial<Task>): Task {
  return {
    id: overrides.id || Math.random().toString(36).slice(2),
    title: '任务',
    completed: false,
    deleted: false,
    purged: false,
    important: false,
    priority: 'NONE',
    tagIds: [],
    ...overrides,
  };
}

describe('store 选择器与同步归并', () => {
  const today = todayStr();
  const tasks: Task[] = [
    task({ id: 'a', title: '逾期任务', dueDate: addDaysStr(today, -1) }),
    task({ id: 'b', title: '今天任务', myDayDate: today }),
    task({ id: 'c', title: '明天任务', dueDate: addDaysStr(today, 1) }),
    task({ id: 'd', title: '高优先级', priority: 'HIGH' }),
    task({ id: 'e', title: '已完成', completed: true, dueDate: today }),
    task({ id: 'f', title: '已删除', deleted: true }),
    task({ id: 'g', title: '已清除', deleted: true, purged: true }),
    task({ id: 'h', title: '带标签', tagIds: ['t1'] }),
  ];

  it('liveTasks 过滤软删除与彻底清除', () => {
    expect(liveTasks(tasks).map((t) => t.id).sort()).toEqual(['a', 'b', 'c', 'd', 'e', 'h']);
  });

  it('我的一天包含 myDayDate<=今天 与 dueDate<=今天', () => {
    const result = tasksOfView({ tasks, view: 'myday', search: EMPTY_SEARCH, sort: 'smart' });
    expect(result.map((t) => t.id).sort()).toEqual(['a', 'b', 'e']);
  });

  it('重要视图按 priority=HIGH（含 important 兼容）', () => {
    const result = tasksOfView({ tasks, view: 'important', search: EMPTY_SEARCH, sort: 'smart' });
    expect(result.map((t) => t.id)).toContain('d');
  });

  it('搜索视图支持关键字 / 标签 / 优先级 / 日期 / 完成状态筛选', () => {
    const byKeyword = tasksOfView({
      tasks,
      view: 'search:x',
      search: { ...EMPTY_SEARCH, keyword: '高优先级' },
      sort: 'smart',
    });
    expect(byKeyword.map((t) => t.id)).toEqual(['d']);

    const byTag = tasksOfView({ tasks, view: 'search:', search: { ...EMPTY_SEARCH, tagId: 't1' }, sort: 'smart' });
    expect(byTag.map((t) => t.id)).toEqual(['h']);

    const byPriority = tasksOfView({
      tasks,
      view: 'search:',
      search: { ...EMPTY_SEARCH, priority: '3' },
      sort: 'smart',
    });
    expect(byPriority.map((t) => t.id)).toEqual(['d']);

    const byRange = tasksOfView({
      tasks,
      view: 'search:',
      search: { ...EMPTY_SEARCH, from: addDaysStr(today, 1), to: addDaysStr(today, 1) },
      sort: 'smart',
    });
    expect(byRange.map((t) => t.id)).toEqual(['c']);

    const byCompleted = tasksOfView({
      tasks,
      view: 'search:',
      search: { ...EMPTY_SEARCH, completed: 'true' },
      sort: 'smart',
    });
    expect(byCompleted.map((t) => t.id)).toEqual(['e']);
  });

  it('回收站只显示 deleted && !purged', () => {
    const result = tasksOfView({ tasks, view: 'trash', search: EMPTY_SEARCH, sort: 'smart' });
    expect(result.map((t) => t.id)).toEqual(['f']);
  });

  it('计数与建议区口径', () => {
    const counts = countsOf({ tasks });
    expect(counts.trash).toBe(1);
    expect(counts.completed).toBe(1);
    expect(counts.important).toBe(1);
    expect(counts.myday).toBe(2);
    const suggestions = suggestionsOf(tasks).map((t) => t.id);
    expect(suggestions).toContain('d');
    expect(suggestions).toContain('a');
    expect(suggestions).not.toContain('b');
  });

  it('matchesSearch 关键字同时匹配标题与备注', () => {
    const t = task({ title: '周报', notes: '包含 KPI 汇总' });
    expect(matchesSearch(t, { ...EMPTY_SEARCH, keyword: 'kpi' })).toBe(true);
    expect(matchesSearch(t, { ...EMPTY_SEARCH, keyword: '周报' })).toBe(true);
    expect(matchesSearch(t, { ...EMPTY_SEARCH, keyword: '无关' })).toBe(false);
  });

  it('applySyncData：LWW 不接受更旧的 updatedAt，并删除已删除标签', () => {
    const list: TodoList = { id: 'l1', name: '清单', updatedAt: '2026-12-01T10:00:00Z' };
    const tag = { id: 'tg', name: '标签', updatedAt: '2026-12-01T10:00:00Z' };
    const base = {
      lists: [list],
      folders: [],
      tags: [tag],
      tasks: [task({ id: 'x', title: '旧标题', updatedAt: '2026-12-01T10:00:00Z' })],
      steps: [],
      attachments: [],
      habits: [],
      habitCheckins: [],
      focusSessions: [],
      search: EMPTY_SEARCH,
    };

    const merged = applySyncData(base, {
      serverTime: '2026-12-02T00:00:00Z',
      lists: [{ id: 'l1', name: '更旧的名字', updatedAt: '2026-11-01T00:00:00Z' }],
      tags: [{ id: 'tg', name: '标签', deleted: true, updatedAt: '2026-12-02T00:00:00Z' }],
      tasks: [
        {
          id: 'x',
          title: '新标题',
          deleted: false,
          purged: false,
          updatedAt: '2026-12-02T00:00:00Z',
          steps: [{ id: 's1', taskId: 'x', title: '步骤', completed: false, deleted: false }],
        },
      ],
    });

    expect(merged.lists?.[0].name).toBe('清单');
    expect(merged.tags).toEqual([]);
    expect(merged.tasks?.find((t) => t.id === 'x')?.title).toBe('新标题');
    expect(merged.steps?.map((s) => s.id)).toEqual(['s1']);
  });

  it('applySyncData：软删除步骤从本地移除', () => {
    const base = {
      lists: [],
      folders: [],
      tags: [],
      tasks: [],
      steps: [{ id: 's1', taskId: 't', title: '步骤', completed: false }],
      attachments: [],
      habits: [],
      habitCheckins: [],
      focusSessions: [],
      search: EMPTY_SEARCH,
    };
    const merged = applySyncData(base, {
      serverTime: '2026-12-02T00:00:00Z',
      steps: [{ id: 's1', taskId: 't', title: '步骤', completed: false, deleted: true }],
    });
    expect(merged.steps).toEqual([]);
  });
});
