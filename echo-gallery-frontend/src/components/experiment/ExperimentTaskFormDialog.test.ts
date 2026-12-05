import { mount, flushPromises } from '@vue/test-utils'
import { defineComponent } from 'vue'
import ElementPlus from 'element-plus'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ExperimentTaskFormDialog from './ExperimentTaskFormDialog.vue'
import NourishmentFeelingFields from './NourishmentFeelingFields.vue'

const api = vi.hoisted(() => ({ list: vi.fn(), create: vi.fn(), confirm: vi.fn() }))
vi.mock('../../utils/api/nourishmentFeelingApi', () => ({ nourishmentFeelingApi: api }))
vi.mock('element-plus', async importOriginal => ({ ...await importOriginal<typeof import('element-plus')>(), ElMessageBox: { confirm: api.confirm } }))
const Dialog = defineComponent({
  props: ['modelValue'],
  template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>',
})
const wrappers: ReturnType<typeof mount>[] = []
afterEach(() => { wrappers.splice(0).forEach(wrapper => wrapper.unmount()); vi.clearAllMocks() })

async function render(feelings: Array<Record<string, unknown>> = []) {
  api.list.mockResolvedValue(feelings)
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const wrapper = mount(ExperimentTaskFormDialog, {
    props: { modelValue: true, initialExperimentId: 3 },
    global: { plugins: [ElementPlus, [VueQueryPlugin, { queryClient: client }]], stubs: { ElDialog: Dialog } },
  })
  wrappers.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('研究問題內建立滋養感受', () => {
  it('返回時可以保留感受草稿，放棄子表單不會清空任務名稱', async () => {
    const wrapper = await render()
    await wrapper.get('input[maxlength="255"]').setValue('讀一章書')
    await wrapper.get('.feeling-empty button').trigger('click')
    await wrapper.get('input[aria-label="感受名稱"]').setValue('平靜')
    api.confirm.mockRejectedValueOnce('cancel')
    await wrapper.get('.back-button').trigger('click')
    await flushPromises()
    expect(wrapper.findComponent(NourishmentFeelingFields).exists()).toBe(true)
    api.confirm.mockResolvedValueOnce('confirm')
    await wrapper.get('.back-button').trigger('click')
    await flushPromises()
    expect((wrapper.get('input[maxlength="255"]').element as HTMLInputElement).value).toBe('讀一章書')
    expect(api.create).not.toHaveBeenCalled()
  })

  it('建立感受會保存色彩並返回原任務，不會自動提交任務', async () => {
    const wrapper = await render()
    await wrapper.get('input[maxlength="255"]').setValue('讀一章書')
    await wrapper.get('.feeling-empty button').trigger('click')
    await wrapper.get('input[aria-label="感受名稱"]').setValue('平靜')
    await wrapper.get('button[aria-label="珊瑚"]').trigger('click')
    const created = { id: 7, name: '平靜', colorKey: 'CORAL', archived: false, taskCount: 0 }
    api.create.mockResolvedValue(created)
    api.list.mockResolvedValue([created])
    await wrapper.findAll('button').find(button => button.text() === '建立感受')!.trigger('click')
    await flushPromises()
    expect(api.create).toHaveBeenCalledWith({ name: '平靜', description: null, colorKey: 'CORAL' })
    expect((wrapper.get('input[maxlength="255"]').element as HTMLInputElement).value).toBe('讀一章書')
    expect(wrapper.findComponent(NourishmentFeelingFields).exists()).toBe(false)
    expect(wrapper.emitted('saved')).toBeUndefined()
  })

  it('清除期待感受時會同步清除想感到或不想感到', async () => {
    const feeling = { id: 7, name: '平靜', colorKey: 'LAKE', archived: false, taskCount: 0 }
    const wrapper = await render([feeling])
    const setting = wrapper.get('.feeling-setting-field')
    const select = setting.getComponent({ name: 'ElSelect' })
    const direction = setting.getComponent({ name: 'ElRadioGroup' })

    select.vm.$emit('update:modelValue', feeling.id)
    await wrapper.vm.$nextTick()
    direction.vm.$emit('update:modelValue', 'AVOID')
    await wrapper.vm.$nextTick()
    expect(direction.props('modelValue')).toBe('AVOID')

    select.vm.$emit('clear')
    await wrapper.vm.$nextTick()
    expect(direction.props('modelValue')).toBeNull()
    expect(direction.props('disabled')).toBe(true)
  })
})
