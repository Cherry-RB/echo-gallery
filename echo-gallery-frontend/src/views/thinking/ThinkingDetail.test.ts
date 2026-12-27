import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ThinkingDetail from './ThinkingDetail.vue'
import type { ThinkingContent, ThinkingIssue, ThinkingMaterials } from '../../types/thinking'
import { invalidateAuthSession } from '../../utils/authSession'
import { thinkingListState } from '../../utils/thinkingListState'

const api = vi.hoisted(() => ({ get: vi.fn(), domains: vi.fn(), content: vi.fn(), materials: vi.fn(), works: vi.fn(),
  editContent: vi.fn(), saveMaterial: vi.fn(), deleteMaterial: vi.fn(), confirm: vi.fn(),
  sources: vi.fn(), removeSource: vi.fn(), error: vi.fn(), delete: vi.fn(), info: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('../../utils/api/workApi', () => ({ workApi: { sources: api.sources, removeSource: api.removeSource } }))
vi.mock('element-plus', async original => ({ ...await original<typeof import('element-plus')>(),
  ElMessageBox: { confirm: api.confirm }, ElMessage: { error: api.error } }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
const issue: ThinkingIssue = { id: 7, title: '議題', description: '', currentFocus: '', nextStep: '', conclusion: '',
  status: 'THINKING', domain: null, latestPreview: '原最新', latestText: '原最新', latestCreatedAt: '2026-12-24T00:00:00Z',
  latestEditedAt: null, hasHistory: true, recordCount: 1, infoVersion: 1, contentVersion: 1, counterVersion: 1,
  materialsVersion: 1, rowVersion: 1, createdAt: '2026-12-24T00:00:00Z', updatedAt: '2026-12-24T00:00:00Z' }
const content: ThinkingContent = { historyText: '舊本文', latestText: '原最新', latestCreatedAt: issue.latestCreatedAt,
  latestEditedAt: null, contentVersion: 1, rowVersion: 1 }
const material = { id: 8, url: 'https://example.com/old', createdAt: issue.createdAt, updatedAt: issue.updatedAt }

async function render() {
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/thinking/:id', component: { template: '<div />' } },
    { path: '/thinking', component: { template: '<div />' } },
    { path: '/works/:id', component: { template: '<div />' } },
  ] })
  await router.push('/thinking/7')
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }); clients.push(client)
  const wrapper = mount(ThinkingDetail, { global: { plugins: [router, [VueQueryPlugin, { queryClient: client }]], stubs: {
    AppDialog: { props: ['modelValue'], template: '<section v-if="modelValue" class="dialog"><slot /><footer><slot name="footer" :request-close="() => {}" /></footer></section>' },
    SidePanel: { template: '<section><slot /></section>' }, ThinkingRecordDialog: true, FieldCounter: true,
    'el-form': { template: '<form><slot /></form>' }, 'el-form-item': { template: '<label><slot /></label>' },
    'el-input': { props: ['modelValue', 'type', 'disabled'], emits: ['update:modelValue'],
      template: '<textarea v-if="type === \'textarea\'" :value="modelValue" :disabled="disabled" @input="$emit(\'update:modelValue\', $event.target.value)" /><input v-else :value="modelValue" :disabled="disabled" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
    'el-button': { props: ['disabled'], template: '<button type="button" :disabled="disabled"><slot /></button>' },
    'el-alert': { props: ['title'], template: '<section>{{ title }}<slot /></section>' },
    'el-select': { name: 'TestSelect', props: ['modelValue', 'disabled'], emits: ['change'], template: '<div><slot /></div>' },
    'el-option': true,
    'el-dropdown': { name: 'TestDropdown', props: ['disabled'], emits: ['command'],
      template: '<div><button v-if="$attrs.class === \'thinking-material-menu\'" @click="$emit(\'command\', \'remove\')">移除</button><button v-else-if="$attrs.class === \'thinking-work-menu\'" @click="$emit(\'command\', \'unlink\')">解除關聯</button><button v-else-if="!$attrs.class" class="delete-issue" @click="$emit(\'command\', \'delete\')">刪除議題</button><slot /></div>' },
    'el-dropdown-menu': true, 'el-dropdown-item': true,
    'el-skeleton': true, 'el-result': true,
  } } }); wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.find('.thinking-reading').exists()).toBe(true))
  return { wrapper, client, router }
}
beforeEach(() => {
  api.get.mockResolvedValue(issue); api.domains.mockResolvedValue([]); api.content.mockResolvedValue(content)
  api.materials.mockResolvedValue({ version: 1, items: [material] }); api.works.mockResolvedValue([])
  api.confirm.mockResolvedValue(true)
})

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: Error) => void
  const promise = new Promise<T>((done, fail) => { resolve = done; reject = fail })
  return { promise, resolve, reject }
}

