import { signedRequest } from './member'

type Status = { collected: boolean }

export async function isFavorite(id: number) {
  if (!Number.isSafeInteger(id) || id < 1) throw new Error('房型无效')
  const result = await signedRequest<Status>('/user/collect/check/' + id)
  if (typeof result.collected !== 'boolean') throw new Error('请重新查询收藏状态')
  return result.collected
}

// toggle 并非幂等。先核对其他页面或设备是否已完成目标操作，失败后只读回查。
export async function setFavorite(id: number, wanted: boolean) {
  if (await isFavorite(id) === wanted) return wanted
  try {
    const result = await signedRequest<Status>('/user/collect/toggle/' + id, 'POST')
    if (typeof result.collected === 'boolean') return result.collected
  } catch {
    return isFavorite(id)
  }
  return isFavorite(id)
}
