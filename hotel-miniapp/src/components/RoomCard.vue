<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Room } from '../api/rooms'
import { imageUrl } from '../api/request'

const props = defineProps<{ room: Room }>()
const failed = ref(false)
watch(() => props.room.coverImage, () => { failed.value = false })
const cover = computed(() => {
  const url = imageUrl(props.room.coverImage)
  if (url && !failed.value) return url
  if (props.room.bedNum === 2) return '/static/twin.svg'
  return props.room.typeName.includes('湖景') ? '/static/lake.svg' : '/static/king.svg'
})
const description = computed(() => props.room.intro?.trim() ||
  [props.room.area && props.room.area + '㎡', props.room.bedNum && props.room.bedNum + ' 张床'].filter(Boolean).join(' · '))
</script>

<template>
  <view class="card" :class="{ sold: room.availableCount === 0 }">
    <image class="cover" :src="cover" mode="aspectFill" @error="failed = true" />
    <view class="info">
      <view class="name">{{ room.typeName }}</view>
      <view class="detail">{{ description }}</view>
      <view class="bottom">
        <view class="price">¥<text class="amount">{{ room.price }}</text><text class="unit"> / 晚</text></view>
        <text class="stock">{{ room.availableCount ? '余 ' + room.availableCount + ' 间' : '已满房' }}</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.card { display: flex; align-items: center; background: #fff; border-radius: 26rpx; padding: 20rpx; margin-bottom: 20rpx; }
.cover { width: 220rpx; height: 192rpx; border-radius: 17rpx; background: #eee6d7; }
.info { flex: 1; min-width: 0; margin: 0 6rpx 0 25rpx; }
.name { font-size: 33rpx; font-weight: 650; }
.detail { font-size: 24rpx; color: #687570; margin-top: 10rpx; line-height: 1.45; }
.bottom { margin-top: 24rpx; display: flex; align-items: baseline; justify-content: space-between; }
.price { color: #ac5528; font-weight: 600; }
.amount { font-size: 43rpx; margin-left: 3rpx; }
.unit { font-size: 23rpx; color: #797d78; font-weight: 400; }
.stock { font-size: 24rpx; color: #236451; }
.sold .cover { opacity: .6; }
.sold .stock, .sold .price { color: #827c70; }
</style>
