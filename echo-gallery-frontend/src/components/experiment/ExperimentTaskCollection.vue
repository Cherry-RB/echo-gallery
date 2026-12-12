<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import axios from 'axios'
import { Plus } from '@element-plus/icons-vue'
import type { ExperimentDto, ExperimentRecordRequest } from '../../types/experiment'
import type { ExperimentTaskDto, ExperimentTaskOutcome, ExperimentTaskStatus, ExperimentTaskPage } from '../../types/experimentTask'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import { nourishmentFeelingApi } from '../../utils/api/nourishmentFeelingApi'
import SectionHeader from '../ui/SectionHeader.vue'
import ExperimentTaskCard from './ExperimentTaskCard.vue'
import ExperimentTaskFormDialog from './ExperimentTaskFormDialog.vue'
import NourishmentFeelingManagerDialog from './NourishmentFeelingManagerDialog.vue'
import ExperimentRecordEditor from './ExperimentRecordEditor.vue'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'

const props = withDefaults(defineProps<{
  experiment?: ExperimentDto | null
  desiredOutcome?: string | null
  standalone?: boolean
}>(), { experiment: null, desiredOutcome: null, standalone: false })

const route = useRoute()
const router = useRouter()
const client = useQueryClient()
const status = ref<ExperimentTaskStatus>((props.standalone && ['ACTIVE', 'PAUSED', 'RETIRED'].includes(String(route.query.status))) ? route.query.status as ExperimentTaskStatus : 'ACTIVE')
const feelingId = ref<number | undefined>(props.standalone && route.query.feeling ? Number(route.query.feeling) || undefined : undefined)
const experimentId = ref<number | undefined>(props.standalone && route.query.experiment ? Number(route.query.experiment) || undefined : props.experiment?.id)
const page = ref(0)
const taskFormVisible = ref(false)
const feelingManagerVisible = ref(false)
const editingTask = ref<ExperimentTaskDto | null>(null)
const feedbackBusyId = ref<number | null>(null)
const recordEditorVisible = ref(false)
const recordSaving = ref(false)
type FeedbackContext = {
  task: ExperimentTaskDto
  outcome: ExperimentTaskOutcome
  undoAvailable: boolean
  undoBusy: boolean
  feedbackUndone: boolean
  undoMessage: string | null
}
const feedbackContexts = ref<Record<number, FeedbackContext>>({})
const recordSourceTask = ref<ExperimentTaskDto | null>(null)
let createAttempt: { requestId: string; payload: string } | null = null

const feelings = useQuery({ queryKey: ['nourishment-feelings', 'all'], queryFn: () => nourishmentFeelingApi.list('all') })
const experiments = useQuery({ queryKey: ['experiments', 'task-filter'], queryFn: () => experimentApi.getExperiments(false, 0, 100), enabled: computed(() => props.standalone) })
const tasks = useQuery({
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
  queryKey: computed(() => ['experiment-tasks', props.experiment?.id ?? 'all', status.value, feelingId.value ?? null, experimentId.value ?? null, page.value]),
  queryFn: () => props.experiment
    ? experimentTaskApi.listByExperiment(props.experiment.id, { status: status.value, feelingId: feelingId.value, page: page.value, size: 12 })
    : experimentTaskApi.list({ status: status.value, feelingId: feelingId.value, experimentId: experimentId.value, page: page.value, size: 12 }),
})
const contextExperimentId = computed(() => recordSourceTask.value?.experiment.id)
const contextExperiment = useQuery({ queryKey: computed(() => ['experiment', contextExperimentId.value]), queryFn: () => experimentApi.getExperiment(contextExperimentId.value!), enabled: computed(() => recordEditorVisible.value && contextExperimentId.value != null && props.experiment?.id !== contextExperimentId.value) })
const contextTopics = useQuery({ queryKey: computed(() => ['experiment-topics', contextExperimentId.value]), queryFn: () => experimentApi.getTopics(contextExperimentId.value!), enabled: computed(() => recordEditorVisible.value && contextExperimentId.value != null) })
const editorDirection = computed(() => props.experiment?.id === contextExperimentId.value ? props.desiredOutcome : contextExperiment.data.value?.desiredOutcome)
const statusLabel = computed(() => ({ ACTIVE: '啟用', PAUSED: '暫停', RETIRED: '退役' })[status.value])
const selectedFeeling = computed(() => feelings.data.value?.find(item => item.id === feelingId.value))
const recordTaskContext = computed(() => {
  const task = recordSourceTask.value
  if (!task) return null
  const feedback = feedbackContexts.value[task.id]
  return {
    task,
    outcome: feedback?.outcome,
    undoAvailable: feedback?.undoAvailable ?? false,
    undoBusy: feedback?.undoBusy,
    feedbackUndone: feedback?.feedbackUndone,
    undoMessage: feedback?.undoMessage,
  }
})
const boardLink = computed(() => ({ path: '/experiments/tasks', query: { experiment: String(props.experiment?.id ?? ''), status: status.value, ...(feelingId.value ? { feeling: String(feelingId.value) } : {}) } }))
const openTask = (task: ExperimentTaskDto) => {
  const sameContext = !props.standalone && String(route.query.researchQuestion) === String(task.id)
  void router.push({ path: `/experiments/${task.experiment.id}`, query: { ...(!props.standalone ? route.query : {}), researchQuestion: String(task.id) }, hash: '#exploration-records' }).then(() => {
    if (sameContext) document.getElementById('exploration-records')?.scrollIntoView({ block: 'start' })
  })
}

