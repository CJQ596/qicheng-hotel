import { useSession } from '../stores/session'
import { request } from '../api/request'

export const labels = { 2: '待开始', 3: '清扫中', 4: '已完成', 5: '异常' }
export type Status = keyof typeof labels
export type Task = {
  id: number
  version: number
  floor: number
  roomNum: string
  cleanerId: number
  status: Status
  assignTime: string
  startTime?: string
  finishTime?: string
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
    !Number.isSafeInteger(task.version) || task.version < 0 ||
    task.cleanerId !== owner || task.status !== status || !Number.isSafeInteger(task.id) || task.id <= 0)) {
    throw new Error('任务信息不一致，请刷新')
  }
  return result
}

export type Action = 'accept' | 'finish' | 'error'

export function validReason(text: string) {
  const length = text.trim().length
  return length > 0 && length <= 255
}

export function operate(task: Task, action: Action, reason: string) {
  const session = useSession()
  if (!Number.isSafeInteger(task.version) || task.version < 0 || !session.canClean || task.cleanerId !== session.user?.id ||
      task.status !== (action === 'accept' ? 2 : 3)) {
    throw new Error('请刷新本人任务后重试')
  }
  if (action === 'error' && !validReason(reason)) throw new Error('请填写 1 至 255 字的异常说明')
  const path = action === 'error' ? 'error' : action + '/' + task.id
  const data: Record<string, string | number> = action === 'error' ? { taskId: task.id, errorDesc: reason.trim(), version: task.version } : { version: task.version }
  return session.authorized(token => request<void>('/cleaner/task/' + path, {
    method: 'POST', data, header: { Authorization: 'Bearer ' + token }
  }, true))
}

// 异常说明来自其他员工，避免直接展示误填的手机号和证件号码。
export function maskedReason(text: string) {
  return text.replace(/\d{17}[\dXx]|1\d{10}/g, '***')
}

export function time(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : '暂无'
}
