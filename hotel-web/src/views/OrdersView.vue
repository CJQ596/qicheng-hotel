<script setup lang="ts">
import OrderActions from '../components/OrderActions.vue'
import { isSandbox, openCashier, sandboxAction } from '../sandbox'
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { ElTable, ElTableColumn, ElPagination, ElDrawer, ElTabs, ElTabPane, ElDescriptions, ElDescriptionsItem, ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import { ElDialog, ElRate, ElInputNumber } from 'element-plus'
import { cancelOrder, getMyOrders, getOrderDetail, payOrder } from '@/api/order'
import type { OrderDetailVO, OrderVO } from '@/types'
import { formatMoney, orderStatusLabel, orderStatusType } from '@/utils/format'

const tabs = [
  { label: '全部', value: 'all' },
  { label: '待支付', value: '1' },
  { label: '待入住', value: '2' },
  { label: '入住中', value: '4' },
  { label: '已完成', value: '5' },
  { label: '已取消', value: '6' },
  { label: '已退款', value: '7' }
]

const activeTab = ref('all')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const orders = ref<OrderVO[]>([])
const loading = ref(false)
const actingId = ref<number | null>(null)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<OrderDetailVO | null>(null)

async function load() {
  loading.value = true
  try {
    const status = activeTab.value === 'all' ? undefined : Number(activeTab.value)
    const page = await getMyOrders({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      orderStatus: status
    })
    orders.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}

watch(activeTab, () => {
  if (pageNum.value === 1) load()
  else pageNum.value = 1
})
watch(pageNum, load)

onMounted(load)

const review = ref<OrderVO>()
const score = ref(5)
const content = ref('')
const paying = ref<OrderVO>()
const checking = ref(false)
let timer: number | undefined
onUnmounted(() => window.clearInterval(timer))

async function refreshTrade(order: OrderVO, manual = true) {
  if (checking.value) return
  if (!order.sandboxEnabled) {
    ElMessage.warning('当前服务未开启支付宝沙箱，请联系前台核实')
    return
  }
  checking.value = true
  try {
    const updated = await sandboxAction(order, 'sync')
    if (updated.orderStatus !== 1 && updated.payStatus !== 3) {
      if (paying.value?.id === order.id) paying.value = undefined
      ElMessage.success(updated.payStatus === 1 ? '支付宝沙箱支付成功' : updated.orderStatusDesc || '订单已更新')
      await load()
    } else if (manual) {
      ElMessage.info(updated.payStatus === 3 ? '退款处理中，请稍后查询' : '尚未查到付款，请在沙箱收银台完成支付')
    }
  } catch {
    window.clearInterval(timer)
  } finally { checking.value = false }
}

watch(paying, order => {
  window.clearInterval(timer)
  if (order && isSandbox(order) && order.sandboxEnabled) {
    timer = window.setInterval(() => {
      if (!document.hidden && !actingId.value) void refreshTrade(order, false)
    }, 6000)
  }
})

async function startSandbox(order: OrderVO) {
  actingId.value = order.id
  try {
    if (!await openCashier(order)) {
      ElMessage.warning('请允许此网站打开新窗口后重试')
      return
    }
    paying.value = { ...order, payType: 'ALIPAY_SANDBOX' }
    await load()
  } finally { actingId.value = null }
}

const available = ref(0)
const points = ref(0)

async function startPay(order: OrderVO) {
  points.value = 0
  if (!isSandbox(order)) available.value = (await api.get<{points:number}>('/user/member/info')).points
  paying.value = order
}

async function publish(order: OrderVO) {
  actingId.value = order.id
  try {
    await api.post('/user/comment/publish', undefined, {
      orderNo:order.orderNo, roomTypeId:order.roomTypeId, score:score.value, content:content.value.trim()
    })
    review.value = undefined
    ElMessage.success('评价已发布')
  } finally { actingId.value = null }
}

async function refund(order: OrderVO) {
  if (isSandbox(order) && !order.sandboxEnabled) {
    ElMessage.warning('当前服务未开启支付宝沙箱，请联系前台核实')
    return
  }
  const message = isSandbox(order)
    ? '将原路退回沙箱款项 ' + formatMoney(order.payPrice ?? order.totalPrice) + '，收回赠送积分，退款成功后释放房量。是否继续？'
    : '模拟退款将释放房量并撤销本次积分变动，是否继续？'
  if (!await ElMessageBox.confirm(message, '入住前退款', { confirmButtonText:'确认退款' }).catch(() => false)) return
  actingId.value = order.id
  try {
    if (isSandbox(order)) {
      const result = await sandboxAction(order, 'refund')
      if (result.payStatus === 2) ElMessage.success('支付宝沙箱已全额退款')
      else ElMessage.info('退款处理中，请稍后查询')
    } else {
      await api.post('/user/order/refund/' + order.id)
      ElMessage.success('退款成功')
    }
  } finally {
    actingId.value = null
    await load()
  }
}

async function handlePay(order: OrderVO) {
  try {
    await ElMessageBox.confirm(`确认支付订单 ${order.orderNo}？`, '模拟支付', {
      type: 'warning',
      confirmButtonText: '确认支付',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  actingId.value = order.id
  try {
    if (points.value) {
      await api.post('/user/order/pay/' + order.id + '/points', undefined, {usePoints:points.value})
    } else await payOrder(order.id)
    paying.value = undefined
    ElMessage.success('支付成功')
    await load()
  } catch {
    await load()
  } finally {
    actingId.value = null
  }
}

async function handleCancel(order: OrderVO) {
  try {
    await ElMessageBox.confirm(`确认取消订单 ${order.orderNo}？`, '取消订单', {
      type: 'warning',
      confirmButtonText: '取消订单',
      cancelButtonText: '返回'
    })
  } catch {
    return
  }
  actingId.value = order.id
  try {
    if (isSandbox(order)) {
      const result = await sandboxAction(order, 'cancel')
      if (result.orderStatus === 6) ElMessage.success('订单已取消')
      else ElMessage.info('订单状态已变更，请核对支付结果')
    } else {
      await cancelOrder(order.id)
      ElMessage.success('订单已取消')
    }
    await load()
  } catch {
    await load()
  } finally {
    actingId.value = null
  }
}

async function openDetail(order: OrderVO) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getOrderDetail(order.id)
  } finally {
    detailLoading.value = false
  }
}
</script>

<template>
  <div>
    <h2 class="page-title">我的订单</h2>

    <p class="muted">请在 30 分钟内支付。入住前可申请原路退款。</p>
    <el-tabs v-model="activeTab" class="order-tabs">
      <el-tab-pane v-for="tab in tabs" :key="tab.value" :label="tab.label" :name="tab.value" />
    </el-tabs>

    <div v-loading="loading" class="mobile-orders">
      <article v-for="row in orders" :key="row.id">
        <header><strong>{{ row.typeName }}</strong>
          <el-tag :type="orderStatusType(row.orderStatus)">{{ row.payStatus === 3 ? '退款处理中' : orderStatusLabel(row.orderStatus) }}</el-tag>
        </header>
        <p>{{ row.checkIn }} 至 {{ row.checkOut }} · {{ row.days }} 晚</p>
        <p class="muted">{{ row.orderNo }} <span v-if="row.roomNum"> · 房号 {{ row.roomNum }}</span></p>
        <footer><b class="price">{{ formatMoney(row.payPrice ?? row.totalPrice) }}</b>
          <OrderActions :row="row" :acting-id="actingId" @sync="refreshTrade" @refund="refund" @pay="startPay"
            @review="review=$event; score=5; content=''" @detail="openDetail" @cancel="handleCancel" />
        </footer>
      </article>
      <el-empty v-if="!loading && !orders.length" description="暂无订单"/>
    </div>
    <el-table v-loading="loading" :data="orders" stripe class="order-table" empty-text="暂无订单">
      <el-table-column prop="orderNo" label="订单号" min-width="190" />
      <el-table-column label="房型" min-width="130">
        <template #default="{ row }">{{ row.typeName || `房型 ${row.roomTypeId}` }}</template>
      </el-table-column>
      <el-table-column label="房间" width="100">
        <template #default="{ row }">
          <span v-if="row.roomNum">{{ row.roomNum }}</span>
          <span v-else-if="[6,7].includes(row.orderStatus)">—</span>
          <el-tag v-else size="small" type="info">待分配</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="日期" min-width="190">
        <template #default="{ row }">{{ row.checkIn }} ~ {{ row.checkOut }}</template>
      </el-table-column>
      <el-table-column prop="days" label="间夜" width="70" align="center" />
      <el-table-column label="金额" width="110">
        <template #default="{ row }">
          <span class="price">{{ formatMoney(row.payPrice ?? row.totalPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="130">
        <template #default="{ row }">
          <el-tag :type="orderStatusType(row.orderStatus)" size="small">
            {{ row.payStatus === 3 ? '退款处理中' : orderStatusLabel(row.orderStatus) }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column label="操作" width="155" fixed="right">
        <template #default="{ row }">
          <OrderActions :row="row as OrderVO" :acting-id="actingId" @sync="refreshTrade" @refund="refund" @pay="startPay"
            @review="review=$event; score=5; content=''" @detail="openDetail" @cancel="handleCancel" />
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="pageNum"
        :page-size="pageSize"
        :total="total"
        layout="total, prev, pager, next"
        background
      />
    </div>

    <el-dialog :model-value="!!paying" title="订单支付" width="min(440px,92vw)" @close="paying=undefined">
      <div v-if="paying">
        <p><strong>{{ paying.typeName }}</strong> · {{ paying.days }} 晚 · {{ formatMoney(paying.payPrice ?? paying.totalPrice) }}</p>
        <section v-if="paying.sandboxEnabled" class="sandbox">
          <strong>支付宝沙箱</strong>
          <p v-if="isSandbox(paying)">请使用沙箱买家账号付款。此订单已锁定沙箱渠道，付款后本页自动查询。</p>
          <p v-else>仅使用沙箱余额，不扣真钱。打开收银台后，此单无法改用模拟支付或积分抵扣。</p>
          <el-button type="primary" :loading="!!actingId" @click="startSandbox(paying)">
            {{ isSandbox(paying) ? '重新打开收银台' : '打开沙箱收银台' }}
          </el-button>
          <el-button v-if="isSandbox(paying)" :loading="checking" @click="refreshTrade(paying)">查询支付结果</el-button>
        </section>
        <p v-else-if="isSandbox(paying)">当前服务未开启支付宝沙箱，请联系前台核实。</p>
        <template v-if="!isSandbox(paying)">
          <strong>模拟支付</strong>
          <p>积分抵扣 · 每 100 分抵 1 元，可用 {{ available }} 分</p>
          <el-input-number v-model="points" :precision="0" :min="0" :max="Math.min(available, Math.floor((paying.payPrice ?? paying.totalPrice)*100))" />
          <p>应付 {{ formatMoney((paying.payPrice ?? paying.totalPrice) - (points || 0)/100) }}</p>
          <el-button type="primary" :loading="!!actingId" @click="handlePay(paying)">继续模拟支付</el-button>
        </template>
      </div>
    </el-dialog>
    <el-dialog :model-value="!!review" title="评价入住体验" width="min(440px,92vw)" @close="review=undefined">
      <el-rate v-model="score" />
      <el-input v-model="content" type="textarea" :rows="4" maxlength="400" placeholder="分享房间和服务体验" />
      <template #footer><el-button v-if="review" type="primary" :disabled="!content.trim() || !score" :loading="!!actingId" @click="publish(review)">发布评价</el-button></template>
    </el-dialog>
    <el-drawer v-model="detailVisible" title="订单详情" size="min(420px, 100vw)">
      <div v-loading="detailLoading" class="detail-body">
        <el-descriptions v-if="detail" :column="1" border>
          <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="orderStatusType(detail.orderStatus)" size="small">
              {{ orderStatusLabel(detail.orderStatus) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="房型">{{ detail.typeName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="房间">{{ detail.roomNum || ([6,7].includes(detail.orderStatus) ? '—' : '入住时分配') }}</el-descriptions-item>
          <el-descriptions-item label="日期">
            {{ detail.checkIn }} ~ {{ detail.checkOut }}（{{ detail.days }} 晚）
          </el-descriptions-item>
          <el-descriptions-item label="总价">{{ formatMoney(detail.totalPrice) }}</el-descriptions-item>
          <el-descriptions-item label="应付">{{ formatMoney(detail.payPrice) }}</el-descriptions-item>
          <el-descriptions-item label="支付方式">{{ isSandbox(detail) ? '支付宝沙箱' : '模拟支付' }} · {{ detail.payStatusDesc }}</el-descriptions-item>
          <el-descriptions-item label="支付流水">{{ detail.transactionId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="下单时间">{{ detail.createTime || '-' }}</el-descriptions-item>
          <el-descriptions-item label="入住人">{{ detail.customerName || '-' }}</el-descriptions-item>
        </el-descriptions>
        <el-empty v-else-if="!detailLoading" description="未获取到订单详情" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.sandbox {
  padding: 16px;
  margin: 16px 0;
  border-radius: 12px;
  background: var(--el-color-primary-light-9);
  line-height: 1.6;
}

.order-tabs {
  margin-bottom: 8px;
}

.order-table {
  background: #fff;
  border-radius: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.detail-body {
  min-height: 120px;
}
.mobile-orders { display:none }
@media(max-width:720px) {
  .order-table { display:none }
  .mobile-orders { display:block }
  article { background:white; padding:16px; margin-bottom:14px; border-radius:16px; font-size:14px }
  article header, article footer { display:flex; align-items:center; flex-wrap:wrap; gap:6px }
  article header { justify-content:space-between; color:var(--brand) }
  article footer { border-top:1px solid #eee; padding-top:10px }
  article .price { margin-right:auto; font-size:16px }
  .pager { overflow:auto; justify-content:start }
}
</style>
