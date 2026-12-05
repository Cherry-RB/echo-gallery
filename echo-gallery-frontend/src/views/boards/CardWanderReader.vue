<script setup lang="ts">
import { ArrowLeft, ArrowRight, RefreshRight, Tickets, TopRight } from '@element-plus/icons-vue'
import { useQuery } from '@tanstack/vue-query'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import CoverImage from '../../components/ui/CoverImage.vue'
import DetailShell from '../../components/ui/DetailShell.vue'
import { cardDetailQueryKey } from '../../utils/cardDetailQuery'
import { useCardThemeBoards } from '../../utils/composables/useCardThemeBoards'
import { createWanderSessionId, useCardWanderSession } from '../../utils/composables/useCardWanderSession'
import { cardApi } from '../../utils/api/cardApi'

const props = defineProps<{ id: string }>()
const route = useRoute()
const router = useRouter()
const titleElement = ref<HTMLElement | null>(null)

const sessionId = computed(() => typeof route.query.session === 'string' ? route.query.session : '')
const activeSessionId = sessionId.value || createWanderSessionId()
const scope = computed(() => route.query.scope === 'theme' ? 'theme' : 'all')
const themeBoardId = computed(() => {
  const value = Number(route.query.themeBoardId)
  return Number.isSafeInteger(value) && value > 0 ? value : undefined
})
const themes = useCardThemeBoards()
const { session, canGoPrevious, canGoNext, isLoadingNext, error, start, goNext, goPrevious } = useCardWanderSession(activeSessionId)

const selectedThemeName = computed(() => themes.data.value?.find(theme => theme.id === themeBoardId.value)?.name)
const scopeLabel = computed(() => {
  if (scope.value === 'all') return '全部卡片 · 隨機漫遊'
  return selectedThemeName.value ? `「${selectedThemeName.value}」· 隨機漫遊` : '主題範圍 · 隨機漫遊'
})
const { data: card, isLoading, isError, refetch } = useQuery({
  queryKey: computed(() => cardDetailQueryKey(props.id)),
  queryFn: () => cardApi.getCard(props.id),
  refetchOnWindowFocus: false,
})

const isUnavailable = computed(() => Boolean(card.value?.isArchived))
const sourceDomain = computed(() => {
  if (!card.value?.url) return ''
  try { return new URL(card.value.url).hostname.replace(/^www\./, '') }
  catch { return '外部來源' }
})

function readerQuery() {
  return {
    scope: scope.value,
    ...(themeBoardId.value ? { themeBoardId: String(themeBoardId.value) } : {}),
    from: typeof route.query.from === 'string' ? route.query.from : 'all-cards',
    session: activeSessionId,
  }
}

function focusTitle() {
  void nextTick(() => {
    window.scrollTo({ top: 0, behavior: 'auto' })
    titleElement.value?.focus()
  })
}

async function moveNext() {
  const nextId = await goNext()
  if (!nextId) return
  await router.replace({ name: 'CardWanderReader', params: { id: nextId }, query: readerQuery() })
  focusTitle()
}

async function movePrevious() {
  const previousId = goPrevious()
  if (!previousId) return
  await router.replace({ name: 'CardWanderReader', params: { id: previousId }, query: readerQuery() })
  focusTitle()
}

async function restart() {
  const nextId = await start(scope.value, themeBoardId.value)
  if (!nextId) return
  await router.replace({ name: 'CardWanderReader', params: { id: nextId }, query: readerQuery() })
  focusTitle()
}

function leaveReader() {
  if (window.history.state?.back) {
    router.back()
    return
  }
  router.push({
    path: '/board/all',
    query: {
      ...(scope.value === 'theme' && themeBoardId.value ? { theme: String(themeBoardId.value) } : {}),
    },
  })
}

function openDetail() {
  router.push({
    name: 'CardDetail',
    params: { id: props.id },
    query: { ...readerQuery(), from: 'wander' },
  })
}

