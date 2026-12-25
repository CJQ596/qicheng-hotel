<script setup lang="ts">
import { computed, ref } from 'vue'
import dayjs from 'dayjs'
import { nights, plusDays, todayInShanghai, validStay, type Stay } from '../utils/stay'

const props = defineProps<{ stay: Stay }>()
const emit = defineEmits<{ change: [value: Stay] }>()
const visible = ref(false)
const today = ref('')
const month = ref('')
const arrival = ref('')
const departure = ref('')
const end = computed(() => plusDays(today.value, 90))
const draft = computed(() => ({ checkIn: arrival.value, checkOut: departure.value }))
const ready = computed(() => !!departure.value && validStay(draft.value, today.value))
const weekdays = ['日', '一', '二', '三', '四', '五', '六']
const label = (date: string) => dayjs.utc(date).format('M月D日')
const weekday = (date: string) => '周' + weekdays[dayjs.utc(date).day()]

function open(checkOut: boolean) {
  today.value = todayInShanghai()
  const stay = validStay(props.stay, today.value) ? props.stay : null
  arrival.value = checkOut && stay ? stay.checkIn : ''
  departure.value = ''
  const focus = stay ? (checkOut ? stay.checkOut : stay.checkIn) : today.value
  month.value = focus.slice(0, 7) + '-01'
  visible.value = true
}

const days = computed(() => {
  const start = dayjs.utc(month.value)
  const count = start.day() + start.daysInMonth()
  return Array.from({ length: count }, (_, index) => {
    const day = index - start.day() + 1
    const date = day > 0 ? plusDays(month.value, day - 1) : ''
    const choosingEnd = arrival.value && !departure.value
    const disabled = date < today.value || date > end.value ||
      (choosingEnd ? date > plusDays(arrival.value, 30) : date === end.value)
    return {
      date, day, disabled,
      selected: date && (date === arrival.value || date === departure.value),
      inside: date > arrival.value && date < departure.value
    }
  })
})

function move(n: number) {
  const next = dayjs.utc(month.value).add(n, 'month').format('YYYY-MM-DD')
  if (next.slice(0, 7) >= today.value.slice(0, 7) && next <= end.value) month.value = next
}

function pick(date: string) {
  if (!arrival.value || departure.value || date <= arrival.value) {
    arrival.value = date
    departure.value = ''
  } else {
    departure.value = date
  }
}

function confirm() {
  if (!ready.value) return
  visible.value = false
  emit('change', draft.value)
}
</script>

<template>
  <view class="stay">
    <view class="arrival field" @tap="open(false)">
      <view class="hint">入住 · {{ weekday(stay.checkIn) }}</view>
      <view class="date">{{ label(stay.checkIn) }}<text class="caret" /></view>
    </view>
    <view class="length">共 {{ nights(stay) }} 晚</view>
    <view class="departure field" @tap="open(true)">
      <view class="hint">退房 · {{ weekday(stay.checkOut) }}</view>
      <view class="date">{{ label(stay.checkOut) }}<text class="caret" /></view>
    </view>
  </view>
  <view v-if="visible" class="mask" @tap="visible = false" @touchmove.stop.prevent>
    <view class="sheet" @tap.stop>
      <view class="top">
        <text>{{ !arrival ? '选择入住日期' : !departure ? '选择退房日期' : '确认入住日期' }}</text>
        <text class="cancel" @tap="visible = false">取消</text>
      </view>
      <view class="tip">可选未来 90 天，最多连住 30 晚</view>
      <view class="month">
        <view class="prev" :class="{ muted: month.slice(0,7) === today.slice(0,7) }" @tap="move(-1)">‹</view>
        <text>{{ month.slice(0, 4) }} 年 {{ Number(month.slice(5, 7)) }} 月</text>
        <view class="next" :class="{ muted: month.slice(0,7) === end.slice(0,7) }" @tap="move(1)">›</view>
      </view>
      <view class="grid">
        <text v-for="w in weekdays" :key="w" class="weekday">{{ w }}</text>
        <view v-for="d in days" :key="d.day" class="cell"
          :class="[{ selected: d.selected, inside: d.inside, muted: d.disabled }, 'day-' + d.date]"
          @tap="!d.disabled && pick(d.date)">
          {{ d.date ? d.date === today ? '今' : d.day : '' }}
        </view>
      </view>
      <button class="confirm" :disabled="!ready" @tap="confirm">
        {{ ready ? label(arrival) + ' 至 ' + label(departure) + ' · 查 ' + nights(draft) + ' 晚' : arrival ? '请选择退房日期' : '请选择入住日期' }}
      </button>
    </view>
  </view>
</template>

<style scoped>
.stay, .month, .top { display: flex; align-items: center; justify-content: space-between; }
.stay { background: #fff; border-radius: 26rpx; padding: 0 34rpx; box-shadow: 0 10rpx 32rpx #213d3510; }
.field { padding: 28rpx 0; }
.hint, .tip, .weekday, .cancel { color: #65756e; font-size: 25rpx; }
.date { font-weight: 650; font-size: 36rpx; margin-top: 8rpx; }
.caret { display: inline-block; border: 2rpx solid #617871; border-top: 0; border-left: 0; width: 11rpx; height: 11rpx; margin: 0 3rpx 10rpx 13rpx; transform: rotate(45deg); }
.length { background: #eff5f0; color: #285b49; font-size: 24rpx; padding: 8rpx 20rpx; border-radius: 30rpx; }
.mask { position: fixed; inset: 0; z-index: 10; background: #0b221d80; display: flex; align-items: flex-end; }
.sheet { width: 100%; background: white; padding: 30rpx 32rpx calc(30rpx + env(safe-area-inset-bottom)); border-radius: 36rpx 36rpx 0 0; }
.top { font-size: 36rpx; font-weight: 650; }
.cancel { font-weight: 400; padding: 12rpx; }
.tip { margin: 10rpx 0 20rpx; }
.month { font-size: 30rpx; font-weight: 600; }
.prev, .next { font-size: 50rpx; width: 90rpx; text-align: center; line-height: 80rpx; }
.grid { display: flex; flex-wrap: wrap; text-align: center; margin: 8rpx 0 32rpx; }
.weekday, .cell { width: 14.2857%; line-height: min(8vh, 80rpx); }
.muted { color: #b8c0bc; }
.inside { background: #e1eee7; }
.selected, .confirm { background: #174c3e; color: #fff; border-radius: 18rpx; }
.confirm { font-size: 30rpx; line-height: 94rpx; }
</style>
