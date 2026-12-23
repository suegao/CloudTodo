<template>
  <el-container class="admin-shell">
    <el-aside width="220px" class="admin-aside">
      <div class="admin-brand">
        <span class="brand-logo">🍁</span>
        <div>
          <div class="brand-name">CloudTodo</div>
          <div class="brand-sub">运营管理后台</div>
        </div>
      </div>
      <el-menu :default-active="route.path" router class="admin-menu" background-color="#111827" text-color="#cbd5e1" active-text-color="#60a5fa">
        <el-menu-item v-for="item in menus" :key="item.key" :index="item.path">
          <el-icon><component :is="iconFor(item.key)" /></el-icon>
          <span>{{ item.label }}</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="admin-header">
        <div class="header-left">
          <span class="header-title">{{ currentTitle }}</span>
          <el-tag size="small" :type="deployMode === 'self-hosted' ? 'warning' : 'success'">
            {{ deployMode === 'self-hosted' ? '自部署模式' : 'SaaS 运营模式' }}
          </el-tag>
        </div>
        <div class="header-right">
          <span class="admin-name">{{ authState.admin?.displayName || authState.admin?.username }}</span>
          <el-tag size="small" effect="plain">{{ authState.admin?.role }}</el-tag>
          <el-button text type="danger" @click="onLogout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="admin-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { DataBoard, Goods, Key, List, User } from '@element-plus/icons-vue'
import { authState, logoutAdmin } from '@/stores/auth'

const route = useRoute()
const router = useRouter()

const menus = computed(() => authState.capabilities?.menus || [])
const deployMode = computed(() => authState.capabilities?.deployMode || 'saas')
const currentTitle = computed(() => menus.value.find((m) => m.path === route.path)?.label || '管理后台')

function iconFor(key: string) {
  switch (key) {
    case 'dashboard':
      return DataBoard
    case 'users':
      return User
    case 'orders':
      return List
    case 'products':
      return Goods
    case 'licenses':
      return Key
    default:
      return DataBoard
  }
}

function onLogout() {
  void logoutAdmin().then(() => router.replace('/login'))
}
</script>

<style scoped>
.admin-shell {
  height: 100%;
}
.admin-aside {
  background: #111827;
  color: #f8fafc;
  display: flex;
  flex-direction: column;
}
.admin-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.brand-logo {
  font-size: 24px;
}
.brand-name {
  font-weight: 700;
  font-size: 16px;
}
.brand-sub {
  font-size: 12px;
  color: #94a3b8;
}
.admin-menu {
  border-right: none;
  flex: 1;
}
.admin-header {
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}
.header-left,
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.header-title {
  font-size: 16px;
  font-weight: 600;
}
.admin-name {
  font-size: 14px;
  color: #374151;
}
.admin-main {
  padding: 20px 24px;
  overflow-y: auto;
}
</style>
