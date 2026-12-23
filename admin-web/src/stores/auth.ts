import { reactive } from 'vue'
import { adminApi, type AdminProfile, type CapabilitiesResponse } from '@/api/admin'

export const authState = reactive<{
  admin: AdminProfile | null
  capabilities: CapabilitiesResponse | null
  loaded: boolean
}>({
  admin: null,
  capabilities: null,
  loaded: false,
})

export async function loginAdmin(username: string, password: string) {
  const res = await adminApi.login(username, password)
  // 令牌由服务端写入 HttpOnly Cookie，此处只保存展示用身份信息
  authState.admin = res.admin
  authState.capabilities = await adminApi.capabilities()
  authState.loaded = true
}

export async function ensureAdminLoaded(): Promise<boolean> {
  if (authState.loaded && authState.admin && authState.capabilities) {
    return true
  }
  try {
    const [admin, capabilities] = await Promise.all([adminApi.me(), adminApi.capabilities()])
    authState.admin = admin
    authState.capabilities = capabilities
    authState.loaded = true
    return true
  } catch {
    resetAdminState()
    return false
  }
}

/** 退出登录：清除服务端会话 Cookie 与本地状态 */
export async function logoutAdmin() {
  try {
    await adminApi.logout()
  } catch {
    // 会话已过期时退出接口也会失败，本地状态照常清理
  } finally {
    resetAdminState()
  }
}

function resetAdminState() {
  authState.admin = null
  authState.capabilities = null
  authState.loaded = false
}

export function hasMenuKey(key: string): boolean {
  if (!authState.capabilities) return true
  return authState.capabilities.menus.some((m) => m.key === key)
}
