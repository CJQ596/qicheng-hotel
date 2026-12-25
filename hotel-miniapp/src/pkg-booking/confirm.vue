<script setup lang="ts">
import { ref } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import RoomCard from '../components/RoomCard.vue'
import { resource } from '../utils/resource'
import { nights } from '../utils/stay'
import { openLogin, returnToTab } from '../platform/navigation'
import { useSession } from '../stores/session'
import { useOrders } from '../stores/orders'
import { createOrder, failure } from '../api/orders'
import { selection, quote, subtotal, changed, type Quote } from './quote'

const session = useSession()
const orders = useOrders()
const busy = ref(false)
const submitted = ref(false)
const stay = ref(selection())
const notice = ref('')
let visible = false
const { data: room, error, loading, refresh } = resource<Quote>()
async function load() {
  const previous = room.value
  await refresh(() => quote(stay.value))
  if (previous && room.value && changed(previous, room.value)) notice.value = '房价或余量已更新，请重新确认'
}
onLoad(query => { stay.value = selection(query) })
onShow(() => {
  visible = true
  if (!busy.value) load()
})
onHide(() => { visible = false })
onUnload(() => { visible = false })

async function submit() {
  const previous = room.value
  if (busy.value || submitted.value || !previous?.availableCount || !session.user || session.checking) return
  const owner = session.user
  busy.value = true
  notice.value = ''
  try {
    await load()
    // 离开页面或验证期间切换了身份时，旧的确认动作不再有效。
    if (!visible || !room.value || changed(previous, room.value) || owner !== session.user || session.checking) return
    const number = await createOrder(stay.value)
    submitted.value = true
    orders.locate(number)
    if (visible) returnToTab('orders')
  } catch (error) {
    if (!session.user || owner.id !== session.user.id) return
    const problem = failure(error)
    if (problem.uncertain) {
      submitted.value = true
      orders.locate('', '下单结果未确认，请先核对近期订单，避免重复预订')
      if (visible) returnToTab('orders')
    } else {
      notice.value = problem.message
      if (problem.code === 409 || problem.code === 404) await load()
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="booking">
    <view v-if="room">
      <RoomCard :room="room" />
      <view class="panel">
        <view class="title">入住安排</view>
        <view class="line"><text>入住</text>{{ stay.checkIn }}</view>
        <view class="line"><text>退房</text>{{ stay.checkOut }}</view>
        <view class="line"><text>房费</text>¥{{ room.price }} × {{ nights(stay) }} 晚 × 1 间</view>
        <view class="line"><text>预估合计</text><text class="money">¥{{ subtotal(room.price, stay) }}</text></view>
        <view class="hint">实际应付以订单为准，房号在入住时安排。</view>
      </view>
      <view v-if="notice" class="notice">{{ notice }}</view>
      <view v-if="!room.availableCount" class="notice">所选日期已满房，请重新选择。</view>
      <button v-else-if="submitted" @tap="returnToTab('orders')">查看订单</button>
      <button v-else-if="session.canRetry" @tap="session.restore()">重新验证登录</button>
      <button v-else-if="!session.user" class="primary login" :disabled="session.checking" @tap="openLogin('confirm')">登录后继续</button>
      <button v-else class="primary submit" :loading="busy" :disabled="busy || session.checking" @tap="submit">提交订单</button>
      <button :disabled="busy" @tap="returnToTab('home')">返回订房</button>
    </view>
    <view v-else-if="loading" class="hint">正在核对房价和余量…</view>
    <view v-else class="notice">{{ error }}<button @tap="load">重新查询</button><button @tap="returnToTab('home')">返回订房</button></view>
  </view>
</template>
<style>
@import '../styles/booking.css';
</style>
