<template>
  <div class="page-card">
    <div class="page-toolbar">
      <el-input v-model="filters.keyword" placeholder="搜索订单号 / 用户 ID / 商品编码 / 流水号" clearable style="width: 280px" @keyup.enter="search" />
      <el-select v-model="filters.payStatus" placeholder="支付状态" clearable style="width: 130px" @change="search">
        <el-option label="PENDING" value="PENDING" />
        <el-option label="PAID" value="PAID" />
        <el-option label="REFUNDED" value="REFUNDED" />
        <el-option label="CLOSED" value="CLOSED" />
      </el-select>
      <el-select v-model="filters.channel" placeholder="渠道" clearable style="width: 130px" @change="search">
        <el-option label="VIBEPAY" value="VIBEPAY" />
        <el-option label="REDEEM" value="REDEEM" />
        <el-option label="MANUAL" value="MANUAL" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button type="success" @click="openManualDialog">手动补单</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="orderNo" label="订单号" min-width="170">
        <template #default="{ row }"><span class="mono-text">{{ row.orderNo }}</span></template>
      </el-table-column>
      <el-table-column prop="userId" label="用户 ID" min-width="140">
        <template #default="{ row }"><span class="mono-text">{{ row.userId }}</span></template>
      </el-table-column>
      <el-table-column prop="productName" label="商品" min-width="170" />
      <el-table-column prop="channel" label="渠道" width="100" />
      <el-table-column label="金额" width="90">
        <template #default="{ row }">{{ formatYuan(row.amountCents) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.payStatus)">{{ row.payStatus }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="支付时间" min-width="150">
        <template #default="{ row }">{{ formatDateTime(row.paidAt) }}</template>
      </el-table-column>
      <el-table-column label="备注" min-width="140" prop="remark" show-overflow-tooltip />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.payStatus === 'PENDING'" link type="primary" @click="markPaid(row)">补单已付</el-button>
          <el-button v-if="row.payStatus === 'PAID'" link type="danger" @click="refund(row)">退款</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="page-pagination">
      <el-pagination v-model:current-page="pageNum" :page-size="size" :total="total" layout="total, prev, pager, next" @current-change="load" />
    </div>

    <el-dialog v-model="manualVisible" title="创建手动补单并发权" width="460px">
      <el-form label-width="100px">
        <el-form-item label="用户 ID"><el-input v-model="manualForm.userId" placeholder="用户 external_id (UUID)" /></el-form-item>
        <el-form-item label="商品">
          <el-select v-model="manualForm.productId" style="width: 100%">
            <el-option v-for="p in products" :key="p.id" :label="`${p.name} (${formatYuan(p.priceCents)})`" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额(分)"><el-input-number v-model="manualForm.amountCents" :min="0" :max="10000000" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="manualForm.remark" placeholder="如：线下转账补单" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="manualVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitManual">确认补单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, type OrderDto, type PayStatus, type ProductDto } from '@/api/admin'
import { formatDateTime, formatYuan } from '@/utils/format'

const loading = ref(false)
const saving = ref(false)
const rows = ref<OrderDto[]>([])
const products = ref<ProductDto[]>([])
const total = ref(0)
const pageNum = ref(1)
const size = 20
const filters = reactive({ keyword: '', payStatus: '', channel: '' })

const manualVisible = ref(false)
const manualForm = reactive({ userId: '', productId: '', amountCents: 0, remark: '' })

function statusTag(status: PayStatus) {
  if (status === 'PAID') return 'success'
  if (status === 'PENDING') return 'warning'
  if (status === 'REFUNDED') return 'danger'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await adminApi.listOrders({
      keyword: filters.keyword || undefined,
      payStatus: filters.payStatus || undefined,
      channel: filters.channel || undefined,
      page: pageNum.value - 1,
      size,
    })
    rows.value = res.items
    total.value = res.total
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载订单失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

async function openManualDialog() {
  products.value = await adminApi.listProducts()
  manualForm.userId = ''
  manualForm.productId = products.value[0]?.id || ''
  manualForm.amountCents = products.value[0]?.priceCents || 0
  manualForm.remark = ''
  manualVisible.value = true
}

async function submitManual() {
  if (!manualForm.userId.trim() || !manualForm.productId) {
    ElMessage.warning('请填写用户 ID 并选择商品')
    return
  }
  saving.value = true
  try {
    await adminApi.createManualOrder({
      userId: manualForm.userId.trim(),
      productId: manualForm.productId,
      amountCents: manualForm.amountCents,
      remark: manualForm.remark || undefined,
    })
    ElMessage.success('补单并发权成功')
    manualVisible.value = false
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '补单失败')
  } finally {
    saving.value = false
  }
}

async function markPaid(row: OrderDto) {
  const { value } = await ElMessageBox.prompt('可选填写外部流水号作为补单凭证', '补单标记已支付', {
    confirmButtonText: '确认结算',
    cancelButtonText: '取消',
  })
  try {
    await adminApi.markOrderPaid(row.id, { channelTradeNo: value || undefined, remark: '后台手动补单' })
    ElMessage.success('订单已结算并发权')
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '补单失败')
  }
}

async function refund(row: OrderDto) {
  const isOnline = row.channel === 'VIBEPAY'
  const hint = isOnline
    ? '将先调用支付渠道原路退款，成功后再回收权益并吊销关联 License。若已线下退款（微信/转账），请在弹出的确认框中选择「已线下退款」。'
    : '该订单无线上资金流（兑换码/手动补单），将按线下退款登记处理，并在同一事务内回收权益与吊销 License。'
  try {
    await ElMessageBox.confirm(hint, `退款订单 ${row.orderNo}`, {
      confirmButtonText: '确认退款',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  const offline = isOnline
    ? await ElMessageBox.confirm(
        '是否已在线下完成退款（微信/银行转账等）？选择「已线下退款」将跳过渠道原路退款。',
        '退款方式',
        { confirmButtonText: '已线下退款', cancelButtonText: '走渠道原路退款', type: 'info' },
      )
        .then(() => true)
        .catch(() => false)
    : true
  let remark: string | undefined
  try {
    const { value } = await ElMessageBox.prompt('退款原因（可选，将写入订单备注与审计流水）', '退款备注', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPlaceholder: '如：用户申请退款',
    })
    remark = value || undefined
  } catch {
    return
  }
  try {
    await adminApi.refundOrder(row.id, remark, offline)
    ElMessage.success(offline ? '退款已登记（线下），权益已回收' : '渠道退款成功，权益已回收')
    load()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '退款失败')
  }
}

onMounted(load)
</script>
