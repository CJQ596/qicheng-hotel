import { expect, it } from 'vitest'
import { levelHint } from '../src/api/member'
import { signedPoints } from '../src/pkg-member/ledger'

it('calculates progress from growth, not spendable balance', () => {
  const member = { userId: 1, levelName: '普通会员', points: 63, totalPoints: 263, discount: 1 }
  expect(levelHint({ ...member, nextLevelName: '银卡', nextLevelPoints: 1000 })).toContain('737')
  expect(levelHint(member)).toBe('已达最高等级')
})

it('shows the sign of ledger changes, including net refunds', () => {
  expect([100, -5, 0].map(signedPoints)).toEqual(['+100', '-5', '0'])
})
