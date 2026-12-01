import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { describe, expect, it } from 'vitest'
import ExperimentTaskCard from './ExperimentTaskCard.vue'
import type { ExperimentTaskDto } from '../../types/experimentTask'

const task: ExperimentTaskDto = {
  id: 8,
  experiment: { id: 3, title: '成為創作者', archived: false },
  nourishmentFeeling: { id: 2, name: '好奇', colorKey: 'LAKE', archived: false },
  title: '閱讀一章編劇書',
  description: '不要求做筆記，只要讀到想停下的位置。',
  status: 'ACTIVE',
  positiveCount: 8,
  neutralCount: 2,
  negativeCount: 1,
  version: 4,
  createdAt: '2026-11-29T01:00:00Z',
  updatedAt: '2026-11-29T02:00:00Z',
}

const global = {
  plugins: [ElementPlus],
  stubs: {
    RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' },
    ElPopover: { props: ['visible'], emits: ['update:visible'], template: '<div><div @click="$emit(\'update:visible\', !visible)"><slot name="reference" /></div><div v-if="visible"><slot /></div></div>' },
  },
}

describe('任務牌', () => {
  it('以三個具名按鈕累積回饋，不把卡片變成待辦', async () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task }, global })
    expect(wrapper.find('.feedback-actions').exists()).toBe(false)
    await wrapper.get('.task-actions .task-record').trigger('click')
    const buttons = wrapper.findAll('.feedback-actions button')
    expect(buttons.map(button => button.text())).toEqual(['有8', '說不上來2', '相反1'])
    expect(wrapper.text()).toContain('這次符合預期嗎？')
    await buttons[0]!.trigger('click')
    expect(wrapper.emitted('feedback')).toEqual([[task, 'POSITIVE']])
    expect(wrapper.text()).not.toContain('待完成')
  })

  it('暫停任務透過查看回饋顯示摘要，不提供新增回饋', async () => {
    const paused = { ...task, status: 'PAUSED' as const }
    const wrapper = mount(ExperimentTaskCard, { props: { task: paused }, global })
    await wrapper.get('.task-actions .task-record').trigger('click')
    expect(wrapper.find('.feedback-actions').exists()).toBe(false)
    expect(wrapper.get('.feedback-summary').text()).toContain('有感到 8')
    expect(wrapper.text()).toContain('暫停')
  })

  it('最近一次回饋以實心圖示表示，再點同一選項會請求收回', async () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task, recentFeedback: 'POSITIVE' }, global })
    await wrapper.get('.task-actions .task-record').trigger('click')
    const buttons = wrapper.findAll('.feedback-actions button')
    expect(buttons[0]!.attributes('aria-pressed')).toBe('true')
    expect(wrapper.find('.feedback-hint').exists()).toBe(false)
    await buttons[0]!.trigger('click')
    expect(wrapper.emitted('undoFeedback')).toEqual([[task]])
    await wrapper.findAll('.task-actions .task-record')[1]!.trigger('click')
    expect(wrapper.emitted('record')).toEqual([[task]])
  })
})
