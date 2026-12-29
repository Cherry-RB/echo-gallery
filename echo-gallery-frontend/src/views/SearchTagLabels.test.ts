import { mount, flushPromises } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import SearchView from './SearchView.vue'

const api = vi.hoisted(() => ({ searchCards: vi.fn(), getTags: vi.fn() }))
vi.mock('../utils/api/cardApi', () => ({ cardApi: api }))
vi.mock('../utils/api/tagApi', () => ({ tagApi: api }))
const wrappers: ReturnType<typeof mount>[] = []
const clients: QueryClient[] = []

afterEach(() => {
  wrappers.splice(0).forEach(wrapper => wrapper.unmount())
  clients.splice(0).forEach(client => client.clear())
  vi.resetAllMocks()
})

async function setup() {
  api.searchCards.mockResolvedValue({ content: [], totalElements: 0, page: 0, size: 20, totalPages: 0 })
  api.getTags.mockImplementation(async (keyword: string) => ({ content: keyword === '創作'
    ? [{ id: 80, name: '創作', cardCount: 1 }]
    : keyword === '無結果' ? [] : [{ id: 35, name: '五悠', cardCount: 1 }] }))
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/search', component: SearchView }] })
  await router.push('/search')
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  clients.push(client)
  const wrapper = mount(RouterView, { global: {
    plugins: [router, [VueQueryPlugin, { queryClient: client }]],
    stubs: {
      AppEmptyState: true, CardItem: true,
      'el-form': { template: '<form><slot /></form>' },
      'el-button': { template: '<button><slot /></button>' },
      'el-input': { props: ['modelValue'], emits: ['update:modelValue'], template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
      'el-popover': { template: '<div><slot name="reference" /><slot /></div>' },
      'el-tag': { props: { closable: Boolean }, emits: ['close'], template: '<span><slot /><button v-if="closable" class="remove-tag" @click="$emit(\'close\')">移除</button></span>' },
      'el-radio-group': { props: ['modelValue'], emits: ['update:modelValue'], template: '<select aria-label="多個標籤的比對方式" :value="modelValue" @change="$emit(\'update:modelValue\', $event.target.value)"><option value="OR">OR</option><option value="AND">AND</option></select>' },
      'el-radio-button': true, 'el-select': true, 'el-option': true, 'el-checkbox': true,
      'el-input-number': true, 'el-icon': true, 'el-skeleton': true, 'el-result': true, 'el-pagination': true,
    },
  } })
  wrappers.push(wrapper)
  await flushPromises()
  const searchTags = async (keyword: string) => {
    await wrapper.get('input[placeholder="搜尋既有標籤…"]').setValue(keyword)
    if (keyword === '') {
      await vi.waitFor(() => expect(wrapper.get('.popover-tags-list').text()).toContain('#五悠'))
    } else {
      await vi.waitFor(() => expect(api.getTags).toHaveBeenLastCalledWith(keyword))
    }
    await flushPromises()
  }
  const selectTag = async () => {
    await wrapper.get('.clickable-filter-tag').trigger('click')
    await flushPromises()
  }
  const apply = async () => {
    await wrapper.get('form').trigger('submit')
    await flushPromises()
  }
  return { wrapper, client, searchTags, selectTag, apply }
}

describe('搜尋頁已選標籤名稱', () => {
  it('替換選項後保留名稱，AND 與 OR 查詢仍傳送已選 ID', async () => {
    const { wrapper, searchTags, selectTag, apply } = await setup()
    await selectTag()
    await searchTags('創作')
    await selectTag()
    expect(wrapper.get('.picker-control').text()).toContain('#五悠')
    await wrapper.get('select[aria-label="多個標籤的比對方式"]').setValue('AND')
    await apply()
    expect(wrapper.get('.result-filter-status').text()).toContain('標籤：#五悠 ＋ #創作')
    expect(api.searchCards).toHaveBeenLastCalledWith(expect.objectContaining({ tagIds: [35, 80], tagMode: 'AND' }))
    await searchTags('無結果')
    expect(wrapper.get('.picker-control').text()).toContain('#五悠')
    expect(wrapper.get('.picker-control').text()).toContain('#創作')
    await wrapper.get('select[aria-label="多個標籤的比對方式"]').setValue('OR')
    await apply()
    expect(api.searchCards).toHaveBeenLastCalledWith(expect.objectContaining({ tagIds: [35, 80], tagMode: 'OR' }))
    await searchTags('')
    expect(wrapper.get('.result-filter-status').text()).toContain('標籤：#五悠／#創作')
    expect(api.getTags.mock.calls.map(call => call[0])).toEqual(['', '創作', '無結果'])
  })

  it('移除草稿標籤時，尚未套用的摘要仍保留原名稱', async () => {
    const { wrapper, searchTags, selectTag, apply } = await setup()
    await selectTag()
    await searchTags('創作')
    await selectTag()
    await apply()
    await wrapper.findAll('.remove-tag')[0]!.trigger('click')
    expect(wrapper.get('.picker-control').text()).not.toContain('#五悠')
    expect(wrapper.get('.result-filter-status').text()).toContain('標籤：#五悠／#創作')
    await apply()
    expect(wrapper.get('.result-filter-status').text()).not.toContain('#五悠')
    expect(api.searchCards).toHaveBeenLastCalledWith(expect.objectContaining({ tagIds: [80] }))
  })

  it('重新載入及失敗期間保留名稱，同一標籤的新名稱能更新', async () => {
    const { wrapper, client, searchTags, selectTag, apply } = await setup()
    await selectTag()
    await apply()
    let finish!: (value: { content: { id: number; name: string; cardCount: number }[] }) => void
    api.getTags.mockImplementationOnce(() => new Promise(resolve => { finish = resolve }))
    const reload = client.invalidateQueries({ queryKey: ['tags', 'search', ''] })
    await flushPromises()
    expect(wrapper.get('.picker-control').text()).toContain('#五悠')
    finish({ content: [{ id: 35, name: '五悠新名稱', cardCount: 1 }] })
    await reload
    await flushPromises()
    expect(wrapper.get('.picker-control').text()).toContain('#五悠新名稱')
    expect(wrapper.get('.result-filter-status').text()).toContain('#五悠新名稱')
    api.getTags.mockRejectedValueOnce(new Error('標籤查詢失敗'))
    await searchTags('失敗')
    expect(wrapper.get('.picker-control').text()).toContain('#五悠新名稱')
    expect(wrapper.get('.result-filter-status').text()).toContain('#五悠新名稱')
  })
})
