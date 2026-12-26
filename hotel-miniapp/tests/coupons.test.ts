import { expect, it } from 'vitest'
import { couponStatus, exchangeValid } from '../src/pkg-member/coupons'

it('requires whole points within the balance and above the minimum', () => {
  for (const value of ['99', '101', '-100', '1e2', '100.0', '']) expect(exchangeValid(value, 100)).toBe(false)
  expect(exchangeValid('100', 100)).toBe(true)
  expect(exchangeValid('123', 200)).toBe(true)
})

it('shows expiry in hotel time even with jobs disabled and preserves used status', () => {
  const item = { id: 2, amount: 1, couponTypeDesc: '升房券', status: 1, statusDesc: '未使用', expireTime: '2026-12-01 08:00:00' }
  const end = Date.parse('2026-12-01T00:00:00Z')
  expect(couponStatus(item, end - 1)).toBe('未使用')
  expect(couponStatus(item, end)).toBe('已过期')
  expect(couponStatus({ ...item, status: 2, statusDesc: '已使用' }, end)).toBe('已使用')
})
