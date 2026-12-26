import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { effectScope } from 'vue'
import { useSession } from '../src/stores/session'
import { createDesk } from '../src/pkg-cleaner/desk'

const send = vi.fn()
const switchTab = vi.fn()
const task = { id: 9, cleanerId: 3, status: 2, roomNum: '501', floor: 5 }
const result = (records: unknown[], total = records.length) => ({ records, total })
function answer(data: unknown, code = 200) {
  send.mockImplementationOnce(({ success }) => success({ statusCode: 200, data: { code, data } }))
}
let scope = effectScope()
async function start(permissions = ['clean:task:my']) {
  answer({ user: { id: 3, phone: 'masked', permissions }, accessToken: 'a', refreshToken: 'b' })
  await useSession().login('139' + '0'.repeat(8), 'input')
  send.mockClear()
  return scope.run(createDesk)!
}
beforeEach(() => {
  scope = effectScope()
  setActivePinia(createPinia())
  vi.stubGlobal('uni', { request: send, switchTab, setStorageSync: vi.fn(), removeStorageSync: vi.fn() })
})
afterEach(() => { scope.stop(); vi.unstubAllGlobals(); vi.resetAllMocks() })

it('redirects guests and ordinary accounts without requesting tasks', async () => {
  await scope.run(createDesk)!.show()
  const desk = await start(['clean:task:manage'])
  await desk.show()
  expect(send).not.toHaveBeenCalled()
  expect(switchTab).toHaveBeenCalledTimes(2)
  expect(switchTab).toHaveBeenCalledWith({ url: '/pages/me/index' })
})

it('only requests the current user’s filtered page and rejects mismatched rows', async () => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  expect(send.mock.calls[0][0]).toMatchObject({ url: expect.stringContaining('/cleaner/task/my'),
    header: { Authorization: 'Bearer a' }, data: { status: 2, pageNum: 1, pageSize: 10 } })
  expect(desk.rows.value).toEqual([task])
  answer(result([{ ...task, cleanerId: 4 }]))
  await desk.load()
  expect(desk.rows.value).toEqual([])
  expect(desk.error.value).toBeTruthy()
})

it('discards late replies after changing filters or hiding', async () => {
  const desk = await start()
  let finish!: () => void
  send.mockImplementationOnce(({ success }) => {
    finish = () => success({ statusCode: 200, data: { code: 200, data: result([task]) } })
  })
  const pending = desk.show()
  answer(result([{ ...task, status: 3 }]))
  await desk.load(3, 1)
  finish()
  await pending
  expect(desk.rows.value[0].status).toBe(3)
  desk.hide()
  expect(desk.rows.value).toEqual([])
})

it('clears denied tasks, drops only cleaner access and returns to the guest tab', async () => {
  const desk = await start(['clean:task:my', 'other'])
  answer(result([task]))
  await desk.show()
  answer(null, 403)
  await desk.load()
  expect(desk.rows.value).toEqual([])
  expect(desk.session.user?.permissions).toEqual(['other'])
  expect(switchTab).toHaveBeenCalledTimes(1)
})
