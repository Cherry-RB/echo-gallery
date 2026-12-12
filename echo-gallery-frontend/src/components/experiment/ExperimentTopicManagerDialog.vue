<script setup lang="ts">
import { MoreFilled, Plus, Sort } from '@element-plus/icons-vue'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import type { ExperimentTopicDto } from '../../types/experiment'

const props = defineProps<{ modelValue: boolean; experimentId: number; editTopicId?: number }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()
const client = useQueryClient()
const name = ref('')
const description = ref('')
const mode = ref<'list' | 'form'>('list')
const editingTopicId = ref<number | null>(null)
const formBaseline = ref('')
const ordered = ref<ExperimentTopicDto[]>([])
const draggingIndex = ref<number | null>(null)
const dropTargetIndex = ref<number | null>(null)
const dropAfter = ref(false)
let activePointerId: number | null = null
const topics = useQuery({ queryKey: computed(() => ['experiment-topics', props.experimentId]), queryFn: () => experimentApi.getTopics(props.experimentId) })
const refresh = async () => { await client.invalidateQueries({ queryKey: ['experiment-topics', props.experimentId] }) }
watch(() => topics.data.value, value => { ordered.value = value ? [...value] : [] }, { immediate: true })
const nextSlot = computed(() => [1, 2, 3].find(slot => !ordered.value.some(topic => topic.pinnedSlot === slot)))
const showList = () => { mode.value = 'list'; editingTopicId.value = null; name.value = ''; description.value = '' }
const openForm = (topic?: ExperimentTopicDto) => { editingTopicId.value = topic?.id ?? null; name.value = topic?.name ?? ''; description.value = topic?.description ?? ''; formBaseline.value = JSON.stringify([name.value, description.value]); mode.value = 'form' }
const returnToList = async () => {
  if (add.isPending.value || rename.isPending.value) return
  if (JSON.stringify([name.value, description.value]) !== formBaseline.value) {
    try { await ElMessageBox.confirm('尚有未儲存的探索主題內容，確定要放棄嗎？', '放棄變更', { confirmButtonText: '放棄變更', cancelButtonText: '繼續編輯', type: 'warning' }) } catch { return }
  }
  showList()
}
const add = useMutation({ mutationFn: () => experimentApi.createTopic(props.experimentId, name.value.trim(), description.value), onSuccess: async () => { await refresh(); showList(); ElMessage.success('已新增探索主題') }, onError: () => ElMessage.error('無法新增探索主題。') })
const rename = useMutation({
  mutationFn: ({ id, name, description }: { id: number; name: string; description: string }) => experimentApi.renameTopic(props.experimentId, id, name, description),
  onSuccess: async () => { await refresh(); showList(); ElMessage.success('已更新探索主題') },
  onError: () => ElMessage.error('無法更新探索主題。'),
})
const pin = useMutation({ mutationFn: ({ id, slot }: { id: number; slot: number }) => experimentApi.pinTopic(props.experimentId, id, slot), onSuccess: refresh, onError: () => ElMessage.error('無法更新釘選探索主題。') })
const reorder = useMutation({ mutationFn: (ids: number[]) => experimentApi.reorderTopics(props.experimentId, ids), onSuccess: refresh, onError: () => { ordered.value = [...(topics.data.value ?? [])]; ElMessage.error('無法更新探索主題排序。') } })
const persistOrder = () => { if (!reorder.isPending.value) reorder.mutate(ordered.value.map(topic => topic.id)) }
const remove = async (topic: ExperimentTopicDto) => {
  try { await ElMessageBox.confirm(`刪除「${topic.name}」不會刪除探索紀錄，只會移除探索主題歸屬。`, '刪除探索主題', { type: 'warning', confirmButtonText: '刪除探索主題', cancelButtonText: '取消' }) } catch { return }
  try { await experimentApi.deleteTopic(props.experimentId, topic.id); await refresh() } catch { ElMessage.error('無法刪除探索主題。') }
}
const move = (index: number, offset: number) => {
  const target = index + offset
  if (target < 0 || target >= ordered.value.length) return
  const next = [...ordered.value]
  ;[next[index], next[target]] = [next[target]!, next[index]!]
  ordered.value = next
  persistOrder()
}
let openedTopicId: number | undefined
watch([() => props.modelValue, () => props.editTopicId, () => topics.data.value], ([visible, id, items]) => {
  if (!visible) { openedTopicId = undefined; showList() }
  if (visible && id != null && openedTopicId !== id) {
    const topic = items?.find(item => item.id === id)
    if (topic) { openedTopicId = id; openForm(topic) }
  }
})
const submitForm = () => {
  const value = name.value.trim()
  if (!value || add.isPending.value || rename.isPending.value) return
  if (editingTopicId.value != null) rename.mutate({ id: editingTopicId.value, name: value, description: description.value })
  else add.mutate()
}
const command = (topic: ExperimentTopicDto, index: number, value: string) => {
  if (value === 'up') move(index, -1)
  else if (value === 'down') move(index, 1)
  else if (value === 'pin') pin.mutate({ id: topic.id, slot: topic.pinnedSlot ? 0 : nextSlot.value! })
  else if (value === 'remove') void remove(topic)
}
const clearDrag = () => {
  draggingIndex.value = null
  dropTargetIndex.value = null
  dropAfter.value = false
  activePointerId = null
  window.removeEventListener('pointermove', moveDrag)
  window.removeEventListener('pointerup', finishDrag)
  window.removeEventListener('pointercancel', cancelDrag)
}
const updateDropTarget = (event: PointerEvent) => {
  const target = document.elementFromPoint(event.clientX, event.clientY)?.closest<HTMLElement>('[data-topic-index]')
  if (!target) return
  const targetIndex = Number(target.dataset.topicIndex)
  if (!Number.isInteger(targetIndex) || targetIndex === draggingIndex.value) return
  const rect = target.getBoundingClientRect()
  dropTargetIndex.value = targetIndex
  dropAfter.value = event.clientY > rect.top + rect.height / 2
}
const applyDrop = (targetIndex: number, after: boolean) => {
  const sourceIndex = draggingIndex.value
  if (sourceIndex == null || sourceIndex === targetIndex) return
  const next = [...ordered.value]
  const [topic] = next.splice(sourceIndex, 1)
  if (!topic) return
  let destination = targetIndex + (after ? 1 : 0)
  if (sourceIndex < destination) destination--
  next.splice(destination, 0, topic)
  ordered.value = next
  persistOrder()
}
const startDrag = (event: PointerEvent, index: number) => {
  if (reorder.isPending.value || (event.pointerType === 'mouse' && event.button !== 0)) return
  event.preventDefault()
  activePointerId = event.pointerId
  draggingIndex.value = index
  ;(event.currentTarget as HTMLElement).setPointerCapture?.(event.pointerId)
  window.addEventListener('pointermove', moveDrag)
  window.addEventListener('pointerup', finishDrag)
  window.addEventListener('pointercancel', cancelDrag)
}
const moveDrag = (event: PointerEvent) => {
  if (event.pointerId !== activePointerId) return
  updateDropTarget(event)
}
const finishDrag = (event: PointerEvent) => {
  if (event.pointerId !== activePointerId) return
  const targetIndex = dropTargetIndex.value
  const after = dropAfter.value
  if (targetIndex != null) applyDrop(targetIndex, after)
  clearDrag()
}
const cancelDrag = (event: PointerEvent) => {
  if (event.pointerId === activePointerId) clearDrag()
}
onBeforeUnmount(clearDrag)
</script>

