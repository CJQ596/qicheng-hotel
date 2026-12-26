<script setup lang="ts">
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { useOrders } from '../../stores/orders'
import AccountBanner from '../../components/AccountBanner.vue'
import { demoEnabled } from '../../api/auth'
import { openLogin, returnToTab } from '../../platform/navigation'
import { memberInfo } from '../../api/member'
import { personal } from '../../utils/personal'

const { session, data: member, error, load } = personal(memberInfo)
const exiting = ref(false)
const name = computed(() => session.user?.username?.replace(/1\d{10}/g, '住客') || '栖程住客')
const phone = computed(() => session.user?.phone.replace(/^(\d{3})\d+(\d{4})$/, '$1 **** $2'))

onShow(() => { void session.refreshPermissions() })

async function work() {
  if (session.verifying || !await session.refreshPermissions()) return
  uni.navigateTo({ url: '/pkg-cleaner/tasks', fail: () => uni.showToast({ title: '工作台打开失败，请重试', icon: 'none' }) })
}

function completed() {
  const orders = useOrders()
  orders.reset()
  orders.status = 5
  returnToTab('orders')
}

function open(page: 'profile' | 'points' | 'wallet' | 'favorites') {
  uni.navigateTo({ url: '/pkg-member/' + page })
}

async function exit(switching: boolean) {
  if (exiting.value) return
  exiting.value = true
  const confirmed = await session.logout()
  exiting.value = false
  if (!confirmed) {
    await uni.showModal({
      title: '已在本机退出', content: '远端退出未确认，请检查网络。', showCancel: false
    })
  }
  if (switching && !session.user) openLogin('me')
}
</script>

<template>
  <AccountBanner />
  <view class="account">
    <view class="panel">
      <view v-if="exiting" class="description">正在退出…</view>
      <view v-else-if="session.checking" class="description">正在验证登录状态…</view>
      <template v-else-if="session.user">
        <view class="profile">
          <view class="avatar">{{ Array.from(name)[0] }}</view>
          <view class="identity">
            <view class="title">{{ name }}</view>
            <view class="description phone">{{ phone }}</view>
          </view>
          <text class="edit" @tap="open('profile')">编辑昵称 ›</text>
        </view>
        <view class="permissions">
          <text>账号权限</text>
          <text>{{ session.user.permissions.length ? '已授权 ' + session.user.permissions.length + ' 项' : '普通住客' }}</text>
        </view>
        <button class="verify" :disabled="session.verifying" @tap="session.refreshPermissions()">
          {{ session.verifying ? '正在核验权限…' : session.workError ? '工作权限未确认，点击重试' : '刷新工作权限' }}
        </button>
        <button v-if="session.canClean && !session.verifying" class="work primary" @tap="work">进入保洁工作台　›</button>
        <view class="benefit" @tap="open('points')">
          <text>{{ member?.levelName || '会员与积分' }}</text>
          <text>{{ member ? member.points + ' 积分' : '积分明细' }} ›</text>
        </view>
        <view v-if="error" class="warning" @tap="load">{{ error }} · 点击重试</view>
        <view class="link" @tap="open('wallet')">兑换与券包 <text>›</text></view>
        <view class="link" @tap="open('favorites')">我的收藏 <text>›</text></view>
        <view class="link" @tap="completed">入住评价 <text>已完成订单 ›</text></view>
        <button class="switch" @tap="exit(true)">切换账号</button>
      </template>
      <template v-else-if="session.canRetry">
        <view class="title">登录状态待确认</view>
        <button class="primary" @tap="session.restore()">重新验证</button>
        <button class="switch" @tap="exit(true)">切换账号</button>
      </template>
      <template v-else>
        <view class="title">欢迎入住栖程</view>
        <view class="description">登录后可查看账号资料，也可以直接查房。</view>
        <button v-if="demoEnabled" class="primary" @tap="openLogin('me')">手机号登录</button>
      </template>
      <view v-if="session.notice" class="warning">{{ session.notice }}</view>
    </view>
    <button v-if="!exiting && (session.user || session.canRetry || session.checking)" class="secondary logout" @tap="exit(false)">退出登录</button>
    <button v-else-if="!exiting" class="secondary" @tap="returnToTab('home')">游客查房</button>
  </view>
</template>

<style>
@import '../../styles/account.css';
</style>

<style scoped>
.verify { color: #125641; font-size: 26rpx; background: #edf5f1; margin-top: 16rpx; }
.link { display: flex; justify-content: space-between; padding: 26rpx 4rpx; border-bottom: 1rpx solid #e5e9e3; }
.benefit { margin-top: 30rpx; padding: 30rpx; border-radius: 18rpx; display: flex; justify-content: space-between; color: #ffdfa6; background: #174c3e; }
.edit { padding: 20rpx 0 20rpx 16rpx; font-size: 26rpx; color: #125641; }
.profile, .permissions { display: flex; align-items: center; }
.avatar { background: #174c3e; color: #f5d79e; font: bold 48rpx/116rpx serif; text-align: center; width: 116rpx; border-radius: 50%; }
.identity { flex: 1; min-width: 0; margin-left: 28rpx; }
.identity .phone { margin-top: 6rpx; letter-spacing: 2rpx; }
.permissions { justify-content: space-between; border-top: 1rpx solid #e5e9e3; padding: 34rpx 0 8rpx; margin-top: 38rpx; }
.permissions text + text { color: #526c60; }
</style>
