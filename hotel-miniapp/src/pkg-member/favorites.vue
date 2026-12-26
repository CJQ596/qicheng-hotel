<script setup lang="ts">
import { ref } from 'vue'
import { signedRequest } from '../api/member'
import { setFavorite } from '../api/favorites'
import { personal } from '../utils/personal'
import { oneNight, todayInShanghai } from '../utils/stay'
import { openRoom, returnToTab } from '../platform/navigation'
import type { Page } from './ledger'

type Favorite = { id: number; roomTypeId: number; roomTypeName: string; price: number }
const page = ref(1)
const busy = ref(false)
const notice = ref('')
const { data, load, error, session } = personal(() =>
  signedRequest<Page<Favorite>>('/user/collect/page', 'GET', { pageNum: page.value, pageSize: 10 }))
function turn(delta: number) {
  page.value += delta
  load()
}
async function remove(id: number) {
  if (busy.value) return
  busy.value = true
  try {
    const retained = await setFavorite(id, false)
    notice.value = retained ? '仍在收藏中，请核对最新列表' : '已取消收藏'
    if (!retained && data.value?.records.length === 1 && page.value > 1) page.value--
  } catch {
    notice.value = '操作未确认，请核对收藏列表'
  } finally {
    await load()
    busy.value = false
  }
}
</script>
<template>
  <view class="booking">
    <button v-if="!session.user" @tap="returnToTab('me')">返回我的</button>
    <template v-else-if="data">
      <view v-if="notice" class="notice">{{ notice }}</view>
      <view v-if="!data.total" class="panel">还没有收藏的房型<button @tap="returnToTab('home')">去查房</button></view>
      <view v-for="item in data.records" :key="item.id" class="panel">
        <view class="line"><text class="title">{{ item.roomTypeName }}</text><text class="money">¥{{ item.price }} / 晚</text></view>
        <view class="line">
          <button :disabled="busy" @tap="remove(item.roomTypeId)">取消收藏</button>
          <button class="primary" :disabled="busy" @tap="openRoom(item.roomTypeId, oneNight(todayInShanghai()))">查看房型</button>
        </view>
      </view>
      <view v-if="page > 1 || data.total > 10" class="line">
        <button :disabled="busy || page === 1" @tap="turn(-1)">上一页</button>{{ page }}
        <button :disabled="busy || page * 10 >= data.total" @tap="turn(1)">下一页</button>
      </view>
    </template>
    <view v-else-if="error" class="notice">{{ error }}<button @tap="load">重新查询</button></view>
    <view v-else class="hint">正在查询收藏…</view>
  </view>
</template>
<style>
@import '../styles/booking.css';
.line button { flex: 1; margin: 0; }
</style>
