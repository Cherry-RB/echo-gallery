<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import { MoreFilled, Rank, Plus } from '@element-plus/icons-vue'
import AppDialog from '../AppDialog.vue'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import NourishmentFeelingFields, { type FeelingDraft } from './NourishmentFeelingFields.vue'
import type { NourishmentFeelingDto } from '../../types/experimentTask'
import { nourishmentFeelingApi } from '../../utils/api/nourishmentFeelingApi'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()
const client = useQueryClient()
const scope = ref<'active' | 'archived'>('active')
const mode = ref<'list' | 'form'>('list')
const editing = ref<NourishmentFeelingDto | null>(null)
const saving = ref(false)
const reordering = ref(false)
const draggedId = ref<number | null>(null)
const dropTarget = ref<number | null>(null)
const dropAfter = ref(false)
const form = ref<FeelingDraft>({ name: '', description: '', colorKey: 'LAKE' })
const draftReady = ref(false)
const draftBaseline = ref('')
const fields = ref<InstanceType<typeof NourishmentFeelingFields>>()
let returnFocus: HTMLElement | null = null
let confirming = false
const query = useQuery({ queryKey: ['nourishment-feelings', 'all'], queryFn: () => nourishmentFeelingApi.list('all'), enabled: computed(() => props.modelValue) })
const visibleItems = computed(() => (query.data.value ?? []).filter(item => item.archived === (scope.value === 'archived')))

watch(() => props.modelValue, visible => {
  if (visible) { scope.value = 'active'; mode.value = 'list'; editing.value = null; draftReady.value = false }
})

const openEdit = async (item: NourishmentFeelingDto | null) => {
  if (saving.value || reordering.value) return
  returnFocus = document.activeElement as HTMLElement
  draftReady.value = false
  editing.value = item
  form.value = item ? { name: item.name, description: item.description ?? '', colorKey: item.colorKey } : { name: '', description: '', colorKey: 'LAKE' }
  draftBaseline.value = JSON.stringify(form.value)
  mode.value = 'form'
  await nextTick()
  draftReady.value = true
  fields.value?.focus()
}
const openCreate = () => openEdit(null)
const showList = async () => {
  draftReady.value = false
  mode.value = 'list'
  await nextTick()
  if (returnFocus?.isConnected) returnFocus.focus()
  else document.querySelector<HTMLElement>('.feeling-manager .create-feeling')?.focus()
}
const returnToList = async () => {
  if (saving.value || confirming) return
  if (JSON.stringify(form.value) !== draftBaseline.value) {
    confirming = true
    try {
      await ElMessageBox.confirm('尚有未儲存的感受設定，確定要放棄嗎？', '放棄變更', { confirmButtonText: '放棄變更', cancelButtonText: '繼續編輯', type: 'warning' })
    } catch { return } finally { confirming = false }
  }
  await showList()
}
const submit = async () => {
  if (!form.value.name.trim() || saving.value) return
  saving.value = true
  try {
    const data = { ...form.value, name: form.value.name.trim(), description: form.value.description.trim() || null }
    if (editing.value) await nourishmentFeelingApi.update(editing.value.id, data)
    else await nourishmentFeelingApi.create(data)
    await client.invalidateQueries({ queryKey: ['nourishment-feelings'] })
    saving.value = false
    await showList()
    ElMessage.success(editing.value ? '已更新滋養感受' : '已建立滋養感受')
  } catch { ElMessage.error('儲存滋養感受失敗') } finally { saving.value = false }
}
const setArchived = async (item: NourishmentFeelingDto, archived: boolean) => {
  if (saving.value || reordering.value) return
  saving.value = true
  try {
    if (archived && item.taskCount > 0) {
      await ElMessageBox.confirm(`已有 ${item.taskCount} 個研究問題使用「${item.name}」。封存後既有研究問題與回饋仍會保留。`, '封存滋養感受', { confirmButtonText: '封存', cancelButtonText: '取消', type: 'warning' })
    }
    await nourishmentFeelingApi.setArchived(item.id, archived)
    await client.invalidateQueries({ queryKey: ['nourishment-feelings'] })
    ElMessage.success(archived ? '已封存滋養感受' : '已恢復滋養感受')
  } catch (error) { if (error !== 'cancel' && error !== 'close') ElMessage.error('更新滋養感受狀態失敗') } finally { saving.value = false }
}
const saveOrder = async (visible: NourishmentFeelingDto[]) => {
  if (saving.value || reordering.value) return
  // 僅重新排列目前清單，保留封存項目在完整排序中的位置。
  let index = 0
  const ids = (query.data.value ?? []).map(item => item.archived ? item.id : visible[index++]!.id)
  reordering.value = true
  try {
    await nourishmentFeelingApi.reorder(ids)
    await client.invalidateQueries({ queryKey: ['nourishment-feelings'] })
  } catch { ElMessage.error('調整順序失敗') } finally { reordering.value = false }
}
const reorder = async (item: NourishmentFeelingDto, offset: number) => {
  const visible = [...visibleItems.value]
  const index = visible.findIndex(value => value.id === item.id)
  if (index < 0 || !visible[index + offset]) return
  visible.splice(index + offset, 0, ...visible.splice(index, 1))
  await saveOrder(visible)
}
const clearDrag = () => { draggedId.value = null; dropTarget.value = null }
const dragOver = (event: DragEvent, item: NourishmentFeelingDto) => {
  if (draggedId.value == null || saving.value || reordering.value) return
  event.preventDefault()
  dropTarget.value = item.id
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  dropAfter.value = event.clientY > rect.top + rect.height / 2
}
const dropOn = async (target: NourishmentFeelingDto) => {
  const visible = [...visibleItems.value]
  const sourceIndex = visible.findIndex(item => item.id === draggedId.value)
  let destination = visible.findIndex(item => item.id === target.id) + (dropAfter.value ? 1 : 0)
  clearDrag()
  if (sourceIndex < 0 || destination < 0) return
  if (sourceIndex < destination) destination--
  visible.splice(destination, 0, ...visible.splice(sourceIndex, 1))
  await saveOrder(visible)
}
const command = (item: NourishmentFeelingDto, value: string) => {
  if (value === 'edit') openEdit(item)
  else if (value === 'up') void reorder(item, -1)
  else if (value === 'down') void reorder(item, 1)
  else void setArchived(item, value === 'archive')
}
</script>

