import type { CardDto, RandomCardPageResponse } from '../types/card'

export type CardWanderScope = 'all' | 'theme'

export interface CardWanderSession {
  scope: CardWanderScope
  themeBoardId?: number
  seed: string
  nextCursor: string
  hasMore: boolean
  cardIds: string[]
  currentIndex: number
}

export const cardWanderSessionKey = (sessionId: string) => `echo-gallery.card-wander.${sessionId}`

export function appendRandomCard(session: CardWanderSession, card: CardDto, page?: RandomCardPageResponse): CardWanderSession {
  return {
    ...session,
    ...(page ? { nextCursor: page.nextCursor, hasMore: page.hasMore } : {}),
    cardIds: [...session.cardIds, String(card.id)],
  }
}

export function createCardWanderSession(page: RandomCardPageResponse, scope: CardWanderScope, seed: string, themeBoardId?: number): CardWanderSession {
  const firstCard = page.content[0]
  if (!firstCard) {
    return {
      scope,
      ...(themeBoardId ? { themeBoardId } : {}),
      seed,
      nextCursor: page.nextCursor,
      hasMore: page.hasMore,
      cardIds: [],
      currentIndex: 0,
    }
  }
  return appendRandomCard({
    scope,
    themeBoardId,
    seed,
    nextCursor: page.nextCursor,
    hasMore: page.hasMore,
    cardIds: [],
    currentIndex: 0,
  }, firstCard, page)
}

export function readCardWanderSession(sessionId: string): CardWanderSession | null {
  try {
    const raw = sessionStorage.getItem(cardWanderSessionKey(sessionId))
    if (!raw) return null
    const value = JSON.parse(raw) as Partial<CardWanderSession>
    if (!Array.isArray(value.cardIds) || typeof value.currentIndex !== 'number' || !Number.isInteger(value.currentIndex)
      || typeof value.seed !== 'string' || typeof value.nextCursor !== 'string' || typeof value.hasMore !== 'boolean'
      || (value.scope !== 'all' && value.scope !== 'theme')) return null
    return {
      scope: value.scope,
      ...(typeof value.themeBoardId === 'number' ? { themeBoardId: value.themeBoardId } : {}),
      seed: value.seed,
      nextCursor: value.nextCursor,
      hasMore: value.hasMore,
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
