<script setup lang="ts">
import { ref, watch } from 'vue'
import { onLoad, onShow, onHide } from '@dcloudio/uni-app'
import { orderDetail, statuses, failure, type Order } from '../api/orders'
import { useSession } from '../stores/session'
import { useOrders } from '../stores/orders'
import { returnToTab } from '../platform/navigation'
import { resource } from '../utils/resource'

const session = useSession()
const orders = useOrders()
const visible = ref(false)
const notice = ref('')
const { data: order, error, loading, refresh } = resource<Order>()
let id = 0

async function load() {
  if (!visible.value || session.checking || !session.user) return
  await refresh(async () => {
    if (!Number.isSafeInteger(id) || id <= 0) throw new Error('订单编号无效')
    try {
      return await orderDetail(id)
    } catch (e) {
      if (failure(e).code === 404) {
        orders.locate('', '该订单已不可访问，已刷新本人订单')
        returnToTab('orders')
      }
      throw e
    }
  })
}
onLoad(query => { id = Number(query?.id) })
onShow(() => { visible.value = true; load() })
onHide(() => { visible.value = false })
watch(() => session.checking, checking => { if (!checking) load() })
watch(() => session.user?.id, () => { order.value = undefined })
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
        <view class="line"><text>{{ ['应付', '已付', '已退'][order.payStatus] }}</text><text class="money">¥{{ order.payPrice }}</text></view>
        <view class="hint">下单时间 {{ order.createTime.replace('T', ' ') }}</view>
      </view>
      <view v-if="notice" class="notice">{{ notice }}</view>
    </view>
    <view v-else class="notice">{{ error || session.notice || '请登录后查看本人订单' }}<button v-if="session.user" @tap="load">重新查询</button></view>
    <button class="list" @tap="returnToTab('orders')">返回订单列表</button>
  </view>
</template>
<style>
@import '../styles/booking.css';
</style>
