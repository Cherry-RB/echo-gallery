<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import axios from 'axios'
import { ElMessageBox } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import MaterialLinkFields from '../material/MaterialLinkFields.vue'
import FieldCounter from '../ui/FieldCounter.vue'
import type { ThinkingDomain, ThinkingIssue, ThinkingEditMode, ThinkingMaterial, ThinkingSavedParts } from '../../types/thinking'
import type { MaterialLink } from '../../types/material'
import { materialError, normalizeMaterial } from '../../types/material'
import { thinkingApi } from '../../utils/api/thinkingApi'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { refreshThinking } from '../../utils/thinkingQueries'
import { captureAuthSession } from '../../utils/authSession'
import { getTextLength } from '../../utils/textLength'
import { useDialogNavigationGuard } from '../../composables/useDialogNavigationGuard'

const props = defineProps<{
  modelValue: boolean; mode: ThinkingEditMode; issueId?: number; initialDomainId?: number | null; material?: ThinkingMaterial
}>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: [ThinkingIssue]; savedParts: [ThinkingSavedParts] }>()
const client = useQueryClient(), shell = ref<InstanceType<typeof AppDialog>>()
const form = reactive({ title: '', description: '', domainId: null as number | null, text: '', count: 0 })
const thinkingNow = reactive({ currentFocus: '', nextStep: '' })
const material = ref<MaterialLink>({ url: '', label: '', note: '' })
const domainOptions = ref<ThinkingDomain[]>([]), current = ref<ThinkingIssue>()
const loading = ref(false), ready = ref(false), busy = ref(false), uncertain = ref(false), error = ref('')
const baseline = ref(''), contentVersion = ref(0), materialsVersion = ref(0)
let requestId = '', generation = 0
const draft = computed(() => props.mode === 'thinkingNow' ? thinkingNow : [form, material.value])
const dirty = () => ready.value && baseline.value !== JSON.stringify(draft.value)
useDialogNavigationGuard(shell, () => props.modelValue, undefined, dirty)
onBeforeUnmount(() => { generation++ })
const labels: Record<ThinkingEditMode, string> = {
  create: '新增議題', info: '編輯議題標題', description: '背景、分析與說明', thinkingNow: '目前的想法與下一步',
  conclusion: '結論', history: '更多內容', latest: '最新紀錄', counter: '調整紀錄次數', material: '素材連結',
}
const title = computed(() => ['create', 'info', 'counter'].includes(props.mode) ? labels[props.mode] : '編輯' + labels[props.mode])
const dialogWidth = computed(() => {
  const widths: Partial<Record<ThinkingEditMode, number>> = { info: 520, counter: 480, material: 560, latest: 680, history: 820 }
  return `min(${widths[props.mode] ?? 620}px, calc(100vw - 32px))`
})
const compactForm = computed(() => props.mode === 'info' || props.mode === 'counter' || props.mode === 'material')
const textLimit = computed(() => props.mode === 'history' ? 2000000 : props.mode === 'latest' ? 10000 : 50000)
const draftText = () => {
  switch (props.mode) {
    case 'create': return form.title + '\n\n' + form.description
    case 'info': return form.title
    case 'thinkingNow': return '目前的想法\n' + thinkingNow.currentFocus + '\n\n下一步\n' + thinkingNow.nextStep
    case 'material': return JSON.stringify(material.value, null, 2)
    case 'counter': return String(form.count)
    default: return form.text
  }
}
const copyDraft = async () => {
  try { await navigator.clipboard.writeText(draftText()) }
  catch { error.value = '無法存取剪貼簿，請下載或手動複製草稿。' }
}
const downloadDraft = () => {
  const url = URL.createObjectURL(new Blob([draftText()], { type: 'text/plain;charset=utf-8' }))
  const link = document.createElement('a'); link.href = url; link.download = '思考場草稿.txt'; link.click(); URL.revokeObjectURL(url)
}
const reloadDraft = async () => {
  try { await ElMessageBox.confirm('重新載入會取代目前草稿，請先複製或下載需要保留的內容。', '核對最新內容', { confirmButtonText: '重新載入', cancelButtonText: '保留草稿' }) }
  catch { return }
  await initialize()
}
const initialize = async () => {
  const ticket = ++generation
  loading.value = true; ready.value = false; busy.value = false; error.value = ''; uncertain.value = false
  requestId = crypto.randomUUID()
  Object.assign(form, { title: '', description: '', domainId: props.initialDomainId ?? null, text: '', count: 0 })
  material.value = { url: '', label: '', note: '' }
  try {
    if (props.mode === 'create') {
      // 領域選項失敗仍允許建立未分類議題。
      domainOptions.value = (await thinkingApi.domains().catch(() => [])).filter(domain => !domain.archived)
    }
    if (ticket !== generation) return
    if (props.mode !== 'create' && props.issueId != null) {
      const issue = await thinkingApi.get(props.issueId)
      if (ticket !== generation) return
      current.value = issue
      Object.assign(form, { title: issue.title, description: issue.description, domainId: issue.domain?.id ?? null, count: issue.recordCount })
      if (props.mode === 'thinkingNow') {
        Object.assign(thinkingNow, { currentFocus: issue.currentFocus, nextStep: issue.nextStep })
      }
      if (props.mode === 'description' || props.mode === 'conclusion') form.text = issue[props.mode]
      if (props.mode === 'history' || props.mode === 'latest') {
        const content = await thinkingApi.content(props.issueId)
        if (ticket !== generation) return
        contentVersion.value = content.contentVersion
        form.text = props.mode === 'history' ? content.historyText : content.latestText ?? ''
      }
      if (props.mode === 'material') {
        const collection = await thinkingApi.materials(props.issueId)
        if (ticket !== generation) return
        materialsVersion.value = collection.version
        if (props.material) {
          const found = collection.items.find(item => item.id === props.material?.id)
          if (!found) throw new Error('這筆素材已不存在，請重新載入。')
          material.value = { url: found.url, label: found.label, note: found.note }
        }
      }
    }
    if (ticket === generation) { baseline.value = JSON.stringify(draft.value); ready.value = true }
  } catch (e) { if (ticket === generation) error.value = apiErrorMessage(e, '無法讀取內容，請重試。') }
  finally { if (ticket === generation) loading.value = false }
}
watch(() => [props.modelValue, props.mode, props.issueId, props.material?.id] as const, ([visible]) => {
  generation++
  if (visible) void initialize()
}, { immediate: true })
const canSave = computed(() => {
  if (!ready.value || busy.value) return false
  if (props.mode === 'create' || props.mode === 'info') {
    return !!form.title.trim() && getTextLength(form.title) <= 255 && (props.mode === 'info' || getTextLength(form.description) <= 50000)
  }
  if (props.mode === 'thinkingNow') return Object.values(thinkingNow).every(text => getTextLength(text) <= textLimit.value)
  if (props.mode === 'counter') return Number.isSafeInteger(form.count) && form.count >= 0
  if (props.mode === 'material') return !materialError(material.value)
  return getTextLength(form.text) <= textLimit.value && (props.mode !== 'latest' || !!form.text.trim())
})
const save = async () => {
  if (!canSave.value) return
  const session = captureAuthSession(), savedId = props.issueId, mode = props.mode, ticket = generation
  busy.value = true; error.value = ''
  try {
    let issue: ThinkingIssue | undefined
    let parts: ThinkingSavedParts | undefined
    if (mode === 'create') {
      issue = await thinkingApi.create({ title: form.title, description: form.description, domainId: form.domainId, requestId })
    } else if (savedId != null && current.value) {
      if (mode === 'info') issue = await thinkingApi.info(savedId, {
        title: form.title, expectedInfoVersion: current.value.infoVersion,
      })
      else if (mode === 'thinkingNow') issue = await thinkingApi.info(savedId, { ...thinkingNow, expectedInfoVersion: current.value.infoVersion })
      else if (mode === 'history' || mode === 'latest') parts = { content: await thinkingApi.editContent(savedId, mode, form.text, contentVersion.value) }
      else if (mode === 'counter') issue = await thinkingApi.counter(savedId, form.count, current.value.counterVersion)
      else if (mode === 'material') parts = { materials: await thinkingApi.saveMaterial(savedId, normalizeMaterial(material.value), materialsVersion.value, props.material?.id) }
      else issue = await thinkingApi.info(savedId, { [mode]: form.text, expectedInfoVersion: current.value.infoVersion })
    }
    if (!session() || ticket !== generation) return
    if (parts) emit('savedParts', parts)
    emit('update:modelValue', false)
    if (savedId != null && !parts) void refreshThinking(client, savedId, issue, session).catch(() => undefined)
    if (issue) emit('saved', issue)
  } catch (e) {
    if (!session() || ticket !== generation) return
    error.value = apiErrorMessage(e, '儲存失敗，草稿已保留。請先核對最新資料再決定是否重試。')
    const status = axios.isAxiosError(e) ? e.response?.status : undefined
    uncertain.value = mode === 'create' && (status == null || status >= 500)
    if (mode === 'create' && status === 404) {
      const options = await thinkingApi.domains().catch(() => [])
      if (!session() || ticket !== generation) return
      domainOptions.value = options.filter(domain => !domain.archived)
      error.value = '所選領域已不存在或無法使用，請改選其他領域或清除分類；標題與說明已保留。'
    }
  } finally { if (ticket === generation) busy.value = false }
}
</script>
<template>
  <AppDialog ref="shell" :model-value="modelValue" :title="title" :draft="draft" :draft-ready="ready" :busy="busy"
    :pattern="compactForm ? 'compact-form' : mode === 'history' ? 'large-form' : 'form'"
    :width="dialogWidth" :scroll-body="mode !== 'counter' && mode !== 'info'"
    @update:model-value="emit('update:modelValue', $event)">
    <el-skeleton v-if="loading" :rows="5" animated />
    <el-form v-else-if="ready" label-position="top" :disabled="busy || uncertain" @submit.prevent="save">
      <template v-if="mode === 'create' || mode === 'info'">
        <el-form-item label="議題標題" required><el-input v-model="form.title" autofocus /><FieldCounter :value="form.title" :limit="255" /></el-form-item>
        <el-form-item v-if="mode === 'create'" label="領域（選填）">
          <el-select v-model="form.domainId" clearable filterable :value-on-clear="null" placeholder="先不分類">
            <el-option v-for="domain in domainOptions" :key="domain.id" :label="domain.name" :value="domain.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="mode === 'create'" label="背景、分析與說明（選填）"><el-input v-model="form.description" type="textarea" :rows="4" /></el-form-item>
      </template>
      <template v-else-if="mode === 'thinkingNow'">
        <el-form-item label="目前的想法">
          <el-input v-model="thinkingNow.currentFocus" type="textarea" :rows="4" aria-label="目前的想法" />
          <FieldCounter :value="thinkingNow.currentFocus" :limit="textLimit" />
        </el-form-item>
        <el-form-item label="下一步">
          <el-input v-model="thinkingNow.nextStep" type="textarea" :rows="3" aria-label="下一步" />
          <FieldCounter :value="thinkingNow.nextStep" :limit="textLimit" />
        </el-form-item>
      </template>
      <template v-else-if="mode === 'counter'">
        <el-form-item label="紀錄次數">
          <el-input-number v-model="form.count" :min="0" :max="Number.MAX_SAFE_INTEGER" :precision="0" aria-describedby="thinking-counter-help" />
          <p id="thinking-counter-help" class="app-field-help">只調整顯示次數，既有紀錄內容會保留。</p>
        </el-form-item>
        <el-button link type="primary" @click="form.count = 0">重置為 0</el-button>
      </template>
      <MaterialLinkFields v-else-if="mode === 'material'" v-model="material" :disabled="busy" />
      <el-form-item v-else :label="labels[mode]">
        <el-input v-model="form.text" type="textarea" :rows="mode === 'history' ? 16 : 8" :aria-label="labels[mode]" />
        <FieldCounter :value="form.text" :limit="textLimit" />
      </el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false">
      <el-button v-if="!ready" link type="primary" @click="initialize">重新載入</el-button>
      <template v-else>
        <el-button link type="primary" @click="copyDraft">複製草稿</el-button>
        <el-button link type="primary" @click="downloadDraft">下載草稿</el-button>
        <el-button v-if="mode !== 'create'" link type="primary" @click="reloadDraft">重新載入最新版</el-button>
      </template>
    </el-alert>
    <template #footer="{ requestClose }">
      <el-button :disabled="busy" @click="requestClose">取消</el-button>
      <el-button type="primary" :loading="busy" :disabled="!canSave" @click="save">{{ mode === 'create' ? (uncertain ? '重試原建立請求' : '建立議題') : '儲存修改' }}</el-button>
    </template>
  </AppDialog>
</template>
