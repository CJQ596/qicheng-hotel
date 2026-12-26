import { afterEach, expect, it, vi } from 'vitest'
import { signedRequest } from '../src/api/member'
import { setFavorite } from '../src/api/favorites'

vi.mock('../src/api/member', () => ({ signedRequest: vi.fn() }))
const send = vi.mocked(signedRequest)
afterEach(() => { send.mockReset() })

it('does not invert a favorite already changed elsewhere', async () => {
  send.mockResolvedValueOnce({ collected: false })
  expect(await setFavorite(3, false)).toBe(false)
  expect(send).toHaveBeenCalledTimes(1)
})

it('checks the result of a lost response without repeating toggle', async () => {
  send.mockResolvedValueOnce({ collected: false }).mockRejectedValueOnce(new Error())
    .mockResolvedValueOnce({ collected: true })
  expect(await setFavorite(3, true)).toBe(true)
  expect(send.mock.calls).toEqual([['/user/collect/check/3'], ['/user/collect/toggle/3', 'POST'], ['/user/collect/check/3']])
})

it('does not write with an unknown initial state', async () => {
  send.mockResolvedValueOnce({})
  await expect(setFavorite(3, true)).rejects.toThrow()
  expect(send).toHaveBeenCalledTimes(1)
})
