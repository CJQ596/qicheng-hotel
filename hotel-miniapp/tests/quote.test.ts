import { afterEach, expect, it, vi } from 'vitest'
import { changed, quote, selection, subtotal } from '../src/pkg-booking/quote'
import { plusDays, todayInShanghai } from '../src/utils/stay'

const checkIn = todayInShanghai()
const checkOut = plusDays(checkIn, 2)
const stay = selection({ id: '3', checkIn, checkOut, price: '1' })
const days = [0, 1].map(i => ({ date: plusDays(checkIn, i), available: 2 - i }))
const room = { id: 3, price: 298.1, availableCount: 1, days }

afterEach(() => { vi.unstubAllGlobals() })
it('requests only the selected room and dates, ignoring injected prices', async () => {
  const request = vi.fn(({ success }) => success({ statusCode: 200, data: { code: 200, data: room } }))
  vi.stubGlobal('uni', { request })
  expect(stay).toEqual({ roomTypeId: 3, checkIn, checkOut })
  const current = await quote(stay)
  expect(request.mock.calls[0][0].data).toEqual({ checkIn, checkOut })
  expect(subtotal(current.price, stay)).toBe(596.2)
  expect(changed(current, { ...current, price: 299 })).toBe(true)
  expect(changed(current, { ...current, days: days.map(d => ({ ...d, available: 1 })) })).toBe(true)
})
it.each([[], days.slice(1), [...days].reverse(), [days[0], { ...days[1], available: 0 }]])(
  'rejects inconsistent stock %#', async (...items) => {
    vi.stubGlobal('uni', { request: vi.fn(({ success }) =>
      success({ statusCode: 200, data: { code: 200, data: { ...room, days: items } } }) ) })
    await expect(quote(stay)).rejects.toThrow('不完整')
  }
)
it('rejects invalid links before sending requests', async () => {
  await expect(quote(selection())).rejects.toThrow('日期无效')
})
