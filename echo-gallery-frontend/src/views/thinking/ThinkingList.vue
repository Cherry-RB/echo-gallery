<script lang="ts">
import { reactive } from 'vue'

const collapsedDirections = reactive(new Set<number>())
</script>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Search } from '@element-plus/icons-vue'
import PageHeader from '../../components/ui/PageHeader.vue'
import AppEmptyState from '../../components/ui/AppEmptyState.vue'
import DetailBackToTop from '../../components/ui/DetailBackToTop.vue'
import ExpandableText from '../../components/ExpandableText.vue'
import ThinkingIssueCard from '../../components/thinking/ThinkingIssueCard.vue'
import ThinkingEditDialog from '../../components/thinking/ThinkingEditDialog.vue'
import ThinkingRecordDialog from '../../components/thinking/ThinkingRecordDialog.vue'
import ThinkingDomainManager from '../../components/thinking/ThinkingDomainManager.vue'
import { thinkingApi } from '../../utils/api/thinkingApi'
import { refreshThinking } from '../../utils/thinkingQueries'
import { captureAuthSession } from '../../utils/authSession'
import { thinkingStatuses, type ThinkingDomain, type ThinkingIssue, type ThinkingStatus } from '../../types/thinking'
import { apiErrorMessage } from '../../utils/api/errorMessage'

