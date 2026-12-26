<script setup lang="ts">
import { onLoad, onShow, onHide, onUnload, onPullDownRefresh } from '@dcloudio/uni-app'
import { todayInShanghai } from '../utils/stay'
import { createDesk } from './desk'
import { labels, maskedReason, time, validReason, type Status } from './tasks'

const {
  session, busy, notice, act, confirming, reporting, reason, report,
  status, page, pageSize, total, rows, expanded, error, loading, load, show, hide, leave
} = createDesk()
const filters: Status[] = [2, 3, 5]
// 记录页复用任务卡片，单独入栈，只允许查询本人已完成的任务。
onLoad(query => {
  if (query?.view === 'history') {
    status.value = 4
    uni.setNavigationBarTitle({ title: '完成记录' })
  }
})
function history() {
  uni.navigateTo({ url: '/pkg-cleaner/tasks?view=history' })
}
onShow(show)
onHide(hide)
onUnload(hide)
onPullDownRefresh(async () => { await load(); uni.stopPullDownRefresh() })
</script>

<template>
  <view v-if="session.canClean && !session.checking" class="desk">
    <view class="summary" :class="{ archive: status === 4 }">
      <view class="bar"><text>{{ todayInShanghai() }}　{{ status === 4 ? '完成记录' : '我的任务' }}</text><button class="refresh" :disabled="busy" @tap="load()">刷新 ↻</button></view>
      <view class="bar"><text class="heading">{{ labels[status] }}　{{ loading || error ? '—' : total }} 间</text>
        <button v-if="status !== 4" class="history" :disabled="busy" @tap="history">完成记录 ›</button>
      </view>
    </view>
    <view v-if="status !== 4" class="tabs">
      <button v-for="key in filters" :key="key" class="filter" :disabled="busy" :class="{ selected: status === key }" @tap="load(key, 1)">{{ labels[key] }}</button>
    </view>
    <view v-if="notice" class="feedback">{{ notice }}</view>
    <view v-if="loading" class="empty">正在获取本人任务…</view>
    <view v-else-if="error" class="empty">{{ error }}<button @tap="load()">重试</button></view>
    <view v-else-if="!rows.length" class="empty">{{ status === 4 ? '暂无完成记录' : '暂无' + labels[status] + '任务' }}</view>
    <view v-for="task in rows" :key="task.id" class="task">
      <view class="bar details" @tap="expanded = expanded === task.id ? 0 : task.id">
        <view><text class="heading">{{ task.roomNum }}</text> 房　·　{{ task.floor }} 层</view>
        <text>{{ expanded === task.id ? '收起' : '详情' }} {{ expanded === task.id ? '−' : '＋' }}</text>
      </view>
      <view v-if="task.status === 4" class="stamp">完成　{{ time(task.finishTime) }}</view>
      <view v-if="task.status !== 4 || expanded === task.id" class="stamp">派工　{{ time(task.assignTime) }}</view>
      <view v-if="expanded === task.id" class="stamp">
        任务 #{{ task.id }}<text v-if="task.startTime">　开始 {{ time(task.startTime) }}</text>
      </view>
      <view v-if="task.errorDesc" class="reason">异常记录　{{ maskedReason(task.errorDesc) }}</view>
      <button v-if="task.status === 2" class="accept main" :disabled="busy" @tap="act(task.id, 'accept')">开始清扫</button>
      <template v-if="task.status === 3">
        <view v-if="reporting === task.id" class="report">
          <textarea v-model="reason" :disabled="busy" maxlength="255" placeholder="请说明现场情况，勿填住客个人信息" />
          <view class="stamp">上报后由前台处理　{{ reason.length }} / 255</view>
          <view class="bar">
            <button :disabled="busy" @tap="report(0)">返回</button>
            <button class="submit main" :disabled="busy || !validReason(reason)" @tap="act(task.id, 'error')">确认上报</button>
          </view>
        </view>
        <view v-else-if="confirming === task.id">
          <view class="reason">{{ task.roomNum }} 房已清扫并检查完毕？确认后前台可再次分房。</view>
          <view class="bar">
            <button :disabled="busy" @tap="confirming = 0">继续清扫</button>
            <button class="confirm main" :disabled="busy" @tap="act(task.id, 'finish')">确认完成</button>
          </view>
        </view>
        <view v-else class="bar">
          <button class="exception" :disabled="busy" @tap="report(task.id)">上报异常</button>
          <button class="finish main" :disabled="busy" @tap="report(0); confirming = task.id">完成清扫</button>
        </view>
      </template>
    </view>
    <view v-if="total > pageSize" class="bar pager">
      <button :disabled="busy || page <= 1" @tap="load(status, page - 1)">上一页</button>{{ page }}
      <button :disabled="busy || page * pageSize >= total" @tap="load(status, page + 1)">下一页</button>
    </view>
    <button class="return" @tap="leave">返回住客端</button>
  </view>
  <view v-else class="empty">正在核验账号权限…</view>
</template>

<style>
.desk { padding: 26rpx 28rpx calc(54rpx + env(safe-area-inset-bottom)); }
button { border-radius: 18rpx; color: #174c3e; background: #e6efe9; font-size: 29rpx; line-height: 88rpx; }
button::after { border: 0; }
.summary, .task { padding: 28rpx 34rpx; border-radius: 26rpx; background: white; }
.summary { background: #14483e; color: #f7e3bc; padding-top: 12rpx; font-size: 26rpx; }
.bar, .tabs { display: flex; align-items: center; justify-content: space-between; gap: 18rpx; }
.heading { font-size: 46rpx; font-weight: 650; }
.summary.archive { margin-bottom: 26rpx; }
.summary .heading { color: white; }
.summary button { padding: 0 4rpx; color: inherit; margin: 0; background: transparent; font-size: 27rpx; }
.tabs { background: #e6ece6; border-radius: 22rpx; padding: 8rpx; margin: 26rpx 0; gap: 0; }
.tabs button { flex: 1; line-height: 80rpx; background: transparent; }
.tabs .selected { background: white; font-weight: 650; box-shadow: 0 4rpx 10rpx #173e3610; }
.task { margin-bottom: 22rpx; }
.details { min-height: 86rpx; }
.stamp, .empty { color: #526d63; font-size: 27rpx; line-height: 1.9; }
.empty { text-align: center; padding: 72rpx 24rpx; }
.reason { color: #874819; background: #fff3df; line-height: 1.6; padding: 20rpx; border-radius: 16rpx; margin-top: 20rpx; overflow-wrap: anywhere; }
.task button { flex: 1; margin: 26rpx 0 0; }
.main { color: white; background: #174c3e; }
.feedback { padding: 0 8rpx 22rpx; color: #875024; line-height: 1.6; }
.report textarea { box-sizing: border-box; width: 100%; height: 210rpx; margin: 24rpx 0 10rpx; padding: 22rpx; border-radius: 16rpx; background: #f5f6f1; }
.task .exception { color: #874819; background: #fff3df; }
button[disabled] { opacity: .6; }
.return { background: transparent; margin-top: 30rpx; }
</style>
