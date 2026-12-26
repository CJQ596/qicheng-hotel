import { ref, shallowRef, watch } from 'vue'
import { useSession } from '../stores/session'
import { returnToTab } from '../platform/navigation'
import { myTasks, pageSize, type Status, type Task } from './tasks'

// 页面实例独享。任务与展开状态不进缓存，隐藏、换号或撤权即清空。
export function createDesk() {
  const session = useSession()
  const status = ref<Status>(2)
  const page = ref(1)
  const total = ref(0)
  const rows = shallowRef<Task[]>([])
  const expanded = ref(0)
  const loading = ref(false)
  const error = ref('')
  let visible = false
  let version = 0

  function clear() {
    version++
    loading.value = false
    rows.value = []
    total.value = expanded.value = 0
    error.value = ''
  }
  function hide() {
    visible = false
    clear()
  }
  function leave() {
    hide()
    returnToTab('me')
  }
  async function load(next: Status = status.value, number = page.value): Promise<void> {
    if (!visible || session.checking) return
    if (!session.canClean) {
      session.notice ||= session.user ? '当前账号没有保洁权限' : '请先登录有保洁权限的账号'
      return leave()
    }
    clear()
    status.value = next
    page.value = number
    const current = version
    loading.value = true
    try {
      const result = await myTasks(next, number)
      if (current !== version || !session.canClean) return
      // 重派后当前页可能已不存在。
      if (number > 1 && !result.records.length) return load(next, 1)
      rows.value = result.records
      total.value = result.total
    } catch (e) {
      if (current !== version) return
      if ((e as { code?: number })?.code === 403) session.denyCleaner()
      else error.value = '未能获取任务，请检查网络后刷新'
    } finally {
      if (current === version) loading.value = false
    }
  }
  function show() {
    visible = true
    return load()
  }
  watch([() => session.user?.id, () => session.canClean, () => session.checking], ([id, allowed, checking], [old]) => {
    if (!visible) return
    if (checking) return clear()
    if (old && old !== id && allowed) return leave()
    load()
  }, { flush: 'sync' })
  return { session, status, page, pageSize, total, rows, expanded, error, loading, load, show, hide, leave }
}
