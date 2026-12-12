<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import axios from 'axios'
import { Plus } from '@element-plus/icons-vue'
import PageHeader from '../../components/ui/PageHeader.vue'
import AppDialog from '../../components/AppDialog.vue'
import CardPickerDialog from '../../components/CardPickerDialog.vue'
import ExperimentModuleNav from '../../components/experiment/ExperimentModuleNav.vue'
import ExperimentRecordEditor from '../../components/experiment/ExperimentRecordEditor.vue'
import ExperimentTemplateCard from '../../components/experiment/ExperimentTemplateCard.vue'
import ExperimentRecordReader from '../../components/experiment/ExperimentRecordReader.vue'
import HistoryDialog from '../../components/ui/HistoryDialog.vue'
import HistoryTimeline from '../../components/ui/HistoryTimeline.vue'
import HistoryEvent from '../../components/ui/HistoryEvent.vue'
import SectionHeader from '../../components/ui/SectionHeader.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import type { ExperimentRecordDto, ExperimentRecordRequest, ExperimentTemplateDto, ExperimentTemplatePreset } from '../../types/experiment'
import type { CardDto } from '../../types/card'

const props = defineProps<{ experimentId?: number; embedded?: boolean; sectionId?: string }>()
const router = useRouter(), route = useRoute(), client = useQueryClient()
const selectedExperiment = ref<number>()
watch([() => route.query.experiment, () => props.experimentId], ([value, fixedId]) => { const id = fixedId ?? Number(value); selectedExperiment.value = Number.isSafeInteger(id) && id > 0 ? id : undefined }, { immediate: true })
const archived = ref(false), page = ref(0), keyword = ref('')
const editVisible = ref(false), editorVisible = ref(false), cardPickerVisible = ref(false)
const historyVisible = ref(false), historyPage = ref(0), historyTemplate = ref<ExperimentTemplateDto | null>(null)
const readerVisible = ref(false), readingRecord = ref<ExperimentRecordDto | null>(null)
const editing = ref<ExperimentTemplateDto | null>(null), recording = ref<ExperimentTemplateDto | null>(null)
const emptyPreset = (): ExperimentTemplatePreset => ({ linkedTaskCardId: null, topicIds: [], title: '', content: '', understandingNode: false, methodCandidate: false, highlight: 'GENERAL', references: [] })
const form = reactive<{ experimentId: number | null; method: string; preset: ExperimentTemplatePreset }>({ experimentId: null, method: '', preset: emptyPreset() })
const list = useQuery({ queryKey: computed(() => ['experiment-templates', archived.value, selectedExperiment.value, keyword.value, page.value]), queryFn: () => experimentApi.getTemplates({ archived: archived.value, experimentId: selectedExperiment.value, keyword: keyword.value, page: page.value, size: 20 }) })
const history = useQuery({ queryKey: computed(() => ['experiment-records', historyTemplate.value?.experimentId, 'template-history', historyTemplate.value?.id, historyPage.value]), queryFn: () => experimentApi.getRecords(historyTemplate.value!.experimentId, historyPage.value, 20, { linkedTemplateId: historyTemplate.value!.id, sort: 'recordedOn,desc' }), enabled: computed(() => historyVisible.value && historyTemplate.value != null) })
const experiments = useQuery({ queryKey: ['experiments', 'template-options'], queryFn: async () => {
  const first = await experimentApi.getExperiments('all', 0, 50)
  const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, i) => experimentApi.getExperiments('all', i + 1, 50)))
  return [...first.content, ...rest.flatMap(item => item.content)]
} })
const selectedId = computed(() => recording.value?.experimentId ?? form.experimentId)
const topics = useQuery({ queryKey: computed(() => ['experiment-topics', selectedId.value]), queryFn: () => experimentApi.getTopics(selectedId.value!), enabled: computed(() => selectedId.value != null && (editVisible.value || editorVisible.value)) })
const tasks = useQuery({ queryKey: computed(() => ['experiment-tasks', selectedId.value, 'template-options']), queryFn: async () => {
  const first = await experimentTaskApi.listByExperiment(selectedId.value!, { status: 'ALL', page: 0, size: 50 })
  const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, i) => experimentTaskApi.listByExperiment(selectedId.value!, { status: 'ALL', page: i + 1, size: 50 })))
  return [...first.content, ...rest.flatMap(item => item.content)]
}, enabled: computed(() => selectedId.value != null && (editVisible.value || editorVisible.value)) })
const staleTopics = computed(() => form.preset.topicIds.filter(id => !(topics.data.value ?? []).some(item => item.id === id)))
const staleTask = computed(() => form.preset.linkedTaskCardId != null && !(tasks.data.value ?? []).some(item => item.id === form.preset.linkedTaskCardId))
const missingPreset = computed(() => recording.value && (recording.value.preset.topicIds.some(id => !(topics.data.value ?? []).some(item => item.id === id)) || (recording.value.preset.linkedTaskCardId != null && !(tasks.data.value ?? []).some(item => item.id === recording.value?.preset.linkedTaskCardId))))
const invalidate = () => Promise.all([client.invalidateQueries({ queryKey: ['experiment-templates'] }), client.invalidateQueries({ queryKey: ['experiment-template'] }), client.invalidateQueries({ queryKey: ['experiment-records'] }), client.invalidateQueries({ queryKey: ['experiment-topics'] }), client.invalidateQueries({ queryKey: ['experiment-tasks'] }), client.invalidateQueries({ queryKey: ['experiments'] }), client.invalidateQueries({ queryKey: ['overview'] })])
watch([archived, selectedExperiment, keyword], () => { page.value = 0 })
const openCreate = () => { recording.value = null; editing.value = null; form.experimentId = selectedExperiment.value ?? null; form.method = ''; form.preset = emptyPreset(); editVisible.value = true }
const openEdit = (item: ExperimentTemplateDto) => { recording.value = null; editing.value = item; form.experimentId = item.experimentId; form.method = item.method; form.preset = JSON.parse(JSON.stringify(item.preset)) as ExperimentTemplatePreset; editVisible.value = true }
const save = useMutation({ mutationFn: () => {
  const payload = { experimentId: form.experimentId!, method: form.method.trim(), preset: form.preset }
  return editing.value ? experimentApi.updateTemplate(editing.value.id, { ...payload, expectedVersion: editing.value.version }) : experimentApi.createTemplate(payload)
}, onSuccess: async () => { editVisible.value = false; await invalidate(); ElMessage.success('試法模板已儲存') }, onError: () => ElMessage.error('無法儲存試法模板，請確認預設資料仍然存在。') })
const setState = async (item: ExperimentTemplateDto, kind: 'archive' | 'pin', value: boolean) => {
  try { await experimentApi.setTemplateState(item.id, kind, value, item.version); await invalidate() } catch { ElMessage.error('更新失敗，請重新載入後再試。') }
}
const remove = async (item: ExperimentTemplateDto) => {
  try { await ElMessageBox.confirm('刪除後無法復原；已有探索紀錄的試法請改用封存。', '刪除試法模板', { type: 'warning' }) } catch { return }
  try { await experimentApi.deleteTemplate(item.id, item.version); await invalidate() } catch { ElMessage.error('無法刪除試法模板；已有紀錄時請改用封存。') }
}
const addCards = (cards: CardDto[]) => {
  for (const card of cards) if (!form.preset.references.some(ref => ref.kind === 'CARD' && ref.cardId === Number(card.id))) form.preset.references.push({ kind: 'CARD', cardId: Number(card.id) })
  cardPickerVisible.value = false
}
let attempt: { requestId: string; payload: string } | null = null
const openRecord = (item: ExperimentTemplateDto) => { editing.value = null; recording.value = item; attempt = null; editorVisible.value = true }
const recordingSaving = ref(false)
const saveRecord = async (value: ExperimentRecordRequest) => {
  if (!recording.value || recordingSaving.value) return
  const serialized = JSON.stringify(value)
  if (attempt && attempt.payload !== serialized) { ElMessage.error('新增紀錄內容已變更，請重新確認。'); return }
  attempt ??= { requestId: crypto.randomUUID(), payload: serialized }
  recordingSaving.value = true
  try { await experimentApi.createRecord(recording.value.experimentId, { ...value, requestId: attempt.requestId }); editorVisible.value = false; attempt = null; await invalidate(); ElMessage.success('已新增探索紀錄') }
  catch (error) { if (axios.isAxiosError(error) && [400, 422].includes(error.response?.status ?? 0)) attempt = null; ElMessage.error('無法儲存紀錄，請確認預設資料。') }
  finally { recordingSaving.value = false }
}
const showRecords = (item: ExperimentTemplateDto) => {
  void router.push({ path: `/experiments/${item.experimentId}`, query: { template: String(item.id), ...(props.embedded ? { templateRequest: crypto.randomUUID() } : {}) }, hash: '#exploration-records' })
}
const openHistory = (item: ExperimentTemplateDto) => { historyTemplate.value = item; historyPage.value = 0; historyVisible.value = true }
const openReader = (record: ExperimentRecordDto) => { readingRecord.value = record; readerVisible.value = true }
const recordLabel = (record: ExperimentRecordDto) => record.title || record.content || '未命名探索紀錄'
</script>