const route = useRoute(), router = useRouter(), client = useQueryClient()
let active = true
onBeforeUnmount(() => { active = false })
const captureOperation = () => {
  const path = route.fullPath, session = captureAuthSession()
  return { session, isCurrent: () => active && path === route.fullPath && session() }
}
const keywordDraft = ref(String(route.query.q ?? ''))
watch(() => route.query.q, value => { keywordDraft.value = String(value ?? '') })
const domainValue = computed(() => String(route.query.domain ?? 'all'))
const statusValue = computed<ThinkingStatus | 'ALL'>(() => Object.hasOwn(thinkingStatuses, String(route.query.status)) ? String(route.query.status) as ThinkingStatus : 'ALL')
const sortValue = computed<'updated' | 'created' | 'latest'>(() => ['created', 'latest'].includes(String(route.query.sort)) ? String(route.query.sort) as 'created' | 'latest' : 'updated')
const hasFilters = computed(() => Boolean(String(route.query.q ?? '').trim()) || statusValue.value !== 'ALL')
const clearFilters = () => router.replace({ query: { domain: route.query.domain, sort: route.query.sort } })
const page = computed(() => Math.max(0, Number.parseInt(String(route.query.page ?? '0'), 10) || 0))
const params = computed(() => ({
  keyword: String(route.query.q ?? ''), domainId: /^[1-9]\d*$/.test(domainValue.value) ? Number(domainValue.value) : undefined,
  unclassified: domainValue.value === 'unclassified', status: statusValue.value, sort: sortValue.value, page: page.value, size: 20,
}))
const issues = useQuery({
  queryKey: computed(() => ['thinking', 'issues', params.value]), queryFn: () => thinkingApi.list(params.value),
  refetchOnWindowFocus: false, refetchOnReconnect: false,
})
const domains = useQuery({ queryKey: ['thinking', 'domains'], queryFn: thinkingApi.domains })
const selectedDomain = computed(() => domains.data.value?.find(domain => domain.id === params.value.domainId))
const hasDomainContext = computed(() => Boolean(selectedDomain.value?.description.trim() || selectedDomain.value?.desiredChange.trim()))
const directionExpanded = computed(() => selectedDomain.value != null && !collapsedDirections.has(selectedDomain.value.id))
const directionContentIds = computed(() => {
  const domain = selectedDomain.value
  if (!domain) return undefined
  return [
    domain.description.trim() && `domain-context-${domain.id}`,
    domain.desiredChange.trim() && `domain-outcome-${domain.id}`,
  ].filter(Boolean).join(' ')
})
const toggleDirection = (domainId: number) => {
  if (collapsedDirections.has(domainId)) collapsedDirections.delete(domainId)
  else collapsedDirections.add(domainId)
}
const showAllDomains = ref(false)
const visibleDomains = computed(() => {
  const all = domains.data.value ?? []
  if (showAllDomains.value) return all
  const visible = all.slice(0, 4)
  if (selectedDomain.value && !visible.includes(selectedDomain.value)) visible.push(selectedDomain.value)
  return visible
})
const domainLocation = (domain?: string) => ({
  path: '/thinking',
  query: { ...route.query, domain, page: undefined },
})
watch(() => [issues.data.value?.totalPages, page.value] as const, ([totalPages, currentPage]) => {
  if (totalPages == null || currentPage < Math.max(1, totalPages)) return
  void router.replace({ query: { ...route.query, page: totalPages > 1 ? String(totalPages - 1) : undefined } })
})
const setQuery = (key: string, value: string) => router.replace({ query: { ...route.query, [key]: value || undefined, page: undefined } })
const editVisible = ref(false), recordId = ref<number>(), domainManager = ref(false), editingId = ref<number>()
const domainToEdit = ref<ThinkingDomain>()
const openDomainManager = (domain?: ThinkingDomain) => {
  domainToEdit.value = domain
  domainManager.value = true
}
const editMode = ref<'create' | 'info'>('create')
const openCreate = () => { editMode.value = 'create'; editingId.value = undefined; editVisible.value = true }
const openEdit = (id: number) => { editMode.value = 'info'; editingId.value = id; editVisible.value = true }
const open = (id: number) => router.push({ path: '/thinking/' + id, query: { returnTo: route.fullPath } })
const saved = async (issue: ThinkingIssue) => {
  const { session, isCurrent } = captureOperation()
  if (editMode.value === 'create') { await nextTick(); if (isCurrent()) await open(issue.id) }
  else if (session()) await client.invalidateQueries({ queryKey: ['thinking', 'issues'] })
}
const changeStatus = async (issue: ThinkingIssue, status: ThinkingStatus) => {
  const { session, isCurrent } = captureOperation()
  try {
    await refreshThinking(client, issue.id, await thinkingApi.info(issue.id, { status, expectedInfoVersion: issue.infoVersion }), session)
    if (session()) await client.invalidateQueries({ queryKey: ['thinking', 'issues'] })
  }
  catch (e) { if (isCurrent()) ElMessage.error(apiErrorMessage(e, '狀態未儲存，請重新載入後核對。')) }
}
const pendingDeletes = new Set<number>()
const remove = async (issue: ThinkingIssue) => {
  const savedId = issue.id, expectedVersion = issue.rowVersion
  if (pendingDeletes.has(savedId)) return
  const { session, isCurrent } = captureOperation()
  pendingDeletes.add(savedId)
  try {
    try { await ElMessageBox.confirm('議題文字與素材會永久刪除；作品與展品保留，作品關聯會解除。', '刪除「' + issue.title + '」', { type: 'warning', confirmButtonText: '刪除議題', cancelButtonText: '取消' }) }
    catch { return }
    if (!session()) return
    await thinkingApi.delete(savedId, expectedVersion)
    if (!session()) return
    await Promise.all([client.invalidateQueries({ queryKey: ['thinking'] }), client.invalidateQueries({ queryKey: ['works'] }), client.invalidateQueries({ queryKey: ['overview'] })])
  } catch (e) { if (isCurrent()) ElMessage.error(apiErrorMessage(e, '刪除失敗，請重新載入後核對。')) }
  finally { pendingDeletes.delete(savedId) }
}
</script>
<template>
  <section class="thinking-list app-page app-page--workspace app-list-page">
    <PageHeader title="思考場" description="留下關心的事，下次回來接著想。">
      <template #actions>
        <el-button @click="openDomainManager()">管理領域</el-button>
        <el-button type="primary" @click="openCreate">＋新增議題</el-button>
      </template>
    </PageHeader>
    <nav class="thinking-domains" aria-label="思考場領域">
      <RouterLink :to="domainLocation()" :aria-current="domainValue === 'all' ? 'page' : undefined">全部議題</RouterLink>
      <RouterLink v-for="domain in visibleDomains" :key="domain.id" :to="domainLocation(String(domain.id))"
        :aria-current="params.domainId === domain.id ? 'page' : undefined">
        {{ domain.name }}
      </RouterLink>
      <RouterLink :to="domainLocation('unclassified')" :aria-current="params.unclassified ? 'page' : undefined">未分類</RouterLink>
      <el-button v-if="(domains.data.value?.length ?? 0) > 4" text :aria-expanded="showAllDomains" @click="showAllDomains = !showAllDomains">
        {{ showAllDomains ? '收起領域' : '顯示所有領域' }}
      </el-button>
      <el-button v-if="domains.isError.value" link type="primary" @click="domains.refetch()">重試載入領域</el-button>
    </nav>
    <div class="thinking-workspace app-workspace app-workspace--edge-to-edge app-stack">
      <section v-if="selectedDomain" class="thinking-direction" aria-label="領域方向">
        <div v-if="hasDomainContext" class="thinking-direction-content app-panel" :class="{ 'has-both': selectedDomain.description.trim() && selectedDomain.desiredChange.trim() }">
          <div class="thinking-direction-actions">
            <el-button size="small" link type="primary" :aria-expanded="directionExpanded" :aria-controls="directionContentIds" @click="toggleDirection(selectedDomain.id)">
              {{ directionExpanded ? '收起' : '展開' }}
              <el-icon class="thinking-direction-caret" :class="{ 'is-expanded': directionExpanded }" aria-hidden="true"><ArrowDown /></el-icon>
            </el-button>
            <el-button size="small" link type="primary" @click="openDomainManager(selectedDomain)">編輯領域</el-button>
          </div>
          <div v-if="selectedDomain.description.trim()" class="thinking-direction-context">
            <h2>領域脈絡</h2>
            <div v-show="directionExpanded" :id="'domain-context-' + selectedDomain.id" class="thinking-direction-copy">
              <ExpandableText v-if="directionExpanded" :content="selectedDomain.description" :lines="5" />
            </div>
          </div>
          <span v-if="selectedDomain.description.trim() && selectedDomain.desiredChange.trim()" class="thinking-direction-arrow" aria-hidden="true">→</span>
          <div v-if="selectedDomain.desiredChange.trim()" class="thinking-direction-outcome">
            <h2>期待的改變</h2>
            <div v-show="directionExpanded" :id="'domain-outcome-' + selectedDomain.id" class="thinking-direction-copy">
              <ExpandableText v-if="directionExpanded" :content="selectedDomain.desiredChange" :lines="5" />
            </div>
          </div>
        </div>
        <el-button v-else class="thinking-direction-empty" link type="primary" @click="openDomainManager(selectedDomain)">補充領域脈絡</el-button>
      </section>
      <form class="thinking-toolbar app-toolbar" role="search" aria-label="搜尋議題" @submit.prevent="setQuery('q', keywordDraft.trim())">
        <el-input v-model="keywordDraft" :prefix-icon="Search" clearable placeholder="搜尋議題…" aria-label="搜尋議題" @clear="setQuery('q', '')" />
        <el-select :model-value="statusValue" aria-label="議題狀態篩選" @change="setQuery('status', String($event))">
          <el-option label="全部狀態" value="ALL" /><el-option v-for="(label, value) in thinkingStatuses" :key="value" :label="label" :value="value" />
        </el-select>
        <el-select :model-value="sortValue" aria-label="議題排序" @change="setQuery('sort', String($event))">
          <el-option label="最近更新" value="updated" /><el-option label="最近建立" value="created" /><el-option label="最新紀錄" value="latest" />
        </el-select>
        <el-button native-type="submit" type="primary">搜尋</el-button>
      </form>
      <div class="thinking-result-summary">
        <span v-if="issues.data.value" aria-live="polite">{{ issues.data.value.totalElements }} 個議題</span>
        <el-button v-if="hasFilters" link type="primary" @click="clearFilters">清除篩選</el-button>
      </div>
      <el-skeleton v-if="issues.isPending.value" :rows="8" animated />
      <el-result v-else-if="issues.isError.value" icon="error" title="無法讀取議題">
        <template #extra><el-button @click="issues.refetch()">重新載入</el-button><el-button v-if="hasFilters" @click="clearFilters">清除篩選</el-button></template>
      </el-result>
      <div v-else-if="issues.data.value?.content.length" class="thinking-grid">
        <ThinkingIssueCard v-for="issue in issues.data.value.content" :key="issue.id" :issue="issue" @open="open" @record="recordId = $event" @edit="openEdit" @status="changeStatus" @delete="remove" />
      </div>
      <AppEmptyState v-else :description="hasFilters ? '沒有符合條件的議題，試著調整搜尋或篩選。' : '從一件關心的事開始。先留下一個標題，不必急著分類或想好下一步。'">
        <el-button v-if="hasFilters" @click="clearFilters">清除篩選</el-button>
        <el-button v-else type="primary" @click="openCreate">＋新增議題</el-button>
      </AppEmptyState>
      <el-pagination v-if="(issues.data.value?.totalPages ?? 0) > 1" class="app-list-pagination" layout="total, prev, pager, next"
        :current-page="page + 1" :page-size="20" :total="issues.data.value?.totalElements ?? 0"
        @current-change="router.replace({ query: { ...route.query, page: String($event - 1) } })" />
    </div>
    <DetailBackToTop />
    <ThinkingEditDialog v-if="editVisible" v-model="editVisible" :mode="editMode" :issue-id="editingId"
      :initial-domain-id="params.domainId" @saved="saved" />
    <ThinkingRecordDialog v-if="recordId != null" :model-value="true" :issue-id="recordId" @update:model-value="recordId = undefined" />
    <ThinkingDomainManager v-if="domainManager" v-model="domainManager" :initial-domain="domainToEdit" />
  </section>
