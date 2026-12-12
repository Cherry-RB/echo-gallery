<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import FieldCounter from '../ui/FieldCounter.vue'
import ExpandableText from '../ExpandableText.vue'
import type { CardDto } from '../../types/card'
import type { ExperimentRecordDto, ExperimentRecordHighlight, ExperimentRecordReferenceDto, ExperimentRecordReferenceRequest, ExperimentRecordRequest, ExperimentTopicDto, ExperimentTemplateDto } from '../../types/experiment'
import type { ExperimentTaskDto, ExperimentTaskOutcome } from '../../types/experimentTask'
import CardPickerDialog from '../CardPickerDialog.vue'
import { experimentApi } from '../../utils/api/experimentApi'

const props = defineProps<{
  modelValue: boolean
  record?: ExperimentRecordDto | null
  saving?: boolean
  direction?: string | null
  taskOptions?: ExperimentTaskDto[]
  references?: ExperimentRecordReferenceDto[]
  referencesLoading?: boolean
  referencesError?: boolean
  topicOptions?: ExperimentTopicDto[]
  topicsLoading?: boolean
  topicsError?: boolean
  initialTopicIds?: number[]
  initialTaskId?: number | null
  initialTemplate?: ExperimentTemplateDto | null
  experimentId?: number | null
  initialMethod?: { id: number; method: string; archived: boolean } | null
  taskContext?: {
    task: ExperimentTaskDto
    outcome?: ExperimentTaskOutcome
    undoAvailable: boolean
    undoBusy?: boolean
    feedbackUndone?: boolean
    undoMessage?: string | null
  } | null
}>()
const client = useQueryClient()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  save: [value: ExperimentRecordRequest]
  retryReferences: []
  retryTopics: []
  undoFeedback: []
}>()
const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const form = reactive<ExperimentRecordRequest>({
  title: '', content: '', recordedOn: today(), understandingNode: false,
  methodCandidate: false, highlight: 'GENERAL', topicIds: [],
  linkedTaskCardId: null, references: [],
})
const writingHelpVisible = ref(false)
const contentField = ref<{ focus: () => void }>()
const advancedOpen = ref(false)
const cardPickerVisible = ref(false)
const createMethodVisible = ref(false)
const newMethod = ref('')
const createdMethod = ref<ExperimentTemplateDto | null>(null)
watch(createMethodVisible, visible => { if (!visible) newMethod.value = '' })
const createMethod = useMutation({
  mutationFn: () => experimentApi.createTemplate({ experimentId: props.experimentId!, method: newMethod.value.trim(), preset: { linkedTaskCardId: null, topicIds: [], title: '', content: '', understandingNode: false, methodCandidate: false, highlight: 'GENERAL', references: [] } }),
  onSuccess: async template => {
    form.linkedTemplateId = template.id
    createdMethod.value = template
    createMethodVisible.value = false
    newMethod.value = ''
    await client.invalidateQueries({ queryKey: ['experiment-templates'] })
    ElMessage.success('試法已建立並帶入；探索紀錄尚未儲存。')
  },
  onError: () => ElMessage.error('無法新增試法，請稍後再試。'),
})
const submitMethod = () => { if (props.experimentId && newMethod.value.trim() && !createMethod.isPending.value) createMethod.mutate() }
const templateOptions = useQuery({
  queryKey: computed(() => ['experiment-templates', 'record-options', props.experimentId]),
  enabled: computed(() => props.modelValue && props.experimentId != null),
  queryFn: async () => {
    const first = await experimentApi.getTemplates({ experimentId: props.experimentId!, archived: false, size: 50 })
    const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, i) => experimentApi.getTemplates({ experimentId: props.experimentId!, archived: false, page: i + 1, size: 50 })))
    return [...first.content, ...rest.flatMap(page => page.content)]
  },
})
const originalMethod = computed(() => props.record ? props.record.linkedTemplate : props.initialTemplate ?? props.initialMethod)
type ReferenceDraft = ExperimentRecordReferenceRequest & { title?: string | null }
const referenceEntries = ref<ReferenceDraft[]>([])

const toReferenceDrafts = (references: ExperimentRecordReferenceDto[]): ReferenceDraft[] => references.map(reference => ({
  kind: reference.kind,
  cardId: reference.cardId,
  title: reference.title,
  url: reference.url,
  label: reference.label,
}))

