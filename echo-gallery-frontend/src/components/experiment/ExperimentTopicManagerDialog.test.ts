import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Dialog from './ExperimentTopicManagerDialog.vue'

const api = vi.hoisted(() => ({ getTopics: vi.fn(), createTopic: vi.fn(), renameTopic: vi.fn(), pinTopic: vi.fn(), reorderTopics: vi.fn(), deleteTopic: vi.fn() }))
vi.mock('../../utils/api/experimentApi', () => ({ experimentApi: api }))

const dialog = { name: 'AppDialog', props: ['modelValue', 'title', 'draft'], template: '<div v-if="modelValue"><h2>{{ title }}</h2><slot /><slot name="footer" :request-close="() => {}" /></div>' }
const topics = [
  { id: 1, name: '河堤慢走／跑', description: '每晚留意身體感受', pinnedSlot: 1, displayOrder: 0, createdAt: '' },
  { id: 2, name: '自由書寫', description: null, pinnedSlot: null, displayOrder: 1, createdAt: '' },
]

describe('探索主題管理', () => {
  beforeEach(() => {
    api.getTopics.mockReset().mockResolvedValue(topics)
    api.renameTopic.mockReset().mockResolvedValue({ ...topics[0] })
    api.reorderTopics.mockReset().mockResolvedValue(undefined)
  })

  it('從清單進入獨立表單，保存名稱與說明後返回清單', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const wrapper = mount(Dialog, { props: { modelValue: true, experimentId: 9, editTopicId: 1 }, global: { plugins: [ElementPlus, [VueQueryPlugin, { queryClient: client }]], stubs: { AppDialog: dialog } } })
    await flushPromises()
    expect(wrapper.text()).toContain('編輯探索主題')
    const inputs = wrapper.findAll('input')
    expect((inputs[0]!.element as HTMLInputElement).value).toBe('河堤慢走／跑')
    expect((wrapper.get('textarea').element as HTMLTextAreaElement).value).toBe('每晚留意身體感受')
    await inputs[0]!.setValue('河堤慢走')
    await wrapper.get('textarea').setValue('每週三次')
    await wrapper.findAll('button').find(button => button.text() === '儲存變更')!.trigger('click')
    await flushPromises()
    expect(api.renameTopic).toHaveBeenCalledWith(9, 1, '河堤慢走', '每週三次')
    expect(wrapper.text()).toContain('管理探索主題')
    expect(wrapper.find('textarea').exists()).toBe(false)
    wrapper.unmount(); client.clear()
  })

  it('清單調整順序後立即儲存，無須再按儲存排序', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const wrapper = mount(Dialog, { props: { modelValue: true, experimentId: 9 }, global: { plugins: [ElementPlus, [VueQueryPlugin, { queryClient: client }]], stubs: { AppDialog: dialog } } })
    await flushPromises()
    wrapper.findAllComponents({ name: 'ElDropdown' })[0]!.vm.$emit('command', 'down')
    await flushPromises()
    expect(api.reorderTopics).toHaveBeenCalledWith(9, [2, 1])
    expect(wrapper.text()).not.toContain('儲存排序')
    wrapper.unmount(); client.clear()
  })
})
