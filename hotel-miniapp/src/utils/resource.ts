import { ref, shallowRef } from 'vue'

// 同一资源只接受最新请求的结果，包括失败和 loading 状态。
export function resource<T>() {
  const data = shallowRef<T>()
  const error = ref('')
  const loading = ref(false)
  let sequence = 0

  async function refresh(fetch: () => Promise<T>) {
    const current = ++sequence
    data.value = undefined
    error.value = ''
    loading.value = true
    try {
      const value = await fetch()
      if (sequence === current) data.value = value
    } catch (e) {
      if (sequence === current) {
        // 微信运行环境跨上下文传递的错误不一定保留 Error 原型。
        const message = e && typeof e === 'object' && 'message' in e ? e.message : null
        error.value = typeof message === 'string' && message ? message : '连接失败，请检查网络后重试'
      }
    } finally {
      if (sequence === current) loading.value = false
    }
  }
  return { data, error, loading, refresh }
}
