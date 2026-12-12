<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AppDialog from '../AppDialog.vue'
import ExpandableText from '../ExpandableText.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import type { ExperimentRecordDto, ExperimentRecordReferenceDto } from '../../types/experiment'
import { formatDate } from '../../utils/formatDate'
import UseForWork from '../work/UseForWork.vue'

const props = withDefaults(defineProps<{
  modelValue: boolean
  record: ExperimentRecordDto | null
  experimentId?: number
  direction?: string | null
  editable?: boolean
}>(), { editable: true })

const emit = defineEmits<{ 'update:modelValue': [value: boolean]; edit: [] }>()
const references = ref<ExperimentRecordReferenceDto[]>([])
const referencesLoading = ref(false)
const referencesError = ref(false)
const referenceSort = ref<'newest' | 'oldest' | 'title'>('newest')
let generation = 0

const validExperimentId = computed(() => Number.isSafeInteger(props.experimentId) && (props.experimentId ?? 0) > 0 ? props.experimentId : undefined)
const sortedReferences = computed(() => [...references.value].sort((left, right) => {
  if (referenceSort.value === 'title') return (left.title || left.label || left.url || '').localeCompare(right.title || right.label || right.url || '')
  const direction = referenceSort.value === 'newest' ? -1 : 1
  return direction * (new Date(left.createdAt).getTime() - new Date(right.createdAt).getTime())
}))
const highlightLabel = (record: ExperimentRecordDto) => ({
  GENERAL: '一般', GAIN: '有所收穫', CHALLENGE_OVERCOME: '克服困難', PEAK_EXPERIENCE: '高峰體驗',
}[record.highlight])

const loadReferences = async () => {
  const current = ++generation
  references.value = []
  const experimentId = validExperimentId.value
  if (!props.modelValue || !props.record || !experimentId) return
  referencesLoading.value = true
  referencesError.value = false
  try {
    const result = await experimentApi.getRecordReferences(experimentId, props.record.id)
    if (current === generation) references.value = result
  } catch {
    if (current === generation) referencesError.value = true
  } finally {
    if (current === generation) referencesLoading.value = false
  }
}

watch(() => [props.modelValue, props.record?.id, props.experimentId] as const, () => {
  void loadReferences()
}, { immediate: true })
</script>

<template>
  <AppDialog :model-value="modelValue" :title="record?.title || '探索紀錄'" class="record-dialog record-reader-dialog" width="min(680px, calc(100vw - 32px))" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <article v-if="record" class="record-reading">
      <div v-if="record.linkedTemplate" class="source-task-context"><span>試法：</span><strong>{{ record.linkedTemplate.method }}</strong><span v-if="record.linkedTemplate.archived">（已封存）</span></div>
      <div v-if="record.linkedTaskCard" class="source-task-context">
        <span>關聯研究問題：</span><strong>{{ record.linkedTaskCard.title }}</strong>
        <span v-if="record.linkedTaskCard.nourishmentFeelingName">{{ record.linkedTaskCard.feelingDirection === 'AVOID' ? '不想感到' : record.linkedTaskCard.feelingDirection === 'WANT' ? '想感到' : '關注感受' }}「{{ record.linkedTaskCard.nourishmentFeelingName }}」</span>
      </div>
      <div v-if="direction" class="direction-context">
        <span class="record-label"><strong>探索方向</strong></span>
        <ExpandableText :content="direction" :lines="5" />
      </div>
      <section v-if="record.content" class="record-section record-body" aria-label="內容">
        <h3 class="record-label">內容</h3><p>{{ record.content }}</p>
      </section>
      <section class="reader-summary" aria-label="探索資訊">
        <div class="reader-bottom-grid">
          <section class="record-section record-topics">
            <h4 class="record-label">探索主題</h4>
            <div v-if="record.topics?.length" class="reader-topic-tags"><span v-for="topic in record.topics" :key="topic.id" class="record-badge record-badge--topic">{{ topic.name }}</span></div>
            <span v-else class="reader-hint">未分類</span>
            <div v-if="record.understandingNode || record.methodCandidate || record.highlight !== 'GENERAL'" class="record-badges reader-marker-tags" aria-label="標記">
              <span v-if="record.understandingNode" class="record-badge">理解節點</span>
              <span v-if="record.methodCandidate" class="record-badge">行動線索</span>
              <span v-if="record.highlight !== 'GENERAL'" class="record-badge" :class="`record-badge--${record.highlight.toLocaleLowerCase()}`">{{ highlightLabel(record) }}</span>
            </div>
          </section>
          <section class="record-section record-references">
            <h4 class="record-label">參考資料</h4>
            <p v-if="referencesLoading" class="reader-hint" role="status">正在讀取參考資料…</p>
            <p v-else-if="referencesError" class="reader-hint" role="alert">無法讀取參考資料。<el-button link type="primary" @click="loadReferences">重試</el-button></p>
            <el-select v-else-if="references.length > 1" v-model="referenceSort" size="small" class="reference-sort" aria-label="參考資料排序">
              <el-option label="新增日期：新到舊" value="newest" />
              <el-option label="新增日期：舊到新" value="oldest" />
              <el-option label="標題" value="title" />
            </el-select>
            <ul v-if="references.length" class="reference-list">
              <li v-for="reference in sortedReferences" :key="reference.id">
                <span class="reference-kind">{{ reference.kind === 'CARD' ? '收藏卡片' : '外部連結' }}</span>
                <a v-if="reference.url" :href="reference.url" target="_blank" rel="noopener noreferrer">{{ reference.label || reference.url }}</a>
                <router-link v-else-if="reference.cardId" :to="'/card/' + reference.cardId">{{ reference.title || reference.label || '收藏卡片' }}</router-link>
                <span v-else>{{ reference.title || reference.label }}</span>
              </li>
            </ul>
            <span v-else-if="!referencesLoading && !referencesError" class="reader-hint">尚未加入參考資料</span>
          </section>
        </div>
      </section>
      <dl class="record-timestamps">
        <div><dt>紀錄日期</dt><dd><time :datetime="record.recordedOn">{{ record.recordedOn }}</time></dd></div>
        <div class="record-system-timestamps"><div><dt>建立</dt><dd>{{ formatDate(record.createdAt) }}</dd></div><div><dt>更新</dt><dd>{{ formatDate(record.updatedAt) }}</dd></div></div>
      </dl>
      <UseForWork :record-id="record.id" :record-title="record.title || '未命名探索紀錄'" :experiment-id="validExperimentId" />
    </article>
    <template #footer="{ requestClose }"><el-button @click="requestClose">關閉</el-button><el-button v-if="record && editable" type="primary" @click="emit('edit')">編輯紀錄</el-button></template>
  </AppDialog>
