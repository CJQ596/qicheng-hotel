<script setup lang="ts">
import { ref } from 'vue'
import { levelHint, memberInfo } from '../api/member'
import { personal } from '../utils/personal'
import { returnToTab } from '../platform/navigation'
import { records, signedPoints } from './ledger'

const page = ref(1)
const { data, error, load, session } = personal(async () => {
  const [member, ledger] = await Promise.all([memberInfo(), records(page.value)])
  return { member, ledger }
})
function turn(delta: number) {
  page.value += delta
  load()
  uni.pageScrollTo({ scrollTop: 0, duration: 0 })
}
</script>

<template>
  <view class="booking">
    <template v-if="session.user && data">
      <view class="panel balance">
        <view>{{ data.member.levelName }} · 可用积分</view>
        <view class="amount">{{ data.member.points }}</view>
        <view>成长值 {{ data.member.totalPoints }} · {{ levelHint(data.member) }}</view>
        <view>房费{{ data.member.discount === 1 ? '原价' : Number((data.member.discount * 10).toFixed(2)) + ' 折' }}</view>
      </view>
      <view class="panel">
        <view class="title">积分明细</view>
        <view v-if="!data.ledger.total" class="hint">暂无积分变动</view>
        <view v-for="entry in data.ledger.records" :key="entry.id" class="entry">
          <view class="line"><text>{{ entry.remark || entry.typeDesc }}</text><text :class="{ money: entry.points > 0 }">{{ signedPoints(entry.points) }}</text></view>
          <view class="hint">{{ entry.createTime.replace('T', ' ') }}</view>
        </view>
        <view v-if="data.ledger.total > 10" class="line">
          <button :disabled="page === 1" @tap="turn(-1)">上一页</button>
          {{ page }}
          <button :disabled="page * 10 >= data.ledger.total" @tap="turn(1)">下一页</button>
        </view>
      </view>
    </template>
    <button v-else-if="!session.user" @tap="returnToTab('me')">返回我的</button>
    <view v-else-if="error" class="notice">{{ error }}<button @tap="load">重新查询</button></view>
    <view v-else class="hint">正在查询积分…</view>
  </view>
</template>
<style>
@import '../styles/booking.css';
.balance { background: #174c3e; color: #fff; line-height: 1.7; font-size: 26rpx; }
.amount { font-size: 64rpx; color: #f5d79e; font-weight: 600; }
.entry { padding: 18rpx 0; border-bottom: 1rpx solid #edf0ea; }
.entry .line { margin: 0; overflow-wrap: anywhere; }
.entry text + text { flex-shrink: 0; }
</style>
