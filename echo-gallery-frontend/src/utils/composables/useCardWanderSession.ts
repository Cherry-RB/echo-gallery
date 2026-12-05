import { computed, ref } from 'vue'
import { cardApi } from '../api/cardApi'
import {
  appendRandomCard,
  createCardWanderSession,
  readCardWanderSession,
  type CardWanderScope,
  type CardWanderSession,
  writeCardWanderSession,
} from '../cardWanderSession'

function newSessionId() {
  return crypto.randomUUID()
}

export function useCardWanderSession(sessionId: string) {
  const session = ref<CardWanderSession | null>(readCardWanderSession(sessionId))
  const isLoadingNext = ref(false)
  const error = ref('')

  const currentCardId = computed(() => session.value?.cardIds[session.value.currentIndex] ?? null)
  const canGoPrevious = computed(() => (session.value?.currentIndex ?? 0) > 0)
  const canGoNext = computed(() => Boolean(session.value
    && (session.value.currentIndex < session.value.cardIds.length - 1 || session.value.hasMore)))

  function persist(next: CardWanderSession) {
    session.value = next
    writeCardWanderSession(sessionId, next)
  }

  async function start(scope: CardWanderScope, themeBoardId?: number) {
    error.value = ''
    isLoadingNext.value = true
    try {
      const seed = crypto.randomUUID()
      const page = await cardApi.getRandomCards({ pageSize: 1, seed, ...(themeBoardId ? { themeBoardId } : {}) })
      const next = createCardWanderSession(page, scope, seed, themeBoardId)
      persist(next)
      return next.cardIds[0] ?? null
    } catch {
      error.value = '目前無法開始漫遊，請稍後再試。'
      return null
    } finally {
      isLoadingNext.value = false
    }
  }

  async function goNext() {
    if (!session.value) return null
    if (session.value.currentIndex < session.value.cardIds.length - 1) {
      const next = { ...session.value, currentIndex: session.value.currentIndex + 1 }
      persist(next)
      return next.cardIds[next.currentIndex]
    }
    if (isLoadingNext.value) return null
    if (!session.value.hasMore) {
      error.value = '本輪已看完，可重新隨機一輪。'
      return null
    }

    error.value = ''
    isLoadingNext.value = true
    try {
      const page = await cardApi.getRandomCards({
        pageSize: 1,
        seed: session.value.seed,
        cursor: session.value.nextCursor,
        ...(session.value.themeBoardId ? { themeBoardId: session.value.themeBoardId } : {}),
      })
      const nextCard = page.content[0]
      if (!nextCard) {
        error.value = '本輪已看完，可重新隨機一輪。'
        return null
      }
      const expanded = appendRandomCard(session.value, nextCard, page)
      const next = { ...expanded, currentIndex: session.value.currentIndex + 1 }
      persist(next)
      return next.cardIds[next.currentIndex]
    } catch {
      error.value = '無法載入下一張卡片，請重試。'
      return null
    } finally {
      isLoadingNext.value = false
    }
  }

  function goPrevious() {
    if (!session.value || session.value.currentIndex === 0) return null
    const next = { ...session.value, currentIndex: session.value.currentIndex - 1 }
    persist(next)
    return next.cardIds[next.currentIndex]
  }

  return { session, currentCardId, canGoPrevious, canGoNext, isLoadingNext, error, start, goNext, goPrevious }
}

export function createWanderSessionId() {
  return newSessionId()
}
