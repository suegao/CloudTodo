<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="login-brand">
        <span class="login-logo">🍁</span>
        <h1>CloudTodo 管理后台</h1>
        <p>独立鉴权 · 与 C 端用户体系彻底隔离</p>
      </div>
      <el-form :model="form" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="管理员用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password placeholder="请输入密码" autocomplete="current-password" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" class="login-btn">登 录</el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { loginAdmin } from '@/stores/auth'

const router = useRouter()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

async function onSubmit() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    await loginAdmin(form.username.trim(), form.password)
    ElMessage.success('登录成功')
    router.replace('/dashboard')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 50%, #334155 100%);
}
.login-card {
  width: 380px;
  border-radius: 14px;
  padding: 12px;
}
.login-brand {
  text-align: center;
  margin-bottom: 24px;
}
.login-logo {
  font-size: 36px;
}
.login-brand h1 {
  margin: 8px 0 4px;
  font-size: 20px;
}
.login-brand p {
  margin: 0;
  font-size: 13px;
  color: #6b7280;
}
.login-btn {
  width: 100%;
  margin-top: 8px;
}
</style>
