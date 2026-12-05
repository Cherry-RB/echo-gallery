<script setup lang="ts">
import { computed } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { workUseTarget } from '../../utils/workFlow'
import { workApi } from '../../utils/api/workApi'
import type { WorkUsage } from '../../types/work'

const props = withDefaults(defineProps<{
  cardId?: number
  cardTitle?: string
  recordId?: number
  recordTitle?: string
  experimentId?: number
  usages?: WorkUsage[]
  showAction?: boolean
  compact?: boolean
}>(), { showAction: true, compact: false })

const ownUsages = useQuery({
  queryKey: computed(() => ['works', 'usages', props.cardId ?? null, props.recordId ?? null]),
  queryFn: () => workApi.usages(props.cardId ? [props.cardId] : [], props.recordId ? [props.recordId] : []),
  enabled: computed(() => Boolean((props.cardId || props.recordId) && props.usages === undefined)),
  retry: false,
  refetchOnWindowFocus: false,
})
const links = computed(() => props.usages ?? ownUsages.data.value ?? [])
const visibleLinks = computed(() => props.compact ? links.value.slice(0, 2) : links.value)
const hiddenLinkCount = computed(() => Math.max(0, links.value.length - visibleLinks.value.length))
const loadsOwnUsages = computed(() => Boolean((props.cardId || props.recordId) && props.usages === undefined))
</script>

<template>
  <div v-if="showAction || links.length || loadsOwnUsages" class="use-work">
    <el-button v-if="showAction && (cardId || recordId)" link type="primary" @click.stop="workUseTarget = cardId ? { cardIds: [cardId], cardTitle, experimentId } : { recordIds: [recordId!], recordTitle, experimentId }">用於作品</el-button>
    <router-link v-for="work in visibleLinks" :key="work.workId" class="work-usage-link" :to="`/works/${work.workId}`">{{ work.title }}{{ work.archived ? '（已封存）' : '' }}</router-link>
    <span v-if="hiddenLinkCount" class="usage-overflow">另有 {{ hiddenLinkCount }} 個作品</span>
    <p v-if="loadsOwnUsages && ownUsages.isPending.value" class="usage-feedback" role="status">正在載入作品引用…</p>
    <p v-else-if="loadsOwnUsages && ownUsages.isError.value" class="usage-feedback" role="alert">無法載入作品引用。<el-button link type="primary" :loading="ownUsages.isFetching.value" @click="ownUsages.refetch()">重試</el-button></p>
    <p v-else-if="loadsOwnUsages && !links.length" class="usage-feedback">尚未被作品引用。</p>
  </div>
</template>

<style scoped>
.use-work { display: flex; flex-wrap: wrap; gap: var(--space-sm); margin-top: var(--space-sm); align-items: center; min-width: 0; }
.work-usage-link { padding: var(--space-2xs) var(--space-xs); border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); color: var(--el-text-color-regular); font-size: var(--type-metadata); line-height: var(--leading-metadata); text-decoration: none; overflow-wrap: anywhere; }
.work-usage-link:hover { border-color: var(--el-color-primary-light-5); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.work-usage-link:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: var(--space-2xs); }
.use-work :deep(.el-button) { margin: 0; }
.usage-feedback { margin: 0; color: var(--el-text-color-secondary); font-size: var(--type-secondary); line-height: var(--leading-ui); }
.usage-overflow { color: var(--el-text-color-secondary); font-size: var(--type-metadata); white-space: nowrap; }
</style>
