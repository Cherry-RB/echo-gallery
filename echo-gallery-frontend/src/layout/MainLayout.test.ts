import { mount } from '@vue/test-utils'
import { reactive } from 'vue'
import { describe, expect, it, vi } from 'vitest'
import MainLayout from './MainLayout.vue'

const state = vi.hoisted(() => ({ route: undefined as unknown as { path: string; meta: { workspace: string } } }))
vi.mock('vue-router', () => ({ useRoute: () => state.route }))
vi.mock('../components/LeftSidebar.vue', () => ({ default: { template: '<aside />' } }))
vi.mock('../components/ThemeSwitcher.vue', () => ({ default: { template: '<span />' } }))
vi.mock('../components/QuickCreateCardDialog.vue', () => ({ default: { template: '<div class="collection-create" />' } }))
vi.mock('../components/work/WorkUseFlow.vue', () => ({ default: { template: '<div class="studio-use" />' } }))

describe('工作區外殼隔離', () => {
  it('切換路由只掛載該區的建立流程，不改寫另一分頁的偏好', async () => {
    state.route = reactive({ path: '/board/today', meta: { workspace: 'collection' } })
    const wrapper = mount(MainLayout, { global: { stubs: {
      LeftSidebar: true, ThemeSwitcher: true, RouterView: true, RouterLink: true, 'el-drawer': true,
      QuickCreateCardDialog: { template: '<div class="collection-create" />' },
      WorkUseFlow: { template: '<div class="studio-use" />' },
    } } })
    try {
      expect(wrapper.find('.collection-create').exists()).toBe(true)
      expect(wrapper.find('.studio-use').exists()).toBe(false)
      state.route.path = '/overview'; state.route.meta.workspace = 'studio'
      await wrapper.vm.$nextTick()
      expect(wrapper.find('.collection-create').exists()).toBe(false)
      expect(wrapper.find('.studio-use').exists()).toBe(true)
      state.route.path = '/board/all'; state.route.meta.workspace = 'collection'
      await wrapper.vm.$nextTick()
      expect(wrapper.find('.collection-create').exists()).toBe(true)
      expect(wrapper.find('.studio-use').exists()).toBe(false)
    } finally { wrapper.unmount() }
  })
})
