<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Setting } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import BoardFlex from '../../components/Board-Flex.vue'
import CardThemeBoardManagerDialog from '../../components/card-theme/CardThemeBoardManagerDialog.vue'
import { useCardThemeBoards } from '../../utils/composables/useCardThemeBoards'
import { createWanderSessionId, useCardWanderSession } from '../../utils/composables/useCardWanderSession'
import {
  queryForCardThemeBoard,
  resolveCardThemeBoardNavigation,
  type CardLibraryView,
} from '../../utils/cardThemeBoardNavigation'
import type { BoardType } from '../../types/board'

const views = [
  { value: 'updated', label: '最近更新' },
  { value: 'hot', label: '熱門' },
  { value: 'random', label: '隨機排列' },
  { value: 'archived', label: '已封存' },
  { value: 'snoozed', label: '稍後再看（延後超過 10 次）' },
] as const

const route = useRoute()
const router = useRouter()
const themes = useCardThemeBoards()
const managerVisible = ref(false)
const randomSessionKey = ref(0)
const isStartingWander = ref(false)

const navigation = computed(() =>
  resolveCardThemeBoardNavigation(route.query, themes.data.value ?? []),
)
const selectedTheme = computed(() => navigation.value.themeBoard)
const selectedThemeValue = computed(() => navigation.value.themeValue)
const selectedView = computed<CardLibraryView>(() => navigation.value.view)
const boardType = computed<BoardType>(() => {
  return {
    updated: 'all',
    hot: 'hot',
    random: 'random',
    archived: 'archived',
    snoozed: 'snoozed',
  }[selectedView.value] as BoardType
})

const title = computed(() => selectedTheme.value?.name ?? '全部卡片')
const description = computed(() => {
  if (selectedTheme.value) {
    return {
      updated: `「${selectedTheme.value.name}」中最近更新的未封存卡片。`,
      hot: `「${selectedTheme.value.name}」中收藏回饋較多的卡片。`,
      random: `將「${selectedTheme.value.name}」中的卡片隨機排列，同一輪不重複。`,
      archived: `「${selectedTheme.value.name}」中已封存、不再主動回流的卡片。`,
      snoozed: `「${selectedTheme.value.name}」中曾多次延後回流的卡片。`,
    }[selectedView.value]
  }

  return {
    updated: '最近更新的未封存卡片。',
    hot: '收藏回饋較多、值得重看的卡片。',
    random: '將未封存卡片隨機排列，同一輪不重複。',
    archived: '已封存、不再主動回流的卡片。',
    snoozed: '曾多次延後回流，值得重新檢視的卡片。',
  }[selectedView.value]
})

const boardFilters = computed(() => ({
  ...(selectedView.value === 'snoozed' ? { threshold: 10 } : {}),
  ...(selectedView.value === 'random' ? { randomSessionKey: randomSessionKey.value } : {}),
  ...(selectedTheme.value ? { themeBoardId: selectedTheme.value.id } : {}),
}))

const detailQuery = computed(() => ({
  ...(selectedTheme.value
    ? { theme: String(selectedTheme.value.id) }
    : selectedThemeValue.value === 'all'
      ? { theme: 'all' }
      : {}),
  ...(selectedView.value !== 'updated' ? { view: selectedView.value } : {}),
}))

const emptyDescription = computed(() => {
  if (selectedTheme.value?.tags.length === 0) {
    return `「${selectedTheme.value.name}」的標籤已不存在，請重新設定主題。`
  }
  if (selectedTheme.value) {
    return `「${selectedTheme.value.name}」目前沒有符合此檢視條件的卡片。`
  }
  return undefined
})

watch(
  [() => themes.isSuccess.value, () => navigation.value],
  ([loaded, current]) => {
    if (!loaded || (!current.invalidTheme && !current.normalizedView)) {
      return
    }

    void router.replace({
      path: '/board/all',
      query: queryForCardThemeBoard(current.themeValue, current.view),
    })
  },
  { flush: 'post' },
)

function handleThemeChange(value: string) {
  void router.replace({
    path: '/board/all',
    query: queryForCardThemeBoard(value, selectedView.value),
  })
}

function handleViewChange(value: CardLibraryView) {
  if (value === 'random') {
    randomSessionKey.value += 1
  }

  void router.replace({
    path: '/board/all',
    query: queryForCardThemeBoard(selectedThemeValue.value, value),
  })
}

async function startWander() {
  isStartingWander.value = true
  try {
    const sessionId = createWanderSessionId()
    const wander = useCardWanderSession(sessionId)
    const cardId = await wander.start(selectedTheme.value ? 'theme' : 'all', selectedTheme.value?.id)
    if (!cardId) {
      ElMessage.info(wander.error.value || (selectedTheme.value
        ? `「${selectedTheme.value.name}」目前沒有可漫遊的未封存卡片。`
        : '目前沒有可漫遊的未封存卡片。'))
      return
    }
    await router.push({
      name: 'CardWanderReader',
      params: { id: cardId },
      query: {
        scope: selectedTheme.value ? 'theme' : 'all',
        ...(selectedTheme.value ? { themeBoardId: String(selectedTheme.value.id) } : {}),
        from: 'all-cards',
        session: sessionId,
      },
    })
  } finally {
    isStartingWander.value = false
  }
}
</script>

<template>
  <BoardFlex
    :board-type="boardType"
    :filters="boardFilters"
    :detail-query="detailQuery"
    :title="title"
    :description="description"
    :empty-description="emptyDescription"
  >
    <template #header-actions>
      <div class="board-selectors">
        <div class="view-selector">
          <span>主題範圍</span>
          <el-select
            :model-value="selectedThemeValue"
            aria-label="選擇主題範圍"
            :loading="themes.isPending.value"
            @change="handleThemeChange"
          >
            <el-option label="全部卡片" value="all" />
            <el-option
              v-for="theme in themes.data.value ?? []"
              :key="theme.id"
              :label="theme.name"
              :value="String(theme.id)"
            />
          </el-select>
          <el-button :icon="Setting" aria-label="管理主題看板" @click="managerVisible = true">
            管理主題
          </el-button>
        </div>

        <div class="view-selector">
          <span>檢視方式</span>
          <el-select :model-value="selectedView" aria-label="選擇檢視方式" @change="handleViewChange">
            <el-option
              v-for="view in views"
              :key="view.value"
              :label="view.label"
              :value="view.value"
            />
          </el-select>
        </div>
        <el-button type="primary" plain :loading="isStartingWander" @click="startWander">隨機漫遊</el-button>
      </div>
    </template>
  </BoardFlex>

  <CardThemeBoardManagerDialog v-model="managerVisible" />
</template>

<style scoped>
.board-selectors {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-sm);
}

.view-selector {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
}

.view-selector > span {
  color: var(--el-text-color-secondary);
  font-size: var(--type-meta);
  white-space: nowrap;
}

.view-selector :deep(.el-select) {
  width: 158px;
}

.view-selector:first-child :deep(.el-select) {
  width: min(220px, 30vw);
}

@media (max-width: 768px) {
  .board-selectors {
    width: 100%;
    align-items: stretch;
    flex-direction: column;
  }

  .view-selector {
    width: 100%;
    align-items: stretch;
    flex-direction: column;
  }

  .view-selector :deep(.el-select),
  .view-selector:first-child :deep(.el-select) {
    width: 100%;
    min-width: 0;
  }

  .view-selector > :deep(.el-button) { width: 100%; margin: 0; }
}
</style>
