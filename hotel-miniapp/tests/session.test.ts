import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useSession } from '../src/stores/session'
import * as auth from '../src/api/auth'
import { ApiError } from '../src/api/request'

vi.mock('../src/api/auth', () => ({ login: vi.fn(), refresh: vi.fn(), updateName: vi.fn(), logout: vi.fn() }))

const saved = new Map<string, string>()
const key = 'qicheng:session:test:http://127.0.0.1:8080'
const login = vi.mocked(auth.login)
const refresh = vi.mocked(auth.refresh)
const logout = vi.mocked(auth.logout)
const denied = (code = 40101) => new ApiError(code, 'denied')

function result(token: string, permissions: string[] = []): auth.Login {
  return { accessToken: token, refreshToken: token + '-refresh',
    user: { id: 1, phone: 'masked', username: token, permissions } }
}

function pending<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: Error) => void
  const promise = new Promise<T>((ok, fail) => { resolve = ok; reject = fail })
  return { resolve, reject, promise }
}

beforeEach(() => {
  setActivePinia(createPinia())
  saved.clear()
  vi.stubGlobal('uni', {
    getStorageSync: (key: string) => saved.get(key),
    setStorageSync: (key: string, value: string) => saved.set(key, value),
    removeStorageSync: (key: string) => saved.delete(key)
  })
  login.mockResolvedValue(result('a', ['old']))
  refresh.mockResolvedValue(result('b', ['new']))
  logout.mockResolvedValue(undefined)
})

afterEach(() => {
  vi.resetAllMocks()
  vi.unstubAllGlobals()
})

async function signedIn() {
  const store = useSession()
  await store.login('phone', 'input')
  return store
}

it('renames the current user without losing permissions', async () => {
  const store = await signedIn()
  vi.mocked(auth.updateName).mockResolvedValue('小栖')
  await store.rename('小栖')
  expect(store.user).toMatchObject({ username: '小栖', permissions: ['old'] })
})

it('keeps guests anonymous and persists only the environment-specific refresh token', async () => {
  saved.set('other', 'untouched')
  await useSession().restore()
  expect(refresh).not.toHaveBeenCalled()
  const store = await signedIn()
  expect([...saved.entries()]).toEqual([['other', 'untouched'], [key, 'a-refresh']])
  await store.logout()
  expect([...saved.keys()]).toEqual(['other'])
})

it('validates cold starts before displaying personal data and replaces permissions on resume', async () => {
  saved.set(key, 'stored')
  const store = useSession()
  const cold = store.restore()
  expect(store.user).toBeUndefined()
  await Promise.all([cold, store.restore()])
  expect(refresh).toHaveBeenCalledExactlyOnceWith('stored')
  expect(store.user?.permissions).toEqual(['new'])
  refresh.mockResolvedValue(result('c'))
  await store.restore()
  expect(refresh).toHaveBeenLastCalledWith('b-refresh')
  expect(store.user?.permissions).toEqual([])
  expect(saved.get(key)).toBe('c-refresh')
})

it('coalesces simultaneous 40101s and reuses the rotated token for late 40101s', async () => {
  const store = await signedIn()
  const slow = pending<string>()
  const operation = vi.fn(async (token: string) => {
    if (token === 'a') throw denied()
    return token
  })
  const late = store.authorized(t => t === 'a' ? slow.promise : operation(t))
  const burst = Array.from({ length: 6 }, () => store.authorized(operation))
  expect(await Promise.all(burst)).toEqual(Array(6).fill('b'))
  slow.reject(denied())
  expect(await late).toBe('b')
  expect(refresh).toHaveBeenCalledExactlyOnceWith('a-refresh')
  expect(store.user?.permissions).toEqual(['new'])
})

it('retries the original operation only once', async () => {
  const store = await signedIn()
  const expired = vi.fn().mockRejectedValue(denied())
  await expect(store.authorized(expired)).rejects.toMatchObject({ code: 40101 })
  expect(expired).toHaveBeenCalledTimes(2)
  expect(refresh).toHaveBeenCalledTimes(1)
  expect(store.user).toBeUndefined()
  expect(saved.size).toBe(0)
})

it.each([401, 40101])('clears invalid refresh credentials (%i) without recursion', async code => {
  const store = await signedIn()
  refresh.mockRejectedValue(denied(code))
  await store.restore()
  expect(refresh).toHaveBeenCalledTimes(1)
  expect(store.notice).toContain('重新登录')
  expect(store.user).toBeUndefined()
  expect(saved.size).toBe(0)
})

it('keeps permissions failures separate from unauthenticated requests', async () => {
  const store = await signedIn()
  for (const code of [403, 0, 401]) {
    const operation = vi.fn().mockRejectedValue(denied(code))
    await expect(store.authorized(operation)).rejects.toMatchObject({ code })
    expect(operation).toHaveBeenCalledTimes(1)
    expect(Boolean(store.user)).toBe(code !== 401)
  }
  expect(refresh).not.toHaveBeenCalled()
})

it('hides stale personal data while offline and allows a manual recovery', async () => {
  const store = await signedIn()
  refresh.mockRejectedValueOnce(denied(0))
  await store.restore()
  expect(store.user).toBeUndefined()
  expect(store.notice).toContain('网络')
  expect(store.canRetry).toBe(true)
  expect(saved.get(key)).toBe('a-refresh')
  await store.restore()
  expect(store.user?.username).toBe('b')
  expect(store.canRetry).toBe(false)
})

it('detaches immediately during rotation and revokes only the former session', async () => {
  const store = await signedIn()
  const flight = pending<auth.Login>()
  refresh.mockReturnValue(flight.promise)
  const resume = store.restore()
  const operation = vi.fn()
  const blocked = store.authorized(operation)
  const exit = store.logout()
  expect(saved.size).toBe(0)
  expect(store.user).toBeUndefined()
  login.mockResolvedValue(result('next'))
  await store.login('other', 'input')
  flight.resolve(result('rotated'))
  await resume
  await expect(blocked).rejects.toThrow('会话已切换')
  expect(operation).not.toHaveBeenCalled()
  expect(await exit).toBe(true)
  expect(logout).toHaveBeenCalledExactlyOnceWith('rotated')
  expect(store.user?.username).toBe('next')
  expect(saved.get(key)).toBe('next-refresh')
})

it.each(['success', 'denied'])('discards stale %s even after re-login with the same id', async mode => {
  const store = await signedIn()
  const flight = pending<string>()
  const old = store.authorized(() => flight.promise)
  await store.logout()
  await store.login('phone', 'input')
  if (mode === 'success') flight.resolve('private')
  else flight.reject(denied(401))
  await expect(old).rejects.toThrow('会话已切换')
  expect(store.user?.username).toBe('a')
})

it('clears local data even if remote logout fails after one renewal', async () => {
  const store = await signedIn()
  logout.mockRejectedValueOnce(denied()).mockRejectedValueOnce(denied(0))
  expect(await store.logout()).toBe(false)
  expect(logout.mock.calls).toEqual([['a'], ['b']])
  expect(saved.size).toBe(0)
  expect(store.user).toBeUndefined()
})

it('cancels a login when leaving the form', async () => {
  const store = useSession()
  const submitted = store.login('phone', 'input')
  store.cancelLogin()
  expect(await submitted).toBe(false)
  expect(store.user).toBeUndefined()
  expect(logout).toHaveBeenCalledExactlyOnceWith('a')
})
