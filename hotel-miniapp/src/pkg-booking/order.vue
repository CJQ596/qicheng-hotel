<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { orderDetail, statuses, failure, actions, actionLabels, changeOrder, paymentDeadline, type Action, type Order } from '../api/orders'
import { useOrders } from '../stores/orders'
import { openReviews, returnToTab } from '../platform/navigation'
import { resource } from '../utils/resource'

import { memberInfo } from '../api/member'
import { personal } from '../utils/personal'
import { deduction } from './deduction'

const { session, data: member, error: balanceError, load: reloadBalance } = personal(memberInfo)
const input = ref('')
const orders = useOrders()
const visible = ref(false)
const notice = ref('')
const { data: order, error, loading, refresh } = resource<Order>()
const preview = computed(() => deduction(order.value?.payPrice ?? 0, member.value?.points ?? 0, input.value))
let id = 0
const pending = ref<Action>()
const busy = ref(false)
const now = ref(Date.now())
const available = computed(() => order.value ? actions(order.value, now.value) : [])
const minutes = computed(() => order.value ? Math.ceil((paymentDeadline(order.value.createTime) - now.value) / 60000) : 0)
let timer: ReturnType<typeof setInterval> | undefined

async function confirm() {
  const action = pending.value
  if (!action || busy.value || !order.value || !session.user || session.checking) return
  if (action === 'pay' && !preview.value.valid) return
  const points = action === 'pay' ? preview.value.points : 0
  pending.value = undefined
  if (!actions(order.value, Date.now()).includes(action)) {
    notice.value = '操作已过期，请核对最新状态'
    await load()
    return
  }
  busy.value = true
  try {
    await changeOrder(id, action, points)
    notice.value = actionLabels[action] + '成功'
  } catch (error) {
    if (!session.user) return
    const problem = failure(error)
    notice.value = problem.uncertain ? '操作结果未确认，请核对最新状态，勿重复提交' : problem.message
  } finally {
    busy.value = false
    reloadBalance()
    await load()
  }
}

async function load() {
  if (!visible.value || session.checking || !session.user || busy.value) return
  pending.value = undefined
  input.value = ''
  await refresh(async () => {
    if (!Number.isSafeInteger(id) || id <= 0) throw new Error('订单编号无效')
    try {
      return await orderDetail(id)
    } catch (e) {
      if (visible.value && failure(e).code === 404) {
        orders.locate('', '该订单已不可访问，已刷新本人订单')
        returnToTab('orders')
      }
      throw e
    }
  })
}
onLoad(query => { id = Number(query?.id) })
onShow(() => {
  visible.value = true
  now.value = Date.now()
  clearInterval(timer)
  timer = setInterval(() => { now.value = Date.now() }, 10000)
  load()
})
function leave() {
  visible.value = false
  clearInterval(timer)
}
onHide(leave)
onUnload(leave)
watch(() => session.checking, checking => { if (!checking) load() })
watch(() => session.user?.id, () => { order.value = undefined; pending.value = undefined; notice.value = '' })
</script>

<template>
  <view class="booking">
    <view v-if="loading || session.checking" class="hint">正在核对订单…</view>
    <view v-else-if="order && session.user">
      <view class="panel">
        <view class="title state">{{ statuses[order.orderStatus] }}</view>
        <view class="line"><text>{{ order.typeName || '房型已下架' }}</text><text>{{ order.days }} 晚 · 1 间</text></view>
        <view class="hint">{{ order.checkIn }} 至 {{ order.checkOut }}</view>
        <view class="line"><text>房号</text><text>{{ order.roomNum || '入住时安排' }}</text></view>
      </view>
      <view class="panel">
        <view>订单号 <text class="number" selectable>{{ order.orderNo }}</text></view>
        <view class="line"><text>房费</text>¥{{ order.totalPrice }}</view>
        <view class="line"><text>{{ order.orderStatus === 6 ? '取消金额' : ['应付', '已付', '已退'][order.payStatus] }}</text><text class="money">¥{{ order.payPrice }}</text></view>
        <view v-if="order.pointsDeduct" class="line">
          <text>{{ order.payStatus === 2 ? '已退回' : '积分抵扣' }} {{ order.pointsDeduct }} 分</text>
          <text>¥{{ (order.pointsDeduct / 100).toFixed(2) }}</text>
        </view>
        <view class="hint">下单时间 {{ order.createTime.replace('T', ' ') }}</view>
      </view>
      <view v-if="notice" class="notice">{{ notice }}</view>
      <view v-if="order.orderStatus === 1" class="hint">
        {{ minutes > 0 ? '剩余支付时间约 ' + minutes + ' 分钟' : '支付窗口已过，请取消订单或联系前台核实库存占用。' }}
      </view>
      <button v-if="order.orderStatus === 5" class="primary review" @tap="openReviews('id', order.id)">入住评价</button>
      <view v-if="pending" class="panel">
        <view class="title">确认{{ actionLabels[pending] }}？</view>
        <view class="hint">{{ pending === 'pay' ? '仅模拟支付，不会实际扣款。' : '确认后将释放全部间夜，操作不可撤销。' }}</view>
        <template v-if="pending === 'pay'">
          <view v-if="balanceError" class="notice" @tap="reloadBalance">积分查询失败，点击重试或直接模拟支付</view>
          <template v-if="member && preview.max">
            <view class="hint">可用 {{ member.points }} 分 · 100 积分抵 1 元</view>
            <view class="line">使用积分
              <input v-model="input" class="deduct" type="number" maxlength="10" placeholder="默认不抵扣" />
              <text @tap="input = String(preview.max)">最多抵扣</text>
            </view>
            <view v-if="!preview.valid" class="notice">请输入 0 至 {{ preview.max }} 的整数</view>
          </template>
          <view v-if="preview.valid" class="line">预计支付 <text class="money">¥{{ preview.remaining }}</text></view>
        </template>
        <button class="primary proceed" :disabled="pending === 'pay' && !preview.valid" @tap="confirm">确认{{ actionLabels[pending] }}</button>
        <button @tap="pending = undefined">暂不操作</button>
      </view>
      <view v-else>
        <button v-for="action in available" :key="action" :class="[action, { primary: action === 'pay' }]"
          :disabled="busy" @tap="input = ''; pending = action">{{ actionLabels[action] }}</button>
      </view>
    </view>
    <view v-else class="notice">{{ error || session.notice || '请登录后查看本人订单' }}<button v-if="session.user" @tap="load">重新查询</button></view>
    <button class="list" :disabled="busy" @tap="returnToTab('orders')">返回订单列表</button>
  </view>
</template>
<style>
@import '../styles/booking.css';
.deduct { width: 230rpx; padding: 18rpx; border-radius: 12rpx; background: #f4f6f2; }
</style>
