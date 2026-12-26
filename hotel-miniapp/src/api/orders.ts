import { request } from './request'
import { useSession } from '../stores/session'
import { todayInShanghai, validStay, type Stay } from '../utils/stay'

export type Order = Stay & {
  id: number
  orderNo: string
  roomTypeId: number
  pointsDeduct?: number
  typeName: string | null
  days: number
  totalPrice: number
  payPrice: number
  orderStatus: number
  payStatus: number
  createTime: string
  roomNum: string | null
}
export const statuses = ['全部', '待支付', '已支付待确认', '已确认', '入住中', '已完成', '已取消', '已退款']
export type OrderPage = { records: Order[]; total: number }
export const actionLabels = { pay: '模拟支付', cancel: '取消订单', refund: '模拟退款' }
export type Action = keyof typeof actionLabels

export function paymentDeadline(created: string) {
  // 后端的 LocalDateTime 使用上海时间，不随设备所在时区改变。
  return Date.parse(created.replace(' ', 'T') + '+08:00') + 30 * 60 * 1000
}

export function actions(order: Order, now: number): Action[] {
  if (order.orderStatus === 1 && order.payStatus === 0) {
    return now < paymentDeadline(order.createTime) ? ['pay', 'cancel'] : ['cancel']
  }
  return [2, 3].includes(order.orderStatus) && order.payStatus === 1 ? ['refund'] : []
}

export function changeOrder(id: number, action: Action, points = 0) {
  const deduct = action === 'pay' && points > 0
  return useSession().authorized(token => request<void>('/user/order/' + action + '/' + id + (deduct ? '/points' : ''), {
    method: 'POST', data: deduct ? { usePoints: points } : undefined, header: { Authorization: 'Bearer ' + token }
  }, true))
}

export function orderPage(pageNum: number, status: number) {
  const data: Record<string, string> = { pageNum: String(pageNum), pageSize: '10' }
  if (status) data.orderStatus = String(status)
  return useSession().authorized(token => request<OrderPage>('/user/order/page', {
    method: 'GET', data, header: { Authorization: 'Bearer ' + token }
  }))
}

export function orderDetail(id: number) {
  return useSession().authorized(token => request<Order>('/user/order/detail/' + id, {
    method: 'GET', header: { Authorization: 'Bearer ' + token }
  }))
}

export async function createOrder({ roomTypeId, checkIn, checkOut }: Stay & { roomTypeId: number }) {
  if (!validStay({ checkIn, checkOut }, todayInShanghai())) throw new Error('日期已失效，请重新查房')
  const orderNo = await useSession().authorized(token => request<string>('/user/order/create', {
    method: 'POST', data: { roomTypeId, checkIn, checkOut },
    header: { Authorization: 'Bearer ' + token, 'content-type': 'application/json' }
  }))
  if (typeof orderNo !== 'string' || !orderNo.trim()) throw new Error('未收到订单号')
  return orderNo
}

export function failure(error: unknown) {
  const e = error as { code?: number; message?: string }
  return {
    code: e?.code,
    message: e?.message || '请求失败，请重试',
    uncertain: !e?.code || e.code === 408 || (e.code >= 500 && e.code < 600)
  }
}
