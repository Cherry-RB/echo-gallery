<script setup lang="ts">
import { ArrowDown, Filter, Grid, Search, Tickets, Plus } from '@element-plus/icons-vue'
import { computed, nextTick, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import axios from 'axios'
import ExperimentRecordEditor from './ExperimentRecordEditor.vue'
import ExperimentRecordCard from './ExperimentRecordCard.vue'
import ExperimentRecordList from './ExperimentRecordList.vue'
import ExperimentRecordReader from './ExperimentRecordReader.vue'
import ExperimentTopicDirectory from './ExperimentTopicDirectory.vue'
import ExperimentTopicManagerDialog from './ExperimentTopicManagerDialog.vue'
import SectionHeader from '../ui/SectionHeader.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import type { ExperimentRecordDto, ExperimentRecordHighlight, ExperimentRecordRequest, ExperimentTopicDto } from '../../types/experiment'
import type { PageResponse } from '../../types/card'
import type { ExperimentTaskDto } from '../../types/experimentTask'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import { workApi } from '../../utils/api/workApi'
import type { WorkUsage } from '../../types/work'

const props = defineProps<{ experimentId: number; desiredOutcome?: string | null; initialTaskId?: number; initialTemplateId?: number; templateRequest?: string }>()
const emit = defineEmits<{ clearTaskContext: []; clearTemplateContext: [] }>()
const client = useQueryClient()
const page = ref(0), keyword = ref(''), keywordDraft = ref(''), sort = ref('recordedOn,DESC')
const editorVisible = ref(false), readerVisible = ref(false), topicManagerVisible = ref(false)
const topicToEdit = ref<number | undefined>()
const editing = ref<ExperimentRecordDto | null>(null), reading = ref<ExperimentRecordDto | null>(null)
type RecordFilters = { understandingNode?: boolean; methodCandidate?: boolean; highlight?: ExperimentRecordHighlight; dateFrom?: string; dateTo?: string; topicIds?: number[]; topicMatch?: 'ANY' | 'ALL'; unclassified?: boolean; linkedTaskCardId?: number; unlinkedTask?: boolean; linkedTemplateId?: number }
const appliedFilters = ref<RecordFilters>({})
const pendingFilters = ref<RecordFilters>({})
const cloneFilters = (filters: RecordFilters): RecordFilters => ({ ...filters, topicIds: filters.topicIds ? [...filters.topicIds] : undefined })
const filtersOpen = ref(false)
const workspaceElement = ref<HTMLElement | null>(null)
const viewKey = `experiment-record-view:${props.experimentId}`
const view = ref<'grid' | 'list'>(localStorage.getItem(viewKey) === 'list' ? 'list' : 'grid')
const displayPage = computed(() => page.value + 1)
const returnToReader = ref(false)
let createAttempt: { requestId: string; payload: string } | null = null
const query = useQuery({ queryKey: computed(() => ['experiment-records', props.experimentId, page.value, keyword.value, sort.value, appliedFilters.value]), queryFn: () => experimentApi.getRecords(props.experimentId, page.value, 20, { keyword: keyword.value, sort: sort.value, ...appliedFilters.value }) })
const visibleRecordIds = computed(() => query.data.value?.content.map(record => record.id) ?? [])
const workUsages = useQuery({
  queryKey: computed(() => ['works', 'usages', 'records', visibleRecordIds.value]),
  queryFn: () => workApi.usages([], visibleRecordIds.value),
  enabled: computed(() => visibleRecordIds.value.length > 0),
})
const usagesByRecord = computed<Record<number, WorkUsage[]>>(() => {
  const grouped: Record<number, WorkUsage[]> = {}
  for (const usage of workUsages.data.value ?? []) {
    if (usage.recordId == null) continue
    const recordUsages = grouped[usage.recordId] ?? (grouped[usage.recordId] = [])
    recordUsages.push(usage)
  }
  return grouped
})
const tasks = useQuery({ queryKey: computed(() => ['experiment-tasks', props.experimentId, 'all-options']), queryFn: async () => {
  const first = await experimentTaskApi.listByExperiment(props.experimentId, { status: 'ALL', page: 0, size: 50 })
  const pages = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, index) => experimentTaskApi.listByExperiment(props.experimentId, { status: 'ALL', page: index + 1, size: 50 })))
  return [...first.content, ...pages.flatMap(result => result.content)]
} })
let appliedInitialTask: number | undefined
watch([() => props.initialTaskId, () => tasks.data.value], ([id, options]) => {
  if (!id) appliedInitialTask = undefined
  if (id && id !== appliedInitialTask && options?.some(task => task.id === id)) {
    appliedInitialTask = id
    appliedFilters.value = { ...appliedFilters.value, linkedTaskCardId: id, unlinkedTask: undefined }
    pendingFilters.value = { ...pendingFilters.value, linkedTaskCardId: id, unlinkedTask: undefined }
    page.value = 0
    void nextTick(() => workspaceElement.value?.scrollIntoView?.({ block: 'start' }))
  }
}, { immediate: true })
const editingReferences = useQuery({ queryKey: computed(() => ['experiment-record-references', props.experimentId, editing.value?.id]), queryFn: () => experimentApi.getRecordReferences(props.experimentId, editing.value!.id), enabled: computed(() => editorVisible.value && editing.value != null) })
const topics = useQuery<ExperimentTopicDto[]>({ queryKey: computed(() => ['experiment-topics', props.experimentId]), queryFn: () => experimentApi.getTopics(props.experimentId) })
const contextTemplate = useQuery({ queryKey: computed(() => ['experiment-template', props.initialTemplateId]), queryFn: () => experimentApi.getTemplate(props.initialTemplateId!), enabled: computed(() => props.initialTemplateId != null) })
let appliedInitialTemplate: string | undefined
watch([() => props.initialTemplateId, () => props.templateRequest, () => contextTemplate.data.value], ([id, request, template]) => {
  if (!id) appliedInitialTemplate = undefined
  const key = `${id}:${request ?? ''}`
  if (id && key !== appliedInitialTemplate && template?.id === id && template.experimentId === props.experimentId) {
    appliedInitialTemplate = key
    appliedFilters.value = { linkedTemplateId: id }
    pendingFilters.value = cloneFilters(appliedFilters.value)
    keyword.value = ''; keywordDraft.value = ''
    page.value = 0
    void nextTick(() => workspaceElement.value?.scrollIntoView?.({ block: 'start' }))
  }
}, { immediate: true })
const activeTopicId = computed(() => appliedFilters.value.topicIds?.length === 1 ? appliedFilters.value.topicIds[0] : undefined)
const activeTopic = computed(() => topics.data.value?.find(topic => topic.id === activeTopicId.value))
const mobileTopicsVisible = ref(false)
const activeTopicLabel = computed(() => appliedFilters.value.unclassified ? '未分類' : activeTopicId.value != null ? topics.data.value?.find(topic => topic.id === activeTopicId.value)?.name ?? '已選探索主題' : appliedFilters.value.topicIds?.length ? `${appliedFilters.value.topicIds.length} 個探索主題` : '全部')
const filterSummary = computed(() => [
  appliedFilters.value.unclassified ? '未分類' : '',
  appliedFilters.value.unlinkedTask ? '未關聯研究問題' : appliedFilters.value.linkedTaskCardId ? `研究問題：${tasks.data.value?.find(task => task.id === appliedFilters.value.linkedTaskCardId)?.title ?? '已選研究問題'}` : '',
  appliedFilters.value.linkedTemplateId ? `試法：${contextTemplate.data.value?.method ?? '已選試法'}` : '',
  ...(appliedFilters.value.topicIds ?? []).map(id => topics.data.value?.find(topic => topic.id === id)?.name ?? '已選探索主題'),
  (appliedFilters.value.topicIds?.length ?? 0) > 1 ? appliedFilters.value.topicMatch === 'ALL' ? '符合全部探索主題' : '符合任一探索主題' : '',
  appliedFilters.value.understandingNode ? '理解節點' : '',
  appliedFilters.value.methodCandidate ? '方法備選' : '',
  appliedFilters.value.highlight === 'GAIN' ? '有所收穫' : appliedFilters.value.highlight === 'CHALLENGE_OVERCOME' ? '克服困難' : appliedFilters.value.highlight === 'PEAK_EXPERIENCE' ? '高峰體驗' : '',
  appliedFilters.value.dateFrom || appliedFilters.value.dateTo ? `日期：${appliedFilters.value.dateFrom ?? '不限'} 至 ${appliedFilters.value.dateTo ?? '不限'}` : '',
].filter(Boolean))
const invalidate = () => Promise.all([
  client.invalidateQueries({ queryKey: ['experiment-records', props.experimentId] }),
  client.invalidateQueries({ queryKey: ['experiment-topics', props.experimentId] }),
  client.invalidateQueries({ queryKey: ['experiment-templates'] }),
  client.invalidateQueries({ queryKey: ['experiment-template'] }),
  client.invalidateQueries({ queryKey: ['experiment', props.experimentId] }),
  client.invalidateQueries({ queryKey: ['experiments'] }),
  client.invalidateQueries({ queryKey: ['overview'] }),
])
const updateRecordCaches = (record: ExperimentRecordDto) => {
  client.setQueriesData<PageResponse<ExperimentRecordDto>>(
    { queryKey: ['experiment-records', props.experimentId] },
    cached => cached ? { ...cached, content: cached.content.map(item => item.id === record.id ? record : item) } : cached,
  )
  if (reading.value?.id === record.id) reading.value = record
}
const save = useMutation({
  mutationFn: (payload: ExperimentRecordRequest) => {
    if (editing.value) return experimentApi.updateRecord(props.experimentId, editing.value.id, payload)
    const serialized = JSON.stringify(payload)
    if (createAttempt && createAttempt.payload !== serialized) throw new Error('新增紀錄的內容已變更，請重新確認後再儲存。')
    createAttempt ??= { requestId: crypto.randomUUID(), payload: serialized }
    return experimentApi.createRecord(props.experimentId, { ...payload, requestId: createAttempt.requestId })
  },
  onSuccess: record => {
    createAttempt = null
    if (editing.value) updateRecordCaches(record)
    editorVisible.value = false
    editing.value = null
    if (returnToReader.value) { reading.value = record; readerVisible.value = true; returnToReader.value = false }
    void invalidate()
    ElMessage.success('已儲存探索紀錄。')
  },
  onError: error => { if (!editing.value && axios.isAxiosError(error) && [400, 422].includes(error.response?.status ?? 0)) createAttempt = null; ElMessage.error(error instanceof Error && error.message.startsWith('新增紀錄') ? error.message : '儲存失敗，請稍後再試。') },
})
const openCreate = () => { createAttempt = null; editing.value = null; editorVisible.value = true }
const repeat = () => { createAttempt = null; editing.value = null; editorVisible.value = true }
const openEdit = (record: ExperimentRecordDto) => {
  client.removeQueries({ queryKey: ['experiment-record-references', props.experimentId, record.id], exact: true })
  editing.value = record
  editorVisible.value = true
}
const openRead = (record: ExperimentRecordDto) => { reading.value = record; readerVisible.value = true }
const editFromReader = () => { if (!reading.value) return; returnToReader.value = true; readerVisible.value = false; openEdit(reading.value) }
const handleEditorVisibility = (visible: boolean) => { editorVisible.value = visible; if (!visible && returnToReader.value && reading.value) { readerVisible.value = true; returnToReader.value = false } }
const applyFilters = () => { appliedFilters.value = cloneFilters(pendingFilters.value); page.value = 0; filtersOpen.value = false }
const clearPendingFilters = () => { pendingFilters.value = {} }
const clearAppliedFilters = () => { pendingFilters.value = {}; appliedFilters.value = {}; page.value = 0; filtersOpen.value = false; emit('clearTaskContext'); emit('clearTemplateContext') }
const handlePendingTopics = (topicIds: number[]) => {
  pendingFilters.value.unclassified = undefined
  if (topicIds.length > 1 && !pendingFilters.value.topicMatch) pendingFilters.value.topicMatch = 'ANY'
  if (topicIds.length <= 1) pendingFilters.value.topicMatch = 'ANY'
}
const prepareFilters = () => {
  pendingFilters.value = cloneFilters(appliedFilters.value)
}
const applyDirectoryFilter = (filters: RecordFilters) => {
  const { topicIds: _ids, topicMatch: _match, unclassified: _unclassified, ...other } = appliedFilters.value
  appliedFilters.value = cloneFilters({ ...other, ...filters })
  pendingFilters.value = cloneFilters(appliedFilters.value)
  page.value = 0
  filtersOpen.value = false
  mobileTopicsVisible.value = false
}
const selectTopic = (topicId: number) => applyDirectoryFilter({ topicIds: [topicId], topicMatch: 'ANY' })
const selectUnclassified = () => applyDirectoryFilter({ unclassified: true })
const selectAll = () => applyDirectoryFilter({})
const taskFilter = computed({
  get: () => appliedFilters.value.unlinkedTask ? 'unlinked' : appliedFilters.value.linkedTaskCardId ?? '',
  set: (value: number | string) => {
    emit('clearTaskContext')
    appliedFilters.value = { ...appliedFilters.value, linkedTaskCardId: typeof value === 'number' ? value : undefined, unlinkedTask: value === 'unlinked' ? true : undefined }
    pendingFilters.value = cloneFilters(appliedFilters.value)
    page.value = 0
  },
})
const quickFilter = computed(() => appliedFilters.value.methodCandidate && appliedFilters.value.understandingNode ? 'custom' : appliedFilters.value.methodCandidate ? 'method' : appliedFilters.value.understandingNode ? 'understanding' : 'all')
const setQuickFilter = (value: string) => {
  appliedFilters.value = { ...appliedFilters.value, methodCandidate: value === 'method' ? true : undefined, understandingNode: value === 'understanding' ? true : undefined }
  pendingFilters.value = cloneFilters(appliedFilters.value)
  page.value = 0
}
const manageTopics = () => { topicToEdit.value = undefined; mobileTopicsVisible.value = false; topicManagerVisible.value = true }
const editActiveTopic = () => { topicToEdit.value = activeTopicId.value; topicManagerVisible.value = true }
const jumpToTemplates = () => document.getElementById('method-templates')?.scrollIntoView({ block: 'start', behavior: window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
const applyKeyword = () => { keyword.value = keywordDraft.value.trim(); page.value = 0 }
const setView = (value: 'grid' | 'list') => { view.value = value; localStorage.setItem(viewKey, value) }
const changePage = (value: number) => {
  if (value === displayPage.value) return
  page.value = value - 1
  workspaceElement.value?.scrollIntoView({ block: 'start', behavior: 'smooth' })
}
const remove = async (record: ExperimentRecordDto) => {
  try { await ElMessageBox.confirm('刪除後無法復原；若已有作品引用，系統會阻擋刪除。', '刪除探索紀錄', { type: 'warning' }); await experimentApi.deleteRecord(props.experimentId, record.id, record.version); await invalidate() }
  catch (error) { if (error !== 'cancel' && error !== 'close') ElMessage.error('無法刪除探索紀錄。') }
}
</script>

<template>
  <section ref="workspaceElement" class="workspace" aria-label="探索紀錄">
    <SectionHeader title="探索紀錄" :count="query.data.value?.totalElements" description="從任何想法、經驗或做法開始記下來。">
      <template #actions><a class="template-jump" href="#method-templates" @click.prevent="jumpToTemplates">前往試法模板</a><el-button type="primary" :icon="Plus" @click="openCreate">新增探索紀錄</el-button></template>
    </SectionHeader>
    <div class="record-workspace">
      <aside class="topic-sidebar">
        <ExperimentTopicDirectory :topics="topics.data.value ?? []" :selected-ids="appliedFilters.topicIds" :unclassified="appliedFilters.unclassified" :loading="topics.isPending.value" :error="topics.isError.value" @all="selectAll" @unclassified="selectUnclassified" @select="selectTopic" @manage="manageTopics" @retry="topics.refetch()" />
      </aside>
      <div class="record-results">
        <el-alert v-if="initialTaskId && !tasks.isPending.value && !tasks.isError.value && !tasks.data.value?.some(task => task.id === initialTaskId)" type="warning" :closable="false" title="找不到指定的研究問題，請重新選擇。" />
        <el-alert v-if="initialTemplateId && !contextTemplate.isPending.value && (contextTemplate.isError.value || contextTemplate.data.value?.experimentId !== experimentId)" type="warning" :closable="false" title="找不到此研究領域的指定試法，請重新選擇。" />
        <div v-if="activeTopic" class="selected-topic">
          <div><strong>{{ activeTopic.name }}</strong><p v-if="activeTopic.description">{{ activeTopic.description }}</p></div>
          <el-button link type="primary" @click="editActiveTopic">編輯探索主題</el-button>
        </div>
        <div class="record-tools">
          <el-button v-if="appliedFilters.linkedTemplateId" @click="appliedFilters.linkedTemplateId = undefined; pendingFilters.linkedTemplateId = undefined; emit('clearTemplateContext'); page = 0">清除試法篩選</el-button>
          <el-select v-model="taskFilter" filterable aria-label="研究問題篩選" :loading="tasks.isPending.value" :disabled="tasks.isError.value">
            <el-option label="全部研究問題" value="" /><el-option label="未關聯研究問題" value="unlinked" />
            <el-option v-for="task in tasks.data.value ?? []" :key="task.id" :label="task.title" :value="task.id" />
          </el-select>
          <el-button v-if="tasks.isError.value" link type="primary" @click="tasks.refetch()">研究問題載入失敗，重試</el-button>
          <el-radio-group :model-value="quickFilter" aria-label="紀錄類型" @update:model-value="setQuickFilter(String($event))">
            <el-radio-button value="all">全部紀錄</el-radio-button><el-radio-button value="method">方法備選</el-radio-button><el-radio-button value="understanding">理解節點</el-radio-button><el-radio-button v-if="quickFilter === 'custom'" value="custom" disabled>自訂</el-radio-button>
          </el-radio-group>
        </div>
        <div class="record-tools">
          <div class="mobile-topic-picker">
            <el-popover v-model:visible="mobileTopicsVisible" placement="bottom-start" :width="280" trigger="click">
              <template #reference><el-button class="mobile-topic-trigger">探索主題：<span>{{ activeTopicLabel }}</span><el-icon><ArrowDown /></el-icon></el-button></template>
              <ExperimentTopicDirectory :topics="topics.data.value ?? []" :selected-ids="appliedFilters.topicIds" :unclassified="appliedFilters.unclassified" :loading="topics.isPending.value" :error="topics.isError.value" @all="selectAll" @unclassified="selectUnclassified" @select="selectTopic" @manage="manageTopics" @retry="topics.refetch()" />
            </el-popover>
          </div>
          <el-input v-model="keywordDraft" clearable placeholder="搜尋標題、內容或做法" @keyup.enter="applyKeyword" @clear="applyKeyword"><template #prefix><Search /></template><template #append><el-button aria-label="搜尋" @click="applyKeyword">搜尋</el-button></template></el-input>
          <el-popover v-model:visible="filtersOpen" placement="bottom-start" :width="360" :teleported="false" trigger="click" @show="prepareFilters">
            <template #reference><el-button :icon="Filter" :type="filtersOpen ? 'primary' : 'default'" :aria-expanded="filtersOpen" aria-controls="experiment-record-filters">篩選</el-button></template>
            <section id="experiment-record-filters" class="filter-popover" aria-label="探索紀錄篩選條件">
              <div class="filter-field filter-topics">
                <span class="filter-label">探索主題</span>
                <el-select v-model="pendingFilters.topicIds" multiple filterable clearable collapse-tags :max-collapse-tags="3" :teleported="false" placeholder="選擇探索主題" @change="handlePendingTopics">
                  <el-option v-for="topic in topics.data.value" :key="topic.id" :label="topic.name" :value="topic.id" />
                </el-select>
                <el-radio-group v-if="pendingFilters.topicIds?.length && pendingFilters.topicIds.length > 1" v-model="pendingFilters.topicMatch" size="small" aria-label="探索主題符合方式">
                  <el-radio-button value="ANY">符合任一</el-radio-button>
                  <el-radio-button value="ALL">符合全部</el-radio-button>
                </el-radio-group>
                <el-checkbox v-model="pendingFilters.unclassified" :true-value="true" :false-value="undefined" @change="pendingFilters.topicIds = undefined; pendingFilters.topicMatch = undefined">未分類</el-checkbox>
              </div>
              <div class="filter-field">
                <span class="filter-label">用途</span>
                <div class="filter-inline"><el-checkbox v-model="pendingFilters.understandingNode" :true-value="true" :false-value="undefined">理解節點</el-checkbox><el-checkbox v-model="pendingFilters.methodCandidate" :true-value="true" :false-value="undefined">方法備選</el-checkbox></div>
              </div>
              <div class="filter-field">
                <span class="filter-label">本次亮點</span>
                <el-select v-model="pendingFilters.highlight" clearable :teleported="false" placeholder="全部"><el-option label="有所收穫" value="GAIN" /><el-option label="克服困難" value="CHALLENGE_OVERCOME" /><el-option label="高峰體驗" value="PEAK_EXPERIENCE" /></el-select>
              </div>
              <div class="filter-field filter-dates">
                <span class="filter-label">紀錄日期</span>
                <div class="filter-inline"><el-date-picker v-model="pendingFilters.dateFrom" type="date" value-format="YYYY-MM-DD" :teleported="false" placeholder="開始日期" /><span>—</span><el-date-picker v-model="pendingFilters.dateTo" type="date" value-format="YYYY-MM-DD" :teleported="false" placeholder="結束日期" /></div>
              </div>
              <div class="filter-actions"><el-button text @click="clearPendingFilters">清除</el-button><el-button type="primary" @click="applyFilters">套用條件</el-button></div>
            </section>
          </el-popover>
          <el-select v-model="sort" aria-label="排序" @change="page = 0"><el-option label="紀錄日期：新到舊" value="recordedOn,DESC" /><el-option label="紀錄日期：舊到新" value="recordedOn,ASC" /><el-option label="最近更新：新到舊" value="updatedAt,DESC" /></el-select>
          <el-button-group class="view-toggle" aria-label="紀錄顯示方式">
            <el-tooltip content="卡片視圖" placement="top"><el-button :type="view === 'grid' ? 'primary' : 'default'" :icon="Grid" aria-label="卡片視圖" :aria-pressed="view === 'grid'" @click="setView('grid')" /></el-tooltip>
            <el-tooltip content="列表視圖" placement="top"><el-button :type="view === 'list' ? 'primary' : 'default'" :icon="Tickets" aria-label="列表視圖" :aria-pressed="view === 'list'" @click="setView('list')" /></el-tooltip>
          </el-button-group>
        </div>
        <div v-if="keyword || filterSummary.length" class="filter-summary" aria-label="目前篩選狀態"><span>目前條件：</span><span>{{ [keyword ? `搜尋：${keyword}` : '', ...filterSummary].filter(Boolean).join(' · ') }}</span><el-button text type="primary" @click="keyword = ''; keywordDraft = ''; clearAppliedFilters()">清除條件</el-button></div>
        <el-skeleton v-if="query.isLoading.value" :rows="5" animated />
        <el-result v-else-if="query.isError.value" icon="error" title="無法載入探索紀錄"><template #extra><el-button @click="query.refetch()">重新載入</el-button></template></el-result>
        <el-empty v-else-if="!query.data.value?.content.length" description="尚無符合條件的探索紀錄"><el-button type="primary" @click="openCreate">新增探索紀錄</el-button></el-empty>
        <ExperimentRecordList v-else-if="view === 'list'" :records="query.data.value.content" :selected-topic-id="activeTopicId" :usages-by-record="usagesByRecord" @read="openRead" @edit="openEdit" @repeat="repeat" @remove="remove" />
        <div v-else class="record-grid"><ExperimentRecordCard v-for="record in query.data.value.content" :key="record.id" :record="record" :selected-topic-id="activeTopicId" :work-usages="usagesByRecord[record.id] ?? []" @read="openRead" @edit="openEdit" @repeat="repeat" @remove="remove" /></div>
      </div>
    </div>
    <el-pagination v-if="(query.data.value?.totalElements ?? 0) > (query.data.value?.size ?? 20)" :current-page="displayPage" :page-size="query.data.value?.size ?? 20" :total="query.data.value?.totalElements ?? 0" layout="prev, pager, next" class="record-pagination" @update:current-page="changePage" />
  </section>
  <ExperimentTopicManagerDialog v-model="topicManagerVisible" :experiment-id="experimentId" :edit-topic-id="topicToEdit" />
  <ExperimentRecordReader v-model="readerVisible" :record="reading" :experiment-id="experimentId" :direction="desiredOutcome" @edit="editFromReader" />
  <ExperimentRecordEditor :model-value="editorVisible" :experiment-id="experimentId" :record="editing" :initial-method="appliedFilters.linkedTemplateId && contextTemplate.data.value?.id === appliedFilters.linkedTemplateId && !contextTemplate.data.value.archived ? contextTemplate.data.value : null" :initial-topic-ids="appliedFilters.topicIds" :initial-task-id="appliedFilters.linkedTaskCardId" :references="editingReferences.data.value" :references-loading="editing != null && editingReferences.isPending.value" :references-error="editing != null && editingReferences.isError.value" :task-options="(tasks.data.value ?? []) as ExperimentTaskDto[]" :saving="save.isPending.value" :direction="desiredOutcome" :topic-options="topics.data.value ?? []" :topics-loading="topics.isPending.value" :topics-error="topics.isError.value" @update:model-value="handleEditorVisibility" @retry-references="editingReferences.refetch()" @retry-topics="topics.refetch()" @save="save.mutate($event)" />
</template>

<style scoped>
.workspace, .record-results { min-width: 0; }
.record-results { container-type: inline-size; }
.selected-topic { display: flex; justify-content: space-between; align-items: start; gap: var(--space-sm); margin-bottom: var(--space-md); }
.selected-topic p { white-space: pre-wrap; overflow-wrap: anywhere; margin: var(--space-xs) 0 0; }
.record-workspace { --topic-sticky-top: var(--space-md); display: grid; grid-template-columns: 220px minmax(0, 1fr); align-items: start; gap: var(--space-lg); margin-top: var(--space-lg); }
.topic-sidebar { position: sticky; top: var(--topic-sticky-top); min-width: 0; padding: var(--space-md); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); background: var(--el-bg-color); }
.record-tools { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-sm); }
.record-tools + .record-tools { margin-top: var(--space-sm); }
.record-tools > :deep(.el-input) { flex: 1 1 260px; min-width: 0; max-width: 420px; }
.record-tools > :deep(.el-select) { width: 180px; }
.filter-popover { display: grid; gap: var(--space-md); }
.filter-field { display: grid; align-content: start; gap: var(--space-xs); min-width: 0; }
.filter-label { color: var(--el-text-color-regular); font-size: var(--type-meta); font-weight: var(--weight-semibold); line-height: var(--leading-ui); }
.filter-field > :deep(.el-select), .filter-field > :deep(.el-date-editor) { width: 100%; }
.filter-inline { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-xs) var(--space-sm); min-width: 0; }
.filter-inline :deep(.el-checkbox) { margin-right: 0; }
.filter-dates .filter-inline { align-items: stretch; flex-direction: column; }
.filter-dates .filter-inline > span { display: none; }
.filter-dates .filter-inline :deep(.el-date-editor) { width: 100%; }
.filter-actions { display: flex; justify-content: flex-end; gap: var(--space-xs); padding-top: var(--space-sm); border-top: 1px solid var(--el-border-color-lighter); }
.filter-summary { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-xs); margin-top: var(--space-md); color: var(--el-text-color-secondary); font-size: var(--type-caption); overflow-wrap:anywhere; }
.template-jump { color:var(--el-color-primary); font-size:var(--type-secondary); text-decoration:none; }
.template-jump:hover { text-decoration:underline; }
.record-grid { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--space-md); margin-top: var(--space-md); }
.record-pagination { display: flex; justify-content: flex-end; margin-top: var(--space-lg); }
.mobile-topic-picker { display: none; min-width: 0; }
.mobile-topic-trigger { max-width: 100%; }
.mobile-topic-trigger :deep(span) { min-width: 0; }
.mobile-topic-trigger > :deep(span) { display: flex; gap: var(--space-xs); }
.mobile-topic-trigger :deep(span span) { overflow: hidden; text-overflow: ellipsis; }
@media (max-width: 1200px) { .record-workspace { --topic-sticky-top: 72px; } }
@media (max-height: 600px) {
  .record-workspace { grid-template-columns: minmax(0, 1fr); }
  .topic-sidebar { display: none; }
  .mobile-topic-picker { display: block; }
}
@media (max-width: 760px) {
  .record-workspace { display: block; margin-top: var(--space-md); }
  .topic-sidebar { display: none; }
  .mobile-topic-picker { display: block; }
  .record-tools { align-items: stretch; }
  .record-tools > :deep(.el-input) { flex-basis: 100%; width: 100%; max-width: none; }
  .record-tools > :deep(.el-select) { flex: 1; min-width: 160px; }
  .view-toggle :deep(.el-button) { flex: 1; }
  .record-pagination { justify-content: center; }
}
@container (min-width: 460px) { .record-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@container (min-width: 680px) { .record-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@container (min-width: 900px) { .record-grid { grid-template-columns: repeat(4, minmax(0, 1fr)); } }
</style>
