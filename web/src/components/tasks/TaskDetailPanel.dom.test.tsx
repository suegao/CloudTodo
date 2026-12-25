// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act } from 'react-dom/test-utils';
import { createRoot, type Root } from 'react-dom/client';
import { createElement } from 'react';
import { TaskDetailPanel } from '@/components/tasks/TaskDetailPanel';
import { TaskItem } from '@/components/tasks/TaskItem';
import { useAppStore } from '@/store/useAppStore';
import { USE_TASK_FIXTURES } from '@/store/__tests__/fixtures';
import type { Task } from '@/types/api';

/**
 * 任务详情面板外部点击 / Escape 自动收起行为测试。
 * 覆盖外部点击收起、内部交互保持、拖选防误关、Radix Portal 白名单、
 * 任务触发元素平滑切换、失焦先保存再收起、Escape 与上层弹窗优先。
 */

const tasks = USE_TASK_FIXTURES.tasks as Task[];
const originalSaveTaskField = useAppStore.getState().saveTaskField;
const originalFetch = globalThis.fetch;

let container: HTMLDivElement;
let root: Root | null = null;
let extraNodes: HTMLElement[] = [];

function resetStore() {
  useAppStore.setState({
    token: 'fake-token',
    feature: null,
    lists: USE_TASK_FIXTURES.lists,
    tags: USE_TASK_FIXTURES.tags,
    tasks,
    steps: [],
    attachments: [],
    selectedTaskId: 'task-1',
    batchMode: false,
    selectedIds: [],
    saveTaskField: originalSaveTaskField,
  });
}

function appendOutside(tag = 'div', text = ''): HTMLElement {
  const el = document.createElement(tag);
  el.textContent = text;
  document.body.appendChild(el);
  extraNodes.push(el);
  return el;
}

function pointerDown(el: Element) {
  el.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, cancelable: true, button: 0 }));
}

function click(el: Element) {
  el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, button: 0 }));
}

async function outsideClick(el: Element) {
  await act(async () => {
    pointerDown(el);
    click(el);
  });
}

async function render(node: ReturnType<typeof createElement>) {
  await act(async () => {
    root = createRoot(container);
    root.render(node);
  });
}

function panel(): HTMLElement | null {
  return document.querySelector('aside[aria-label="任务详情"]');
}

