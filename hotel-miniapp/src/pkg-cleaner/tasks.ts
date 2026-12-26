import { useSession } from '../stores/session'
import { request } from '../api/request'

export const labels = { 2: '待开始', 3: '清扫中', 5: '异常' }
export type Status = keyof typeof labels
export type Task = {
  id: number
  floor: number
  roomNum: string
  cleanerId: number
  status: Status
  assignTime: string
  startTime?: string
  errorDesc?: string
}
type Result = { total: number; records: Task[] }
export const pageSize = 10

export async function myTasks(status: Status, pageNum: number) {
  const session = useSession()
  const owner = session.user?.id
  if (!owner || !session.canClean) throw new Error('当前账号没有保洁权限')
  const result = await session.authorized(token => request<Result>('/cleaner/task/my', {
    method: 'GET', data: { status, pageNum, pageSize }, header: { Authorization: 'Bearer ' + token }
  }))
  if (!Array.isArray(result.records) || result.records.some(task =>
    task.cleanerId !== owner || task.status !== status || !Number.isSafeInteger(task.id) || task.id <= 0)) {
    throw new Error('任务信息不一致，请刷新')
  }
  return result
}

export type Action = 'accept' | 'finish'

export function operate(task: Task, action: Action) {
  const session = useSession()
  if (!session.canClean || task.cleanerId !== session.user?.id ||
      task.status !== (action === 'accept' ? 2 : 3)) {
    throw new Error('请刷新本人任务后重试')
  }
  return session.authorized(token => request<void>('/cleaner/task/' + action + '/' + task.id, {
    method: 'POST', header: { Authorization: 'Bearer ' + token }
  }, true))
}

export function time(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : '暂无'
}
