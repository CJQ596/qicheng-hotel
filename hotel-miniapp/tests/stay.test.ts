import { describe, expect, it } from 'vitest'
import { nights, oneNight, plusDays, todayInShanghai, validStay } from '../src/utils/stay'
import { loadRooms } from '../src/api/rooms'

describe('Shanghai stay dates', () => {
  const today = '2028-02-28'
  it('uses hotel midnight even on a device in another timezone', () => {
    expect(todayInShanghai(Date.parse('2028-02-28T15:59:59Z'))).toBe(today)
    expect(todayInShanghai(Date.parse('2028-02-28T16:00:00Z'))).toBe('2028-02-29')
  })

  it('counts leap day, excludes departure and crosses year boundaries', () => {
    expect(nights({ checkIn: today, checkOut: '2028-03-01' })).toBe(2)
    expect(oneNight('2028-12-31').checkOut).toBe('2029-01-01')
  })

  it.each([
    [-1, 1, false], [0, 0, false], [1, 0, false], [0, 1, true],
    [0, 30, true], [0, 31, false], [89, 90, true], [89, 91, false]
  ])('allows valid arrival +%i and departure +%i', (a, b, valid) => {
    expect(validStay({ checkIn: plusDays(today, a), checkOut: plusDays(today, b) }, today)).toBe(valid)
  })

  it('blocks invalid dates before sending requests', async () => {
    expect(validStay({ checkIn: today, checkOut: '2028-02-30' }, today)).toBe(false)
    await expect(loadRooms({ checkIn: '', checkOut: '' }, 'price_asc')).rejects.toThrow('90 天')
  })
})
