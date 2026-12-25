<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { MoreFilled } from '@element-plus/icons-vue'
import AppDialog from '../AppDialog.vue'
import SortableList from '../ui/SortableList.vue'
import { useCollectionOrder } from '../../utils/composables/useCollectionOrder'
import { thinkingApi } from '../../utils/api/thinkingApi'
import type { ThinkingDomain } from '../../types/thinking'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { useDialogNavigationGuard } from '../../composables/useDialogNavigationGuard'
import { getTextLength } from '../../utils/textLength'
import { captureAuthSession } from '../../utils/authSession'

const props = defineProps<{ modelValue: boolean; initialDomain?: ThinkingDomain; initialArchived?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
const shell = ref<InstanceType<typeof AppDialog>>(), client = useQueryClient()
const route = useRoute(), router = useRouter()
const mode = ref<'list' | 'form'>('list'), editing = ref<ThinkingDomain>()
const form = reactive({ name: '', description: '', desiredChange: '' })
const baseline = ref(''), busy = ref(false), error = ref('')
let active = true, generation = 0, clearingDeletedDomain = false
onBeforeUnmount(() => { active = false })
const captureOperation = () => {
  const ticket = generation, session = captureAuthSession()
  return { session, isCurrent: () => active && ticket === generation && props.modelValue && session() }
}
const domains = useQuery({ queryKey: ['thinking', 'domains'], queryFn: thinkingApi.domains, enabled: computed(() => props.modelValue) })
const archivedScope = ref(false)
const { ordered, reordering, reorder, move } = useCollectionOrder(
  () => domains.data.value,
  items => thinkingApi.orderDomains(items.map(item => ({ id: item.id, expectedVersion: item.version }))),
  () => refresh(),
)
const visibleDomains = computed(() => ordered.value.filter(domain => Boolean(domain.archived) === archivedScope.value))
const dirty = () => mode.value === 'form' && baseline.value !== JSON.stringify(form)
useDialogNavigationGuard(shell, () => props.modelValue && !clearingDeletedDomain, undefined, dirty)
const edit = (domain?: ThinkingDomain) => {
  if (busy.value || reordering.value) return
  generation++
  editing.value = domain
  Object.assign(form, domain
    ? { name: domain.name, description: domain.description, desiredChange: domain.desiredChange }
    : { name: '', description: '', desiredChange: '' })
  baseline.value = JSON.stringify(form); mode.value = 'form'; error.value = ''
}
watch(() => props.modelValue, visible => {
  generation++
  if (!visible) return
  mode.value = 'list'
  archivedScope.value = props.initialArchived ?? props.initialDomain?.archived ?? false
  error.value = ''
  busy.value = false
  if (props.initialDomain) edit(props.initialDomain)
}, { immediate: true })
const back = async () => {
  if (busy.value) return
  const { isCurrent } = captureOperation()
  if (dirty()) {
    try { await ElMessageBox.confirm('領域內容尚未儲存，確定放棄變更嗎？', '放棄變更', { confirmButtonText: '放棄變更', cancelButtonText: '繼續編輯' }) }
    catch { return }
  }
  if (isCurrent()) { generation++; mode.value = 'list'; error.value = '' }
}
const refresh = () => Promise.all([
  client.invalidateQueries({ queryKey: ['thinking'] }),
  client.invalidateQueries({ queryKey: ['work-domains'] }),
  client.invalidateQueries({ queryKey: ['works'] }),
  client.invalidateQueries({ queryKey: ['overview'] }),
])
const synchronizeScope = async (domainId: number, archived: boolean) => {
  if (route.path !== '/thinking') return
  if (String(route.query.domain) !== String(domainId) &&
      !(route.query.domain === 'archived' && String(route.query.archivedDomain) === String(domainId))) return
  clearingDeletedDomain = true
  try {
    await router.replace({ query: { ...route.query, domain: archived ? 'archived' : String(domainId),
      archivedDomain: archived ? String(domainId) : undefined, page: undefined } })
  } finally { clearingDeletedDomain = false }
}
const archive = async (domain: ThinkingDomain) => {
  if (busy.value || reordering.value) return
  const { session, isCurrent } = captureOperation()
  const savedId = domain.id, archived = !domain.archived, expectedVersion = domain.version
  const action = archived ? '封存領域' : '恢復使用'
  busy.value = true; error.value = ''
  try {
    try {
      await ElMessageBox.confirm(archived
        ? '封存「' + domain.name + '」後，其議題會移至「已封存」，不再顯示於「全部議題」。內容與關聯都會保留，可隨時恢復使用。'
        : '恢復「' + domain.name + '」後，領域會重新出現在領域列，其議題也會回到「全部議題」。',
      action, { confirmButtonText: action, cancelButtonText: '取消' })
    } catch { return }
    if (!isCurrent()) return
    const saved = await thinkingApi.archiveDomain(savedId, archived, expectedVersion)
    if (!session()) return
    client.setQueryData<ThinkingDomain[]>(['thinking', 'domains'], previous => previous?.map(item => item.id === saved.id ? saved : item))
    await synchronizeScope(saved.id, saved.archived)
    if (session()) await refresh()
  } catch (e) { if (isCurrent()) error.value = apiErrorMessage(e, '領域狀態未儲存，請重新載入後核對。') }
  finally { if (isCurrent()) busy.value = false }
}
const domainCommand = (command: string, domain: ThinkingDomain, index: number) => {
  if (busy.value || reordering.value) return
  if (command === 'up') void move(index, -1, visibleDomains.value)
  if (command === 'down') void move(index, 1, visibleDomains.value)
  if (command === 'archive') void archive(domain)
  if (command === 'delete') void remove(domain)
}
const save = async () => {
  if (busy.value || !form.name.trim() || getTextLength(form.name) > 255) return
  const { session, isCurrent } = captureOperation()
  busy.value = true; error.value = ''
  try {
    await thinkingApi.saveDomain({
      ...form, themeColor: editing.value?.themeColor ?? 'LEAF', expectedVersion: editing.value?.version,
    }, editing.value?.id)
    if (!session()) return
    if (isCurrent()) {
      busy.value = false
      if (props.initialDomain) emit('update:modelValue', false)
      else mode.value = 'list'
    }
    void refresh().catch(() => undefined)
  } catch (e) { if (isCurrent()) error.value = apiErrorMessage(e, '儲存失敗，草稿已保留。') }
  finally { if (isCurrent()) busy.value = false }
}
const remove = async (domain: ThinkingDomain) => {
  if (busy.value || reordering.value) return
  const { session, isCurrent } = captureOperation()
  const savedId = domain.id, expectedVersion = domain.version
  busy.value = true; error.value = ''
  try {
    try { await ElMessageBox.confirm('刪除「' + domain.name + '」後，議題與作品會保留並改為未分類。', '刪除領域', { type: 'warning', confirmButtonText: '刪除領域', cancelButtonText: '取消' }) }
    catch { return }
    if (!session()) return
    await thinkingApi.deleteDomain(savedId, expectedVersion)
    if (!session()) return
    // 已刪除的領域不再作為列表篩選條件，保留其他搜尋條件。
    if (route.path === '/thinking' && String(route.query.domain) === String(savedId)) {
      // 這是刪除成功後同步篩選條件，不應被彈窗的離頁保護攔住或關閉彈窗。
      clearingDeletedDomain = true
      try { await router.replace({ query: { ...route.query, domain: undefined, page: undefined } }) }
      finally { clearingDeletedDomain = false }
    } else if (route.path === '/thinking' && route.query.domain === 'archived' && String(route.query.archivedDomain) === String(savedId)) {
      clearingDeletedDomain = true
      try { await router.replace({ query: { ...route.query, archivedDomain: undefined, page: undefined } }) }
      finally { clearingDeletedDomain = false }
    }
    if (session()) void refresh().catch(() => undefined)
  } catch (e) { if (isCurrent()) error.value = apiErrorMessage(e, '刪除失敗，請重新載入後核對。') }
  finally { if (isCurrent()) busy.value = false }
}
</script>
<template>
  <AppDialog ref="shell" :model-value="modelValue" :title="mode === 'list' ? '管理領域' : editing ? '編輯領域' : '新增領域'"
    :draft="mode === 'form' ? form : undefined" :draft-ready="mode === 'form'" :draft-baseline="baseline" :busy="busy || reordering"
    :pattern="mode === 'list' ? 'compact-form' : 'form'"
    :width="mode === 'list' ? 'min(560px, calc(100vw - 32px))' : 'min(620px, calc(100vw - 32px))'"
    scroll-body @update:model-value="emit('update:modelValue', $event)">
    <template v-if="mode === 'list'">
      <div class="domain-directory-toolbar">
        <el-radio-group v-model="archivedScope" :disabled="busy || reordering" aria-label="領域管理範圍"><el-radio-button :value="false">使用中</el-radio-button><el-radio-button :value="true">已封存</el-radio-button></el-radio-group>
        <el-button type="primary" :disabled="busy || reordering" @click="edit()">＋新增領域</el-button>
      </div>
      <el-skeleton v-if="domains.isPending.value" :rows="3" animated />
      <el-alert v-else-if="domains.isError.value" title="領域載入失敗" type="error" :closable="false"><el-button link @click="domains.refetch()">重新載入</el-button></el-alert>
      <div v-else class="domain-list">
        <SortableList :items="visibleDomains" :disabled="busy || reordering" label="領域排序" :item-label="domain => domain.name" @reorder="reorder">
          <template #default="{ item: domain, index }">
            <div class="domain-row">
              <button class="domain-name" :disabled="busy || reordering" @click="edit(domain)">{{ domain.name }}</button>
              <el-button link :disabled="busy || reordering" @click="archive(domain)">{{ domain.archived ? '恢復使用' : '封存' }}</el-button>
              <el-dropdown trigger="click" @command="domainCommand($event, domain, index)">
                <el-button text circle :icon="MoreFilled" :disabled="busy || reordering" :aria-label="domain.name + '的更多操作'" />
                <template #dropdown><el-dropdown-menu>
                  <el-dropdown-item command="up" :disabled="index === 0 || busy || reordering">上移</el-dropdown-item>
                  <el-dropdown-item command="down" :disabled="index === visibleDomains.length - 1 || busy || reordering">下移</el-dropdown-item>
                  <el-dropdown-item command="delete" divided class="danger-item">刪除領域</el-dropdown-item>
                </el-dropdown-menu></template>
              </el-dropdown>
            </div>
          </template>
        </SortableList>
        <p v-if="!visibleDomains.length" class="app-field-help">{{ archivedScope ? '目前沒有已封存領域。' : '還沒有使用中的領域，也可以直接建立未分類議題。' }}</p>
      </div>
    </template>
    <el-form v-else label-position="top" :disabled="busy" @submit.prevent="save">
      <el-form-item label="領域名稱" required><el-input v-model="form.name" /></el-form-item>
      <el-form-item label="領域脈絡"><el-input v-model="form.description" type="textarea" :autosize="{ minRows: 4, maxRows: 12 }" /></el-form-item>
      <el-form-item label="期待的改變"><el-input v-model="form.desiredChange" type="textarea" :autosize="{ minRows: 3, maxRows: 10 }" /></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer="{ requestClose }">
      <el-button :disabled="busy || reordering" @click="mode === 'list' || initialDomain ? requestClose() : back()">
        {{ mode === 'list' ? '關閉' : initialDomain ? '取消' : '返回清單' }}
      </el-button>
      <el-button v-if="mode === 'form'" type="primary" :loading="busy" :disabled="!form.name.trim() || getTextLength(form.name) > 255" @click="save">儲存領域</el-button>
    </template>
  </AppDialog>
</template>
<style scoped>
.domain-list { display: grid; gap: var(--space-sm); margin-top: var(--space-md); }
.domain-directory-toolbar { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: var(--space-sm); }
.domain-row { display: flex; align-items: center; gap: var(--space-sm); padding-block: var(--space-sm); }
.domain-name { flex: 1; min-width: 0; border: 0; background: none; color: var(--el-text-color-primary); padding: 0; font: inherit; text-align: left; cursor: pointer; overflow-wrap: anywhere; }
.domain-name:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.domain-name:hover { color: var(--el-color-primary); }
</style>
