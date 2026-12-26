import { api } from '@/api/http'
import type { PageResult } from '@/types'

export type Match = {
  match: 'UNREGISTERED' | 'UNAVAILABLE' | 'AVAILABLE' | 'ACTIVE' | 'LEFT'
  userId: number
  nickname: string
  maskedPhone: string
  staffId?: number
}
export type Filter = { name:string, phone:string, cleanerNo:string, status?:number, pageNum:number, pageSize:number }
export type Staff = {
  staffId:number, userId:number, cleanerNo:string, name:string, maskedPhone:string
  status:number, eligible:boolean, accountAvailable:boolean, version:number
  hireDate?:string, leaveDate?:string, remark?:string
  completedCount:number, unfinishedCount:number, exceptionCount:number, assignedCount:number, progressCount:number
  history:PageResult<{operation:string,createTime:string}>
}

const base = '/admin/clean/staff'
export const cleaners = {
  page: (filter:Filter) => api.post<PageResult<Staff>>(base+'/page', undefined, filter),
  lookup: (phone:string) => api.post<Match>(base+'/lookup', undefined, {phone}),
  hire: (userId:number, phone:string, name:string, remark:string) =>
    api.post<Staff>(base+'/hire', undefined, {userId,phone,name,remark}),
  detail: (id:number) => api.get<Staff>(base+'/'+id),
  history: (id:number, pageNum:number) => api.get<Staff['history']>(base+'/'+id+'/history',{pageNum}),
  edit: (item:Staff, name:string, remark:string) =>
    api.put<Staff>(base+'/'+item.staffId,{name,remark,version:item.version}),
  change: (item:Staff) => api.post<Staff>(base+'/'+item.staffId+(item.status ? '/leave':'/rehire'),
    undefined, {version:item.version})
}
