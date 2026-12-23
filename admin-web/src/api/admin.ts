import { http } from './client'

export type AdminRole = 'SUPER_ADMIN' | 'OPS'
export type ProductType = 'LICENSE' | 'CLOUD_SUB'
export type OrderChannel = 'VIBEPAY' | 'REDEEM' | 'MANUAL'
export type PayStatus = 'PENDING' | 'PAID' | 'REFUNDED' | 'CLOSED'
export type LicenseStatus = 'ACTIVE' | 'REVOKED'
export type RedeemStatus = 'UNUSED' | 'USED' | 'VOID'

export interface PageResponse<T> {
  items: T[]
  total: number
  page: number
  size: number
}

export interface AdminProfile {
  id: string
  username: string
  displayName: string
  role: AdminRole
  lastLoginAt?: string
}

export interface LoginResponse {
  token: string
  expiresAt: string
  admin: AdminProfile
}

export interface MenuItem {
  key: string
  label: string
  path: string
}

export interface CapabilitiesResponse {
  deployMode: string
  menus: MenuItem[]
  features: string[]
}

export interface ProductDto {
  id: string
  code: string
  name: string
  description?: string
  productType: ProductType
  priceCents: number
  durationDays?: number | null
  storageQuotaBytes?: number | null
  enabled: boolean
}

export interface OrderDto {
  id: string
  orderNo: string
  userId: string
  productId: string
  productCodeSnapshot: string
  productName: string
  amountCents: number
  channel: OrderChannel
  channelTradeNo?: string | null
  payStatus: PayStatus
  createdAt?: string | null
  paidAt?: string | null
  refundedAt?: string | null
  remark?: string | null
}

export interface LicenseDto {
  id: string
  licenseKey: string
  userId: string
  orderId?: string | null
  licenseStatus: LicenseStatus
  boundInstanceId?: string | null
  lastRebindAt?: string | null
  createdAt?: string | null
}

export interface RedeemCodeRow {
  id: string
  code: string
  productId: string
  productCode: string
  productName: string
  batchNo: string
  redeemStatus: RedeemStatus
  usedByUserId?: string | null
  usedAt?: string | null
  remark?: string | null
  createdAt?: string | null
}

export interface AdminUserRow {
  id: string
  email: string
  displayName?: string | null
  enabled: boolean
  proLifetime: boolean
  proActivatedAt?: string | null
  cloudActive: boolean
  cloudExpireAt?: string | null
  storageUsedBytes: number
  storageQuotaBytes: number
  storageExceeded: boolean
  createdAt?: string | null
}

export interface DashboardOverviewDto {
  deployMode: string
  totalUsers: number
  disabledUsers: number
  proUsers: number
  activeCloudUsers: number
  paidOrdersTotal: number
  paidOrdersToday: number
  revenueCentsTotal: number
  revenueCentsMonth: number
  revenueCentsToday: number
  activeLicenses: number
  unusedRedeemCodes: number
  totalStorageUsedBytes: number
  recentOrders: OrderDto[]
}

export const adminApi = {
  login: (username: string, password: string) =>
    http.post<LoginResponse>('/api/admin/auth/login', { username, password }).then((r) => r.data),
  me: () => http.get<AdminProfile>('/api/admin/auth/me').then((r) => r.data),
  logout: () => http.post<void>('/api/admin/auth/logout').then((r) => r.data),
  capabilities: () => http.get<CapabilitiesResponse>('/api/admin/capabilities').then((r) => r.data),
  overview: () => http.get<DashboardOverviewDto>('/api/admin/dashboard/overview').then((r) => r.data),

  listUsers: (params: { keyword?: string; enabled?: boolean; proOnly?: boolean; page: number; size: number }) =>
    http.get<PageResponse<AdminUserRow>>('/api/admin/users', { params }).then((r) => r.data),
  updateUserStatus: (id: string, enabled: boolean) =>
    http.put<AdminUserRow>(`/api/admin/users/${encodeURIComponent(id)}/status`, { enabled }).then((r) => r.data),
  adjustEntitlement: (
    id: string,
    body: {
      proLifetime?: boolean
      issueLicenseIfPro?: boolean
      extendCloudDays?: number | null
      storageQuotaBytes?: number | null
      clearCloud?: boolean
    },
  ) => http.put<AdminUserRow>(`/api/admin/users/${encodeURIComponent(id)}/entitlement`, body).then((r) => r.data),

  listOrders: (params: { keyword?: string; payStatus?: string; channel?: string; page: number; size: number }) =>
    http.get<PageResponse<OrderDto>>('/api/admin/orders', { params }).then((r) => r.data),
  createManualOrder: (body: { userId: string; productId: string; amountCents?: number; remark?: string }) =>
    http.post<OrderDto>('/api/admin/orders/manual', body).then((r) => r.data),
  markOrderPaid: (id: string, body: { channelTradeNo?: string; remark?: string }) =>
    http.post<OrderDto>(`/api/admin/orders/${encodeURIComponent(id)}/mark-paid`, body).then((r) => r.data),
  refundOrder: (id: string, remark?: string, offline?: boolean) =>
    http.post<OrderDto>(`/api/admin/orders/${encodeURIComponent(id)}/refund`, { remark, offline }).then((r) => r.data),

  listProducts: () => http.get<ProductDto[]>('/api/admin/products').then((r) => r.data),
  createProduct: (body: Omit<ProductDto, 'id'>) =>
    http.post<ProductDto>('/api/admin/products', body).then((r) => r.data),
  updateProduct: (id: string, body: Omit<ProductDto, 'id'>) =>
    http.put<ProductDto>(`/api/admin/products/${encodeURIComponent(id)}`, body).then((r) => r.data),

  listRedeemCodes: (params: { batchNo?: string; status?: string; keyword?: string; page: number; size: number }) =>
    http.get<PageResponse<RedeemCodeRow>>('/api/admin/redeem-codes', { params }).then((r) => r.data),
  generateRedeemBatch: (body: { productId: string; count: number; batchNo?: string; remark?: string }) =>
    http.post<RedeemCodeRow[]>('/api/admin/redeem-codes/batch', body).then((r) => r.data),
  voidRedeemCode: (id: string) =>
    http.post<RedeemCodeRow>(`/api/admin/redeem-codes/${encodeURIComponent(id)}/void`).then((r) => r.data),

  listLicenses: (params: { keyword?: string; status?: string; page: number; size: number }) =>
    http.get<PageResponse<LicenseDto>>('/api/admin/licenses', { params }).then((r) => r.data),
  unbindLicense: (id: string) =>
    http.post<LicenseDto>(`/api/admin/licenses/${encodeURIComponent(id)}/unbind`).then((r) => r.data),
  revokeLicense: (id: string) =>
    http.post<LicenseDto>(`/api/admin/licenses/${encodeURIComponent(id)}/revoke`).then((r) => r.data),
}
