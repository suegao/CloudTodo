<template>
  <div v-loading="loading" class="dashboard-view">
    <div class="kpi-grid">
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">总用户 / 已停用</div>
        <div class="kpi-value">{{ overview?.totalUsers ?? 0 }} <small>/ {{ overview?.disabledUsers ?? 0 }}</small></div>
      </el-card>
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">Pro 买断 / 云扩容有效</div>
        <div class="kpi-value">{{ overview?.proUsers ?? 0 }} <small>/ {{ overview?.activeCloudUsers ?? 0 }}</small></div>
      </el-card>
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">累计营收 / 本月营收</div>
        <div class="kpi-value">{{ formatYuan(overview?.revenueCentsTotal) }} <small>/ {{ formatYuan(overview?.revenueCentsMonth) }}</small></div>
      </el-card>
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">今日成交订单 / 金额</div>
        <div class="kpi-value">{{ overview?.paidOrdersToday ?? 0 }} <small>/ {{ formatYuan(overview?.revenueCentsToday) }}</small></div>
      </el-card>
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">有效 License / 未使用兑换码</div>
        <div class="kpi-value">{{ overview?.activeLicenses ?? 0 }} <small>/ {{ overview?.unusedRedeemCodes ?? 0 }}</small></div>
      </el-card>
      <el-card shadow="never" class="kpi-card">
        <div class="kpi-label">全站已用附件存储</div>
        <div class="kpi-value">{{ formatBytes(overview?.totalStorageUsedBytes) }}</div>
      </el-card>
    </div>

    <div class="page-card" style="margin-top: 20px">
      <div class="section-head">
        <span>最近订单</span>
        <el-button size="small" @click="loadData">刷新</el-button>
      </div>
      <el-table :data="overview?.recentOrders || []" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="170">
          <template #default="{ row }"><span class="mono-text">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column prop="productName" label="商品" min-width="180" />
        <el-table-column prop="channel" label="渠道" width="100" />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">{{ formatYuan(row.amountCents) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.payStatus)">{{ row.payStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="160">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi, type DashboardOverviewDto, type PayStatus } from '@/api/admin'
import { formatBytes, formatDateTime, formatYuan } from '@/utils/format'

const loading = ref(false)
const overview = ref<DashboardOverviewDto | null>(null)

function statusTag(status: PayStatus) {
  if (status === 'PAID') return 'success'
  if (status === 'PENDING') return 'warning'
  if (status === 'REFUNDED') return 'danger'
  return 'info'
}

async function loadData() {
  loading.value = true
  try {
    overview.value = await adminApi.overview()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载看板失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}
.kpi-card {
  border-radius: 10px;
}
.kpi-label {
  font-size: 13px;
  color: #6b7280;
  margin-bottom: 8px;
}
.kpi-value {
  font-size: 22px;
  font-weight: 700;
  color: #111827;
}
.kpi-value small {
  font-size: 14px;
  font-weight: 500;
  color: #6b7280;
}
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  font-weight: 600;
}
</style>