watch(() => props.experiment?.id, value => { if (value) experimentId.value = value })
watch([status, feelingId, experimentId], () => {
  page.value = 0
  if (!props.standalone) return
  const query: Record<string, string> = {}
  if (status.value !== 'ACTIVE') query.status = status.value
  if (feelingId.value) query.feeling = String(feelingId.value)
  if (experimentId.value) query.experiment = String(experimentId.value)
  void router.replace({ query })
})

const openCreate = () => { editingTask.value = null; taskFormVisible.value = true }
const openFeelingManager = () => { feelingManagerVisible.value = true }
defineExpose({ openCreate, openFeelingManager })
const openEdit = (task: ExperimentTaskDto) => { editingTask.value = task; taskFormVisible.value = true }
const openRecord = (task: ExperimentTaskDto) => {
  createAttempt = null
  recordSourceTask.value = task
  recordEditorVisible.value = true
}
const invalidateTasks = () => Promise.all([
  client.invalidateQueries({ queryKey: ['experiment-tasks'] }),
  client.invalidateQueries({ queryKey: ['nourishment-feelings'] }),
])
const setTaskStatus = async (task: ExperimentTaskDto, nextStatus: ExperimentTaskStatus) => {
  try { await experimentTaskApi.setStatus(task.id, nextStatus, task.version); await invalidateTasks(); ElMessage.success('已更新研究問題狀態') }
  catch { ElMessage.error('更新研究問題狀態失敗，請重新載入後再試') }
}
const deleteTask = async (task: ExperimentTaskDto) => {
  try {
    const recordNotice = task.recordCount > 0
      ? `此研究問題已關聯 ${task.recordCount} 筆探索紀錄。永久刪除會移除研究問題與回饋；探索紀錄會保留，但不再顯示關聯研究問題。`
      : '永久刪除會移除研究問題與所有回饋。'
    await ElMessageBox.confirm(`${recordNotice} 此操作無法復原。若只是暫時不使用，建議改為退役。`, '永久刪除研究問題', {
      confirmButtonText: '永久刪除',
      cancelButtonText: '改為退役',
      distinguishCancelAndClose: true,
      type: 'warning',
    })
    await experimentTaskApi.delete(task.id)
    await invalidateTasks()
    if ((tasks.data.value?.content.length ?? 0) === 1 && page.value > 0) page.value--
    ElMessage.success('已永久刪除研究問題')
  } catch (error) {
    if (error === 'cancel') await setTaskStatus(task, 'RETIRED')
    else if (error !== 'close') ElMessage.error('刪除研究問題失敗')
  }
}
const feedback = async (task: ExperimentTaskDto, outcome: ExperimentTaskOutcome) => {
  if (feedbackBusyId.value != null || Object.values(feedbackContexts.value).some(context => context.undoBusy)) return
  feedbackBusyId.value = task.id
  try {
    await client.cancelQueries({ queryKey: ['experiment-tasks'] })
    const current = feedbackContexts.value[task.id]
    const updated = current?.undoAvailable
      ? await experimentTaskApi.feedback(task.id, outcome, current.outcome, current.task.version)
      : await experimentTaskApi.feedback(task.id, outcome)
    updateTaskInPlace(updated)
    feedbackContexts.value[updated.id] = { task: updated, outcome, undoAvailable: true, undoBusy: false, feedbackUndone: false, undoMessage: null }
    createAttempt = null
    ElMessage.success('已記下這次的感受')
  } catch { ElMessage.error('無法記錄回饋，請稍後再試') } finally { feedbackBusyId.value = null }
}
const undoFeedback = async (task: ExperimentTaskDto) => {
  const context = feedbackContexts.value[task.id]
  if (!context || !context.undoAvailable || context.undoBusy || feedbackBusyId.value != null) return
  context.undoBusy = true
  try {
    await client.cancelQueries({ queryKey: ['experiment-tasks'] })
    const updated = await experimentTaskApi.undoFeedback(context.task.id, context.outcome, context.task.version)
    context.task = updated
    context.undoAvailable = false
    context.feedbackUndone = true
    if (recordSourceTask.value?.id === updated.id) recordSourceTask.value = updated
    updateTaskInPlace(updated)
  } catch (error) {
    context.undoAvailable = false
    context.undoMessage = axios.isAxiosError(error) && error.response?.status === 409
      ? '已有較新的研究問題操作，無法復原剛才的回饋。' : '目前無法復原剛才的回饋。'
  } finally { context.undoBusy = false }
}
function updateTaskInPlace(updated: ExperimentTaskDto) {
  // 回饋更新完整資料與版本，但保留目前頁面順序，重新進入或切換查詢時才排序。
  client.setQueriesData<ExperimentTaskPage>({ queryKey: ['experiment-tasks'] }, previous => previous
    ? { ...previous, content: previous.content.map(task => task.id === updated.id ? updated : task) }
    : previous)
  void client.invalidateQueries({ queryKey: ['experiment-tasks'], refetchType: 'none' })
}
const saveRecord = async (value: ExperimentRecordRequest) => {
  const task = recordSourceTask.value
  if (!task || recordSaving.value) return
  const payload = JSON.stringify(value)
  if (createAttempt && createAttempt.payload !== payload) { ElMessage.error('紀錄內容已變更，請重新確認後再儲存。'); return }
  createAttempt ??= { requestId: crypto.randomUUID(), payload }
  recordSaving.value = true
  try {
    await experimentApi.createRecord(task.experiment.id, { ...value, requestId: createAttempt.requestId })
    await Promise.all([
      client.invalidateQueries({ queryKey: ['experiment-records', task.experiment.id] }),
      client.invalidateQueries({ queryKey: ['experiment-templates'] }),
      client.invalidateQueries({ queryKey: ['experiment-template'] }),
      client.invalidateQueries({ queryKey: ['overview'] }),
      client.invalidateQueries({ queryKey: ['experiment-topics', task.experiment.id] }),
      client.invalidateQueries({ queryKey: ['experiment-task-records', task.id] }),
      client.invalidateQueries({ queryKey: ['experiment', task.experiment.id] }),
      client.invalidateQueries({ queryKey: ['experiments'] }),
    ])
    createAttempt = null
    recordEditorVisible.value = false
    recordSourceTask.value = null
    ElMessage.success('已儲存探索紀錄')
  } catch (error) {
    if (axios.isAxiosError(error) && [400, 422].includes(error.response?.status ?? 0)) createAttempt = null
    ElMessage.error('儲存探索紀錄失敗')
  } finally { recordSaving.value = false }
}
</script>

