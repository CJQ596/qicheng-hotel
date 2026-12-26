<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import RoomCard from '../components/RoomCard.vue'
import StayPicker from '../components/StayPicker.vue'
import { resource } from '../utils/resource'
import { nights, type Stay } from '../utils/stay'
import { isFavorite, setFavorite } from '../api/favorites'
import { personal } from '../utils/personal'
import { openReviews, openLogin, openRoom, returnToTab } from '../platform/navigation'
import { selection, quote, subtotal, type Quote } from './quote'

const stay = ref(selection())
const { data: room, error, loading, refresh } = resource<Quote>()
const { session, data: favorite, error: favoriteError, load: check } = personal(() => isFavorite(stay.value.roomTypeId))
const saving = ref(false)
async function toggle() {
  if (saving.value || session.checking) return
  if (!session.user) return openLogin('room')
  if (favorite.value === undefined) return check()
  saving.value = true
  const wanted = !favorite.value
  try {
    favorite.value = await setFavorite(stay.value.roomTypeId, wanted)
    if (favorite.value !== wanted) uni.showToast({ title: '收藏状态未改变', icon: 'none' })
  } catch {
    await check()
  } finally {
    saving.value = false
  }
}
function load() {
  return refresh(() => quote(stay.value))
}
function choose(value: Stay) {
  stay.value = { roomTypeId: stay.value.roomTypeId, ...value }
  load()
}
onLoad(query => { stay.value = selection(query) })
onShow(load)
</script>

<template>
  <view class="booking detail">
    <view v-if="room">
      <RoomCard :room="room" />
      <view class="line tools">
        <button class="favorite" :disabled="saving || session.checking" @tap="toggle">
          {{ !session.user ? '登录收藏' : favoriteError ? '重查收藏' : favorite ? '已收藏 · 取消' : '收藏房型' }}
        </button>
        <button class="reviews" @tap="session.user ? openReviews('type', room.id) : openLogin('room')">
          {{ session.user ? '查看评价' : '登录看评价' }}
        </button>
      </view>
      <StayPicker :stay="stay" @change="choose" />
      <view class="panel daily">
        <view class="title">逐晚余量</view>
        <view class="line" v-for="day in room.days" :key="day.date">
          <text>{{ day.date }}</text><text>¥{{ room.price }}</text>
          <text :class="{ notice: !day.available }">{{ day.available ? '余 ' + day.available + ' 间' : '满房' }}</text>
        </view>
        <view class="hint">每次预订 1 间，入住时安排房号。退房日不计房费。</view>
      </view>
      <view class="actions">
        <view><view class="hint">{{ nights(stay) }} 晚预估</view><text class="money">¥{{ subtotal(room.price, stay) }}</text></view>
        <button class="primary reserve" :disabled="!room.availableCount" @tap="openRoom(room.id, stay, 'confirm')">
          {{ room.availableCount ? '预订此房型' : '已满房，请换日期' }}
        </button>
      </view>
    </view>
    <view v-else-if="loading" class="hint">正在查询房价和余量…</view>
    <view v-else class="notice">{{ error }}
      <button @tap="load">重试</button><button @tap="returnToTab('home')">返回订房</button>
    </view>
  </view>
</template>
<style>
@import '../styles/booking.css';
.detail { padding-bottom: calc(160rpx + env(safe-area-inset-bottom)); }
.tools button { flex: 1; margin: 0; line-height: 72rpx; font-size: 27rpx; }
.daily { margin-top: 22rpx; }
</style>
