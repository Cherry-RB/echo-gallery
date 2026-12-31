<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import axios from 'axios'
import AppDialog from '../AppDialog.vue'
import FieldCounter from '../ui/FieldCounter.vue'
import { thinkingApi } from '../../utils/api/thinkingApi'
import { refreshThinking } from '../../utils/thinkingQueries'
import { captureAuthSession } from '../../utils/authSession'
import { apiErrorMessage } from '../../utils/api/errorMessage'
import { getTextLength } from '../../utils/textLength'
import { useDialogNavigationGuard } from '../../composables/useDialogNavigationGuard'
import type { ThinkingIssue } from '../../types/thinking'

const props = defineProps<{ modelValue: boolean; issueId: number }>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: [ThinkingIssue] }>()
const client = useQueryClient()
const shell = ref<InstanceType<typeof AppDialog>>()
const text = ref(''), issue = ref<ThinkingIssue>(), error = ref('')
const loading = ref(false), busy = ref(false), uncertain = ref(false), review = ref(false)
let generation = 0
let attempt: { text: string; requestId: string; expectedContentVersion: number } | undefined
useDialogNavigationGuard(shell, () => props.modelValue, undefined, () => !!text.value || busy.value)
onBeforeUnmount(() => { generation++ })
const load = async () => {
  const current = ++generation
  loading.value = true; error.value = ''
  try {
    const loaded = await thinkingApi.get(props.issueId)
    if (current === generation) { issue.value = loaded; review.value = false }
  } catch (e) { if (current === generation) error.value = apiErrorMessage(e, '無法讀取議題，請重試。') }
  finally { if (current === generation) loading.value = false }
}
watch(() => [props.modelValue, props.issueId] as const, ([visible]) => {
  generation++
  if (!visible) return
  text.value = ''; issue.value = undefined; attempt = undefined; busy.value = false; uncertain.value = false; review.value = false
  void load()
}, { immediate: true })
const canSave = computed(() => !!issue.value && !!text.value.trim() && getTextLength(text.value) <= 10000 && !loading.value && !review.value)
const save = async () => {
  if (!canSave.value || busy.value || !issue.value) return
  attempt ??= { text: text.value, requestId: crypto.randomUUID(), expectedContentVersion: issue.value.contentVersion }
  const session = captureAuthSession(), savedId = props.issueId, ticket = generation
  busy.value = true; error.value = ''
  try {
    const result = await thinkingApi.append(savedId, attempt)
    if (!session() || ticket !== generation) return
    attempt = undefined; uncertain.value = false
    emit('update:modelValue', false)
    void refreshThinking(client, savedId, result.issue, session).catch(() => undefined)
    emit('saved', result.issue)
  } catch (e) {
    if (!session() || ticket !== generation) return
    const status = axios.isAxiosError(e) ? e.response?.status : undefined
    if (status && [400, 409, 422].includes(status)) {
      attempt = undefined; uncertain.value = false; review.value = status === 409
    } else uncertain.value = true
    error.value = apiErrorMessage(e, '儲存結果尚未確認，請重試原請求；文字已保留。')
  } finally { if (ticket === generation) busy.value = false }
}
</script>
<template>
  <AppDialog ref="shell" :model-value="modelValue" title="新增紀錄" pattern="form" scroll-body :draft="text" :busy="busy"
    width="min(680px, calc(100vw - 32px))" @update:model-value="emit('update:modelValue', $event)">
    <el-skeleton v-if="loading" :rows="3" animated />
    <template v-else>
      <p v-if="issue" class="issue-context">{{ issue.title }}</p>
      <el-input v-model="text" type="textarea" :rows="7" :disabled="busy || uncertain" aria-label="本次紀錄"
        placeholder="記下這次的想法、線索或嘗試…" />
      <FieldCounter :value="text" :limit="10000" />
      <p class="app-field-help">儲存時自動記下日期與時間。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false">
        <el-button v-if="!issue || review" link type="primary" @click="load">重新核對議題</el-button>
      </el-alert>
      <p v-if="issue?.latestPreview" class="latest-context">上次紀錄：{{ issue.latestPreview }}</p>
    </template>
    <template #footer="{ requestClose }">
      <el-button :disabled="busy" @click="requestClose">取消</el-button>
      <el-button type="primary" :loading="busy" :disabled="!canSave" @click="save">{{ uncertain ? '重試原儲存' : '儲存紀錄' }}</el-button>
    </template>
  </AppDialog>
</template>
<style scoped>
.issue-context { margin: 0 0 var(--space-md); font-weight: var(--weight-semibold); overflow-wrap: anywhere; }
.latest-context { white-space: pre-wrap; overflow-wrap: anywhere; color: var(--el-text-color-secondary); }
</style>
