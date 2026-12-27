<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowLeft, ArrowRight, MoreFilled } from '@element-plus/icons-vue'
import SidePanel from '../../components/ui/SidePanel.vue'
import DetailShell from '../../components/ui/DetailShell.vue'
import DetailBackToTop from '../../components/ui/DetailBackToTop.vue'
import ExpandableText from '../../components/ExpandableText.vue'
import ThinkingRelationList from '../../components/thinking/ThinkingRelationList.vue'
import MaterialLinkItem from '../../components/material/MaterialLinkItem.vue'
import ThinkingRecordDialog from '../../components/thinking/ThinkingRecordDialog.vue'
import ThinkingEditDialog from '../../components/thinking/ThinkingEditDialog.vue'
import { thinkingApi } from '../../utils/api/thinkingApi'
import { workApi } from '../../utils/api/workApi'
import { workUseTarget } from '../../utils/workFlow'
import { publishThinkingParts, refreshThinking, removeThinkingIssueQueries } from '../../utils/thinkingQueries'
import { captureAuthSession } from '../../utils/authSession'
import { markThinkingListUpdated } from '../../utils/thinkingListState'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { formatDate } from '../../utils/formatDate'
import { thinkingStatuses, type ThinkingEditMode, type ThinkingMaterial, type ThinkingSavedParts, type ThinkingStatus } from '../../types/thinking'

const route = useRoute(), router = useRouter(), client = useQueryClient()
const id = computed(() => Number(route.params.id))
const validId = computed(() => Number.isSafeInteger(id.value) && id.value > 0)
const issue = useQuery({ queryKey: computed(() => ['thinking', 'issue', id.value]), queryFn: () => thinkingApi.get(id.value), enabled: validId, refetchOnWindowFocus: false })
const domains = useQuery({ queryKey: ['thinking', 'domains'], queryFn: thinkingApi.domains })
const issueDomainArchived = computed(() => domains.data.value?.find(domain => domain.id === issue.data.value?.domain?.id)?.archived ?? false)
const domainLocation = computed(() => ({ path: '/thinking', query: issueDomainArchived.value
  ? { domain: 'archived', archivedDomain: String(issue.data.value?.domain?.id) }
  : { domain: String(issue.data.value?.domain?.id) } }))