<template>
  <section :id="sectionId" :class="embedded ? 'template-embedded' : 'app-list-page app-page app-page--workspace'">
    <PageHeader v-if="!embedded" title="實驗場" description="保留想嘗試的做法，隨時記下新的發現。"><template #titleSuffix><ExperimentModuleNav /></template><template #actions><el-button type="primary" :icon="Plus" @click="openCreate">建立試法模板</el-button></template></PageHeader>
    <SectionHeader v-else title="試法模板" :count="list.data.value?.totalElements" description="保留想嘗試的做法，隨時記下新的發現。"><template #actions><el-button type="primary" :icon="Plus" @click="openCreate">建立試法模板</el-button></template></SectionHeader>
    <div class="template-content" :class="embedded ? 'embedded-content' : 'app-workspace'">
      <div class="template-tools"><el-radio-group v-model="archived" aria-label="試法模板狀態"><el-radio-button :value="false">使用中</el-radio-button><el-radio-button :value="true">已封存</el-radio-button></el-radio-group><div class="template-filters"><el-select v-if="!embedded" v-model="selectedExperiment" clearable filterable placeholder="全部研究領域"><el-option v-for="item in experiments.data.value ?? []" :key="item.id" :label="item.title" :value="item.id" /></el-select><el-input v-model="keyword" clearable placeholder="搜尋試法" aria-label="搜尋試法" /></div></div>
      <p v-if="list.data.value" class="template-summary">{{ archived ? '已封存' : '使用中' }} · {{ list.data.value.totalElements }} 個試法模板</p>
      <el-skeleton v-if="list.isPending.value" :rows="4" animated />
      <el-result v-else-if="list.isError.value" icon="error" title="無法載入試法模板"><template #extra><el-button @click="list.refetch()">重試</el-button></template></el-result>
      <div v-else-if="!list.data.value?.content.length" class="template-empty"><p>{{ keyword.trim() || (!embedded && selectedExperiment) ? '沒有符合條件的試法模板。' : archived ? '目前沒有已封存的試法模板。' : '目前還沒有使用中的試法模板。' }}</p><el-button v-if="keyword.trim()" link type="primary" @click="keyword = ''">清除搜尋</el-button><el-button v-if="!embedded && selectedExperiment" link type="primary" @click="selectedExperiment = undefined">查看全部研究領域</el-button></div>
      <div v-else class="template-grid"><ExperimentTemplateCard v-for="item in list.data.value.content" :key="item.id" :item="item" :embedded="embedded" @open="showRecords(item)" @edit="openEdit(item)" @record="openRecord(item)" @records="openHistory(item)" @pin="setState(item, 'pin', !item.pinned)" @archive="setState(item, 'archive', !item.archived)" @remove="remove(item)" /></div>
      <el-pagination v-if="(list.data.value?.totalPages ?? 0) > 1" class="template-pagination" :current-page="page + 1" :page-size="20" :total="list.data.value?.totalElements ?? 0" layout="prev, pager, next" @current-change="page = $event - 1" />
    </div>
  </section>
  <AppDialog v-model="editVisible" :draft="form" :busy="save.isPending.value" :title="editing ? '編輯試法模板' : '建立試法模板'" width="min(680px, calc(100vw - 32px))" scroll-body>
    <el-form class="template-form" label-position="top"><el-form-item label="研究領域" required><el-select v-model="form.experimentId" filterable placeholder="選擇研究領域" :disabled="!!editing"><el-option v-for="item in experiments.data.value ?? []" :key="item.id" :label="item.title" :value="item.id" /></el-select></el-form-item>
      <el-form-item label="試法" required><el-input v-model="form.method" type="textarea" :rows="3" maxlength="2000" placeholder="寫下想嘗試的做法" /></el-form-item>
      <section class="preset-section"><h3>紀錄預設</h3><p>從模板新增紀錄時帶入，可隨時修改或移除。</p><div class="preset-grid">
      <el-form-item label="研究問題"><el-select v-model="form.preset.linkedTaskCardId" clearable filterable :disabled="!form.experimentId || tasks.isError.value"><el-option v-if="staleTask && form.preset.linkedTaskCardId != null" :value="form.preset.linkedTaskCardId" label="已失效的研究問題，請移除" /><el-option v-for="task in tasks.data.value ?? []" :key="task.id" :label="task.title" :value="task.id" /></el-select><p v-if="staleTask && !tasks.isPending.value">研究問題已不存在，請移除或重新選擇。</p></el-form-item>
      <el-form-item label="探索主題"><el-select v-model="form.preset.topicIds" multiple clearable filterable :disabled="!form.experimentId || topics.isError.value"><el-option v-for="id in staleTopics" :key="`stale-${id}`" :value="id" :label="`已失效的探索主題 #${id}，請移除`" /><el-option v-for="topic in topics.data.value ?? []" :key="topic.id" :value="topic.id" :label="topic.name" /></el-select></el-form-item>
      </div><details class="template-advanced"><summary>更多預設設定</summary><div class="advanced-fields"><el-form-item label="標題"><el-input v-model="form.preset.title" maxlength="255" /></el-form-item><el-form-item label="內容（會帶入可編輯草稿）"><el-input v-model="form.preset.content" type="textarea" :rows="3" maxlength="10000" /></el-form-item><el-form-item label="標記"><el-checkbox v-model="form.preset.methodCandidate">方法備選</el-checkbox><el-checkbox v-model="form.preset.understandingNode">理解節點</el-checkbox></el-form-item><el-form-item label="本次亮點"><el-select v-model="form.preset.highlight"><el-option label="一般" value="GENERAL" /><el-option label="有所收穫" value="GAIN" /><el-option label="克服困難" value="CHALLENGE_OVERCOME" /><el-option label="高峰體驗" value="PEAK_EXPERIENCE" /></el-select></el-form-item>
        <el-form-item label="參考資料"><div class="template-reference-editor"><div v-for="(reference, index) in form.preset.references" :key="index" class="template-reference-row"><span v-if="reference.kind === 'CARD'" class="template-reference-card">收藏卡片 #{{ reference.cardId }}</span><div v-else class="template-reference-url"><el-input v-model="reference.url" placeholder="https://…" aria-label="參考網址" /><el-input v-model="reference.label" placeholder="名稱（選填）" aria-label="參考名稱" /></div><el-button link type="danger" @click="form.preset.references.splice(index, 1)">移除</el-button></div><div class="template-reference-actions"><el-button link type="primary" @click="cardPickerVisible = true">＋收藏卡片</el-button><el-button link type="primary" @click="form.preset.references.push({ kind: 'URL', url: '', label: '' })">＋連結</el-button></div></div></el-form-item>
      </div></details></section>
    </el-form>
    <template #footer="{ requestClose }"><el-button @click="requestClose">取消</el-button><el-button type="primary" :loading="save.isPending.value" :disabled="!form.experimentId || !form.method.trim() || topics.isPending.value || tasks.isPending.value || topics.isError.value || tasks.isError.value || staleTopics.length > 0 || staleTask" @click="save.mutate()">儲存</el-button></template>
  </AppDialog>
  <CardPickerDialog v-model="cardPickerVisible" title="選擇參考卡片" description="選擇要帶入紀錄的收藏卡片。" multiple @confirm-many="addCards" />
  <HistoryDialog v-if="historyVisible && historyTemplate" v-model="historyVisible" title="試法紀錄" :description="`使用「${historyTemplate.method}」留下的探索紀錄。`" width="min(620px, calc(100vw - 32px))">
    <p v-if="history.isPending.value" class="history-state">正在讀取…</p>
    <el-button v-else-if="history.isError.value" @click="history.refetch()">讀取失敗，重試</el-button>
    <HistoryTimeline v-else-if="history.data.value?.content.length"><HistoryEvent v-for="(record, index) in history.data.value.content" :key="record.id" :date="record.recordedOn" date-format="YYYY/MM/DD" :latest="historyPage === 0 && index === 0"><button type="button" class="template-history-item" @click="openReader(record)"><strong>{{ recordLabel(record) }}</strong><span v-if="record.content">{{ record.content }}</span></button></HistoryEvent></HistoryTimeline>
    <p v-else class="history-state">尚未從這個試法留下探索紀錄。</p>
    <el-pagination v-if="(history.data.value?.totalPages ?? 0) > 1" class="history-pagination" :current-page="historyPage + 1" :page-size="20" :pager-count="5" :total="history.data.value?.totalElements ?? 0" layout="prev, pager, next" @current-change="historyPage = $event - 1" />
  </HistoryDialog>
  <ExperimentRecordReader v-model="readerVisible" :record="readingRecord" :experiment-id="historyTemplate?.experimentId" :editable="false" />
  <ExperimentRecordEditor v-if="recording && !missingPreset && !topics.isPending.value && !tasks.isPending.value && !topics.isError.value && !tasks.isError.value" v-model="editorVisible" :experiment-id="recording.experimentId" :initial-template="recording" :task-options="tasks.data.value ?? []" :topic-options="topics.data.value ?? []" :saving="recordingSaving" @save="saveRecord" />
  <el-alert v-if="editorVisible && missingPreset && !topics.isPending.value && !tasks.isPending.value" type="warning" title="模板的研究問題或探索主題已失效，請先編輯模板。" show-icon @close="editorVisible = false" />
