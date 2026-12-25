import { mount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import WorkSourceReadingDialog from './WorkSourceReadingDialog.vue'
import type { WorkSource } from '../../types/work'
const api = vi.hoisted(() => ({ content: vi.fn(), push: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: { content: api.content } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: api.push }) }))
const source: WorkSource = { id: 1, kind: 'ISSUE', material: null, issueId: 2, title: '議題', text: '只有摘要',
  domainId: 3, domainTitle: '寫作', archived: false }
const wrappers: ReturnType<typeof mount>[] = []
function render(value: WorkSource = source) {
  const wrapper = mount(WorkSourceReadingDialog, { props: { modelValue: true, source: value }, global: { stubs: {
    AppDialog: { template: '<section><slot /><slot name="footer" :request-close="() => {}" /></section>' },
    'el-button': { props: ['disabled'], template: '<button :disabled="disabled"><slot /></button>' },
    'el-alert': { props: ['title'], template: '<section>{{ title }}<slot /></section>' }, 'el-skeleton': true,
  } } }); wrappers.push(wrapper); return wrapper
}
beforeEach(() => { api.content.mockResolvedValue({ historyText: '累積全文\n原樣空行\n\n', latestText: '最新一筆' }) })
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); vi.clearAllMocks() })
describe('來源議題全文閱讀', () => {
  it('讀取整張議題，複製全文而非來源摘要', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', { clipboard: { writeText } })
    try {
      const wrapper = render(); await flushPromises()
      expect(api.content).toHaveBeenCalledWith(2)
      expect(wrapper.text()).toContain('累積全文')
      expect(wrapper.text()).toContain('最新一筆')
      await wrapper.findAll('button').find(b => b.text() === '複製內容')!.trigger('click')
      expect(writeText).toHaveBeenCalledWith('累積全文\n原樣空行\n\n\n\n最新一筆')
      await wrapper.findAll('button').find(b => b.text() === '開啟議題')!.trigger('click')
      expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
      expect(api.push).toHaveBeenCalledWith('/thinking/2')
    } finally { vi.unstubAllGlobals() }
  })
  it('載入失敗保留重試入口，避免複製到部分摘要', async () => {
    api.content.mockRejectedValueOnce(new Error('離線'))
    const wrapper = render(); await flushPromises()
    expect(wrapper.text()).toContain('議題全文載入失敗')
    expect(wrapper.findAll('button').find(b => b.text() === '複製內容')!.attributes('disabled')).toBeDefined()
    await wrapper.findAll('button').find(b => b.text() === '重新載入')!.trigger('click')
    await flushPromises(); expect(wrapper.text()).toContain('最新一筆')
  })
  it('一般網址只顯示素材，不查詢收藏或議題', () => {
    const wrapper = render({ ...source, kind: 'LINK', issueId: null, material: { url: 'https://example.com', label: '網站', note: '備註' } })
    expect(wrapper.get('a[href="https://example.com"]').text()).toBe('網站')
    expect(api.content).not.toHaveBeenCalled()
  })
})
