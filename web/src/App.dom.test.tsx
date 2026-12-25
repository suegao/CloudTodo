// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act } from 'react-dom/test-utils';
import { createRoot, type Root } from 'react-dom/client';
import { createElement } from 'react';
import App from '@/App';
import { useAppStore } from '@/store/useAppStore';
import { USE_TASK_FIXTURES } from '@/store/__tests__/fixtures';

/**
 * DOM 冒烟测试：用 jsdom 真实挂载 App，覆盖 Landing / Auth / Workspace 三条渲染路径，
 * 用来兜住 tsc 抓不到的问题（组件导入、hooks 顺序、store 订阅与首屏渲染）。
 */

const user = { id: 'u1', email: 'u@test.com', displayName: '测试用户' };
const originalFetch = globalThis.fetch;

function mockApi() {
  (globalThis as unknown as { fetch: typeof fetch }).fetch = vi.fn(async (input: RequestInfo | URL) => {
    const url = typeof input === 'string' ? input : String(input);
    const json = (body: unknown) =>
      new Response(JSON.stringify(body), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      });
    if (url.includes('/api/auth/me')) return json(user);
    if (url.includes('/api/sync/changes')) {
      return json({
        serverTime: '2026-12-23T00:00:00Z',
        lists: USE_TASK_FIXTURES.lists,
        folders: [],
        tags: USE_TASK_FIXTURES.tags,
        tasks: USE_TASK_FIXTURES.tasks,
        steps: [],
        attachments: [],
        habits: [],
        habitCheckins: [],
        focusSessions: [],
      });
    }
    if (url.includes('/api/billing/entitlement')) {
      return json({
        deployMode: 'self-hosted',
        proLifetime: false,
        cloudActive: false,
        storageQuotaEnforced: false,
        storageUsedBytes: 0,
        storageQuotaBytes: 0,
        storageExceeded: false,
        vibepayEnabled: false,
        enabledFeatures: [],
        licenses: [],
      });
    }
    if (url.includes('/api/billing/products')) return json([]);
    if (url.includes('/api/system/storage-info')) {
      return json({ storageType: 'LOCAL', local: true, minio: false });
    }
    if (url.includes('/api/keys')) return json([]);
    return json({});
  }) as unknown as typeof fetch;
}

let container: HTMLDivElement;
let root: Root | null = null;

function resetStore() {
  useAppStore.setState({
    token: null,
    user: null,
    booting: false,
    authScreen: 'landing',
    authMode: 'login',
    lists: [],
    folders: [],
    tags: [],
    tasks: [],
    steps: [],
    attachments: [],
    habits: [],
    habitCheckins: [],
    focusSessions: [],
    view: 'myday',
    feature: null,
    selectedTaskId: null,
    batchMode: false,
    selectedIds: [],
    settingsOpen: false,
    createModal: null,
    listModal: null,
    folderModal: null,
    tagModalOpen: false,
    batchModal: null,
  });
}

async function flush() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

beforeEach(() => {
  (globalThis as unknown as { IS_REACT_ACT_ENVIRONMENT: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
  localStorage.clear();
  resetStore();
  mockApi();
  container = document.createElement('div');
  document.body.appendChild(container);
  root = null;
});

afterEach(() => {
  act(() => {
    root?.unmount();
  });
  container.remove();
  (globalThis as unknown as { fetch: typeof fetch }).fetch = originalFetch;
  resetStore();
});

describe('App DOM 冒烟', () => {
  it('未登录默认渲染 Landing 介绍主页', async () => {
    await act(async () => {
      root = createRoot(container);
      root.render(createElement(App));
    });
    await flush();
    expect(container.textContent).toContain('轻松管理每一天的待办事项');
    expect(container.textContent).toContain('核心功能');
  });

  it('登录页渲染邮箱/密码与登录注册切换', async () => {
    await act(async () => {
      root = createRoot(container);
      root.render(createElement(App));
    });
    await flush();
    // boot() 无 token 时会回到 landing，随后切到登录页
    await act(async () => {
      useAppStore.setState({ authScreen: 'auth' });
    });
    await flush();
    const text = container.textContent || '';
    expect(text).toContain('邮箱');
    expect(text).toContain('密码');
    expect(text).toContain('登 录');
    expect(text).toContain('注册');
  });

  it('登录后渲染工作区（侧边栏 + 我的一天 + 任务行 + 快速添加）', async () => {
    localStorage.setItem('ct_token', 'fake-token');
    useAppStore.setState({ token: 'fake-token', user });
    await act(async () => {
      root = createRoot(container);
      root.render(createElement(App));
    });
    // boot() 会先 /api/auth/me 再全量同步，多等一轮
    await flush();
    await flush();
    await flush();

    const text = container.textContent || '';
    expect(text).toContain('枫哥待办');
    expect(text).toContain('我的一天');
    expect(text).toContain('所有任务');
    expect(text).toContain('测试用户');
    // 任务进入“我的一天”（fixture 中 today 任务）
    expect(text).toContain(USE_TASK_FIXTURES.tasks[0].title);
    // 快速添加占位符
    expect(container.querySelector('input[aria-label="智能添加任务"]')).toBeTruthy();
  });

  it('切换到日历视图不抛错并渲染月视图工具条', async () => {
    localStorage.setItem('ct_token', 'fake-token');
    useAppStore.setState({ token: 'fake-token', user, view: 'calendar' });
    await act(async () => {
      root = createRoot(container);
      root.render(createElement(App));
    });
    await flush();
    await flush();
    const text = container.textContent || '';
    expect(text).toContain('月');
    expect(text).toContain('议程');
    expect(text).toContain('今天');
  });

  it('专注与习惯视图可渲染', async () => {
    localStorage.setItem('ct_token', 'fake-token');
    useAppStore.setState({ token: 'fake-token', user, feature: 'focus' });
    await act(async () => {
      root = createRoot(container);
      root.render(createElement(App));
    });
    await flush();
    expect(container.textContent).toContain('开始专注');
    expect(container.textContent).toContain('近 7 天');

    await act(async () => {
      useAppStore.setState({ feature: 'habits' });
    });
    await flush();
    expect(container.textContent).toContain('新建习惯');
    expect(container.textContent).toContain('本月完成');
  });
});
