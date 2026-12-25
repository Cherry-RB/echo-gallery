import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ThinkingDomainManager from './ThinkingDomainManager.vue'
import { invalidateAuthSession } from '../../utils/authSession'

const api = vi.hoisted(() => ({ domains: vi.fn(), saveDomain: vi.fn(), deleteDomain: vi.fn(), archiveDomain: vi.fn(), orderDomains: vi.fn(), confirm: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('../../composables/useDialogNavigationGuard', () => ({ useDialogNavigationGuard: vi.fn() }))
vi.mock('element-plus', async original => ({ ...await original<typeof import('element-plus')>(), ElMessageBox: { confirm: api.confirm } }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
const domain = { id: 7, name: '原領域', description: '', desiredChange: '', themeColor: 'LEAF', version: 2, archived: false, displayOrder: 1 }

async function render(path = '/thinking', archived = false) {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/thinking', component: { template: '<div />' } }] })
  await router.push(path)
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }); clients.push(client)
  const wrapper = mount(ThinkingDomainManager, { props: { modelValue: true, initialArchived: archived }, global: {
    plugins: [router, [VueQueryPlugin, { queryClient: client }]], stubs: {
      AppDialog: { template: '<section><slot /><footer><slot name="footer" :request-close="() => {}" /></footer></section>' },
      'el-button': { props: ['disabled'], template: '<button type="button" :disabled="disabled"><slot /></button>' },
      'el-input': { props: ['modelValue'], emits: ['update:modelValue'],
        template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
      'el-form': { template: '<form><slot /></form>' }, 'el-form-item': { template: '<label><slot /></label>' },
      'el-alert': { props: ['title'], template: '<p>{{ title }}<slot /></p>' },
      'el-select': true, 'el-option': true, 'el-skeleton': true,
      'el-radio-group': true, 'el-radio-button': true,
      'el-dropdown': { emits: ['command'], template: '<div><button class="delete-domain" @click="$emit(\'command\', \'delete\')">刪除</button><slot /></div>' },
      'el-dropdown-menu': true, 'el-dropdown-item': true,
    },
  } }); wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.find('.domain-row').exists()).toBe(true))
  return { wrapper, client, router }
}

beforeEach(() => { api.domains.mockResolvedValue([domain]); api.confirm.mockResolvedValue(true) })
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

describe('領域寫入的登入與操作邊界', () => {
  it.each([false, true])('領域封存狀態為 %s 時，確認後才保存且連點不會重複送出', async archived => {
    api.domains.mockResolvedValue([{ ...domain, archived }])
    let confirm!: (value: boolean) => void
    api.confirm.mockReturnValueOnce(new Promise(resolve => { confirm = resolve }))
    api.archiveDomain.mockResolvedValueOnce({ ...domain, archived: !archived, version: 3 })
    const { wrapper } = await render('/thinking', archived)
    const button = wrapper.findAll('button').find(button => button.text() === (archived ? '恢復使用' : '封存'))!
    await button.trigger('click'); await button.trigger('click')
    expect(api.confirm).toHaveBeenCalledTimes(1)
    expect(api.confirm).toHaveBeenCalledWith(expect.stringContaining('原領域'), archived ? '恢復使用' : '封存領域',
      { confirmButtonText: archived ? '恢復使用' : '封存領域', cancelButtonText: '取消' })
    expect(api.archiveDomain).not.toHaveBeenCalled()
    confirm(true); await flushPromises()
    expect(api.archiveDomain).toHaveBeenCalledExactlyOnceWith(7, !archived, 2)
  })

  it.each([false, true])('領域封存狀態為 %s 時，取消不保存或刷新', async archived => {
    api.domains.mockResolvedValue([{ ...domain, archived }])
    api.confirm.mockRejectedValueOnce('cancel')
    const { wrapper, client } = await render('/thinking', archived)
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    await wrapper.findAll('button').find(button => button.text() === (archived ? '恢復使用' : '封存'))!.trigger('click')
    await flushPromises()
    expect(api.archiveDomain).not.toHaveBeenCalled()
    expect(invalidate).not.toHaveBeenCalled()
    expect(wrapper.get('.domain-name').attributes('disabled')).toBeUndefined()
  })

  it.each(['session', 'close'] as const)('確認封存期間 %s 改變，不送出已失效的操作', async change => {
    let confirm!: (value: boolean) => void
    api.confirm.mockReturnValueOnce(new Promise(resolve => { confirm = resolve }))
    const { wrapper } = await render()
    await wrapper.findAll('button').find(button => button.text() === '封存')!.trigger('click')
    if (change === 'session') invalidateAuthSession()
    else await wrapper.setProps({ modelValue: false })
    confirm(true); await flushPromises()
    expect(api.archiveDomain).not.toHaveBeenCalled()
  })

  it('封存目前領域切換至封存分類，還原後回到同一領域', async () => {
    const { wrapper, client, router } = await render('/thinking?domain=7&q=閱讀')
    const archived = { ...domain, archived: true, version: 3 }
    api.archiveDomain.mockResolvedValueOnce(archived)
    api.domains.mockResolvedValue([archived])
    await wrapper.findAll('button').find(button => button.text() === '封存')!.trigger('click')
    await vi.waitFor(() => expect(router.currentRoute.value.query).toEqual({ domain: 'archived', archivedDomain: '7', q: '閱讀' }))
    expect(api.archiveDomain).toHaveBeenCalledExactlyOnceWith(7, true, 2)
    expect(wrapper.find('.domain-row').exists()).toBe(false)
    wrapper.getComponent({ name: 'ElRadioGroup' }).vm.$emit('update:modelValue', true)
    await flushPromises()
    api.archiveDomain.mockResolvedValueOnce({ ...domain, version: 4 })
    api.domains.mockResolvedValue([{ ...domain, version: 4 }])
    await wrapper.findAll('button').find(button => button.text() === '恢復使用')!.trigger('click')
    await vi.waitFor(() => expect(router.currentRoute.value.query).toEqual({ domain: '7', q: '閱讀' }))
    expect(api.archiveDomain).toHaveBeenLastCalledWith(7, false, 3)
    expect(client.getQueryData(['thinking', 'domains'])).toEqual([{ ...domain, version: 4 }])
  })

  it('刪除目前領域後先移除領域與分頁條件，再刷新資料', async () => {
    api.deleteDomain.mockResolvedValueOnce(undefined)
    const { wrapper, client, router } = await render('/thinking?domain=7&page=2&q=閱讀&status=THINKING&sort=created')
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    invalidate.mockImplementation(async () => {
      expect(router.currentRoute.value.query).toEqual({ q: '閱讀', status: 'THINKING', sort: 'created' })
    })
    await wrapper.findAll('button').find(button => button.text() === '刪除')!.trigger('click')
    await flushPromises()
    expect(api.deleteDomain).toHaveBeenCalledExactlyOnceWith(7, 2)
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ['thinking'] })
  })

  it('刪除其他領域時保留目前領域篩選', async () => {
    api.deleteDomain.mockResolvedValueOnce(undefined)
    const { wrapper, router } = await render('/thinking?domain=8&page=2')
    await wrapper.findAll('button').find(button => button.text() === '刪除')!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ domain: '8', page: '2' })
  })
  it('在清單子流程儲存時保留既有識別色，並回到領域清單', async () => {
    api.saveDomain.mockResolvedValue(domain)
    const { wrapper } = await render()
    await wrapper.get('.domain-name').trigger('click')
    expect(wrapper.text()).not.toContain('識別色')
    expect(wrapper.get('footer').text()).toContain('返回清單')
    await wrapper.get('input').setValue('新領域名稱')
    await wrapper.findAll('button').find(button => button.text() === '儲存領域')!.trigger('click')
    await flushPromises()
    expect(api.saveDomain).toHaveBeenCalledExactlyOnceWith({
      name: '新領域名稱', description: '', desiredChange: '', themeColor: domain.themeColor, expectedVersion: domain.version,
    }, domain.id)
    expect(wrapper.find('.domain-row').exists()).toBe(true)
  })

  it('刪除確認期間 session 改變，不送出舊領域的刪除', async () => {
    let resolve!: (value: boolean) => void
    api.confirm.mockReturnValueOnce(new Promise(done => { resolve = done }))
    const { wrapper } = await render()
    await wrapper.findAll('button').find(button => button.text() === '刪除')!.trigger('click')
    invalidateAuthSession()
    resolve(true); await flushPromises()
    expect(api.deleteDomain).not.toHaveBeenCalled()
  })

  it.each(['save', 'delete'] as const)('%s 回應完成前 session 改變，不刷新另一個 session 的資料', async action => {
    let resolve!: (value: unknown) => void
    const write = action === 'save' ? api.saveDomain : api.deleteDomain
    write.mockReturnValueOnce(new Promise(done => { resolve = done }))
    const { wrapper, client } = await render()
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    if (action === 'save') {
      await wrapper.get('.domain-name').trigger('click')
      await wrapper.findAll('input')[0]!.setValue('舊 session 修改')
    }
    await wrapper.findAll('button').find(button => button.text() === (action === 'save' ? '儲存領域' : '刪除'))!.trigger('click')
    await vi.waitFor(() => expect(write).toHaveBeenCalledTimes(1))
    invalidateAuthSession(); client.clear()
    resolve(domain); await flushPromises()
    expect(invalidate).not.toHaveBeenCalled()
  })

  it('正常刪除維持原領域與版本，確認期間連點只執行一次', async () => {
    let resolve!: (value: boolean) => void
    api.confirm.mockReturnValueOnce(new Promise(done => { resolve = done }))
    api.deleteDomain.mockResolvedValueOnce(undefined)
    const { wrapper, client } = await render()
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    const button = wrapper.findAll('button').find(button => button.text() === '刪除')!
    await button.trigger('click'); await button.trigger('click')
    resolve(true); await flushPromises()
    expect(api.confirm).toHaveBeenCalledTimes(1)
    expect(api.deleteDomain).toHaveBeenCalledExactlyOnceWith(7, 2)
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ['thinking'] })
  })
})
