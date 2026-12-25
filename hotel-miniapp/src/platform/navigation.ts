export type Tab = 'home' | 'me'

export function openLogin(from: Tab) {
  uni.navigateTo({ url: '/pages/login/index?from=' + from })
}

export function returnToTab(from: unknown) {
  uni.switchTab({ url: from === 'home' ? '/pages/home/index' : '/pages/me/index' })
}
