import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ThinkingRecordDialog from './ThinkingRecordDialog.vue'
import { invalidateAuthSession } from '../../utils/authSession'
const api = vi.hoisted(() => ({ get: vi.fn(), append: vi.fn(), refresh: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('../../utils/thinkingQueries', () => ({ refreshThinking: api.refresh }))
vi.mock('../../composables/useDialogNavigationGuard', () => ({ useDialogNavigationGuard: vi.fn() }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
const issue = { id: 7, title: '年度方向', contentVersion: 3, latestPreview: '既有想法', recordCount: 4 }
function render() {
 const client = new QueryClient(); clients.push(client)
 const wrapper = mount(ThinkingRecordDialog, { props: { modelValue: true, issueId: 7 }, global: {
 plugins: [[VueQueryPlugin, { queryClient: client }]], stubs: {
 AppDialog: { template: '<section><slot /><slot name="footer" :request-close="() => {}" /></section>' },
 FieldCounter: true, 'el-skeleton': true,
 'el-input': { props: ['modelValue', 'disabled'], emits: ['update:modelValue'], template: '<textarea :value="modelValue" :disabled="disabled" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
 'el-button': { props: ['disabled'], template: '<button :disabled="disabled"><slot /></button>' },
 'el-alert': { props: ['title'], template: '<section>{{ title }}<slot /></section>' },
 } } }); wrappers.push(wrapper); return wrapper
}
beforeEach(() => { api.get.mockResolvedValue(issue); api.refresh.mockResolvedValue(undefined) })
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })
describe('輕量紀錄保存', () => {
 it('換議題後舊追加不關閉新草稿，也不解除新請求的忙碌狀態', async () => {
   let resolveOld!: (value: unknown) => void, resolveNew!: (value: unknown) => void
   api.append.mockReturnValueOnce(new Promise(done => { resolveOld = done }))
     .mockReturnValueOnce(new Promise(done => { resolveNew = done }))
   const wrapper = render(); await flushPromises()
   await wrapper.get('textarea').setValue('原議題紀錄')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click')
   const next = { ...issue, id: 8, title: '另一張議題' }
   api.get.mockResolvedValueOnce(next)
   await wrapper.setProps({ issueId: 8 }); await flushPromises()
   await wrapper.get('textarea').setValue('新議題紀錄')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click')
   resolveOld({ issue }); await flushPromises()
   expect(wrapper.emitted('saved')).toBeUndefined()
   expect(wrapper.get('textarea').attributes('disabled')).toBeDefined()
   expect(wrapper.get('textarea').element.value).toBe('新議題紀錄')
   resolveNew({ issue: next }); await flushPromises()
   expect(wrapper.emitted('saved')).toEqual([[next]])
   expect(api.refresh).toHaveBeenCalledExactlyOnceWith(expect.anything(), 8, next, expect.any(Function))
 })

 it('寫入完成前 session 已切換時，不發布舊議題或刷新快取', async () => {
   let resolve!: (value: unknown) => void
   api.append.mockReturnValueOnce(new Promise(done => { resolve = done }))
   const wrapper = render(); await flushPromises()
   await wrapper.get('textarea').setValue('前一個 session 的文字')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click')
   invalidateAuthSession()
   resolve({ issue }); await flushPromises()
   expect(wrapper.emitted('saved')).toBeUndefined()
   expect(api.refresh).not.toHaveBeenCalled()
 })
 it('不確定結果重試同一請求，避免重複追加與計數', async () => {
   api.append.mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValueOnce({ issue: { ...issue, recordCount: 5 } })
   const wrapper = render(); await flushPromises()
   await wrapper.get('textarea').setValue('原樣保留\n😀')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click')
   await flushPromises()
   expect(wrapper.emitted('saved')).toBeUndefined()
   expect(wrapper.get('textarea').attributes('disabled')).toBeDefined()
   await wrapper.findAll('button').find(b => b.text() === '重試原儲存')!.trigger('click')
   await flushPromises()
   expect(api.append).toHaveBeenCalledTimes(2)
   expect(api.append.mock.calls[1]).toEqual(api.append.mock.calls[0])
   expect(api.append.mock.calls[0]![1]).toMatchObject({ text: '原樣保留\n😀', expectedContentVersion: 3 })
   expect(wrapper.emitted('saved')).toHaveLength(1)
   expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
 })
 it('版本衝突保留文字，核對最新版本後才能再送出', async () => {
   api.append.mockRejectedValueOnce({ isAxiosError: true, response: { status: 409, data: { message: '資料已有更新' } } })
   const wrapper = render(); await flushPromises()
   await wrapper.get('textarea').setValue('保留草稿')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click'); await flushPromises()
   expect(wrapper.get('textarea').element.value).toBe('保留草稿')
   expect(wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.attributes('disabled')).toBeDefined()
   api.get.mockResolvedValueOnce({ ...issue, contentVersion: 4 })
   await wrapper.findAll('button').find(b => b.text() === '重新核對議題')!.trigger('click'); await flushPromises()
   api.append.mockResolvedValueOnce({ issue })
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click'); await flushPromises()
   expect(api.append.mock.calls[1]![1]).toMatchObject({ text: '保留草稿', expectedContentVersion: 4 })
   expect(api.append.mock.calls[1]![1].requestId).not.toBe(api.append.mock.calls[0]![1].requestId)
 })
 it('寫入成功後背景刷新失敗仍回報成功，不要求再新增一次', async () => {
   api.append.mockResolvedValueOnce({ issue }); api.refresh.mockRejectedValueOnce(new Error('刷新離線'))
   const wrapper = render(); await flushPromises()
   await wrapper.get('textarea').setValue('確定成功')
   await wrapper.findAll('button').find(b => b.text() === '儲存紀錄')!.trigger('click'); await flushPromises()
   expect(wrapper.emitted('saved')).toHaveLength(1)
   expect(api.append).toHaveBeenCalledTimes(1)
 })
})