const materials = useQuery({ queryKey: computed(() => ['thinking', 'materials', id.value]), queryFn: () => thinkingApi.materials(id.value), enabled: validId })
const works = useQuery({ queryKey: computed(() => ['thinking', 'works', id.value]), queryFn: () => thinkingApi.works(id.value), enabled: validId })
const historyOpen = ref(false), recordVisible = ref(false), editVisible = ref(false), settingBusy = ref(false), deleting = ref(false)
const editMode = ref<ThinkingEditMode>('info'), editingMaterial = ref<ThinkingMaterial>()
const titleElement = ref<HTMLElement>()
const content = useQuery({ queryKey: computed(() => ['thinking', 'content', id.value]), queryFn: () => thinkingApi.content(id.value), enabled: computed(() => validId.value && historyOpen.value), refetchOnWindowFocus: false })
const refreshError = ref(''), refreshing = ref(false)
let refreshTicket = 0, pageGeneration = 0, active = true
// 先收合再讓查詢切換議題，避免沿用上一頁的展開狀態讀取全文。
watch(id, () => {
  historyOpen.value = false; refreshError.value = ''; refreshing.value = false
  settingBusy.value = false; deleting.value = false; refreshTicket++; pageGeneration++
}, { flush: 'sync' })
onBeforeUnmount(() => { active = false; refreshTicket++ })
const captureOperation = () => {
  const savedId = id.value, page = pageGeneration, session = captureAuthSession()
  return { savedId, session, isCurrent: () => active && page === pageGeneration && savedId === id.value && session() }
}
const synchronize = async (parts?: ThinkingSavedParts, session = captureAuthSession(), savedId = id.value) => {
  if (parts && session()) markThinkingListUpdated(client)
  // 已切頁的操作仍更新原議題快取，不占用新頁面的刷新序號或提示狀態。
  const ticket = active && savedId === id.value ? ++refreshTicket : undefined
  const canUpdatePage = () => active && savedId === id.value && ticket !== undefined && ticket === refreshTicket && session()
  if (canUpdatePage()) refreshing.value = true
  try {
    if (parts && !await publishThinkingParts(client, savedId, parts, session)) return
    const result = await refreshThinking(client, savedId, undefined, session)
    if (result && canUpdatePage()) refreshError.value = ''
  } catch {
    if (canUpdatePage()) refreshError.value = '內容已儲存，但其他議題資訊尚未更新。可重試讀取，不會再次儲存內容。'
  } finally { if (canUpdatePage()) refreshing.value = false }
}
watch(() => issue.data.value?.id, async () => { await nextTick(); titleElement.value?.focus({ preventScroll: true }) })
const goBack = () => {
  if (window.history.state?.back) { router.back(); return }
  const target = typeof route.query.returnTo === 'string' ? route.query.returnTo : ''
  try {
    const url = new URL(target, 'https://echo-gallery.local')
    if (url.origin === 'https://echo-gallery.local' && url.pathname === '/thinking') {
      void router.push(url.pathname + url.search); return
    }
  } catch { /* 無可用列表上下文時回到首頁。 */ }
  void router.push('/thinking')
}
const edit = (mode: ThinkingEditMode, material?: ThinkingMaterial) => {
  editMode.value = mode; editingMaterial.value = material; editVisible.value = true
}
const setInfo = async (patch: { status?: ThinkingStatus; domainId?: number | null }) => {
  if (!issue.data.value || settingBusy.value) return
  const { savedId, session, isCurrent } = captureOperation()
  const expectedInfoVersion = issue.data.value.infoVersion
  settingBusy.value = true
  try {
    const saved = await thinkingApi.info(savedId, { ...patch, expectedInfoVersion })
    if (session()) markThinkingListUpdated(client)
    await refreshThinking(client, savedId, saved, session)
  }
  catch (e) { if (isCurrent()) ElMessage.error(apiErrorMessage(e, '設定未儲存，請重新載入後核對。')) }
  finally { if (isCurrent()) settingBusy.value = false }
}
const removeMaterial = async (material: ThinkingMaterial) => {
  if (!materials.data.value) return
  const { savedId, session, isCurrent } = captureOperation()
  const expectedVersion = materials.data.value.version
  try { await ElMessageBox.confirm('只移除此議題的素材連結，原始來源保留。', '移除素材', { confirmButtonText: '移除', cancelButtonText: '取消' }) }
  catch { return }
  if (!session()) return
  try {
    const saved = await thinkingApi.deleteMaterial(savedId, material.id, expectedVersion)
    if (session()) await synchronize({ materials: saved }, session, savedId)
  } catch (e) {
    if (isCurrent()) ElMessage.error(apiErrorMessage(e, '素材未移除，請重新載入後核對。'))
  }
}
const manageWorks = () => {
  if (issue.data.value) workUseTarget.value = { issueIds: [id.value], issueTitle: issue.data.value.title, domainId: issueDomainArchived.value ? undefined : issue.data.value.domain?.id }
}
const materialCommand = (action: string, material: ThinkingMaterial) => {
  if (action === 'edit') edit('material', material)
  if (action === 'remove') void removeMaterial(material)
}
const unlinkWork = async (workId: number) => {
  const { savedId, session, isCurrent } = captureOperation()
  try { await ElMessageBox.confirm('解除議題與作品的關聯，兩邊內容都會保留。', '解除作品關聯', { confirmButtonText: '解除關聯', cancelButtonText: '取消' }) }
  catch { return }
  if (!session()) return
  try {
    const collection = await workApi.sources(workId)
    if (!session()) return
    const source = collection.items.find(item => item.issueId === savedId)
    if (source?.id != null) await workApi.removeSource(workId, source.id, collection.version)
    if (!session()) return
    await client.invalidateQueries({ queryKey: ['thinking', 'works', savedId] })
    await client.invalidateQueries({ queryKey: ['work-sources', workId] })
    await client.invalidateQueries({ queryKey: ['works', 'sources', workId] })
  } catch (e) {
    if (isCurrent()) ElMessage.error(apiErrorMessage(e, '關聯未解除，請重新核對。'))
  }
}
const command = async (value: string) => {
  if (value !== 'delete' || !issue.data.value || deleting.value) return
  const { savedId, session, isCurrent } = captureOperation()
  const expectedVersion = issue.data.value.rowVersion, title = issue.data.value.title
  deleting.value = true
  try {
    try { await ElMessageBox.confirm('議題文字與素材會永久刪除；作品與展品保留，作品來源關聯會解除。', '刪除「' + title + '」', { type: 'warning', confirmButtonText: '刪除議題', cancelButtonText: '取消' }) }
    catch { return }
    if (!session()) return
    await thinkingApi.delete(savedId, expectedVersion)
    if (!session()) return
    markThinkingListUpdated(client)
    await removeThinkingIssueQueries(client, savedId, session)
    if (!session()) return
    await Promise.all([client.invalidateQueries({ queryKey: ['thinking'] }), client.invalidateQueries({ queryKey: ['works'] }), client.invalidateQueries({ queryKey: ['overview'] })])
    if (isCurrent()) goBack()
  } catch (e) { if (isCurrent()) ElMessage.error(apiErrorMessage(e, '刪除失敗，請重新載入後核對。')) }
  finally { if (isCurrent()) deleting.value = false }
}
</script>
<template>
  <DetailShell class="thinking-detail">
    <template #navigation>
      <header class="app-detail-navigation thinking-navigation">
        <el-button text :icon="ArrowLeft" @click="goBack">返回思考場</el-button>
        <div v-if="issue.data.value" class="detail-actions">
          <el-dropdown class="thinking-status-menu" trigger="click" :disabled="settingBusy" @command="setInfo({ status: $event })">
            <button type="button" class="thinking-status-trigger" :disabled="settingBusy" aria-label="變更議題狀態">
              <span class="thinking-status-dot" :class="'status-' + issue.data.value.status" aria-hidden="true" />
              {{ thinkingStatuses[issue.data.value.status] }}<ArrowDown class="thinking-disclosure-icon" aria-hidden="true" />
            </button>
            <template #dropdown><el-dropdown-menu>
              <el-dropdown-item v-for="(label, value) in thinkingStatuses" :key="value" :command="value" :disabled="value === issue.data.value.status">{{ label }}</el-dropdown-item>
            </el-dropdown-menu></template>
          </el-dropdown>
          <el-button type="primary" @click="recordVisible = true">＋紀錄</el-button>
          <el-dropdown trigger="click" @command="command">
            <el-button :icon="MoreFilled" :disabled="deleting" aria-label="更多議題操作">更多操作</el-button>
            <template #dropdown><el-dropdown-menu><el-dropdown-item command="delete" class="danger-item">永久刪除議題</el-dropdown-item></el-dropdown-menu></template>
          </el-dropdown>
        </div>
      </header>
    </template>
      <el-alert v-if="refreshError" class="thinking-refresh-error" :title="refreshError" type="warning" :closable="false">
        <el-button link type="primary" :loading="refreshing" :disabled="refreshing" @click="synchronize()">重試更新</el-button>
      </el-alert>
      <el-result v-if="!validId" icon="error" title="無效的議題網址" />
      <el-skeleton v-else-if="issue.isPending.value" :rows="8" animated class="detail-loading" />
      <el-result v-else-if="issue.isError.value" icon="error" title="無法讀取議題"><template #extra><el-button @click="issue.refetch()">重新載入</el-button></template></el-result>
      <div v-else-if="issue.data.value" class="thinking-reading">
        <main class="thinking-main">
          <article>
            <header class="thinking-reading-heading">
              <div class="thinking-identity">
                <RouterLink v-if="issue.data.value.domain" class="thinking-domain-tag" :to="domainLocation">{{ issue.data.value.domain.name }}{{ issueDomainArchived ? '（已封存）' : '' }}</RouterLink>
                <span v-else>未分類</span>
                <span>#{{ issue.data.value.id }}</span>
              </div>
              <div class="thinking-title-row">
                <h1 ref="titleElement" tabindex="-1">{{ issue.data.value.title }}</h1>
                <button type="button" class="inline-edit-button" aria-label="編輯議題標題" @click="edit('info')">編輯</button>
              </div>
            </header>
            <div class="thinking-content-panel app-panel">
              <section class="thinking-section thinking-current">
                <header>
                  <h2>目前的想法與下一步</h2>
                  <button type="button" class="inline-edit-button" aria-label="編輯目前的想法與下一步" @click="edit('thinkingNow')">{{ issue.data.value.currentFocus || issue.data.value.nextStep ? '編輯' : '補充' }}</button>
                </header>
                <div class="thinking-current-field">
                  <div class="thinking-section-title">
                    <h3>目前的想法</h3>
                    <span v-if="!issue.data.value.currentFocus" class="thinking-field-empty">尚未整理</span>
                  </div>
                  <ExpandableText v-if="issue.data.value.currentFocus" class="thinking-copy" :content="issue.data.value.currentFocus" :lines="6" />
                </div>
                <div class="thinking-current-field">
                  <div class="thinking-section-title">
                    <h3>下一步</h3>
                    <span v-if="!issue.data.value.nextStep" class="thinking-field-empty">尚未設定</span>
                  </div>
                  <ExpandableText v-if="issue.data.value.nextStep" class="thinking-copy" :content="issue.data.value.nextStep" :lines="3" />
                </div>
              </section>
              <section class="thinking-section thinking-background">
                <header>
                  <div class="thinking-section-title">
                    <h2>背景、分析與說明</h2>
                    <span v-if="!issue.data.value.description" class="thinking-field-empty">尚未補充</span>
                  </div>
                  <button type="button" class="inline-edit-button" aria-label="編輯背景、分析與說明" @click="edit('description')">{{ issue.data.value.description ? '編輯' : '補充' }}</button>
                </header>
                <ExpandableText v-if="issue.data.value.description" class="thinking-copy" :content="issue.data.value.description" :lines="7" />
              </section>
              <section class="thinking-section thinking-conclusion">
                <header>
                  <div class="thinking-section-title">
                    <h2>結論</h2>
                    <span v-if="!issue.data.value.conclusion" class="thinking-field-empty">尚未補充</span>
                  </div>
                  <button type="button" class="inline-edit-button" aria-label="編輯結論" @click="edit('conclusion')">{{ issue.data.value.conclusion ? '編輯' : '補充' }}</button>
                </header>
                <ExpandableText v-if="issue.data.value.conclusion" class="thinking-copy" :content="issue.data.value.conclusion" :lines="6" />
              </section>
            </div>
            <div class="thinking-content-panel thinking-record-panel app-panel">
              <section class="thinking-section thinking-latest-section" :class="{ 'is-empty': !issue.data.value.latestCreatedAt }">
                <header>
                  <div class="thinking-section-title">
                    <h2>最新紀錄</h2>
                    <time v-if="issue.data.value.latestCreatedAt" :datetime="issue.data.value.latestCreatedAt">{{ formatDate(issue.data.value.latestCreatedAt) }}</time>
                    <span v-else class="thinking-field-empty">尚無紀錄</span>
                  </div>
                  <button v-if="issue.data.value.latestCreatedAt" type="button" class="inline-edit-button" aria-label="編輯最新紀錄" @click="edit('latest')">編輯</button>
                  <el-button v-else class="app-card-record-action" size="small" link type="primary" @click="recordVisible = true">＋紀錄</el-button>
                </header>
                <ExpandableText v-if="issue.data.value.latestCreatedAt" class="thinking-copy" :content="issue.data.value.latestText ?? issue.data.value.latestPreview" :lines="6" />
                <small v-if="issue.data.value.latestEditedAt">編輯於 {{ formatDate(issue.data.value.latestEditedAt) }}</small>
              </section>
              <section class="thinking-section thinking-history" :class="{ 'is-collapsed': !historyOpen }">
                <header>
                  <h2>
                    <button v-if="issue.data.value.hasHistory" type="button" class="thinking-disclosure thinking-history-toggle" :aria-expanded="historyOpen" :aria-controls="'thinking-history-' + id" @click="historyOpen = !historyOpen">
                      <span class="thinking-disclosure-label"><ArrowRight class="thinking-disclosure-icon" :class="{ 'is-open': historyOpen }" aria-hidden="true" />更多內容</span>
                    </button>
                    <span v-else>更多內容</span>
                  </h2>
                  <button type="button" class="inline-edit-button" aria-label="編輯更多內容" @click="edit('history')">{{ issue.data.value.hasHistory ? '編輯' : '補充' }}</button>
                </header>
                <div v-show="historyOpen && issue.data.value.hasHistory" :id="'thinking-history-' + id">
                  <template v-if="historyOpen && issue.data.value.hasHistory">
                    <el-skeleton v-if="content.isPending.value" :rows="5" animated />
                    <el-alert v-else-if="content.isError.value" title="更多內容載入失敗" type="error" :closable="false"><el-button link @click="content.refetch()">重試</el-button></el-alert>
                    <p v-else-if="content.data.value?.historyText" class="thinking-copy">{{ content.data.value.historyText }}</p>
                    <p v-else class="thinking-empty-copy">目前沒有更多內容。</p>
                  </template>
                </div>
              </section>
            </div>
          </article>
        </main>
        <aside class="thinking-properties" aria-label="議題管理資訊">
          <SidePanel>
            <div class="side-panel-heading"><h2>議題設定</h2></div>
            <div class="thinking-setting"><span>領域</span><el-select :model-value="issue.data.value.domain?.id ?? null" clearable :value-on-clear="null" placeholder="未分類" :disabled="settingBusy" aria-label="議題領域" @change="setInfo({ domainId: $event ?? null })">
              <el-option v-if="issue.data.value.domain && !(domains.data.value ?? []).some(d => d.id === issue.data.value?.domain?.id)" :label="issue.data.value.domain.name" :value="issue.data.value.domain.id" />
              <el-option v-for="domain in domains.data.value" :key="domain.id" :label="domain.name + (domain.archived ? '（已封存）' : '')" :value="domain.id" :disabled="domain.archived && domain.id !== issue.data.value.domain?.id" />
            </el-select></div>
            <div class="counter-setting"><span>紀錄</span><span class="thinking-counter-value">{{ issue.data.value.recordCount }} 次</span><el-button size="small" link type="primary" @click="edit('counter')">調整</el-button></div>
          </SidePanel>
          <SidePanel>
            <div class="side-panel-heading"><h2>素材</h2><el-button size="small" link type="primary" @click="edit('material')">＋新增</el-button></div>
            <p v-if="materials.isPending.value">正在讀取素材…</p>
            <p v-else-if="materials.isError.value">素材載入失敗。<el-button link @click="materials.refetch()">重試</el-button></p>
            <ThinkingRelationList v-else :key="'materials-' + id" :items="materials.data.value?.items ?? []" label="素材" empty="尚未加入素材。"
              :item-key="material => material.id" :search-text="material => [material.label, material.url, material.note].join(' ')" :suspended="editVisible">
              <template #default="{ item: material }"><div class="thinking-relation-row">
                <div class="thinking-material-copy">
                  <MaterialLinkItem :material="material" />
                </div>
                <el-dropdown class="thinking-material-menu" trigger="click" @command="materialCommand($event, material)">
                  <el-button text size="small" :icon="MoreFilled" :aria-label="'素材操作：' + (material.label || material.url)" />
                  <template #dropdown><el-dropdown-menu>
                    <el-dropdown-item command="edit">編輯素材</el-dropdown-item>
                    <el-dropdown-item command="remove" class="danger-item">移除</el-dropdown-item>
                  </el-dropdown-menu></template>
                </el-dropdown>
              </div></template>
            </ThinkingRelationList>
          </SidePanel>
          <SidePanel>
            <div class="side-panel-heading"><h2>關聯作品</h2><el-button size="small" link type="primary" :disabled="works.isPending.value || works.isError.value" @click="manageWorks">用於作品</el-button></div>
            <p v-if="works.isPending.value">正在讀取作品…</p>
            <p v-else-if="works.isError.value">作品載入失敗。<el-button link @click="works.refetch()">重試</el-button></p>
            <ThinkingRelationList v-else :key="'works-' + id" :items="works.data.value ?? []" label="作品" empty="尚未關聯作品。"
              :item-key="work => work.workId" :search-text="work => work.title">
              <template #default="{ item: work }"><div class="thinking-relation-row">
                <RouterLink class="thinking-work-link" :to="'/works/' + work.workId">
                  <span>{{ work.title }}</span>
                  <small v-if="work.archived">已封存</small>
                </RouterLink>
                <el-dropdown class="thinking-work-menu" trigger="click" :disabled="work.archived" @command="unlinkWork(work.workId)">
                  <el-button text size="small" :icon="MoreFilled" :aria-label="'作品操作：' + work.title" :disabled="work.archived" />
                  <template #dropdown><el-dropdown-menu>
                    <el-dropdown-item command="unlink" class="danger-item" :disabled="work.archived">解除關聯</el-dropdown-item>
                  </el-dropdown-menu></template>
                </el-dropdown>
              </div></template>
            </ThinkingRelationList>
          </SidePanel>
          <div class="thinking-times"><span>建立於 {{ formatDate(issue.data.value.createdAt) }}</span><span>更新於 {{ formatDate(issue.data.value.updatedAt) }}</span></div>
        </aside>
      </div>
    <DetailBackToTop v-if="validId && issue.data.value && !issue.isError.value" />
    <ThinkingRecordDialog v-if="recordVisible" v-model="recordVisible" :issue-id="id" @saved="markThinkingListUpdated(client)" />
    <ThinkingEditDialog v-if="editVisible" v-model="editVisible" :mode="editMode" :issue-id="id" :material="editingMaterial" @saved="markThinkingListUpdated(client)" @saved-parts="synchronize($event)" />
  </DetailShell>
