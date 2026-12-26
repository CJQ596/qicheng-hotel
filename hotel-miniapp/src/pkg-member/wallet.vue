<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { memberInfo } from '../api/member'
import { failure } from '../api/orders'
import { personal } from '../utils/personal'
import { returnToTab } from '../platform/navigation'
import { records, signedPoints } from './ledger'
import { coupons, couponStatus, exchange, exchangeValid } from './coupons'

const { data, error, load, session } = personal(async () => {
  const [member, list, ledger] = await Promise.all([memberInfo(), coupons(), records(1)])
  return { member, list, latest: ledger.records[0] }
})
const amount = ref('100')
const kind = ref<1 | 2>(1)
const label = computed(() => kind.value === 1 ? '代金券' : '升房券')
const valid = computed(() => exchangeValid(amount.value, data.value?.member.points ?? 0))
const busy = ref(false)
const pending = ref(false)
const notice = ref('')
watch(() => session.user?.id, () => {
  notice.value = ''
  amount.value = '100'
  kind.value = 1
  pending.value = false
})
async function confirm() {
  if (busy.value || !pending.value || !valid.value || session.checking || !session.user) return
  busy.value = true
  pending.value = false
  try {
    await exchange(Number(amount.value), kind.value)
    notice.value = '兑换成功，请查看券包'
  } catch (e) {
    const problem = failure(e)
    notice.value = problem.uncertain ? '兑换结果未确认，请核对券包和流水，勿重复提交' : problem.message
  } finally {
    await load()
    busy.value = false
  }
}
</script>
<template>
  <view class="booking">
    <view v-if="notice && session.user" class="notice">{{ notice }}</view>
    <template v-if="session.user && data">
      <view class="panel">
        <view class="line"><text class="title">积分兑换</text>可用 {{ data.member.points }} 分</view>
        <view class="hint">100 积分兑换 1 元面值，至少 100 积分。券有效期 30 天，暂不支持订单核销。</view>
        <view v-if="pending">
          <view class="line">确认用 {{ amount }} 积分兑换 ¥{{ (Number(amount) / 100).toFixed(2) }} {{ label }}？</view>
          <button class="primary confirm" :disabled="busy || !valid" @tap="confirm">确认兑换</button>
          <button @tap="pending = false">暂不兑换</button>
        </view>
        <template v-else>
          <view class="line kinds">
            <button :class="{ primary: kind === 1 }" @tap="kind = 1">代金券</button>
            <button :class="{ primary: kind === 2 }" @tap="kind = 2">升房券</button>
          </view>
          <view class="line">兑换积分<input v-model="amount" type="number" maxlength="10" placeholder="至少 100" /></view>
          <button class="primary exchange" :disabled="!valid || busy" @tap="pending = true; notice = ''">
            {{ valid ? '兑换 ¥' + (Number(amount) / 100).toFixed(2) + ' ' + label : '请核对积分数量与余额' }}
          </button>
        </template>
        <view v-if="data.latest" class="hint latest">最近变动 · {{ data.latest.remark }} {{ signedPoints(data.latest.points) }}</view>
      </view>
      <view class="title">我的券包 · {{ data.list.length }}</view>
      <view v-if="!data.list.length" class="hint">暂无优惠券</view>
      <view v-for="item in data.list" :key="item.id" class="panel coupon">
        <view class="line"><text class="money">¥{{ item.amount }} {{ item.couponTypeDesc }}</text>{{ couponStatus(item) }}</view>
        <view class="hint">有效期至 {{ item.expireTime.replace('T', ' ') }}</view>
      </view>
    </template>
    <button v-else-if="!session.user" @tap="returnToTab('me')">返回我的</button>
    <view v-else-if="error" class="notice">{{ error }}<button @tap="load">重新查询</button></view>
    <view v-else class="hint">正在核对积分与券包…</view>
  </view>
</template>
<style>
@import '../styles/booking.css';
.kinds button { flex: 1; margin: 0; font-size: 27rpx; line-height: 76rpx; }
input { background: #f4f6f2; border-radius: 16rpx; padding: 18rpx; text-align: right; width: 300rpx; }
.latest, .coupon { margin-top: 20rpx; }
.coupon { border-left: 10rpx solid #d8ac67; }
</style>
