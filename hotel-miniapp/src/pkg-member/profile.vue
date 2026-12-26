<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useSession } from '../stores/session'
import { returnToTab } from '../platform/navigation'
import { failure } from '../api/orders'

const session = useSession()
const draft = ref(session.user?.username || '')
const saving = ref(false)
const message = ref('')
const valid = computed(() => draft.value.trim() && draft.value.trim().length <= 20)
watch(() => session.user?.id, () => {
  draft.value = session.user?.username || ''
  message.value = ''
})
async function save() {
  if (!valid.value || saving.value || !session.user || session.checking) return
  saving.value = true
  message.value = ''
  try {
    await session.rename(draft.value)
    uni.navigateBack({ fail: () => returnToTab('me') })
  } catch (error) {
    const result = failure(error)
    if (result.uncertain && session.user) await session.restore()
    message.value = result.uncertain ? '保存结果待核实，请返回「我的」查看昵称' : result.message
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <view class="booking">
    <view v-if="session.user" class="panel">
      <view class="title">昵称</view>
      <input v-model="draft" maxlength="20" placeholder="输入 1 至 20 个字" :disabled="saving" @confirm="save" />
      <view class="hint">昵称会展示在房型评价中，请勿使用手机号等个人信息。</view>
      <view v-if="message" class="notice">{{ message }}</view>
      <button class="primary" :disabled="!valid || saving || session.checking" @tap="save">{{ saving ? '保存中…' : '保存昵称' }}</button>
    </view>
    <button v-else @tap="returnToTab('me')">返回我的</button>
  </view>
</template>
<style>
@import '../styles/booking.css';
input { margin: 26rpx 0; background: #f4f6f2; padding: 24rpx; border-radius: 16rpx; }
</style>