</template>
<style scoped>
.thinking-navigation { min-height: 52px; }
.detail-actions { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); }
.detail-loading { padding: var(--space-xl); }
.thinking-reading { display: grid; grid-template-columns: minmax(0, 1fr) minmax(280px, 340px); gap: var(--space-lg); align-items: start; }
.thinking-main { min-width: 0; }
.thinking-reading-heading { padding-bottom: var(--space-lg); }
h1 { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-detail-title); line-height: var(--leading-title); overflow-wrap: anywhere; }
.thinking-title-row { display: flex; justify-content: space-between; align-items: baseline; gap: var(--space-md); }
.thinking-title-row h1 { min-width: 0; }
.thinking-title-row h1:focus { outline: none; }
.thinking-identity { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); margin-bottom: var(--space-xs); color: var(--el-text-color-secondary); font-size: var(--type-meta); overflow-wrap: anywhere; }
.thinking-domain-tag { max-width: 100%; padding: var(--space-2xs) var(--space-xs); border: 1px solid var(--el-color-primary-light-7); border-radius: var(--radius-sm); color: var(--el-color-primary); background: var(--el-color-primary-light-9); line-height: var(--leading-metadata); }
.thinking-domain-tag, .thinking-domain-tag:hover, .thinking-domain-tag:focus-visible { text-decoration: none; }
.thinking-domain-tag:hover { border-color: var(--el-color-primary); }
.thinking-domain-tag:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.thinking-content-panel { padding: var(--panel-padding); }
.thinking-record-panel { margin-top: var(--space-md); }
.thinking-section + .thinking-section { margin-top: var(--space-md); padding-top: var(--space-md); border-top: 1px solid var(--el-border-color-lighter); }
.thinking-section header { display: flex; justify-content: space-between; align-items: flex-start; gap: var(--space-md); }
.thinking-section header > div { min-width: 0; }
.thinking-section-title { display: flex; flex-wrap: wrap; align-items: baseline; gap: var(--space-xs) var(--space-sm); }
.thinking-field-empty { color: var(--el-text-color-secondary); font-size: var(--type-caption); font-weight: var(--weight-regular); line-height: var(--leading-ui); }
.thinking-section h2 { min-width: 0; margin: 0; color: var(--el-text-color-primary); font-size: var(--type-section-title); line-height: var(--leading-section); }
.thinking-copy { margin: var(--space-md) 0 0; color: var(--el-text-color-primary); white-space: pre-wrap; overflow-wrap: anywhere; font-size: var(--type-body); line-height: var(--leading-body); }
.thinking-copy :deep(.expandable-content) { color: inherit; font-size: inherit; line-height: inherit; }
.thinking-empty-copy { margin: var(--space-sm) 0 0; color: var(--el-text-color-secondary); font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-current-field { margin-top: var(--space-sm); }
.thinking-current-field h3 { margin: 0; color: var(--el-text-color-regular); font-size: var(--type-ui); font-weight: var(--weight-medium); line-height: var(--leading-ui); }
.thinking-current-field .thinking-copy { margin-top: var(--space-xs); }
.thinking-section time, .thinking-section small { color: var(--el-text-color-secondary); font-size: var(--type-meta); line-height: var(--leading-metadata); }
.thinking-section small { display: block; margin-top: var(--space-sm); }
.inline-edit-button { flex: 0 0 auto; padding: 0; border: 0; background: transparent; color: var(--el-color-primary); font: inherit; font-size: var(--type-caption); line-height: var(--leading-ui); cursor: pointer; }
.inline-edit-button:hover, .inline-edit-button:focus-visible { color: var(--el-color-primary-light-3); text-decoration: underline; }
.thinking-disclosure { display: flex; align-items: center; justify-content: space-between; gap: var(--space-md); width: 100%; padding: 0; border: 0; background: transparent; color: inherit; font: inherit; text-align: left; cursor: pointer; }
.thinking-disclosure-label { display: flex; min-width: 0; align-items: center; gap: var(--space-xs); }
.thinking-disclosure-icon { width: 14px; height: 14px; flex-shrink: 0; color: var(--el-text-color-secondary); transition: transform .2s; }
.thinking-disclosure-icon.is-open { transform: rotate(90deg); }
.thinking-disclosure:hover, .thinking-disclosure:focus-visible { color: var(--el-color-primary); }
.thinking-history > header { gap: 0; }
.thinking-history > header > h2 { flex: 1; }
.thinking-history-toggle { box-sizing: border-box; padding-inline-end: var(--space-md); }
.thinking-properties { min-width: 0; }
.thinking-properties > * + * { margin-top: var(--space-md); }
.thinking-status-trigger { display: inline-flex; align-items: center; gap: var(--space-xs); min-height: 32px; padding-inline: var(--space-sm); border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); background: var(--el-fill-color-blank); color: var(--el-text-color-regular); font: inherit; font-size: var(--type-ui); cursor: pointer; }
.thinking-status-trigger:hover, .thinking-status-trigger:focus-visible { color: var(--el-color-primary); border-color: var(--el-color-primary-light-5); }
.thinking-status-trigger:disabled { opacity: .65; cursor: wait; }
.thinking-status-dot { width: 8px; height: 8px; flex-shrink: 0; border-radius: 50%; background: var(--el-color-info); }
.thinking-status-dot.status-THINKING { background: var(--el-color-primary); }
.thinking-status-dot.status-TRYING { background: var(--el-color-warning); }
.thinking-status-dot.status-CONCLUDED { background: var(--el-color-success); }
.thinking-setting, .counter-setting { display: grid; grid-template-columns: 3em minmax(0, 1fr) auto; align-items: center; gap: var(--space-sm); font-size: var(--type-ui); }
.thinking-setting > .el-select { grid-column: 2 / -1; }
.thinking-setting > span, .counter-setting > span:first-child { color: var(--el-text-color-secondary); }
.counter-setting { margin-top: var(--space-sm); }
.thinking-counter-value { color: var(--el-text-color-regular); font-variant-numeric: tabular-nums; }
.thinking-relation-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: start; gap: var(--space-xs); overflow-wrap: anywhere; }
.thinking-work-link { display: grid; gap: var(--space-2xs); min-width: 0; padding: var(--space-2xs) var(--space-xs); border-radius: var(--radius-sm); color: var(--el-text-color-primary); text-decoration: none; font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-work-link small { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.thinking-work-link:hover, .thinking-work-link:focus-visible { color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.thinking-work-link:focus-visible { outline: 2px solid var(--el-color-primary); }
.thinking-material-copy { min-width: 0; font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-material-copy :deep(.material-item > a) { color: var(--el-text-color-primary); text-decoration: none; }
.thinking-material-copy :deep(.material-item > a:hover), .thinking-material-copy :deep(.material-item > a:focus-visible) { color: var(--el-color-primary); text-decoration: underline; }
.thinking-times { display: grid; gap: var(--space-xs); font-size: var(--type-meta); color: var(--el-text-color-secondary); }
@media (max-width: 980px) {
  .thinking-reading { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 760px) {
  .thinking-detail .thinking-navigation .detail-actions { display: flex; width: 100%; }
  .detail-actions > .el-button { min-width: 0; margin: 0; }
  .thinking-navigation :deep(.detail-actions .el-button) { width: auto; }
}
@media (prefers-reduced-motion: reduce) { .thinking-disclosure-icon { transition: none; } }
</style>
