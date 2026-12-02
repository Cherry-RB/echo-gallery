<script setup lang="ts">
import { computed, ref } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { MoreFilled } from '@element-plus/icons-vue'
import type { ExperimentTaskDto, ExperimentTaskOutcome, ExperimentTaskStatus } from '../../types/experimentTask'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import ExpandableText from '../ExpandableText.vue'
import AppDialog from '../AppDialog.vue'
import HistoryDialog from '../ui/HistoryDialog.vue'
import HistoryTimeline from '../ui/HistoryTimeline.vue'
import HistoryEvent from '../ui/HistoryEvent.vue'
import RecordCount from '../ui/RecordCount.vue'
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
}>()

const statusLabel = (status: ExperimentTaskStatus) => ({ ACTIVE: '啟用', PAUSED: '暫停', RETIRED: '退役' })[status]
const feedbackVisible = ref(false)
const recordHistoryVisible = ref(false)
const readerVisible = ref(false)
const readingRecord = ref<import('../../types/experiment').ExperimentRecordDto | null>(null)
const recordStatistics = useQuery({
  queryKey: computed(() => ['experiment-task-records', props.task.id]),
  queryFn: () => experimentTaskApi.listLinkedRecords(props.task.id, 0, 50),
  enabled: computed(() => recordHistoryVisible.value),
  staleTime: 0,
})
const clickFeedback = (outcome: ExperimentTaskOutcome) => {
  if (props.recentFeedback === outcome) emit('undoFeedback', props.task)
  else emit('feedback', props.task, outcome)
}
const feedbackTotal = computed(() => props.task.positiveCount + props.task.neutralCount + props.task.negativeCount)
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
</script>

