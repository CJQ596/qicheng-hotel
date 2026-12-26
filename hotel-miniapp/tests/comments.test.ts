import { expect, it } from 'vitest'
import type { Order } from '../src/api/orders'
import { displayText, reviewBody } from '../src/pkg-member/comments'

const order = { orderNo: 'ORD', roomTypeId: 3, orderStatus: 5 } as Order
it('only sends the completed order references and trimmed review', () => {
  expect(reviewBody(order, 5, ' 好 ')).toEqual({ orderNo: 'ORD', roomTypeId: 3, score: 5, content: '好' })
  expect(displayText('游客1' + '2'.repeat(10))).toBe('游客***')
})
it.each([1, 2, 3, 4, 6, 7])('rejects order status %i', orderStatus => {
  expect(() => reviewBody({ ...order, orderStatus }, 3, '好')).toThrow('已完成')
})
it('requires a score from 1 to 5 and nonblank text', () => {
  expect(() => reviewBody(order, 1, '   ')).toThrow()
  for (const score of [0, 2.5, 6]) expect(() => reviewBody(order, score, '好')).toThrow()
})