<template>
  <section class="task-collection" :class="{ 'task-collection-embedded': !standalone }" aria-label="研究問題">
    <SectionHeader v-if="!standalone" title="研究問題" :count="tasks.data.value?.totalElements" description="整理目前想驗證、理解或改變的問題。">
      <template #actions>
        <RouterLink class="board-link" :to="boardLink">查看所有研究問題</RouterLink>
        <el-button v-if="!experiment?.isArchived" type="primary" :icon="Plus" @click="openCreate">建立研究問題</el-button>
      </template>
    </SectionHeader>

    <div class="task-tools">
      <el-radio-group v-model="status" aria-label="研究問題狀態"><el-radio-button value="ACTIVE">啟用</el-radio-button><el-radio-button value="PAUSED">暫停</el-radio-button><el-radio-button value="RETIRED">退役</el-radio-button></el-radio-group>
      <div class="task-filters">
        <el-select v-model="feelingId" clearable filterable placeholder="全部滋養感受" aria-label="依滋養感受篩選">
          <template #label><NourishmentFeelingBadge v-if="selectedFeeling" :name="selectedFeeling.name" :color="selectedFeeling.colorKey" :archived="selectedFeeling.archived" /></template>
          <el-option v-for="item in feelings.data.value ?? []" :key="item.id" :label="item.name" :value="item.id"><NourishmentFeelingBadge :name="item.name" :color="item.colorKey" :archived="item.archived" /></el-option>
        </el-select>
        <el-select v-if="standalone" v-model="experimentId" clearable filterable placeholder="全部實驗" aria-label="依實驗篩選" :loading="experiments.isPending.value"><el-option v-for="item in experiments.data.value?.content ?? []" :key="item.id" :label="item.title" :value="item.id" /></el-select>
      </div>
    </div>
    <p v-if="tasks.data.value" class="result-summary" aria-live="polite">{{ statusLabel }} · {{ tasks.data.value.totalElements }} 個{{ feelingId || (standalone && experimentId) ? '符合條件的' : '' }}研究問題</p>

    <el-skeleton v-if="tasks.isPending.value" :rows="5" animated />
    <el-result v-else-if="tasks.isError.value" icon="error" title="無法載入研究問題"><template #extra><el-button @click="tasks.refetch()">重新載入</el-button></template></el-result>
    <div v-else-if="tasks.data.value?.content.length" class="task-grid">
      <ExperimentTaskCard v-for="task in tasks.data.value.content" :key="task.id" :task="task" :show-experiment="standalone" :read-only="Boolean(experiment?.isArchived)" :feedback-busy="feedbackBusyId != null || Object.values(feedbackContexts).some(context => context.undoBusy)" :recent-feedback="feedbackContexts[task.id]?.undoAvailable ? feedbackContexts[task.id]?.outcome : null" @open="openTask" @edit="openEdit" @status="setTaskStatus" @delete="deleteTask" @feedback="feedback" @undo-feedback="undoFeedback" @record="openRecord" />
    </div>
    <div v-else class="compact-empty">
      <p>{{ feelingId || (standalone && experimentId) ? '沒有符合條件的研究問題。' : status === 'ACTIVE' ? '還沒有啟用的研究問題。' : `沒有${statusLabel}的研究問題。` }}</p>
      <div class="empty-actions" v-if="feelingId || (standalone && experimentId)">
        <el-button v-if="feelingId" link type="primary" @click="feelingId = undefined">清除感受篩選</el-button>
        <el-button v-if="standalone && experimentId" link type="primary" @click="experimentId = undefined">查看全部實驗</el-button>
      </div>
      <el-button v-else-if="status === 'ACTIVE' && !experiment?.isArchived" type="primary" plain :icon="Plus" @click="openCreate">建立研究問題</el-button>
    </div>
    <el-pagination v-if="(tasks.data.value?.totalElements ?? 0) > (tasks.data.value?.size ?? 12)" :current-page="page + 1" :page-size="tasks.data.value?.size ?? 12" :total="tasks.data.value?.totalElements ?? 0" layout="prev, pager, next" class="task-pagination" @update:current-page="page = $event - 1" />
  </section>

  <ExperimentTaskFormDialog v-model="taskFormVisible" :task="editingTask" :fixed-experiment="experiment" :initial-experiment-id="experimentId" :initial-feeling-id="selectedFeeling && !selectedFeeling.archived ? selectedFeeling.id : undefined" @saved="invalidateTasks" />
  <NourishmentFeelingManagerDialog v-if="standalone" v-model="feelingManagerVisible" />
  <ExperimentRecordEditor :model-value="recordEditorVisible" :experiment-id="recordSourceTask?.experiment.id" :saving="recordSaving" :direction="editorDirection" :task-options="recordSourceTask ? [recordSourceTask] : []" :topic-options="contextTopics.data.value ?? []" :topics-loading="contextTopics.isPending.value" :topics-error="contextTopics.isError.value" :task-context="recordTaskContext" @update:model-value="recordEditorVisible = $event" @retry-topics="contextTopics.refetch()" @undo-feedback="recordSourceTask && undoFeedback(recordSourceTask)" @save="saveRecord" />
