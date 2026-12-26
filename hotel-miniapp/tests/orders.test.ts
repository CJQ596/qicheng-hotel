import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useOrders } from '../src/stores/orders'
import { useSession } from '../src/stores/session'
import { actions, changeOrder, createOrder, failure, orderDetail, type Order } from '../src/api/orders'
import { oneNight, todayInShanghai } from '../src/utils/stay'

import { deduction } from '../src/pkg-booking/deduction'

const send = vi.fn()
const stay = { roomTypeId: 3, ...oneNight(todayInShanghai()) }
function respond(data: unknown, code = 200) {
  send.mockImplementationOnce(({ success }) => success({ statusCode: 200, data: { code, data } }))
}

beforeEach(async () => {
  setActivePinia(createPinia())
  vi.stubGlobal('uni', { request: send, setStorageSync: vi.fn(), removeStorageSync: vi.fn() })
  respond({ accessToken: 'token', refreshToken: 'refresh', user: { id: 1, phone: 'masked', permissions: [] } })
  await useSession().login('139' + '0'.repeat(8), 'input')
  send.mockClear()
})
afterEach(() => { vi.unstubAllGlobals(); send.mockReset() })

it('caps points at the smaller of balance and discounted price, in cents', () => {
  expect(deduction(0.29, 100, '29')).toMatchObject({ valid: true, remaining: '0.00', max: 29 })
  expect(deduction(298, 232, '123').remaining).toBe('296.77')
  expect(deduction(298, 0, '').remaining).toBe('298.00')
  for (const input of ['30', '-1', '2.3', '1e1']) expect(deduction(500, 29, input).valid).toBe(false)
})

it('only sends usePoints on points payment and never falls back after timeout', async () => {
  send.mockImplementationOnce(({ fail }) => fail())
  await expect(changeOrder(42, 'pay', 123)).rejects.toMatchObject({ code: 0 })
  expect(send).toHaveBeenCalledTimes(1)
  expect(send.mock.calls[0][0]).toMatchObject({ url: expect.stringContaining('/pay/42/points'), data: { usePoints: 123 } })
  respond(null)
  await changeOrder(42, 'refund', 123)
  expect(send.mock.calls[1][0].data).toBeUndefined()
})

it('posts only the selected room and dates using the current session', async () => {
  respond('new')
  const input = { ...stay, price: 1, userId: 9 }
  expect(await createOrder(input)).toBe('new')
  const args = send.mock.calls[0][0]
  expect(args.data).toEqual(stay)
  expect(args.header.Authorization).toBe('Bearer token')
  expect(args.method).toBe('POST')
})

it('resets filters and matches by exact number across pages only once', async () => {
  const store = useOrders()
  store.status = 2
  store.locate('ABC')
  respond({ records: [{ id: 3, orderNo: 'ABC1' }], total: 2 })
  expect(await store.load()).toBeUndefined()
  expect(send.mock.calls[0][0].data).toEqual({ pageNum: '1', pageSize: '10' })
  expect(store.target).toBe('ABC')
  respond({ records: [{ id: 2, orderNo: 'ABC' }], total: 2 })
  expect(await store.load(true)).toBe(2)
  expect(send.mock.calls[1][0].data.pageNum).toBe('2')
  expect(store.target).toBe('')
  expect(store.more).toBe(false)
})

it('ignores a late response after a filter change and clears all personal data on logout', async () => {
  const store = useOrders()
  let finish!: () => void
  send.mockImplementationOnce(({ success }) => {
    finish = () => success({ statusCode: 200, data: { code: 200, data: { records: [{ id: 3 }], total: 1 } } })
  })
  const slow = store.load()
  store.status = 6
  respond({ records: [{ id: 1 }], total: 1 })
  await store.load()
  finish()
  await slow
  expect(send.mock.calls[1][0].data.orderStatus).toBe('6')
  expect(store.rows.map(o => o.id)).toEqual([1])
  respond(null)
  await useSession().logout()
  expect(store.rows).toEqual([])
  expect(store.status).toBe(0)
})

it('does not replay an uncertain creation, and distinguishes missing orders from conflicts', async () => {
  send.mockImplementationOnce(({ fail }) => fail())
  await expect(createOrder(stay).catch(failure)).resolves.toMatchObject({ uncertain: true })
  expect(send).toHaveBeenCalledTimes(1)
  respond(null, 404)
  await expect(orderDetail(1)).rejects.toMatchObject({ code: 404 })
  respond(null, 409)
  await expect(createOrder(stay).catch(failure)).resolves.toMatchObject({ code: 409, uncertain: false })
})

it.each([
  [1, 0, ['pay', 'cancel']], [2, 1, ['refund']], [3, 1, ['refund']],
  [4, 1, []], [5, 1, []], [6, 0, []], [7, 2, []], [2, 0, []]
] as const)('limits actions for status %i payment %i', async (orderStatus, payStatus, expected) => {
  expect(actions({ orderStatus, payStatus, createTime: '2026-12-31T23:59:00' } as Order,
    Date.parse('2026-12-31T16:00:00Z'))).toEqual(expected)
})

it('disables payment exactly at 30 minutes without assuming inventory was released', async () => {
  const order = { orderStatus: 1, payStatus: 0, createTime: '2026-12-31 23:59:00' } as Order
  expect(actions(order, Date.parse('2026-12-31T16:29:00Z'))).toEqual(['cancel'])
})

it.each(['pay', 'cancel', 'refund'] as const)('accepts empty success for %s and does not replay timeouts', async action => {
  respond(null)
  await changeOrder(42, action)
  expect(send.mock.calls[0][0]).toMatchObject({ url: expect.stringContaining('/user/order/' + action + '/42'),
    method: 'POST', header: { Authorization: 'Bearer token' } })
  send.mockImplementationOnce(({ fail }) => fail())
  await expect(changeOrder(42, action)).rejects.toMatchObject({ code: 0 })
  expect(send).toHaveBeenCalledTimes(2)
})
