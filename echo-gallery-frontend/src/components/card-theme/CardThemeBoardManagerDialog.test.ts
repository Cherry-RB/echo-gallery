import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CardThemeBoardManagerDialog from './CardThemeBoardManagerDialog.vue'
import SortableList from '../ui/SortableList.vue'
import type { CardThemeBoard } from '../../types/cardThemeBoard'

const api = vi.hoisted(() => ({ getAll: vi.fn(), reorder: vi.fn(), getTags: vi.fn(), error: vi.fn() }))
vi.mock('../../utils/api/cardThemeBoardApi', () => ({ cardThemeBoardApi: api }))
vi.mock('../../utils/api/tagApi', () => ({ tagApi: { getTags: api.getTags } }))
vi.mock('element-plus', async original => ({ ...await original<typeof import('element-plus')>(), ElMessage: { error: api.error } }))
const themes: CardThemeBoard[] = [1, 2].map(id => ({ id, name: '主題 ' + id, tagMode: 'OR', isDefault: id === 1,
  displayOrder: id, tags: [{ id, name: '標籤 ' + id }], createdAt: '', updatedAt: '' }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
afterEach(() => { wrappers.splice(0).forEach(wrapper => wrapper.unmount()); clients.splice(0).forEach(client => client.clear()); vi.resetAllMocks() })

async function render() {
  api.getAll.mockResolvedValue(themes)
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }); clients.push(client)
  const wrapper = mount(CardThemeBoardManagerDialog, { props: { modelValue: true }, global: {
    plugins: [[VueQueryPlugin, { queryClient: client }]], stubs: {
      AppDialog: { props: ['busy'], template: '<section :data-busy="busy"><slot /><footer><slot name="footer" :request-close="() => {}" /></footer></section>' },
      'el-button': { props: ['disabled'], template: '<button :disabled="disabled"><slot /></button>' },
      'el-tag': { template: '<span><slot /></span>' },
      'el-dropdown': { emits: ['command'], template: '<div><button class="move-down" @click="$emit(\'command\', \'move-down\')">下移</button><slot /></div>' },
      'el-dropdown-menu': true, 'el-dropdown-item': true, 'el-form': true, 'el-form-item': true,
      'el-input': true, 'el-checkbox': true, 'el-radio-group': true, 'el-radio-button': true,
    },
  } }); wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.findAll('.sortable-handle')).toHaveLength(2))
  return wrapper
}

describe('主題看板共用排序', () => {
  it('把手與下移操作共用排序元件與 API，預設主題與標籤保持不變', async () => {
    const wrapper = await render()
    api.reorder.mockResolvedValueOnce([themes[1], themes[0]])
    api.getAll.mockResolvedValueOnce([themes[1], themes[0]])
    await wrapper.get('.sortable-handle').trigger('keydown', { key: 'ArrowDown' }); await flushPromises()
    expect(api.reorder).toHaveBeenCalledExactlyOnceWith([2, 1])
    expect(wrapper.findComponent(SortableList).exists()).toBe(true)
    expect(wrapper.findAll('.theme-row').map(row => row.get('strong').text())).toEqual(['主題 2', '主題 1'])
    expect(wrapper.findAll('.theme-row')[1]!.text()).toContain('預設')
    expect(wrapper.findAll('.theme-row')[1]!.text()).toContain('標籤 1')
    api.reorder.mockResolvedValueOnce(themes); api.getAll.mockResolvedValueOnce(themes)
    await wrapper.get('.move-down').trigger('click'); await flushPromises()
    expect(api.reorder).toHaveBeenLastCalledWith([1, 2])
  })

  it('保存失敗還原畫面順序', async () => {
    const wrapper = await render()
    api.reorder.mockRejectedValueOnce(new Error('離線'))
    await wrapper.get('.sortable-handle').trigger('keydown', { key: 'ArrowDown' }); await flushPromises()
    expect(wrapper.findAll('.theme-row').map(row => row.get('strong').text())).toEqual(['主題 1', '主題 2'])
    expect(api.error).toHaveBeenCalledTimes(1)
  })
})
