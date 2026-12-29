import { mount, flushPromises } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import SearchView from './SearchView.vue'

const api = vi.hoisted(() => ({ searchCards: vi.fn(), getTags: vi.fn() }))
vi.mock('../utils/api/cardApi', () => ({ cardApi: api }))
vi.mock('../utils/api/tagApi', () => ({ tagApi: api }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

describe('統計入口套用收藏搜尋條件', () => {
  it('初次請求即帶入統計條件，切換入口及清除後不殘留前一次條件', async () => {
    api.searchCards.mockResolvedValue({ content: [], totalElements: 0, page: 0, size: 20, totalPages: 0 })
    api.getTags.mockResolvedValue({ content: [] })
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/search', component: SearchView }] })
    await router.push('/search?archiveStatus=ACTIVE&minSnoozeCount=3&maxSnoozeCount=5')
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } }); clients.push(client)
    const wrapper = mount(RouterView, { global: { plugins: [router, [VueQueryPlugin, { queryClient: client }]], stubs: {
      AppEmptyState: true, CardItem: true, 'el-form': { template: '<form><slot /></form>' },
      'el-button': { template: '<button><slot /></button>' }, 'el-input': true, 'el-select': true, 'el-option': true,
      'el-popover': true, 'el-checkbox': true, 'el-input-number': true, 'el-radio-group': true, 'el-radio-button': true,
      'el-tag': { template: '<span><slot /></span>' }, 'el-icon': true,
      'el-skeleton': true, 'el-result': true, 'el-pagination': true,
    } } })
    wrappers.push(wrapper)
    await flushPromises()
    expect(api.searchCards.mock.calls[0]![0]).toMatchObject({ minSnoozeCount: 3, maxSnoozeCount: 5, archiveStatus: 'ACTIVE' })
    expect(wrapper.text()).toContain('連續延後：3～5 次')
    await router.push('/search?archiveStatus=ACTIVE&recurrenceStatus=PAUSED')
    await flushPromises()
    expect(api.searchCards).toHaveBeenLastCalledWith(expect.objectContaining({ recurrenceStatus: 'PAUSED', minSnoozeCount: undefined }))
    await router.push('/search?forecastDate=2026-12-30')
    await flushPromises()
    expect(wrapper.text()).toContain('預定回流日期：2026-12-30')
    await wrapper.findAll('button').find(button => button.text() === '清除條件，查詢全部未封存卡片')!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({})
    expect(api.searchCards.mock.calls.at(-1)![0].forecastDate).toBeUndefined()
    expect(api.searchCards.mock.calls.at(-1)![0].archiveStatus).toBe('ACTIVE')
  })
})
