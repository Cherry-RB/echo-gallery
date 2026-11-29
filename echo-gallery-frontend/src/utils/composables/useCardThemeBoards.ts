import { useQuery } from '@tanstack/vue-query'
import { cardThemeBoardApi } from '../api/cardThemeBoardApi'

export const cardThemeBoardQueryKey = ['card-theme-boards'] as const

export function useCardThemeBoards() {
  return useQuery({
    queryKey: cardThemeBoardQueryKey,
    queryFn: () => cardThemeBoardApi.getAll(),
  })
}
