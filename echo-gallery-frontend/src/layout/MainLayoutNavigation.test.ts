import { flushPromises, mount } from '@vue/test-utils'
import { computed, nextTick, ref } from 'vue'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import MainLayout from './MainLayout.vue'

const confirmDiscard = vi.hoisted(() => vi.fn())
const createPending = ref(false)
const createCard = vi.fn()
vi.mock('../utils/useCardStatus', () => ({ useCardStatus: () => ({ handleCreateCard: createCard, isCreatePending: createPending }) }))
vi.mock('../utils/composables/useTags', () => ({ useTags: () => ({
  tagPopoverVisible: ref(false), tagSearchQuery: ref(''), filteredExistingTags: computed(() => []),
  handleToggleSelectTag: vi.fn(), handleCloseTag: vi.fn(), handleConfirmAddTag: vi.fn(),
}) }))
vi.mock('element-plus', async importOriginal => ({
  ...await importOriginal<typeof import('element-plus')>(),
  ElMessageBox: { confirm: confirmDiscard },
  ElMessage: { success: vi.fn(), error: vi.fn() },
}))
vi.mock('../components/LeftSidebar.vue', () => ({ default: {
  emits: ['open-quick-create'], template: '<button class="open-card" @click="$emit(\'open-quick-create\')">新建卡片</button>',
} }))
vi.mock('../components/ThemeSwitcher.vue', () => ({ default: { template: '<span />' } }))
vi.mock('../components/work/WorkUseFlow.vue', () => ({ default: { template: '<span />' } }))

async function mountLayout() {
  const router = createRouter({ history: createMemoryHistory(), routes: [{
    path: '/', component: MainLayout, children: [
      { path: 'overview', component: { template: '<p>探索總覽</p>' }, meta: { workspace: 'studio' } },
      { path: 'board/today', component: { template: '<p>今日回流</p>' }, meta: { workspace: 'collection' } },
    ],
  }] })
  await router.push('/overview')
  await router.push('/board/today')
  const wrapper = mount(RouterView, { global: { plugins: [router], stubs: {
    AppDialog: { props: ['modelValue'], template: '<section v-if="modelValue" class="card-dialog"><slot /><footer><slot name="footer" /></footer></section>' },
    'el-drawer': true,
    'el-form': { methods: { validate: async () => true }, template: '<form><slot /></form>' },
    'el-form-item': { template: '<label><slot /></label>' },
    'el-input': { props: ['modelValue'], emits: ['update:modelValue'], template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
    'el-button': { props: ['disabled'], emits: ['click'], template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>' },
    'el-radio-group': { template: '<div><slot /></div>' },
    'el-radio-button': true, 'el-input-number': true, 'el-checkbox': true, 'el-popover': true,
    'el-icon': true, 'el-tag': true, TagSelection: true,
  } } })
  await flushPromises()
  await wrapper.get('.open-card').trigger('click')
  return { router, wrapper }
}

describe('快速建卡跨工作區離頁保護', () => {
  beforeEach(() => { vi.clearAllMocks(); createPending.value = false })

  it('瀏覽器返回時取消放棄，保留路由與輸入；確認放棄才離開且不會自動重開', async () => {
    const { router, wrapper } = await mountLayout()
    try {
      await wrapper.get('.card-dialog input').setValue('還沒儲存的卡片')
      confirmDiscard.mockRejectedValueOnce('cancel')
      router.back()
      await vi.waitFor(() => expect(confirmDiscard).toHaveBeenCalledOnce())
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/board/today')
      expect((wrapper.get('.card-dialog input').element as HTMLInputElement).value).toBe('還沒儲存的卡片')
      confirmDiscard.mockResolvedValueOnce('confirm')
      await router.push('/overview')
      expect(router.currentRoute.value.path).toBe('/overview')
      expect(wrapper.find('.card-dialog').exists()).toBe(false)
      await router.push('/board/today')
      await nextTick()
      expect(wrapper.find('.card-dialog').exists()).toBe(false)
    } finally { wrapper.unmount() }
  })

  it('提交中阻止跨區離開，不開啟放棄確認也不清除輸入', async () => {
    const { router, wrapper } = await mountLayout()
    try {
      await wrapper.get('.card-dialog input').setValue('正在提交的卡片')
      createPending.value = true
      await nextTick()
      await router.push('/overview')
      expect(router.currentRoute.value.path).toBe('/board/today')
      expect(confirmDiscard).not.toHaveBeenCalled()
      expect((wrapper.get('.card-dialog input').element as HTMLInputElement).value).toBe('正在提交的卡片')
    } finally { wrapper.unmount() }
  })

  it('已建立的卡片離頁不再詢問放棄，返回收藏時保持彈窗關閉', async () => {
    createCard.mockImplementation((_request, options) => options.onSuccess({ id: '7' }))
    const { router, wrapper } = await mountLayout()
    try {
      await wrapper.get('.card-dialog input').setValue('已建立的卡片')
      await wrapper.findAll('button').find(button => button.text() === '建立卡片')!.trigger('click')
      await flushPromises()
      expect(createCard).toHaveBeenCalledOnce()
      await router.push('/overview')
      expect(router.currentRoute.value.path).toBe('/overview')
      expect(confirmDiscard).not.toHaveBeenCalled()
      await router.push('/board/today')
      await nextTick()
      expect(wrapper.find('.card-dialog').exists()).toBe(false)
    } finally { wrapper.unmount() }
  })

  it('空白表單離開工作區不要求放棄確認', async () => {
    const { router, wrapper } = await mountLayout()
    try {
      await router.push('/overview')
      expect(router.currentRoute.value.path).toBe('/overview')
      expect(confirmDiscard).not.toHaveBeenCalled()
    } finally { wrapper.unmount() }
  })
})
