<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import NourishmentFeelingFields, { type FeelingDraft } from './NourishmentFeelingFields.vue'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import type { ExperimentDto } from '../../types/experiment'
import type { ExperimentTaskDto, NourishmentFeelingDto } from '../../types/experimentTask'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import { nourishmentFeelingApi } from '../../utils/api/nourishmentFeelingApi'

const props = defineProps<{
  modelValue: boolean
  task?: ExperimentTaskDto | null
  fixedExperiment?: ExperimentDto | null
  initialExperimentId?: number
  initialFeelingId?: number
}>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; saved: [value: ExperimentTaskDto] }>()
const client = useQueryClient()
const form = reactive({ experimentId: null as number | null, title: '', nourishmentFeelingId: null as number | null, description: '' })
const saving = ref(false)
const quickCreateVisible = ref(false)
const feelingForm = ref<FeelingDraft>({ name: '', description: '', colorKey: 'LAKE' })
const feelingBaseline = ref('')
const feelingFields = ref<InstanceType<typeof NourishmentFeelingFields>>()
const feelingSelect = ref<{ focus: () => void }>()
const taskDraft = computed(() => ({ task: form, feeling: quickCreateVisible.value && JSON.stringify(feelingForm.value) !== feelingBaseline.value ? feelingForm.value : null }))
let confirming = false
const experiments = useQuery({ queryKey: ['experiments', 'task-options'], queryFn: () => experimentApi.getExperiments(false, 0, 100), enabled: computed(() => props.modelValue && !props.fixedExperiment && !props.task) })
const feelings = useQuery({ queryKey: ['nourishment-feelings', 'all'], queryFn: () => nourishmentFeelingApi.list('all'), enabled: computed(() => props.modelValue) })
const selectableFeelings = computed(() => (feelings.data.value ?? []).filter(item => !item.archived || item.id === props.task?.nourishmentFeeling.id))

watch(() => [props.modelValue, props.task, props.fixedExperiment] as const, ([visible, task, fixed]) => {
  if (!visible) return
  quickCreateVisible.value = false
  Object.assign(form, task ? {
    experimentId: task.experiment.id, title: task.title,
    nourishmentFeelingId: task.nourishmentFeeling.id, description: task.description ?? '',
  } : { experimentId: fixed?.id ?? props.initialExperimentId ?? null, title: '', nourishmentFeelingId: props.initialFeelingId ?? null, description: '' })
}, { immediate: true })

const experimentName = computed(() => props.task?.experiment.title ?? props.fixedExperiment?.title)
const canSave = computed(() => Boolean(form.experimentId && form.title.trim() && form.nourishmentFeelingId && !saving.value))
const selectedFeeling = computed(() => selectableFeelings.value.find(item => item.id === form.nourishmentFeelingId))
const openFeeling = async () => {
  feelingForm.value = { name: '', description: '', colorKey: 'LAKE' }
  feelingBaseline.value = JSON.stringify(feelingForm.value)
  quickCreateVisible.value = true
  await nextTick()
  feelingFields.value?.focus()
}
const returnToTask = async (saved = false) => {
  if (!saved && (saving.value || confirming)) return
  if (!saved && JSON.stringify(feelingForm.value) !== feelingBaseline.value) {
    confirming = true
    try { await ElMessageBox.confirm('尚有未儲存的感受設定，確定要放棄嗎？', '放棄變更', { confirmButtonText: '放棄變更', cancelButtonText: '繼續編輯', type: 'warning' }) }
    catch { return } finally { confirming = false }
  }
  quickCreateVisible.value = false
  await nextTick()
  feelingSelect.value?.focus()
}
const createFeeling = async () => {
  if (saving.value || !feelingForm.value.name.trim()) return
  saving.value = true
  try {
    const created = await nourishmentFeelingApi.create({ ...feelingForm.value, name: feelingForm.value.name.trim(), description: feelingForm.value.description.trim() || null })
    await feelingCreated(created)
    saving.value = false
    await returnToTask(true)
    ElMessage.success('已建立感受並選用；任務牌尚未儲存')
  } catch { ElMessage.error('建立滋養感受失敗，請稍後再試') } finally { saving.value = false }
}

const submit = async () => {
  if (!canSave.value) return
  saving.value = true
  try {
    const saved = props.task
      ? await experimentTaskApi.update(props.task.id, {
          title: form.title.trim(), description: form.description.trim() || null,
          nourishmentFeelingId: form.nourishmentFeelingId!, expectedVersion: props.task.version,
        })
      : await experimentTaskApi.create({
          experimentId: form.experimentId!, title: form.title.trim(), description: form.description.trim() || null,
          nourishmentFeelingId: form.nourishmentFeelingId!,
        })
    await client.invalidateQueries({ queryKey: ['experiment-tasks'] })
    await client.invalidateQueries({ queryKey: ['nourishment-feelings'] })
    emit('saved', saved)
    emit('update:modelValue', false)
    ElMessage.success(props.task ? '已更新任務牌' : '已建立任務牌')
  } catch { ElMessage.error(props.task ? '更新任務牌失敗' : '建立任務牌失敗') } finally { saving.value = false }
}