function statusSelect(wrapper: ReturnType<typeof mount>) {
  return wrapper.findAllComponents({ name: 'TestDropdown' }).find(menu => menu.classes('thinking-status-menu'))!
}

describe('議題閱讀與收合', () => {
  it('從詳情改名時不讀取額外領域選項，僅送出標題與版本', async () => {
    const { wrapper, client } = await render()
    const state = thinkingListState(client)
    state.returning = { path: '/thinking?page=2', scrollTop: 450, keywordDraft: '', updated: false }
    api.domains.mockClear()
    await wrapper.get('[aria-label="編輯議題標題"]').trigger('click'); await flushPromises()
    expect(wrapper.find('.dialog [aria-label="議題領域"]').exists()).toBe(false)
    expect(api.domains).not.toHaveBeenCalled()
    await wrapper.get('.dialog input').setValue('新的議題標題')
    expect(state.returning.updated).toBe(false)
    api.info.mockResolvedValue({ ...issue, title: '新的議題標題', infoVersion: 2, rowVersion: 2 })
    await wrapper.get('.dialog footer button:last-child').trigger('click'); await flushPromises()
    expect(api.info).toHaveBeenCalledExactlyOnceWith(7, { title: '新的議題標題', expectedInfoVersion: 1 })
    expect(state.returning.updated).toBe(true)
  })

  it('歷史收合時仍可直接開啟編輯，收合狀態維持不變', async () => {
    const { wrapper } = await render()
    const toggle = wrapper.get('.thinking-history-toggle')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    expect(api.content).not.toHaveBeenCalled()
    await wrapper.get('[aria-label="編輯更多內容"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('.dialog textarea').element).toHaveProperty('value', '舊本文')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    expect(api.content).toHaveBeenCalledExactlyOnceWith(7)
  })

  it('更多內容展開後直接編輯，閱讀狀態不連帶收合', async () => {
    const { wrapper } = await render()
    const toggle = wrapper.get('.thinking-history-toggle')
    await toggle.trigger('click'); await flushPromises()
    expect(toggle.attributes('aria-expanded')).toBe('true')
    await wrapper.get('[aria-label="編輯更多內容"]').trigger('click'); await flushPromises()
    expect(wrapper.get('.dialog textarea').element).toHaveProperty('value', '舊本文')
    expect(toggle.attributes('aria-expanded')).toBe('true')
  })

  it('空議題保留所有欄位，兩個當前內容欄位以同一版本一次儲存', async () => {
    api.get.mockResolvedValue({ ...issue, latestCreatedAt: null, latestText: null, latestPreview: '', hasHistory: false })
    const { wrapper } = await render()
    expect(wrapper.get('.thinking-current').text()).toContain('尚未整理')
    expect(wrapper.get('.thinking-current').text()).toContain('尚未設定')
    expect(wrapper.get('.thinking-latest-section').text()).toContain('尚無紀錄')
    expect(wrapper.get('.thinking-background').text()).toContain('尚未補充')
    expect(wrapper.get('.thinking-conclusion').text()).toContain('尚未補充')
    expect(wrapper.find('.thinking-current .thinking-copy').exists()).toBe(false)
    expect(wrapper.find('.thinking-latest-section .thinking-copy').exists()).toBe(false)
    expect(wrapper.find('.thinking-background .thinking-copy').exists()).toBe(false)
    expect(api.content).not.toHaveBeenCalled()
    await wrapper.get('[aria-label="編輯目前的想法與下一步"]').trigger('click'); await flushPromises()
    await wrapper.get('.dialog textarea[aria-label="目前的想法"]').setValue('散步讓我放鬆')
    await wrapper.get('.dialog textarea[aria-label="下一步"]').setValue('出門走十分鐘')
    expect(api.info).not.toHaveBeenCalled()
    api.info.mockResolvedValue({ ...issue, currentFocus: '散步讓我放鬆', nextStep: '出門走十分鐘', infoVersion: 2, rowVersion: 2 })
    await wrapper.get('.dialog footer button:last-child').trigger('click'); await flushPromises()
    expect(api.info).toHaveBeenCalledExactlyOnceWith(7, {
      currentFocus: '散步讓我放鬆', nextStep: '出門走十分鐘', expectedInfoVersion: 1,
    })
  })

  it('結論直接呈現，更多內容按需讀取並在切換議題後重新收合', async () => {
    api.get.mockResolvedValue({ ...issue, conclusion: '先從散步與短跑交替開始。' })
    const { wrapper, router } = await render()
    const history = wrapper.get('.thinking-history-toggle')
    expect(history.attributes('aria-expanded')).toBe('false')
    expect(api.content).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('舊本文')
    expect(wrapper.get('.thinking-conclusion').text()).toContain('先從散步與短跑交替開始。')

    await history.trigger('click'); await flushPromises()
    expect(history.attributes('aria-expanded')).toBe('true')
    expect(wrapper.get('.thinking-history').text()).toContain('舊本文')
    expect(api.content).toHaveBeenCalledExactlyOnceWith(7)

    api.get.mockResolvedValue({ ...issue, id: 8, conclusion: '另一張議題的結論' })
    await router.push('/thinking/8'); await flushPromises()
    expect(wrapper.get('.thinking-history-toggle').attributes('aria-expanded')).toBe('false')
    expect(wrapper.get('.thinking-conclusion').text()).toContain('另一張議題的結論')
    expect(api.content).toHaveBeenCalledTimes(1)
    expect(api.editContent).not.toHaveBeenCalled()
  })

  it('歷史讀取失敗仍保留最新紀錄，重試只讀取歷史', async () => {
    api.content.mockRejectedValueOnce(new Error('歷史讀取離線'))
    const { wrapper } = await render()
    await wrapper.get('.thinking-history-toggle').trigger('click'); await flushPromises()
    expect(wrapper.text()).toContain('更多內容載入失敗')
    expect(wrapper.text()).toContain('原最新')
    const history = wrapper.get('.thinking-history')
    await history.findAll('button').find(button => button.text() === '重試')!.trigger('click')
    await flushPromises()
    expect(history.text()).toContain('舊本文')
    expect(api.content).toHaveBeenCalledTimes(2)
    expect(api.editContent).not.toHaveBeenCalled()
  })
})

describe('切換議題時的非同步操作歸屬', () => {
  beforeEach(() => {
    api.get.mockImplementation(async (id: number) => ({ ...issue, id, title: '議題 ' + id }))
    api.materials.mockImplementation(async (id: number) => ({
      version: id === 7 ? 1 : 6, items: [{ ...material, id: id * 100, url: 'https://example.com/' + id }],
    }))
    api.works.mockResolvedValue([{ workId: 50, title: '同時引用兩張議題的作品', archived: false }])
    api.sources.mockResolvedValue({ version: 3, items: [{ id: 70, issueId: 7 }, { id: 80, issueId: 8 }] })
    api.removeSource.mockResolvedValue({ version: 4, items: [{ id: 80, issueId: 8 }] })
  })

  it('前一張議題的狀態回應，不會解除新議題狀態請求的忙碌狀態', async () => {
    const oldWrite = deferred<ThinkingIssue>(), newWrite = deferred<ThinkingIssue>()
    api.info.mockReturnValueOnce(oldWrite.promise).mockReturnValueOnce(newWrite.promise)
    const { wrapper, router } = await render()
    statusSelect(wrapper).vm.$emit('command', 'TRYING')
    await vi.waitFor(() => expect(api.info).toHaveBeenCalledWith(7, { status: 'TRYING', expectedInfoVersion: 1 }))
    await router.push('/thinking/8'); await flushPromises()
    statusSelect(wrapper).vm.$emit('command', 'PAUSED')
    await vi.waitFor(() => expect(api.info).toHaveBeenCalledWith(8, { status: 'PAUSED', expectedInfoVersion: 1 }))
    oldWrite.resolve({ ...issue, status: 'TRYING', infoVersion: 2, rowVersion: 2 }); await flushPromises()
    expect(statusSelect(wrapper).props('disabled')).toBe(true)
    newWrite.resolve({ ...issue, id: 8, status: 'PAUSED', infoVersion: 2, rowVersion: 2 }); await flushPromises()
    expect(statusSelect(wrapper).props('disabled')).toBe(false)
    expect(wrapper.get('[aria-label="變更議題狀態"]').text()).toBe('暫放')
  })

  it('狀態回應晚於本文保存且補讀失敗時，兩份已保存結果都顯示', async () => {
    const statusWrite = deferred<ThinkingIssue>()
    const status = { ...issue, status: 'TRYING' as const, infoVersion: 2, rowVersion: 2 }
    api.info.mockReturnValueOnce(statusWrite.promise)
    const { wrapper, client } = await render()
    statusSelect(wrapper).vm.$emit('command', 'TRYING')
    await vi.waitFor(() => expect(api.info).toHaveBeenCalledTimes(1))
    api.get.mockResolvedValueOnce(status)
    const history = wrapper.get('.thinking-history')
    await history.get('.thinking-history-toggle').trigger('click'); await flushPromises()
    await history.findAll('button').find(button => button.text() === '編輯')!.trigger('click'); await flushPromises()
    api.editContent.mockImplementationOnce(async () => {
      api.get.mockRejectedValueOnce(new Error('補讀離線'))
      return { ...content, historyText: '兩份結果都必須保留', contentVersion: 2, rowVersion: 3 }
    })
    await wrapper.get('.dialog textarea').setValue('兩份結果都必須保留')
    await wrapper.get('.dialog footer button:last-child').trigger('click'); await flushPromises()
    expect(wrapper.find('.thinking-refresh-error').exists()).toBe(true)
    statusWrite.resolve(status); await flushPromises()
    expect(client.getQueryData(['thinking', 'issue', 7])).toMatchObject({ status: 'TRYING', infoVersion: 2, contentVersion: 2, rowVersion: 3 })
    expect(history.text()).toContain('兩份結果都必須保留')
    expect(wrapper.get('[aria-label="變更議題狀態"]').text()).toBe('嘗試中')
  })

  it('刪除確認期間切頁，只刪原議題且不離開新頁面', async () => {
    const confirmation = deferred<boolean>()
    api.confirm.mockReturnValueOnce(confirmation.promise)
    api.delete.mockResolvedValueOnce(undefined)
    const { wrapper, router } = await render()
    await wrapper.get('.delete-issue').trigger('click')
    await router.push('/thinking/8'); await flushPromises()
    confirmation.resolve(true); await flushPromises()
    expect(api.delete).toHaveBeenCalledExactlyOnceWith(7, 1)
    expect(router.currentRoute.value.path).toBe('/thinking/8')
  })

  it('刪除請求完成前已離開詳情，不再強制導回列表', async () => {
    const deleting = deferred<void>()
    api.delete.mockReturnValueOnce(deleting.promise)
    const { wrapper, router } = await render()
    await wrapper.get('.delete-issue').trigger('click')
    await vi.waitFor(() => expect(api.delete).toHaveBeenCalledWith(7, 1))
    await router.push('/works/50'); await flushPromises()
    deleting.resolve(); await flushPromises()
    expect(router.currentRoute.value.path).toBe('/works/50')
  })

  it.each(['confirmation', 'request'] as const)('刪除的 %s 階段 session 改變，不發出後續請求或導頁', async stage => {
    const confirmation = deferred<boolean>(), deleting = deferred<void>()
    api.confirm.mockReturnValueOnce(confirmation.promise)
    api.delete.mockReturnValueOnce(deleting.promise)
    const { wrapper, client, router } = await render()
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    await wrapper.get('.delete-issue').trigger('click')
    if (stage === 'request') {
      confirmation.resolve(true)
      await vi.waitFor(() => expect(api.delete).toHaveBeenCalledWith(7, 1))
    }
    invalidateAuthSession()
    confirmation.resolve(true); deleting.resolve(); await flushPromises()
    expect(api.delete).toHaveBeenCalledTimes(stage === 'request' ? 1 : 0)
    expect(invalidate).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/thinking/7')
  })

  it('刪除失敗晚於切頁時，不在新議題顯示舊錯誤', async () => {
    const deleting = deferred<void>()
    api.delete.mockReturnValueOnce(deleting.promise)
    const { wrapper, router } = await render()
    await wrapper.get('.delete-issue').trigger('click')
    await vi.waitFor(() => expect(api.delete).toHaveBeenCalledWith(7, 1))
    await router.push('/thinking/8'); await flushPromises()
    deleting.reject(new Error('刪除失敗')); await flushPromises()
    expect(api.error).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/thinking/8')
  })

  it('同頁刪除成功後回列表，連點不會重複送出', async () => {
    const deleting = deferred<void>()
    api.delete.mockReturnValue(deleting.promise)
    const { wrapper, router } = await render()
    await wrapper.get('.delete-issue').trigger('click')
    await wrapper.get('.delete-issue').trigger('click')
    await flushPromises()
    expect(api.delete).toHaveBeenCalledExactlyOnceWith(7, 1)
    deleting.resolve(); await flushPromises()
    expect(router.currentRoute.value.path).toBe('/thinking')
  })

  it('刪除成功不再讀取原議題、內文、素材與作品關聯，其他議題快取仍保留', async () => {
    const { wrapper, client, router } = await render()
    // 讓更多內容也有活躍查詢，覆蓋刪除後所有可能回傳 404 的讀取。
    await wrapper.findAll('button').find(button => button.text().includes('更多內容'))!.trigger('click')
    await flushPromises()
    const calls = [api.get, api.content, api.materials, api.works].map(fn => fn.mock.calls.length)
    client.setQueryData(['thinking', 'issue', 8], { ...issue, id: 8 })
    api.delete.mockImplementationOnce(async () => {
      for (const fn of [api.get, api.content, api.materials, api.works]) fn.mockRejectedValue(new Error('找不到資料'))
    })
    await wrapper.get('.delete-issue').trigger('click'); await flushPromises()
    expect(router.currentRoute.value.path).toBe('/thinking')
    expect([api.get, api.content, api.materials, api.works].map(fn => fn.mock.calls.length)).toEqual(calls)
    for (const type of ['issue', 'content', 'materials', 'works']) expect(client.getQueryData(['thinking', type, 7])).toBeUndefined()
    expect(client.getQueryData(['thinking', 'issue', 8])).toMatchObject({ id: 8 })
    expect(api.error).not.toHaveBeenCalled()
  })

  it('等待作品來源時切頁，只解除原議題的關聯並刷新原議題快取', async () => {
    const reading = deferred<{ version: number; items: { id: number; issueId: number }[] }>()
    api.sources.mockReturnValueOnce(reading.promise)
    const { wrapper, client, router } = await render()
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    await wrapper.findAll('button').find(button => button.text() === '解除關聯')!.trigger('click')
    await vi.waitFor(() => expect(api.sources).toHaveBeenCalledWith(50))
    await router.push('/thinking/8'); await flushPromises()
    reading.resolve({ version: 3, items: [{ id: 70, issueId: 7 }, { id: 80, issueId: 8 }] })
    await flushPromises()
    expect(api.removeSource).toHaveBeenCalledExactlyOnceWith(50, 70, 3)
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ['thinking', 'works', 7] })
    expect(invalidate).not.toHaveBeenCalledWith({ queryKey: ['thinking', 'works', 8] })
  })

  it('素材刪除回應晚於切頁時，原議題仍更新，新議題的素材與提示不變', async () => {
    const deleting = deferred<ThinkingMaterials>()
    api.deleteMaterial.mockReturnValueOnce(deleting.promise)
    const { wrapper, client, router } = await render()
    await wrapper.findAll('button').find(button => button.text() === '移除')!.trigger('click')
    await vi.waitFor(() => expect(api.deleteMaterial).toHaveBeenCalledWith(7, 700, 1))
    await router.push('/thinking/8'); await flushPromises()
    const otherMaterials = client.getQueryData(['thinking', 'materials', 8])
    api.get.mockImplementation(async (id: number) => {
      if (id === 7) throw new Error('原議題背景讀取離線')
      return { ...issue, id, title: '議題 ' + id }
    })
    deleting.resolve({ version: 7, items: [] }); await flushPromises()
    expect(client.getQueryData(['thinking', 'materials', 7])).toEqual({ version: 7, items: [] })
    expect(client.getQueryData(['thinking', 'materials', 8])).toEqual(otherMaterials)
    expect(wrapper.find('a[href="https://example.com/8"]').exists()).toBe(true)
    expect(wrapper.find('.thinking-refresh-error').exists()).toBe(false)
    expect(api.error).not.toHaveBeenCalled()
  })

  it.each(['material', 'work'] as const)('%s 在確認框開啟期間切頁，操作仍對應原議題', async action => {
    const confirmation = deferred<boolean>()
    api.confirm.mockReturnValueOnce(confirmation.promise)
    api.deleteMaterial.mockResolvedValueOnce({ version: 2, items: [] })
    const { wrapper, router } = await render()
    await wrapper.findAll('button').find(button => button.text() === (action === 'material' ? '移除' : '解除關聯'))!.trigger('click')
    await router.push('/thinking/8'); await flushPromises()
    confirmation.resolve(true); await flushPromises()
    if (action === 'material') expect(api.deleteMaterial).toHaveBeenCalledExactlyOnceWith(7, 700, 1)
    else expect(api.removeSource).toHaveBeenCalledExactlyOnceWith(50, 70, 3)
  })

  it.each(['material', 'work'] as const)('%s 在確認框開啟期間 session 改變，不再送出請求', async action => {
    const confirmation = deferred<boolean>()
    api.confirm.mockReturnValueOnce(confirmation.promise)
    const { wrapper } = await render()
    await wrapper.findAll('button').find(button => button.text() === (action === 'material' ? '移除' : '解除關聯'))!.trigger('click')
    invalidateAuthSession()
    confirmation.resolve(true); await flushPromises()
    expect(api.deleteMaterial).not.toHaveBeenCalled()
    expect(api.sources).not.toHaveBeenCalled()
    expect(api.removeSource).not.toHaveBeenCalled()
  })

  it('原議題的晚到回應不會中斷新議題正在進行的刷新提示', async () => {
    const deleting = deferred<ThinkingMaterials>(), newReading = deferred<ThinkingIssue>()
    api.deleteMaterial.mockImplementation(async (id: number) => id === 7 ? deleting.promise : { version: 7, items: [] })
    const { wrapper, client, router } = await render()
    await wrapper.findAll('button').find(button => button.text() === '移除')!.trigger('click')
    await vi.waitFor(() => expect(api.deleteMaterial).toHaveBeenCalledWith(7, 700, 1))
    await router.push('/thinking/8'); await flushPromises()
    api.get.mockImplementation((id: number) => id === 8 ? newReading.promise : Promise.reject(new Error('原議題讀取失敗')))
    await wrapper.findAll('button').find(button => button.text() === '移除')!.trigger('click')
    await vi.waitFor(() => expect(client.getQueryData(['thinking', 'materials', 8])).toEqual({ version: 7, items: [] }))
    deleting.resolve({ version: 2, items: [] }); await flushPromises()
    newReading.reject(new Error('新議題讀取失敗')); await flushPromises()
    expect(wrapper.get('.thinking-refresh-error').text()).toContain('內容已儲存')
    expect(wrapper.get('h1').text()).toBe('議題 8')
    expect(client.getQueryData(['thinking', 'materials', 7])).toEqual({ version: 2, items: [] })
    expect(client.getQueryData(['thinking', 'materials', 8])).toEqual({ version: 7, items: [] })
  })

  it('讀取作品來源期間 session 已改變時，不再送出解除請求', async () => {
    const reading = deferred<{ version: number; items: { id: number; issueId: number }[] }>()
    api.sources.mockReturnValueOnce(reading.promise)
    const { wrapper } = await render()
    await wrapper.findAll('button').find(button => button.text() === '解除關聯')!.trigger('click')
    await vi.waitFor(() => expect(api.sources).toHaveBeenCalledWith(50))
    invalidateAuthSession()
    reading.resolve({ version: 3, items: [{ id: 70, issueId: 7 }] }); await flushPromises()
    expect(api.removeSource).not.toHaveBeenCalled()
    expect(api.error).not.toHaveBeenCalled()
  })

  it('素材刪除回應完成前 session 改變，不發布舊資料', async () => {
    const deleting = deferred<ThinkingMaterials>()
    api.deleteMaterial.mockReturnValueOnce(deleting.promise)
    const { wrapper, client } = await render()
    await wrapper.findAll('button').find(button => button.text() === '移除')!.trigger('click')
    await vi.waitFor(() => expect(api.deleteMaterial).toHaveBeenCalledWith(7, 700, 1))
    invalidateAuthSession(); client.clear()
    deleting.resolve({ version: 2, items: [] }); await flushPromises()
    expect(client.getQueryData(['thinking', 'materials', 7])).toBeUndefined()
    expect(api.error).not.toHaveBeenCalled()
  })
})
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

