<script setup lang="ts">
import { ref } from 'vue'
import { MoreFilled, Star, StarFilled } from '@element-plus/icons-vue'
import type { ExperimentTaskDto, ExperimentTaskOutcome, ExperimentTaskStatus } from '../../types/experimentTask'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import ExpandableText from '../ExpandableText.vue'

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
const feedbackTrigger = ref<{ $el: HTMLButtonElement } | null>(null)
const feedbackPanel = ref<HTMLElement | null>(null)
function closeFeedback() {
  feedbackVisible.value = false
  feedbackTrigger.value?.$el.focus()
}
const clickFeedback = (outcome: ExperimentTaskOutcome) => {
  if (props.recentFeedback === outcome) emit('undoFeedback', props.task)
  else emit('feedback', props.task, outcome)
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
      <div class="task-feeling">
        <span>想感到</span>
        <span class="task-feeling-badge" :title="task.nourishmentFeeling.name"><NourishmentFeelingBadge :name="task.nourishmentFeeling.name" :color="task.nourishmentFeeling.colorKey" :archived="task.nourishmentFeeling.archived" /></span>
        <span v-if="task.status !== 'ACTIVE'" class="task-status">{{ statusLabel(task.status) }}</span>
      </div>
      <div class="task-actions">
        <el-popover v-model:visible="feedbackVisible" trigger="click" placement="bottom-end" :width="240" @after-enter="feedbackPanel?.querySelector('button')?.focus()">
          <template #reference>
            <el-button ref="feedbackTrigger" class="task-record" link type="primary" size="small" :aria-expanded="feedbackVisible" @keydown.esc.stop.prevent="closeFeedback">{{ task.status === 'ACTIVE' && !readOnly ? '＋回饋' : '查看回饋' }}</el-button>
          </template>
          <div ref="feedbackPanel" @keydown.esc.stop.prevent="closeFeedback">
            <div v-if="task.status === 'ACTIVE' && !readOnly" class="feedback-area">
              <p :id="`task-feedback-${task.id}`">這次符合預期嗎？</p>
              <div class="feedback-actions" role="group" :aria-labelledby="`task-feedback-${task.id}`">
                <button v-for="item in ([['POSITIVE', task.positiveCount], ['NEUTRAL', task.neutralCount], ['NEGATIVE', task.negativeCount]] as const)" :key="item[0]" type="button" :class="{ selected: recentFeedback === item[0] }" :aria-pressed="recentFeedback === item[0]" :disabled="feedbackBusy" @click="clickFeedback(item[0])">
                  <el-icon aria-hidden="true"><StarFilled v-if="recentFeedback === item[0]" /><Star v-else /></el-icon><span>{{ ({ POSITIVE: '有', NEUTRAL: '說不上來', NEGATIVE: '相反' } as const)[item[0]] }}</span><strong>{{ item[1] }}</strong>
                </button>
              </div>
            </div>
            <div v-else class="feedback-summary" aria-label="回饋累積">
              <span>有感到 {{ task.positiveCount }}</span><span>說不上來 {{ task.neutralCount }}</span><span>感到相反 {{ task.negativeCount }}</span>
            </div>
          </div>
        </el-popover>
        <template v-if="!readOnly">
        <el-button v-if="task.status === 'ACTIVE'" class="task-record" link type="primary" size="small" @click="emit('record', task)">＋紀錄</el-button>
        <el-dropdown trigger="click" @command="command">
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
        </template>
      </div>
    </header>

    <div class="task-content">
      <h3>{{ task.title }}</h3>
      <ExpandableText v-if="task.description" class="task-description" :content="task.description" :lines="3" />
    </div>

    <RouterLink v-if="showExperiment" class="task-experiment" :to="`/experiments/${task.experiment.id}`">
      來自：{{ task.experiment.title }}
    </RouterLink>

  </article>
</template>

<style scoped>
.task-card { display: flex; flex-direction: column; gap: var(--space-xs); min-width: 0; padding: var(--space-sm); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); background: var(--el-bg-color); box-shadow: var(--shadow-xs); }
.task-card-header, .task-feeling, .task-actions { display: flex; align-items: center; gap: var(--space-xs); }
.task-card-header { justify-content: space-between; min-width: 0; flex-wrap: wrap; }
.task-feeling { flex: 1 1 90px; }
.task-feeling-badge { min-width: 0; max-width: 140px; }
.task-feeling :deep(.feeling-badge) { min-width: 0; }
.task-feeling :deep(.el-tag__content) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.task-feeling { min-width: 0; color: var(--el-text-color-regular); font-size: var(--type-caption); }
.task-feeling > span:first-child { flex: 0 0 auto; font-weight: var(--weight-medium); }
.task-actions { flex: 0 0 auto; margin-left: auto; gap: 2px; }
.task-actions :deep(.el-button + .el-button) { margin-left: 0; }
.task-record { min-height: 28px; padding-inline: 6px; font-size: var(--type-secondary); }
.task-status { padding: 4px 8px; border-radius: 999px; background: var(--el-fill-color); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.task-content h3 { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-card-title); font-weight: var(--weight-semibold); line-height: var(--leading-card-title); overflow-wrap: anywhere; }
.task-description { margin-top: 2px; color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.task-experiment { width: fit-content; max-width: 100%; overflow-wrap: anywhere; color: var(--el-text-color-secondary); font-size: var(--type-meta); text-decoration: none; }
.task-experiment:hover, .task-experiment:focus-visible { color: var(--el-color-primary); text-decoration: underline; }
.task-experiment:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-area { margin: 0; }
.feedback-area p { margin: 0 0 var(--space-xs); color: var(--el-text-color-regular); font-size: var(--type-meta); }
.feedback-actions { display: grid; gap: 6px; }
.feedback-actions button { display: grid; grid-template-columns: 14px minmax(0, 1fr) auto; align-items: center; gap: 3px; min-height: 36px; padding: 6px 5px; border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); background: var(--el-fill-color-blank); color: var(--el-text-color-regular); font: inherit; font-size: var(--type-meta); text-align: left; cursor: pointer; }
.feedback-actions button span { min-width: 0; white-space: nowrap; }
.feedback-actions button:hover:not(:disabled), .feedback-actions button:focus-visible { border-color: var(--el-color-primary-light-5); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.feedback-actions button.selected { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.feedback-actions button:disabled { cursor: wait; opacity: .6; }
.feedback-actions button:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.feedback-actions strong { font-variant-numeric: tabular-nums; }
.feedback-summary { display: flex; flex-wrap: wrap; gap: var(--space-xs) var(--space-sm); margin-top: auto; padding-top: var(--space-sm); border-top: 1px solid var(--el-border-color-lighter); color: var(--el-text-color-secondary); font-size: var(--type-meta); font-variant-numeric: tabular-nums; }
.task-card-inactive { background: var(--el-fill-color-extra-light); }
:global(.danger-item) { color: var(--el-color-danger) !important; }
@media (max-width: 760px) { .feedback-actions button { min-height: 44px; white-space: normal; } }
</style>
