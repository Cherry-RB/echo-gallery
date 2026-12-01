import type { CardDto, RandomCardPageResponse } from '../types/card'

export type CardWanderScope = 'all' | 'theme'

export interface CardWanderSession {
  scope: CardWanderScope
  themeBoardId?: number
  cardIds: string[]
  currentIndex: number
}

export const cardWanderSessionKey = (sessionId: string) => `echo-gallery.card-wander.${sessionId}`

export function appendRandomCard(session: CardWanderSession, card: CardDto): CardWanderSession {
  return {
    ...session,
    // 漫遊允許再次遇見同一張卡片；每一次下一張都是獨立抽取。
    cardIds: [...session.cardIds, String(card.id)],
  }
}

export function createCardWanderSession(page: RandomCardPageResponse, scope: CardWanderScope, themeBoardId?: number): CardWanderSession {
  const firstCard = page.content[0]
  if (!firstCard) {
    return {
      scope,
      ...(themeBoardId ? { themeBoardId } : {}),
      cardIds: [],
      currentIndex: 0,
    }
  }
  return appendRandomCard({
    scope,
    themeBoardId,
    cardIds: [],
    currentIndex: 0,
  }, firstCard)
}

export function readCardWanderSession(sessionId: string): CardWanderSession | null {
  try {
    const raw = sessionStorage.getItem(cardWanderSessionKey(sessionId))
    if (!raw) return null
    const value = JSON.parse(raw) as Partial<CardWanderSession>
    if (!Array.isArray(value.cardIds) || typeof value.currentIndex !== 'number' || !Number.isInteger(value.currentIndex)
      || (value.scope !== 'all' && value.scope !== 'theme')) return null
    return {
      scope: value.scope,
      ...(typeof value.themeBoardId === 'number' ? { themeBoardId: value.themeBoardId } : {}),
      cardIds: value.cardIds.map(String),
      currentIndex: value.currentIndex,
    }
  } catch {
    return null
  }
}

export function writeCardWanderSession(sessionId: string, session: CardWanderSession) {
  sessionStorage.setItem(cardWanderSessionKey(sessionId), JSON.stringify(session))
}