</template>
<style scoped>
.thinking-workspace { min-width: 0; }
.thinking-domains { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); margin-bottom: var(--space-md); }
.thinking-domains a { padding: var(--space-xs) var(--space-sm); max-width: 100%; overflow-wrap: anywhere; color: var(--el-text-color-regular); background: var(--el-bg-color); text-decoration: none; border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-domains a:hover { color: var(--el-color-primary); border-color: var(--el-color-primary-light-5); }
.thinking-domains a[aria-current] { color: var(--el-color-white); background: var(--el-color-primary); border-color: var(--el-color-primary); }
.thinking-direction { min-width: 0; overflow-wrap: anywhere; }
.thinking-direction-content { display: grid; padding: var(--space-md); gap: var(--space-xs) var(--space-md); align-items: start; grid-template-columns: minmax(0, 1fr) auto; }
.thinking-direction-content.has-both { grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr) auto; }
.thinking-direction-content h2 { margin: 0; font-size: var(--type-card-title); font-weight: var(--weight-regular); color: var(--el-text-color-secondary); }
.thinking-direction-copy { margin-top: var(--space-xs); }
.thinking-direction-copy :deep(.expandable-content) { color: var(--el-text-color-primary); }
.thinking-direction-context, .thinking-direction-outcome { min-width: 0; grid-area: 1 / 1; }
.thinking-direction-content.has-both .thinking-direction-arrow { grid-area: 1 / 2; }
.thinking-direction-content.has-both .thinking-direction-outcome { grid-area: 1 / 3; }
.thinking-direction-actions { grid-column: -2; grid-row: 1; justify-self: end; display: flex; flex-wrap: wrap; justify-content: flex-end; gap: var(--space-xs); }
.thinking-direction-actions > :deep(.el-button) { margin-left: 0; }
.thinking-direction-caret { margin-inline-start: var(--space-2xs); }
.thinking-direction-caret.is-expanded { transform: rotate(180deg); }
.thinking-direction-outcome h2, .thinking-direction-arrow { color: var(--el-color-primary); }
.thinking-direction-arrow { font-size: var(--type-section-title); }
.thinking-toolbar { display: grid; grid-template-columns: minmax(0, 1fr) minmax(120px, 180px) minmax(120px, 180px) auto; gap: var(--space-sm); align-items: center; }
.thinking-result-summary { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-sm); color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.thinking-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-md); align-items: start; }
.thinking-list :deep(.app-page-actions) { gap: var(--space-xs); }
@media (max-width: 760px) {
  .thinking-grid { grid-template-columns: minmax(0, 1fr); }
  .thinking-direction-content.has-both { display: flex; flex-direction: column; gap: var(--space-xs); }
  .thinking-direction-content.has-both .thinking-direction-actions { align-self: end; }
  .thinking-direction-arrow { transform: rotate(90deg); }
  .thinking-toolbar { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .thinking-list :deep(.app-page-actions) { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); width: 100%; }
  .thinking-list :deep(.app-page-actions > .el-button) { margin: 0; }
}
</style>
