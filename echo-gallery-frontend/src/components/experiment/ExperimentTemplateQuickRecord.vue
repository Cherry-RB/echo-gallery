<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage } from 'element-plus'
import axios from 'axios'
import ExperimentRecordEditor from './ExperimentRecordEditor.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import type { ExperimentRecordRequest, ExperimentTemplateDto } from '../../types/experiment'

const props = defineProps<{ modelValue: boolean; template: ExperimentTemplateDto | null }>()
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
const client = useQueryClient(), saving = ref(false)
let attempt: { requestId: string; payload: string } | null = null
watch(() => props.modelValue, visible => { if (!visible) attempt = null })
const enabled = computed(() => props.modelValue && props.template != null)
const topics = useQuery({ queryKey: computed(() => ['experiment-topics', props.template?.experimentId]), queryFn: () => experimentApi.getTopics(props.template!.experimentId), enabled })
const tasks = useQuery({ queryKey: computed(() => ['experiment-tasks', props.template?.experimentId, 'template-options']), queryFn: async () => {
  const first = await experimentTaskApi.listByExperiment(props.template!.experimentId, { status: 'ALL', size: 50 })
  const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, i) => experimentTaskApi.listByExperiment(props.template!.experimentId, { status: 'ALL', page: i + 1, size: 50 })))
  return [...first.content, ...rest.flatMap(item => item.content)]
}, enabled })
const missing = computed(() => !!props.template && (props.template.preset.topicIds.some(id => !(topics.data.value ?? []).some(topic => topic.id === id)) || (props.template.preset.linkedTaskCardId != null && !(tasks.data.value ?? []).some(task => task.id === props.template?.preset.linkedTaskCardId))))
const save = async (value: ExperimentRecordRequest) => {
  if (!props.template || saving.value) return
  const payload = JSON.stringify(value)
  if (attempt && attempt.payload !== payload) { ElMessage.error('新增紀錄內容已變更，請重新確認。'); return }
  attempt ??= { requestId: crypto.randomUUID(), payload }
  saving.value = true
  try {
    await experimentApi.createRecord(props.template.experimentId, { ...value, requestId: attempt.requestId })
    attempt = null; emit('update:modelValue', false)
    await Promise.all(['experiment-templates', 'experiment-template', 'experiment-records', 'experiment-topics', 'experiment-tasks', 'experiments', 'overview'].map(key => client.invalidateQueries({ queryKey: [key] })))
    ElMessage.success('已新增探索紀錄')
  } catch (error) {
    if (axios.isAxiosError(error) && [400, 422].includes(error.response?.status ?? 0)) attempt = null
    ElMessage.error('儲存失敗，請確認模板預設資料。')
  } finally { saving.value = false }
}
</script>
<template>
  <ExperimentRecordEditor v-if="modelValue && template && !missing && !topics.isPending.value && !tasks.isPending.value && !topics.isError.value && !tasks.isError.value" :model-value="modelValue" :experiment-id="template.experimentId" :initial-template="template" :task-options="tasks.data.value ?? []" :topic-options="topics.data.value ?? []" :saving="saving" @update:model-value="emit('update:modelValue', $event)" @save="save" />
  <el-alert v-if="modelValue && !topics.isPending.value && !tasks.isPending.value && (missing || topics.isError.value || tasks.isError.value)" type="warning" title="無法載入模板預設資料，請至試法模板確認或重新嘗試。" show-icon @close="emit('update:modelValue', false)" />
</template>
