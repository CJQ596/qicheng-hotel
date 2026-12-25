<script setup lang="ts">
import { ref, watch } from 'vue'
import { onShow, onHide, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useOrders } from '../../stores/orders'
import { useSession } from '../../stores/session'
import { statuses } from '../../api/orders'
import { openLogin, returnToTab } from '../../platform/navigation'

const session = useSession()
const orders = useOrders()
const visible = ref(false)

function detail(id: number) {
  uni.navigateTo({ url: '/pkg-booking/order?id=' + id })
}
async function load(append = false) {
  if (!visible.value || session.checking || !session.user) return
  const id = await orders.load(append)
  if (visible.value && id) detail(id)
}
function select(index: number) {
  orders.reset()
  orders.status = index
  load()
}
onShow(() => { visible.value = true; load() })
onHide(() => { visible.value = false })
watch(() => session.checking, checking => { if (!checking) load() })
onReachBottom(() => load(true))
onPullDownRefresh(async () => { await load(); uni.stopPullDownRefresh() })
</script>

<template>
  <view class="booking">
    <view v-if="session.checking" class="hint">正在验证登录状态…</view>
    <view v-else-if="!session.user" class="panel">
      <view class="title">我的订单</view>
      <view class="hint">{{ session.notice || '登录后查看预订和支付状态' }}</view>
      <button v-if="session.canRetry" @tap="session.restore()">重新验证</button>
      <button v-else class="primary login" @tap="openLogin('orders')">手机号登录</button>
    </view>
    <template v-else>
      <scroll-view scroll-x class="filters">
        <text v-for="(label, i) in statuses" :key="label" class="filter" :class="{ active: orders.status === i }" @tap="select(i)">{{ label }}</text>
      </scroll-view>
      <view v-if="orders.notice" class="notice">{{ orders.notice }}</view>
      <view v-if="orders.target" class="notice">已提交 {{ orders.target }}，请刷新或继续加载核对。</view>
      <view v-for="item in orders.rows" :key="item.id" class="panel order" @tap="detail(item.id)">
        <view class="row"><text class="name">{{ item.typeName || '房型已下架' }}</text><text class="state">{{ statuses[item.orderStatus] }}</text></view>
        <view class="line">{{ item.checkIn }} 至 {{ item.checkOut }} · {{ item.days }} 晚</view>
        <view class="row"><text class="hint">{{ item.orderNo }}</text><text class="money">¥{{ item.payPrice }}</text></view>
      </view>
      <view v-if="orders.loading" class="hint">查询中…</view>
      <view v-else-if="orders.error" class="notice">{{ orders.error }}<button @tap="load(orders.more)">重试</button></view>
      <view v-else-if="!orders.rows.length" class="panel">暂无符合条件的订单<button @tap="returnToTab('home')">去订房</button></view>
      <button v-else-if="orders.more" @tap="load(true)">加载更多</button>
    </template>
  </view>
</template>
<style>
@import '../../styles/booking.css';
.filters { white-space: nowrap; margin: 0 0 26rpx; }
.filter { display: inline-block; padding: 16rpx 26rpx; border-radius: 40rpx; }
.active { background: #174c3e; color: white; }
.row { display: flex; justify-content: space-between; align-items: center; }
.name { font-weight: 650; font-size: 32rpx; }
.state { color: #955023; }
</style>
