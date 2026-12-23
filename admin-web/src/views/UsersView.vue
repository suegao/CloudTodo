<template>
  <div class="page-card">
    <div class="page-toolbar">
      <el-input v-model="filters.keyword" placeholder="搜索邮箱 / 昵称 / 用户 ID" clearable style="width: 260px" @keyup.enter="search" />
      <el-select v-model="filters.enabled" placeholder="账号状态" clearable style="width: 130px" @change="search">
        <el-option label="正常" :value="true" />
        <el-option label="已停用" :value="false" />
      </el-select>
      <el-checkbox v-model="filters.proOnly" @change="search">仅看 Pro</el-checkbox>
      <el-button type="primary" @click="search">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="email" label="邮箱" min-width="190" />
      <el-table-column prop="displayName" label="昵称" width="120" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled ? 'success' : 'danger'">{{ row.enabled ? '正常' : '已停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="Pro 买断" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.proLifetime ? 'warning' : 'info'">{{ row.proLifetime ? 'Pro 永久' : '免费' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="云空间到期" min-width="150">
        <template #default="{ row }">{{ row.cloudActive ? formatDateTime(row.cloudExpireAt) : '未扩容/已到期' }}</template>
      </el-table-column>
      <el-table-column label="存储用量" min-width="200">
        <template #default="{ row }">
          <div class="storage-cell">
            <span>{{ formatBytes(row.storageUsedBytes) }} / {{ formatBytes(row.storageQuotaBytes) }}</span>
            <el-progress :percentage="quotaPct(row)" :status="row.storageExceeded ? 'exception' : undefined" :show-text="false" :stroke-width="6" />
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openAdjust(row)">调权</el-button>
          <el-button link :type="row.enabled ? 'danger' : 'success'" @click="toggleStatus(row)">
            {{ row.enabled ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="page-pagination">
      <el-pagination
        v-model:current-page="pageNum"
        :page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="手动调整用户权益" width="460px">
      <el-form label-width="120px">
        <el-form-item label="用户">{{ editing?.email }}</el-form-item>
        <el-form-item label="Pro 永久买断">
          <el-switch v-model="form.proLifetime" />
        </el-form-item>
        <el-form-item v-if="form.proLifetime && !editing?.proLifetime" label="同时签发 License">
          <el-switch v-model="form.issueLicenseIfPro" />
        </el-form-item>
        <el-form-item label="云空间延期天数">
          <el-input-number v-model="form.extendCloudDays" :min="0" :max="3650" />
        </el-form-item>
        <el-form-item label="云配额 (GB)">
          <el-input-number v-model="form.quotaGb" :min="0" :max="1024" :precision="1" />
        </el-form-item>
        <el-form-item label="清除云扩容">
          <el-switch v-model="form.clearCloud" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAdjust">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, type AdminUserRow } from '@/api/admin'
import { formatBytes, formatDateTime } from '@/utils/format'

const loading = ref(false)
const saving = ref(false)
const rows = ref<AdminUserRow[]>([])
const total = ref(0)
const pageNum = ref(1)
const size = 20
const filters = reactive<{ keyword: string; enabled?: boolean; proOnly: boolean }>({
  keyword: '',
  enabled: undefined,
  proOnly: false,
})

const dialogVisible = ref(false)
const editing = ref<AdminUserRow | null>(null)
const form = reactive({
  proLifetime: false,
  issueLicenseIfPro: true,
  extendCloudDays: 0,
  quotaGb: 0,
  clearCloud: false,
})

function quotaPct(row: AdminUserRow): number {
  if (!row.storageQuotaBytes || row.storageQuotaBytes >= Number.MAX_SAFE_INTEGER / 2) return 0
  return Math.min(100, Math.round((row.storageUsedBytes / row.storageQuotaBytes) * 100))
}

async function load() {
  loading.value = true
  try {
    const res = await adminApi.listUsers({
      keyword: filters.keyword || undefined,
      enabled: filters.enabled,
      proOnly: filters.proOnly || undefined,
      page: pageNum.value - 1,
      size,
    })
    rows.value = res.items
    total.value = res.total
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载用户失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

async function toggleStatus(row: AdminUserRow) {
  const next = !row.enabled
  await ElMessageBox.confirm(`确定${next ? '启用' : '停用'}用户「${row.email}」？`, '确认操作', { type: 'warning' })
  try {
    await adminApi.updateUserStatus(row.id, next)
    ElMessage.success(next ? '已启用' : '已停用')
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  }
}

function openAdjust(row: AdminUserRow) {
  editing.value = row
  form.proLifetime = row.proLifetime
  form.issueLicenseIfPro = true
  form.extendCloudDays = 0
  form.quotaGb = 0
  form.clearCloud = false
  dialogVisible.value = true
}

async function saveAdjust() {
  if (!editing.value) return
  saving.value = true
  try {
    await adminApi.adjustEntitlement(editing.value.id, {
      proLifetime: form.proLifetime,
      issueLicenseIfPro: form.issueLicenseIfPro,
      extendCloudDays: form.extendCloudDays > 0 ? form.extendCloudDays : undefined,
      storageQuotaBytes: form.quotaGb > 0 ? Math.round(form.quotaGb * 1024 * 1024 * 1024) : undefined,
      clearCloud: form.clearCloud || undefined,
    })
    ElMessage.success('权益已更新')
    dialogVisible.value = false
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.storage-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}
</style>
