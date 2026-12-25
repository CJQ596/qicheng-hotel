<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import AccountBanner from '../../components/AccountBanner.vue'
import { demoEnabled } from '../../api/auth'
import { returnToTab } from '../../platform/navigation'
import { useSession } from '../../stores/session'

const session = useSession()
const phone = ref('')
const code = ref('')
const busy = ref(false)
const error = ref('')
let from: unknown

onLoad(query => {
  from = query?.from
  if (session.user) returnToTab(from)
})
onUnload(() => { session.cancelLogin() })

async function submit() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (await session.login(phone.value.trim(), code.value.trim())) returnToTab(from)
  } catch (e) {
    error.value = e && typeof e === 'object' && 'message' in e && typeof e.message === 'string'
      ? e.message : '登录失败，请重试'
  } finally {
    code.value = ''
    busy.value = false
  }
}
</script>

<template>
  <AccountBanner />
  <view class="account">
    <view class="panel">
      <view class="title">手机号登录</view>
      <template v-if="demoEnabled">
        <view class="description">请使用演示账号和本地验证码，无需接收短信。</view>
        <label class="field">
          <text>手机号</text>
          <input v-model="phone" class="mobile" type="number" maxlength="11" placeholder="请输入 11 位手机号" :disabled="busy" />
        </label>
        <label class="field">
          <text>验证码</text>
          <input v-model="code" class="code" password placeholder="请输入本地验证码" :disabled="busy" confirm-type="done" @confirm="submit" />
        </label>
        <view v-if="error" class="warning">{{ error }}</view>
        <button class="primary" :disabled="busy" :loading="busy" @tap="submit">{{ busy ? '登录中' : '登录' }}</button>
      </template>
      <view v-else class="description">演示登录仅在本地开发环境开放。</view>
    </view>
    <button class="secondary" @tap="returnToTab('home')">游客查房</button>
  </view>
</template>

<style>
@import '../../styles/account.css';
</style>

<style scoped>
.field { display: flex; align-items: center; padding: 32rpx 0; border-bottom: 1rpx solid #e5e9e3; }
.field text { width: 142rpx; }
.field input { flex: 1; font-size: 30rpx; height: 56rpx; }
</style>
