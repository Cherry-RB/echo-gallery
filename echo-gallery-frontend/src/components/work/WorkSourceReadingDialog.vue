<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import MaterialLinkItem from '../material/MaterialLinkItem.vue'
import { thinkingApi } from '../../utils/api/thinkingApi'
import type { WorkSource } from '../../types/work'
import type { ThinkingContent } from '../../types/thinking'
const props = withDefaults(defineProps<{ modelValue: boolean; source: WorkSource; closeLabel?: string }>(), { closeLabel: '關閉' })
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
const router = useRouter(), content = ref<ThinkingContent>(), loading = ref(false), failed = ref(false)
let generation = 0
onBeforeUnmount(() => { generation++ })
const load = async () => {
  const current = ++generation
  content.value = undefined; failed.value = false
  if (!props.modelValue || props.source.kind !== 'ISSUE' || props.source.issueId == null) return
  loading.value = true
  try { const value = await thinkingApi.content(props.source.issueId); if (current === generation) content.value = value }
  catch { if (current === generation) failed.value = true }
  finally { if (current === generation) loading.value = false }
}
watch(() => [props.modelValue, props.source.issueId] as const, load, { immediate: true })
const text = computed(() => content.value ? [content.value.historyText, content.value.latestText].filter(Boolean).join('\n\n') : props.source.text)
const copy = async () => {
  try { await navigator.clipboard.writeText(text.value); ElMessage.success('已複製') }
  catch { ElMessage.error('無法存取剪貼簿，請手動複製。') }
}
const openIssue = async () => {
  emit('update:modelValue', false)
  await nextTick()
  void router.push('/thinking/' + props.source.issueId)
}
</script>
<template>
  <AppDialog :model-value="modelValue" :title="source.kind === 'LINK' ? '素材連結' : '來源議題'" pattern="workspace"
    :width="source.kind === 'LINK' ? 'min(560px, calc(100vw - 32px))' : 'min(820px, calc(100vw - 32px))'"
    :scroll-body="source.kind !== 'LINK'" @update:model-value="emit('update:modelValue', $event)">
    <MaterialLinkItem v-if="source.kind === 'LINK' && source.material" :material="source.material" />
    <article v-else>
      <h2>{{ source.title }}</h2><p>{{ source.domainTitle || '未分類' }}</p>
      <el-skeleton v-if="loading" :rows="5" animated />
      <el-alert v-else-if="failed" title="議題全文載入失敗" type="error" :closable="false"><el-button @click="load">重新載入</el-button></el-alert>
      <p v-else class="issue-content">{{ text || '尚未留下內容。' }}</p>
    </article>
    <template #footer="{ requestClose }">
      <el-button @click="requestClose">{{ closeLabel }}</el-button>
      <el-button v-if="source.kind === 'ISSUE'" :disabled="loading || failed" @click="copy">複製內容</el-button>
      <el-button v-if="source.kind === 'ISSUE' && source.issueId" type="primary" plain @click="openIssue">開啟議題</el-button>
    </template>
  </AppDialog>
</template>
<style scoped>.issue-content { white-space: pre-wrap; overflow-wrap: anywhere; line-height: var(--leading-body); }</style>
