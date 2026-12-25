import { addDaysStr, todayStr } from '@/lib/utils';
import type { Tag, Task, TodoList } from '@/types/api';

/** 冒烟测试固定数据：不依赖当前时间（日期基于 today 计算） */
const today = todayStr();

export const USE_TASK_FIXTURES: { lists: TodoList[]; tags: Tag[]; tasks: Task[] } = {
  lists: [{ id: 'list-1', name: '工作', icon: '💼', color: '#2564cf' }],
  tags: [{ id: 'tag-1', name: '紧急' }],
  tasks: [
    {
      id: 'task-1',
      title: '冒烟任务：整理周报',
      listId: 'list-1',
      dueDate: today,
      dueTime: '15:00',
      priority: 'HIGH',
      important: true,
      completed: false,
      deleted: false,
      purged: false,
      myDayDate: today,
      tagIds: ['tag-1'],
      updatedAt: '2026-12-23T00:00:00Z',
    },
    {
      id: 'task-2',
      title: '明天要交的方案',
      dueDate: addDaysStr(today, 1),
      priority: 'MEDIUM',
      completed: false,
      deleted: false,
      purged: false,
      tagIds: [],
      updatedAt: '2026-12-23T00:00:00Z',
    },
  ],
};
