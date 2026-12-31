<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, toRef, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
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
import { refreshThinking, removeThinkingIssueQueries } from '../../utils/thinkingQueries'
import { captureAuthSession } from '../../utils/authSession'
import { thinkingStatuses, type ThinkingDomain, type ThinkingIssue, type ThinkingStatus } from '../../types/thinking'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { thinkingListState } from '../../utils/thinkingListState'
import { fitDomainRow } from '../../utils/domainRow'

const route = useRoute(), router = useRouter(), client = useQueryClient()
const listState = thinkingListState(client)
const collapsedDirections = listState.collapsedDirections
const returning = listState.returning?.path === route.fullPath ? { ...listState.returning } : undefined
listState.returning = undefined
const ready = ref(!returning?.updated)
const resultsElement = ref<HTMLElement>()
onMounted(async () => {
  if (!returning) window.scrollTo({ top: 0 })
  if (returning?.updated) {
    await router.replace({ query: { ...route.query, page: undefined } })
    ready.value = true
  }
})
onBeforeRouteLeave((to, from) => {
  if (/^\/thinking\/[1-9]\d*$/.test(to.path)) {
    listState.returning = { path: from.fullPath, scrollTop: window.scrollY, keywordDraft: keywordDraft.value, updated: false }
  }
})
let active = true
onBeforeUnmount(() => { active = false })
const captureOperation = () => {
  const path = route.fullPath, session = captureAuthSession()
  return { session, isCurrent: () => active && path === route.fullPath && session() }
}
const keywordDraft = ref(returning?.keywordDraft ?? String(route.query.q ?? ''))
watch(() => route.query.q, value => { keywordDraft.value = String(value ?? '') })
const domainValue = computed(() => String(route.query.domain ?? 'all'))
const archivedDomains = computed(() => domainValue.value === 'archived')
const archivedDomainId = computed(() => archivedDomains.value && /^[1-9]\d*$/.test(String(route.query.archivedDomain)) ? Number(route.query.archivedDomain) : undefined)
const statusValue = computed<ThinkingStatus | 'ALL' | 'ACTIVE'>(() => route.query.status === 'ACTIVE' ? 'ACTIVE' : Object.hasOwn(thinkingStatuses, String(route.query.status)) ? String(route.query.status) as ThinkingStatus : 'ALL')
const sortValue = computed<'updated' | 'created' | 'latest'>(() => ['created', 'latest'].includes(String(route.query.sort)) ? String(route.query.sort) as 'created' | 'latest' : 'updated')
const hasFilters = computed(() => Boolean(String(route.query.q ?? '').trim()) || statusValue.value !== 'ALL')
const clearFilters = () => router.replace({ query: { domain: route.query.domain, archivedDomain: route.query.archivedDomain, sort: route.query.sort } })
const page = computed(() => Math.max(0, Number.parseInt(String(route.query.page ?? '0'), 10) || 0))
const params = computed(() => ({
  keyword: String(route.query.q ?? ''), domainId: archivedDomainId.value ?? (/^[1-9]\d*$/.test(domainValue.value) ? Number(domainValue.value) : undefined),
  unclassified: domainValue.value === 'unclassified', archivedDomains: archivedDomains.value, status: statusValue.value, sort: sortValue.value, page: page.value, size: 20,
}))
const issues = useQuery({
  enabled: ready,
  queryKey: computed(() => ['thinking', 'issues', params.value]), queryFn: () => thinkingApi.list(params.value),
  refetchOnWindowFocus: false, refetchOnReconnect: false,
})
const domains = useQuery({ queryKey: ['thinking', 'domains'], queryFn: thinkingApi.domains })
let restored = !returning
watch([ready, issues.isPending, issues.isFetching, domains.isPending, domains.isFetching, resultsElement], async () => {
  if (restored || !ready.value || issues.isPending.value || issues.isFetching.value || domains.isPending.value || domains.isFetching.value || !resultsElement.value) return
  restored = true
  await nextTick()
  if (!active || route.path !== '/thinking' || !listState.session()) return
  if (returning?.updated) resultsElement.value?.scrollIntoView({ block: 'start' })
  else window.scrollTo({ top: returning?.scrollTop ?? 0 })
}, { flush: 'post', immediate: true })
const activeDomains = computed(() => (domains.data.value ?? []).filter(domain => !domain.archived))
const archivedDomainOptions = computed(() => (domains.data.value ?? []).filter(domain => domain.archived))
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
const showAllDomains = toRef(listState, 'showAllDomains')
const domainNav = ref<HTMLElement>()
const domainMeasure = ref<HTMLElement>()
const domainFit = ref<{ overflow: boolean; indices: number[] }>({ overflow: false, indices: [] })
let domainObserver: ResizeObserver | undefined
const measureDomains = () => {
  if (!domainNav.value || !domainMeasure.value || domainNav.value.clientWidth <= 0) return
  const widths = Array.from(domainMeasure.value.children, child => child.getBoundingClientRect().width)
  const gap = Number.parseFloat(getComputedStyle(domainNav.value).columnGap) || 0
  domainFit.value = fitDomainRow(domainNav.value.clientWidth, widths.slice(0, 3), widths.slice(4), widths[3] ?? 0, gap,
    activeDomains.value.findIndex(domain => domain.id === selectedDomain.value?.id))
}
const observeDomainSizes = () => {
  domainObserver?.disconnect()
  if (domainNav.value) domainObserver?.observe(domainNav.value)
  for (const child of domainMeasure.value?.children ?? []) domainObserver?.observe(child)
}
onMounted(() => {
  if (typeof ResizeObserver !== 'undefined') {
    domainObserver = new ResizeObserver(measureDomains)
    observeDomainSizes()
  }
  measureDomains()
})
watch([activeDomains, () => selectedDomain.value?.id], async () => {
  await nextTick()
  if (active) {
    observeDomainSizes()
    measureDomains()
  }
}, { flush: 'post' })
onBeforeUnmount(() => domainObserver?.disconnect())
const visibleDomains = computed(() => {
  const all = activeDomains.value
  if (showAllDomains.value || !domainFit.value.overflow) return all
  return all.filter((_, index) => domainFit.value.indices.includes(index))
})
const domainLocation = (domain?: string) => ({
  path: '/thinking',
  query: { ...route.query, domain, archivedDomain: undefined, page: undefined },
})
watch(() => [issues.data.value?.totalPages, page.value] as const, ([totalPages, currentPage]) => {
  if (totalPages == null || currentPage < Math.max(1, totalPages)) return
  void router.replace({ query: { ...route.query, page: totalPages > 1 ? String(totalPages - 1) : undefined } })
})
const setQuery = (key: string, value: string) => router.replace({ query: { ...route.query, [key]: value || undefined, page: undefined } })
const editVisible = ref(false), recordId = ref<number>(), domainManager = ref(false), editingId = ref<number>()
watch(() => [selectedDomain.value?.archived, domainValue.value, domainManager.value], () => {
  // 舊書籤仍可開啟已封存領域；管理彈窗內的狀態變更由該流程同步網址。
  if (selectedDomain.value?.archived && !archivedDomains.value && !domainManager.value) {
    void router.replace({ query: { ...route.query, domain: 'archived', archivedDomain: String(selectedDomain.value.id), page: undefined } })
  }
}, { immediate: true })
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
    await removeThinkingIssueQueries(client, savedId, session)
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
    <div ref="domainMeasure" class="thinking-domains thinking-domain-measure" aria-hidden="true" inert>
      <span class="domain-measure-link">全部議題</span>
      <span class="domain-measure-link">未分類</span>
      <span class="domain-measure-link">已封存</span>
      <el-button text tabindex="-1">顯示所有領域</el-button>
      <span v-for="domain in activeDomains" :key="domain.id" class="domain-measure-link">{{ domain.name }}</span>
    </div>
    <nav ref="domainNav" class="thinking-domains" aria-label="思考場領域">
      <RouterLink :to="domainLocation()" :aria-current="domainValue === 'all' ? 'page' : undefined">全部議題</RouterLink>
      <RouterLink v-for="domain in visibleDomains" :key="domain.id" :to="domainLocation(String(domain.id))"
        :aria-current="params.domainId === domain.id ? 'page' : undefined">
        {{ domain.name }}
      </RouterLink>
      <RouterLink :to="domainLocation('unclassified')" :aria-current="params.unclassified ? 'page' : undefined">未分類</RouterLink>
      <RouterLink :to="domainLocation('archived')" :aria-current="archivedDomains ? 'page' : undefined">已封存</RouterLink>
      <el-button v-if="domainFit.overflow" text :aria-expanded="showAllDomains" @click="showAllDomains = !showAllDomains">
        {{ showAllDomains ? '收起領域' : '顯示所有領域' }}
      </el-button>
      <el-button v-if="domains.isError.value" link type="primary" @click="domains.refetch()">重試載入領域</el-button>
    </nav>
    <div ref="resultsElement" class="thinking-workspace app-workspace app-workspace--edge-to-edge app-stack">
      <div v-if="archivedDomains" class="thinking-archive-filter">
        <el-select :model-value="archivedDomainId" clearable placeholder="所有已封存領域" aria-label="選擇已封存領域" @change="setQuery('archivedDomain', $event == null ? '' : String($event))">
          <el-option v-for="domain in archivedDomainOptions" :key="domain.id" :value="domain.id" :label="domain.name" />
        </el-select>
        <span>這些議題所屬的領域已封存，內容仍保留。</span>
      </div>
      <section v-if="selectedDomain" class="thinking-direction" aria-label="領域方向">
        <div v-if="hasDomainContext" class="thinking-direction-content app-panel" :class="{ 'has-both': selectedDomain.description.trim() && selectedDomain.desiredChange.trim() }">
          <div v-if="selectedDomain.description.trim()" class="thinking-direction-context">
            <div class="thinking-direction-heading">
              <h2>領域脈絡</h2>
              <div v-if="!selectedDomain.desiredChange.trim()" class="thinking-direction-actions">
                <el-button size="small" link type="primary" :aria-expanded="directionExpanded" :aria-controls="directionContentIds" @click="toggleDirection(selectedDomain.id)">
                  {{ directionExpanded ? '收起' : '展開' }}
                  <el-icon class="thinking-direction-caret" :class="{ 'is-expanded': directionExpanded }" aria-hidden="true"><ArrowDown /></el-icon>
                </el-button>
                <el-button size="small" link type="primary" @click="openDomainManager(selectedDomain)">編輯領域</el-button>
              </div>
            </div>
            <div v-show="directionExpanded" :id="'domain-context-' + selectedDomain.id" class="thinking-direction-copy">
              <ExpandableText v-if="directionExpanded" :content="selectedDomain.description" :lines="5" />
            </div>
          </div>
          <span v-if="selectedDomain.description.trim() && selectedDomain.desiredChange.trim()" class="thinking-direction-arrow" aria-hidden="true">→</span>
          <div v-if="selectedDomain.desiredChange.trim()" class="thinking-direction-outcome">
            <div class="thinking-direction-heading">
              <h2>期待的改變</h2>
              <div class="thinking-direction-actions">
                <el-button size="small" link type="primary" :aria-expanded="directionExpanded" :aria-controls="directionContentIds" @click="toggleDirection(selectedDomain.id)">
                  {{ directionExpanded ? '收起' : '展開' }}
                  <el-icon class="thinking-direction-caret" :class="{ 'is-expanded': directionExpanded }" aria-hidden="true"><ArrowDown /></el-icon>
                </el-button>
                <el-button size="small" link type="primary" @click="openDomainManager(selectedDomain)">編輯領域</el-button>
              </div>
            </div>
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
          <el-option label="全部狀態" value="ALL" /><el-option label="可接續（醞釀、思考、嘗試中）" value="ACTIVE" /><el-option v-for="(label, value) in thinkingStatuses" :key="value" :label="label" :value="value" />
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
      <AppEmptyState v-else :description="hasFilters ? '沒有符合條件的議題，試著調整搜尋或篩選。' : archivedDomains ? '目前沒有這個範圍的已封存領域議題。' : '從一件關心的事開始。先留下一個標題，不必急著分類或想好下一步。'">
        <el-button v-if="hasFilters" @click="clearFilters">清除篩選</el-button>
        <el-button v-else-if="archivedDomains" @click="openDomainManager()">管理領域</el-button>
        <el-button v-else type="primary" @click="openCreate">＋新增議題</el-button>
      </AppEmptyState>
      <el-pagination v-if="(issues.data.value?.totalPages ?? 0) > 1" class="app-list-pagination" layout="total, prev, pager, next"
        :current-page="page + 1" :page-size="20" :total="issues.data.value?.totalElements ?? 0"
        @current-change="router.replace({ query: { ...route.query, page: String($event - 1) } })" />
    </div>
    <DetailBackToTop />
    <ThinkingEditDialog v-if="editVisible" v-model="editVisible" :mode="editMode" :issue-id="editingId"
      :initial-domain-id="archivedDomains ? undefined : params.domainId" @saved="saved" />
    <ThinkingRecordDialog v-if="recordId != null" :model-value="true" :issue-id="recordId" @update:model-value="recordId = undefined" />
    <ThinkingDomainManager v-if="domainManager" v-model="domainManager" :initial-domain="domainToEdit" :initial-archived="archivedDomains" />
  </section>
