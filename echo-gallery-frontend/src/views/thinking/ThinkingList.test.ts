import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ThinkingList from './ThinkingList.vue'
import ExpandableText from '../../components/ExpandableText.vue'
import type { ThinkingDomain, ThinkingPage } from '../../types/thinking'
import { invalidateAuthSession } from '../../utils/authSession'

const api = vi.hoisted(() => ({ list: vi.fn(), domains: vi.fn(), delete: vi.fn(), deleteDomain: vi.fn(), confirm: vi.fn(), info: vi.fn(), error: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('element-plus', async original => ({ ...await original<typeof import('element-plus')>(),
  ElMessageBox: { confirm: api.confirm }, ElMessage: { error: api.error } }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

async function renderForWrite(path = '/thinking', domains: ThinkingDomain[] = [], withDomainManager = false) {
  api.domains.mockResolvedValue(domains); api.confirm.mockResolvedValue(true)
  api.list.mockResolvedValue({ content: [{ id: 7, title: '原議題', rowVersion: 1, infoVersion: 1 }],
    page: 0, size: 20, totalElements: 1, totalPages: 1 })
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/thinking', component: { template: '<div />' } }] })
  await router.push(path)
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }); clients.push(client)
  const wrapper = mount(ThinkingList, { global: {
    plugins: [router, [VueQueryPlugin, { queryClient: client }]], stubs: {
      PageHeader: { template: '<header><slot name="actions" /></header>' },
      ThinkingIssueCard: { props: ['issue'], emits: ['delete', 'status'],
        template: '<article><button @click="$emit(\'delete\', issue)">刪除</button><button @click="$emit(\'status\', issue, \'TRYING\')">改狀態</button></article>' },
      ThinkingDomainManager: !withDomainManager, ThinkingEditDialog: true, ThinkingRecordDialog: true, AppEmptyState: true,
      AppDialog: { template: '<section><slot /><footer><slot name="footer" :request-close="() => {}" /></footer></section>' },
      'el-button': { template: '<button><slot /></button>' }, 'el-input': true, 'el-select': true,
      'el-option': true, 'el-skeleton': true, 'el-result': true, 'el-pagination': true,
      'el-alert': true, 'el-form': true, 'el-form-item': true,
      'el-radio-group': true, 'el-radio-button': true,
      'el-dropdown': { emits: ['command'], template: '<div><button class="delete-domain" @click="$emit(\'command\', \'delete\')">刪除</button><slot /></div>' },
      'el-dropdown-menu': true, 'el-dropdown-item': true,
      'el-tooltip': { template: '<span><slot /></span>' }, 'el-icon': true,
    },
  } }); wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.find('article').exists()).toBe(true))
  return { wrapper, router, client }
}

describe('列表寫入的登入與篩選邊界', () => {
  it('領域依實際寬度收合，縮放與切換選取後重新計算，展開可顯示全部', async () => {
    let width = 600
    let resize = () => {}
    const disconnect = vi.fn()
    vi.stubGlobal('ResizeObserver', class {
      constructor(callback: ResizeObserverCallback) { resize = () => callback([], this as unknown as ResizeObserver) }
      observe() {}
      disconnect = disconnect
    })
    const clientWidth = vi.spyOn(Element.prototype, 'clientWidth', 'get').mockImplementation(function (this: Element) {
      return this.matches('nav.thinking-domains') ? width : 0
    })
    const rect = vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
      return { width: this.tagName === 'BUTTON' ? 100 : 60, height: 30, x: 0, y: 0, top: 0, left: 0, bottom: 30, right: 60, toJSON() {} }
    })
    try {
      const domains: ThinkingDomain[] = Array.from({ length: 6 }, (_, index) => ({
        id: index + 1, name: `領域${index + 1}`, description: '', desiredChange: '', themeColor: 'LEAF',
        version: 0, createdAt: '', updatedAt: '', archived: false, displayOrder: index,
      }))
      const { wrapper, router } = await renderForWrite('/thinking', domains)
      const nav = wrapper.get('nav.thinking-domains')
      expect(nav.findAll('a')).toHaveLength(9)
      expect(nav.text()).not.toContain('顯示所有領域')
      width = 410
      resize(); await flushPromises()
      expect(nav.findAll('a')).toHaveLength(5)
      await nav.get('button').trigger('click')
      expect(nav.findAll('a')).toHaveLength(9)
      expect(nav.text()).toContain('收起領域')
      await nav.get('button').trigger('click')
      await router.push('/thinking?domain=6')
      await flushPromises()
      expect(nav.findAll('a').map(link => link.text())).toEqual(['全部議題', '領域1', '領域6', '未分類', '已封存'])
      expect(nav.get('a[aria-current="page"]').text()).toBe('領域6')
      width = 600
      resize(); await flushPromises()
      expect(nav.findAll('a')).toHaveLength(9)
      expect(nav.find('button').exists()).toBe(false)
      wrapper.unmount()
      expect(disconnect).toHaveBeenCalled()
    } finally {
      clientWidth.mockRestore(); rect.mockRestore(); vi.unstubAllGlobals()
    }
  })

  it('封存前的領域書籤會導向對應封存分類，保留搜尋條件', async () => {
    const domain = { id: 7, name: '過去的領域', description: '', desiredChange: '', themeColor: 'LEAF', version: 1,
      createdAt: '', updatedAt: '', archived: true, displayOrder: 1 }
    const { router } = await renderForWrite('/thinking?domain=7&q=閱讀', [domain])
    await vi.waitFor(() => expect(router.currentRoute.value.query).toEqual({ domain: 'archived', archivedDomain: '7', q: '閱讀' }))
    await vi.waitFor(() => expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ domainId: 7, archivedDomains: true })))
  })

  it('已封存入口固定在未分類之後，不把封存領域列入使用中按鈕', async () => {
    const domains = [
      { id: 1, name: '閱讀', description: '', desiredChange: '', themeColor: 'LEAF', version: 0, createdAt: '', updatedAt: '', archived: false, displayOrder: 1 },
      { id: 2, name: '過去的領域', description: '', desiredChange: '', themeColor: 'LEAF', version: 0, createdAt: '', updatedAt: '', archived: true, displayOrder: 2 },
    ]
    const { wrapper, router } = await renderForWrite('/thinking', domains)
    expect(wrapper.findAll('nav a').map(link => link.text())).toEqual(['全部議題', '閱讀', '未分類', '已封存'])
    await wrapper.get('nav a[href*="domain=archived"]').trigger('click')
    await vi.waitFor(() => expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ archivedDomains: true, domainId: undefined })))
    expect(wrapper.find('.thinking-archive-filter').exists()).toBe(true)
    await router.push('/thinking?domain=archived&archivedDomain=2')
    await vi.waitFor(() => expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ archivedDomains: true, domainId: 2 })))
    await wrapper.get('nav a[href="/thinking"]').trigger('click')
    await vi.waitFor(() => expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ archivedDomains: false, domainId: undefined })))
  })

  it('從目前領域刪除該領域後，列表刷新不再請求已不存在的領域', async () => {
    const domain = { id: 7, name: '閱讀', description: '領域脈絡', desiredChange: '',
      themeColor: 'LEAF', version: 0, createdAt: '', updatedAt: '', archived: false, displayOrder: 1 }
    const { wrapper, router } = await renderForWrite('/thinking?domain=7&q=閱讀&sort=created', [domain], true)
    let deleted = false
    api.deleteDomain.mockImplementationOnce(async () => { deleted = true; api.domains.mockResolvedValue([]) })
    const invalidRead = vi.fn()
    api.list.mockImplementation(async params => {
      if (deleted && params.domainId === 7) { invalidRead(); throw new Error('找不到資料') }
      return { content: [{ id: 7, title: '保留的議題', rowVersion: 1 }], page: 0, size: 20, totalElements: 1, totalPages: 1 }
    })
    await wrapper.findAll('button').find(button => button.text() === '管理領域')!.trigger('click')
    await vi.waitFor(() => expect(wrapper.find('.domain-row').exists()).toBe(true))
    await wrapper.get('.domain-row .delete-domain').trigger('click'); await flushPromises()
    expect(api.deleteDomain).toHaveBeenCalledExactlyOnceWith(7, 0)
    await vi.waitFor(() => expect(router.currentRoute.value.query).toEqual({ q: '閱讀', sort: 'created' }))
    await flushPromises()
    expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ domainId: undefined, keyword: '閱讀', sort: 'created' }))
    expect(invalidRead).not.toHaveBeenCalled()
    expect(wrapper.find('.thinking-direction').exists()).toBe(false)
    expect(api.error).not.toHaveBeenCalled()
  })

  it('領域預設展開，個別長文保留五行預覽，返回後記住收合狀態', async () => {
    const domain = { id: 7, name: '花花', description: '先觀察開花時間\n記下每週變化', desiredChange: '讓花盆持續開花'.repeat(40),
      themeColor: 'LEAF', version: 0, createdAt: '', updatedAt: '', archived: false, displayOrder: 1 }
    const { wrapper, router } = await renderForWrite('/thinking?sort=created', [domain])
    expect(wrapper.find('.thinking-direction').exists()).toBe(false)
    const entry = wrapper.get('nav a[href*="domain=7"]')
    await entry.trigger('click')
    await vi.waitFor(() => expect(wrapper.find('.thinking-direction').exists()).toBe(true))
    expect(entry.attributes('aria-current')).toBe('page')
    expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ domainId: 7, sort: 'created', page: 0 }))
    const panel = wrapper.get('.thinking-direction')
    expect(panel.text()).toContain('領域脈絡')
    expect(panel.text()).toContain('期待的改變')
    expect(wrapper.findAllComponents(ExpandableText).map(text => text.props())).toEqual([
      expect.objectContaining({ content: domain.description, lines: 5 }),
      expect.objectContaining({ content: domain.desiredChange, lines: 5 }),
    ])
    const toggle = panel.get('.thinking-direction-actions button[aria-expanded]')
    const outcome = panel.get<HTMLElement>('#domain-outcome-7')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(outcome.element.style.display).not.toBe('none')
    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    expect(outcome.element.style.display).toBe('none')
    expect(panel.get('.thinking-direction-outcome h2').text()).toBe('期待的改變')
    expect(panel.findAll('button').some(button => button.text() === '編輯領域')).toBe(true)
    router.back()
    await vi.waitFor(() => expect(wrapper.find('.thinking-direction').exists()).toBe(false))
    await entry.trigger('click')
    await vi.waitFor(() => expect(wrapper.get('.thinking-direction-actions button[aria-expanded]').attributes('aria-expanded')).toBe('false'))
    await wrapper.get('.thinking-direction-actions button[aria-expanded]').trigger('click')
    expect(wrapper.get<HTMLElement>('#domain-outcome-7').element.style.display).not.toBe('none')
  })

  it('清除搜尋與狀態時保留領域與排序', async () => {
    const { wrapper, router } = await renderForWrite('/thinking?q=生活&domain=7&status=THINKING&sort=created')
    await wrapper.findAll('button').find(button => button.text() === '清除篩選')!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ domain: '7', sort: 'created' })
    expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ keyword: '', domainId: 7, status: 'ALL', sort: 'created', page: 0 }))
  })

  it.each(['confirmation', 'request'] as const)('刪除的 %s 階段 session 改變，不繼續寫入或刷新', async stage => {
    const { wrapper, client } = await renderForWrite()
    let confirm!: (value: boolean) => void, complete!: () => void
    api.confirm.mockReturnValueOnce(new Promise(done => { confirm = done }))
    api.delete.mockReturnValueOnce(new Promise<void>(done => { complete = done }))
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    await wrapper.findAll('article button')[0]!.trigger('click')
    if (stage === 'request') {
      confirm(true); await vi.waitFor(() => expect(api.delete).toHaveBeenCalledWith(7, 1))
    }
    invalidateAuthSession()
    confirm(true)
    if (stage === 'request') complete()
    await flushPromises()
    expect(api.delete).toHaveBeenCalledTimes(stage === 'request' ? 1 : 0)
    expect(invalidate).not.toHaveBeenCalled()
  })

  it('狀態修改失敗晚於篩選變更，不在新列表顯示舊操作錯誤', async () => {
    let reject!: (reason: Error) => void
    api.info.mockReturnValueOnce(new Promise((_, fail) => { reject = fail }))
    const { wrapper, router } = await renderForWrite()
    await wrapper.findAll('article button')[1]!.trigger('click')
    await router.replace('/thinking?status=PAUSED'); await flushPromises()
    reject(new Error('舊狀態請求失敗')); await flushPromises()
    expect(api.error).not.toHaveBeenCalled()
  })
})

