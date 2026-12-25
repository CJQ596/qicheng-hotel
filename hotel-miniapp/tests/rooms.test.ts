import { afterEach, expect, it, vi } from 'vitest'
import { loadRooms, loadHotel } from '../src/api/rooms'
import { oneNight, todayInShanghai } from '../src/utils/stay'
import { resource } from '../src/utils/resource'

afterEach(() => { vi.unstubAllGlobals() })

it('sends dates and price sort to the public endpoint without credentials', async () => {
  const request = vi.fn(({ success }) => success({ statusCode: 200, data: { code: 200, data: [] } }))
  vi.stubGlobal('uni', { request })
  const stay = oneNight(todayInShanghai())
  expect(await loadRooms(stay, 'price_desc')).toEqual([])
  expect(request.mock.calls[0][0]).toMatchObject({
    method: 'GET', url: 'http://127.0.0.1:8080/user/roomType/list', data: { ...stay, sort: 'price_desc' }
  })
  expect(request.mock.calls[0][0]).not.toHaveProperty('header')
})

it('rejects business failures on HTTP 200', async () => {
  vi.stubGlobal('uni', { request: ({ success }: any) =>
    success({ statusCode: 200, data: { code: 409, message: '日期无效' } }) })
  await expect(loadHotel()).rejects.toThrow('日期无效')
})

it('discards stale responses even when requests finish out of order', async () => {
  const list = resource<number>()
  let finish!: (value: number) => void
  const before = list.refresh(() => new Promise(resolve => { finish = resolve }))
  await list.refresh(async () => 2)
  finish(1)
  await before
  expect(list.data.value).toBe(2)
  expect(list.loading.value).toBe(false)
})