<template>
  <AppDialog class="feeling-manager" :model-value="modelValue" :title="mode === 'list' ? '滋養感受' : editing ? '編輯滋養感受' : '建立滋養感受'" :width="mode === 'list' ? 'min(620px, calc(100vw - 32px))' : 'min(560px, calc(100vw - 32px))'" :busy="saving || reordering" :draft="mode === 'form' ? form : undefined" :draft-ready="draftReady" :draft-baseline="draftBaseline" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <template v-if="mode === 'list'">
      <div class="manager-toolbar">
        <el-radio-group v-model="scope" :disabled="saving || reordering" aria-label="感受範圍"><el-radio-button value="active">使用中</el-radio-button><el-radio-button value="archived">已封存</el-radio-button></el-radio-group>
        <el-button class="create-feeling" type="primary" :icon="Plus" :disabled="saving || reordering" @click="openCreate">建立感受</el-button>
      </div>
      <p v-if="query.data.value" class="manager-count">{{ scope === 'active' ? '使用中' : '已封存' }} · {{ visibleItems.length }} 種感受</p>
      <el-skeleton v-if="query.isPending.value" :rows="4" animated />
      <el-result v-else-if="query.isError.value" icon="error" title="無法載入滋養感受"><template #extra><el-button @click="query.refetch()">重新載入</el-button></template></el-result>
      <div v-else-if="visibleItems.length" class="feeling-list">
        <article v-for="(item, index) in visibleItems" :key="item.id" class="feeling-row" :class="{ 'drop-before': dropTarget === item.id && !dropAfter, 'drop-after': dropTarget === item.id && dropAfter }" @dragover="dragOver($event, item)" @drop.prevent="dropOn(item)">
          <button v-if="scope === 'active'" type="button" class="drag-handle" :draggable="!saving && !reordering" :disabled="saving || reordering" :aria-label="`拖曳調整 ${item.name} 的順序，亦可使用更多選單上移或下移`" @dragstart="draggedId = item.id" @dragend="clearDrag"><el-icon><Rank /></el-icon></button>
          <div class="feeling-info"><div class="feeling-heading"><NourishmentFeelingBadge :name="item.name" :color="item.colorKey" /><span class="feeling-usage">{{ item.taskCount }} 個研究問題使用</span></div><p v-if="item.description">{{ item.description }}</p></div>
          <div class="feeling-actions">
            <el-button link type="primary" :disabled="saving || reordering" @click="openEdit(item)">編輯</el-button>
            <el-dropdown trigger="click" @command="command(item, $event)"><el-button text circle :icon="MoreFilled" :disabled="saving || reordering" :aria-label="`${item.name} 的更多操作`" /><template #dropdown><el-dropdown-menu><el-dropdown-item v-if="scope === 'active'" command="up" :disabled="index === 0">上移</el-dropdown-item><el-dropdown-item v-if="scope === 'active'" command="down" :disabled="index === visibleItems.length - 1">下移</el-dropdown-item><el-dropdown-item :divided="scope === 'active'" :command="scope === 'active' ? 'archive' : 'restore'">{{ scope === 'active' ? '封存' : '恢復使用' }}</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
          </div>
        </article>
      </div>
      <p v-else class="manager-empty">{{ scope === 'active' ? '還沒有使用中的滋養感受。' : '沒有已封存的滋養感受。' }}</p>
    </template>
    <template v-else>
      <el-button link class="back-button" :disabled="saving" @click="returnToList">← 返回感受清單</el-button>
      <NourishmentFeelingFields ref="fields" v-model="form" :editing="Boolean(editing)" :busy="saving" @submit="submit" />
    </template>
    <template #footer="{ requestClose }"><template v-if="mode === 'list'"><el-button :disabled="saving || reordering" @click="requestClose">關閉</el-button></template><template v-else><el-button :disabled="saving" @click="returnToList">取消</el-button><el-button type="primary" :loading="saving" :disabled="!form.name.trim()" @click="submit">{{ editing ? '儲存變更' : '建立感受' }}</el-button></template></template>
  </AppDialog>
