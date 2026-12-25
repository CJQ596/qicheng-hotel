const base = (import.meta.env.VITE_API_BASE_URL ||
  (import.meta.env.DEV ? 'http://127.0.0.1:8080' : '')).replace(/\/+$/, '')

export function imageUrl(path: string | null) {
  if (!path) return ''
  if (/^https:\/\//i.test(path)) return path
  return base && path.startsWith('/api/file/download/') ? base + path : ''
}

type ResponseBody<T> = { code: number; message: string; data: T }

export function get<T>(path: string, data?: Record<string, string>): Promise<T> {
  return new Promise((resolve, reject) => {
    if (!base) return reject(new Error('未配置酒店服务地址'))
    uni.request({
      url: base + path,
      method: 'GET',
      data,
      timeout: 10000,
      success({ statusCode, data: raw }) {
        const body = raw as ResponseBody<T>
        if (statusCode === 200 && body?.code === 200 && body.data != null) {
          resolve(body.data)
        } else {
          reject(new Error(body?.message || '酒店服务暂时不可用'))
        }
      },
      fail() { reject(new Error('连接失败，请检查网络后重试')) }
    })
  })
}
