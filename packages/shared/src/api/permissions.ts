import { api } from './http'
import { useAuthStore } from '../stores/auth'

let requestId = 0
export async function refreshPermissions() {
  const auth = useAuthStore()
  const id = ++requestId
  const user = auth.user
  if (!user) return false
  const data = await api.get<{userId:number,permissions:string[]}>('/api/me/permissions')
  if (id !== requestId || user.id !== auth.user?.id || data.userId !== user.id) return false
  auth.updatePermissions(data.permissions)
  return true
}