watch(() => [props.modelValue, props.record] as const, ([visible, record]) => {
  if (!visible) { createMethodVisible.value = false; createdMethod.value = null; return }
  createdMethod.value = null
  writingHelpVisible.value = false
  form.linkedTemplateId = record ? record.linkedTemplate?.id ?? null : props.initialTemplate?.id ?? props.initialMethod?.id ?? null
  advancedOpen.value = false
  referenceEntries.value = record && props.references ? toReferenceDrafts(props.references) : !record ? (props.initialTemplate?.preset.references ?? []).map(reference => ({ ...reference })) : []
  const preset = props.initialTemplate?.preset
  Object.assign(form, record
    ? { title: record.title ?? '', content: record.content ?? '', recordedOn: record.recordedOn, understandingNode: record.understandingNode, methodCandidate: record.methodCandidate, highlight: record.highlight, topicIds: record.topics?.map(topic => topic.id) ?? [], linkedTaskCardId: record.linkedTaskCard?.id ?? null, references: referenceEntries.value, expectedVersion: record.version }
    : { title: preset?.title ?? '', content: preset?.content ?? '', recordedOn: today(), understandingNode: preset?.understandingNode ?? false, methodCandidate: preset?.methodCandidate ?? false, highlight: preset?.highlight ?? 'GENERAL', topicIds: [...(preset?.topicIds ?? props.initialTopicIds ?? [])], linkedTaskCardId: preset?.linkedTaskCardId ?? props.initialTaskId ?? props.taskContext?.task.id ?? null, references: referenceEntries.value, expectedVersion: undefined })
}, { immediate: true })

watch(() => props.references, references => {
  if (!props.modelValue || !props.record || !references) return
  referenceEntries.value = toReferenceDrafts(references)
  form.references = referenceEntries.value
})

const referencesReady = computed(() => !props.record || props.references !== undefined)
const hasText = computed(() => [form.title, form.content].some(value => Boolean(value?.trim())))
const canSave = computed(() => referencesReady.value && hasText.value && Boolean(form.recordedOn) && !props.saving)
const highlights: Array<{ value: ExperimentRecordHighlight; label: string }> = [
  { value: 'GENERAL', label: '一般' }, { value: 'GAIN', label: '有所收穫' },
  { value: 'CHALLENGE_OVERCOME', label: '克服困難' }, { value: 'PEAK_EXPERIENCE', label: '高峰體驗' },
]
const submit = () => {
  if (!canSave.value) return
  const references = referenceEntries.value.map(reference => ({
    kind: reference.kind,
    cardId: reference.cardId,
    url: reference.url,
    label: reference.label,
  }))
  emit('save', { ...form, title: form.title?.trim() || null, content: form.content?.trim() || null, references,
    linkedTemplateId: form.linkedTemplateId ?? undefined,
    clearLinkedTemplate: Boolean(props.record?.linkedTemplate && form.linkedTemplateId == null) || undefined })
}
const addCardReferences = (cards: CardDto[]) => {
  for (const card of cards) {
    const cardId = Number(card.id)
    if (!Number.isSafeInteger(cardId) || cardId <= 0) continue
    if (!referenceEntries.value.some(reference => reference.kind === 'CARD' && reference.cardId === cardId)) {
      referenceEntries.value.push({ kind: 'CARD', cardId, title: card.title })
    }
  }
  cardPickerVisible.value = false
}
const addUrlReference = () => referenceEntries.value.push({ kind: 'URL', url: '', label: '' })
const removeReference = (index: number) => referenceEntries.value.splice(index, 1)
const outcomeLabel = (outcome: ExperimentTaskOutcome) => ({ POSITIVE: '有感到', NEUTRAL: '說不上來', NEGATIVE: '感到相反' })[outcome]
const dialogTitle = computed(() => props.record ? '編輯探索紀錄' : props.taskContext?.outcome ? '留下探索紀錄（選填）' : '新增探索紀錄')
</script>

