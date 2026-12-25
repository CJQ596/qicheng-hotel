<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { demoEnabled } from '../../api/auth'
import { useSession } from '../../stores/session'
import { openLogin, returnToTab, openRoom } from '../../platform/navigation'
import StayPicker from '../../components/StayPicker.vue'
import RoomCard from '../../components/RoomCard.vue'
import { loadHotel, loadRooms, type Hotel, type Room, type Sort } from '../../api/rooms'
import { resource } from '../../utils/resource'
import { oneNight, todayInShanghai, validStay, type Stay } from '../../utils/stay'

const session = useSession()
const stay = ref(oneNight(todayInShanghai()))
const sort = ref<Sort>('price_asc')
const { data: hotel, error: hotelError, refresh: fetchHotel } = resource<Hotel>()
const { data: rooms, error, loading, refresh: fetchRooms } = resource<Room[]>()
const soldOut = computed(() => rooms.value?.length && rooms.value.every(room => room.availableCount === 0))

function refreshRooms() {
  if (!validStay(stay.value, todayInShanghai())) stay.value = oneNight(todayInShanghai())
  return fetchRooms(() => loadRooms(stay.value, sort.value))
}

function refreshAll() {
  return Promise.all([fetchHotel(loadHotel), refreshRooms()])
}

onShow(refreshAll)
onPullDownRefresh(async () => {
  await refreshAll()
  uni.stopPullDownRefresh()
})

function choose(value: Stay) {
  stay.value = value
  refreshRooms()
}

function toggleSort() {
  sort.value = sort.value === 'price_asc' ? 'price_desc' : 'price_asc'
  refreshRooms()
}

function contact() {
  if (hotel.value?.phone) uni.makePhoneCall({ phoneNumber: hotel.value.phone })
}
</script>

<template>
  <view class="home">
    <view class="hero">
      <image src="/static/shanghai.svg" class="sky" mode="scaleToFill" />
      <view class="brand">
        {{ hotel?.name || '栖程酒店' }}
        <text v-if="demoEnabled && !session.checking" class="account-link"
          @tap="session.user || session.canRetry ? returnToTab('me') : openLogin('home')">
          {{ session.user || session.canRetry ? '我的' : '登录' }}
        </text>
      </view>
      <view v-if="hotel" class="contact">
        <view>{{ hotel.address }}</view>
        <view v-if="hotel.phone" class="phone" @tap="contact">
          <text class="receiver">☎</text> {{ hotel.phone }}
        </view>
      </view>
      <view v-else-if="hotelError" class="contact" @tap="fetchHotel(loadHotel)">酒店资料加载失败 · 重试</view>
    </view>
    <view class="content">
      <StayPicker class="calendar" :stay="stay" @change="choose" />
      <view class="heading">
        <text class="title">客房选择</text>
        <view class="sort" @tap="toggleSort">{{ sort === 'price_asc' ? '价格从低到高 ↑' : '价格从高到低 ↓' }}</view>
      </view>
      <view v-if="loading" class="notice">正在查询可订房型…</view>
      <view v-else-if="error" class="notice">
        <view>{{ error === '请求失败' ? '连接失败，请检查网络后重试' : error }}</view>
        <button class="retry" @tap="refreshRooms">重新查房</button>
      </view>
      <view v-else-if="!rooms?.length" class="notice">暂无上架房型</view>
      <view v-else>
        <view v-if="soldOut" class="sold-out">所选日期已满房，请更换日期</view>
        <view v-for="room in rooms" :key="room.id" class="room" @tap="openRoom(room.id, stay)">
          <RoomCard :room="room" />
        </view>
      </view>
    </view>
  </view>
</template>

<style scoped>
.home { min-height: 100vh; background: #f6f5ef; }
.hero { position: relative; overflow: hidden; background: #123d36; color: #fff; height: 297rpx; }
.sky { position: absolute; width: 420rpx; height: 270rpx; right: 0; top: 0; }
.brand, .contact { position: relative; margin-left: 40rpx; }
.brand { display: flex; align-items: center; padding-top: 35rpx; font: bold 53rpx/1.3 "Songti SC", "SimSun", serif; letter-spacing: 5rpx; }
.account-link { margin-left: 18rpx; border: 1rpx solid #f5d79e99; border-radius: 40rpx; padding: 8rpx 20rpx; color: #f5d79e; font: 25rpx/1.3 sans-serif; letter-spacing: 0; }
.contact { font-size: 25rpx; margin-top: 14rpx; line-height: 1.6; color: #f2eee2; }
.phone { display: inline-block; color: #f5d79e; padding: 8rpx 0; letter-spacing: 1rpx; }
.receiver { margin-right: 6rpx; }
.content { position: relative; margin: -58rpx 28rpx 0; padding-bottom: calc(30rpx + env(safe-area-inset-bottom)); }
.sort { font-size: 25rpx; color: #43675c; padding: 14rpx 0 14rpx 24rpx; }
.heading { display: flex; justify-content: space-between; align-items: center; margin: 27rpx 6rpx 16rpx; }
.title { font-size: 36rpx; font-weight: 650; }
.notice { text-align: center; padding: 88rpx 0; color: #64746d; }
.retry { background: #174c3e; color: white; font-size: 28rpx; width: 240rpx; margin-top: 30rpx; border-radius: 50rpx; }
.sold-out { color: #97501f; padding: 0 6rpx 20rpx; }
</style>
