import { get } from '../api/request'
import type { Room } from '../api/rooms'
import { nights, plusDays, todayInShanghai, validStay, type Stay } from '../utils/stay'

export type Selection = Stay & { roomTypeId: number }
export type Quote = Room & { days: { date: string; available: number }[] }

export function selection(query: Record<string, string | undefined> = {}): Selection {
  return { roomTypeId: Number(query.id), checkIn: query.checkIn || '', checkOut: query.checkOut || '' }
}

export function subtotal(price: number, stay: Stay) {
  return Math.round(price * 100) * nights(stay) / 100
}

export async function quote(stay: Selection) {
  const { roomTypeId, checkIn, checkOut } = stay
  if (!Number.isSafeInteger(roomTypeId) || roomTypeId < 1 || !validStay(stay, todayInShanghai())) {
    throw new Error('房型或日期无效，请返回订房页重新选择')
  }
  const room = await get<Quote>('/user/roomType/detail/' + roomTypeId, { checkIn, checkOut })
  if (room.id !== roomTypeId || !Number.isFinite(room.price) || room.price < 0 ||
    room.days?.length !== nights(stay) || room.days.some((d, i) =>
      d.date !== plusDays(checkIn, i) || !Number.isInteger(d.available) || d.available < 0) ||
    room.availableCount !== Math.min(...room.days.map(d => d.available))) {
    throw new Error('房价或余量信息不完整，请重新查询')
  }
  return room
}

export function changed(a: Quote, b: Quote) {
  return a.price !== b.price || a.days.some((day, i) => day.available !== b.days[i]?.available)
}
