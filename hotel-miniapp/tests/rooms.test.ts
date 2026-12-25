import { afterEach, expect, it, vi } from 'vitest'
import { imageUrl } from '../src/api/request'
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
    method: 'GET', url: expect.stringMatching(/\/user\/roomType\/list$/), data: { ...stay, sort: 'price_desc' }
  })
  expect(request.mock.calls[0][0]).not.toHaveProperty('header')
})

it('rejects business failures on HTTP 200', async () => {
  vi.stubGlobal('uni', { request: ({ success }: { success: (res: unknown) => void }) =>
    success({ statusCode: 200, data: { code: 409, message: '日期无效' } }) })
  await expect(loadHotel()).rejects.toThrow('日期无效')
})

it('clears outdated stock on failure and retries with fresh data', async () => {
  const state = resource<number>()
  await state.refresh(async () => 3)
  await state.refresh(() => Promise.reject({ message: '连接失败' }))
  expect(state.error.value).toBe('连接失败')
  expect(state.data.value).toBeUndefined()
  await state.refresh(async () => 0)
  expect(state.error.value).toBe('')
  expect(state.data.value).toBe(0)
})

it('accepts download paths and HTTPS images, otherwise uses local artwork', () => {
  expect(imageUrl('/api/file/download/room.jpg')).toMatch(/\/api\/file\/download\/room.jpg$/)
  expect(imageUrl('https://example.org/room.jpg')).toBe('https://example.org/room.jpg')
  expect(imageUrl(null)).toBe('')
  expect(imageUrl('//example.org/room.jpg')).toBe('')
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
