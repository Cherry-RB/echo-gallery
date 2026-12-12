<script setup lang="ts">
import { computed, ref } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { MoreFilled } from '@element-plus/icons-vue'
import RecordHistoryTrigger from '../ui/RecordHistoryTrigger.vue'
import ExpandableText from '../ExpandableText.vue'
import PinStateIcon from './PinStateIcon.vue'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentTaskApi } from '../../utils/api/experimentTaskApi'
import type { ExperimentTemplateDto } from '../../types/experiment'

const props = defineProps<{ item: ExperimentTemplateDto; embedded?: boolean }>()
const emit = defineEmits<{ edit: []; record: []; open: []; records: []; pin: []; archive: []; remove: [] }>()
const presetOpen = ref(false)
const topics = useQuery({ queryKey: computed(() => ['experiment-topics', props.item.experimentId]), queryFn: () => experimentApi.getTopics(props.item.experimentId), enabled: computed(() => props.item.preset.topicIds.length > 0) })
const tasks = useQuery({ queryKey: computed(() => ['experiment-tasks', props.item.experimentId, 'template-options']), enabled: computed(() => props.item.preset.linkedTaskCardId != null), queryFn: async () => {
  const first = await experimentTaskApi.listByExperiment(props.item.experimentId, { status: 'ALL', page: 0, size: 50 })
  const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, i) => experimentTaskApi.listByExperiment(props.item.experimentId, { status: 'ALL', page: i + 1, size: 50 })))
  return [...first.content, ...rest.flatMap(page => page.content)]
} })
const taskName = computed(() => tasks.isError.value ? '無法載入研究問題' : tasks.isPending.value ? '載入中…' : tasks.data.value?.find(t => t.id === props.item.preset.linkedTaskCardId)?.title ?? '研究問題已失效')
const topicNames = computed(() => topics.isError.value ? ['無法載入探索主題'] : topics.isPending.value ? ['載入中…'] : props.item.preset.topicIds.map(id => topics.data.value?.find(t => t.id === id)?.name ?? '探索主題已失效'))
const extraCount = computed(() => [props.item.preset.linkedTaskCardId != null, props.item.preset.topicIds.length > 0, !!props.item.preset.title?.trim(), !!props.item.preset.content?.trim(), props.item.preset.methodCandidate || props.item.preset.understandingNode, props.item.preset.highlight !== 'GENERAL', props.item.preset.references.length > 0].filter(Boolean).length)
const highlight = computed(() => ({ GENERAL: '', GAIN: '有所收穫', CHALLENGE_OVERCOME: '克服困難', PEAK_EXPERIENCE: '高峰體驗' })[props.item.preset.highlight])
const open = (event: MouseEvent) => { if (event.target instanceof Element && !event.target.closest('button, a, summary, input, select, textarea')) emit('open') }
const command = (value: string) => {
  if (value === 'edit') emit('edit')
  else if (value === 'archive') emit('archive')
  else if (value === 'remove') emit('remove')
}
</script>
<template>
  <article class="app-collection-card template-card" tabindex="0" role="link" :aria-label="`查看試法探索紀錄：${item.method}`" @click="open" @keydown.enter.self="emit('open')" @keydown.space.self.prevent="emit('open')">
    <header class="template-top"><RouterLink v-if="!embedded" class="template-domain" :to="`/experiments/${item.experimentId}`" :title="`${item.experimentTitle}${item.experimentArchived ? '（已封存）' : ''}`" @click.stop>{{ item.experimentTitle }}<span v-if="item.experimentArchived">（已封存）</span></RouterLink><span class="template-controls">
      <el-tooltip :content="item.pinned ? '取消釘選' : '釘選'" placement="top"><el-button text circle class="pin-control" :class="{ 'is-pinned': item.pinned }" :aria-label="item.pinned ? '取消釘選試法模板' : '釘選試法模板'" :aria-pressed="item.pinned" @click.stop="emit('pin')"><el-icon><PinStateIcon :pinned="item.pinned" /></el-icon></el-button></el-tooltip>
      <el-dropdown trigger="click" @command="command"><el-button text circle :icon="MoreFilled" :aria-label="`${item.method} 的更多操作`" @click.stop /><template #dropdown><el-dropdown-menu><el-dropdown-item command="edit">編輯試法模板</el-dropdown-item><el-dropdown-item command="archive">{{ item.archived ? '恢復使用' : '封存試法模板' }}</el-dropdown-item><el-dropdown-item v-if="item.recordCount === 0" divided command="remove" class="danger-item">永久刪除</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
    </span></header>
    <div class="template-method"><ExpandableText :content="item.method" :lines="4" /></div>
    <div class="template-preset" @click.stop @keydown.stop>
      <div v-if="presetOpen" class="preset-content"><p v-if="item.preset.linkedTaskCardId">問題｜{{ taskName }}</p><p v-if="item.preset.topicIds.length">主題｜{{ topicNames.slice(0, 2).join('、') }}<template v-if="topicNames.length > 2">，還有 {{ topicNames.length - 2 }} 個</template></p><p v-if="item.preset.title">標題｜{{ item.preset.title }}</p><p v-if="item.preset.content">內容｜{{ item.preset.content }}</p><p v-if="item.preset.methodCandidate || item.preset.understandingNode">標記｜{{ [item.preset.methodCandidate ? '方法備選' : '', item.preset.understandingNode ? '理解節點' : ''].filter(Boolean).join('、') }}</p><p v-if="highlight">亮點｜{{ highlight }}</p><p v-if="item.preset.references.length">參考資料｜{{ item.preset.references.length }} 項</p></div>
      <div class="template-bottom">
        <button v-if="extraCount" type="button" class="preset-toggle" :aria-expanded="presetOpen" @click="presetOpen = !presetOpen">{{ presetOpen ? '收起預設' : `查看 ${extraCount} 項紀錄預設` }}</button>
        <footer class="template-actions"><el-button v-if="!item.archived" class="app-card-record-action" link type="primary" size="small" @click.stop="emit('record')">＋紀錄</el-button><RecordHistoryTrigger count-only label="試法紀錄" :count="item.recordCount" @click.stop="emit('records')" /></footer>
      </div>
    </div>
  </article>
