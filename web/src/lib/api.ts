import type { ApiErrorBody } from '@/types/api';

/** 统一 API 错误：保留 HTTP 状态与业务错误码（PRO_REQUIRED / STORAGE_QUOTA_EXCEEDED 等） */
export class ApiError extends Error {
  status: number;
  code: string | null;

  constructor(message: string, status: number, code: string | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

const TOKEN_KEY = 'ct_token';

let onUnauthorized: (() => void) | null = null;

/** 由 store 注册：401（非登录/注册接口）时清理登录态并回到介绍页 */
export function setUnauthorizedHandler(handler: (() => void) | null) {
  onUnauthorized = handler;
}

export function getToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function setToken(token: string | null) {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token);
    else localStorage.removeItem(TOKEN_KEY);
  } catch {
    /* 隐私模式下 localStorage 不可用时忽略（内存态仍可用） */
  }
}

interface ApiOptions extends Omit<RequestInit, 'body'> {
  body?: unknown;
  /** 跳过 401 自动登出（登录/注册接口） */
  skipAuthRedirect?: boolean;
}

/**
 * 统一 HTTP 客户端：JWT 注入、401 自动退出、错误解析。
 * 非 FormData 请求自动 JSON 序列化并设置 Content-Type。
 */
export async function api<T = unknown>(path: string, options: ApiOptions = {}): Promise<T> {
  const { body, skipAuthRedirect, headers, ...rest } = options;
  const finalHeaders = new Headers(headers || {});
  const token = getToken();
  if (token) finalHeaders.set('Authorization', 'Bearer ' + token);

  let payload: BodyInit | undefined;
  if (body instanceof FormData) {
    payload = body;
  } else if (body !== undefined && body !== null) {
    finalHeaders.set('Content-Type', 'application/json');
    payload = JSON.stringify(body);
  }

  const resp = await fetch(path, { ...rest, headers: finalHeaders, body: payload });

  if (resp.status === 401 && !skipAuthRedirect) {
    onUnauthorized?.();
    throw new ApiError('登录已过期，请重新登录', 401);
  }
  if (resp.status === 204) return undefined as T;

  const text = await resp.text();
  let data: unknown = {};
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = {};
    }
  }
  if (!resp.ok) {
    const err = data as ApiErrorBody;
    const message = err?.message || `请求失败 ${resp.status}`;
    throw new ApiError(message, resp.status, err?.code ?? null);
  }
  return data as T;
}

/** 带鉴权的二进制下载（保留 JWT 头，避免 <a href> 无法携带凭据） */
export async function downloadFile(path: string, filename: string) {
  const token = getToken();
  const resp = await fetch(path, {
    headers: token ? { Authorization: 'Bearer ' + token } : {},
  });
  if (!resp.ok) throw new ApiError('下载失败 ' + resp.status, resp.status);
  const blob = await resp.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename || 'download';
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}
