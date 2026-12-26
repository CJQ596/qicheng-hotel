import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { watch } from 'vue'
import { useSession } from '../stores/session'
import { resource } from './resource'

// 页面返回时重新读取。隐藏页不跟随续期请求，换号时立即清空。
export function personal<T>(query: () => Promise<T>) {
  const session = useSession()
  const result = resource<T>()
  let visible = false
  function load() {
    if (visible && session.user && !session.checking) return result.refresh(query)
  }
  function hide() { visible = false }
  onShow(() => { visible = true; load() })
  onHide(hide)
  onUnload(hide)
  watch(() => session.user?.id, () => {
    result.data.value = undefined
    result.error.value = ''
    load()
  })
  watch(() => session.checking, checking => { if (!checking) load() })
  return { ...result, load, session }
}