</template>
<style scoped>
.template-card { min-width:0; padding:var(--space-md); display:flex; flex-direction:column; gap:var(--space-sm); cursor:pointer; }
.template-top { display:flex; align-items:center; justify-content:space-between; gap:var(--space-xs); min-height:32px; }
.template-domain { flex:1 1 auto; min-width:0; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; color:var(--el-text-color-secondary); font-size:var(--type-meta); text-decoration:none; }
.template-domain:hover, .template-domain:focus-visible { color:var(--el-color-primary); text-decoration:underline; }
.template-domain:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:2px; }
.template-controls { display:flex; align-items:center; margin-left:auto; flex-shrink:0; }
.template-controls :deep(.is-pinned) { color:var(--el-color-primary); }
.template-controls :deep(.pin-control .el-icon) { font-size:20px; }
.template-controls :deep(.el-button + .el-button) { margin-left:0; }
.template-method { min-width:0; color:var(--el-text-color-primary); line-height:var(--leading-body); }
.template-method :deep(.expand-button) { margin-top:var(--space-2xs); }
.preset-content p { margin:0; overflow-wrap:anywhere; white-space:pre-wrap; }
.template-preset { min-width:0; }
.preset-toggle { padding:0; border:0; background:transparent; color:var(--el-color-primary); cursor:pointer; font:inherit; font-size:var(--type-caption); text-align:left; }
.preset-toggle:hover,.preset-toggle:focus-visible { color:var(--el-color-primary-light-3); text-decoration:underline; }
.preset-toggle:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:2px; }
.preset-content { display:grid; gap:var(--space-xs); margin-bottom:var(--space-sm); font-size:var(--type-caption); color:var(--el-text-color-secondary); }
.preset-content p { display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:2; overflow:hidden; }
.template-bottom { display:flex; align-items:center; flex-wrap:wrap; gap:var(--space-xs); }
.template-actions { display:flex; align-items:center; justify-content:flex-end; gap:var(--space-xs); margin-left:auto; }
.template-card:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:2px; }
</style>