function handleKeydown(event: KeyboardEvent) {
  if (!event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return
  const target = event.target as HTMLElement | null
  if (target?.matches('input, textarea, select, [contenteditable="true"]')) return
  if (event.key === 'ArrowLeft' && canGoPrevious.value) {
    event.preventDefault()
    void movePrevious()
  }
  if (event.key === 'ArrowRight' && canGoNext.value) {
    event.preventDefault()
    void moveNext()
  }
}

watch(() => props.id, focusTitle)
onMounted(() => window.addEventListener('keydown', handleKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', handleKeydown))
</script>

<template>
  <DetailShell class="card-wander-reader">
    <template #navigation>
      <header class="app-detail-navigation">
        <el-button :icon="ArrowLeft" text @click="leaveReader">離開漫遊</el-button>
        <div class="reader-navigation-actions">
          <span class="reader-scope">{{ scopeLabel }}</span>
          <el-button :icon="ArrowLeft" :disabled="!canGoPrevious" @click="movePrevious">上一張</el-button>
          <el-button v-if="!session || !canGoNext" :icon="RefreshRight" type="primary" :loading="isLoadingNext" @click="restart">重新隨機</el-button>
          <el-button v-else :icon="ArrowRight" type="primary" :loading="isLoadingNext" @click="moveNext">下一張</el-button>
          <el-button :icon="Tickets" plain @click="openDetail">查看完整詳情</el-button>
        </div>
      </header>
    </template>

    <div v-if="isLoading" class="reader-state" aria-label="卡片載入中">
      <el-skeleton :rows="8" animated />
    </div>

    <el-result v-else-if="isError" class="reader-state" icon="error" title="無法載入卡片" sub-title="卡片可能已不存在，或目前無法連線。">
      <template #extra>
        <el-button @click="leaveReader">離開漫遊</el-button>
        <el-button type="primary" @click="refetch()">重新載入</el-button>
      </template>
    </el-result>

    <el-result v-else-if="isUnavailable" class="reader-state" icon="warning" title="這張卡片已封存" sub-title="它不再屬於目前的漫遊範圍。">
      <template #extra>
        <el-button @click="leaveReader">離開漫遊</el-button>
        <el-button v-if="canGoNext" type="primary" :loading="isLoadingNext" @click="moveNext">下一張</el-button>
      </template>
    </el-result>

    <article v-else-if="card" class="reader-article" aria-label="卡片閱讀內容">
      <header class="reader-heading">
        <el-tag :type="card.type === 'note' ? 'success' : 'primary'" effect="light">
          {{ card.type === 'note' ? '筆記' : '連結' }}
        </el-tag>
        <h1 ref="titleElement" tabindex="-1">{{ card.title }}</h1>
        <div v-if="card.tags.length" class="reader-tags" aria-label="卡片標籤">
          <el-tag v-for="tag in card.tags" :key="tag" size="small" type="info" effect="plain">#{{ tag }}</el-tag>
        </div>
      </header>

      <CoverImage v-if="card.coverImageUrl" :src="card.coverImageUrl" alt="卡片封面" variant="reading" class="reader-cover" />

      <section v-if="card.cardNote" class="reader-note" aria-label="卡片筆記">
        <p>{{ card.cardNote }}</p>
      </section>

      <section v-if="card.content" class="reader-content" aria-label="卡片內容">
        <p>{{ card.content }}</p>
      </section>

      <section v-if="card.url" class="reader-source" aria-label="來源連結">
        <span>來源：{{ sourceDomain }}</span>
        <el-button tag="a" :icon="TopRight" type="primary" plain size="small" :href="card.url" target="_blank" rel="noopener noreferrer">開啟來源</el-button>
      </section>

      <p v-if="!card.cardNote && !card.content && !card.url" class="reader-empty-copy">這張卡片尚未留下可閱讀的內容。</p>

      <p v-if="error" class="reader-error" role="status">{{ error }}</p>
    </article>
  </DetailShell>
</template>

<style scoped>
.card-wander-reader :deep(.detail-shell-navigation) { position: sticky; top: 0; z-index: 20; }
.card-wander-reader :deep(.detail-shell-content) { max-width: var(--reading-max-width); }
.reader-navigation-actions { display: flex; align-items: center; gap: var(--space-sm); }
.reader-scope { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.reader-state { margin: var(--space-2xl) auto; }
.reader-article { padding-block: var(--space-lg) var(--space-3xl); }
.reader-heading { display: grid; justify-items: start; gap: var(--space-sm); margin-bottom: var(--space-xl); }
.reader-heading h1 { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-page-title); line-height: var(--leading-page-title); overflow-wrap: anywhere; }
.reader-heading h1:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: var(--space-2xs); }
.reader-tags { display: flex; flex-wrap: wrap; gap: var(--space-xs); }
.reader-cover { margin-bottom: var(--space-xl); }
.reader-note { margin-bottom: var(--space-xl); padding: var(--space-md); border-left: 3px solid var(--el-color-primary-light-5); background: var(--surface-subtle); border-radius: 0 var(--radius-sm) var(--radius-sm) 0; }
.reader-note p, .reader-content p { margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.reader-note p { color: var(--el-text-color-regular); font-size: var(--type-prominent); line-height: var(--leading-body); }
.reader-content { color: var(--el-text-color-primary); font-size: var(--type-body); line-height: var(--leading-body); }
.reader-source { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-xs) var(--space-sm); margin-top: var(--space-xl); padding-top: var(--space-md); border-top: 1px solid var(--el-border-color-lighter); }
.reader-source span { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.reader-source a { width: auto; margin: 0; text-decoration: none; }
.reader-empty-copy { color: var(--el-text-color-secondary); }
.reader-error { margin: var(--space-xl) 0 0; color: var(--el-color-danger); font-size: var(--type-meta); }
@media (max-width: 760px) {
  .reader-navigation-actions { width: 100%; justify-content: space-between; }
  .reader-scope { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .reader-navigation-actions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .reader-scope { grid-column: 1 / -1; }
  .reader-navigation-actions .el-button { width: 100%; margin-left: 0; }
}
</style>
