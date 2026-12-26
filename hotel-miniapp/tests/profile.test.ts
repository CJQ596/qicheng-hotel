import { afterEach, expect, it, vi } from 'vitest'
import { updateName } from '../src/api/auth'

afterEach(() => { vi.unstubAllGlobals() })

it('trims the nickname and accepts a successful empty response', async () => {
  const request = vi.fn(opts => opts.success({ statusCode: 200, data: { code: 200 } }))
  vi.stubGlobal('uni', { request })
  await expect(updateName('access', '  小栖 ')).resolves.toBe('小栖')
  expect(request).toHaveBeenCalledWith(expect.objectContaining({
    method: 'PUT', url: expect.stringContaining('/user/member/profile'),
    header: { Authorization: 'Bearer access' }, data: { username: '小栖' }
  }))
})

it.each(['  ', '旅'.repeat(21)])('rejects invalid names locally', async name => {
  await expect(updateName('access', name)).rejects.toThrow('昵称')
})
