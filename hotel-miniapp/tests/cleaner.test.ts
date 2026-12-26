import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { effectScope } from 'vue'
import { useSession } from '../src/stores/session'
import { maskedReason, validReason } from '../src/pkg-cleaner/tasks'
import { createDesk } from '../src/pkg-cleaner/desk'

const send = vi.fn()
const switchTab = vi.fn()
const task = { id: 9, version: 6, cleanerId: 3, status: 2, roomNum: '501', floor: 5 }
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

it('accepts once and reloads the in-progress list, then requires finish confirmation', async () => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  answer(null)
  answer(result([{ ...task, status: 3 }]))
  await Promise.all([desk.act(9, 'accept'), desk.act(9, 'accept')])
  expect(desk.status.value).toBe(3)
  expect(send.mock.calls[1][0].data).toEqual({ version: 6 })
  expect(send.mock.calls[1][0].url).toContain('/cleaner/task/accept/9')
  await desk.act(9, 'finish')
  expect(send).toHaveBeenCalledTimes(3)
  desk.confirming.value = 9
  answer(null)
  answer(result([]))
  await desk.act(9, 'finish')
  expect(send.mock.calls[3][0].data).toEqual({ version: 6 })
  expect(send.mock.calls[3][0].url).toContain('/cleaner/task/finish/9')
  expect(desk.rows.value).toEqual([])
  expect(desk.status.value).toBe(2)
})

it.each([404, 409, 0])('rechecks the list after a failed write (%i), without replay', async code => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  if (code) answer(null, code)
  else send.mockImplementationOnce(({ fail }) => fail())
  answer(result([]))
  await desk.act(9, 'accept')
  expect(send.mock.calls.map(([r]) => r.method)).toEqual(['GET', 'POST', 'GET'])
  expect(desk.notice.value).toBeTruthy()
  expect(desk.rows.value).toEqual([])
})

it('validates trimmed reasons at the API boundary', () => {
  expect(validReason('  ')).toBe(false)
  expect(validReason('  水  ')).toBe(true)
  expect(validReason('灯'.repeat(255))).toBe(true)
  expect(validReason('灯'.repeat(256))).toBe(false)
})

it('reports only a selected in-progress task and drops the draft after a reassignment', async () => {
  const desk = await start()
  desk.status.value = 3
  answer(result([{ ...task, status: 3 }]))
  await desk.show()
  desk.report(9)
  desk.reason.value = '  '
  await desk.act(9, 'error')
  expect(send).toHaveBeenCalledTimes(1)
  desk.reason.value = '  门锁异常  '
  answer(null)
  answer(result([{ ...task, status: 5 }]))
  await desk.act(9, 'error')
  expect(send.mock.calls[1][0]).toMatchObject({
    url: expect.stringContaining('/cleaner/task/error'), method: 'POST', data: { taskId: 9, version: 6, errorDesc: '门锁异常' }
  })
  expect(desk.status.value).toBe(5)
  expect(desk.reason.value).toBe('')
  answer(result([]))
  await desk.load()
  await desk.act(9, 'finish')
  expect(desk.rows.value).toEqual([])
  expect(send).toHaveBeenCalledTimes(4)
})

it('requests independent history pages and recovers from a removed last page', async () => {
  const desk = await start()
  desk.status.value = 4
  answer(result([{ ...task, status: 4 }], 11))
  await desk.show()
  answer(result([], 10))
  answer(result([{ ...task, status: 4 }], 10))
  await desk.load(4, 2)
  expect(send.mock.calls[1][0].data).toEqual({ status: 4, pageNum: 2, pageSize: 10 })
  expect(desk.page.value).toBe(1)
  expect(desk.rows.value[0].status).toBe(4)
})

it('drops task data and draft on a foreground refresh with revoked permissions', async () => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  desk.reason.value = 'draft'
  answer({ user: { id: 3, phone: 'masked', permissions: [] }, accessToken: 'c', refreshToken: 'd' })
  await desk.session.restore()
  expect(desk.rows.value).toEqual([])
  expect(desk.reason.value).toBe('')
  expect(switchTab).toHaveBeenCalledTimes(1)
  expect(desk.session.notice).toContain('没有保洁权限')
  answer({ userId: 3, permissions: ['clean:task:my'] })
  await desk.session.refreshPermissions()
  expect(desk.session.canClean).toBe(true)
  expect(desk.session.notice).toBe('')
})

it('masks phone and ID numbers in an earlier report without hiding the room number', () => {
  expect(maskedReason('501 房 ' + '1'.repeat(11) + ' ' + '2'.repeat(17) + 'X')).toBe('501 房 *** ***')
})

it('evicts the workbench when permission is denied during a write', async () => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  answer(null, 403)
  await desk.act(task.id, 'accept')
  expect(desk.session.canClean).toBe(false)
  expect(desk.rows.value).toEqual([])
  expect(switchTab).toHaveBeenCalledTimes(1)
  expect(send).toHaveBeenCalledTimes(2)
})

it('does not let a late write update a hidden page or trigger another request', async () => {
  const desk = await start()
  answer(result([task]))
  await desk.show()
  let complete!: () => void
  send.mockImplementationOnce(({ success }) => {
    complete = () => success({ statusCode: 200, data: { code: 200 } })
  })
  const pending = desk.act(task.id, 'accept')
  desk.hide()
  complete()
  await pending
  expect(desk.notice.value).toBe('')
  expect(desk.rows.value).toEqual([])
  expect(send).toHaveBeenCalledTimes(2)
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

it('rechecks employment without replacing guest identity and fails closed offline', async () => {
  await start([])
  const session = useSession()
  answer({ userId: 3, permissions: ['clean:task:my'] })
  expect(await session.refreshPermissions()).toBe(true)
  send.mockImplementationOnce(({ fail }) => fail())
  await session.refreshPermissions()
  expect(session.canClean).toBe(false)
  expect(session.workError).toBe(true)
  expect(session.user?.id).toBe(3)
  answer({ userId: 3, permissions: [] })
  await session.refreshPermissions()
  expect(session.workError).toBe(false)
  expect(session.canClean).toBe(false)
})

it('discards a late grant after a task permission denial', async () => {
  await start()
  let finish!: () => void
  send.mockImplementationOnce(({ success }) => {
    finish = () => success({ statusCode: 200, data: { code: 200, data: { userId: 3, permissions: ['clean:task:my'] } } })
  })
  const session = useSession()
  const pending = session.refreshPermissions()
  session.denyCleaner()
  finish()
  await pending
  expect(session.canClean).toBe(false)
  expect(session.verifying).toBe(false)
})

it('never displays a task missing its write version', async () => {
  const desk = await start()
  answer(result([{ ...task, version: undefined }]))
  await desk.show()
  expect(desk.rows.value).toEqual([])
  expect(desk.error.value).toBeTruthy()
})
