<script setup lang="ts">
import { computed, ref } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { CirclePlus, CirclePlusFilled, MoreFilled, QuestionFilled, Remove, RemoveFilled } from '@element-plus/icons-vue'
import type { ExperimentTaskDto, ExperimentTaskOutcome, ExperimentTaskStatus } from '../../types/experimentTask'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import ExpandableText from '../ExpandableText.vue'
import HistoryDialog from '../ui/HistoryDialog.vue'
import HistoryTimeline from '../ui/HistoryTimeline.vue'
import HistoryEvent from '../ui/HistoryEvent.vue'
import RecordHistoryTrigger from '../ui/RecordHistoryTrigger.vue'
import ExperimentRecordReader from './ExperimentRecordReader.vue'

const props = withDefaults(defineProps<{
  task: ExperimentTaskDto
  showExperiment?: boolean
  readOnly?: boolean
  feedbackBusy?: boolean
  recentFeedback?: ExperimentTaskOutcome | null
}>(), { showExperiment: true, readOnly: false, feedbackBusy: false, recentFeedback: null })

const emit = defineEmits<{
  edit: [task: ExperimentTaskDto]
  status: [task: ExperimentTaskDto, status: ExperimentTaskStatus]
  delete: [task: ExperimentTaskDto]
  feedback: [task: ExperimentTaskDto, outcome: ExperimentTaskOutcome]
  undoFeedback: [task: ExperimentTaskDto]
  record: [task: ExperimentTaskDto]
  open: [task: ExperimentTaskDto]
}>()

const statusLabel = (status: ExperimentTaskStatus) => ({ ACTIVE: '啟用', PAUSED: '暫停', RETIRED: '退役' })[status]
const recordHistoryVisible = ref(false)
const historyPage = ref(0)
const readerVisible = ref(false)
const readingRecord = ref<import('../../types/experiment').ExperimentRecordDto | null>(null)
const recordStatistics = useQuery({
  queryKey: computed(() => ['experiment-task-records', props.task.id, historyPage.value]),
  queryFn: () => experimentTaskApi.listLinkedRecords(props.task.id, historyPage.value, 20),
  enabled: computed(() => recordHistoryVisible.value),
  staleTime: 0,
})
const clickFeedback = (outcome: ExperimentTaskOutcome) => {
  if (props.recentFeedback === outcome) emit('undoFeedback', props.task)
  else emit('feedback', props.task, outcome)
}
const feedbackLabel = (outcome: ExperimentTaskOutcome) => {
  if (outcome === 'NEUTRAL') return '說不上來'
  if (props.task.feelingDirection === 'AVOID') return outcome === 'POSITIVE' ? '有減輕' : '仍然感到或變得更強'
  return outcome === 'POSITIVE' ? '有感到' : '沒有感到或感到相反'
}
const recordLabel = (record: { title: string | null; content: string | null }) =>
  record.title || record.content || '未命名探索紀錄'
const openRecordReader = (record: import('../../types/experiment').ExperimentRecordDto) => {
  readingRecord.value = record
  readerVisible.value = true
}
const command = (value: string) => {
  if (value === 'edit') emit('edit', props.task)
  else if (value === 'delete') emit('delete', props.task)
  else emit('status', props.task, value as ExperimentTaskStatus)
}
const openCard = (event: MouseEvent) => {
  if (!(event.target instanceof Element) || event.target.closest('button, a, input, select, textarea, [role="button"]')) return
  emit('open', props.task)
}
</script>

