// 后端按分抵扣。使用整数分算预览，最终以订单详情为准。
export function deduction(payPrice: number, balance: number, value: string) {
  const cents = Math.round(payPrice * 100)
  const max = Math.min(balance, cents)
  const points = value === '' ? 0 : Number(value)
  const valid = /^\d*$/.test(value) && Number.isSafeInteger(points) && points <= max
  return { max, points, valid, remaining: valid ? ((cents - points) / 100).toFixed(2) : '' }
}
