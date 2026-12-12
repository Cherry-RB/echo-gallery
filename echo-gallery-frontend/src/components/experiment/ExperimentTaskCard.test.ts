import { mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { describe, expect, it } from 'vitest'
import ExperimentTaskCard from './ExperimentTaskCard.vue'
import type { ExperimentTaskDto } from '../../types/experimentTask'

const task: ExperimentTaskDto = {
  id: 8,
  experiment: { id: 3, title: '成為創作者', archived: false },
  nourishmentFeeling: { id: 2, name: '好奇', colorKey: 'LAKE', archived: false },
  title: '閱讀一章編劇書',
  description: '不要求做筆記，只要讀到想停下的位置。',
  feelingDirection: 'WANT',
  status: 'ACTIVE',
  positiveCount: 8,
  neutralCount: 2,
  negativeCount: 1,
  recordCount: 3,
  version: 4,
  createdAt: '2026-11-29T01:00:00Z',
  updatedAt: '2026-11-29T02:00:00Z',
}

const global = {
  plugins: [ElementPlus, VueQueryPlugin],
  stubs: {
    RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' },
    AppDialog: { props: ['modelValue'], template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>' },
    ExperimentRecordReader: { template: '<div />' },
  },
}

describe('研究問題卡', () => {
  it('卡片主體可導覽，回饋及新增紀錄不觸發導覽', async () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task }, global })
    await wrapper.get('h3').trigger('click')
    expect(wrapper.emitted('open')).toEqual([[task]])
    await wrapper.get('.task-record').trigger('click')
    await wrapper.get('.feedback-actions button').trigger('click')
    expect(wrapper.emitted('open')).toHaveLength(1)
    await wrapper.get('article').trigger('keydown.enter')
    expect(wrapper.emitted('open')).toHaveLength(2)
  })
  it('在卡片底列以三個 icon 選項累積回饋', async () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task }, global })
    const buttons = wrapper.findAll('.feedback-actions button')
    expect(buttons).toHaveLength(3)
    expect(buttons[2]!.attributes('aria-label')).toContain('有感到')
    expect(buttons[2]!.text()).toContain('8')

    await buttons[2]!.trigger('click')
    expect(wrapper.emitted('feedback')).toEqual([[task, 'POSITIVE']])
  })

  it('暫停任務只可查看回饋，不能新增', async () => {
    const paused = { ...task, status: 'PAUSED' as const }
    const wrapper = mount(ExperimentTaskCard, { props: { task: paused }, global })

    const buttons = wrapper.findAll('.feedback-actions button')
    expect(buttons).toHaveLength(3)
    expect(buttons.every(button => button.attributes('disabled') !== undefined)).toBe(true)
    expect(wrapper.text()).toContain('暫停')
  })

  it('再次點選當次回饋會要求收回，並保留獨立的紀錄入口', async () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task, recentFeedback: 'POSITIVE' }, global })

    const buttons = wrapper.findAll('.feedback-actions button')
    expect(buttons[2]!.attributes('aria-pressed')).toBe('true')
    await buttons[2]!.trigger('click')
    expect(wrapper.emitted('undoFeedback')).toEqual([[task]])

    await wrapper.get('.task-actions .task-record').trigger('click')
    expect(wrapper.emitted('record')).toEqual([[task]])
  })

  it('將來源與管理放在頂列，回饋與紀錄放在底列', () => {
    const wrapper = mount(ExperimentTaskCard, { props: { task }, global })

    expect(wrapper.get('.task-card-header .task-experiment').text()).toBe(task.experiment.title)
    expect(wrapper.find('.task-card-header .el-dropdown').exists()).toBe(true)
    expect(wrapper.get('.task-card-bottom').find('.feedback-actions').exists()).toBe(true)
    expect(wrapper.get('.task-card-bottom').find('.task-actions').exists()).toBe(true)
  })
})
