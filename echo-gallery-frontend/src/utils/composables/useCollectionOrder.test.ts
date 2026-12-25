import { ref } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useCollectionOrder } from './useCollectionOrder'
import { invalidateAuthSession } from '../authSession'

const message = vi.hoisted(() => ({ error: vi.fn() }))
vi.mock('element-plus', () => ({ ElMessage: message }))
afterEach(() => vi.clearAllMocks())

function render(save = vi.fn(async (items: { id: number }[]) => items), refresh = vi.fn(async () => undefined)) {
  const source = ref([{ id: 1 }, { id: 2 }, { id: 3 }])
  let order!: ReturnType<typeof useCollectionOrder<{ id: number }>>
  const wrapper = mount({ setup() { order = useCollectionOrder(() => source.value, save, refresh); return () => null } })
  return { wrapper, source, save, refresh, order }
}

describe('共用排序保存', () => {
  it('拖曳與上移下移使用相同保存流程，隱藏項目保留位置', async () => {
    const { wrapper, order, save } = render()
    await order.reorder([3, 1])
    expect(save).toHaveBeenLastCalledWith([{ id: 3 }, { id: 2 }, { id: 1 }])
    await order.move(0, 1)
    expect(save).toHaveBeenLastCalledWith([{ id: 2 }, { id: 3 }, { id: 1 }])
    wrapper.unmount()
  })

  it('儲存失敗恢復原順序；刷新失敗仍保留已儲存順序', async () => {
    const { wrapper, order, save, refresh } = render()
    save.mockRejectedValueOnce(new Error('離線'))
    await order.reorder([2, 1, 3])
    expect(order.ordered.value.map(item => item.id)).toEqual([1, 2, 3])
    expect(message.error).toHaveBeenCalledTimes(1)
    refresh.mockRejectedValueOnce(new Error('讀取失敗'))
    await order.reorder([2, 1, 3])
    expect(order.ordered.value.map(item => item.id)).toEqual([2, 1, 3])
    wrapper.unmount()
  })

  it('儲存期間不重複提交，登入切換後不發布舊回應', async () => {
    let finish!: (items: { id: number }[]) => void
    const save = vi.fn((_items: { id: number }[]) => new Promise<{ id: number }[]>(resolve => { finish = resolve }))
    const { wrapper, source, order, refresh } = render(save)
    const pending = order.reorder([2, 1, 3])
    await order.reorder([3, 1, 2])
    expect(save).toHaveBeenCalledTimes(1)
    invalidateAuthSession(); source.value = [{ id: 8 }, { id: 9 }]; await flushPromises()
    finish([{ id: 2 }, { id: 1 }, { id: 3 }]); await pending
    expect(order.ordered.value.map(item => item.id)).toEqual([8, 9])
    expect(refresh).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
