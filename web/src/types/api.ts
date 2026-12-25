/**
 * 完整 TypeScript 接口类型定义：严格对齐后端 DTO（docs/API.md）。
 */

export type Priority = 'NONE' | 'LOW' | 'MEDIUM' | 'HIGH';
export type RepeatType = 'NONE' | 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export type FocusStatus = 'COMPLETED' | 'STOPPED';
export type StorageType = 'LOCAL' | 'MINIO';
export type DeployMode = 'self-hosted' | 'saas';

export interface User {
  id: string;
  email: string;
  displayName: string;
  createdAt?: string;
  enabled?: boolean;
}

export interface AuthResponse {
  token: string;
  expiresAt: string;
  user: User;
}

export interface TodoList {
  id: string;
  name: string;
  createdAt?: string;
  updatedAt?: string;
  deleted?: boolean;
  folderId?: string | null;
  color?: string | null;
  icon?: string | null;
}

export interface Folder {
  id: string;
  name: string;
  sortOrder?: number | null;
  deleted?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface Tag {
  id: string;
  name: string;
  deleted?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface Step {
  id: string;
  taskId: string;
  title: string;
  completed: boolean;
  deleted?: boolean;
  sortOrder?: number | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface Attachment {
  id: string;
  taskId: string;
  name: string;
  contentType?: string;
  size: number;
  storageType?: StorageType;
  createdAt?: string;
  downloadUrl?: string | null;
  deleted?: boolean;
}

export interface Task {
  id: string;
  listId?: string | null;
  listName?: string | null;
  title: string;
  notes?: string | null;
  dueDate?: string | null;
  dueTime?: string | null;
  dueEndTime?: string | null;
  reminderAt?: string | null;
  important?: boolean;
  priority?: Priority | number | string;
  myDayDate?: string | null;
  completed?: boolean;
  completedAt?: string | null;
  deleted?: boolean;
  purged?: boolean;
  repeatType?: RepeatType | string;
  repeatInterval?: number;
  repeatWeekdays?: string | string[] | null;
  repeatDayOfMonth?: number | null;
  repeatUntil?: string | null;
  repeatCount?: number | null;
  repeatOccurrence?: number;
  sortOrder?: number | null;
  tagIds?: string[];
  steps?: Step[];
  attachmentCount?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface Habit {
  id: string;
  name: string;
  icon?: string | null;
  color?: string | null;
  archived?: boolean;
  deleted?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface HabitCheckin {
  id: string;
  habitId: string;
  checkinDate: string;
  completed: boolean;
  checkedAt?: string | null;
  deleted?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface FocusSession {
  id: string;
  taskId?: string | null;
  taskTitle?: string | null;
  focusDate: string;
  startedAt: string;
  endedAt: string;
  plannedDurationSeconds: number;
  actualDurationSeconds: number;
  status: FocusStatus;
  deleted?: boolean;
  createdAt?: string;
  updatedAt?: string;
  local?: boolean;
}

/** /api/sync/changes 拉取响应 */
export interface SyncChanges {
  serverTime: string;
  lists?: TodoList[];
  folders?: Folder[];
  tags?: Tag[];
  tasks?: Task[];
  steps?: Step[];
  attachments?: Attachment[];
  habits?: Habit[];
  habitCheckins?: HabitCheckin[];
  focusSessions?: FocusSession[];
}

export interface SyncConflict {
  type: string;
  id: string;
  reason: string;
}

export interface SyncPushResult {
  serverTime: string;
  conflicts: SyncConflict[];
}

/** 快速添加智能解析结果 */
export interface SmartParseResult {
  title: string;
  dueDate?: string | null;
  dueTime?: string | null;
  reminderAt?: string | null;
  important?: boolean;
  priority?: number;
  repeatType?: string;
  repeatInterval?: number;
  repeatWeekdays?: number[] | string;
  repeatDayOfMonth?: number | null;
  repeatUntil?: string | null;
  repeatCount?: number | null;
  repeatOccurrence?: number;
  listName?: string | null;
  tagNames?: string[];
  myDay?: boolean;
  tokens?: SmartToken[];
}

export interface SmartToken {
  type: string;
  raw?: string;
  label?: string;
  start?: number;
  end?: number;
  value?: unknown;
  id?: string;
}

export interface ApiKeyItem {
  id: string;
  name: string;
  keyPrefix: string;
  createdAt?: string;
  lastUsedAt?: string | null;
}

export interface ApiKeyCreated extends ApiKeyItem {
  key: string;
}

export interface LicenseInfo {
  id: string;
  licenseKey: string;
  userId?: string;
  orderId?: string;
  licenseStatus: 'ACTIVE' | 'REVOKED' | string;
  boundInstanceId?: string | null;
  lastRebindAt?: string | null;
  createdAt?: string;
}

export interface Entitlement {
  deployMode: DeployMode | string;
  proLifetime: boolean;
  proActivatedAt?: string | null;
  cloudActive: boolean;
  cloudExpireAt?: string | null;
  storageQuotaEnforced: boolean;
  storageUsedBytes: number;
  storageQuotaBytes: number;
  freeStorageQuotaBytes?: number;
  storageExceeded: boolean;
  vibepayEnabled: boolean;
  enabledFeatures: string[];
  licenses: LicenseInfo[];
}

export interface Product {
  id: string;
  code?: string;
  name: string;
  description?: string | null;
  productType: 'LICENSE' | 'CLOUD_SUB' | string;
  priceCents: number;
  durationDays?: number | null;
  storageQuotaBytes?: number | null;
  enabled?: boolean;
}

export interface OrderCreated {
  order?: { orderNo?: string; id?: string; payStatus?: string } | null;
  payUrl?: string | null;
}

export interface StorageInfo {
  storageType: StorageType;
  local: boolean;
  minio: boolean;
}

/** 认证公钥（/api/auth/crypto-key） */
export interface AuthCryptoKey {
  keyId: string;
  algorithm: string;
  publicKey: string;
  publicKeyFingerprint: string;
  issuedAt: string;
  expiresAt: string;
}

/** 认证加密信封 */
export interface AuthEnvelope {
  version: 1;
  keyId: string;
  algorithm: 'AES-256-GCM+RSA-OAEP-256';
  requestId: string;
  timestamp: string;
  path: string;
  iv: string;
  encryptedKey: string;
  ciphertext: string;
  authTag: string;
}

/** 后端错误信封 */
export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  error?: string;
  code?: string | null;
  message?: string;
  path?: string;
}
