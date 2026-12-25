import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import ThinkingIssueCard from './ThinkingIssueCard.vue'
import type { ThinkingIssue } from '../../types/thinking'
const issue: ThinkingIssue = { id: 8, title: '年度方向', description: '', currentFocus: '聚焦生活', nextStep: '整理想法',
 conclusion: '', status: 'THINKING', domain: null, latestPreview: '今天的想法', latestCreatedAt: null, latestEditedAt: null,
 hasHistory: false, recordCount: 0, infoVersion: 0, contentVersion: 0, counterVersion: 0, materialsVersion: 0, rowVersion: 0,
 createdAt: '', updatedAt: '' }
function render(count = 0, values: Partial<ThinkingIssue> = {}) {
 return mount(ThinkingIssueCard, { props: { issue: { ...issue, recordCount: count, ...values } }, global: { stubs: {
 'el-button': { template: '<button><slot /></button>' }, 'el-dropdown': { template: '<span><slot /></span>' },
 'el-dropdown-menu': true, 'el-dropdown-item': true,
 } } })
}
describe('議題卡入口', () => {
 it('零次不顯示計數，紀錄按鈕不觸發詳情導航', async () => {
   const wrapper = render()
   expect(wrapper.text()).toContain('未分類')
   expect(wrapper.find('.thinking-record-count').exists()).toBe(false)
   const record = wrapper.findAll('button').find(button => button.text() === '＋紀錄')!
   await record.trigger('click')
   await record.trigger('keydown.enter')
   await record.trigger('keydown.space')
   expect(wrapper.emitted('record')).toHaveLength(1)
   expect(wrapper.emitted('open')).toBeUndefined()
   await wrapper.get('article').trigger('keydown.enter')
   expect(wrapper.emitted('open')).toHaveLength(1)
   wrapper.unmount()
 })
 it('自訂非零次數為資訊顯示，卡片仍可開啟', async () => {
   const wrapper = render(12)
   const count = wrapper.get('.thinking-record-count')
   expect(count.text()).toBe('12')
   expect(count.attributes('aria-label')).toBe('紀錄 12 次')
   expect(count.element.tagName).toBe('SPAN')
   expect(count.attributes('tabindex')).toBeUndefined()
   await wrapper.get('article').trigger('click')
   expect(wrapper.emitted('open')).toHaveLength(1)
   wrapper.unmount()
 })
 it('最新紀錄獨立顯示日期與摘要，點擊摘要仍可開啟議題', async () => {
   const wrapper = render(3, { latestCreatedAt: '2026-12-25T10:00:00Z' })
   const latest = wrapper.get('.thinking-latest')
   expect(latest.text()).toContain('今天的想法')
   expect(latest.get('time').attributes('datetime')).toBe('2026-12-25T10:00:00Z')
   await latest.trigger('click')
   expect(wrapper.emitted('open')).toEqual([[8]])
   wrapper.unmount()
 })
 it('未填現況時使用說明，不重複插入空內容提示', () => {
   const wrapper = render(0, { currentFocus: '', description: '釐清下一年的生活方向' })
   expect(wrapper.get('.thinking-focus').text()).toContain('釐清下一年的生活方向')
   expect(wrapper.find('.thinking-latest').exists()).toBe(false)
   expect(wrapper.find('.thinking-empty').exists()).toBe(false)
   wrapper.unmount()
 })
 it('只有標題的議題保留操作，不額外顯示空段落', () => {
   const wrapper = render(0, { currentFocus: '', description: '', nextStep: '' })
   expect(wrapper.findAll('.thinking-excerpt')).toHaveLength(0)
   expect(wrapper.text()).not.toContain('尚未補充內容')
   expect(wrapper.text()).toContain('＋紀錄')
   expect(wrapper.text()).not.toContain('目前想到這裡')
   expect(wrapper.text()).not.toContain('最新紀錄')
   wrapper.unmount()
 })
})
