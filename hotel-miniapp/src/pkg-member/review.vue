<script setup lang="ts">
import { ref, watch } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { failure, orderDetail } from '../api/orders'
import { personal } from '../utils/personal'
import { returnToTab } from '../platform/navigation'
import { displayText, publish, reviews } from './comments'

let orderId: number | undefined
let type = 0
onLoad(query => {
  if (query?.id !== undefined) orderId = Number(query.id)
  else type = Number(query?.type)
})
const page = ref(1)
const { data, load, error, session } = personal(async () => {
  if (orderId !== undefined && (!Number.isSafeInteger(orderId) || orderId <= 0)) throw new Error('无效订单')
  const order = orderId ? await orderDetail(orderId) : undefined
  if (order && order.orderStatus !== 5) throw new Error('订单未完成，暂不可评价')
  const roomTypeId = order?.roomTypeId ?? type
  if (!Number.isSafeInteger(roomTypeId) || roomTypeId <= 0) throw new Error('无效房型')
  return { order, list: await reviews(roomTypeId, page.value) }
})
const score = ref(0)
const content = ref('')
const busy = ref(false)
const done = ref(false)
const notice = ref('')
watch(() => session.user?.id, () => {
  score.value = 0
  content.value = notice.value = ''
  done.value = false
})
function turn(delta: number) {
  page.value += delta
  load()
}
async function submit() {
  const order = data.value?.order
  if (!order || busy.value || done.value || session.checking || !session.user) return
  busy.value = true
  try {
    await publish(order, score.value, content.value)
    done.value = true
    notice.value = '已发表评价，感谢分享'
  } catch (e) {
    const problem = failure(e)
    done.value = problem.uncertain || problem.message.includes('已评价')
    notice.value = problem.uncertain ? '提交结果待确认，请查看最新评价，勿重复提交' : problem.message
  } finally {
    if (done.value) {
      page.value = 1
      await load()
    }
    busy.value = false
  }
}
</script>
<template>
  <view class="booking">
    <view v-if="notice && session.user" class="notice">{{ notice }}</view>
    <template v-if="session.user && data">
      <view v-if="data.order && !done" class="panel">
        <view class="title">{{ data.order.typeName }} · 入住体验</view>
        <view class="hint">{{ data.order.checkIn }} 至 {{ data.order.checkOut }}</view>
        <view class="line scores">
          <button v-for="n in [1,2,3,4,5]" :key="n" :class="{ primary: score === n }" :disabled="busy" @tap="score = n">{{ n }}分</button>
        </view>
        <textarea v-model="content" maxlength="500" placeholder="分享房间、服务或周边体验，请勿填写个人信息" :disabled="busy" />
        <button class="primary publish" :disabled="busy || !score || !content.trim()" @tap="submit">发表评价</button>
      </view>
      <view class="title">房型评价 · {{ data.list.total }}</view>
      <view v-if="!data.list.total" class="hint">暂无入住评价</view>
      <view v-for="item in data.list.records" :key="item.id" class="panel comment">
        <view class="line"><text>{{ displayText(item.username) }}</text><text class="money">{{ item.score }} 分</text></view>
        <view>{{ displayText(item.content) }}</view>
        <view class="hint">{{ item.createTime.slice(0, 10) }}</view>
      </view>
      <view v-if="data.list.total > 10" class="line">
        <button :disabled="busy || page === 1" @tap="turn(-1)">上一页</button>{{ page }}
        <button :disabled="busy || page * 10 >= data.list.total" @tap="turn(1)">下一页</button>
      </view>
    </template>
    <button v-else-if="!session.user" @tap="returnToTab('me')">返回我的</button>
    <view v-else-if="error" class="notice">{{ error }}<button @tap="load">重新查询</button></view>
    <view v-else class="hint">正在读取评价…</view>
  </view>
</template>
<style>
@import '../styles/booking.css';
.scores button { margin: 0; flex: 1; line-height: 78rpx; font-size: 26rpx; padding: 0; }
textarea { box-sizing: border-box; width: 100%; height: 230rpx; padding: 20rpx; background: #f5f6f1; border-radius: 16rpx; }
.comment { margin-top: 20rpx; overflow-wrap: anywhere; line-height: 1.6; }
.comment .money { flex-shrink: 0; }
</style>
