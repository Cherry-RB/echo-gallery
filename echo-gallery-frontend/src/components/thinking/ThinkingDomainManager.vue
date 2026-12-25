<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessageBox } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import { thinkingApi } from '../../utils/api/thinkingApi'
import type { ThinkingDomain } from '../../types/thinking'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { useDialogNavigationGuard } from '../../composables/useDialogNavigationGuard'
import { getTextLength } from '../../utils/textLength'
import { captureAuthSession } from '../../utils/authSession'

const props = defineProps<{ modelValue: boolean; initialDomain?: ThinkingDomain }>()
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
const shell = ref<InstanceType<typeof AppDialog>>(), client = useQueryClient()
const mode = ref<'list' | 'form'>('list'), editing = ref<ThinkingDomain>()
const form = reactive({ name: '', description: '', desiredChange: '' })
const baseline = ref(''), busy = ref(false), error = ref('')
let active = true, generation = 0
onBeforeUnmount(() => { active = false })
const captureOperation = () => {
  const ticket = generation, session = captureAuthSession()
  return { session, isCurrent: () => active && ticket === generation && props.modelValue && session() }
}
const domains = useQuery({ queryKey: ['thinking', 'domains'], queryFn: thinkingApi.domains, enabled: computed(() => props.modelValue) })
const dirty = () => mode.value === 'form' && baseline.value !== JSON.stringify(form)
useDialogNavigationGuard(shell, () => props.modelValue, undefined, dirty)
const edit = (domain?: ThinkingDomain) => {
  if (busy.value) return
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
  if (busy.value) return
  const { session, isCurrent } = captureOperation()
  const savedId = domain.id, expectedVersion = domain.version
  busy.value = true; error.value = ''
  try {
    try { await ElMessageBox.confirm('刪除「' + domain.name + '」後，議題與作品會保留並改為未分類。', '刪除領域', { type: 'warning', confirmButtonText: '刪除領域', cancelButtonText: '取消' }) }
    catch { return }
    if (!session()) return
    await thinkingApi.deleteDomain(savedId, expectedVersion)
    if (session()) void refresh().catch(() => undefined)
  } catch (e) { if (isCurrent()) error.value = apiErrorMessage(e, '刪除失敗，請重新載入後核對。') }
  finally { if (isCurrent()) busy.value = false }
}
</script>
<template>
  <AppDialog ref="shell" :model-value="modelValue" :title="mode === 'list' ? '管理領域' : editing ? '編輯領域' : '新增領域'"
    :draft="mode === 'form' ? form : undefined" :draft-ready="mode === 'form'" :draft-baseline="baseline" :busy="busy"
    :pattern="mode === 'list' ? 'compact-form' : 'form'"
    :width="mode === 'list' ? 'min(560px, calc(100vw - 32px))' : 'min(620px, calc(100vw - 32px))'"
    scroll-body @update:model-value="emit('update:modelValue', $event)">
    <template v-if="mode === 'list'">
      <el-button type="primary" @click="edit()">＋新增領域</el-button>
      <el-skeleton v-if="domains.isPending.value" :rows="3" animated />
      <el-alert v-else-if="domains.isError.value" title="領域載入失敗" type="error" :closable="false"><el-button link @click="domains.refetch()">重新載入</el-button></el-alert>
      <div v-else class="domain-list">
        <div v-for="domain in domains.data.value" :key="domain.id" class="domain-row">
          <button class="domain-name" @click="edit(domain)">{{ domain.name }}</button>
          <el-button link type="danger" :disabled="busy" @click="remove(domain)">刪除</el-button>
        </div>
        <p v-if="!domains.data.value?.length" class="app-field-help">還沒有領域，也可以直接建立未分類議題。</p>
      </div>
    </template>
    <el-form v-else label-position="top" :disabled="busy" @submit.prevent="save">
      <el-form-item label="領域名稱" required><el-input v-model="form.name" /></el-form-item>
      <el-form-item label="領域脈絡"><el-input v-model="form.description" type="textarea" :autosize="{ minRows: 4, maxRows: 12 }" /></el-form-item>
      <el-form-item label="期待的改變"><el-input v-model="form.desiredChange" type="textarea" :autosize="{ minRows: 3, maxRows: 10 }" /></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer="{ requestClose }">
      <el-button :disabled="busy" @click="mode === 'list' || initialDomain ? requestClose() : back()">
        {{ mode === 'list' ? '關閉' : initialDomain ? '取消' : '返回清單' }}
      </el-button>
      <el-button v-if="mode === 'form'" type="primary" :loading="busy" :disabled="!form.name.trim() || getTextLength(form.name) > 255" @click="save">儲存領域</el-button>
    </template>
  </AppDialog>
</template>
<style scoped>
.domain-list { display: grid; gap: var(--space-sm); margin-top: var(--space-md); }
.domain-row { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); padding-block: var(--space-sm); border-bottom: 1px solid var(--el-border-color-lighter); }
.domain-name { border: 0; background: none; color: var(--el-text-color-primary); padding: 0; font: inherit; text-align: left; cursor: pointer; overflow-wrap: anywhere; }
.domain-name:hover { color: var(--el-color-primary); }
</style>