<template>
  <AppDialog class="record-dialog" :model-value="modelValue" :title="dialogTitle" :busy="saving" :draft="form" :draft-ready="referencesReady" width="min(680px, calc(100vw - 32px))" scroll-body @opened="referencesReady && contentField?.focus()" @update:model-value="emit('update:modelValue', $event)">
    <section v-if="taskContext" class="task-context" aria-live="polite">
      <div class="task-context-heading">
        <strong v-if="taskContext.feedbackUndone">剛才的回饋已復原</strong>
        <strong v-else-if="taskContext.outcome && taskContext.task.nourishmentFeeling">已記下：{{ outcomeLabel(taskContext.outcome) }}「{{ taskContext.task.nourishmentFeeling.name }}」</strong>
        <strong v-else>來自研究問題：{{ taskContext.task.title }}</strong>
        <el-button v-if="taskContext.outcome && taskContext.undoAvailable" link type="primary" :loading="taskContext.undoBusy" @click="emit('undoFeedback')">復原回饋</el-button>
      </div>
      <p v-if="taskContext.outcome">來自研究問題：{{ taskContext.task.title }}</p>
      <p v-if="taskContext.undoMessage" class="undo-message">{{ taskContext.undoMessage }}</p>
      <p v-if="taskContext.outcome">{{ taskContext.feedbackUndone ? '回饋已撤回，仍可選擇留下探索紀錄。' : '回饋已保存；沒有想記的內容，可以直接略過。' }}</p>
    </section>
    <div v-if="record && !referencesReady" class="reference-load-state" :class="{ error: referencesError }" :role="referencesError ? 'alert' : 'status'">
      <span>{{ referencesError ? '無法載入既有參考資料，重新載入後才能安全編輯。' : '正在載入既有參考資料…' }}</span>
      <el-button v-if="referencesError" link type="primary" :loading="referencesLoading" @click="emit('retryReferences')">重新載入</el-button>
    </div>
    <el-form class="app-record-form record-form" label-position="top" :disabled="saving || !referencesReady" @submit.prevent="submit">
      <el-form-item v-if="experimentId || originalMethod" class="method-field">
        <template #label><span class="method-field-label"><span>試法</span><el-button v-if="experimentId" class="create-method-trigger" link type="primary" size="small" @click.stop="createMethodVisible = true">＋新增試法</el-button></span></template>
        <el-select v-model="form.linkedTemplateId" clearable filterable fit-input-width popper-class="record-method-dropdown" :value-on-clear="null" placeholder="不關聯試法" aria-label="關聯試法" :loading="templateOptions.isFetching.value">
          <el-option v-if="originalMethod && !(templateOptions.data.value ?? []).some(item => item.id === originalMethod?.id)" :label="`${originalMethod.method}${originalMethod.archived ? '（已封存）' : ''}`" :value="originalMethod.id" :disabled="originalMethod.archived" />
          <el-option v-if="createdMethod && !(templateOptions.data.value ?? []).some(item => item.id === createdMethod?.id)" :label="createdMethod.method" :value="createdMethod.id" />
          <el-option v-for="item in templateOptions.data.value ?? []" :key="item.id" :label="item.method" :value="item.id" />
        </el-select>
        <p v-if="templateOptions.isError.value" class="field-status" role="alert">無法載入其他試法；目前關聯仍可保留或移除。<el-button link type="primary" size="small" @click="templateOptions.refetch()">重試</el-button></p>
      </el-form-item>
      <el-form-item label="內容" class="record-content-field">
        <el-input ref="contentField" v-model="form.content" type="textarea" :rows="5" maxlength="10000" aria-label="紀錄內容" placeholder="記下這次做了什麼、發現什麼，或讀到什麼值得再試。" />
        <div class="content-assistance"><FieldCounter v-if="form.content" :value="form.content" :limit="10000" /><button type="button" class="writing-help" :disabled="saving" :aria-expanded="writingHelpVisible" @click="writingHelpVisible = !writingHelpVisible">不知道怎麼寫？</button></div>
        <p v-if="writingHelpVisible" class="writing-examples">可從「我做了什麼」、「我發現什麼」或「下一步想試什麼」擇一開始。</p>
      </el-form-item>
      <div class="record-essential-fields">
        <el-form-item label="紀錄日期" required :error="!form.recordedOn ? '請選擇紀錄日期。' : undefined"><el-date-picker v-model="form.recordedOn" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item v-if="topicOptions" label="探索主題">
          <el-select v-model="form.topicIds" multiple filterable clearable collapse-tags :max-collapse-tags="3" :loading="topicsLoading" :disabled="saving || topicsError" placeholder="選擇探索主題" aria-label="紀錄探索主題">
            <el-option v-for="topic in topicOptions" :key="topic.id" :label="topic.name" :value="topic.id" />
          </el-select>
          <p v-if="topicsError" class="field-status" role="alert">無法載入探索主題。<el-button link type="primary" size="small" @click="emit('retryTopics')">重試</el-button></p>
          <p v-else-if="!topicsLoading && !topicOptions?.length" class="field-status">尚未建立探索主題，可由左側探索主題目錄進入管理。</p>
        </el-form-item>
      </div>
      <el-form-item label="關聯研究問題">
        <el-select v-model="form.linkedTaskCardId" clearable filterable placeholder="不關聯研究問題">
          <el-option v-for="task in taskOptions ?? []" :key="task.id" :label="task.title" :value="task.id" />
        </el-select>
      </el-form-item>
      <p v-if="!hasText" class="validation-hint">內容或標題至少填一項。</p>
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
          <div class="advanced-options">
            <el-form-item label="標記"><div class="mark-options"><el-checkbox v-model="form.understandingNode">理解節點</el-checkbox><el-checkbox v-model="form.methodCandidate">方法備選</el-checkbox></div></el-form-item>
            <el-form-item label="本次亮點" class="highlight-field"><el-radio-group v-model="form.highlight"><el-radio v-for="item in highlights" :key="item.value" :value="item.value">{{ item.label }}</el-radio></el-radio-group></el-form-item>
          </div>
          <el-form-item label="參考資料">
            <div class="reference-editor">
              <div v-for="(reference, index) in referenceEntries" :key="`${reference.kind}-${reference.cardId ?? reference.url}-${index}`" class="reference-editor-row">
                <template v-if="reference.kind === 'CARD'"><span class="reference-card-title">{{ reference.title || `收藏卡片 #${reference.cardId}` }}</span></template>
                <template v-else><el-input v-model="reference.url" placeholder="https://…" aria-label="參考網址" /><el-input v-model="reference.label" placeholder="名稱（選填）" aria-label="參考名稱" /></template>
                <el-button link type="danger" @click="removeReference(index)">移除</el-button>
              </div>
              <div class="reference-editor-actions"><el-button link type="primary" @click="cardPickerVisible = true">＋收藏卡片</el-button><el-button link type="primary" @click="addUrlReference">＋連結</el-button></div>
            </div>
          </el-form-item>
        </div>
      </details>
    </el-form>
    <template #footer="{ requestClose }"><el-button :disabled="saving" @click="requestClose">{{ taskContext?.outcome ? '略過' : '取消' }}</el-button><el-button type="primary" :loading="saving" :disabled="!canSave" @click="submit">儲存紀錄</el-button></template>
  </AppDialog>
  <CardPickerDialog v-model="cardPickerVisible" title="加入收藏卡片" description="選取與這筆探索紀錄相關的收藏卡片。" confirm-label="加入參考" settings-style="plain" multiple @confirm-many="addCardReferences" />
  <AppDialog v-model="createMethodVisible" :draft="newMethod" :busy="createMethod.isPending.value" title="新增試法" pattern="compact-form" width="min(520px, calc(100vw - 32px))"><p class="method-create-hint">試法會保存在目前研究領域，建立後帶入這筆紀錄；紀錄仍需另外儲存。</p><el-form label-position="top" @submit.prevent="submitMethod"><el-form-item label="想嘗試的做法" required><el-input v-model="newMethod" type="textarea" :rows="4" maxlength="2000" placeholder="例如：每次出門先散步五分鐘" /></el-form-item></el-form><template #footer="{ requestClose }"><el-button @click="requestClose">取消</el-button><el-button type="primary" :loading="createMethod.isPending.value" :disabled="!newMethod.trim()" @click="submitMethod">新增並選用</el-button></template></AppDialog>
