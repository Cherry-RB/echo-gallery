import type { PageResponse } from './card'

export type NourishmentFeelingColor = 'LEAF' | 'LAKE' | 'AMBER' | 'LAVENDER' | 'CORAL' | 'MIST'
export type ExperimentTaskStatus = 'ACTIVE' | 'PAUSED' | 'RETIRED'
export type ExperimentTaskOutcome = 'POSITIVE' | 'NEUTRAL' | 'NEGATIVE'
export type ExperimentFeelingDirection = 'WANT' | 'AVOID'

export interface NourishmentFeelingDto {
  id: number
  name: string
  description: string | null
  colorKey: NourishmentFeelingColor
  displayOrder: number
  archived: boolean
  taskCount: number
  createdAt: string
  updatedAt: string
}

export interface NourishmentFeelingRequest {
  name: string
  description?: string | null
  colorKey: NourishmentFeelingColor
}

export interface ExperimentTaskDto {
  id: number
  experiment: { id: number; title: string; archived: boolean }
  nourishmentFeeling: { id: number; name: string; colorKey: NourishmentFeelingColor; archived: boolean } | null
  title: string
  description: string | null
  feelingDirection: ExperimentFeelingDirection | null
  status: ExperimentTaskStatus
  positiveCount: number
  neutralCount: number
  negativeCount: number
  recordCount: number
  version: number
  createdAt: string
  updatedAt: string
}

export interface ExperimentTaskCreateRequest {
  experimentId: number
  nourishmentFeelingId?: number | null
  title: string
  description?: string | null
  feelingDirection?: ExperimentFeelingDirection | null
}

export interface ExperimentTaskUpdateRequest {
  nourishmentFeelingId?: number | null
  title: string
  description?: string | null
  feelingDirection?: ExperimentFeelingDirection | null
  expectedVersion: number
}

export type ExperimentTaskPage = PageResponse<ExperimentTaskDto>
