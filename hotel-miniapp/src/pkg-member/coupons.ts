import { signedRequest } from '../api/member'

type Coupon = { id: number; couponTypeDesc: string; amount: number; status: number; statusDesc: string; expireTime: string }
export const coupons = () => signedRequest<Coupon[]>('/user/member/coupons')

export function couponStatus(coupon: Coupon, now = Date.now()) {
  const expires = Date.parse(coupon.expireTime.replace(' ', 'T') + '+08:00')
  return coupon.status === 1 && expires <= now ? '已过期' : coupon.statusDesc
}

export function exchangeValid(value: string, balance: number) {
  return /^[1-9]\d*$/.test(value) && Number(value) >= 100 && Number(value) <= balance
}

export const exchange = (points: number, couponType: 1 | 2) =>
  signedRequest<string>('/user/member/exchange', 'POST', { points, couponType }, true)