<template>
  <article class="task-card" :class="{ 'task-card-inactive': task.status !== 'ACTIVE' }">
    <header class="task-card-header">
      <div v-if="task.nourishmentFeeling" class="task-feeling">
        <span>想感到</span>
        <span class="task-feeling-badge" :title="task.nourishmentFeeling.name"><NourishmentFeelingBadge :name="task.nourishmentFeeling.name" :color="task.nourishmentFeeling.colorKey" :archived="task.nourishmentFeeling.archived" /></span>
        <span v-if="task.status !== 'ACTIVE'" class="task-status">{{ statusLabel(task.status) }}</span>
      </div>
      <RouterLink v-if="showExperiment" class="task-experiment" :to="`/experiments/${task.experiment.id}`">
        來自：{{ task.experiment.title }}
      </RouterLink>
    </header>

    <div class="task-content">
      <h3>{{ task.title }}</h3>
      <ExpandableText v-if="task.description" class="task-description" :content="task.description" :lines="3" />
    </div>

    <footer class="task-footer">
      <div class="task-actions">
        <div class="task-action-group">
          <button v-if="task.nourishmentFeeling" type="button" class="task-record task-feedback-trigger" @click="feedbackVisible = true">
            <span>{{ task.status === 'ACTIVE' && !readOnly ? '＋回饋' : '查看回饋' }}</span>
            <RecordCount :count="feedbackTotal" />
          </button>
        </div>
        <el-button v-if="task.status === 'ACTIVE' && !readOnly" class="task-record" link type="primary" size="small" @click="emit('record', task)">＋紀錄</el-button>
        <RecordHistoryTrigger count-only label="探索紀錄" :count="task.recordCount" @click="recordHistoryVisible = true" />
      </div>
      <el-dropdown v-if="!readOnly" trigger="click" @command="command">
        <el-button text circle :icon="MoreFilled" :aria-label="`${task.title} 的更多操作`" />
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="edit">編輯任務牌</el-dropdown-item>
            <el-dropdown-item v-if="task.status !== 'ACTIVE'" command="ACTIVE">恢復為啟用</el-dropdown-item>
            <el-dropdown-item v-if="task.status === 'ACTIVE'" command="PAUSED">暫停任務牌</el-dropdown-item>
            <el-dropdown-item v-if="task.status !== 'RETIRED'" command="RETIRED">退役任務牌</el-dropdown-item>
            <el-dropdown-item divided command="delete" class="danger-item">永久刪除</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </footer>

  </article>
  <AppDialog v-model="feedbackVisible" title="回饋" pattern="compact-form" width="min(420px, calc(100vw - 32px))">
    <p v-if="task.nourishmentFeeling" class="feedback-dialog-question">這次符合預期嗎？</p>
    <div v-if="task.nourishmentFeeling" class="feedback-actions feedback-actions--dialog" role="group" aria-label="選擇本次回饋">
      <button v-for="item in ([['POSITIVE', task.positiveCount, '↗', '有感到目標感受'], ['NEUTRAL', task.neutralCount, '→', '說不上來'], ['NEGATIVE', task.negativeCount, '↘', '感到相反']] as const)" :key="item[0]" type="button" :class="[`feedback-${item[0].toLowerCase()}`, { selected: recentFeedback === item[0] }]" :aria-pressed="recentFeedback === item[0]" :disabled="feedbackBusy || task.status !== 'ACTIVE' || readOnly" @click="clickFeedback(item[0])">
        <span aria-hidden="true">{{ item[2] }}</span><span>{{ item[3] }}</span><strong>{{ item[1] }}</strong>
      </button>
    </div>
    <p v-if="!task.nourishmentFeeling" class="feedback-dialog-hint">這張任務沒有設定期待感受，因此不需要回饋。</p>
    <p v-else-if="task.status !== 'ACTIVE' || readOnly" class="feedback-dialog-hint">此任務目前不可新增回饋。</p>
    <template #footer><el-button @click="feedbackVisible = false">關閉</el-button></template>
  </AppDialog>
  <HistoryDialog v-if="recordHistoryVisible" v-model="recordHistoryVisible" title="探索紀錄" :description="`由「${task.title}」留下的探索紀錄。`" width="min(620px, calc(100vw - 32px))">
    <p v-if="recordStatistics.isPending.value" class="history-state">正在讀取…</p>
    <el-button v-else-if="recordStatistics.isError.value" @click="recordStatistics.refetch()">讀取失敗，重試</el-button>
    <HistoryTimeline v-else-if="recordStatistics.data.value?.content.length">
      <HistoryEvent v-for="(record, index) in recordStatistics.data.value.content" :key="record.id" :date="record.recordedOn" date-format="YYYY/MM/DD" :latest="index === 0">
        <button type="button" class="task-record-history-item" @click="openRecordReader(record)"><strong>{{ recordLabel(record) }}</strong><span v-if="record.content">{{ record.content }}</span></button>
      </HistoryEvent>
    </HistoryTimeline>
    <p v-else class="history-state">尚未從這張任務留下探索紀錄。</p>
  </HistoryDialog>
  <ExperimentRecordReader v-model="readerVisible" :record="readingRecord" :experiment-id="task.experiment.id" :editable="false" />
</template>

