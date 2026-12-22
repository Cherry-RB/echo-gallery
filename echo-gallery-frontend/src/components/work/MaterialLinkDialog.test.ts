import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import MaterialLinkDialog from './MaterialLinkDialog.vue'

const api = vi.hoisted(() => ({ addSources: vi.fn(), updateMaterial: vi.fn() }))
vi.mock('../../utils/api/workApi', () => ({ workApi: api }))
vi.mock('vue-router', () => ({ useRouter: () => ({ beforeEach: () => vi.fn() }) }))

describe('素材網址保存', () => {
  it('背景版本更新不覆蓋草稿；衝突後保留原版本與輸入，成功才關閉', async () => {
    const result = { version: 4, items: [] }
    api.addSources.mockRejectedValueOnce(new Error('版本衝突')).mockResolvedValueOnce(result)
    const wrapper = mount(MaterialLinkDialog, {
      props: { modelValue: true, workId: 42, expectedVersion: 3 },
      global: { stubs: {
        AppDialog: { props: ['modelValue'], template: '<section v-if="modelValue"><slot /><slot name="footer" :request-close="() => {}" /></section>' },
        MaterialLinkFields: { name: 'MaterialFields', props: ['modelValue'], emits: ['update:modelValue'], template: '<div />' },
        'el-form': { template: '<form><slot /></form>' },
        'el-button': { emits: ['click'], template: '<button @click="$emit(\'click\')"><slot /></button>' },
        'el-alert': { props: ['title'], template: '<p role="alert">{{ title }}</p>' },
      } },
    })
    try {
      const fields = wrapper.findComponent({ name: 'MaterialFields' })
      fields.vm.$emit('update:modelValue', { url: ' https://example.com/card/75?from=all&theme=all ', label: ' 保留名稱 ', note: '草稿' })
      await wrapper.setProps({ expectedVersion: 4 })
      const save = () => wrapper.findAll('button').find(button => button.text() === '儲存素材')!.trigger('click')
      await save()
      await vi.waitFor(() => expect(wrapper.get('[role="alert"]').text()).toContain('草稿已保留'))
      expect(fields.props('modelValue').note).toBe('草稿')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
      await save()
      await vi.waitFor(() => expect(wrapper.emitted('saved')).toEqual([[result]]))
      expect(api.addSources.mock.calls[1]).toEqual([42, [{ kind: 'LINK', material: {
        url: 'https://example.com/card/75?from=all&theme=all', label: '保留名稱', note: '草稿',
      } }], 3])
      expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
    } finally { wrapper.unmount() }
  })
})