</template>

<style scoped>
.manager-toolbar, .feeling-row { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); }
.manager-toolbar { flex-wrap: wrap; margin-bottom: var(--space-sm); }
.manager-count { margin: 0 0 var(--space-sm); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.manager-empty { margin: 0; padding: var(--space-lg) 0; color: var(--el-text-color-secondary); }
.feeling-list { display: grid; gap: var(--space-xs); }
.feeling-row { position: relative; padding: var(--space-sm); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-sm); background: var(--el-bg-color); }
.feeling-row.drop-before::before, .feeling-row.drop-after::after { content: ''; position: absolute; left: 0; right: 0; height: 2px; background: var(--el-color-primary); }
.feeling-row.drop-before::before { top: -3px; }.feeling-row.drop-after::after { bottom: -3px; }
.drag-handle { display: grid; place-items: center; flex: 0 0 auto; width: 30px; height: 36px; border: 0; border-radius: var(--radius-sm); background: transparent; color: var(--el-text-color-secondary); cursor: grab; }
.drag-handle:focus-visible { outline: 2px solid var(--el-color-primary); }
.feeling-heading, .feeling-actions { display: flex; align-items: center; gap: var(--space-xs); }
.feeling-heading { flex-wrap: wrap; gap: var(--space-xs) var(--space-sm); }
.feeling-actions { flex-shrink: 0; }
.feeling-info { flex: 1; min-width: 0; }
.feeling-info p { margin: 5px 0 0; color: var(--el-text-color-regular); font-size: var(--type-secondary); overflow-wrap: anywhere; }
.feeling-usage { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.back-button { margin-bottom: var(--space-md); }
@media (max-width: 760px) { .feeling-row { align-items: flex-start; } }
</style>