describe('已保存區段的同步與讀取重試', () => {
  it('移除素材成功後，背景失敗不誤報移除失敗，也不重複刪除', async () => {
    api.deleteMaterial.mockImplementationOnce(async () => {
      api.get.mockRejectedValueOnce(new Error('背景讀取離線')); return { version: 2, items: [] }
    })
    const { wrapper } = await render()
    await wrapper.findAll('button').find(button => button.text() === '移除')!.trigger('click'); await flushPromises()
    await vi.waitFor(() => expect(wrapper.find('.thinking-refresh-error').exists()).toBe(true))
    expect(wrapper.text()).toContain('尚未加入素材')
    expect(wrapper.find('a[href="https://example.com/old"]').exists()).toBe(false)
    api.get.mockResolvedValueOnce({ ...issue, materialsVersion: 2, rowVersion: 2 })
    await wrapper.get('.thinking-refresh-error button').trigger('click'); await flushPromises()
    expect(api.deleteMaterial).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.thinking-refresh-error').exists()).toBe(false)
  })
  it('本文保存後離線仍顯示新本文，重試只讀取資料', async () => {
    const saved: ThinkingContent = { ...content, historyText: '已經保存的新本文', contentVersion: 2, rowVersion: 2 }
    api.editContent.mockImplementationOnce(async () => {
      api.get.mockRejectedValueOnce(new Error('背景讀取離線')); return saved
    })
    const { wrapper, client } = await render()
    const history = wrapper.get('.thinking-history')
    await history.get('.thinking-history-toggle').trigger('click'); await flushPromises()
    await history.findAll('button').find(button => button.text() === '編輯')!.trigger('click'); await flushPromises()
    await wrapper.get('.dialog textarea').setValue(saved.historyText)
    await wrapper.get('.dialog footer button:last-child').trigger('click'); await flushPromises()
    await vi.waitFor(() => expect(wrapper.find('.thinking-refresh-error').exists()).toBe(true))
    expect(wrapper.find('.dialog').exists()).toBe(false)
    expect(history.text()).toContain(saved.historyText)
    expect(client.getQueryData<ThinkingContent>(['thinking', 'content', 7])?.contentVersion).toBe(2)
    expect(wrapper.get('.thinking-refresh-error').text()).toContain('內容已儲存')
    api.get.mockResolvedValueOnce({ ...issue, contentVersion: 2, rowVersion: 2 })
    await wrapper.get('.thinking-refresh-error button').trigger('click'); await flushPromises()
    expect(wrapper.find('.thinking-refresh-error').exists()).toBe(false)
    expect(api.editContent).toHaveBeenCalledTimes(1)
    expect(api.content).toHaveBeenCalledTimes(2)
  })

  it('素材保存後立即顯示新網址，重試不重複新增素材', async () => {
    const saved: ThinkingMaterials = { version: 2, items: [{ ...material, url: 'https://example.com/new' }] }
    api.saveMaterial.mockImplementationOnce(async () => {
      api.get.mockRejectedValueOnce(new Error('背景讀取離線')); return saved
    })
    const { wrapper, client } = await render()
    await wrapper.findAll('button').find(button => button.text() === '＋新增')!.trigger('click'); await flushPromises()
    await wrapper.get('.dialog .material-fields input').setValue('https://example.com/new')
    await wrapper.get('.dialog footer button:last-child').trigger('click'); await flushPromises()
    await vi.waitFor(() => expect(wrapper.find('.thinking-refresh-error').exists()).toBe(true))
    expect(wrapper.find('a[href="https://example.com/new"]').exists()).toBe(true)
    expect(client.getQueryData<ThinkingMaterials>(['thinking', 'materials', 7])?.version).toBe(2)
    api.get.mockResolvedValueOnce({ ...issue, materialsVersion: 2, rowVersion: 2 })
    await wrapper.get('.thinking-refresh-error button').trigger('click'); await flushPromises()
    expect(wrapper.find('.thinking-refresh-error').exists()).toBe(false)
    expect(api.saveMaterial).toHaveBeenCalledTimes(1)
    expect(api.materials).toHaveBeenCalledTimes(2)
  })
})
