<template>
  <div class="page-card">
    <div class="page-toolbar">
      <el-input v-model="filters.keyword" placeholder="搜索 License Key / 用户 ID / 实例 ID" clearable style="width: 280px" @keyup.enter="search" />
      <el-select v-model="filters.status" placeholder="状态" clearable style="width: 130px" @change="search">
        <el-option label="ACTIVE" value="ACTIVE" />
        <el-option label="REVOKED" value="REVOKED" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="licenseKey" label="License Key" min-width="190">
        <template #default="{ row }">
          <span class="mono-text">{{ row.licenseKey }}</span>
          <el-button link type="primary" size="small" style="margin-left: 6px" @click="onCopy(row.licenseKey)">复制</el-button>
        </template>
      </el-table-column>
      <el-table-column prop="userId" label="所属用户 ID" min-width="150">
        <template #default="{ row }"><span class="mono-text">{{ row.userId }}</span></template>
      </el-table-column>
      <el-table-column prop="orderId" label="关联订单 ID" min-width="150">
        <template #default="{ row }"><span class="mono-text">{{ row.orderId || '手动签发' }}</span></template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.licenseStatus === 'ACTIVE' ? 'success' : 'danger'">{{ row.licenseStatus }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="绑定实例" min-width="150">
        <template #default="{ row }"><span class="mono-text">{{ row.boundInstanceId || '未绑定' }}</span></template>
      </el-table-column>
      <el-table-column label="最近解绑/换绑" min-width="150">
        <template #default="{ row }">{{ formatDateTime(row.lastRebindAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.boundInstanceId" link type="warning" @click="unbind(row)">强制解绑</el-button>
          <el-button v-if="row.licenseStatus === 'ACTIVE'" link type="danger" @click="revoke(row)">吊销</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="page-pagination">
      <el-pagination v-model:current-page="pageNum" :page-size="size" :total="total" layout="total, prev, pager, next" @current-change="load" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, type LicenseDto } from '@/api/admin'
import { copyText, formatDateTime } from '@/utils/format'

const loading = ref(false)
const rows = ref<LicenseDto[]>([])
const total = ref(0)
const pageNum = ref(1)
const size = 20
const filters = reactive({ keyword: '', status: '' })

async function load() {
  loading.value = true
  try {
    const res = await adminApi.listLicenses({
      keyword: filters.keyword || undefined,
      status: filters.status || undefined,
      page: pageNum.value - 1,
      size,
    })
    rows.value = res.items
    total.value = res.total
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载 License 失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

async function onCopy(key: string) {
  const ok = await copyText(key)
  if (ok) ElMessage.success('已复制 License Key')
  else ElMessage.warning('复制失败，请手动复制')
}

async function unbind(row: LicenseDto) {
  await ElMessageBox.confirm(`确定强制解绑「${row.licenseKey}」的当前实例？`, '强制解绑', { type: 'warning' })
  try {
    await adminApi.unbindLicense(row.id)
    ElMessage.success('已强制解绑')
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  }
}

async function revoke(row: LicenseDto) {
  await ElMessageBox.confirm(`确定吊销「${row.licenseKey}」？吊销后将无法用于自部署激活。`, '吊销确认', { type: 'warning' })
  try {
    await adminApi.revokeLicense(row.id)
    ElMessage.success('已吊销')
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  }
}

onMounted(load)
</script>
