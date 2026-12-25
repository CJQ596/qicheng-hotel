import dayjs from 'dayjs'
import utc from 'dayjs/plugin/utc'

dayjs.extend(utc)

export type Stay = { checkIn: string; checkOut: string }
export const todayInShanghai = (now = Date.now()) => dayjs.utc(now).utcOffset(480).format('YYYY-MM-DD')
export const plusDays = (day: string, n: number) => dayjs.utc(day).add(n, 'day').format('YYYY-MM-DD')
export const oneNight = (checkIn: string): Stay => ({ checkIn, checkOut: plusDays(checkIn, 1) })
export const nights = (stay: Stay) => dayjs.utc(stay.checkOut).diff(dayjs.utc(stay.checkIn), 'day')

export function validStay(stay: Stay, today: string) {
  const { checkIn, checkOut } = stay
  return plusDays(checkIn, 0) === checkIn && plusDays(checkOut, 0) === checkOut &&
    today <= checkIn && checkIn < checkOut && checkOut <= plusDays(today, 90) &&
    nights(stay) <= 30
}
