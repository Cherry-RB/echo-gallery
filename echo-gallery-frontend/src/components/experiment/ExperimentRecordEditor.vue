<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import AppDialog from '../AppDialog.vue'
import FieldCounter from '../ui/FieldCounter.vue'
import ExpandableText from '../ExpandableText.vue'
import type { ExperimentRecordDto, ExperimentRecordHighlight, ExperimentRecordRequest, ExperimentTopicDto } from '../../types/experiment'
import type { ExperimentTaskDto, ExperimentTaskOutcome } from '../../types/experimentTask'

const props = defineProps<{
  modelValue: boolean
  record?: ExperimentRecordDto | null
  initialPracticeText?: string | null
  saving?: boolean
  direction?: string | null
  pinnedPractices?: string[]
  recentPractices?: string[]
  topicOptions?: ExperimentTopicDto[]
  topicsLoading?: boolean
  topicsError?: boolean
  taskContext?: {
    task: ExperimentTaskDto
    outcome?: ExperimentTaskOutcome
    undoAvailable: boolean
    undoBusy?: boolean
    feedbackUndone?: boolean
    undoMessage?: string | null
  } | null
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  save: [value: ExperimentRecordRequest]
  retryTopics: []
  undoFeedback: []
}>()
const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const form = reactive<ExperimentRecordRequest>({
  title: '', content: '', practiceText: '', recordedOn: today(), understandingNode: false,
  methodCandidate: false, highlight: 'GENERAL', topicIds: [],
  sourceTaskCardId: null,
})
const writingHelpVisible = ref(false)
const contentField = ref<{ focus: () => void }>()
const practicePickerVisible = ref(false)
const advancedOpen = ref(false)

watch(() => [props.modelValue, props.record, props.initialPracticeText] as const, ([visible, record, initialPracticeText]) => {
  if (!visible) return
  writingHelpVisible.value = false
  practicePickerVisible.value = false
  advancedOpen.value = false
  Object.assign(form, record
    ? { title: record.title ?? '', content: record.content ?? '', practiceText: record.practiceText ?? '', recordedOn: record.recordedOn, understandingNode: record.understandingNode, methodCandidate: record.methodCandidate, highlight: record.highlight, topicIds: record.topics?.map(topic => topic.id) ?? [], sourceTaskCardId: record.sourceTaskCard?.id ?? null, expectedVersion: record.version }
    : { title: '', content: '', practiceText: initialPracticeText ?? '', recordedOn: today(), understandingNode: false, methodCandidate: false, highlight: 'GENERAL', topicIds: [], sourceTaskCardId: props.taskContext?.task.id ?? null, expectedVersion: undefined })
}, { immediate: true })

const hasText = computed(() => [form.title, form.content, form.practiceText].some(value => Boolean(value?.trim())))
const canSave = computed(() => hasText.value && Boolean(form.recordedOn) && !props.saving)
const highlights: Array<{ value: ExperimentRecordHighlight; label: string }> = [
  { value: 'GENERAL', label: '一般' }, { value: 'GAIN', label: '有所收穫' },
  { value: 'CHALLENGE_OVERCOME', label: '克服困難' }, { value: 'PEAK_EXPERIENCE', label: '高峰體驗' },
]
const submit = () => {
  if (!canSave.value) return
  emit('save', { ...form, title: form.title?.trim() || null, content: form.content?.trim() || null, practiceText: form.practiceText?.trim() || null })
}
const usePractice = (practice: string) => { form.practiceText = practice; practicePickerVisible.value = false }
const outcomeLabel = (outcome: ExperimentTaskOutcome) => ({ POSITIVE: '有感到', NEUTRAL: '說不上來', NEGATIVE: '感到相反' })[outcome]
const dialogTitle = computed(() => props.record ? '編輯探索紀錄' : props.taskContext?.outcome ? '留下探索紀錄（選填）' : '新增探索紀錄')
</script>

