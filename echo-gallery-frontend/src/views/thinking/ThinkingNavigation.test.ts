import { mount, flushPromises } from '@vue/test-utils'
import { defineComponent, h } from 'vue'
import { createMemoryHistory, createRouter, RouterView, useRouter } from 'vue-router'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ThinkingList from './ThinkingList.vue'
import { markThinkingListUpdated } from '../../utils/thinkingListState'

const api = vi.hoisted(() => ({ list: vi.fn(), domains: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
afterEach(() => {
  wrappers.splice(0).forEach(wrapper => wrapper.unmount())
  clients.splice(0).forEach(client => client.clear())
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

async function renderNavigation() {
  const scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  const scrollIntoView = vi.fn()
  vi.stubGlobal('scrollY', 450)
  Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { configurable: true, value: scrollIntoView })
  api.list.mockResolvedValue({ content: [{ id: 7, title: '原議題' }], page: 2, totalPages: 4, totalElements: 65, size: 20 })
  api.domains.mockResolvedValue(Array.from({ length: 6 }, (_, index) => ({
    id: index + 1, name: `領域${index + 1}`, archived: false, description: '', desiredChange: '',
  })))
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } })
  clients.push(client)
  const detail = defineComponent({ setup() {
    const router = useRouter()
    return () => h('section', [
      h('button', { class: 'save', onClick: () => markThinkingListUpdated(client) }, '儲存成功'),
      h('button', { class: 'back', onClick: () => router.back() }, '返回'),
    ])
  } })
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/thinking', name: 'ThinkingList', component: ThinkingList },
    { path: '/thinking/:id', name: 'ThinkingDetail', component: detail },
  ] })
  await router.push('/thinking?domain=6&q=原&status=THINKING&sort=updated&page=2')
  const wrapper = mount(RouterView, { global: {
    plugins: [router, [VueQueryPlugin, { queryClient: client }]],
    stubs: {
      PageHeader: true, DetailBackToTop: true, AppEmptyState: true,
      ThinkingIssueCard: { props: ['issue'], emits: ['open'], template: '<button class="open-issue" @click="$emit(\'open\', issue.id)">開啟</button>' },
      ThinkingEditDialog: true, ThinkingRecordDialog: true, ThinkingDomainManager: true,
      'el-button': { template: '<button><slot /></button>' }, 'el-input': true,
      'el-select': true, 'el-option': true, 'el-pagination': true, 'el-skeleton': true,
      'el-tooltip': true, 'el-result': true,
    },
  } })
  wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.find('.open-issue').exists()).toBe(true))
  await wrapper.findAll('nav button').find(button => button.text() === '顯示所有領域')!.trigger('click')
  expect(wrapper.find('nav a[href*="domain=5"]').exists()).toBe(true)
  await wrapper.get('.open-issue').trigger('click')
  await vi.waitFor(() => expect(wrapper.find('.back').exists()).toBe(true))
  return { wrapper, router, scroll, scrollIntoView }
}

describe('議題列表與詳情往返', () => {
  it('純閱讀返回保留領域展開、篩選、頁碼和捲動位置', async () => {
    const { wrapper, router, scroll } = await renderNavigation()
    await wrapper.get('.back').trigger('click')
    await vi.waitFor(() => expect(wrapper.find('.open-issue').exists()).toBe(true))
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ domain: '6', q: '原', status: 'THINKING', sort: 'updated', page: '2' })
    expect(wrapper.find('nav a[href*="domain=5"]').exists()).toBe(true)
    expect(wrapper.get('nav a[href*="domain=6"]').attributes('aria-current')).toBe('page')
    expect(scroll).toHaveBeenCalledWith({ top: 450 })
  })

  it('成功儲存返回第一頁，保留展開、領域與篩選，並捲到結果區', async () => {
    const { wrapper, router, scrollIntoView } = await renderNavigation()
    await wrapper.get('.save').trigger('click')
    await wrapper.get('.back').trigger('click')
    await vi.waitFor(() => expect(wrapper.find('.open-issue').exists()).toBe(true))
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ domain: '6', q: '原', status: 'THINKING', sort: 'updated' })
    expect(wrapper.find('nav a[href*="domain=5"]').exists()).toBe(true)
    expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({ domainId: 6, keyword: '原', status: 'THINKING', page: 0 }))
    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'start' })
  })
})
