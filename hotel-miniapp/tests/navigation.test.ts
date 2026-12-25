import { afterEach, expect, it, vi } from 'vitest'
import { openLogin, returnToTab } from '../src/platform/navigation'

afterEach(() => { vi.unstubAllGlobals() })

it.each(['home', 'me', 'orders'] as const)('preserves the %s tab with switchTab', from => {
  const navigateTo = vi.fn()
  const switchTab = vi.fn()
  vi.stubGlobal('uni', { navigateTo, switchTab })
  openLogin(from)
  expect(navigateTo).toHaveBeenCalledWith({ url: '/pages/login/index?from=' + from })
  returnToTab(from)
  expect(switchTab).toHaveBeenCalledWith({ url: '/pages/' + from + '/index' })
})

it('accepts booking return only when confirmation is directly underneath login', () => {
  const navigateBack = vi.fn()
  const switchTab = vi.fn()
  vi.stubGlobal('uni', { navigateBack, switchTab })
  const pages = [{ route: 'pkg-booking/confirm' }, { route: 'pages/login/index' }]
  vi.stubGlobal('getCurrentPages', () => pages)
  returnToTab('confirm')
  expect(navigateBack).toHaveBeenCalledTimes(1)
  pages.shift()
  returnToTab('confirm')
  expect(switchTab).toHaveBeenCalledWith({ url: '/pages/me/index' })
})

it.each([undefined, '/pages/login/index', 'home?next=other', 'https://example.org'])(
  'ignores unsupported return targets (%s)', from => {
    const switchTab = vi.fn()
    vi.stubGlobal('uni', { switchTab })
    returnToTab(from)
    expect(switchTab).toHaveBeenCalledWith({ url: '/pages/me/index' })
  }
)
