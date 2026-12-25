<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import RoomCard from '../components/RoomCard.vue'
import { resource } from '../utils/resource'
import { nights } from '../utils/stay'
import { openLogin, returnToTab } from '../platform/navigation'
import { useSession } from '../stores/session'
import { selection, quote, subtotal, changed, type Quote } from './quote'

const session = useSession()
const stay = ref(selection())
const notice = ref('')
const { data: room, error, loading, refresh } = resource<Quote>()
async function load() {
  const previous = room.value
  await refresh(() => quote(stay.value))
  if (previous && room.value && changed(previous, room.value)) notice.value = '房价或余量已更新，请重新确认'
}
onLoad(query => { stay.value = selection(query) })
onShow(load)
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
      <button v-else-if="!session.user" class="primary login" :disabled="session.checking" @tap="openLogin('confirm')">登录后继续</button>
      <button @tap="returnToTab('home')">返回订房</button>
    </view>
    <view v-else-if="loading" class="hint">正在核对房价和余量…</view>
    <view v-else class="notice">{{ error }}<button @tap="load">重新查询</button><button @tap="returnToTab('home')">返回订房</button></view>
  </view>
</template>
<style>
@import './booking.css';
</style>