</template>

<style scoped>
.template-tools { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:var(--space-sm); }
.template-filters { display:flex; flex-wrap:wrap; gap:var(--space-xs); }
.template-filters :deep(.el-select),.template-filters :deep(.el-input) { width:210px; max-width:100%; }
.template-summary { margin:var(--space-sm) 0; color:var(--el-text-color-secondary); font-size:var(--type-meta); }
.template-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(min(100%,240px),1fr)); align-items:start; gap:var(--space-md); }
.template-content { container-type:inline-size; }
.template-embedded { min-width:0; scroll-margin-top:var(--space-lg); }
.embedded-content { margin-top:var(--space-md); }
.template-empty { display:flex; align-items:center; flex-wrap:wrap; gap:var(--space-sm); padding:var(--space-lg) 0; color:var(--el-text-color-secondary); font-size:var(--type-secondary); }
.template-embedded .template-empty { padding:var(--space-md) 0; }
.template-empty p { margin:0; }
.template-pagination { display:flex; justify-content:flex-end; margin-top:var(--space-lg); }
@container (min-width:1008px) { .template-grid { grid-template-columns:repeat(4,minmax(0,1fr)); } }
.template-form :deep(.el-select) { width:100%; }
.preset-section { margin-top:var(--space-lg); padding-top:var(--space-lg); border-top:1px solid var(--el-border-color-lighter); }
.preset-section h3 { margin:0; font-size:var(--type-card-title); }
.preset-section > p { margin:var(--space-xs) 0 var(--space-md); color:var(--el-text-color-secondary); font-size:var(--type-caption); }
.preset-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:0 var(--space-md); }
.template-advanced { border:1px solid var(--el-border-color-light); border-radius:var(--radius-md); background:var(--el-fill-color-extra-light); }
.template-advanced summary { padding:var(--space-sm) var(--space-md); color:var(--el-text-color-regular); cursor:pointer; }
.advanced-fields { padding:var(--space-sm) var(--space-md) 0; }
.template-reference-editor { display:grid; gap:var(--space-xs); width:100%; }
.template-reference-row { display:flex; align-items:flex-start; gap:var(--space-sm); min-width:0; padding:var(--space-xs); border-radius:var(--radius-sm); background:var(--el-fill-color-lighter); }
.template-reference-card { flex:1; min-width:0; overflow-wrap:anywhere; }
.template-reference-url { display:grid; flex:1; min-width:0; gap:var(--space-xs); }
.template-reference-url :deep(.el-input) { width:100%; min-width:0; }
.template-reference-actions { display:flex; flex-wrap:wrap; gap:var(--space-sm); }
@media (max-width:600px) { .template-reference-row { flex-wrap:wrap; } .template-reference-row :deep(.el-button) { margin-left:auto; } }
.template-history-item { display:grid; width:100%; min-width:0; gap:var(--space-xs); padding:0; border:0; background:transparent; color:inherit; font:inherit; text-align:left; overflow-wrap:anywhere; cursor:pointer; }
.template-history-item strong { color:var(--el-text-color-primary); font-size:var(--type-card-title); }
.template-history-item span { display:-webkit-box; overflow:hidden; color:var(--el-text-color-secondary); font-size:var(--type-secondary); line-height:var(--leading-ui); -webkit-box-orient:vertical; -webkit-line-clamp:2; overflow-wrap:anywhere; white-space:pre-wrap; }
.template-history-item:hover strong,.template-history-item:focus-visible strong { color:var(--el-color-primary); text-decoration:underline; }
.template-history-item:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:2px; }
.history-pagination { display:flex; justify-content:center; margin-top:var(--space-md); }
.history-state { color:var(--el-text-color-secondary); }
@media (max-width:760px) { .template-tools, .template-filters { align-items:stretch; flex-direction:column; } .template-tools :deep(.el-radio-group) { align-self:flex-start; } .template-filters :deep(.el-select), .template-filters :deep(.el-input) { width:100%; } .template-grid { grid-template-columns:minmax(0,1fr); } .template-pagination { justify-content:center; } }
@media (max-width:600px) { .preset-grid { grid-template-columns:minmax(0,1fr); } }
</style>
