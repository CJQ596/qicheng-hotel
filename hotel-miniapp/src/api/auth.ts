import { base, request } from './request'

export type Profile = {
  id: number
  username: string | null
  phone: string
  permissions: string[]
}

export type Login = { accessToken: string; refreshToken: string; user: Profile }
export const demoEnabled = import.meta.env.DEV && /^https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/i.test(base)

async function form(path: string, fields: Record<string, string>) {
  const result = await request<Login>(path, {
    method: 'POST',
    header: { 'content-type': 'application/x-www-form-urlencoded' },
    data: Object.entries(fields).map(([key, value]) => key + '=' + encodeURIComponent(value)).join('&')
  })
  const { accessToken, refreshToken, user } = result
  if (!accessToken || !refreshToken || !user?.id || !user.phone || !Array.isArray(user.permissions)) {
    throw new Error('登录信息不完整，请重试')
  }
  return result
}

export async function login(phone: string, code: string) {
  if (!demoEnabled) throw new Error('仅本地开发环境可演示登录')
  if (!/^1[3-9]\d{9}$/.test(phone)) throw new Error('请输入正确的手机号')
  if (!code.trim()) throw new Error('请输入验证码')
  return form('/api/user/login', { phone, code })
}

export async function updateName(token: string, value: string) {
  const username = value.trim()
  if (!username || username.length > 20) throw new Error('昵称应为 1 至 20 个字')
  await request<void>('/user/member/profile', {
    method: 'PUT', data: { username }, header: { Authorization: 'Bearer ' + token }
  }, true)
  return username
}

export const refresh = (refreshToken: string) => form('/api/token/refresh', { refreshToken })

export const logout = (token: string) => request<void>('/api/logout', {
  method: 'POST', header: { Authorization: 'Bearer ' + token }
}, true)
