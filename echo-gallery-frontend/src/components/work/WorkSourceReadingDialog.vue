<script setup lang="ts">
import { ElMessage } from 'element-plus'
import HistoryTimeline from '../ui/HistoryTimeline.vue'
import HistoryEvent from '../ui/HistoryEvent.vue'
import HistoryFields from '../ui/HistoryFields.vue'
import AppDialog from '../AppDialog.vue'
import ExpandableText from '../ExpandableText.vue'
import MaterialLinkItem from '../material/MaterialLinkItem.vue'
import type { WorkSource } from '../../types/work'
const props = withDefaults(defineProps<{ modelValue: boolean; source: WorkSource; closeLabel?: string }>(), { closeLabel: '關閉' })
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
const copy = async () => {
  try { await navigator.clipboard.writeText(props.source.text); ElMessage.success('已複製') }
  catch { ElMessage.error('無法存取剪貼簿，請手動複製。') }
}
</script>

<template>
  <AppDialog :model-value="modelValue" :title="source.kind === 'LINK' ? '素材連結' : '探索紀錄'" pattern="workspace" width="min(820px, calc(100vw - 32px))" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <MaterialLinkItem v-if="source.kind === 'LINK' && source.material" :material="source.material" />
    <article v-else-if="source.kind === 'RECORD'">
      <h2>{{ source.title }}</h2>
      <p>{{ source.experimentTitle }}{{ source.archived ? ' · 已封存' : '' }}</p>
      <HistoryTimeline v-if="source.tryText || source.discovery"><HistoryEvent :date="source.title" :show-timeline="false"><HistoryFields left-label="行動" right-label="發現"><template #left><p>{{ source.tryText || '這筆紀錄沒有填寫行動。' }}</p></template><template #right><p>{{ source.discovery || '這筆紀錄沒有填寫發現。' }}</p></template></HistoryFields></HistoryEvent></HistoryTimeline>
      <ExpandableText v-else :content="source.text || ''" :lines="20" />
    </article>
    <template #footer="{ requestClose }">
      <el-button @click="requestClose">{{ closeLabel }}</el-button>
      <el-button v-if="source.kind === 'RECORD'" @click="copy">複製內容</el-button>
      <router-link v-if="source.kind === 'RECORD' && source.experimentId" :to="{ path: '/experiments/' + source.experimentId, query: { history: '1' } }"><el-button type="primary" plain @click="requestClose">查看探索紀錄</el-button></router-link>
    </template>
  </AppDialog>
</template>
