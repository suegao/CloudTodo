import { createRouter, createWebHistory } from 'vue-router'
import { ensureAdminLoaded, hasMenuKey } from '@/stores/auth'
import AdminLayout from '@/layout/AdminLayout.vue'
import LoginView from '@/views/LoginView.vue'
import DashboardView from '@/views/DashboardView.vue'
import UsersView from '@/views/UsersView.vue'
import OrdersView from '@/views/OrdersView.vue'
import ProductsRedeemView from '@/views/ProductsRedeemView.vue'
import LicensesView from '@/views/LicensesView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    {
      path: '/',
      component: AdminLayout,
      redirect: '/dashboard',
      children: [
        { path: 'dashboard', name: 'dashboard', component: DashboardView, meta: { menuKey: 'dashboard' } },
        { path: 'users', name: 'users', component: UsersView, meta: { menuKey: 'users' } },
        { path: 'orders', name: 'orders', component: OrdersView, meta: { menuKey: 'orders' } },
        { path: 'products', name: 'products', component: ProductsRedeemView, meta: { menuKey: 'products' } },
        { path: 'licenses', name: 'licenses', component: LicensesView, meta: { menuKey: 'licenses' } },
      ],
    },
  ],
})

router.beforeEach(async (to) => {
  if (to.meta.public) return true
  const ok = await ensureAdminLoaded()
  if (!ok) return { path: '/login' }
  const menuKey = to.meta.menuKey as string | undefined
  if (menuKey && !hasMenuKey(menuKey)) {
    return { path: '/dashboard' }
  }
  return true
})

export default router
