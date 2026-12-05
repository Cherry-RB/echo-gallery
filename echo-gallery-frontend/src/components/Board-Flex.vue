<script setup lang="ts">
defineOptions({
  name: 'BoardFlex'
})
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import CardItem from './CardItem.vue'
import type { CardDto } from '../types/card.ts';
import type { ViewMode } from '../types/card.ts';
import { cardApi } from '../utils/api/cardApi.ts';
import { useInfiniteQuery } from '@tanstack/vue-query'
import { shouldMarkReviewedOnOpenDetail, type BoardType } from '../types/board.ts';
import { useRouter } from 'vue-router';
import { useCardStatus } from '../utils/useCardStatus.ts';
import { MasonryWall } from '@yeger/vue-masonry-wall'

const props = defineProps<{
  boardType: BoardType;
  title?: string;
  description?: string;
  filters?: Record<string, unknown>;
  detailQuery?: Record<string, string | number | undefined>;
  emptyDescription?: string;
}>();

const router = useRouter();
const { handleReadCard } = useCardStatus();
const normalizedFilters = computed(() => props.filters ?? {});
const PAGE_SIZE = 15

interface BoardPageParam {
  pageNumber: number;
  cursor?: string;
}

interface BoardQueryPage {
  content: CardDto[];
  nextPageParam?: BoardPageParam;
}

const randomSeed = ref(crypto.randomUUID())
watch(() => JSON.stringify([props.boardType, normalizedFilters.value]), () => {
  randomSeed.value = crypto.randomUUID()
}, { flush: 'sync' })

// =====================================================
// 🚀 TanStack Query 無限滾動設定
// =====================================================
const {
    data,               // 後端取得的分頁資料
    fetchNextPage,      // 自動觸發抓取下頁
    hasNextPage,        // 判斷後面還有沒有資料
    isFetchingNextPage, // 正在載入下一頁時狀態為 true
    isLoading,          // 初次載入資料時為 true
    error
} = useInfiniteQuery({
    queryKey: computed(() => ["cards", props.boardType, normalizedFilters.value, props.boardType === 'random' ? randomSeed.value : '']), // 給這個快取一個名字
    initialPageParam: { pageNumber: 1 } as BoardPageParam,

    queryFn: async ({ pageParam }): Promise<BoardQueryPage> => {
      if (props.boardType === 'random') {
        const themeBoardId = typeof normalizedFilters.value.themeBoardId === 'number'
          ? normalizedFilters.value.themeBoardId
          : undefined
        const page = await cardApi.getRandomCards({
          pageSize: PAGE_SIZE,
          seed: randomSeed.value,
          cursor: pageParam.cursor,
          themeBoardId,
        })
        return {
          content: page.content,
          nextPageParam: page.hasMore && page.nextCursor
            ? { pageNumber: 1, cursor: page.nextCursor }
            : undefined,
        }
      }

      const threshold = typeof normalizedFilters.value.threshold === 'number'
        ? normalizedFilters.value.threshold
        : undefined
      const themeBoardId = typeof normalizedFilters.value.themeBoardId === 'number'
        ? normalizedFilters.value.themeBoardId
        : undefined
      const content = await cardApi.getCards({
        pageNumber: pageParam.pageNumber,
        pageSize: PAGE_SIZE,
        boardType: props.boardType,
        threshold,
        themeBoardId,
      })
      return {
        content,
        nextPageParam: content.length === PAGE_SIZE
          ? { pageNumber: pageParam.pageNumber + 1 }
          : undefined,
      }
    },

    /**
     * 判斷有無下一頁
     * @param lastPage 最後一次（最新那一頁）撈到的資料（陣列）
     * @param allPages 目前已經撈出來的所有頁面清單
     */
    getNextPageParam: (lastPage) => lastPage.nextPageParam,
});

// 把二維陣列壓扁，無縫接軌瀑布流
const cardList = computed<CardDto[]>(() => {
    return data.value?.pages.flatMap(page => page.content) || [];
})

function handleOpenDetail(card: CardDto) {
  router.push({
    name: "CardDetail",
    params: { id: card.id },
    query: { from: props.boardType, ...props.detailQuery },
  });

  if (shouldMarkReviewedOnOpenDetail(props.boardType)) {
    handleReadCard({
      id: card.id,
      sourceBoard: props.boardType,
    });
  }
}

