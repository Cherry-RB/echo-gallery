import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ThinkingEditDialog from './ThinkingEditDialog.vue'
import type { ThinkingEditMode } from '../../types/thinking'
import { invalidateAuthSession } from '../../utils/authSession'

const api = vi.hoisted(() => ({ domains: vi.fn(), create: vi.fn(), get: vi.fn(), content: vi.fn(), materials: vi.fn(),
  editContent: vi.fn(), saveMaterial: vi.fn(), refresh: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('../../utils/thinkingQueries', () => ({ refreshThinking: api.refresh }))
vi.mock('../../composables/useDialogNavigationGuard', () => ({ useDialogNavigationGuard: vi.fn() }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
function render(mode: ThinkingEditMode = 'create') {
  const cache = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } }); clients.push(cache)
  const wrapper = mount(ThinkingEditDialog, { props: { modelValue: true, mode, initialDomainId: 12, issueId: mode === 'create' ? undefined : 7 }, global: {
    plugins: [[VueQueryPlugin, { queryClient: cache }]], stubs: {
      AppDialog: { template: '<section><slot /><slot name="footer" :request-close="() => {}" /></section>' },
      FieldCounter: true, 'el-skeleton': true, 'el-form-item': { template: '<label><slot /></label>' },
      'el-form': { props: ['disabled'], template: '<form :data-disabled="disabled"><slot /></form>' },
      'el-input': { props: ['modelValue'], emits: ['update:modelValue'], template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
      'el-select': { props: ['modelValue'], emits: ['update:modelValue'], template: '<select :value="modelValue" @change="$emit(\'update:modelValue\', $event.target.value ? Number($event.target.value) : null)"><option value="">未分類</option><slot /></select>' },
      'el-option': { props: ['value', 'label'], template: '<option :value="value">{{ label }}</option>' },
      'el-button': { props: ['disabled'], template: '<button type="button" :disabled="disabled"><slot /></button>' },
      'el-alert': { props: ['title'], template: '<p>{{ title }}<slot /></p>' },
    },
  } }); wrappers.push(wrapper); return wrapper
}
beforeEach(() => {
  api.domains.mockResolvedValue([{ id: 12, name: '即將刪除的領域' }])
  api.get.mockResolvedValue({ id: 7, title: '議題', description: '', domain: null, recordCount: 0 })
  api.content.mockResolvedValue({ historyText: '舊本文', latestText: '原最新', contentVersion: 1 })
  api.materials.mockResolvedValue({ version: 1, items: [] })
})
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

describe('新增議題的確定失敗與未知結果', () => {
  it.each(['create', 'history', 'material'] as const)('%s 的舊回應不關閉重新開啟或已切換議題的表單', async mode => {
    let resolve!: (value: unknown) => void
    const write = mode === 'create' ? api.create : mode === 'history' ? api.editContent : api.saveMaterial
    write.mockReturnValueOnce(new Promise(done => { resolve = done }))
    const wrapper = render(mode); await flushPromises()
    const input = mode === 'material' ? wrapper.get('.material-fields input') : wrapper.findAll('input')[0]!
    await input.setValue(mode === 'material' ? 'https://example.com/old' : '舊草稿')
    await wrapper.findAll('button').find(b => b.text() === (mode === 'create' ? '建立議題' : '儲存修改'))!.trigger('click')
    if (mode === 'create') {
      await wrapper.setProps({ modelValue: false }); await wrapper.setProps({ modelValue: true })
    } else await wrapper.setProps({ issueId: 8 })
    await flushPromises()
    const nextInput = mode === 'material' ? wrapper.get('.material-fields input') : wrapper.findAll('input')[0]!
    await nextInput.setValue(mode === 'material' ? 'https://example.com/new' : '新草稿')
    resolve(mode === 'create' ? { id: 7 } : mode === 'history'
      ? { historyText: '舊草稿', latestText: null, contentVersion: 2, rowVersion: 2 } : { version: 2, items: [] })
    await flushPromises()
    expect((nextInput.element as HTMLInputElement).value).toBe(mode === 'material' ? 'https://example.com/new' : '新草稿')
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    expect(wrapper.emitted('savedParts')).toBeUndefined()
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(api.refresh).not.toHaveBeenCalled()
  })

  it('保存期間 session 改變，不發布舊區段回應', async () => {
    let resolve!: (value: unknown) => void
    api.editContent.mockReturnValueOnce(new Promise(done => { resolve = done }))
    const wrapper = render('history'); await flushPromises()
    await wrapper.get('input').setValue('舊 session 草稿')
    await wrapper.findAll('button').find(b => b.text() === '儲存修改')!.trigger('click')
    invalidateAuthSession()
    resolve({ historyText: '舊 session 草稿', contentVersion: 2, rowVersion: 2 }); await flushPromises()
    expect(wrapper.emitted('savedParts')).toBeUndefined()
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
  })

  it('404 後的領域補讀晚到，不把舊錯誤帶入重新開啟的表單', async () => {
    let resolve!: (value: unknown) => void
    const wrapper = render(); await flushPromises()
    api.create.mockRejectedValueOnce({ isAxiosError: true, response: { status: 404 } })
    api.domains.mockReturnValueOnce(new Promise(done => { resolve = done }))
    await wrapper.findAll('input')[0]!.setValue('舊建立')
    await wrapper.findAll('button').find(b => b.text() === '建立議題')!.trigger('click'); await flushPromises()
    await wrapper.setProps({ modelValue: false }); await wrapper.setProps({ modelValue: true }); await flushPromises()
    resolve([]); await flushPromises()
    expect(wrapper.text()).not.toContain('所選領域已不存在')
    expect(wrapper.findAll('input')[0]!.element.value).toBe('')
    expect(wrapper.findAll('option').some(option => option.text() === '即將刪除的領域')).toBe(true)
  })

  it('正文保存成功後將實際回應交給詳情頁，不以額外讀取決定保存結果', async () => {
    const saved = { historyText: '新本文', latestText: '原最新', contentVersion: 2, rowVersion: 2 }
    api.editContent.mockResolvedValueOnce(saved)
    const wrapper = render('history'); await flushPromises()
    await wrapper.get('input').setValue('新本文')
    await wrapper.findAll('button').find(b => b.text() === '儲存修改')!.trigger('click'); await flushPromises()
    expect(api.editContent).toHaveBeenCalledWith(7, 'history', '新本文', 1)
    expect(wrapper.emitted('savedParts')).toEqual([[{ content: saved }]])
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
    expect(api.refresh).not.toHaveBeenCalled()
  })

  it('素材保存成功後保留回傳的集合與版本', async () => {
    const saved = { version: 2, items: [{ id: 8, url: 'https://example.com/new', createdAt: '', updatedAt: '' }] }
    api.saveMaterial.mockResolvedValueOnce(saved)
    const wrapper = render('material'); await flushPromises()
    await wrapper.get('.material-fields input').setValue('https://example.com/new')
    await wrapper.findAll('button').find(b => b.text() === '儲存修改')!.trigger('click'); await flushPromises()
    expect(wrapper.emitted('savedParts')).toEqual([[{ materials: saved }]])
    expect(api.saveMaterial).toHaveBeenCalledTimes(1)
    expect(api.refresh).not.toHaveBeenCalled()
  })
  it('領域遭刪除的 404 保留草稿並允許清除分類後儲存', async () => {
    api.create.mockRejectedValueOnce({ isAxiosError: true, response: { status: 404 } }).mockResolvedValueOnce({ id: 7 })
    const wrapper = render(); await flushPromises()
    await wrapper.findAll('input')[0]!.setValue('保留標題')
    await wrapper.findAll('input')[1]!.setValue('保留說明')
    api.domains.mockResolvedValue([])
    await wrapper.findAll('button').find(b => b.text() === '建立議題')!.trigger('click'); await flushPromises()
    expect(wrapper.text()).toContain('所選領域已不存在')
    expect(wrapper.get('form').attributes('data-disabled')).toBe('false')
    expect(wrapper.findAll('input')[0]!.element.value).toBe('保留標題')
    expect(wrapper.findAll('input')[1]!.element.value).toBe('保留說明')
    await wrapper.get('select').setValue('')
    await wrapper.findAll('button').find(b => b.text() === '建立議題')!.trigger('click'); await flushPromises()
    expect(api.create.mock.calls[1]![0]).toMatchObject({ title: '保留標題', description: '保留說明', domainId: null })
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })

  it('連線中斷時仍鎖住原草稿並重送相同建立請求', async () => {
    api.create.mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValueOnce({ id: 7 })
    const wrapper = render(); await flushPromises()
    await wrapper.findAll('input')[0]!.setValue('只建立一次')
    await wrapper.findAll('button').find(b => b.text() === '建立議題')!.trigger('click'); await flushPromises()
    expect(wrapper.get('form').attributes('data-disabled')).toBe('true')
    await wrapper.findAll('button').find(b => b.text() === '重試原建立請求')!.trigger('click'); await flushPromises()
    expect(api.create.mock.calls[1]![0]).toEqual(api.create.mock.calls[0]![0])
  })
})
