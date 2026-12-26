import type { Order } from '../api/orders'
import { signedRequest } from '../api/member'
import type { Page } from './ledger'

type Review = { id: number; username: string | null; score: number; content: string; createTime: string }

export const reviews = (type: number, pageNum: number) =>
  signedRequest<Page<Review>>('/user/comment/page/' + type, 'GET', { pageNum, pageSize: 10 })

export function reviewBody(order: Order, score: number, text: string) {
  if (order.orderStatus !== 5 || !order.orderNo || !order.roomTypeId) throw new Error('仅已完成的订单可评价')
  if (!Number.isInteger(score) || score < 1 || score > 5) throw new Error('请选择 1 至 5 分')
  const content = text.trim()
  if (!content) throw new Error('请填写入住体验')
  return { roomTypeId: order.roomTypeId, orderNo: order.orderNo, content, score }
}

export function publish(order: Order, score: number, text: string) {
  return signedRequest<string>('/user/comment/publish', 'POST', reviewBody(order, score, text), true)
}

export function displayText(value: string | null) {
  return value?.replace(/1\d{10}/g, '***') || '栖程住客'
}