beforeEach(() => {
  (globalThis as unknown as { IS_REACT_ACT_ENVIRONMENT: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
  resetStore();
  container = document.createElement('div');
  document.body.appendChild(container);
  root = null;
  extraNodes = [];
});

afterEach(() => {
  act(() => {
    root?.unmount();
  });
  root = null;
  container.remove();
  extraNodes.forEach((n) => n.remove());
  (globalThis as unknown as { fetch: typeof fetch }).fetch = originalFetch;
  vi.restoreAllMocks();
  resetStore();
});

describe('TaskDetailPanel 点击外部与 Esc 自动收起', () => {
  it('打开详情后点击外部空白区域 → 自动收起', async () => {
    await render(createElement(TaskDetailPanel));
    expect(panel()).toBeTruthy();
    const blank = appendOutside('div');
    await outsideClick(blank);
    expect(useAppStore.getState().selectedTaskId).toBeNull();
    expect(panel()).toBeNull();
  });

  it('点击详情内部输入框/按钮 → 保持打开', async () => {
    await render(createElement(TaskDetailPanel));
    const input = panel()!.querySelector('input[placeholder="任务标题"]') as HTMLInputElement;
    await act(async () => {
      pointerDown(input);
      click(input);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();

    const button = Array.from(panel()!.querySelectorAll('button')).find((b) => b.textContent?.includes('添加标签')) as HTMLButtonElement;
    expect(button).toBeTruthy();
    await act(async () => {
      pointerDown(button);
      click(button);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();
  });

  it('在详情内部 pointerdown 拖选文字到外部松手 click → 不误关', async () => {
    await render(createElement(TaskDetailPanel));
    const inside = panel()!.querySelector('span') as HTMLElement;
    const outside = appendOutside('div');
    await act(async () => {
      pointerDown(inside);
      click(outside);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();
  });

  it('点击 Radix Portal 浮层与 Toast → 保持打开', async () => {
    await render(createElement(TaskDetailPanel));
    const selectors = [
      '[data-radix-popper-content-wrapper]',
      '[role="dialog"]',
      '[role="listbox"]',
      '[role="menu"]',
      '[data-sonner-toast]',
    ];
    for (const selector of selectors) {
      const overlay = appendOutside('div');
      overlay.setAttribute('data-testid', selector);
      if (selector === '[data-radix-popper-content-wrapper]') {
        overlay.setAttribute('data-radix-popper-content-wrapper', '');
      } else if (selector === '[data-sonner-toast]') {
        overlay.setAttribute('data-sonner-toast', '');
      } else {
        const match = selector.match(/\[role="(.+)"\]/)!;
        overlay.setAttribute('role', match[1]);
      }
      const inner = document.createElement('button');
      inner.type = 'button';
      overlay.appendChild(inner);
      await outsideClick(inner);
      expect(useAppStore.getState().selectedTaskId, selector).toBe('task-1');
      expect(panel(), selector).toBeTruthy();
      overlay.remove();
    }
  });

  it('pointerdown 目标在 click 前已卸载（Radix 选项点击）→ 不误关', async () => {
    await render(createElement(TaskDetailPanel));
    const detached = document.createElement('div');
    await act(async () => {
      pointerDown(detached);
      click(detached);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();

    // 外部目标在 pointerdown 后卸载，再在已卸载节点上触发 click 也不应误判
    const outside = appendOutside('div');
    await act(async () => {
      pointerDown(outside);
      outside.remove();
      click(outside);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();
  });

  it('点击另一条 data-task-trigger 任务 → 平滑切换为目标任务，不闪烁关闭', async () => {
    await render(
      createElement(
        'div',
        null,
        createElement(TaskDetailPanel),
        createElement(TaskItem, {
          task: tasks[1],
          tags: USE_TASK_FIXTURES.tags,
          steps: [],
          attachments: [],
          active: false,
          batchMode: false,
          batchSelected: false,
          onOpen: (id: string) => useAppStore.getState().selectTask(id),
          onToggleSelect: () => {},
          onEnterBatch: () => {},
          onToggleComplete: () => {},
          onToggleStar: () => {},
        }),
      ),
    );
    const trigger = container.querySelector('[data-task-trigger="true"]') as HTMLElement;
    expect(trigger).toBeTruthy();
    await act(async () => {
      pointerDown(trigger);
      click(trigger);
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-2');
    expect(panel()).toBeTruthy();
    const titleInput = panel()!.querySelector('input[placeholder="任务标题"]') as HTMLInputElement;
    expect(titleInput.value).toBe(tasks[1].title);
  });

  it('编辑标题后点击外部 → 先 blur 保存再收起，不丢草稿', async () => {
    const saveTaskField = vi.fn(async () => {
      // 保存发生时详情面板仍应处于打开状态
      expect(useAppStore.getState().selectedTaskId).toBe('task-1');
      return true;
    });
    useAppStore.setState({ saveTaskField });
    await render(createElement(TaskDetailPanel));
    const input = panel()!.querySelector('input[placeholder="任务标题"]') as HTMLInputElement;
    await act(async () => {
      input.focus();
    });
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!;
    await act(async () => {
      setter.call(input, '修改后的标题');
      input.dispatchEvent(new Event('input', { bubbles: true }));
    });
    expect(input.value).toBe('修改后的标题');

    const outside = appendOutside('div');
    outside.tabIndex = -1;
    await act(async () => {
      pointerDown(outside);
      outside.focus(); // 模拟浏览器点击外部时先触发 blur
      click(outside);
    });
    expect(saveTaskField).toHaveBeenCalledWith('task-1', { title: '修改后的标题' });
    expect(useAppStore.getState().selectedTaskId).toBeNull();
    expect(panel()).toBeNull();
  });

  it('编辑备注后点击外部 → 先 blur 保存再收起，不丢草稿', async () => {
    const saveTaskField = vi.fn(async () => {
      expect(useAppStore.getState().selectedTaskId).toBe('task-1');
      return true;
    });
    useAppStore.setState({ saveTaskField });
    await render(createElement(TaskDetailPanel));
    const textarea = panel()!.querySelector('textarea') as HTMLTextAreaElement;
    await act(async () => {
      textarea.focus();
    });
    const setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!;
    await act(async () => {
      setter.call(textarea, '新的备注内容');
      textarea.dispatchEvent(new Event('input', { bubbles: true }));
    });
    expect(textarea.value).toBe('新的备注内容');

    const outside = appendOutside('div');
    outside.tabIndex = -1;
    await act(async () => {
      pointerDown(outside);
      outside.focus();
      click(outside);
    });
    expect(saveTaskField).toHaveBeenCalledWith('task-1', { notes: '新的备注内容' });
    expect(useAppStore.getState().selectedTaskId).toBeNull();
    expect(panel()).toBeNull();
  });

  it('按 Escape 无上层弹窗时收起；有上层弹窗/预览 Dialog 时不误关', async () => {
    await render(createElement(TaskDetailPanel));

    // 存在上层 Dialog 时按 Escape 不关闭详情
    const dialog = appendOutside('div');
    dialog.setAttribute('role', 'dialog');
    dialog.setAttribute('data-state', 'open');
    await act(async () => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    });
    expect(useAppStore.getState().selectedTaskId).toBe('task-1');
    expect(panel()).toBeTruthy();
    dialog.remove();

    // 无上层弹窗时按 Escape 收起
    await act(async () => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    });
    expect(useAppStore.getState().selectedTaskId).toBeNull();
    expect(panel()).toBeNull();
  });

  it('预览 Dialog 打开时点击外部/按 Escape 不误关详情', async () => {
    const attachment = {
      id: 'att-1',
      taskId: 'task-1',
      name: 'preview.png',
      contentType: 'image/png',
      size: 1024,
      createdAt: '2026-12-23T00:00:00Z',
      updatedAt: '2026-12-23T00:00:00Z',
    };
    useAppStore.setState({ attachments: [attachment as never] });
    const originalCreateObjectURL = (URL as unknown as { createObjectURL?: unknown }).createObjectURL;
    const originalRevokeObjectURL = (URL as unknown as { revokeObjectURL?: unknown }).revokeObjectURL;
    Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:preview'), configurable: true, writable: true });
    Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true, writable: true });
    try {
      (globalThis as unknown as { fetch: typeof fetch }).fetch = vi.fn(async () => new Response(new Blob(['x'], { type: 'image/png' }), { status: 200 })) as unknown as typeof fetch;

      await render(createElement(TaskDetailPanel));
      const previewBtn = panel()!.querySelector('button[title="大图预览"]') as HTMLButtonElement;
      expect(previewBtn).toBeTruthy();
      await act(async () => {
        previewBtn.click();
      });
      await act(async () => {
        await new Promise((resolve) => setTimeout(resolve, 0));
      });
      // Radix Dialog 打开后渲染在 body 的 portal 中
      expect(document.querySelector('[role="dialog"]')).toBeTruthy();

      const outside = appendOutside('div');
      await outsideClick(outside);
      // 外部点击优先交给预览弹窗处理（关闭预览），不误关任务详情
      expect(useAppStore.getState().selectedTaskId).toBe('task-1');
      expect(panel()).toBeTruthy();

      // 重新打开预览弹窗后按 Escape：预览先关闭，详情保持打开
      await act(async () => {
        previewBtn.click();
      });
      await act(async () => {
        await new Promise((resolve) => setTimeout(resolve, 0));
      });
      expect(document.querySelector('[role="dialog"]')).toBeTruthy();
      await act(async () => {
        document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      });
      expect(useAppStore.getState().selectedTaskId).toBe('task-1');
      expect(panel()).toBeTruthy();
    } finally {
      if (originalCreateObjectURL === undefined) delete (URL as unknown as { createObjectURL?: unknown }).createObjectURL;
      else Object.defineProperty(URL, 'createObjectURL', { value: originalCreateObjectURL, configurable: true, writable: true });
      if (originalRevokeObjectURL === undefined) delete (URL as unknown as { revokeObjectURL?: unknown }).revokeObjectURL;
      else Object.defineProperty(URL, 'revokeObjectURL', { value: originalRevokeObjectURL, configurable: true, writable: true });
    }
  });
});