<style scoped>
.task-card { container-type: inline-size; display: flex; flex-direction: column; gap: var(--space-xs); min-width: 0; padding: var(--space-sm); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); background: var(--el-bg-color); box-shadow: var(--shadow-xs); }
.task-card-header, .task-feeling, .task-actions, .task-action-group { display: flex; align-items: center; gap: var(--space-xs); }
.task-card-header { justify-content: space-between; min-width: 0; }
.task-feeling { flex: 1 1 90px; }
.task-feeling-badge { min-width: 0; max-width: 140px; }
.task-feeling :deep(.feeling-badge) { min-width: 0; }
.task-feeling :deep(.el-tag__content) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.task-feeling { min-width: 0; color: var(--el-text-color-regular); font-size: var(--type-caption); }
.task-feeling > span:first-child { flex: 0 0 auto; font-weight: var(--weight-medium); }
.task-actions { flex: 0 1 auto; min-width: 0; gap: 2px; }
.task-actions :deep(.el-button + .el-button) { margin-left: 0; }
.task-record { min-height: 28px; padding-inline: 6px; font-size: var(--type-secondary); }
.task-action-group { gap: 2px; }
.task-feedback-trigger { display: inline-flex; align-items: center; gap: var(--space-xs); border: 0; background: transparent; color: var(--el-color-primary); cursor: pointer; font-family: inherit; line-height: var(--leading-ui); white-space: nowrap; }
.task-feedback-trigger:hover, .task-feedback-trigger:focus-visible { color: var(--el-color-primary-light-3); }
.task-feedback-trigger:hover :deep(.record-count), .task-feedback-trigger:focus-visible :deep(.record-count) { border-color: var(--el-color-primary); background: var(--el-color-primary-light-8); }
.task-feedback-trigger:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.task-status { padding: 4px 8px; border-radius: 999px; background: var(--el-fill-color); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.task-content h3 { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-card-title); font-weight: var(--weight-semibold); line-height: var(--leading-card-title); overflow-wrap: anywhere; }
.task-description { margin-top: 2px; color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.task-footer { display: flex; align-items: center; justify-content: space-between; gap: var(--space-xs); min-height: 28px; }
.task-experiment { flex: 0 1 auto; min-width: 0; max-width: 50%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--el-text-color-secondary); font-size: var(--type-meta); text-decoration: none; }
.task-footer :deep(.el-button) { flex: 0 0 auto; }
.task-experiment:hover, .task-experiment:focus-visible { color: var(--el-color-primary); text-decoration: underline; }
.task-experiment:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-actions { display: grid; gap: 6px; }
.feedback-actions button { display: grid; grid-template-columns: 14px minmax(0, 1fr) auto; align-items: center; gap: 3px; min-height: 36px; padding: 6px 5px; border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); background: var(--el-fill-color-blank); color: var(--el-text-color-regular); font: inherit; font-size: var(--type-meta); text-align: left; cursor: pointer; }
.feedback-actions button span { min-width: 0; white-space: nowrap; }
.feedback-actions button:hover:not(:disabled), .feedback-actions button:focus-visible { border-color: var(--el-color-primary-light-5); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.feedback-actions button.selected { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.feedback-actions button:disabled { cursor: wait; opacity: .6; }
.feedback-actions button:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-actions strong { font-variant-numeric: tabular-nums; }
.feedback-dialog-question { margin: 0 0 var(--space-sm); color: var(--el-text-color-regular); font-size: var(--type-secondary); }
.feedback-actions--dialog button { min-height: 42px; padding-inline: var(--space-sm); border-color: transparent; }
.feedback-actions--dialog button.feedback-positive { background: var(--el-color-success-light-9); color: var(--el-color-success-dark-2); }
.feedback-actions--dialog button.feedback-neutral { background: var(--el-fill-color-light); color: var(--el-text-color-regular); }
.feedback-actions--dialog button.feedback-negative { background: var(--el-color-danger-light-9); color: var(--el-color-danger-dark-2); }
.feedback-actions--dialog button.feedback-positive:hover:not(:disabled), .feedback-actions--dialog button.feedback-positive:focus-visible, .feedback-actions--dialog button.feedback-positive.selected { border-color: var(--el-color-success); background: var(--el-color-success-light-8); color: var(--el-color-success-dark-2); }
.feedback-actions--dialog button.feedback-neutral:hover:not(:disabled), .feedback-actions--dialog button.feedback-neutral:focus-visible, .feedback-actions--dialog button.feedback-neutral.selected { border-color: var(--el-border-color-dark); background: var(--el-fill-color); color: var(--el-text-color-primary); }
.feedback-actions--dialog button.feedback-negative:hover:not(:disabled), .feedback-actions--dialog button.feedback-negative:focus-visible, .feedback-actions--dialog button.feedback-negative.selected { border-color: var(--el-color-danger); background: var(--el-color-danger-light-8); color: var(--el-color-danger-dark-2); }
.feedback-dialog-hint, .history-state { color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.task-record-history-item { display: grid; width: 100%; gap: var(--space-xs); padding: 0; border: 0; background: transparent; color: inherit; font: inherit; text-align: left; cursor: pointer; }
.task-record-history-item strong { color: var(--el-text-color-primary); font-size: var(--type-card-title); }
.task-record-history-item span { display: -webkit-box; overflow: hidden; color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.task-record-history-item:hover strong, .task-record-history-item:focus-visible strong { color: var(--el-color-primary); text-decoration: underline; }
.task-record-history-item:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.task-card-inactive { background: var(--el-fill-color-extra-light); }
:global(.danger-item) { color: var(--el-color-danger) !important; }
@media (max-width: 760px) { .feedback-actions button { min-height: 44px; white-space: normal; } }
</style>