<template>
  <AppDialog :model-value="modelValue" :draft="mode === 'form' ? [name, description] : undefined" :draft-ready="mode === 'form'" :draft-baseline="formBaseline" :title="mode === 'list' ? '管理探索主題' : editingTopicId != null ? '編輯探索主題' : '新增探索主題'" :width="mode === 'list' ? 'min(680px, calc(100vw - 32px))' : 'min(560px, calc(100vw - 32px))'" :busy="add.isPending.value || rename.isPending.value || reorder.isPending.value" pattern="compact-form" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <template v-if="mode === 'list'">
      <div class="manager-toolbar"><p class="dialog-intro">調整左側目錄順序；最多釘選三個常用探索主題。排序變更會立即儲存。</p><el-button type="primary" :icon="Plus" @click="openForm()">新增探索主題</el-button></div>
      <p v-if="topics.isPending.value" class="dialog-hint">正在載入探索主題…</p>
      <el-button v-else-if="topics.isError.value" @click="topics.refetch()">載入失敗，重試</el-button>
      <ol v-else class="topic-list">
        <li v-for="(topic, index) in ordered" :key="topic.id" :class="{ 'is-dragging': draggingIndex === index, 'drop-before': dropTargetIndex === index && !dropAfter, 'drop-after': dropTargetIndex === index && dropAfter }" :data-topic-index="index">
          <button type="button" class="drag-handle" :aria-label="`拖曳調整 ${topic.name} 的順序`" :disabled="reorder.isPending.value" @pointerdown="startDrag($event, index)"><el-icon><Sort /></el-icon></button>
          <div class="topic-info"><span class="topic-name">{{ topic.name }}</span><p v-if="topic.description" class="topic-description">{{ topic.description }}</p></div>
          <span v-if="topic.pinnedSlot" class="topic-state">已釘選</span>
          <div class="topic-actions"><el-button link type="primary" @click="openForm(topic)">編輯</el-button><el-dropdown trigger="click" @command="command(topic, index, $event)"><el-button text circle :icon="MoreFilled" :aria-label="`${topic.name} 的更多操作`" /><template #dropdown><el-dropdown-menu><el-dropdown-item command="up" :disabled="index === 0 || reorder.isPending.value">上移</el-dropdown-item><el-dropdown-item command="down" :disabled="index === ordered.length - 1 || reorder.isPending.value">下移</el-dropdown-item><el-dropdown-item command="pin" :disabled="!topic.pinnedSlot && !nextSlot">{{ topic.pinnedSlot ? '取消釘選' : '釘選' }}</el-dropdown-item><el-dropdown-item divided command="remove" class="danger-item">刪除探索主題</el-dropdown-item></el-dropdown-menu></template></el-dropdown></div>
        </li>
      </ol>
    </template>
    <template v-else><el-button link class="back-button" @click="returnToList">← 返回探索主題清單</el-button><el-form label-position="top" @submit.prevent="submitForm"><el-form-item label="探索主題名稱" required><el-input v-model="name" maxlength="100" placeholder="例如：河堤慢走／跑" /></el-form-item><el-form-item label="探索主題說明（選填）"><el-input v-model="description" type="textarea" :rows="5" maxlength="10000" placeholder="補充探索背景、方向或想嘗試的方法" /></el-form-item></el-form></template>
    <template #footer="{ requestClose }"><el-button v-if="mode === 'list'" @click="requestClose">關閉</el-button><template v-else><el-button @click="returnToList">取消</el-button><el-button type="primary" :loading="add.isPending.value || rename.isPending.value" :disabled="!name.trim()" @click="submitForm">{{ editingTopicId != null ? '儲存變更' : '新增探索主題' }}</el-button></template></template>
  </AppDialog>
