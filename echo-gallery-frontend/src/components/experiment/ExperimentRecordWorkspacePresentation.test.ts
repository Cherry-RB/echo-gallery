import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Reader from './ExperimentRecordReader.vue'
import Workspace from './ExperimentRecordWorkspace.vue'
import type { ExperimentRecordDto } from '../../types/experiment'

const api = vi.hoisted(() => ({
  getRecords: vi.fn(), getTopics: vi.fn(), getTemplate: vi.fn(), getRecordReferences: vi.fn(), createRecord: vi.fn(), updateRecord: vi.fn(),
}))
const taskApi = vi.hoisted(() => ({ listByExperiment: vi.fn() }))
vi.mock('../../utils/api/experimentApi', () => ({ experimentApi: api }))
vi.mock('../../utils/api/experimentTaskApi', () => ({ experimentTaskApi: taskApi }))

const record: ExperimentRecordDto = {
  id: 10, title: '今天的練習', content: '完整內容', recordedOn: '2026-11-21',
  understandingNode: true, methodCandidate: false, highlight: 'GENERAL', version: 0,
  createdAt: '2026-11-21T01:00:00Z', updatedAt: '2026-11-21T01:00:00Z', topics: [], linkedTaskCard: null,
}
const wrappers: Array<{ unmount: () => void }> = []
const dialogStub = {
  name: 'AppDialog', props: ['modelValue', 'title'], emits: ['update:modelValue'],
  template: '<section v-if="modelValue" :data-dialog="title"><slot /><footer><slot name="footer" :request-close="() => $emit(\'update:modelValue\', false)" /></footer></section>',
}

beforeEach(() => {
  vi.clearAllMocks()
  api.getRecordReferences.mockResolvedValue([])
  api.getTopics.mockResolvedValue([])
  api.getRecords.mockResolvedValue({ content: [record], page: 0, size: 20, totalElements: 1, totalPages: 1 })
  api.createRecord.mockResolvedValue({ ...record, id: 11 })
  api.updateRecord.mockResolvedValue({ ...record, title: '已更新的練習', version: 1 })
  taskApi.listByExperiment.mockResolvedValue({ content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 })
})
afterEach(() => wrappers.splice(0).forEach(wrapper => wrapper.unmount()))

