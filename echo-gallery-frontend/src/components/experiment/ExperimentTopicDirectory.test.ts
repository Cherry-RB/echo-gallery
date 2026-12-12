import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { describe, expect, it } from 'vitest'
import Directory from './ExperimentTopicDirectory.vue'

describe('探索主題數量', () => {
  it('只在數量大於零時顯示徽章，點選仍篩選主題', async () => {
    const wrapper = mount(Directory, { props: { topics: [
      { id: 1, name: '散步', pinnedSlot: null, displayOrder: 1, createdAt: '', recordCount: 2 },
      { id: 2, name: '閱讀', pinnedSlot: null, displayOrder: 2, createdAt: '', recordCount: 0 },
    ] }, global: { plugins: [ElementPlus] } })
    const buttons = wrapper.findAll('.directory-scroll .topic-link')
    expect(buttons[0]!.get('.record-count').text()).toBe('2')
    expect(buttons[1]!.find('.record-count').exists()).toBe(false)
    await buttons[0]!.trigger('click')
    expect(wrapper.emitted('select')).toEqual([[1]])
  })
})
