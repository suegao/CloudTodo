import axios from 'axios'

// 管理后台会话通过 HttpOnly + SameSite=Strict Cookie 下发，
// 前端不再接触 JWT（避免 XSS 直接读取 localStorage 窃取后台全权限令牌）。
export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '',
  timeout: 15000,
  withCredentials: true,
})

http.interceptors.response.use(
  (resp) => resp,
  (error) => {
    const status = error?.response?.status
    const reqUrl: string = error?.config?.url || ''
    if (status === 401 && !reqUrl.includes('/api/admin/auth/login')) {
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    const msg = error?.response?.data?.message || error?.message || '请求失败'
    return Promise.reject(new Error(msg))
  },
)
