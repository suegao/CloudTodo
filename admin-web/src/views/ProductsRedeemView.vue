<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="商品 SKU" name="products">
        <div class="page-toolbar">
          <el-button type="primary" @click="openCreateProduct">新建商品</el-button>
          <el-button @click="loadProducts">刷新</el-button>
        </div>
        <el-table v-loading="loadingProducts" :data="products" stripe>
          <el-table-column prop="code" label="SKU 编码" width="160">
            <template #default="{ row }"><span class="mono-text">{{ row.code }}</span></template>
          </el-table-column>
          <el-table-column prop="name" label="名称" min-width="200" />
          <el-table-column prop="productType" label="类型" width="110" />
          <el-table-column label="价格" width="100">
            <template #default="{ row }">{{ formatYuan(row.priceCents) }}</template>
          </el-table-column>
          <el-table-column label="有效期" width="90">
            <template #default="{ row }">{{ row.durationDays ? `${row.durationDays} 天` : '永久' }}</template>
          </el-table-column>
          <el-table-column label="云配额" width="110">
            <template #default="{ row }">{{ row.storageQuotaBytes ? formatBytes(row.storageQuotaBytes) : '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '在售' : '下架' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEditProduct(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="兑换码管理" name="redeem">
        <div class="page-toolbar">
          <el-input v-model="redeemFilters.batchNo" placeholder="批次号" clearable style="width: 170px" @keyup.enter="searchRedeem" />
          <el-input v-model="redeemFilters.keyword" placeholder="兑换码 / 用户 ID / 备注" clearable style="width: 220px" @keyup.enter="searchRedeem" />
          <el-select v-model="redeemFilters.status" placeholder="状态" clearable style="width: 120px" @change="searchRedeem">
            <el-option label="UNUSED" value="UNUSED" />
            <el-option label="USED" value="USED" />
            <el-option label="VOID" value="VOID" />
          </el-select>
          <el-button type="primary" @click="searchRedeem">查询</el-button>
          <el-button type="success" @click="openBatchDialog">批量生成</el-button>
          <el-button @click="exportCsv">导出当前页 CSV</el-button>
        </div>

        <el-table v-loading="loadingCodes" :data="codes" stripe>
          <el-table-column prop="code" label="兑换码" min-width="160">
            <template #default="{ row }"><span class="mono-text">{{ row.code }}</span></template>
          </el-table-column>
          <el-table-column prop="productName" label="关联商品" min-width="170" />
          <el-table-column prop="batchNo" label="批次号" width="160">
            <template #default="{ row }"><span class="mono-text">{{ row.batchNo }}</span></template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="codeTag(row.redeemStatus)">{{ row.redeemStatus }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="usedByUserId" label="核销用户" min-width="140">
            <template #default="{ row }"><span class="mono-text">{{ row.usedByUserId || '—' }}</span></template>
          </el-table-column>
          <el-table-column label="核销时间" min-width="150">
            <template #default="{ row }">{{ formatDateTime(row.usedAt) }}</template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.redeemStatus === 'UNUSED'" link type="danger" @click="voidCode(row)">作废</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="page-pagination">
          <el-pagination v-model:current-page="pageNum" :page-size="size" :total="total" layout="total, prev, pager, next" @current-change="loadCodes" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="productDialog" :title="editingProductId ? '编辑商品' : '新建商品'" width="480px">
      <el-form label-width="110px">
        <el-form-item label="SKU 编码"><el-input v-model="productForm.code" /></el-form-item>
        <el-form-item label="商品名称"><el-input v-model="productForm.name" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="productForm.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="productForm.productType" style="width: 100%">
            <el-option label="LICENSE（永久买断）" value="LICENSE" />
            <el-option label="CLOUD_SUB（云扩容）" value="CLOUD_SUB" />
          </el-select>
        </el-form-item>
        <el-form-item label="价格（分）"><el-input-number v-model="productForm.priceCents" :min="0" :max="10000000" /></el-form-item>
        <el-form-item v-if="productForm.productType === 'CLOUD_SUB'" label="有效天数">
          <el-input-number v-model="productForm.durationDays" :min="1" :max="3650" />
        </el-form-item>
        <el-form-item v-if="productForm.productType === 'CLOUD_SUB'" label="云配额(GB)">
          <el-input-number v-model="productForm.quotaGb" :min="1" :max="1024" />
        </el-form-item>
        <el-form-item label="上架销售"><el-switch v-model="productForm.enabled" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="productDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveProduct">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="batchDialog" title="批量生成兑换码" width="440px">
      <el-form label-width="100px">
        <el-form-item label="关联商品">
          <el-select v-model="batchForm.productId" style="width: 100%">
            <el-option v-for="p in products" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量"><el-input-number v-model="batchForm.count" :min="1" :max="500" /></el-form-item>
        <el-form-item label="批次号"><el-input v-model="batchForm.batchNo" placeholder="留空自动生成" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="batchForm.remark" placeholder="如：爱发电 12 月批次" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitBatch">生成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, type ProductDto, type ProductType, type RedeemCodeRow, type RedeemStatus } from '@/api/admin'
import { formatBytes, formatDateTime, formatYuan } from '@/utils/format'

