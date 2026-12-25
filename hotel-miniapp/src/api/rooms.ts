import { get } from './request'
import { todayInShanghai, validStay, type Stay } from '../utils/stay'

export type Hotel = { name: string; address: string; phone: string }
export type Sort = 'price_asc' | 'price_desc'
export type Room = {
  id: number
  typeName: string
  price: number
  area: number
  bedNum: number
  coverImage: string | null
  intro: string | null
  availableCount: number
}

export const loadHotel = () => get<Hotel>('/user/hotel')

export async function loadRooms(stay: Stay, sort: Sort) {
  if (!validStay(stay, todayInShanghai())) throw new Error('请选择今天起 90 天内的 1 至 30 晚')
  return get<Room[]>('/user/roomType/list', { ...stay, sort })
}
