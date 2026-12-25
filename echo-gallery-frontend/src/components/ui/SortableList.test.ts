import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import SortableList from './SortableList.vue'
import { nextTick } from 'vue'

const items = [{ id: 1, name: '閱讀' }, { id: 2, name: '寫作' }, { id: 3, name: '生活' }]
const render = (disabled = false) => mount(SortableList, {
  props: { items, disabled, label: '排序', itemLabel: (item: { id: number }) => String(item.id) },
})
async function pointer(element: Element, type: string, clientY = 0) {
  const event = new MouseEvent(type, { button: 0, clientY, bubbles: true, cancelable: true })
  Object.defineProperty(event, 'pointerId', { value: 1 })
  element.dispatchEvent(event)
  await nextTick()
}

describe('共用把手排序', () => {
  it('使用方向鍵排序且保留第一項與最後一項邊界', async () => {
    const wrapper = render(), buttons = wrapper.findAll('.sortable-handle')
    await buttons[0]!.trigger('keydown', { key: 'ArrowUp' })
    expect(wrapper.emitted('reorder')).toBeUndefined()
    await buttons[0]!.trigger('keydown', { key: 'ArrowDown' })
    expect(wrapper.emitted('reorder')).toEqual([[[2, 1, 3]]])
    expect(wrapper.get('[role="status"]').text()).toContain('第 2 項')
    wrapper.unmount()
  })

  it('按住把手拖曳後顯示插入位置，放開才送出順序', async () => {
    const wrapper = render(), rows = wrapper.findAll('.sortable-row'), button = wrapper.get('.sortable-handle')
    rows.forEach((row, index) => vi.spyOn(row.element, 'getBoundingClientRect').mockReturnValue({ top: index * 50, height: 50 } as DOMRect))
    await pointer(button.element, 'pointerdown', 10)
    await pointer(button.element, 'pointermove', 149)
    expect(wrapper.find('.drop-after').exists()).toBe(true)
    expect(wrapper.emitted('reorder')).toBeUndefined()
    await pointer(button.element, 'pointerup', 149)
    expect(wrapper.emitted('reorder')).toEqual([[[2, 3, 1]]])
    wrapper.unmount()
  })

  it('取消拖曳與儲存中不會提交排序', async () => {
    const wrapper = render(), button = wrapper.get('.sortable-handle')
    await pointer(button.element, 'pointerdown')
    await pointer(button.element, 'pointermove', 100)
    await pointer(button.element, 'pointercancel')
    await pointer(button.element, 'pointerup')
    expect(wrapper.emitted('reorder')).toBeUndefined()
    await wrapper.setProps({ disabled: true })
    await button.trigger('keydown', { key: 'ArrowDown' })
    expect(wrapper.emitted('reorder')).toBeUndefined()
    expect(button.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })
})