const activeTab = ref('products')
const loadingProducts = ref(false)
const loadingCodes = ref(false)
const saving = ref(false)
const products = ref<ProductDto[]>([])
const codes = ref<RedeemCodeRow[]>([])
const total = ref(0)
const pageNum = ref(1)
const size = 20

const redeemFilters = reactive({ batchNo: '', keyword: '', status: '' })

const productDialog = ref(false)
const editingProductId = ref('')
const productForm = reactive<{
  code: string
  name: string
  description: string
  productType: ProductType
  priceCents: number
  durationDays: number
  quotaGb: number
  enabled: boolean
}>({
  code: '',
  name: '',
  description: '',
  productType: 'LICENSE',
  priceCents: 9900,
  durationDays: 365,
  quotaGb: 5,
  enabled: true,
})

const batchDialog = ref(false)
const batchForm = reactive({ productId: '', count: 10, batchNo: '', remark: '' })

function codeTag(status: RedeemStatus) {
  if (status === 'UNUSED') return 'success'
  if (status === 'USED') return 'info'
  return 'danger'
}

async function loadProducts() {
  loadingProducts.value = true
  try {
    products.value = await adminApi.listProducts()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载商品失败')
  } finally {
    loadingProducts.value = false
  }
}

async function loadCodes() {
  loadingCodes.value = true
  try {
    const res = await adminApi.listRedeemCodes({
      batchNo: redeemFilters.batchNo || undefined,
      keyword: redeemFilters.keyword || undefined,
      status: redeemFilters.status || undefined,
      page: pageNum.value - 1,
      size,
    })
    codes.value = res.items
    total.value = res.total
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '加载兑换码失败')
  } finally {
    loadingCodes.value = false
  }
}

function searchRedeem() {
  pageNum.value = 1
  loadCodes()
}

function openCreateProduct() {
  editingProductId.value = ''
  Object.assign(productForm, {
    code: '',
    name: '',
    description: '',
    productType: 'LICENSE',
    priceCents: 9900,
    durationDays: 365,
    quotaGb: 5,
    enabled: true,
  })
  productDialog.value = true
}

function openEditProduct(p: ProductDto) {
  editingProductId.value = p.id
  Object.assign(productForm, {
    code: p.code,
    name: p.name,
    description: p.description || '',
    productType: p.productType,
    priceCents: p.priceCents,
    durationDays: p.durationDays || 365,
    quotaGb: p.storageQuotaBytes ? Math.round(p.storageQuotaBytes / 1024 / 1024 / 1024) : 5,
    enabled: p.enabled,
  })
  productDialog.value = true
}

async function saveProduct() {
  saving.value = true
  try {
    const payload = {
      code: productForm.code.trim(),
      name: productForm.name.trim(),
      description: productForm.description || undefined,
      productType: productForm.productType,
      priceCents: productForm.priceCents,
      durationDays: productForm.productType === 'CLOUD_SUB' ? productForm.durationDays : null,
      storageQuotaBytes: productForm.productType === 'CLOUD_SUB' ? productForm.quotaGb * 1024 * 1024 * 1024 : null,
      enabled: productForm.enabled,
    }
    if (editingProductId.value) {
      await adminApi.updateProduct(editingProductId.value, payload)
    } else {
      await adminApi.createProduct(payload)
    }
    ElMessage.success('商品已保存')
    productDialog.value = false
    loadProducts()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function openBatchDialog() {
  batchForm.productId = products.value[0]?.id || ''
  batchForm.count = 10
  batchForm.batchNo = ''
  batchForm.remark = ''
  batchDialog.value = true
}

async function submitBatch() {
  if (!batchForm.productId) {
    ElMessage.warning('请选择关联商品')
    return
  }
  saving.value = true
  try {
    const created = await adminApi.generateRedeemBatch({
      productId: batchForm.productId,
      count: batchForm.count,
      batchNo: batchForm.batchNo || undefined,
      remark: batchForm.remark || undefined,
    })
    ElMessage.success(`已生成 ${created.length} 个兑换码`)
    batchDialog.value = false
    activeTab.value = 'redeem'
    loadCodes()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '生成失败')
  } finally {
    saving.value = false
  }
}

async function voidCode(row: RedeemCodeRow) {
  await ElMessageBox.confirm(`确定作废兑换码「${row.code}」？`, '确认作废', { type: 'warning' })
  try {
    await adminApi.voidRedeemCode(row.id)
    ElMessage.success('已作废')
    loadCodes()
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  }
}

function exportCsv() {
  if (!codes.value.length) {
    ElMessage.info('当前页无数据可导出')
    return
  }
  const header = ['code', 'productCode', 'productName', 'batchNo', 'redeemStatus', 'usedByUserId', 'remark']
  const lines = [header.join(',')]
  for (const c of codes.value) {
    lines.push(
      header
        .map((k) => `"${String((c as unknown as Record<string, unknown>)[k] ?? '').replace(/"/g, '""')}"`)
        .join(','),
    )
  }
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `redeem-codes-p${pageNum.value}.csv`
  link.click()
  URL.revokeObjectURL(url)
}

onMounted(() => {
  loadProducts()
  loadCodes()
})
</script>