<template>
  <article class="task-card app-collection-card" :class="{ 'task-card-inactive': task.status !== 'ACTIVE' }" role="link" tabindex="0" :aria-label="`查看研究問題：${task.title}`" @click="openCard" @keydown.enter.self="emit('open', task)" @keydown.space.self.prevent="emit('open', task)">
    <header class="task-card-header">
      <div v-if="task.nourishmentFeeling" class="task-feeling">
        <span>{{ task.feelingDirection === 'AVOID' ? '不想感到' : task.feelingDirection === 'WANT' ? '想感到' : '關注感受' }}</span>
        <span class="task-feeling-badge" :title="task.nourishmentFeeling.name"><NourishmentFeelingBadge :name="task.nourishmentFeeling.name" :color="task.nourishmentFeeling.colorKey" :archived="task.nourishmentFeeling.archived" /></span>
        <span v-if="task.status !== 'ACTIVE'" class="task-status">{{ statusLabel(task.status) }}</span>
      </div>
      <div class="task-header-actions">
        <RouterLink v-if="showExperiment" class="task-experiment" :to="`/experiments/${task.experiment.id}`">
          {{ task.experiment.title }}
        </RouterLink>
        <el-dropdown v-if="!readOnly" trigger="click" @command="command">
          <el-button text circle :icon="MoreFilled" :aria-label="`${task.title} 的更多操作`" />
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="edit">編輯研究問題</el-dropdown-item>
              <el-dropdown-item v-if="task.status !== 'ACTIVE'" command="ACTIVE">恢復為啟用</el-dropdown-item>
              <el-dropdown-item v-if="task.status === 'ACTIVE'" command="PAUSED">暫停研究問題</el-dropdown-item>
              <el-dropdown-item v-if="task.status !== 'RETIRED'" command="RETIRED">退役研究問題</el-dropdown-item>
              <el-dropdown-item divided command="delete" class="danger-item">永久刪除</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <div class="task-content">
      <h3>{{ task.title }}</h3>
      <div v-if="task.description" class="task-analysis"><span>分析/解方</span><ExpandableText :content="task.description" :lines="3" /></div>
    </div>

    <footer class="task-card-bottom">
      <div v-if="task.nourishmentFeeling" class="feedback-actions" role="group" :aria-label="`記錄「${task.nourishmentFeeling.name}」的感受結果`">
        <button v-for="item in ([['NEGATIVE', task.negativeCount], ['NEUTRAL', task.neutralCount], ['POSITIVE', task.positiveCount]] as const)" :key="item[0]" type="button" :class="[`feedback-${item[0].toLowerCase()}`, { selected: recentFeedback === item[0] }]" :aria-label="`${feedbackLabel(item[0])}，${item[1]} 次`" :title="feedbackLabel(item[0])" :aria-pressed="recentFeedback === item[0]" :disabled="feedbackBusy || task.status !== 'ACTIVE' || readOnly" @click="clickFeedback(item[0])">
          <el-icon v-if="item[0] === 'NEGATIVE'"><RemoveFilled v-if="recentFeedback === item[0]" /><Remove v-else /></el-icon>
          <el-icon v-else-if="item[0] === 'POSITIVE'"><CirclePlusFilled v-if="recentFeedback === item[0]" /><CirclePlus v-else /></el-icon>
          <el-icon v-else-if="recentFeedback === item[0]"><QuestionFilled /></el-icon>
          <span v-else class="question-outline" aria-hidden="true">?</span>
          <strong>{{ item[1] }}</strong>
        </button>
      </div>
      <div class="task-actions">
        <el-button v-if="task.status === 'ACTIVE' && !readOnly" class="task-record app-card-record-action" link type="primary" size="small" @click="emit('record', task)">＋紀錄</el-button>
        <RecordHistoryTrigger count-only label="探索紀錄" :count="task.recordCount" @click="historyPage = 0; recordHistoryVisible = true" />
      </div>
    </footer>
  </article>
  <HistoryDialog v-if="recordHistoryVisible" v-model="recordHistoryVisible" title="探索紀錄" :description="`由「${task.title}」留下的探索紀錄。`" width="min(620px, calc(100vw - 32px))">
    <p v-if="recordStatistics.isPending.value" class="history-state">正在讀取…</p>
    <el-button v-else-if="recordStatistics.isError.value" @click="recordStatistics.refetch()">讀取失敗，重試</el-button>
    <HistoryTimeline v-else-if="recordStatistics.data.value?.content.length">
      <HistoryEvent v-for="(record, index) in recordStatistics.data.value.content" :key="record.id" :date="record.recordedOn" date-format="YYYY/MM/DD" :latest="historyPage === 0 && index === 0">
        <button type="button" class="task-record-history-item" @click="openRecordReader(record)"><strong>{{ recordLabel(record) }}</strong><span v-if="record.content">{{ record.content }}</span></button>
      </HistoryEvent>
    </HistoryTimeline>
    <p v-else class="history-state">尚未從這個研究問題留下探索紀錄。</p>
    <el-pagination v-if="(recordStatistics.data.value?.totalPages ?? 0) > 1" class="history-pagination" :current-page="historyPage + 1" :page-size="20" :pager-count="5" :total="recordStatistics.data.value?.totalElements ?? 0" layout="prev, pager, next" @current-change="historyPage = $event - 1" />
  </HistoryDialog>
  <ExperimentRecordReader v-model="readerVisible" :record="readingRecord" :experiment-id="task.experiment.id" :editable="false" />
</template>