// 無限推播觸發載入新內容
const loadMore = () => {
    // 如果正在抓資料，或者已經確定沒有下一頁了，就直接結束，不重複觸發
    if (isFetchingNextPage.value || !hasNextPage.value) return

    // 呼叫 TanStack Query 內建函式去抓下一頁
    fetchNextPage()
}

const viewMode = ref<ViewMode>("text");

// 新增這兩行，用來綁定底部觸發點與觀測器
const triggerRef = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

onMounted(() => {

    // 新增：建立交叉觀測器，當滾動到底部 triggerRef 時觸發 loadMore
    observer = new IntersectionObserver((entries) => {
        if (entries[0].isIntersecting) {
            loadMore()
        }
    }, { rootMargin: '200px' }) // 提早 200px 載入，體驗更流暢
})

// 不管 triggerRef 何時出現／消失，都能正確跟上
watch(triggerRef, (newEl, oldEl) => {
    if (oldEl && observer) observer.unobserve(oldEl)
    if (newEl && observer) observer.observe(newEl)
})

onUnmounted(() => {
    observer?.disconnect()
})

</script>

<template>
    <!-- <el-scrollbar class="feed-scrollbar"> -->
    <!-- <div> -->
        <!-- <h1>Board</h1> -->
        <!-- <el-switch v-model="isTextMode" active-text="Text" inactive-text="Gallery" /> -->
    <!-- </div> -->

  <section class="board-page app-page app-page--collection">
    <header class="board-page-header app-page-header">
      <div class="board-heading-copy">
        <h1 class="board-page-title app-page-title">{{ title }}</h1>
        <p v-if="description" class="board-description app-page-description">{{ description }}</p>
      </div>
      <slot name="header-actions" />
    </header>

    <div class="board-workspace app-workspace app-workspace--edge-to-edge">
      <div v-if="isLoading && cardList.length === 0" class="board-state">
        載入中...
      </div>

      <div v-else-if="error" class="board-state">
        載入失敗，請稍後再試
      </div>

      <div v-else-if="cardList.length === 0" class="board-state">
        {{ emptyDescription ?? '目前檢視中沒有卡片。可以調整檢視方式，或新建一張卡片。' }}
      </div>

      <div class="feed-container" v-else>
        <masonry-wall
        :items="cardList"
        :column-width="270"
        :gap="12">
          <template #default="{item}">
            <CardItem
            :data="item"
            :viewMode="viewMode"
            :board-type="boardType"
            @open-detail="handleOpenDetail"
            ></CardItem>
          </template>
        </masonry-wall>
      </div>
      <!-- 載入中提示 -->
      <div ref="triggerRef" class="loading-trigger">
          <p v-if="isLoading" class="loading-text">正在載入卡片…</p>
          <p v-else-if="isFetchingNextPage" class="loading-text">正在載入更多卡片…</p>
          <p v-else-if="!hasNextPage && cardList.length > 0" class="loading-text">目前列表的卡片已全部載入。</p>
      </div>
    </div>

    <!-- 置頂按鈕 -->
    <el-backtop :right="50" :bottom="50" />

  </section>
</template>

<style scoped>
.board-page {
  width: 100%;
}

.board-heading-copy { min-width: 0; }

.board-workspace {
  min-height: 320px;
}

.feed-container {
    min-width: 0;
}

/* 💡 5. 瀑布流單欄：直向排列卡片 */
.masonry-col {
    flex: 1;           /* 讓每一欄平均分配寬度 */
    display: flex;
    flex-direction: column;
    gap: 12px;         /* 卡片與卡片之間的上下間距 */
    min-width: 0;      /* 防止內容意外撐開 Flex 項目 */
}
.loading-text {
  text-align: center;
  padding: 20px;
  color: var(--el-text-color-secondary);
}
.board-state {
  display: flex;
  min-height: 180px;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  text-align: center;
}

/* 🌟 新增：底部觀測點置中樣式 */
.loading-trigger {
    width: 100%;
    display: flex;
    justify-content: center;
}

@media (max-width: 768px) {
  .board-workspace {
    min-height: 280px;
  }
}
</style>
