export const base = (import.meta.env.VITE_API_BASE_URL ||
  (import.meta.env.DEV ? 'http://127.0.0.1:8080' : '')).replace(/\/+$/, '')

export function imageUrl(path: string | null) {
  if (!path) return ''
  if (/^https:\/\//i.test(path)) return path
  return base && path.startsWith('/api/file/download/') ? base + path : ''
}

export class ApiError extends Error {
  constructor(public code: number, message: string) {
    super(message)
  }
}

type Options = {
  method: 'GET' | 'POST' | 'PUT'
  data?: Record<string, string | number> | string
  header?: Record<string, string>
}

export function request<T>(path: string, options: Options, allowEmpty = false): Promise<T> {
  return new Promise((resolve, reject) => {
    if (!base) return reject(new Error('未配置酒店服务地址'))
    uni.request({
      url: base + path,
      ...options,
      timeout: 10000,
      success({ statusCode, data: raw }) {
        const body = raw as { code: number; message?: string; data: T }
        const fallback = '酒店服务暂时不可用'
        if (statusCode !== 200) {
          // 只有明确的鉴权拒绝才允许重试，不能将网关错误当成过期。
          const code = statusCode === 401 && body?.code === 40101 ? 40101 : statusCode
          reject(new ApiError(code, statusCode === 403 ? '无操作权限' : fallback))
        } else if (body?.code !== 200) {
          reject(new ApiError(body?.code, body?.message || fallback))
        } else if (!allowEmpty && body.data == null) {
          reject(new Error(fallback))
        } else {
          resolve(body.data)
        }
      },
      fail() { reject(new ApiError(0, '连接失败，请检查网络后重试')) }
    })
  })
}

export function get<T>(path: string, data?: Record<string, string>) {
  return request<T>(path, { method: 'GET', data })
}