const feelingCreated = async (created: NourishmentFeelingDto) => {
  await client.invalidateQueries({ queryKey: ['nourishment-feelings'] })
  form.nourishmentFeelingId = created.id
}
</script>

<template>
  <AppDialog :model-value="modelValue" :title="quickCreateVisible ? '建立滋養感受' : task ? '編輯任務牌' : '建立任務牌'" :width="quickCreateVisible ? 'min(560px, calc(100vw - 32px))' : 'min(620px, calc(100vw - 32px))'" :busy="saving" :draft="taskDraft" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <template v-if="quickCreateVisible">
      <el-button link class="back-button" :disabled="saving" @click="returnToTask()">← 返回任務牌</el-button>
      <NourishmentFeelingFields ref="feelingFields" v-model="feelingForm" :busy="saving" @submit="createFeeling" />
    </template>
    <template v-else>
    <p v-if="experimentName" class="experiment-context">所屬實驗：<strong>{{ experimentName }}</strong></p>
    <el-form class="task-form" label-position="top" :disabled="saving" @submit.prevent="submit">
      <el-form-item v-if="!experimentName" label="所屬實驗" required>
        <el-select v-model="form.experimentId" filterable placeholder="選擇實驗主題" :loading="experiments.isPending.value">
          <el-option v-for="item in experiments.data.value?.content ?? []" :key="item.id" :label="item.title" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="任務名稱" required><el-input v-model="form.title" maxlength="255" placeholder="例如：讀完一章編劇書" /></el-form-item>
      <el-form-item required class="feeling-field">
        <template #label><span class="field-label">滋養感受</span><el-button v-if="selectableFeelings.length" link type="primary" size="small" :disabled="saving" @click="openFeeling">＋建立感受</el-button></template>
        <p v-if="feelings.isError.value" class="field-empty" role="alert">無法載入滋養感受。<el-button link type="primary" @click="feelings.refetch()">重試</el-button></p>
        <div v-else-if="!feelings.isPending.value && !selectableFeelings.length" class="feeling-empty"><span>還沒有使用中的滋養感受。</span><el-button link type="primary" :disabled="saving" @click="openFeeling">＋建立感受</el-button></div>
        <el-select v-else ref="feelingSelect" v-model="form.nourishmentFeelingId" filterable placeholder="選擇想獲得的感受" :loading="feelings.isPending.value">
          <template #label><NourishmentFeelingBadge v-if="selectedFeeling" :name="selectedFeeling.name" :color="selectedFeeling.colorKey" :archived="selectedFeeling.archived" /></template>
          <el-option v-for="item in selectableFeelings" :key="item.id" :label="item.archived ? `${item.name}（已封存）` : item.name" :value="item.id" :disabled="item.archived && item.id !== task?.nourishmentFeeling.id"><NourishmentFeelingBadge :name="item.name" :color="item.colorKey" :archived="item.archived" /></el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="補充說明（選填）"><el-input v-model="form.description" type="textarea" :rows="3" maxlength="10000" placeholder="補充做法或想提醒自己的事。" /></el-form-item>
    </el-form>
    </template>
    <template #footer="{ requestClose }">
      <template v-if="quickCreateVisible"><el-button :disabled="saving" @click="returnToTask()">取消</el-button><el-button type="primary" :loading="saving" :disabled="!feelingForm.name.trim()" @click="createFeeling">建立感受</el-button></template>
      <template v-else><el-button :disabled="saving" @click="requestClose">取消</el-button><el-button type="primary" :loading="saving" :disabled="!canSave" @click="submit">{{ task ? '儲存變更' : '建立任務牌' }}</el-button></template>
    </template>
  </AppDialog>
</template>

<style scoped>
.experiment-context { margin: 0 0 var(--space-md); padding: var(--space-sm); border-radius: var(--radius-sm); background: var(--surface-summary); color: var(--el-text-color-regular); font-size: var(--type-secondary); }
.field-label { flex: 1; }
.feeling-field :deep(.el-form-item__label) { display: flex; align-items: center; width: 100%; }
.task-form :deep(.el-form-item__content) { display: flex; flex-direction: column; align-items: stretch; min-width: 0; }
.feeling-empty { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-xs) var(--space-sm); padding: var(--space-sm); border-radius: var(--radius-sm); background: var(--surface-subtle); color: var(--el-text-color-secondary); }
.back-button { margin-bottom: var(--space-md); }
.field-empty { margin: var(--space-xs) 0 0; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
:deep(.el-select) { width: 100%; }
</style>