describe('議題列表有效頁碼', () => {
  it('刪除第二頁唯一項目後，回到第一頁並保留篩選與排序', async () => {
    let removed = false
    api.domains.mockResolvedValue([])
    api.confirm.mockResolvedValue(true)
    api.delete.mockImplementation(async () => { removed = true })
    api.list.mockImplementation(async ({ page }) => removed
      ? { content: page ? [] : [{ id: 1, title: '仍在第一頁的議題' }], totalElements: 20, totalPages: 1, page, size: 20 }
      : { content: [{ id: 21, title: '第二頁唯一的議題', rowVersion: 0 }], totalElements: 21, totalPages: 2, page, size: 20 })
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/thinking', component: { template: '<div />' } }] })
    await router.push('/thinking?page=1&q=方向&status=THINKING&sort=created')
    const cache = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } }); clients.push(cache)
    const wrapper = mount(ThinkingList, { global: {
      plugins: [router, [VueQueryPlugin, { queryClient: cache }]], stubs: {
        PageHeader: { template: '<header><slot name="actions" /></header>' },
        ThinkingIssueCard: { props: ['issue'], emits: ['delete'], template: '<article>{{ issue.title }}<button @click="$emit(\'delete\', issue)">刪除</button></article>' },
        ThinkingDomainManager: true, ThinkingEditDialog: true, ThinkingRecordDialog: true,
        AppEmptyState: { template: '<section class="empty"><slot /></section>' },
        'el-button': { template: '<button><slot /></button>' }, 'el-input': true, 'el-select': true, 'el-option': true,
        'el-skeleton': true, 'el-result': true, 'el-pagination': true,
      },
    } }); wrappers.push(wrapper)
    await vi.waitFor(() => expect(wrapper.text()).toContain('第二頁唯一的議題'))
    await wrapper.get('article button').trigger('click'); await flushPromises()
    await vi.waitFor(() => expect(router.currentRoute.value.query.page).toBeUndefined())
    expect(router.currentRoute.value.query).toMatchObject({ q: '方向', status: 'THINKING', sort: 'created' })
    await vi.waitFor(() => expect(wrapper.text()).toContain('仍在第一頁的議題'))
    expect(wrapper.find('.empty').exists()).toBe(false)
    expect(cache.getQueryData<ThinkingPage>(['thinking', 'issues', { keyword: '方向', domainId: undefined, archivedDomains: false,
      unclassified: false, status: 'THINKING', sort: 'created', page: 0, size: 20 }])?.totalElements).toBe(20)
  })
})
