import type { CardThemeBoard, CardThemeBoardUpsertRequest } from '../../types/cardThemeBoard'
import request from './request'

export const cardThemeBoardApi = {
  getAll(): Promise<CardThemeBoard[]> {
    return request({ url: '/card-theme-boards', method: 'GET' })
  },
  create(data: CardThemeBoardUpsertRequest): Promise<CardThemeBoard> {
    return request({ url: '/card-theme-boards', method: 'POST', data })
  },
  update(id: number, data: CardThemeBoardUpsertRequest): Promise<CardThemeBoard> {
    return request({ url: `/card-theme-boards/${id}`, method: 'PUT', data })
  },
  delete(id: number): Promise<void> {
    return request({ url: `/card-theme-boards/${id}`, method: 'DELETE' })
  },
  reorder(themeBoardIds: number[]): Promise<CardThemeBoard[]> {
    return request({ url: '/card-theme-boards/order', method: 'PUT', data: { themeBoardIds } })
  },
  setDefault(id: number): Promise<CardThemeBoard> {
    return request({ url: `/card-theme-boards/${id}/default`, method: 'PUT' })
  },
  clearDefault(): Promise<void> {
    return request({ url: '/card-theme-boards/default', method: 'DELETE' })
  },
}
