<script setup lang="ts">
import { computed } from 'vue'
import { MoreFilled } from '@element-plus/icons-vue'
import RecordCount from '../ui/RecordCount.vue'
import { thinkingStatuses, type ThinkingIssue, type ThinkingStatus } from '../../types/thinking'
import { formatDate } from '../../utils/formatDate'

const props = defineProps<{ issue: ThinkingIssue }>()
const currentSummary = computed(() => props.issue.currentFocus || props.issue.description)
const emit = defineEmits<{
  open: [id: number]; record: [id: number]; edit: [id: number]
  status: [issue: ThinkingIssue, value: ThinkingStatus]; delete: [issue: ThinkingIssue]
}>()
const open = (event: MouseEvent) => {
  if (event.target instanceof Element && event.target.closest('button, a, input, [role="button"], .el-dropdown')) return
  emit('open', props.issue.id)
}
const command = (value: string) => {
  if (value === 'edit') emit('edit', props.issue.id)
  else if (value === 'delete') emit('delete', props.issue)
  else emit('status', props.issue, value as ThinkingStatus)
}
</script>

<template>
  <article class="thinking-card app-collection-card" role="link" tabindex="0" :aria-label="'查看議題：' + issue.title"
    @click="open" @keydown.enter.self="emit('open', issue.id)" @keydown.space.self.prevent="emit('open', issue.id)">
    <header>
      <h2>{{ issue.title }}</h2>
    </header>
    <section v-if="currentSummary" class="thinking-excerpt thinking-focus">
      <h3>目前想到這裡</h3>
      <p>{{ currentSummary }}</p>
    </section>
    <section v-if="issue.nextStep" class="thinking-excerpt">
      <h3>下一步</h3><p>{{ issue.nextStep }}</p>
    </section>
    <section v-if="issue.latestCreatedAt" class="thinking-excerpt thinking-latest">
      <h3>最新紀錄 <time :datetime="issue.latestCreatedAt">{{ formatDate(issue.latestCreatedAt, 'MM/DD') }}</time></h3>
      <p>{{ issue.latestPreview }}</p>
    </section>
    <footer>
      <p class="thinking-meta"><span>{{ issue.domain?.name ?? '未分類' }}</span><span aria-hidden="true">·</span><span>{{ thinkingStatuses[issue.status] }}</span></p>
      <div class="record-actions">
        <el-button class="app-card-record-action" size="small" link type="primary" @click.stop="emit('record', issue.id)">＋紀錄</el-button>
        <RecordCount v-if="issue.recordCount > 0" class="thinking-record-count" :count="issue.recordCount" :aria-label="'紀錄 ' + issue.recordCount + ' 次'" />
      <el-dropdown trigger="click" @command="command">
        <el-button text circle :icon="MoreFilled" :aria-label="issue.title + ' 的更多操作'" @click.stop />
        <template #dropdown><el-dropdown-menu>
          <el-dropdown-item command="edit">編輯議題標題</el-dropdown-item>
          <el-dropdown-item v-for="(label, value) in thinkingStatuses" :key="value" :command="value" :disabled="value === issue.status">設為{{ label }}</el-dropdown-item>
          <el-dropdown-item command="delete" divided class="danger-item">刪除議題</el-dropdown-item>
        </el-dropdown-menu></template>
      </el-dropdown>
      </div>
    </footer>
  </article>
</template>

<style scoped>
.thinking-card {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: var(--space-sm);
  padding: var(--space-md);
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--panel-radius);
  background: var(--el-bg-color);
  cursor: pointer;
}
h2 {
  display: -webkit-box;
  overflow: hidden;
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: var(--type-card-title);
  line-height: var(--leading-card-title);
  overflow-wrap: anywhere;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.thinking-meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
  margin-top: var(--space-2xs);
  color: var(--el-text-color-secondary);
  font-size: var(--type-meta);
  overflow-wrap: anywhere;
}
.thinking-excerpt h3 {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm);
  margin: 0 0 var(--space-2xs);
  color: var(--el-text-color-secondary);
  font-size: var(--type-meta);
  font-weight: var(--weight-medium);
  line-height: var(--leading-metadata);
}
.thinking-excerpt time { font-weight: var(--weight-regular); }
.thinking-excerpt p {
  display: -webkit-box;
  overflow: hidden;
  margin: 0;
  color: var(--el-text-color-regular);
  font-size: var(--type-body);
  line-height: var(--leading-body);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
}
.thinking-latest { padding: var(--space-sm); border-radius: var(--radius-sm); background: var(--surface-summary); }
.thinking-latest p { font-size: var(--type-ui); line-height: var(--leading-ui); }
.thinking-card:hover h2, .thinking-card:focus-visible h2 { color: var(--el-color-primary); }
footer { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); margin-top: auto; }
.record-actions { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-xs); margin-inline-start: auto; }
</style>
