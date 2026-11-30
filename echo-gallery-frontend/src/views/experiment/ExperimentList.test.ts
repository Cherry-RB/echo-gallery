import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ExperimentList from './ExperimentList.vue'

const state = vi.hoisted(() => ({ list: vi.fn(), archive: vi.fn(), createRecord: vi.fn(), push: vi.fn() }))
vi.mock('../../utils/api/experimentApi', () => ({ experimentApi: { getExperiments: state.list, setExperimentArchived: state.archive, createRecord: state.createRecord } }))
vi.mock('../../utils/api/workApi', () => ({ workApi: { usages: vi.fn().mockResolvedValue([]) } }))
vi.mock('vue-router', async importOriginal => ({ ...await importOriginal<typeof import('vue-router')>(), useRouter: () => ({ push: state.push }) }))
vi.mock('element-plus', async importOriginal => ({
  ...await importOriginal<typeof import('element-plus')>(), ElMessage: { success: vi.fn(), error: vi.fn() },
}))
const experiment = { id: 1, title: '探索主題', currentTry: '先試一次', explorationRecordCount: 1, themeColor: 'LEAF', updatedAt: '2026-10-16T00:00:00Z', isArchived: false }
const clients: QueryClient[] = []
const wrappers: ReturnType<typeof mount>[] = []
function render() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  clients.push(client)
  const wrapper = mount(ExperimentList, { global: {
    plugins: [[VueQueryPlugin, { queryClient: client }]],
    stubs: {
      AppDialog: true, ExperimentRecordEditor: { name: 'ExperimentRecordEditor', props: ['modelValue', 'saving'], emits: ['save', 'update:modelValue'], template: '<div />' },
      'el-card': { template: '<article><slot /></article>' },
      'el-dropdown': { name: 'ElDropdown', emits: ['command'], template: '<div><slot /></div>' },
      'el-button': { props: ['disabled'], emits: ['click'], template: '<button :disabled="disabled" @click="$emit(\'click\', $event)"><slot /></button>' },
      'el-tooltip': { template: '<span><slot /></span>' },
      'el-radio-group': { name: 'ElRadioGroup', props: ['modelValue'], emits: ['update:modelValue'], template: '<div><slot /></div>' },
      'el-radio-button': true,
      'el-pagination': { name: 'ElPagination', props: ['currentPage', 'pageSize', 'layout'], emits: ['current-change'], template: '<nav />' },
      'el-skeleton': true, 'el-result': true,
      'el-dropdown-item': true, 'el-dropdown-menu': true, 'el-input': true, 'el-form-item': true, 'el-form': true,
    },
  } })
  wrappers.push(wrapper)
  return wrapper
}

describe('實驗列表操作與分頁', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    state.list.mockResolvedValue({ content: [experiment], totalElements: 21 })
    state.createRecord.mockResolvedValue({ id: 9 })
  })
  afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()) })

  it('子按鈕的 Enter／Space 不觸發卡片導頁，卡片本身仍可由鍵盤開啟', async () => {
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.find('.quick-record-trigger').exists()).toBe(true))
    const record = wrapper.get('.quick-record-trigger')
    await record.trigger('keydown', { key: 'Enter' })
    await record.trigger('keydown', { key: ' ' })
    await record.trigger('click')
    expect(state.push).not.toHaveBeenCalled()
    const card = wrapper.get('article[role="link"]')
    await card.trigger('keydown', { key: 'Enter' })
    await card.trigger('keydown', { key: ' ' })
    expect(state.push.mock.calls).toEqual([['/experiments/1'], ['/experiments/1']])
  })

  it('顯示新探索紀錄數，不再開啟舊探索歷程', async () => {
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.text()).toContain('紀錄 1'))
    expect(wrapper.findComponent({ name: 'ExperimentExplorationHistoryDialog' }).exists()).toBe(false)
  })

  it('快速新增紀錄會帶入 requestId', async () => {
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.find('.quick-record-trigger').exists()).toBe(true))
    await wrapper.get('.quick-record-trigger').trigger('click')
    wrapper.getComponent({ name: 'ExperimentRecordEditor' }).vm.$emit('save', {
      title: '快速紀錄', content: null, practiceText: null, recordedOn: '2026-11-24',
      understandingNode: false, methodCandidate: false, highlight: 'GENERAL', topicIds: [],
    })
    await flushPromises()
    expect(state.createRecord).toHaveBeenCalledWith(1, expect.objectContaining({
      title: '快速紀錄', requestId: expect.any(String),
    }))
  })

  it('列表卡只保留快速新增紀錄，並以精簡日期呈現最後活動時間', async () => {
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.find('article[role="link"]').exists()).toBe(true))
    const pagination = wrapper.findComponent({ name: 'ElPagination' })
    expect(pagination.props('pageSize')).toBe(20)
    expect(pagination.props('layout')).toBe('total, prev, pager, next')
    expect(wrapper.find('[aria-label="實驗主題操作"]').exists()).toBe(false)
    expect(wrapper.get('.experiment-card-footer').text()).toContain('紀錄 1')
    expect(wrapper.get('.experiment-card-footer time').text()).toBe('2026-10-16')
    pagination.vm.$emit('current-change', 2)
    await vi.waitFor(() => expect(state.list).toHaveBeenCalledWith(false, 1, 20))
  })

  it('封存列表仍可記錄，保留既有行為', async () => {
    state.list.mockResolvedValue({ content: [{ ...experiment, isArchived: true }], totalElements: 1 })
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.find('.quick-record-trigger').exists()).toBe(true))
    wrapper.findComponent({ name: 'ElRadioGroup' }).vm.$emit('update:modelValue', 'ARCHIVED')
    await vi.waitFor(() => expect(state.list).toHaveBeenCalledWith(true, 0, 20))
    expect(wrapper.find('.quick-record-trigger').exists()).toBe(true)
  })

  it('全部範圍立即載入觀察中與已封存實驗', async () => {
    const wrapper = render()
    await vi.waitFor(() => expect(wrapper.find('.quick-record-trigger').exists()).toBe(true))
    wrapper.findComponent({ name: 'ElRadioGroup' }).vm.$emit('update:modelValue', 'ALL')
    await vi.waitFor(() => expect(state.list).toHaveBeenCalledWith('all', 0, 20))
  })
})
