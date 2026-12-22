import { mount } from '@vue/test-utils'
import { ref } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { describe, expect, it, vi } from 'vitest'
import LeftSidebar from './LeftSidebar.vue'

vi.mock('../stores/authStore', () => ({
  useAuthStore: () => ({ isAuthenticated: ref(true), username: ref('測試帳號') }),
}))
vi.mock('./ThemeSwitcher.vue', () => ({ default: { template: '<span />' } }))

describe('側欄建卡入口與工作區一致', () => {
  it.each([
    ['/board/today', 'collection', true],
    ['/overview', 'studio', false],
    ['/goals/1', 'common', false],
    ['/issues/1', 'common', false],
    ['/board/goals', 'common', false],
  ])('%s（%s）建卡按鈕顯示=%s', async (path, workspace, visible) => {
    const router = createRouter({ history: createMemoryHistory(), routes: [
      { path, component: {}, meta: { workspace } },
    ] })
    await router.push(path)
    const wrapper = mount(LeftSidebar, { global: { plugins: [router], stubs: {
      'el-button': { emits: ['click'], template: '<button @click="$emit(\'click\')"><slot /></button>' },
      'el-radio-group': true, 'el-radio-button': true, 'el-menu': true, 'el-menu-item': true,
      'el-dropdown': true, 'el-avatar': true,
    } } })
    try {
      expect(wrapper.find('.create-card-btn').exists()).toBe(visible)
      if (visible) {
        await wrapper.get('.create-card-btn').trigger('click')
        expect(wrapper.emitted('open-quick-create')).toEqual([[]])
      } else {
        expect(wrapper.emitted('open-quick-create')).toBeUndefined()
      }
    } finally { wrapper.unmount() }
  })
})