</template>

<style scoped>
.task-collection { min-width: 0; }
.task-tools { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-sm); }
.task-collection-embedded .task-tools { margin-top: var(--space-md); justify-content: flex-start; gap: var(--space-sm) var(--space-lg); }
.board-link { color: var(--el-color-primary); font-size: var(--type-secondary); text-decoration: none; }
.board-link:hover { text-decoration: underline; }
.board-link:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 3px; }
.task-filters { display: flex; flex-wrap: wrap; gap: var(--space-xs); }
.task-filters :deep(.el-select) { width: 210px; }
.result-summary { margin: var(--space-sm) 0; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.task-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, max(240px, calc(25% - 12px))), 1fr)); align-items: start; gap: var(--space-md); }
.compact-empty { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-sm); padding: var(--space-lg) 0; color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.task-collection-embedded .compact-empty { padding: var(--space-md) 0; }
.empty-actions { display: flex; flex-wrap: wrap; gap: var(--space-sm); }
.compact-empty p { margin: 0; }
.task-pagination { display: flex; justify-content: flex-end; margin-top: var(--space-lg); }
@media (max-width: 760px) { .task-tools, .task-filters { align-items: stretch; flex-direction: column; } .task-tools :deep(.el-radio-group) { align-self: flex-start; } .task-filters :deep(.el-select) { width: 100%; } .task-grid { grid-template-columns: minmax(0, 1fr); } .task-pagination { justify-content: center; } }
</style>