describe('探索紀錄工作區', () => {
  it('再次查看試法紀錄時清除舊條件並定位工作區', async () => {
    api.getTemplate.mockResolvedValue({ id: 7, experimentId: 8, method: '散步', archived: false })
    const scroll = vi.fn()
    const original = HTMLElement.prototype.scrollIntoView
    HTMLElement.prototype.scrollIntoView = scroll
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const wrapper = mount(Workspace, { props: { experimentId: 8, initialTemplateId: 7, templateRequest: 'first' }, global: { plugins: [ElementPlus, [VueQueryPlugin, { queryClient }]], stubs: { ExperimentRecordReader: true, ExperimentRecordEditor: true, ExperimentRecordCard: true, ExperimentTopicManagerDialog: true } } })
    wrappers.push(wrapper)
    await flushPromises()
    await wrapper.get('input[placeholder="搜尋標題、內容或做法"]').setValue('心情')
    await wrapper.get('input[placeholder="搜尋標題、內容或做法"]').trigger('keyup.enter')
    await flushPromises()
    await wrapper.setProps({ templateRequest: 'second' })
    await flushPromises()
    expect((wrapper.get('input[placeholder="搜尋標題、內容或做法"]').element as HTMLInputElement).value).toBe('')
    expect(api.getRecords).toHaveBeenLastCalledWith(8, 0, 20, expect.objectContaining({ linkedTemplateId: 7, keyword: '' }))
    expect(scroll).toHaveBeenCalled()
    HTMLElement.prototype.scrollIntoView = original
    queryClient.clear()
  })
  it('閱讀彈窗只呈現資料，修改時統一導向編輯紀錄', async () => {
    const wrapper = mount(Reader, { props: { modelValue: true, record, experimentId: 8 }, global: { plugins: [ElementPlus], stubs: { AppDialog: dialogStub, UseForWork: true, RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } })
    wrappers.push(wrapper)
    await flushPromises()
    expect(wrapper.find('input').exists()).toBe(false)
    expect(wrapper.get('.record-body p').text()).toBe('完整內容')
    expect(wrapper.text()).not.toContain('編輯主題')
    expect(wrapper.findAll('button').some(item => item.text() === '加入參考')).toBe(false)
    await wrapper.findAll('button').find(item => item.text() === '編輯紀錄')!.trigger('click')
    expect(wrapper.emitted('edit')).toHaveLength(1)
  })

  it('閱讀中的素材使用完整網址而不查詢收藏', async () => {
    api.getRecordReferences.mockResolvedValueOnce([{ id: 4, url: 'https://example.com/card/12', label: '參考素材', note: null, createdAt: '2026-11-21T01:00:00Z' }])
    const wrapper = mount(Reader, { props: { modelValue: true, record, experimentId: 8 }, global: { plugins: [ElementPlus], stubs: { AppDialog: dialogStub, UseForWork: true, RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } })
    wrappers.push(wrapper)
    await flushPromises()
    expect(wrapper.get('.reference-list a').attributes('href')).toBe('https://example.com/card/12')
  })

  it('再記一筆建立空白草稿，不帶入已移除的做法欄位', async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const editor = { name: 'ExperimentRecordEditor', props: ['modelValue', 'record'], emits: ['save', 'update:modelValue'], template: '<div />' }
    const card = { name: 'ExperimentRecordCard', props: ['record'], emits: ['repeat'], template: '<button @click="$emit(\'repeat\', record)">再記一筆</button>' }
    const wrapper = mount(Workspace, {
      props: { experimentId: 8 },
      global: { plugins: [ElementPlus, [VueQueryPlugin, { queryClient }]], stubs: { ExperimentRecordReader: true, ExperimentRecordEditor: editor, ExperimentRecordCard: card, ExperimentTopicManagerDialog: true } },
    })
    wrappers.push(wrapper)
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '再記一筆')!.trigger('click')
    const editorWrapper = wrapper.getComponent({ name: 'ExperimentRecordEditor' })
    expect(editorWrapper.props('record')).toBeNull()
    editorWrapper.vm.$emit('save', { title: null, content: '做法：先畫五分鐘', recordedOn: '2026-11-24', understandingNode: false, methodCandidate: false, highlight: 'GENERAL', topicIds: [] })
    await flushPromises()
    expect(api.createRecord).toHaveBeenCalledWith(8, expect.objectContaining({ content: '做法：先畫五分鐘', requestId: expect.any(String) }))
  })

  it('編輯時先等待最新參考資料，載入後把卡片標題交給編輯器', async () => {
    let resolveReferences!: (references: unknown[]) => void
    api.getRecordReferences.mockImplementationOnce(() => new Promise(resolve => { resolveReferences = resolve }))
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const editor = {
      name: 'ExperimentRecordEditor',
      props: ['modelValue', 'record', 'references', 'referencesLoading', 'referencesError'],
      emits: ['save', 'retryReferences', 'update:modelValue'],
      template: '<div />',
    }
    const card = {
      name: 'ExperimentRecordCard',
      props: ['record'],
      emits: ['edit'],
      template: '<button @click="$emit(\'edit\', record)">編輯</button>',
    }
    const wrapper = mount(Workspace, {
      props: { experimentId: 8 },
      global: {
        plugins: [ElementPlus, [VueQueryPlugin, { queryClient }]],
        stubs: { ExperimentRecordReader: true, ExperimentRecordEditor: editor, ExperimentRecordCard: card, ExperimentTopicManagerDialog: true },
      },
    })
    wrappers.push(wrapper)
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '編輯')!.trigger('click')
    await flushPromises()

    const editorWrapper = wrapper.getComponent({ name: 'ExperimentRecordEditor' })
    expect(editorWrapper.props('references')).toBeUndefined()
    expect(editorWrapper.props('referencesLoading')).toBe(true)

    resolveReferences([{ id: 4, url: 'https://example.com/card/12', label: '參考素材', note: null, createdAt: '2026-11-21T01:00:00Z' }])
    await flushPromises()
    expect(editorWrapper.props('references')).toEqual([expect.objectContaining({ url: 'https://example.com/card/12', label: '參考素材' })])
    expect(editorWrapper.props('referencesLoading')).toBe(false)
  })

  it('更新成功後立即替換目前列表快取，不必等待重新載入', async () => {
    api.getRecords.mockReset()
      .mockResolvedValueOnce({ content: [record], page: 0, size: 20, totalElements: 1, totalPages: 1 })
      .mockImplementation(() => new Promise(() => {}))
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const editor = {
      name: 'ExperimentRecordEditor',
      props: ['modelValue', 'record'],
      emits: ['save', 'update:modelValue'],
      template: '<div />',
    }
    const card = {
      name: 'ExperimentRecordCard',
      props: ['record'],
      emits: ['edit'],
      template: '<button @click="$emit(\'edit\', record)">{{ record.title }}</button>',
    }
    const wrapper = mount(Workspace, {
      props: { experimentId: 8 },
      global: {
        plugins: [ElementPlus, [VueQueryPlugin, { queryClient }]],
        stubs: { ExperimentRecordReader: true, ExperimentRecordEditor: editor, ExperimentRecordCard: card, ExperimentTopicManagerDialog: true },
      },
    })
    wrappers.push(wrapper)
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '今天的練習')!.trigger('click')
    await flushPromises()

    wrapper.getComponent({ name: 'ExperimentRecordEditor' }).vm.$emit('save', {
      title: '已更新的練習', content: '完整內容', recordedOn: '2026-11-21',
      understandingNode: true, methodCandidate: false, highlight: 'GENERAL', topicIds: [],
    })
    await flushPromises()

    expect(wrapper.text()).toContain('已更新的練習')
  })
})