</template>

<style scoped src="./experimentRecordDialog.css"></style>

<style scoped>
.record-reading { display: grid; gap: var(--space-md); }
.source-task-context, .direction-context { padding: var(--space-sm); border-radius: var(--radius-md); background: var(--surface-summary); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.source-task-context { display: flex; flex-wrap: wrap; gap: var(--space-xs); }
.source-task-context strong { color: var(--el-text-color-regular); }
.direction-context .record-label { display: block; margin-bottom: var(--space-xs); color: var(--el-color-primary); }
.direction-context :deep(.expandable-content), .record-section p { margin: 0; color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: var(--leading-ui); white-space: pre-wrap; overflow-wrap: anywhere; }
.record-label { margin: 0 0 var(--space-xs); color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: var(--weight-medium); }
.reader-summary { padding: var(--space-sm); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-md); background: var(--surface-summary); }
.reader-bottom-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: var(--space-md); }
.record-references { min-width: 0; padding-left: var(--space-md); border-left: 1px solid var(--el-border-color-lighter); }
.reader-topic-tags, .record-badges { display: flex; flex-wrap: wrap; gap: var(--space-xs); }
.reader-marker-tags { margin-top: var(--space-sm); }
.record-badge { display: inline-flex; padding: 2px var(--space-xs); border-radius: var(--radius-sm); background: var(--el-fill-color); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.record-badge--topic { background: var(--el-color-primary-light-9); color: var(--el-color-primary-dark-2); }
.record-badge--gain { background: var(--el-color-success-light-9); color: var(--el-color-success-dark-2); }
.record-badge--challenge_overcome { background: var(--el-color-warning-light-9); color: var(--el-color-warning-dark-2); }
.record-badge--peak_experience { background: var(--el-color-danger-light-9); color: var(--el-color-danger-dark-2); }
.reader-hint { margin: 0; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.reference-sort { width: 100%; margin-bottom: var(--space-xs); }
.reference-list { display: grid; gap: var(--space-xs); margin: 0; padding: 0; list-style: none; }
.reference-list li { display: grid; gap: 2px; min-width: 0; }
.reference-list a, .reference-list :deep(a) { overflow-wrap: anywhere; }
.reference-kind { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.record-timestamps { display: flex; justify-content: space-between; flex-wrap: wrap; gap: var(--space-sm); margin: 0; padding-top: var(--space-sm); border-top: 1px solid var(--el-border-color-lighter); color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.record-timestamps div { display: flex; gap: var(--space-xs); }
.record-timestamps dt, .record-timestamps dd { margin: 0; }
.record-system-timestamps { gap: var(--space-sm); }
@media (max-width: 640px) { .reader-bottom-grid { grid-template-columns: minmax(0, 1fr); } .record-references { padding: var(--space-sm) 0 0; border-top: 1px solid var(--el-border-color-lighter); border-left: 0; } }
</style>
