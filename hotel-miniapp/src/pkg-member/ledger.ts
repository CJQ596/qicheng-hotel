import { signedRequest } from '../api/member'

export type Page<T> = { total: number; records: T[] }
type Entry = { id: number; points: number; typeDesc: string; remark: string; createTime: string }
export const records = (pageNum: number) =>
  signedRequest<Page<Entry>>('/user/member/points/records', 'GET', { pageNum, pageSize: 10 })

export function signedPoints(points: number) {
  return points > 0 ? '+' + points : String(points)
}