<style scoped>
.task-card { container-type: inline-size; display: flex; flex-direction: column; gap: var(--space-xs); min-width: 0; padding: var(--space-md); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); background: var(--el-bg-color); box-shadow: var(--shadow-xs); }
.task-card[role="link"] { cursor: pointer; transition: border-color .2s ease, box-shadow .2s ease, transform .2s ease; }
.task-card[role="link"]:hover, .task-card[role="link"]:focus-visible { border-color: var(--el-color-primary-light-5); box-shadow: var(--el-box-shadow-lighter); transform: translateY(-2px); }
.task-card[role="link"]:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
@media (prefers-reduced-motion: reduce) { .task-card[role="link"] { transition: none; } .task-card[role="link"]:hover, .task-card[role="link"]:focus-visible { transform: none; } }
.task-card-header, .task-feeling, .task-header-actions, .task-actions { display: flex; align-items: center; gap: var(--space-xs); }
.task-card-header { flex-wrap: wrap; justify-content: space-between; min-width: 0; }
.task-feeling { flex: 0 0 auto; min-width: 0; max-width: 100%; color: var(--el-text-color-regular); font-size: var(--type-caption); }
.task-feeling-badge { flex: 0 1 auto; min-width: 0; max-width: 100%; }
.task-feeling :deep(.feeling-badge) { min-width: 0; max-width: 100%; height: auto; min-height: 26px; }
.task-feeling :deep(.el-tag__content) { overflow: visible; text-overflow: clip; white-space: normal; overflow-wrap: anywhere; }
.task-feeling > span:first-child { flex: 0 0 auto; font-weight: var(--weight-medium); }
.task-header-actions { flex: 1 1 72px; justify-content: flex-end; min-width: 0; }
.task-header-actions :deep(.el-button) { flex: 0 0 auto; }
.task-actions { flex: 0 1 auto; min-width: 0; gap: 2px; }
.task-actions :deep(.el-button + .el-button) { margin-left: 0; }
.task-status { padding: 4px 8px; border-radius: 999px; background: var(--el-fill-color); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.task-content h3 { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-card-title); font-weight: var(--weight-semibold); line-height: var(--leading-card-title); overflow-wrap: anywhere; }
.task-analysis { display: grid; gap: 2px; margin-top: var(--space-xs); color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.task-analysis > span { color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: var(--weight-medium); }
.task-card-bottom { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); min-height: 32px; }
.task-experiment { flex: 1 1 auto; min-width: 0; max-width: 140px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--el-text-color-secondary); font-size: var(--type-meta); text-decoration: none; }
.task-experiment:hover, .task-experiment:focus-visible { color: var(--el-color-primary); text-decoration: underline; }
.task-experiment:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-actions { display: flex; flex: 0 1 auto; justify-content: flex-start; gap: var(--space-xs); min-width: 0; }
.feedback-actions button { display: inline-flex; align-items: center; justify-content: center; gap: 4px; min-width: 42px; min-height: 32px; padding: 4px 6px; border: 0; border-radius: 999px; background: transparent; color: var(--el-text-color-secondary); font: inherit; font-size: var(--type-meta); cursor: pointer; transition: color .2s ease, opacity .2s ease, transform .2s ease; }
.feedback-actions button :deep(.el-icon), .question-outline { width: 18px; height: 18px; font-size: 18px; }
.question-outline { display: inline-flex; align-items: center; justify-content: center; border: 1.5px solid currentColor; border-radius: 50%; font-size: 12px; font-weight: var(--weight-semibold); line-height: 1; }
.feedback-actions button:hover:not(:disabled) { color: var(--el-color-primary); transform: translateY(-2px); }
.feedback-actions button:active:not(:disabled) { transform: scale(.94); }
.feedback-actions button.selected { color: var(--el-color-primary); }
.feedback-actions button.selected :deep(.el-icon), .feedback-actions button.selected .question-outline { animation: feedback-pop .3s ease; }
.feedback-actions button:disabled { cursor: not-allowed; opacity: .5; }
.feedback-actions button:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-actions strong { font-variant-numeric: tabular-nums; }
.feedback-actions button.feedback-positive.selected { color: var(--el-color-success-dark-2); }
.feedback-actions button.feedback-negative.selected { color: var(--el-color-danger-dark-2); }
@keyframes feedback-pop { 0% { transform: scale(.82); } 60% { transform: scale(1.18); } 100% { transform: scale(1); } }
.history-state { color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.task-record-history-item { display: grid; width: 100%; min-width: 0; gap: var(--space-xs); padding: 0; border: 0; background: transparent; color: inherit; font: inherit; text-align: left; overflow-wrap: anywhere; cursor: pointer; }
.task-record-history-item strong { color: var(--el-text-color-primary); font-size: var(--type-card-title); }
.task-record-history-item span { display: -webkit-box; overflow: hidden; color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.task-record-history-item:hover strong, .task-record-history-item:focus-visible strong { color: var(--el-color-primary); text-decoration: underline; }
.task-record-history-item:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.history-pagination { display:flex; justify-content:center; margin-top:var(--space-md); }
.task-card-inactive { background: var(--el-fill-color-extra-light); }
:global(.danger-item) { color: var(--el-color-danger) !important; }
@media (max-width: 760px) { .task-card-bottom { flex-wrap: wrap; } .feedback-actions button { min-width: 40px; min-height: 40px; } .task-actions { margin-left: auto; } }
@media (prefers-reduced-motion: reduce) { .feedback-actions button { transition: none; } .feedback-actions button.selected :deep(.el-icon), .feedback-actions button.selected .question-outline { animation: none; } }
</style>