<template>
  <AppDialog class="record-dialog" :model-value="modelValue" :title="dialogTitle" :busy="saving" :draft="form" width="min(680px, calc(100vw - 32px))" scroll-body @opened="contentField?.focus()" @update:model-value="emit('update:modelValue', $event)">
    <section v-if="taskContext" class="task-context" aria-live="polite">
      <div class="task-context-heading">
        <strong v-if="taskContext.feedbackUndone">剛才的回饋已復原</strong>
        <strong v-else-if="taskContext.outcome">已記下：{{ outcomeLabel(taskContext.outcome) }}「{{ taskContext.task.nourishmentFeeling.name }}」</strong>
        <strong v-else>來自任務：{{ taskContext.task.title }}</strong>
        <el-button v-if="taskContext.outcome && taskContext.undoAvailable" link type="primary" :loading="taskContext.undoBusy" @click="emit('undoFeedback')">復原回饋</el-button>
      </div>
      <p v-if="taskContext.outcome">來自任務：{{ taskContext.task.title }}</p>
      <p v-if="taskContext.undoMessage" class="undo-message">{{ taskContext.undoMessage }}</p>
      <p v-if="taskContext.outcome">{{ taskContext.feedbackUndone ? '回饋已撤回，仍可選擇留下探索紀錄。' : '回饋已保存；沒有想記的內容，可以直接略過。' }}</p>
    </section>
    <el-form class="app-record-form record-form" label-position="top" :disabled="saving" @submit.prevent="submit">
      <el-form-item label="內容" class="record-content-field">
        <el-input ref="contentField" v-model="form.content" type="textarea" :rows="5" maxlength="10000" aria-label="紀錄內容" placeholder="記下這次做了什麼、發現什麼，或讀到什麼值得再試。" />
        <div class="content-assistance"><FieldCounter v-if="form.content" :value="form.content" :limit="10000" /><button type="button" class="writing-help" :disabled="saving" :aria-expanded="writingHelpVisible" @click="writingHelpVisible = !writingHelpVisible">不知道怎麼寫？</button></div>
        <p v-if="writingHelpVisible" class="writing-examples">可從「我做了什麼」、「我發現什麼」或「下一步想試什麼」擇一開始。</p>
      </el-form-item>
      <div class="record-essential-fields">
        <el-form-item label="紀錄日期" required :error="!form.recordedOn ? '請選擇紀錄日期。' : undefined"><el-date-picker v-model="form.recordedOn" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item v-if="topicOptions" label="主題">
          <el-select v-model="form.topicIds" multiple filterable clearable collapse-tags :max-collapse-tags="3" :loading="topicsLoading" :disabled="saving || topicsError" placeholder="選擇主題" aria-label="紀錄主題">
            <el-option v-for="topic in topicOptions" :key="topic.id" :label="topic.name" :value="topic.id" />
          </el-select>
          <p v-if="topicsError" class="field-status" role="alert">無法載入主題。<el-button link type="primary" size="small" @click="emit('retryTopics')">重試</el-button></p>
          <p v-else-if="!topicsLoading && !topicOptions?.length" class="field-status">尚未建立主題，可由左側主題目錄進入管理。</p>
        </el-form-item>
      </div>
      <p v-if="!hasText" class="validation-hint">內容、標題或做法至少填一項。</p>
      <details class="record-advanced" :open="advancedOpen" @toggle="advancedOpen = ($event.target as HTMLDetailsElement).open">
        <summary><span>更多整理選項</span><span class="disclosure-toggle" aria-hidden="true"><span class="when-closed">展開</span><span class="when-open">收合</span></span></summary>
        <div class="advanced-fields">
          <div v-if="direction" class="direction-context">
            <span class="record-label"><strong>終點</strong>｜想達成的改變</span>
            <ExpandableText :content="direction" :lines="5" />
          </div>
          <el-form-item label="標題">
            <el-input v-model="form.title" maxlength="255" aria-label="紀錄標題" />
            <FieldCounter v-if="form.title" :value="form.title" :limit="255" />
          </el-form-item>
          <el-form-item label="做法">
            <el-input v-model="form.practiceText" type="textarea" :autosize="{ minRows: 1, maxRows: 5 }" maxlength="10000" aria-label="紀錄做法" placeholder="這次怎麼做，或接下來想試什麼？" />
            <div class="practice-assistance">
              <FieldCounter v-if="form.practiceText" :value="form.practiceText" :limit="10000" />
              <el-popover v-if="pinnedPractices?.length || recentPractices?.length" v-model:visible="practicePickerVisible" placement="bottom-end" :width="280" trigger="click">
                <template #reference><el-button text type="primary" size="small" :disabled="saving">選用做法</el-button></template>
                <div class="practice-options">
                  <section v-if="pinnedPractices?.length"><h4>常用做法</h4><button v-for="practice in pinnedPractices" :key="practice" type="button" :disabled="saving" @click="usePractice(practice)">{{ practice }}</button></section>
                  <section v-if="recentPractices?.length"><h4>最近做法</h4><button v-for="practice in recentPractices" :key="practice" type="button" :disabled="saving" @click="usePractice(practice)">{{ practice }}</button></section>
                </div>
              </el-popover>
            </div>
          </el-form-item>
          <div class="advanced-options">
            <el-form-item label="標記"><div class="mark-options"><el-checkbox v-model="form.understandingNode">理解節點</el-checkbox><el-checkbox v-model="form.methodCandidate">方法備選</el-checkbox></div></el-form-item>
            <el-form-item label="本次亮點" class="highlight-field"><el-radio-group v-model="form.highlight"><el-radio v-for="item in highlights" :key="item.value" :value="item.value">{{ item.label }}</el-radio></el-radio-group></el-form-item>
          </div>
        </div>
      </details>
    </el-form>
    <template #footer="{ requestClose }"><el-button :disabled="saving" @click="requestClose">{{ taskContext?.outcome ? '略過' : '取消' }}</el-button><el-button type="primary" :loading="saving" :disabled="!canSave" @click="submit">儲存紀錄</el-button></template>
  </AppDialog>
