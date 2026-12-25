import { afterEach, expect, it, vi } from 'vitest'
import { login, logout, refresh } from '../src/api/auth'
import { loadHotel } from '../src/api/rooms'

function respond(data: unknown, statusCode = 200, code = 200) {
  const request = vi.fn(({ success }) => success({ statusCode, data: { code, data } }))
  vi.stubGlobal('uni', { request })
  return request
}

afterEach(() => { vi.unstubAllGlobals() })

it('uses form bodies for demo login and refresh and keeps secrets out of URLs', async () => {
  const phone = '139' + '0'.repeat(8)
  const request = respond({ accessToken: 'a', refreshToken: 'r', user: { id: 1, phone, permissions: [] } })
  await expect(login('bad', 'x')).rejects.toThrow('手机号')
  await expect(login(phone, ' ')).rejects.toThrow('验证码')
  expect(request).not.toHaveBeenCalled()
  await login(phone, 'x&y')
  await refresh('r+=')
  const post = { method: 'POST', header: { 'content-type': 'application/x-www-form-urlencoded' } }
  expect(request.mock.calls[0][0]).toMatchObject({
    ...post, url: expect.stringMatching(/\/api\/user\/login$/), data: 'phone=' + phone + '&code=x%26y'
  })
  expect(request.mock.calls[1][0]).toMatchObject({
    ...post, url: expect.stringMatching(/\/api\/token\/refresh$/), data: 'refreshToken=r%2B%3D'
  })
})

it('accepts an empty logout response only and sends a bearer token', async () => {
  const request = respond(null)
  await logout('a')
  expect(request.mock.calls[0][0]).toMatchObject({
    method: 'POST', url: expect.stringMatching(/\/api\/logout$/), header: { Authorization: 'Bearer a' }
  })
  await expect(loadHotel()).rejects.toThrow()
  await expect(refresh('r')).rejects.toThrow()
})

it('does not adopt an incomplete profile', async () => {
  respond({ accessToken: 'a', refreshToken: 'r', user: {} })
  await expect(refresh('r')).rejects.toThrow('登录信息不完整')
})

it.each([[401, 200, 401], [401, 40101, 40101], [503, 40101, 503], [200, 403, 403]])(
  'classifies HTTP %i and business %i as %i', async (http, business, expected) => {
    respond(null, http, business)
    await expect(logout('a')).rejects.toMatchObject({ code: expected })
  }
)
