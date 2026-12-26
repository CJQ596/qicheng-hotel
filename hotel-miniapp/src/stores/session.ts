import { defineStore } from 'pinia'
import { computed, ref, shallowRef } from 'vue'
import * as auth from '../api/auth'
import { base, request } from '../api/request'

const key = 'qicheng:session:' + import.meta.env.MODE + ':' + base
type Session = {
  refreshToken: string
  accessToken?: string
  rotating?: Promise<void>
}

function codeOf(error: unknown) {
  return error && typeof error === 'object' && 'code' in error ? error.code : undefined
}

export const useSession = defineStore('session', () => {
  const user = shallowRef<auth.Profile>()
  const canClean = computed(() => !workError.value && !!user.value?.permissions.includes('clean:task:my'))
  const checking = ref(false)
  const notice = ref('')
  const canRetry = ref(false)
  let active: Session | undefined
  let attempt = 0
  let permissionCheck = 0
  const verifying = ref(false)
  const workError = ref(false)

  function invalidateCheck() {
    permissionCheck++
    verifying.value = workError.value = false
  }

  function clear(message = '') {
    attempt++
    invalidateCheck()
    active = undefined
    user.value = undefined
    checking.value = canRetry.value = false
    notice.value = message
    uni.removeStorageSync(key)
  }

  function apply(session: Session, result: auth.Login) {
    session.accessToken = result.accessToken
    session.refreshToken = result.refreshToken
    if (active !== session) return
    invalidateCheck()
    user.value = result.user
    canRetry.value = false
    notice.value = ''
    try {
      uni.setStorageSync(key, session.refreshToken)
    } catch {
      notice.value = '无法保存登录状态，下次打开需重新登录'
    }
  }

  function cancelLogin() {
    attempt++
  }

  async function login(phone: string, code: string) {
    const id = ++attempt
    const result = await auth.login(phone, code)
    if (id !== attempt) {
      // 用户已离开登录页，回收这次迟到的独立登录。
      await auth.logout(result.accessToken).catch(() => {})
      return false
    }
    active = { refreshToken: result.refreshToken }
    apply(active, result)
    return true
  }

  // 每次登录使用独立对象，即便再次登录同一账号也不复用旧请求。
  function rotate(session: Session) {
    session.rotating ??= auth.refresh(session.refreshToken)
      .then(result => apply(session, result))
      .catch(error => {
        if (active === session) {
          if ([401, 40101].includes(Number(codeOf(error)))) {
            clear('登录已失效，请重新登录')
          } else {
            user.value = undefined
            canRetry.value = true
            notice.value = codeOf(error) === 403 ? '暂无权限，请切换账号' :
              codeOf(error) === 0 ? '网络连接失败，请重试' : '暂时无法验证登录状态，请重试'
          }
        }
        throw error
      })
      .finally(() => {
        session.rotating = undefined
        if (active === session) checking.value = false
      })
    return session.rotating
  }

  async function restore() {
    if (!active) {
      const saved = uni.getStorageSync(key)
      if (!saved) return
      if (typeof saved !== 'string' || !saved.trim()) return clear()
      active = { refreshToken: saved }
    }
    invalidateCheck()
    checking.value = true
    await rotate(active).catch(() => {}) // 失败由「我的」统一提示，游客仍可查房。
  }

  async function send<T>(session: Session, operation: (token: string) => Promise<T>, exiting = false) {
    function ensureCurrent() {
      if (!exiting && session !== active) throw new Error('会话已切换')
    }

    if (session.rotating || !session.accessToken) await rotate(session)
    for (let retry = 0; ; retry++) {
      ensureCurrent()
      const token = session.accessToken!
      try {
        const result = await operation(token)
        ensureCurrent()
        return result
      } catch (error) {
        ensureCurrent()
        const code = codeOf(error)
        if (code === 40101 && retry === 0) {
          // 迟到的过期响应可能对应已被其他请求换掉的令牌。
          if (token === session.accessToken) await rotate(session)
          continue
        }
        if (!exiting && (code === 401 || code === 40101)) clear('登录已失效，请重新登录')
        throw error
      }
    }
  }

  async function authorized<T>(operation: (token: string) => Promise<T>) {
    if (!active) throw new Error('请先登录')
    return send(active, operation)
  }

  async function refreshPermissions() {
    if (!active || !user.value || checking.value) return false
    const id = ++permissionCheck
    verifying.value = true
    try {
      const data = await authorized(token => request<{userId:number, permissions:string[]}>('/api/me/permissions', {
        method: 'GET', header: { Authorization: 'Bearer ' + token }
      }))
      if (id !== permissionCheck || !user.value) return false
      if (data.userId !== user.value.id || !Array.isArray(data.permissions)) throw new Error('权限校验失败')
      user.value = { ...user.value, permissions: data.permissions }
      workError.value = false
      if (canClean.value && ['当前账号没有保洁权限', '保洁权限已失效，已返回住客端'].includes(notice.value)) {
        notice.value = ''
      }
      return canClean.value
    } catch (error) {
      if (id === permissionCheck && user.value) {
        if (codeOf(error) === 403) denyCleaner()
        else workError.value = true
      }
      return false
    } finally {
      if (id === permissionCheck) verifying.value = false
    }
  }

  function denyCleaner() {
    invalidateCheck()
    if (!user.value) return
    notice.value = '保洁权限已失效，已返回住客端'
    user.value = { ...user.value, permissions: user.value.permissions.filter(p => p !== 'clean:task:my') }
  }

  async function rename(value: string) {
    const owner = active
    const username = await authorized(token => auth.updateName(token, value))
    if (owner === active && user.value) user.value = { ...user.value, username }
  }

  async function logout() {
    const previous = active
    clear()
    if (!previous) return true
    // 本地立即退出。若正在续期，仅用轮换结果注销原会话。
    try {
      await send(previous, auth.logout, true)
      return true
    } catch {
      return false
    }
  }

  return { user, canClean, denyCleaner, refreshPermissions, verifying, workError, checking, canRetry, notice, login, cancelLogin, restore, authorized, rename, logout }
})
