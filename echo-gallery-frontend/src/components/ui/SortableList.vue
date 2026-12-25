<script setup lang="ts" generic="T extends { id: number }">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps<{ items: T[]; disabled?: boolean; label: string; itemLabel: (item: T) => string }>()
const emit = defineEmits<{ reorder: [ids: number[]] }>()
const root = ref<HTMLOListElement>(), dragged = ref<number>(), insertion = ref<number>()
let pointer: number | undefined, startY = 0, moved = false, handle: HTMLElement | undefined
let keyboardItem: number | undefined
const announcement = ref('')
const canDrop = computed(() => dragged.value != null && insertion.value != null &&
  insertion.value !== dragged.value && insertion.value !== dragged.value + 1)
const cancel = () => {
  if (handle && pointer != null && handle.hasPointerCapture?.(pointer)) handle.releasePointerCapture(pointer)
  pointer = undefined; handle = undefined; dragged.value = undefined; insertion.value = undefined; moved = false
}
watch(() => [props.disabled, props.items.map(item => item.id).join(',')], cancel)
watch(() => props.disabled, async disabled => {
  if (disabled || keyboardItem == null) return
  const id = keyboardItem; keyboardItem = undefined
  await nextTick()
  if (document.activeElement === document.body || root.value?.contains(document.activeElement)) {
    root.value?.querySelector<HTMLButtonElement>(`[data-sort-id="${id}"] .sortable-handle`)?.focus()
  }
})
onBeforeUnmount(cancel)
const start = (event: PointerEvent, index: number) => {
  if (props.disabled || event.button !== 0) return
  cancel(); dragged.value = index; pointer = event.pointerId; startY = event.clientY
  handle = event.currentTarget as HTMLElement
  handle.setPointerCapture?.(pointer)
}
const drag = (event: PointerEvent) => {
  if (pointer !== event.pointerId || dragged.value == null || props.disabled) return
  if (!moved && Math.abs(event.clientY - startY) < 5) return
  moved = true; event.preventDefault()
  const rows = Array.from(root.value?.children ?? []).filter(element => element.tagName === 'LI')
  insertion.value = rows.findIndex(row => event.clientY < row.getBoundingClientRect().top + row.getBoundingClientRect().height / 2)
  if (insertion.value === -1) insertion.value = rows.length
  // 彈窗內接近邊緣時跟隨捲動，不把整列文字設成不可選取。
  let container = root.value?.parentElement
  while (container) {
    if (/(auto|scroll)/.test(getComputedStyle(container).overflowY) && container.scrollHeight > container.clientHeight) {
      const bounds = container.getBoundingClientRect()
      if (event.clientY < bounds.top + 40) container.scrollTop -= 20
      if (event.clientY > bounds.bottom - 40) container.scrollTop += 20
      break
    }
    container = container.parentElement
  }
}
const finish = (event: PointerEvent) => {
  if (pointer !== event.pointerId) return
  if (moved && canDrop.value) {
    const ids = props.items.map(item => item.id), from = dragged.value!, boundary = insertion.value!
    const [id] = ids.splice(from, 1), target = boundary > from ? boundary - 1 : boundary
    ids.splice(target, 0, id!)
    announcement.value = `已將${props.itemLabel(props.items[from]!)}移至第 ${target + 1} 項`
    emit('reorder', ids)
  }
  cancel()
}
const keyboard = (event: KeyboardEvent, index: number) => {
  if (event.key === 'Escape') { cancel(); return }
  if (props.disabled || !['ArrowUp', 'ArrowDown'].includes(event.key)) return
  event.preventDefault()
  const target = index + (event.key === 'ArrowUp' ? -1 : 1)
  if (target < 0 || target >= props.items.length) return
  const ids = props.items.map(item => item.id), [id] = ids.splice(index, 1)
  ids.splice(target, 0, id!)
  announcement.value = `已將${props.itemLabel(props.items[index]!)}移至第 ${target + 1} 項`
  keyboardItem = id
  emit('reorder', ids)
  void nextTick(() => { if (!props.disabled) keyboardItem = undefined })
}
</script>

<template>
  <div class="sortable-collection">
    <ol ref="root" class="sortable-list" :aria-label="label" :aria-busy="disabled">
    <li v-for="(item, index) in items" :key="item.id" class="sortable-row" :data-sort-id="item.id"
      :class="{ 'is-dragging': dragged === index && moved, 'drop-before': canDrop && insertion === index, 'drop-after': canDrop && insertion === items.length && index === items.length - 1 }">
      <button type="button" class="sortable-handle" :disabled="disabled" :aria-label="`拖曳排序：${itemLabel(item)}；亦可使用上下方向鍵`"
        @pointerdown="start($event, index)" @pointermove="drag" @pointerup="finish" @pointercancel="cancel" @lostpointercapture="cancel" @keydown="keyboard($event, index)">
        <svg width="16" height="20" viewBox="0 0 16 20" aria-hidden="true"><circle v-for="point in [[5, 5], [11, 5], [5, 10], [11, 10], [5, 15], [11, 15]]" :key="point.join(',')" :cx="point[0]" :cy="point[1]" r="1.5" fill="currentColor" /></svg>
      </button>
      <div class="sortable-body"><slot :item="item" :index="index" /></div>
    </li>
    </ol>
    <span class="sortable-announcement" role="status" aria-live="polite">{{ announcement }}</span>
  </div>
</template>

<style scoped>
.sortable-collection { position: relative; min-width: 0; }
.sortable-list { margin: 0; padding: 0; list-style: none; }
.sortable-row { position: relative; display: flex; align-items: center; gap: var(--space-xs); border-bottom: 1px solid var(--el-border-color-lighter); }
.sortable-body { min-width: 0; flex: 1; }
.sortable-handle { display: inline-flex; flex: none; align-items: center; justify-content: center; min-width: 32px; min-height: 40px; padding: var(--space-2xs); border: 0; border-radius: var(--radius-sm); background: transparent; color: var(--el-text-color-secondary); cursor: grab; touch-action: none; user-select: none; }
.sortable-handle:hover { background: var(--el-fill-color-light); color: var(--el-color-primary); }
.sortable-handle:active { cursor: grabbing; }
.sortable-handle:disabled { cursor: wait; opacity: .5; }
.sortable-handle:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.drop-before::before, .drop-after::after { position: absolute; left: 0; right: 0; height: 2px; background: var(--el-color-primary); content: ''; pointer-events: none; }
.drop-before::before { top: 0; }.drop-after::after { bottom: 0; }
.is-dragging { background: var(--el-fill-color-light); }
.sortable-announcement { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
</style>