</template>

<style scoped src="./experimentRecordDialog.css"></style>

<style scoped>
.direction-context { margin-bottom: var(--space-md); padding-bottom: var(--space-sm); border-bottom: 1px solid var(--el-border-color-lighter); }
.task-context { margin-bottom: var(--space-md); padding: var(--space-sm); border: 1px solid var(--el-color-primary-light-8); border-radius: var(--radius-md); background: var(--el-color-primary-light-9); }
.task-context-heading { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); }
.task-context p { margin: 4px 0 0; color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.task-context .undo-message { color: var(--el-color-warning-dark-2); }
.direction-context .record-label { display: block; color: var(--el-color-primary); }
.direction-context strong { font-weight: var(--weight-semibold); }
.direction-context :deep(.expandable-content) { color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.record-form :deep(.el-form-item__label) { color: var(--el-text-color-secondary); }
.record-form :deep(.el-form-item__content) { display: flex; flex-direction: column; align-items: stretch; min-width: 0; }
.record-form :deep(.el-input), .record-form :deep(.el-textarea), .record-form :deep(.el-date-editor) { width: 100%; min-width: 0; }
.record-form :deep(.el-textarea__inner) { font-size: var(--type-secondary); line-height: var(--leading-ui); }
.content-assistance, .practice-assistance { display: flex; align-items: baseline; justify-content: space-between; flex-wrap: wrap; gap: var(--space-xs); width: 100%; }
.content-assistance :deep(.app-field-counter), .practice-assistance :deep(.app-field-counter) { width: auto; }
.validation-hint, .writing-examples, .field-status { margin: 0; color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.writing-examples { margin-top: var(--space-xs); }
.writing-help { padding: 0; border: 0; background: transparent; color: var(--el-color-primary); font: inherit; font-size: var(--type-meta); line-height: var(--leading-ui); cursor: pointer; }
.writing-help:disabled { opacity: .6; cursor: default; }
.practice-options { max-height: 300px; overflow-y: auto; }
.practice-options section + section { margin-top: var(--space-sm); padding-top: var(--space-sm); border-top: 1px solid var(--el-border-color-lighter); }
.practice-options h4 { margin: 0 0 var(--space-xs); color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: var(--weight-medium); }
.practice-options button { display: block; width: 100%; border: 0; border-radius: var(--radius-sm); padding: var(--space-xs); background: transparent; color: var(--el-text-color-regular); font: inherit; font-size: var(--type-secondary); line-height: var(--leading-ui); text-align: left; white-space: normal; overflow-wrap: anywhere; cursor: pointer; }
.practice-options button:hover, .practice-options button:focus-visible { color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.practice-options button:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: -2px; }
.record-essential-fields { display: grid; grid-template-columns: minmax(210px, .65fr) minmax(0, 1.35fr); gap: 0 var(--space-md); }
.record-essential-fields :deep(.el-form-item:last-child) { margin-bottom: var(--space-md); }
.record-advanced { margin-top: var(--space-sm); padding: var(--space-sm); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-md); background: var(--surface-summary); }
.record-advanced summary { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); color: var(--el-text-color-regular); font-size: var(--type-secondary); font-weight: var(--weight-medium); cursor: pointer; }
.record-advanced summary::-webkit-details-marker { display: none; }
.record-advanced .when-open { display: none; }
.record-advanced[open] .when-closed { display: none; }
.record-advanced[open] .when-open { display: inline; }
.advanced-fields { padding-top: var(--space-md); }
.advanced-options { display: grid; grid-template-columns: minmax(210px, .65fr) minmax(0, 1.35fr); gap: 0 var(--space-md); }
.mark-options { display: flex; flex-wrap: wrap; gap: 0 var(--space-sm); }
.mark-options :deep(.el-checkbox), .advanced-options :deep(.el-radio) { margin-right: 0; }
.advanced-options :deep(.el-form-item:last-child) { margin-bottom: 0; }
.advanced-options :deep(.el-radio-group) { display: flex; flex-wrap: nowrap; gap: 0 var(--space-xs); }
.advanced-options :deep(.el-radio) { white-space: nowrap; }
@media (max-width: 760px) { .record-essential-fields, .advanced-options { grid-template-columns: minmax(0, 1fr); } }
</style>
