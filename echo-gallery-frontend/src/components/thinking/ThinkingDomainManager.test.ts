import { mount, flushPromises } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ThinkingDomainManager from './ThinkingDomainManager.vue'
import { invalidateAuthSession } from '../../utils/authSession'

const api = vi.hoisted(() => ({ domains: vi.fn(), saveDomain: vi.fn(), deleteDomain: vi.fn(), confirm: vi.fn() }))
vi.mock('../../utils/api/thinkingApi', () => ({ thinkingApi: api }))
vi.mock('../../composables/useDialogNavigationGuard', () => ({ useDialogNavigationGuard: vi.fn() }))
vi.mock('element-plus', async original => ({ ...await original<typeof import('element-plus')>(), ElMessageBox: { confirm: api.confirm } }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
const domain = { id: 7, name: '原領域', description: '', desiredChange: '', themeColor: 'LEAF', version: 2 }

async function render() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }); clients.push(client)
  const wrapper = mount(ThinkingDomainManager, { props: { modelValue: true }, global: {
    plugins: [[VueQueryPlugin, { queryClient: client }]], stubs: {
      AppDialog: { template: '<section><slot /><footer><slot name="footer" :request-close="() => {}" /></footer></section>' },
      'el-button': { props: ['disabled'], template: '<button type="button" :disabled="disabled"><slot /></button>' },
      'el-input': { props: ['modelValue'], emits: ['update:modelValue'],
        template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
      'el-form': { template: '<form><slot /></form>' }, 'el-form-item': { template: '<label><slot /></label>' },
      'el-alert': { props: ['title'], template: '<p>{{ title }}<slot /></p>' },
      'el-select': true, 'el-option': true, 'el-skeleton': true,
    },
  } }); wrappers.push(wrapper)
  await vi.waitFor(() => expect(wrapper.find('.domain-row').exists()).toBe(true))
  return { wrapper, client }
}

beforeEach(() => { api.domains.mockResolvedValue([domain]); api.confirm.mockResolvedValue(true) })
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); clients.splice(0).forEach(c => c.clear()); vi.resetAllMocks() })

describe('領域寫入的登入與操作邊界', () => {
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
