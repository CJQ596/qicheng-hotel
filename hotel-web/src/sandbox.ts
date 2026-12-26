import { api } from '@/api/http'
import type { OrderDetailVO, OrderVO } from '@/types'

export const isSandbox = (order: OrderVO) => order.payType === 'ALIPAY_SANDBOX'

export function sandboxAction(order: OrderVO, action: 'sync' | 'refund' | 'cancel') {
  return api.post<OrderDetailVO>('/user/order/sandbox/' + order.id + '/' + action)
}

// 先在点击事件中打开窗口，避免异步签名完成时浏览器拦截弹窗。
export async function openCashier(order: OrderVO) {
  const tab = window.open('about:blank', '_blank')
  if (!tab) return false
  tab.opener = null
  const doc = tab.document
  doc.title = '支付宝沙箱'
  doc.body.textContent = '正在打开支付宝沙箱收银台…'
  try {
    const fields = await api.post<Record<string, string>>('/user/order/sandbox/' + order.id + '/checkout')
    const form = doc.createElement('form')
    form.method = 'post'
    form.action = 'https://openapi-sandbox.dl.alipaydev.com/gateway.do?charset=utf-8'
    for (const [name, value] of Object.entries(fields)) {
      const input = doc.createElement('input')
      input.type = 'hidden'
      input.name = name
      input.value = value
      form.append(input)
    }
    doc.body.append(form)
    form.submit()
    return true
  } catch (error) {
    tab.close()
    throw error
  }
}
