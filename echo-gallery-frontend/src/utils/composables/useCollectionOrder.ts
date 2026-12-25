import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { captureAuthSession } from '../authSession'
import { apiErrorMessage } from '../api/errorMessage'

export function useCollectionOrder<T extends { id: number }>(
  source: () => T[] | undefined,
  save: (items: T[]) => Promise<T[]>,
  refresh: () => Promise<unknown>,
) {
  const ordered = shallowRef<T[]>([]), reordering = ref(false)
  let active = true, session = captureAuthSession()
  onBeforeUnmount(() => { active = false })
  watch(source, value => {
    if (!reordering.value || !session()) ordered.value = [...(value ?? [])]
  }, { immediate: true })

  const reorder = async (ids: number[]) => {
    if (reordering.value || ids.length < 2) return
    const selected = new Set(ids), byId = new Map(ordered.value.map(item => [item.id, item]))
    if (selected.size !== ids.length || ids.some(id => !byId.has(id))) return
    const previous = [...ordered.value]
    let position = 0
    // 僅重排目前顯示的項目，隱藏的封存項目保留原位置。
    const next = previous.map(item => selected.has(item.id) ? byId.get(ids[position++]!)! : item)
    if (next.every((item, index) => item.id === previous[index]?.id)) return
    session = captureAuthSession()
    const isCurrent = () => active && session()
    ordered.value = next; reordering.value = true
    try {
      const saved = await save(next)
      if (!isCurrent()) return
      ordered.value = saved
      // 排序已保存時，背景刷新失敗不應還原成舊順序。
      await refresh().catch(() => undefined)
    } catch (error) {
      if (isCurrent()) {
        ordered.value = previous
        ElMessage.error(apiErrorMessage(error, '排序未儲存，已恢復原順序。'))
      }
    } finally { reordering.value = false }
  }
  const move = (index: number, offset: number, items = ordered.value) => {
    const next = [...items], target = index + offset
    if (target < 0 || target >= next.length) return
    const [item] = next.splice(index, 1)
    if (!item) return
    next.splice(target, 0, item)
    return reorder(next.map(item => item.id))
  }
  return { ordered, reordering, reorder, move }
}