</template>
<style scoped>
.thinking-workspace { position: relative; min-width: 0; }
.thinking-archive-filter { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-sm); color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.thinking-archive-filter .el-select { width: min(280px, 100%); }
.thinking-domains { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); margin-bottom: var(--space-md); }
.thinking-domains a, .domain-measure-link { padding: var(--space-xs) var(--space-sm); max-width: 100%; overflow-wrap: anywhere; color: var(--el-text-color-regular); background: var(--el-bg-color); text-decoration: none; border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-domain-measure { position: absolute; inset: 0 auto auto 0; width: 100%; height: 0; overflow: hidden; flex-wrap: nowrap; visibility: hidden; pointer-events: none; }
.thinking-domain-measure > * { flex: none; max-width: none; white-space: nowrap; }
.thinking-domains a:hover { color: var(--el-color-primary); border-color: var(--el-color-primary-light-5); }
.thinking-domains a[aria-current] { color: var(--el-color-white); background: var(--el-color-primary); border-color: var(--el-color-primary); }
.thinking-direction { min-width: 0; overflow-wrap: anywhere; }
.thinking-direction-content { display: grid; padding: var(--space-md); gap: var(--space-xs) var(--space-md); align-items: start; grid-template-columns: minmax(0, 1fr); }
.thinking-direction-content.has-both { grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr); }
.thinking-direction-content h2 { margin: 0; font-size: var(--type-card-title); font-weight: var(--weight-semibold); color: var(--el-text-color-secondary); }
.thinking-direction-heading { display: flex; align-items: start; justify-content: space-between; flex-wrap: wrap; gap: var(--space-xs); }
.thinking-direction-copy { margin-top: var(--space-xs); }
.thinking-direction-copy :deep(.expandable-content) { color: var(--el-text-color-primary); }
.thinking-direction-context, .thinking-direction-outcome { min-width: 0; }
.thinking-direction-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: var(--space-xs); margin-inline-start: auto; }
.thinking-direction-actions > :deep(.el-button) { margin-left: 0; }
.thinking-direction-caret { margin-inline-start: var(--space-2xs); }
.thinking-direction-caret.is-expanded { transform: rotate(180deg); }
.thinking-direction-outcome h2, .thinking-direction-arrow { color: var(--el-color-primary); }
.thinking-direction-arrow { font-size: var(--type-section-title); font-weight: var(--weight-semibold); }
.thinking-toolbar { display: grid; grid-template-columns: minmax(0, 1fr) minmax(120px, 180px) minmax(120px, 180px) auto; gap: var(--space-sm); align-items: center; }
.thinking-result-summary { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-sm); color: var(--el-text-color-secondary); font-size: var(--type-secondary); }
.thinking-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-md); align-items: stretch; }
.thinking-list :deep(.app-page-actions) { gap: var(--space-xs); }
@media (max-width: 760px) {
  .thinking-grid { grid-template-columns: minmax(0, 1fr); }
  .thinking-direction-content.has-both { display: flex; flex-direction: column; gap: var(--space-xs); }
  .thinking-direction-content.has-both .thinking-direction-context, .thinking-direction-content.has-both .thinking-direction-outcome { display: block; width: 100%; }
  .thinking-direction-arrow { transform: rotate(90deg); }
  .thinking-toolbar { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .thinking-list :deep(.app-page-actions) { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); width: 100%; }
  .thinking-list :deep(.app-page-actions > .el-button) { margin: 0; }
}
</style>