</template>

<style scoped src="./experimentRecordDialog.css"></style>

<style scoped>
:global(.record-method-dropdown) { max-width: calc(100vw - 32px); }
:global(.record-method-dropdown .el-select-dropdown__item) { height: auto; min-height: 34px; padding-block: var(--space-xs); line-height: var(--leading-ui); white-space: pre-wrap; overflow-wrap: anywhere; word-break: break-word; }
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
.content-assistance { display: flex; align-items: baseline; justify-content: space-between; flex-wrap: wrap; gap: var(--space-xs); width: 100%; }
.content-assistance :deep(.app-field-counter) { width: auto; }
.validation-hint, .writing-examples, .field-status { margin: 0; color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.writing-examples { margin-top: var(--space-xs); }
.writing-help { padding: 0; border: 0; background: transparent; color: var(--el-color-primary); font: inherit; font-size: var(--type-meta); line-height: var(--leading-ui); cursor: pointer; }
.writing-help:disabled { opacity: .6; cursor: default; }
.method-field :deep(.el-form-item__label) { display:block; width:100%; }
.method-field-label { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:var(--space-2xs) var(--space-xs); width:100%; min-width:0; }
.create-method-trigger { margin:0 0 0 auto; padding-inline:0; }
.method-create-hint { margin:0 0 var(--space-md); color:var(--el-text-color-secondary); font-size:var(--type-secondary); }
.reference-load-state { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); margin-bottom: var(--space-md); padding: var(--space-sm); border: 1px solid var(--el-color-primary-light-8); border-radius: var(--radius-md); background: var(--el-color-primary-light-9); color: var(--el-text-color-regular); font-size: var(--type-secondary); }
.reference-load-state.error { border-color: var(--el-color-danger-light-8); background: var(--el-color-danger-light-9); }
.reference-editor { display: grid; gap: var(--space-xs); width: 100%; }
.reference-editor-row { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-xs); padding: var(--space-xs); border-radius: var(--radius-sm); background: var(--el-fill-color-lighter); }
.reference-editor-row :deep(.el-input) { flex: 1 1 180px; }
.reference-card-title { min-width: 0; flex: 1; overflow-wrap: anywhere; }
.reference-editor-actions { display: flex; gap: var(--space-sm); }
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
