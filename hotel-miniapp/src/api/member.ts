import { useSession } from '../stores/session'
import { request } from './request'

export type Member = {
  userId: number
  levelName: string
  points: number
  totalPoints: number
  discount: number
  nextLevelPoints?: number
  nextLevelName?: string
}

export function signedRequest<T>(path: string, method: 'GET' | 'POST' = 'GET',
  data?: Record<string, string | number>, allowEmpty = false) {
  return useSession().authorized(token => request<T>(path, {
    method, data, header: { Authorization: 'Bearer ' + token }
  }, allowEmpty))
}

export const memberInfo = () => signedRequest<Member>('/user/member/info')

export function levelHint(member: Member) {
  if (!member.nextLevelName || !member.nextLevelPoints) return '已达最高等级'
  return '距' + member.nextLevelName + '还差 ' + (member.nextLevelPoints - member.totalPoints) + ' 成长值'
}