</template>

<style scoped>
.dialog-intro, .dialog-hint { margin: 0 0 var(--space-md); color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.manager-toolbar { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:var(--space-sm); margin-bottom:var(--space-md); }
.manager-toolbar .dialog-intro { flex:1 1 250px; margin:0; }
.back-button { margin-bottom:var(--space-md); padding-left:0; }
.topic-list { display: grid; gap: var(--space-xs); margin: 0; padding: 0; list-style: none; }
.topic-list li { position: relative; display: flex; align-items: center; gap: var(--space-sm); min-width: 0; padding: var(--space-xs); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-sm); background: var(--el-bg-color); transition: opacity .15s ease, border-color .15s ease, background-color .15s ease; }
.topic-list li:focus-within, .topic-list li:hover { border-color: var(--el-color-primary-light-7); }
.topic-list li.is-dragging { opacity: .55; border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.topic-list li.drop-before::before, .topic-list li.drop-after::after { position: absolute; right: 0; left: 0; height: 2px; border-radius: 999px; background: var(--el-color-primary); content: ''; }
.topic-list li.drop-before::before { top: -2px; }
.topic-list li.drop-after::after { bottom: -2px; }
.drag-handle { display: inline-grid; flex: 0 0 auto; width: 30px; height: 30px; place-items: center; padding: 0; border: 0; border-radius: var(--radius-sm); background: transparent; color: var(--el-text-color-secondary); cursor: grab; touch-action: none; }
.drag-handle:hover, .drag-handle:focus-visible { background: var(--el-fill-color-light); color: var(--el-color-primary); }
.drag-handle:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 1px; }
.drag-handle:active { cursor: grabbing; }
.topic-info { flex:1; min-width:0; }
.topic-name { display:block; overflow-wrap:anywhere; color:var(--el-text-color-primary); font-size:var(--type-secondary); }
.topic-description { display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:2; overflow:hidden; margin:var(--space-2xs) 0 0; color:var(--el-text-color-secondary); font-size:var(--type-caption); white-space:pre-wrap; overflow-wrap:anywhere; }
.topic-state { color: var(--el-color-primary); font-size: var(--type-meta); white-space: nowrap; }
.topic-actions { display: flex; align-items: center; gap: var(--space-2xs); flex-shrink:0; }
@media (max-width: 640px) { .topic-list li { flex-wrap: wrap; } .topic-actions { width: 100%; justify-content: flex-end; } }
</style>
