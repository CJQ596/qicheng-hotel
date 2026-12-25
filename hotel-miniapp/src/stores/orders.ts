import { defineStore } from 'pinia'
import { ref, shallowRef, watch } from 'vue'
import { useSession } from './session'
import { failure, orderPage, type Order } from '../api/orders'

export const useOrders = defineStore('orders', () => {
  const session = useSession()
  const rows = shallowRef<Order[]>([])
  const status = ref(0)
  const target = ref('')
  const notice = ref('')
  const loading = ref(false)
  const error = ref('')
  const more = ref(false)
  let page = 0
  let sequence = 0

  function reset() {
    sequence++
    rows.value = []
    status.value = page = 0
    target.value = notice.value = error.value = ''
    loading.value = more.value = false
  }
  watch(() => session.user?.id, reset, { flush: 'sync' })

  function locate(orderNo: string, message = '') {
    reset()
    target.value = orderNo
    notice.value = message
  }

  async function load(append = false) {
    if (!session.user || (append && (!more.value || loading.value))) return
    const id = ++sequence
    if (!append) {
      page = 0
      rows.value = []
      more.value = false
    }
    loading.value = true
    error.value = ''
    try {
      const result = await orderPage(page + 1, status.value)
      if (sequence !== id) return
      page++
      rows.value = rows.value.concat(result.records)
      more.value = rows.value.length < result.total && result.records.length > 0
      if (target.value) {
        const match = result.records.find(o => o.orderNo === target.value)
        if (match) {
          target.value = ''
          return match.id
        }
      }
    } catch (e) {
      if (sequence === id) error.value = failure(e).message
    } finally {
      if (sequence === id) loading.value = false
    }
  }

  return { rows, status, target, notice, loading, error, more, reset, locate, load }
})
