export type CardThemeBoardTagMode = 'OR' | 'AND'

export interface CardThemeBoardTag {
  id: number
  name: string
}

export interface CardThemeBoard {
  id: number
  name: string
  tagMode: CardThemeBoardTagMode
  isDefault: boolean
  displayOrder: number
  tags: CardThemeBoardTag[]
  createdAt: string
  updatedAt: string
}

export interface CardThemeBoardUpsertRequest {
  name: string
  tagIds: number[]
  tagMode: CardThemeBoardTagMode
}
