import type { Stay } from '../utils/stay'

export type Tab = 'home' | 'me' | 'orders'

export function openRoom(id: number, stay: Stay, page: 'room' | 'confirm' = 'room') {
  uni.navigateTo({ url: '/pkg-booking/' + page + '?id=' + id + '&checkIn=' + stay.checkIn + '&checkOut=' + stay.checkOut })
}

export function openLogin(from: Tab | 'confirm') {
  uni.navigateTo({ url: '/pages/login/index?from=' + from })
}

export function returnToTab(from: unknown) {
  if (from === 'orders') {
    uni.switchTab({ url: '/pages/orders/index' })
    return
  }
  if (from === 'confirm') {
    const pages = getCurrentPages()
    if (pages[pages.length - 2]?.route === 'pkg-booking/confirm') {
      uni.navigateBack()
      return
    }
  }
  uni.switchTab({ url: from === 'home' ? '/pages/home/index' : '/pages/me/index' })
}
