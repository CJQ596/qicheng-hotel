import { ref, shallowRef, watch } from 'vue'
import { useSession } from '../stores/session'
import { returnToTab } from '../platform/navigation'
import { failure } from '../api/orders'
import { myTasks, operate, validReason, type Action, pageSize, type Status, type Task } from './tasks'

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
  const busy = ref(false)
  const notice = ref('')
  const confirming = ref(0)
  const reporting = ref(0)
  const reason = ref('')
  function report(id: number) {
    confirming.value = 0
    reporting.value = id
    reason.value = ''
  }
  let visible = false
  let version = 0

  function clear() {
    version++
    loading.value = false
    rows.value = []
    busy.value = false
    report(0)
    notice.value = ''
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
  async function load(next: Status = status.value, number = page.value, message = ''): Promise<void> {
    if (!visible || session.checking) return
    if (!session.canClean) {
      session.notice ||= session.user ? '当前账号没有保洁权限' : '请先登录有保洁权限的账号'
      return leave()
    }
    if (busy.value) return
    clear()
    notice.value = message
    status.value = next
    page.value = number
    const current = version
    loading.value = true
    try {
      const result = await myTasks(next, number)
      if (current !== version || !session.canClean) return
      // 重派后当前页可能已不存在。
      if (number > 1 && !result.records.length) return load(next, 1, message)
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
  async function act(id: number, action: Action) {
    if (!visible || busy.value || session.checking || !session.canClean) return
    const task = rows.value.find(row => row.id === id)
    if (!task || (action === 'finish' && confirming.value !== id)) return
    if (action === 'error' && (reporting.value !== id || !validReason(reason.value))) return
    busy.value = true
    const current = version
    let next = status.value
    let message = ''
    try {
      await operate(task, action, reason.value)
      next = action === 'accept' ? 3 : action === 'error' ? 5 : 2
      const messages = { accept: '已开始清扫', finish: '已完成清扫，房间恢复空闲', error: '异常已交前台处理' }
      message = task.roomNum + ' 房' + messages[action]
    } catch (e) {
      if (version !== current) return
      const problem = failure(e)
      if (problem.code === 403) return session.denyCleaner()
      message = problem.uncertain ? '操作结果未确认，请核对任务状态，勿重复提交' :
        problem.code === 404 ? '任务已移除或已重派，请核对最新列表' : problem.message
    } finally {
      if (version === current) {
        busy.value = false
        await load(next, 1, message)
      }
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
  return { session, reporting, reason, report, busy, notice, act, confirming, status, page, pageSize, total, rows, expanded, error, loading, load, show, hide, leave }
}
