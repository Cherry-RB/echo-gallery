import type { LocationQuery } from 'vue-router'
import type { CardThemeBoard } from '../types/cardThemeBoard'

export type CardLibraryView = 'updated' | 'hot' | 'random' | 'archived' | 'snoozed'

const supportedViews = new Set<CardLibraryView>(['updated', 'hot', 'random', 'archived', 'snoozed'])

export interface ResolvedCardThemeBoardNavigation {
  themeBoard: CardThemeBoard | null
  themeValue: 'all' | string
  view: CardLibraryView
  invalidTheme: boolean
  normalizedView: boolean
}

export function resolveCardThemeBoardNavigation(
  query: LocationQuery,
  boards: CardThemeBoard[],
): ResolvedCardThemeBoardNavigation {
  const rawTheme = typeof query.theme === 'string' ? query.theme : undefined
  const rawView = typeof query.view === 'string' ? query.view as CardLibraryView : 'updated'
  const requestedView = supportedViews.has(rawView) ? rawView : 'updated'

  if (rawTheme === 'all') {
    return { themeBoard: null, themeValue: 'all', view: requestedView, invalidTheme: false, normalizedView: requestedView !== rawView }
  }

  const requestedId = rawTheme == null ? undefined : Number(rawTheme)
  const explicitTheme = Number.isSafeInteger(requestedId) && requestedId! > 0
    ? boards.find(board => board.id === requestedId) ?? null
    : null
  const defaultTheme = boards.find(board => board.isDefault) ?? null
  const themeBoard = rawTheme == null ? defaultTheme : explicitTheme
  const invalidTheme = rawTheme != null && themeBoard == null
  const view = requestedView

  return {
    themeBoard,
    themeValue: themeBoard ? String(themeBoard.id) : 'all',
    view,
    invalidTheme,
    normalizedView: view !== rawView,
  }
}

export function queryForCardThemeBoard(themeValue: string, view: CardLibraryView): LocationQuery {
  const query: LocationQuery = { theme: themeValue }
  if (view !== 'updated') query.view = view
  return query
}
